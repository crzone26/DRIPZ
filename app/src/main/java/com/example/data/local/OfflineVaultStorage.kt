package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.crypto.DripzCryptoEngine
import com.example.data.model.AudioFormat
import com.example.data.model.GenreMetadataParser
import com.example.data.model.LrcParser
import com.example.data.model.UrbanGenre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.SecretKey
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

data class ParsedAudioFile(
    val title: String,
    val artist: String,
    val urbanGenre: UrbanGenre,
    val audioFormat: AudioFormat,
    val mimeType: String,
    val sampleRateHz: Long,
    val bitDepth: Long,
    val bitrateKbps: Long,
    val durationMs: Long,
    val bytes: ByteArray,
    val coverBytes: ByteArray? = null,
    val lyricsText: String = "",
    val hasSyncedLyrics: Boolean = false
)

data class FolderTreeAudioScan(
    val folderName: String,
    val audioUris: List<Uri>
)

class OfflineVaultStorage(private val context: Context) {

    private fun userOfflineDir(userId: String): File =
        File(context.filesDir, "dripz_offline/$userId").apply { mkdirs() }

    private fun playbackCacheDir(): File =
        File(context.cacheDir, "dripz_play").apply { mkdirs() }

    fun encryptedTrackFile(userId: String, trackId: String): File =
        File(userOfflineDir(userId), "$trackId.enc")

    fun isTrackCachedOffline(userId: String, trackId: String): Boolean {
        val file = encryptedTrackFile(userId, trackId)
        return file.exists() && file.length() > 0L
    }

    fun getCachedTrackIds(userId: String): Set<String> {
        val dir = userOfflineDir(userId)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".enc") }
            ?.map { it.name.removeSuffix(".enc") }
            ?.toSet()
            ?: emptySet()
    }

    fun getTotalOfflineBytes(userId: String): Long =
        userOfflineDir(userId).listFiles()?.sumOf { it.length() } ?: 0L

    fun getPlaybackCacheBytes(): Long =
        playbackCacheDir().listFiles()?.sumOf { it.length() } ?: 0L

    suspend fun saveEncryptedTrackOffline(
        userId: String,
        trackId: String,
        plainAudioBytes: ByteArray,
        dek: SecretKey
    ): File = withContext(Dispatchers.IO) {
        val outFile = encryptedTrackFile(userId, trackId)
        val payload = DripzCryptoEngine.encryptBytes(plainAudioBytes, dek)
        val ivBytes = DripzCryptoEngine.decodeB64(payload.ivB64)
        DataOutputStream(FileOutputStream(outFile)).use { dos ->
            dos.writeInt(ivBytes.size)
            dos.write(ivBytes)
            dos.writeInt(payload.cipherBytes.size)
            dos.write(payload.cipherBytes)
        }
        outFile
    }

    suspend fun readDecryptedTrackOffline(
        userId: String,
        trackId: String,
        dek: SecretKey
    ): ByteArray? = withContext(Dispatchers.IO) {
        val file = encryptedTrackFile(userId, trackId)
        if (!file.exists()) return@withContext null
        DataInputStream(FileInputStream(file)).use { dis ->
            val ivLen = dis.readInt()
            val iv = ByteArray(ivLen).also { dis.readFully(it) }
            val cipherLen = dis.readInt()
            val cipherBytes = ByteArray(cipherLen).also { dis.readFully(it) }
            DripzCryptoEngine.decryptBytes(
                cipherBytes = cipherBytes,
                ivB64 = DripzCryptoEngine.encodeB64(iv),
                key = dek
            )
        }
    }

    suspend fun preparePlaybackFile(
        userId: String,
        trackId: String,
        extension: String,
        dek: SecretKey
    ): File? = withContext(Dispatchers.IO) {
        val plainBytes = readDecryptedTrackOffline(userId, trackId, dek) ?: return@withContext null
        writeStreamingTempFile(trackId, extension, plainBytes)
    }

    suspend fun writeStreamingTempFile(
        trackId: String,
        extension: String,
        plainBytes: ByteArray
    ): File = withContext(Dispatchers.IO) {
        val dir = playbackCacheDir()
        val playFile = File(dir, "$trackId.$extension")
        FileOutputStream(playFile).use { it.write(plainBytes) }
        playFile.setLastModified(System.currentTimeMillis())
        prunePlaybackCache(keepFileName = playFile.name)
        playFile
    }

    private fun prunePlaybackCache(keepFileName: String? = null) {
        val dir = playbackCacheDir()
        val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return
        var keptBytes = 0L
        var keptCount = 0
        files.forEach { file ->
            val mustKeep = file.name == keepFileName
            if (mustKeep || (keptCount < MAX_STREAM_CACHE_FILES && keptBytes + file.length() <= MAX_STREAM_CACHE_BYTES)) {
                keptCount++
                keptBytes += file.length()
            } else {
                file.delete()
            }
        }
    }

    suspend fun deleteOfflineTrack(userId: String, trackId: String) = withContext(Dispatchers.IO) {
        encryptedTrackFile(userId, trackId).delete()
        playbackCacheDir().listFiles()?.filter { it.name.startsWith("$trackId.") }?.forEach { it.delete() }
    }

    suspend fun copyOfflineTrackFile(
        userId: String,
        srcTrackId: String,
        dstTrackId: String
    ): Boolean = withContext(Dispatchers.IO) {
        val src = encryptedTrackFile(userId, srcTrackId)
        if (!src.exists() || src.length() == 0L) return@withContext false
        val dst = encryptedTrackFile(userId, dstTrackId)
        src.copyTo(dst, overwrite = true)
        true
    }

    suspend fun exportFolderTreeToSaf(
        targetTreeUri: Uri,
        rootFolderName: String,
        tracksToExport: List<Pair<List<String>, com.example.data.model.DecryptedTrack>>,
        readPlainBytes: suspend (com.example.data.model.DecryptedTrack) -> ByteArray,
        onProgress: (completed: Int, total: Int, title: String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val treeRootDocId = DocumentsContract.getTreeDocumentId(targetTreeUri)
        val treeRootDocUri = DocumentsContract.buildDocumentUriUsingTree(targetTreeUri, treeRootDocId)
        val sanitizedRoot = sanitizeSafName(rootFolderName).ifBlank { "Carpeta_DRIPZ" }
        val baseDirUri = DocumentsContract.createDocument(
            resolver,
            treeRootDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            sanitizedRoot
        ) ?: treeRootDocUri

        val dirUriCache = mutableMapOf<List<String>, Uri>(emptyList<String>() to baseDirUri)

        fun ensureSubdir(pathSegments: List<String>): Uri {
            dirUriCache[pathSegments]?.let { return it }
            var currentPath = emptyList<String>()
            var currentUri = baseDirUri
            pathSegments.forEach { rawSeg ->
                val seg = sanitizeSafName(rawSeg).ifBlank { "Subcarpeta" }
                val nextPath = currentPath + rawSeg
                val cached = dirUriCache[nextPath]
                if (cached != null) {
                    currentUri = cached
                } else {
                    val created = DocumentsContract.createDocument(
                        resolver,
                        currentUri,
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        seg
                    ) ?: currentUri
                    dirUriCache[nextPath] = created
                    currentUri = created
                }
                currentPath = nextPath
            }
            return currentUri
        }

        val usedFileNamesByDir = mutableMapOf<Uri, MutableSet<String>>()
        var exported = 0
        val total = tracksToExport.size
        tracksToExport.forEachIndexed { index, (relPath, track) ->
            onProgress(index, total, track.title)
            val destDirUri = ensureSubdir(relPath)
            val usedSet = usedFileNamesByDir.getOrPut(destDirUri) { mutableSetOf() }
            val safeBase = sanitizeSafName(track.title).ifBlank { "audio_${index + 1}" }
            val ext = track.audioFormat.fileExtension.ifBlank { "mp3" }
            var candidate = "$safeBase.$ext"
            var suffix = 2
            while (!usedSet.add(candidate.lowercase())) {
                candidate = "${safeBase}_$suffix.$ext"
                suffix++
            }

            val plainBytes = readPlainBytes(track)
            val createdFileUri = DocumentsContract.createDocument(
                resolver,
                destDirUri,
                track.mimeType.ifBlank { track.audioFormat.defaultMimeType },
                candidate
            )
            if (createdFileUri != null) {
                resolver.openOutputStream(createdFileUri)?.use { os ->
                    os.write(plainBytes)
                }
                exported++
            }
            onProgress(index + 1, total, track.title)
        }
        exported
    }

    private fun sanitizeSafName(raw: String): String =
        raw.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").take(80)

    suspend fun clearPlaybackCache() = withContext(Dispatchers.IO) {
        playbackCacheDir().listFiles()?.forEach { it.delete() }
    }

    suspend fun clearGuestData(guestUserId: String) = withContext(Dispatchers.IO) {
        userOfflineDir(guestUserId).deleteRecursively()
        File(context.filesDir, "dripz_guest").deleteRecursively()
        playbackCacheDir().listFiles()?.forEach { it.delete() }
    }

    fun readUriDisplayName(uri: Uri): String {
        val resolver = context.contentResolver
        var fileName = "pista_sin_titulo"
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) fileName = cursor.getString(idx) ?: fileName
                }
            }
        } catch (_: Exception) {
        }
        return fileName
    }

    suspend fun readUriDisplayNames(uris: List<Uri>): List<String> = withContext(Dispatchers.IO) {
        uris.map { readUriDisplayName(it) }
    }

    suspend fun collectAudioUrisFromFolderTree(treeUri: Uri): FolderTreeAudioScan = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        var folderName = "Carpeta importada"
        try {
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            resolver.query(
                rootUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { folderName = it }
                    }
                }
            }
        } catch (_: Exception) {
        }

        val collected = mutableListOf<Pair<String, Uri>>()
        val queue = ArrayDeque<String>()
        val visited = HashSet<String>()
        queue.add(rootDocId)
        visited.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        while (queue.isNotEmpty() && collected.size < MAX_FOLDER_SCAN_FILES) {
            val dirDocId = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext() && collected.size < MAX_FOLDER_SCAN_FILES) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                        if (docId.isNullOrBlank()) continue
                        val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null).orEmpty()
                        val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null).orEmpty()

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (visited.add(docId)) {
                                queue.addLast(docId)
                            }
                        } else if (isSupportedAudioEntry(name, mime)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            collected.add(name to docUri)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val sortedUris = collected.sortedBy { it.first.lowercase() }.map { it.second }
        FolderTreeAudioScan(folderName = folderName, audioUris = sortedUris)
    }

    private fun isSupportedAudioEntry(fileName: String, mimeType: String): Boolean {
        if (mimeType.startsWith("audio/")) return true
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_AUDIO_EXTENSIONS
    }

    suspend fun compressCoverUri(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var read: Int
            var total = 0
            while (input.read(chunk).also { read = it } != -1) {
                total += read
                if (total > 12 * 1024 * 1024) break
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: return@withContext null
        compressCoverImageBytes(raw)
    }

    suspend fun readAndParseAudioUri(
        uri: Uri,
        selectedGenre: UrbanGenre = UrbanGenre.DEFAULT,
        customLyrics: String? = null
    ): ParsedAudioFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var fileName = "pista_sin_titulo"
        var declaredSize = -1L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) declaredSize = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }

        val mimeType = resolver.getType(uri) ?: "audio/mpeg"
        val format = AudioFormat.detect(fileName, mimeType)

        val initialCapacity = if (declaredSize in 1L..(200L * 1024L * 1024L)) declaredSize.toInt() else 64 * 1024
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream(initialCapacity)
            val chunk = ByteArray(64 * 1024)
            var read: Int
            while (input.read(chunk).also { read = it } != -1) {
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: error("No se pudo leer el archivo de audio seleccionado")

        require(bytes.isNotEmpty()) { "El archivo de audio está vacío" }

        var title = fileName.substringBeforeLast('.')
        var artist = "Archivo personal"
        var rawGenreTag: String? = null
        var durationMs = 0L
        var bitrateKbps = if (format.isLossless) 1411L else 320L
        var sampleRate = 44100L
        var bitDepth = if (format.isLossless) 24L else 16L
        var coverBytes: ByteArray? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it }
            rawGenreTag = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()?.let { if (it > 0) bitrateKbps = it / 1000L }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                ?.toLongOrNull()?.let { if (it > 0) sampleRate = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                ?.toLongOrNull()?.let { if (it > 0) bitDepth = it }
            retriever.embeddedPicture?.let { rawArt ->
                coverBytes = compressCoverImageBytes(rawArt)
            }
        } catch (_: Exception) {
            // Fallback to file-derived defaults when container omits tags
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val resolvedGenre = GenreMetadataParser.resolve(rawGenreTag, selectedGenre)

        val resolvedLyrics = customLyrics?.trim()?.takeIf { it.isNotEmpty() }
            ?: AudioLyricsExtractor.extractEmbeddedLyrics(bytes)

        ParsedAudioFile(
            title = title.take(80),
            artist = artist.take(80),
            urbanGenre = resolvedGenre,
            audioFormat = format,
            mimeType = mimeType.ifBlank { format.defaultMimeType }.take(64),
            sampleRateHz = sampleRate.coerceIn(0L, 384000L),
            bitDepth = bitDepth.coerceIn(0L, 64L),
            bitrateKbps = bitrateKbps.coerceIn(0L, 20000L),
            durationMs = durationMs.coerceAtLeast(0L),
            bytes = bytes,
            coverBytes = coverBytes,
            lyricsText = resolvedLyrics,
            hasSyncedLyrics = LrcParser.hasSyncedTimestamps(resolvedLyrics)
        )
    }

    fun compressCoverImageBytes(rawBytes: ByteArray): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            if (maxDim <= 0) return null

            var sampleSize = 1
            while (maxDim / sampleSize > 1440) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return null

            val targetMax = 720f
            val scale = targetMax / max(decoded.width, decoded.height).toFloat()
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                ).also { if (it != decoded) decoded.recycle() }
            } else {
                decoded
            }

            var bestBytes: ByteArray? = null
            for (quality in listOf(88, 80, 72, 62, 52)) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val candidate = out.toByteArray()
                if (candidate.size <= 130_000) {
                    bestBytes = candidate
                    break
                }
            }
            scaled.recycle()
            bestBytes
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val MAX_STREAM_CACHE_FILES = 2
        const val MAX_STREAM_CACHE_BYTES = 35L * 1024L * 1024L
        const val MAX_FOLDER_SCAN_FILES = 10_000
        val SUPPORTED_AUDIO_EXTENSIONS = setOf(
            "mp3", "mp4", "m4a", "ec3", "eac3", "flac", "wav",
            "alac", "aiff", "aif", "opus", "aac", "ogg", "wma"
        )
    }

    /**
     * Generates a genuine studio-grade 48kHz PCM WAV audio file when the user explicitly
     * triggers the emulator test-tone importer from the upload modal.
     */
    fun createStudioWavSample(
        title: String = "DRIPZ Studio Reference 48kHz",
        genre: UrbanGenre = UrbanGenre.DEFAULT,
        baseFreqHz: Double = 220.0,
        durationSeconds: Int = 8
    ): ParsedAudioFile {
        val sampleRate = 48_000
        val channels = 1
        val bitsPerSample = 16
        val totalSamples = sampleRate * durationSeconds
        val dataSize = totalSamples * channels * (bitsPerSample / 8)
        val byteBuffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)

        // RIFF WAV header
        byteBuffer.put("RIFF".toByteArray())
        byteBuffer.putInt(36 + dataSize)
        byteBuffer.put("WAVE".toByteArray())
        byteBuffer.put("fmt ".toByteArray())
        byteBuffer.putInt(16)
        byteBuffer.putShort(1) // PCM
        byteBuffer.putShort(channels.toShort())
        byteBuffer.putInt(sampleRate)
        byteBuffer.putInt(sampleRate * channels * (bitsPerSample / 8))
        byteBuffer.putShort((channels * (bitsPerSample / 8)).toShort())
        byteBuffer.putShort(bitsPerSample.toShort())
        byteBuffer.put("data".toByteArray())
        byteBuffer.putInt(dataSize)

        // Warm harmonic ambient chord progression
        val ratios = listOf(1.0, 1.25, 1.5, 1.875)
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val envelope = when {
                t < 0.25 -> t / 0.25
                t > durationSeconds - 0.6 -> ((durationSeconds - t) / 0.6).coerceAtLeast(0.0)
                else -> 1.0
            }
            var sample = 0.0
            ratios.forEachIndexed { idx, ratio ->
                val lfo = 0.7 + 0.3 * sin(2.0 * PI * (0.35 + idx * 0.15) * t)
                sample += sin(2.0 * PI * (baseFreqHz * ratio) * t) * lfo
            }
            val normalized = ((sample / ratios.size) * envelope * 0.55 * Short.MAX_VALUE)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            byteBuffer.putShort(normalized.toShort())
        }

        val sampleLrc = """
            [00:00.20]DRIPZ Studio Master · ${genre.label} 48kHz
            [00:02.40]Cifrado AES-256-GCM en tu nube personal
            [00:04.80]Motor espacial Dolby Atmos 3D activo
            [00:06.60]Todos los géneros y subgéneros · Hi-Fi
        """.trimIndent()

        return ParsedAudioFile(
            title = title,
            artist = "DRIPZ Reference Master",
            urbanGenre = genre,
            audioFormat = AudioFormat.WAV,
            mimeType = "audio/wav",
            sampleRateHz = sampleRate.toLong(),
            bitDepth = bitsPerSample.toLong(),
            bitrateKbps = 768L,
            durationMs = durationSeconds * 1000L,
            bytes = byteBuffer.array(),
            lyricsText = sampleLrc,
            hasSyncedLyrics = true
        )
    }
}
