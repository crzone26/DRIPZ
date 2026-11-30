package com.example.data.local

import android.content.Context
import android.os.Build
import com.example.crypto.DripzCryptoEngine
import com.example.data.model.AudioTrack
import com.example.data.model.DevicePlatform
import com.example.data.model.EncryptedPlaylist
import com.example.data.model.FolderColorToken
import com.example.data.model.FolderIconKey
import com.example.data.model.LrcParser
import com.example.data.model.SyncStatus
import com.example.data.model.SyncedDevice
import com.example.data.model.UrbanGenre
import com.example.data.model.VaultFolder
import com.example.data.model.VaultProfile
import com.example.data.remote.DripzLibraryRepository
import com.example.data.remote.VaultRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.UUID
import javax.crypto.SecretKey

class LocalGuestRepository(
    private val context: Context,
    private val offlineStorage: OfflineVaultStorage
) : DripzLibraryRepository {

    override val isCloudBacked: Boolean = false

    private val mutex = Mutex()
    private val storeFile = File(context.filesDir, "dripz_guest/library.json").apply {
        parentFile?.mkdirs()
    }

    private data class GuestLibrarySnapshot(
        val profile: VaultProfile? = null,
        val folders: List<VaultFolder> = emptyList(),
        val tracks: List<AudioTrack> = emptyList(),
        val playlists: List<EncryptedPlaylist> = emptyList(),
        val devices: List<SyncedDevice> = emptyList()
    )

    private val snapshot = loadFromDisk()
    private val profileFlow = MutableStateFlow(snapshot.profile)
    private val foldersFlow = MutableStateFlow(snapshot.folders)
    private val tracksFlow = MutableStateFlow(snapshot.tracks)
    private val playlistsFlow = MutableStateFlow(snapshot.playlists)
    private val devicesFlow = MutableStateFlow(snapshot.devices)

    override fun observeVaultProfile(userId: String): Flow<VaultProfile?> = profileFlow
    override fun observeFolders(userId: String): Flow<List<VaultFolder>> = foldersFlow
    override fun observeTracks(userId: String): Flow<List<AudioTrack>> = tracksFlow
    override fun observeDevices(userId: String): Flow<List<SyncedDevice>> = devicesFlow
    override fun observePlaylists(userId: String): Flow<List<EncryptedPlaylist>> = playlistsFlow

    override suspend fun createVaultProfile(
        userId: String,
        displayName: String,
        username: String,
        recoveryEmail: String,
        saltB64: String,
        verifierB64: String,
        iterations: Int
    ): Result<Unit> = runCatching {
        mutex.withLock {
            val cleanUser = username.trim().removePrefix("@").ifBlank { "invitado" }
            val now = Timestamp.now()
            val prof = VaultProfile(
                id = userId,
                userId = userId,
                displayName = displayName.trim().ifBlank { "Invitado DRIPZ" }.take(80),
                username = cleanUser.take(40),
                recoveryEmail = recoveryEmail.trim().take(120),
                vaultSaltB64 = saltB64,
                vaultVerifierB64 = verifierB64,
                kdfIterations = iterations.toLong(),
                encryptionAlgo = "AES-256-GCM",
                totalBytesUsed = tracksFlow.value.sumOf { it.originalSizeBytes },
                createdAt = now,
                updatedAt = now
            )
            profileFlow.value = prof
            persistToDisk()
        }
    }

    override suspend fun updateProfileAccountInfo(
        userId: String,
        displayName: String?,
        username: String,
        recoveryEmail: String
    ): Result<Unit> = runCatching {
        mutex.withLock {
            val cleanUser = username.trim().removePrefix("@")
            require(cleanUser.isEmpty() || VaultRepository.USERNAME_REGEX.matches(cleanUser)) {
                "El usuario debe tener 3-30 caracteres sin espacios (letras, números, ., _, -)."
            }
            val current = profileFlow.value ?: error("Perfil local no encontrado")
            profileFlow.value = current.copy(
                displayName = displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(80) ?: current.displayName,
                username = cleanUser.take(40),
                recoveryEmail = recoveryEmail.trim().take(120),
                updatedAt = Timestamp.now()
            )
            persistToDisk()
        }
    }

    override suspend fun createFolder(
        userId: String,
        plainName: String,
        colorToken: FolderColorToken,
        iconKey: FolderIconKey,
        masterKey: SecretKey,
        parentFolderId: String
    ): Result<String> = runCatching {
        val trimmed = plainName.trim().take(60)
        require(trimmed.isNotEmpty()) { "El nombre de la carpeta no puede estar vacío" }
        val folderId = "fld_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val cipherName = DripzCryptoEngine.encryptText(trimmed, masterKey)
        val now = Timestamp.now()
        mutex.withLock {
            val newFolder = VaultFolder(
                id = folderId,
                userId = userId,
                cipherNameB64 = cipherName,
                colorToken = colorToken.name,
                iconKey = iconKey.name,
                parentFolderId = parentFolderId.take(128),
                trackCount = 0L,
                createdAt = now,
                updatedAt = now
            )
            foldersFlow.value = foldersFlow.value + newFolder
            persistToDisk()
        }
        folderId
    }

    override suspend fun renameFolder(
        userId: String,
        folderId: String,
        newName: String,
        colorToken: FolderColorToken,
        iconKey: FolderIconKey,
        masterKey: SecretKey
    ): Result<Unit> = runCatching {
        val trimmed = newName.trim().take(60)
        require(trimmed.isNotEmpty()) { "El nombre no puede estar vacío" }
        val cipherName = DripzCryptoEngine.encryptText(trimmed, masterKey)
        mutex.withLock {
            foldersFlow.value = foldersFlow.value.map {
                if (it.id == folderId) {
                    it.copy(
                        cipherNameB64 = cipherName,
                        colorToken = colorToken.name,
                        iconKey = iconKey.name,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
            persistToDisk()
        }
    }

    override suspend fun moveFolder(
        userId: String,
        folderId: String,
        newParentFolderId: String
    ): Result<Unit> = runCatching {
        val targetParent = newParentFolderId.take(128)
        require(folderId != targetParent) { "No puedes mover una carpeta dentro de sí misma." }
        mutex.withLock {
            val allFolders = foldersFlow.value
            val byId = allFolders.associateBy { it.id }
            if (targetParent.isNotBlank()) {
                require(targetParent in byId) { "La carpeta destino no existe." }
                var cursor: String? = targetParent
                var steps = 0
                while (!cursor.isNullOrBlank() && steps <= allFolders.size) {
                    if (cursor == folderId) {
                        error("No puedes mover una carpeta dentro de una de sus subcarpetas.")
                    }
                    cursor = byId[cursor]?.parentFolderId
                    steps++
                }
            }
            val now = Timestamp.now()
            foldersFlow.value = allFolders.map {
                if (it.id == folderId) it.copy(parentFolderId = targetParent, updatedAt = now) else it
            }
            persistToDisk()
        }
    }

    override suspend fun copyFolder(
        userId: String,
        sourceFolderId: String,
        targetParentFolderId: String,
        newName: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit
    ): Result<String> = runCatching {
        val cleanName = newName.trim().take(60)
        require(cleanName.isNotEmpty()) { "El nombre de la copia no puede estar vacío." }

        onProgress(0.1f)
        val snapshotFolders = foldersFlow.value
        val snapshotTracks = tracksFlow.value
        val sourceRoot = snapshotFolders.firstOrNull { it.id == sourceFolderId }
            ?: error("Carpeta de origen no encontrada.")
        val targetParent = targetParentFolderId.take(128)
        if (targetParent.isNotBlank()) {
            require(snapshotFolders.any { it.id == targetParent }) { "La carpeta destino no existe." }
        }

        val subtreeFolders = mutableListOf<VaultFolder>()
        val queue = ArrayDeque<VaultFolder>()
        val visited = HashSet<String>()
        queue.add(sourceRoot)
        visited.add(sourceRoot.id)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            subtreeFolders.add(cur)
            snapshotFolders.filter { it.parentFolderId == cur.id }.forEach { child ->
                if (visited.add(child.id)) queue.addLast(child)
            }
        }
        val subtreeIds = subtreeFolders.map { it.id }.toSet()
        val tracksToCopy = snapshotTracks.filter { it.folderId in subtreeIds }

        val idMap = HashMap<String, String>(subtreeFolders.size)
        subtreeFolders.forEach { old ->
            idMap[old.id] = "fld_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        }

        val now = Timestamp.now()
        val newFolders = subtreeFolders.map { old ->
            val newId = idMap.getValue(old.id)
            val newParent = if (old.id == sourceRoot.id) targetParent else (idMap[old.parentFolderId] ?: "")
            val cipherName = if (old.id == sourceRoot.id) {
                DripzCryptoEngine.encryptText(cleanName, masterKey)
            } else {
                old.cipherNameB64
            }
            old.copy(
                id = newId,
                cipherNameB64 = cipherName,
                parentFolderId = newParent,
                trackCount = tracksToCopy.count { it.folderId == old.id }.toLong(),
                createdAt = now,
                updatedAt = now
            )
        }

        val total = tracksToCopy.size.coerceAtLeast(1)
        val newTracks = mutableListOf<AudioTrack>()
        tracksToCopy.forEachIndexed { idx, src ->
            val newTrackId = "trk_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val destFolderId = idMap[src.folderId] ?: idMap.getValue(sourceRoot.id)
            offlineStorage.copyOfflineTrackFile(userId, src.id, newTrackId)
            newTracks.add(
                src.copy(
                    id = newTrackId,
                    folderId = destFolderId,
                    createdAt = now,
                    updatedAt = now
                )
            )
            onProgress(0.15f + 0.80f * ((idx + 1).toFloat() / total))
        }

        val copiedBytes = newTracks.sumOf { it.originalSizeBytes }
        mutex.withLock {
            foldersFlow.value = foldersFlow.value + newFolders
            tracksFlow.value = tracksFlow.value + newTracks
            profileFlow.value = profileFlow.value?.let {
                it.copy(
                    totalBytesUsed = it.totalBytesUsed + copiedBytes,
                    updatedAt = now
                )
            }
            persistToDisk()
        }
        onProgress(1f)
        idMap.getValue(sourceRoot.id)
    }

    override suspend fun deleteFolder(userId: String, folderId: String): Result<Unit> = runCatching {
        mutex.withLock {
            val now = Timestamp.now()
            val deletedParentId = foldersFlow.value.firstOrNull { it.id == folderId }?.parentFolderId.orEmpty()
            tracksFlow.value = tracksFlow.value.map {
                if (it.folderId == folderId) it.copy(folderId = deletedParentId, updatedAt = now) else it
            }
            foldersFlow.value = foldersFlow.value
                .filterNot { it.id == folderId }
                .map {
                    if (it.parentFolderId == folderId) it.copy(parentFolderId = deletedParentId, updatedAt = now) else it
                }
            persistToDisk()
        }
    }

    override suspend fun uploadEncryptedTrack(
        userId: String,
        parsed: ParsedAudioFile,
        folderId: String,
        deviceId: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit
    ): Result<String> = runCatching {
        val trackId = "trk_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        onProgress(0.10f)
        val dek = DripzCryptoEngine.generateTrackDek()
        val wrappedDek = DripzCryptoEngine.wrapDek(dek, masterKey)
        val cipherTitle = DripzCryptoEngine.encryptText(parsed.title, masterKey)
        val cipherArtist = DripzCryptoEngine.encryptText(parsed.artist, masterKey)
        val cipherCoverB64 = parsed.coverBytes?.let { DripzCryptoEngine.encryptBytesToB64(it, dek) }.orEmpty()
        val cipherLyricsB64 = parsed.lyricsText.trim()
            .take(40_000)
            .takeIf { it.isNotEmpty() }
            ?.let { DripzCryptoEngine.encryptBytesToB64(it.toByteArray(Charsets.UTF_8), dek) }
            .orEmpty()
        val sha256Hex = withContext(Dispatchers.Default) {
            DripzCryptoEngine.sha256Hex(parsed.bytes)
        }
        onProgress(0.45f)
        offlineStorage.saveEncryptedTrackOffline(userId, trackId, parsed.bytes, dek)
        onProgress(0.85f)

        val now = Timestamp.now()
        mutex.withLock {
            val newTrack = AudioTrack(
                id = trackId,
                userId = userId,
                folderId = folderId,
                cipherTitleB64 = cipherTitle,
                cipherArtistB64 = cipherArtist,
                cipherCoverB64 = cipherCoverB64,
                cipherLyricsB64 = cipherLyricsB64,
                hasSyncedLyrics = cipherLyricsB64.isNotEmpty() && parsed.hasSyncedLyrics,
                urbanGenre = parsed.urbanGenre.name,
                wrappedDekB64 = wrappedDek,
                audioFormat = parsed.audioFormat.name,
                mimeType = parsed.mimeType,
                sampleRateHz = parsed.sampleRateHz,
                bitDepth = parsed.bitDepth,
                bitrateKbps = parsed.bitrateKbps,
                durationMs = parsed.durationMs,
                originalSizeBytes = parsed.bytes.size.toLong(),
                chunkCount = 0L,
                sha256Hex = sha256Hex,
                favorite = false,
                cloudSynced = false,
                spatialAudio = parsed.audioFormat.isSpatial,
                uploadedFromDeviceId = deviceId,
                createdAt = now,
                updatedAt = now
            )
            tracksFlow.value = tracksFlow.value + newTrack
            if (folderId.isNotBlank()) {
                foldersFlow.value = foldersFlow.value.map {
                    if (it.id == folderId) it.copy(trackCount = it.trackCount + 1L, updatedAt = now) else it
                }
            }
            profileFlow.value = profileFlow.value?.let {
                it.copy(
                    totalBytesUsed = it.totalBytesUsed + parsed.bytes.size.toLong(),
                    updatedAt = now
                )
            }
            persistToDisk()
        }
        onProgress(1f)
        trackId
    }

    override suspend fun streamTrackPlainBytes(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey
    ): Result<ByteArray> = runCatching {
        val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)
        offlineStorage.readDecryptedTrackOffline(userId, trackId, dek)
            ?: error("Archivo de invitado no encontrado en el dispositivo")
    }

    override suspend fun downloadTrackForOffline(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit
    ): Result<Unit> = runCatching {
        onProgress(1f)
    }

    override suspend fun exportDecryptedTrack(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey,
        outputStream: OutputStream
    ): Result<Unit> = runCatching {
        val plain = streamTrackPlainBytes(userId, trackId, wrappedDekB64, masterKey).getOrThrow()
        withContext(Dispatchers.IO) {
            outputStream.use { it.write(plain) }
        }
    }

    override suspend fun toggleFavorite(userId: String, trackId: String, newFavorite: Boolean): Result<Unit> = runCatching {
        mutex.withLock {
            tracksFlow.value = tracksFlow.value.map {
                if (it.id == trackId) it.copy(favorite = newFavorite, updatedAt = Timestamp.now()) else it
            }
            persistToDisk()
        }
    }

    override suspend fun renameTrack(
        userId: String,
        trackId: String,
        newTitle: String,
        newArtist: String,
        masterKey: SecretKey
    ): Result<Unit> = runCatching {
        val cleanTitle = newTitle.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "El nombre del archivo no puede estar vacío" }
        val cleanArtist = newArtist.trim().ifBlank { "Archivo personal" }.take(80)
        val cipherTitle = DripzCryptoEngine.encryptText(cleanTitle, masterKey)
        val cipherArtist = DripzCryptoEngine.encryptText(cleanArtist, masterKey)
        mutex.withLock {
            tracksFlow.value = tracksFlow.value.map {
                if (it.id == trackId) {
                    it.copy(
                        cipherTitleB64 = cipherTitle,
                        cipherArtistB64 = cipherArtist,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
            persistToDisk()
        }
    }

    override suspend fun updateTrackTagsAndCover(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        newTitle: String,
        newArtist: String,
        newGenre: UrbanGenre,
        newCoverBytes: ByteArray?,
        clearCover: Boolean,
        masterKey: SecretKey
    ): Result<Unit> = runCatching {
        val cleanTitle = newTitle.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "El título no puede estar vacío" }
        val cleanArtist = newArtist.trim().ifBlank { "Archivo personal" }.take(80)
        val cipherTitle = DripzCryptoEngine.encryptText(cleanTitle, masterKey)
        val cipherArtist = DripzCryptoEngine.encryptText(cleanArtist, masterKey)
        val encryptedCoverB64 = when {
            clearCover -> ""
            newCoverBytes != null -> {
                val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)
                DripzCryptoEngine.encryptBytesToB64(newCoverBytes, dek)
            }
            else -> null
        }

        mutex.withLock {
            tracksFlow.value = tracksFlow.value.map {
                if (it.id == trackId) {
                    it.copy(
                        cipherTitleB64 = cipherTitle,
                        cipherArtistB64 = cipherArtist,
                        urbanGenre = newGenre.name,
                        cipherCoverB64 = encryptedCoverB64 ?: it.cipherCoverB64,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
            persistToDisk()
        }
    }

    override suspend fun updateTrackLyrics(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        lyricsText: String,
        masterKey: SecretKey
    ): Result<Unit> = runCatching {
        val clean = lyricsText.trim().take(40_000)
        val cipherLyricsB64 = if (clean.isNotEmpty()) {
            val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)
            DripzCryptoEngine.encryptBytesToB64(clean.toByteArray(Charsets.UTF_8), dek)
        } else {
            ""
        }
        val hasSynced = clean.isNotEmpty() && LrcParser.hasSyncedTimestamps(clean)
        mutex.withLock {
            tracksFlow.value = tracksFlow.value.map {
                if (it.id == trackId) {
                    it.copy(
                        cipherLyricsB64 = cipherLyricsB64,
                        hasSyncedLyrics = hasSynced,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
            persistToDisk()
        }
    }

    override suspend fun moveTrackToFolder(
        userId: String,
        trackId: String,
        oldFolderId: String,
        newFolderId: String
    ): Result<Unit> = runCatching {
        val now = Timestamp.now()
        mutex.withLock {
            tracksFlow.value = tracksFlow.value.map {
                if (it.id == trackId) it.copy(folderId = newFolderId.take(128), updatedAt = now) else it
            }
            foldersFlow.value = foldersFlow.value.map { fld ->
                when (fld.id) {
                    oldFolderId -> fld.copy(trackCount = (fld.trackCount - 1L).coerceAtLeast(0L), updatedAt = now)
                    newFolderId -> fld.copy(trackCount = fld.trackCount + 1L, updatedAt = now)
                    else -> fld
                }
            }
            persistToDisk()
        }
    }

    override suspend fun deleteTrack(
        userId: String,
        trackId: String,
        folderId: String,
        originalSizeBytes: Long
    ): Result<Unit> = runCatching {
        offlineStorage.deleteOfflineTrack(userId, trackId)
        val now = Timestamp.now()
        mutex.withLock {
            tracksFlow.value = tracksFlow.value.filterNot { it.id == trackId }
            if (folderId.isNotBlank()) {
                foldersFlow.value = foldersFlow.value.map {
                    if (it.id == folderId) it.copy(trackCount = (it.trackCount - 1L).coerceAtLeast(0L), updatedAt = now) else it
                }
            }
            profileFlow.value = profileFlow.value?.let {
                it.copy(
                    totalBytesUsed = (it.totalBytesUsed - originalSizeBytes).coerceAtLeast(0L),
                    updatedAt = now
                )
            }
            persistToDisk()
        }
    }

    override suspend fun registerOrHeartbeatDevice(
        userId: String,
        deviceId: String,
        keyFingerprint: String,
        offlineTracksCount: Long,
        platform: DevicePlatform,
        customName: String?
    ): Result<Unit> = runCatching {
        val name = customName?.trim()?.take(80)
            ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(80)
        val now = Timestamp.now()
        mutex.withLock {
            val existing = devicesFlow.value.firstOrNull { it.id == deviceId }
            val updated = if (existing != null) {
                devicesFlow.value.map {
                    if (it.id == deviceId) {
                        it.copy(
                            deviceName = name,
                            keyFingerprint = keyFingerprint,
                            offlineTracksCount = offlineTracksCount,
                            syncStatus = SyncStatus.OFFLINE.name,
                            lastSyncAt = now
                        )
                    } else it
                }
            } else {
                devicesFlow.value + SyncedDevice(
                    id = deviceId,
                    userId = userId,
                    deviceName = name,
                    platform = platform.name,
                    appVersion = "1.0.0",
                    keyFingerprint = keyFingerprint,
                    offlineTracksCount = offlineTracksCount,
                    syncStatus = SyncStatus.OFFLINE.name,
                    lastSyncAt = now,
                    createdAt = now
                )
            }
            devicesFlow.value = updated
            persistToDisk()
        }
    }

    override suspend fun removeDevice(userId: String, deviceId: String): Result<Unit> = runCatching {
        mutex.withLock {
            devicesFlow.value = devicesFlow.value.filterNot { it.id == deviceId }
            persistToDisk()
        }
    }

    override suspend fun createPlaylist(
        userId: String,
        plainName: String,
        initialTrackIds: List<String>,
        dolbyAtmosEnabled: Boolean,
        masterKey: SecretKey
    ): Result<String> = runCatching {
        val trimmed = plainName.trim().take(60)
        require(trimmed.isNotEmpty()) { "El nombre de la playlist no puede estar vacío" }
        val playlistId = "ply_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val cipherName = DripzCryptoEngine.encryptText(trimmed, masterKey)
        val now = Timestamp.now()
        mutex.withLock {
            playlistsFlow.value = playlistsFlow.value + EncryptedPlaylist(
                id = playlistId,
                userId = userId,
                cipherNameB64 = cipherName,
                trackIds = initialTrackIds.distinct().take(200),
                dolbyAtmosEnabled = dolbyAtmosEnabled,
                createdAt = now,
                updatedAt = now
            )
            persistToDisk()
        }
        playlistId
    }

    override suspend fun updatePlaylistTracks(
        userId: String,
        playlistId: String,
        trackIds: List<String>
    ): Result<Unit> = runCatching {
        mutex.withLock {
            playlistsFlow.value = playlistsFlow.value.map {
                if (it.id == playlistId) it.copy(trackIds = trackIds.distinct().take(200), updatedAt = Timestamp.now()) else it
            }
            persistToDisk()
        }
    }

    override suspend fun updatePlaylistDolbyAtmos(
        userId: String,
        playlistId: String,
        dolbyAtmosEnabled: Boolean
    ): Result<Unit> = runCatching {
        mutex.withLock {
            playlistsFlow.value = playlistsFlow.value.map {
                if (it.id == playlistId) it.copy(dolbyAtmosEnabled = dolbyAtmosEnabled, updatedAt = Timestamp.now()) else it
            }
            persistToDisk()
        }
    }

    override suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> = runCatching {
        mutex.withLock {
            playlistsFlow.value = playlistsFlow.value.filterNot { it.id == playlistId }
            persistToDisk()
        }
    }

    private fun loadFromDisk(): GuestLibrarySnapshot {
        if (!storeFile.exists()) return GuestLibrarySnapshot()
        return try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val profObj = root.optJSONObject("profile")
            val profile = profObj?.let { p ->
                VaultProfile(
                    id = p.optString("id"),
                    userId = p.optString("userId"),
                    displayName = p.optString("displayName"),
                    username = p.optString("username"),
                    recoveryEmail = p.optString("recoveryEmail"),
                    vaultSaltB64 = p.optString("vaultSaltB64"),
                    vaultVerifierB64 = p.optString("vaultVerifierB64"),
                    kdfIterations = p.optLong("kdfIterations", DripzCryptoEngine.DEFAULT_KDF_ITERATIONS.toLong()),
                    encryptionAlgo = p.optString("encryptionAlgo", "AES-256-GCM"),
                    totalBytesUsed = p.optLong("totalBytesUsed", 0L),
                    createdAt = Timestamp(p.optLong("createdSec", 0L), 0),
                    updatedAt = Timestamp(p.optLong("updatedSec", 0L), 0)
                )
            }

            val folders = buildList {
                val arr = root.optJSONArray("folders") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        VaultFolder(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            cipherNameB64 = o.optString("cipherNameB64"),
                            colorToken = o.optString("colorToken"),
                            iconKey = o.optString("iconKey"),
                            parentFolderId = o.optString("parentFolderId"),
                            trackCount = o.optLong("trackCount"),
                            createdAt = Timestamp(o.optLong("createdSec", 0L), 0),
                            updatedAt = Timestamp(o.optLong("updatedSec", 0L), 0)
                        )
                    )
                }
            }

            val tracks = buildList {
                val arr = root.optJSONArray("tracks") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        AudioTrack(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            folderId = o.optString("folderId"),
                            cipherTitleB64 = o.optString("cipherTitleB64"),
                            cipherArtistB64 = o.optString("cipherArtistB64"),
                            cipherCoverB64 = o.optString("cipherCoverB64"),
                            cipherLyricsB64 = o.optString("cipherLyricsB64"),
                            hasSyncedLyrics = o.optBoolean("hasSyncedLyrics"),
                            urbanGenre = o.optString("urbanGenre"),
                            wrappedDekB64 = o.optString("wrappedDekB64"),
                            audioFormat = o.optString("audioFormat"),
                            mimeType = o.optString("mimeType"),
                            sampleRateHz = o.optLong("sampleRateHz"),
                            bitDepth = o.optLong("bitDepth"),
                            bitrateKbps = o.optLong("bitrateKbps"),
                            durationMs = o.optLong("durationMs"),
                            originalSizeBytes = o.optLong("originalSizeBytes"),
                            chunkCount = o.optLong("chunkCount"),
                            sha256Hex = o.optString("sha256Hex"),
                            favorite = o.optBoolean("favorite"),
                            cloudSynced = o.optBoolean("cloudSynced"),
                            spatialAudio = o.optBoolean("spatialAudio"),
                            uploadedFromDeviceId = o.optString("uploadedFromDeviceId"),
                            createdAt = Timestamp(o.optLong("createdSec", 0L), 0),
                            updatedAt = Timestamp(o.optLong("updatedSec", 0L), 0)
                        )
                    )
                }
            }

            val playlists = buildList {
                val arr = root.optJSONArray("playlists") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val idsArr = o.optJSONArray("trackIds") ?: JSONArray()
                    val ids = (0 until idsArr.length()).map { idx -> idsArr.getString(idx) }
                    add(
                        EncryptedPlaylist(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            cipherNameB64 = o.optString("cipherNameB64"),
                            trackIds = ids,
                            dolbyAtmosEnabled = o.optBoolean("dolbyAtmosEnabled", true),
                            createdAt = Timestamp(o.optLong("createdSec", 0L), 0),
                            updatedAt = Timestamp(o.optLong("updatedSec", 0L), 0)
                        )
                    )
                }
            }

            val devices = buildList {
                val arr = root.optJSONArray("devices") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SyncedDevice(
                            id = o.optString("id"),
                            userId = o.optString("userId"),
                            deviceName = o.optString("deviceName"),
                            platform = o.optString("platform"),
                            appVersion = o.optString("appVersion"),
                            keyFingerprint = o.optString("keyFingerprint"),
                            offlineTracksCount = o.optLong("offlineTracksCount"),
                            syncStatus = o.optString("syncStatus"),
                            lastSyncAt = Timestamp(o.optLong("lastSyncSec", 0L), 0),
                            createdAt = Timestamp(o.optLong("createdSec", 0L), 0)
                        )
                    )
                }
            }

            GuestLibrarySnapshot(profile, folders, tracks, playlists, devices)
        } catch (_: Exception) {
            GuestLibrarySnapshot()
        }
    }

    private fun persistToDisk() {
        val root = JSONObject()
        profileFlow.value?.let { p ->
            root.put(
                "profile",
                JSONObject().apply {
                    put("id", p.id)
                    put("userId", p.userId)
                    put("displayName", p.displayName)
                    put("username", p.username)
                    put("recoveryEmail", p.recoveryEmail)
                    put("vaultSaltB64", p.vaultSaltB64)
                    put("vaultVerifierB64", p.vaultVerifierB64)
                    put("kdfIterations", p.kdfIterations)
                    put("encryptionAlgo", p.encryptionAlgo)
                    put("totalBytesUsed", p.totalBytesUsed)
                    put("createdSec", p.createdAt?.seconds ?: 0L)
                    put("updatedSec", p.updatedAt?.seconds ?: 0L)
                }
            )
        }

        val foldersArr = JSONArray()
        foldersFlow.value.forEach { f ->
            foldersArr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("userId", f.userId)
                    put("cipherNameB64", f.cipherNameB64)
                    put("colorToken", f.colorToken)
                    put("iconKey", f.iconKey)
                    put("parentFolderId", f.parentFolderId)
                    put("trackCount", f.trackCount)
                    put("createdSec", f.createdAt?.seconds ?: 0L)
                    put("updatedSec", f.updatedAt?.seconds ?: 0L)
                }
            )
        }
        root.put("folders", foldersArr)

        val tracksArr = JSONArray()
        tracksFlow.value.forEach { t ->
            tracksArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("userId", t.userId)
                    put("folderId", t.folderId)
                    put("cipherTitleB64", t.cipherTitleB64)
                    put("cipherArtistB64", t.cipherArtistB64)
                    put("cipherCoverB64", t.cipherCoverB64)
                    put("cipherLyricsB64", t.cipherLyricsB64)
                    put("hasSyncedLyrics", t.hasSyncedLyrics)
                    put("urbanGenre", t.urbanGenre)
                    put("wrappedDekB64", t.wrappedDekB64)
                    put("audioFormat", t.audioFormat)
                    put("mimeType", t.mimeType)
                    put("sampleRateHz", t.sampleRateHz)
                    put("bitDepth", t.bitDepth)
                    put("bitrateKbps", t.bitrateKbps)
                    put("durationMs", t.durationMs)
                    put("originalSizeBytes", t.originalSizeBytes)
                    put("chunkCount", t.chunkCount)
                    put("sha256Hex", t.sha256Hex)
                    put("favorite", t.favorite)
                    put("cloudSynced", t.cloudSynced)
                    put("spatialAudio", t.spatialAudio)
                    put("uploadedFromDeviceId", t.uploadedFromDeviceId)
                    put("createdSec", t.createdAt?.seconds ?: 0L)
                    put("updatedSec", t.updatedAt?.seconds ?: 0L)
                }
            )
        }
        root.put("tracks", tracksArr)

        val playlistsArr = JSONArray()
        playlistsFlow.value.forEach { pl ->
            playlistsArr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("userId", pl.userId)
                    put("cipherNameB64", pl.cipherNameB64)
                    put("trackIds", JSONArray(pl.trackIds))
                    put("dolbyAtmosEnabled", pl.dolbyAtmosEnabled)
                    put("createdSec", pl.createdAt?.seconds ?: 0L)
                    put("updatedSec", pl.updatedAt?.seconds ?: 0L)
                }
            )
        }
        root.put("playlists", playlistsArr)

        val devicesArr = JSONArray()
        devicesFlow.value.forEach { d ->
            devicesArr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("userId", d.userId)
                    put("deviceName", d.deviceName)
                    put("platform", d.platform)
                    put("appVersion", d.appVersion)
                    put("keyFingerprint", d.keyFingerprint)
                    put("offlineTracksCount", d.offlineTracksCount)
                    put("syncStatus", d.syncStatus)
                    put("lastSyncSec", d.lastSyncAt?.seconds ?: 0L)
                    put("createdSec", d.createdAt?.seconds ?: 0L)
                }
            )
        }
        root.put("devices", devicesArr)

        storeFile.parentFile?.mkdirs()
        storeFile.writeText(root.toString(), Charsets.UTF_8)
    }

    companion object {
        const val GUEST_USER_ID = "guest_local"
    }
}
