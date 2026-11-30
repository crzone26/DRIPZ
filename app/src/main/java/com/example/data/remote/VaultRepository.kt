package com.example.data.remote

import android.os.Build
import com.example.crypto.DripzCryptoEngine
import com.example.data.local.OfflineVaultStorage
import com.example.data.local.ParsedAudioFile
import com.example.data.model.AudioTrack
import com.example.data.model.DevicePlatform
import com.example.data.model.EncryptedChunk
import com.example.data.model.EncryptedPlaylist
import com.example.data.model.FolderColorToken
import com.example.data.model.FolderIconKey
import com.example.data.model.LrcParser
import com.example.data.model.SyncStatus
import com.example.data.model.SyncedDevice
import com.example.data.model.UrbanGenre
import com.example.data.model.VaultFolder
import com.example.data.model.VaultProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.SecretKey

class VaultRepository(
    private val db: FirebaseFirestore,
    private val offlineStorage: OfflineVaultStorage,
    private val auth: FirebaseAuth = Firebase.auth
) : DripzLibraryRepository {
    override val isCloudBacked: Boolean = true

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google antes de acceder a tu nube DRIPZ.")

    private fun userDocRef(uid: String) = db.collection("users").document(uid)

    override fun observeVaultProfile(userId: String): Flow<VaultProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuario autenticado no coincide" }
        val path = "users/$uid"
        emitAll(
            userDocRef(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            VaultProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    rethrowOrHandle(error, OperationType.GET, path, uid)
                }
        )
    }

    override fun observeFolders(userId: String): Flow<List<VaultFolder>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuario autenticado no coincide" }
        val path = "users/$uid/folders"
        emitAll(
            userDocRef(uid).collection("folders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VaultFolder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowOrHandle(error, OperationType.LIST, path, uid)
                }
        )
    }

    override fun observeTracks(userId: String): Flow<List<AudioTrack>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuario autenticado no coincide" }
        val path = "users/$uid/tracks"
        emitAll(
            userDocRef(uid).collection("tracks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AudioTrack::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowOrHandle(error, OperationType.LIST, path, uid)
                }
        )
    }

    override fun observeDevices(userId: String): Flow<List<SyncedDevice>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuario autenticado no coincide" }
        val path = "users/$uid/devices"
        emitAll(
            userDocRef(uid).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowOrHandle(error, OperationType.LIST, path, uid)
                }
        )
    }

    override fun observePlaylists(userId: String): Flow<List<EncryptedPlaylist>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuario autenticado no coincide" }
        val path = "users/$uid/playlists"
        emitAll(
            userDocRef(uid).collection("playlists")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EncryptedPlaylist::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    rethrowOrHandle(error, OperationType.LIST, path, uid)
                }
        )
    }

    private fun rethrowOrHandle(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    override suspend fun createVaultProfile(
        userId: String,
        displayName: String,
        username: String,
        recoveryEmail: String,
        saltB64: String,
        verifierB64: String,
        iterations: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanUsername = username.trim().removePrefix("@")
            require(cleanUsername.isEmpty() || USERNAME_REGEX.matches(cleanUsername)) {
                "El usuario debe tener 3-30 caracteres sin espacios (letras, números, ., _, -)."
            }
            val payload = mapOf(
                "userId" to uid,
                "displayName" to displayName.trim().ifBlank { cleanUsername.ifBlank { "Usuario DRIPZ" } }.take(80),
                "username" to cleanUsername.take(40),
                "recoveryEmail" to recoveryEmail.trim().take(120),
                "vaultSaltB64" to saltB64,
                "vaultVerifierB64" to verifierB64,
                "kdfIterations" to iterations.toLong(),
                "encryptionAlgo" to "AES-256-GCM",
                "totalBytesUsed" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDocRef(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfileAccountInfo(
        userId: String,
        displayName: String?,
        username: String,
        recoveryEmail: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanUsername = username.trim().removePrefix("@")
            require(cleanUsername.isEmpty() || USERNAME_REGEX.matches(cleanUsername)) {
                "El usuario debe tener 3-30 caracteres sin espacios (letras, números, ., _, -)."
            }
            val updates = mutableMapOf<String, Any>(
                "username" to cleanUsername.take(40),
                "recoveryEmail" to recoveryEmail.trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.trim()?.takeIf { it.isNotEmpty() }?.let {
                updates["displayName"] = it.take(80)
            }
            userDocRef(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun createFolder(
        userId: String,
        plainName: String,
        colorToken: FolderColorToken,
        iconKey: FolderIconKey,
        masterKey: SecretKey,
        parentFolderId: String
    ): Result<String> {
        val folderId = "fld_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/folders/$folderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val trimmed = plainName.trim().take(60)
            require(trimmed.isNotEmpty()) { "El nombre de la carpeta no puede estar vacío" }
            val cipherName = DripzCryptoEngine.encryptText(trimmed, masterKey)
            val payload = mapOf(
                "userId" to uid,
                "cipherNameB64" to cipherName,
                "colorToken" to colorToken.name,
                "iconKey" to iconKey.name,
                "parentFolderId" to parentFolderId.take(128),
                "trackCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDocRef(uid).collection("folders").document(folderId).set(payload).await()
            Result.success(folderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun renameFolder(
        userId: String,
        folderId: String,
        newName: String,
        colorToken: FolderColorToken,
        iconKey: FolderIconKey,
        masterKey: SecretKey
    ): Result<Unit> {
        val path = "users/$userId/folders/$folderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val trimmed = newName.trim().take(60)
            require(trimmed.isNotEmpty()) { "El nombre no puede estar vacío" }
            val cipherName = DripzCryptoEngine.encryptText(trimmed, masterKey)
            userDocRef(uid).collection("folders").document(folderId).update(
                mapOf(
                    "cipherNameB64" to cipherName,
                    "colorToken" to colorToken.name,
                    "iconKey" to iconKey.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun moveFolder(
        userId: String,
        folderId: String,
        newParentFolderId: String
    ): Result<Unit> {
        val path = "users/$userId/folders/$folderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val targetParent = newParentFolderId.take(128)
            require(folderId != targetParent) { "No puedes mover una carpeta dentro de sí misma." }

            if (targetParent.isNotBlank()) {
                val allFolders = userDocRef(uid).collection("folders").get().await()
                    .toObjects(VaultFolder::class.java)
                val byId = allFolders.associateBy { it.id }
                require(targetParent in byId) { "La carpeta destino no existe." }
                var cursor: String? = targetParent
                var steps = 0
                while (!cursor.isNullOrBlank() && steps <= allFolders.size) {
                    if (cursor == folderId) {
                        throw IllegalArgumentException("No puedes mover una carpeta dentro de una de sus subcarpetas.")
                    }
                    cursor = byId[cursor]?.parentFolderId
                    steps++
                }
            }

            userDocRef(uid).collection("folders").document(folderId).update(
                mapOf(
                    "parentFolderId" to targetParent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun copyFolder(
        userId: String,
        sourceFolderId: String,
        targetParentFolderId: String,
        newName: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit
    ): Result<String> {
        val path = "users/$userId/folders/$sourceFolderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanName = newName.trim().take(60)
            require(cleanName.isNotEmpty()) { "El nombre de la copia no puede estar vacío." }

            onProgress(0.05f)
            val allFolders = userDocRef(uid).collection("folders").get().await()
                .toObjects(VaultFolder::class.java)
            val folderById = allFolders.associateBy { it.id }
            val sourceRoot = folderById[sourceFolderId]
                ?: throw IllegalArgumentException("Carpeta de origen no encontrada.")

            val targetParent = targetParentFolderId.take(128)
            if (targetParent.isNotBlank()) {
                require(targetParent in folderById) { "La carpeta destino no existe." }
            }

            // Snapshot subtree in BFS order before writing so copying is cycle-safe
            val subtreeFolders = mutableListOf<VaultFolder>()
            val queue = ArrayDeque<VaultFolder>()
            val visited = HashSet<String>()
            queue.add(sourceRoot)
            visited.add(sourceRoot.id)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                subtreeFolders.add(cur)
                allFolders.filter { it.parentFolderId == cur.id }.forEach { child ->
                    if (visited.add(child.id)) queue.addLast(child)
                }
            }

            val subtreeFolderIds = subtreeFolders.map { it.id }.toSet()
            val allTracks = userDocRef(uid).collection("tracks").get().await()
                .toObjects(AudioTrack::class.java)
            val tracksToCopy = allTracks.filter { it.folderId in subtreeFolderIds }

            val totalCopyBytes = tracksToCopy.sumOf { it.originalSizeBytes }
            val profileSnap = userDocRef(uid).get().await()
            val currentUsed = profileSnap.getLong("totalBytesUsed") ?: 0L
            require(currentUsed + totalCopyBytes <= com.example.data.model.CLOUD_STORAGE_QUOTA_BYTES) {
                "Espacio insuficiente en tu nube de 50 GB para copiar esta carpeta."
            }

            val idMap = HashMap<String, String>(subtreeFolders.size)
            subtreeFolders.forEach { old ->
                idMap[old.id] = "fld_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            }

            val totalSteps = (subtreeFolders.size + tracksToCopy.size).coerceAtLeast(1)
            var doneSteps = 0

            subtreeFolders.forEach { oldFolder ->
                val newFolderId = idMap.getValue(oldFolder.id)
                val newParentId = if (oldFolder.id == sourceRoot.id) {
                    targetParent
                } else {
                    idMap[oldFolder.parentFolderId] ?: ""
                }
                val folderCipherName = if (oldFolder.id == sourceRoot.id) {
                    DripzCryptoEngine.encryptText(cleanName, masterKey)
                } else {
                    oldFolder.cipherNameB64
                }
                val childTrackCount = tracksToCopy.count { it.folderId == oldFolder.id }.toLong()
                val folderPayload = mapOf(
                    "userId" to uid,
                    "cipherNameB64" to folderCipherName,
                    "colorToken" to oldFolder.colorToken,
                    "iconKey" to oldFolder.iconKey,
                    "parentFolderId" to newParentId,
                    "trackCount" to childTrackCount,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDocRef(uid).collection("folders").document(newFolderId).set(folderPayload).await()
                doneSteps++
                onProgress(0.05f + 0.90f * (doneSteps.toFloat() / totalSteps))
            }

            var copiedBytes = 0L
            tracksToCopy.forEach { srcTrack ->
                val newTrackId = "trk_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val destFolderId = idMap[srcTrack.folderId] ?: idMap.getValue(sourceRoot.id)
                val srcTrackRef = userDocRef(uid).collection("tracks").document(srcTrack.id)
                val dstTrackRef = userDocRef(uid).collection("tracks").document(newTrackId)

                val trackPayload = mapOf(
                    "userId" to uid,
                    "folderId" to destFolderId,
                    "cipherTitleB64" to srcTrack.cipherTitleB64,
                    "cipherArtistB64" to srcTrack.cipherArtistB64,
                    "cipherCoverB64" to srcTrack.cipherCoverB64,
                    "cipherLyricsB64" to srcTrack.cipherLyricsB64,
                    "hasSyncedLyrics" to srcTrack.hasSyncedLyrics,
                    "urbanGenre" to srcTrack.urbanGenre,
                    "wrappedDekB64" to srcTrack.wrappedDekB64,
                    "audioFormat" to srcTrack.audioFormat,
                    "mimeType" to srcTrack.mimeType,
                    "sampleRateHz" to srcTrack.sampleRateHz,
                    "bitDepth" to srcTrack.bitDepth,
                    "bitrateKbps" to srcTrack.bitrateKbps,
                    "durationMs" to srcTrack.durationMs,
                    "originalSizeBytes" to srcTrack.originalSizeBytes,
                    "chunkCount" to srcTrack.chunkCount,
                    "sha256Hex" to srcTrack.sha256Hex,
                    "favorite" to srcTrack.favorite,
                    "cloudSynced" to srcTrack.cloudSynced,
                    "spatialAudio" to srcTrack.spatialAudio,
                    "uploadedFromDeviceId" to srcTrack.uploadedFromDeviceId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                dstTrackRef.set(trackPayload).await()

                if (srcTrack.cloudSynced) {
                    val srcChunks = srcTrackRef.collection("chunks").get().await()
                        .toObjects(EncryptedChunk::class.java)
                        .sortedBy { it.chunkIndex }
                    srcChunks.forEach { chunk ->
                        val chunkDocId = "chk_${chunk.chunkIndex.toString().padStart(4, '0')}"
                        val chunkPayload = mapOf(
                            "userId" to uid,
                            "chunkIndex" to chunk.chunkIndex,
                            "cipherB64" to chunk.cipherB64,
                            "ivB64" to chunk.ivB64,
                            "plainByteLength" to chunk.plainByteLength,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        dstTrackRef.collection("chunks").document(chunkDocId).set(chunkPayload).await()
                    }
                }
                offlineStorage.copyOfflineTrackFile(uid, srcTrack.id, newTrackId)
                copiedBytes += srcTrack.originalSizeBytes
                doneSteps++
                onProgress(0.05f + 0.90f * (doneSteps.toFloat() / totalSteps))
            }

            if (copiedBytes > 0L) {
                userDocRef(uid).update(
                    mapOf(
                        "totalBytesUsed" to FieldValue.increment(copiedBytes),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            onProgress(1f)
            Result.success(idMap.getValue(sourceRoot.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteFolder(userId: String, folderId: String): Result<Unit> {
        val path = "users/$userId/folders/$folderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val folderSnap = userDocRef(uid).collection("folders").document(folderId).get().await()
            val parentId = folderSnap.getString("parentFolderId").orEmpty()

            val childTracks = userDocRef(uid).collection("tracks")
                .whereEqualTo("folderId", folderId)
                .get()
                .await()
            for (doc in childTracks.documents) {
                doc.reference.update(
                    mapOf(
                        "folderId" to parentId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val childFolders = userDocRef(uid).collection("folders")
                .whereEqualTo("parentFolderId", folderId)
                .get()
                .await()
            for (doc in childFolders.documents) {
                doc.reference.update(
                    mapOf(
                        "parentFolderId" to parentId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            userDocRef(uid).collection("folders").document(folderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun uploadEncryptedTrack(
        userId: String,
        parsed: ParsedAudioFile,
        folderId: String,
        deviceId: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit
    ): Result<String> {
        val trackId = "trk_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/tracks/$trackId"
        var uidForCleanup: String? = null
        var metadataCommitted = false
        return try {
            val uid = requireUserId()
            check(uid == userId)
            uidForCleanup = uid
            onProgress(0.05f)

            val dek = DripzCryptoEngine.generateTrackDek()
            val wrappedDek = DripzCryptoEngine.wrapDek(dek, masterKey)
            val cipherTitle = DripzCryptoEngine.encryptText(parsed.title, masterKey)
            val cipherArtist = DripzCryptoEngine.encryptText(parsed.artist, masterKey)
            val cipherCoverB64 = parsed.coverBytes?.let { cover ->
                DripzCryptoEngine.encryptBytesToB64(cover, dek)
            }?.takeIf { it.length <= 200_000 }.orEmpty()
            val cipherLyricsB64 = parsed.lyricsText.trim()
                .take(40_000)
                .takeIf { it.isNotEmpty() }
                ?.let { lyrics ->
                    val encoded = DripzCryptoEngine.encryptBytesToB64(lyrics.toByteArray(Charsets.UTF_8), dek)
                    if (encoded.length <= 120_000) encoded else ""
                }.orEmpty()
            val sha256Hex = withContext(Dispatchers.Default) {
                DripzCryptoEngine.sha256Hex(parsed.bytes)
            }

            // Cloud-first storage (up to ~165 MB per track via 650 KB chunks x 255)
            val canUploadChunks = parsed.bytes.size <= MAX_CLOUD_AUDIO_BYTES
            if (!canUploadChunks) {
                offlineStorage.saveEncryptedTrackOffline(uid, trackId, parsed.bytes, dek)
            }
            onProgress(0.15f)

            val totalChunks = if (canUploadChunks && parsed.bytes.isNotEmpty()) {
                (parsed.bytes.size + CHUNK_PLAIN_BYTES - 1) / CHUNK_PLAIN_BYTES
            } else {
                0
            }

            val trackRef = userDocRef(uid).collection("tracks").document(trackId)

            // CRITICAL: Upload ALL chunks BEFORE creating the track metadata document
            // so incomplete/cancelled tracks NEVER appear in the library as broken rows.
            if (canUploadChunks && totalChunks > 0) {
                val batchGroups = (0 until totalChunks).chunked(CHUNKS_PER_BATCH)
                val completedChunks = AtomicInteger(0)
                val batchLimiter = Semaphore(MAX_PARALLEL_CHUNK_BATCHES)

                coroutineScope {
                    batchGroups.map { chunkIndices ->
                        async {
                            batchLimiter.withPermit {
                                val batch = db.batch()
                                for (index in chunkIndices) {
                                    val start = index * CHUNK_PLAIN_BYTES
                                    val len = (parsed.bytes.size - start).coerceAtMost(CHUNK_PLAIN_BYTES)
                                    val encrypted = withContext(Dispatchers.Default) {
                                        DripzCryptoEngine.encryptBytesRange(parsed.bytes, start, len, dek)
                                    }
                                    val cipherB64 = withContext(Dispatchers.Default) {
                                        DripzCryptoEngine.encodeB64(encrypted.cipherBytes)
                                    }
                                    val chunkDocId = "chk_${index.toString().padStart(4, '0')}"
                                    val chunkPayload = mapOf(
                                        "userId" to uid,
                                        "chunkIndex" to index.toLong(),
                                        "cipherB64" to cipherB64,
                                        "ivB64" to encrypted.ivB64,
                                        "plainByteLength" to len.toLong(),
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                    batch.set(trackRef.collection("chunks").document(chunkDocId), chunkPayload)
                                }
                                batch.commit().await()
                                val done = completedChunks.addAndGet(chunkIndices.size)
                                val pct = 0.15f + (0.78f * done / totalChunks.toFloat())
                                onProgress(pct)
                            }
                        }
                    }.awaitAll()
                }
            }

            val trackPayload = mapOf(
                "userId" to uid,
                "folderId" to folderId.take(128),
                "cipherTitleB64" to cipherTitle,
                "cipherArtistB64" to cipherArtist,
                "cipherCoverB64" to cipherCoverB64,
                "cipherLyricsB64" to cipherLyricsB64,
                "hasSyncedLyrics" to (cipherLyricsB64.isNotEmpty() && parsed.hasSyncedLyrics),
                "urbanGenre" to parsed.urbanGenre.name,
                "wrappedDekB64" to wrappedDek,
                "audioFormat" to parsed.audioFormat.name,
                "mimeType" to parsed.mimeType,
                "sampleRateHz" to parsed.sampleRateHz,
                "bitDepth" to parsed.bitDepth,
                "bitrateKbps" to parsed.bitrateKbps,
                "durationMs" to parsed.durationMs,
                "originalSizeBytes" to parsed.bytes.size.toLong(),
                "chunkCount" to totalChunks.toLong(),
                "sha256Hex" to sha256Hex,
                "favorite" to false,
                "cloudSynced" to canUploadChunks,
                "spatialAudio" to parsed.audioFormat.isSpatial,
                "uploadedFromDeviceId" to deviceId.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Commit track metadata + storage counter + folder counter together atomically
            val finalBatch = db.batch()
            finalBatch.set(trackRef, trackPayload)
            finalBatch.update(
                userDocRef(uid),
                mapOf(
                    "totalBytesUsed" to FieldValue.increment(parsed.bytes.size.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (folderId.isNotBlank()) {
                finalBatch.update(
                    userDocRef(uid).collection("folders").document(folderId),
                    mapOf(
                        "trackCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            finalBatch.commit().await()
            metadataCommitted = true

            onProgress(1f)
            Result.success(trackId)
        } catch (e: CancellationException) {
            val uid = uidForCleanup
            if (!metadataCommitted && uid != null) {
                withContext(NonCancellable) {
                    cleanupOrphanChunks(uid, trackId)
                }
            }
            throw e
        } catch (e: Exception) {
            val uid = uidForCleanup
            if (!metadataCommitted && uid != null) {
                withContext(NonCancellable) {
                    cleanupOrphanChunks(uid, trackId)
                }
            }
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun cleanupOrphanChunks(uid: String, trackId: String) {
        try {
            val chunks = userDocRef(uid).collection("tracks").document(trackId)
                .collection("chunks")
                .get()
                .await()
            if (!chunks.isEmpty) {
                chunks.documents.chunked(200).forEach { docs ->
                    val batch = db.batch()
                    docs.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            offlineStorage.deleteOfflineTrack(uid, trackId)
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchAndDecryptChunks(
        uid: String,
        trackId: String,
        dek: SecretKey,
        onProgress: (Float) -> Unit = {}
    ): ByteArray {
        onProgress(0.15f)
        val trackRef = userDocRef(uid).collection("tracks").document(trackId)
        val chunkDocs = trackRef
            .collection("chunks")
            .get()
            .await()
            .toObjects(EncryptedChunk::class.java)
            .sortedBy { it.chunkIndex }

        if (chunkDocs.isEmpty()) {
            val trackSnap = try {
                trackRef.get().await()
            } catch (_: Exception) {
                null
            }
            val expectedChunks = trackSnap?.getLong("chunkCount") ?: 0L
            val cloudSynced = trackSnap?.getBoolean("cloudSynced") ?: true
            val msg = when {
                !cloudSynced -> "Esta pista supera el límite en la nube y solo existe localmente en el dispositivo donde se subió."
                expectedChunks > 0L -> "Esta pista quedó incompleta al subirse (0/$expectedChunks fragmentos). Elimínala y súbela de nuevo."
                else -> "Los fragmentos cifrados no están disponibles en la nube para esta pista. Elimínala y súbela de nuevo."
            }
            throw IllegalStateException(msg)
        }

        val totalPlainSize = chunkDocs.sumOf { it.plainByteLength.toInt() }
        val decryptedSlices = withContext(Dispatchers.Default) {
            val doneCount = AtomicInteger(0)
            coroutineScope {
                chunkDocs.map { chunk ->
                    async {
                        val cipherBytes = DripzCryptoEngine.decodeB64(chunk.cipherB64)
                        val plain = DripzCryptoEngine.decryptBytes(cipherBytes, chunk.ivB64, dek)
                        val done = doneCount.incrementAndGet()
                        onProgress(0.15f + 0.75f * done / chunkDocs.size.toFloat())
                        plain
                    }
                }.awaitAll()
            }
        }

        val assembled = ByteArray(totalPlainSize)
        var cursor = 0
        decryptedSlices.forEach { plainBytes ->
            System.arraycopy(plainBytes, 0, assembled, cursor, plainBytes.size)
            cursor += plainBytes.size
        }
        return assembled
    }

    override suspend fun streamTrackPlainBytes(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey
    ): Result<ByteArray> {
        val path = "users/$userId/tracks/$trackId/chunks"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)
            val localOffline = offlineStorage.readDecryptedTrackOffline(uid, trackId, dek)
            if (localOffline != null) {
                return Result.success(localOffline)
            }
            val assembled = fetchAndDecryptChunks(uid, trackId, dek)
            Result.success(assembled)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun downloadTrackForOffline(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        val path = "users/$userId/tracks/$trackId/chunks"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)

            if (offlineStorage.isTrackCachedOffline(uid, trackId)) {
                onProgress(1f)
                return Result.success(Unit)
            }

            val assembled = fetchAndDecryptChunks(uid, trackId, dek, onProgress)
            offlineStorage.saveEncryptedTrackOffline(uid, trackId, assembled, dek)
            onProgress(1f)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun exportDecryptedTrack(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey,
        outputStream: OutputStream
    ): Result<Unit> {
        return try {
            val plain = streamTrackPlainBytes(userId, trackId, wrappedDekB64, masterKey).getOrThrow()
            withContext(Dispatchers.IO) {
                outputStream.use { it.write(plain) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun toggleFavorite(userId: String, trackId: String, newFavorite: Boolean): Result<Unit> {
        val path = "users/$userId/tracks/$trackId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDocRef(uid).collection("tracks").document(trackId).update(
                mapOf(
                    "favorite" to newFavorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun renameTrack(
        userId: String,
        trackId: String,
        newTitle: String,
        newArtist: String,
        masterKey: SecretKey
    ): Result<Unit> {
        val path = "users/$userId/tracks/$trackId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = newTitle.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "El nombre del archivo no puede estar vacío" }
            val cleanArtist = newArtist.trim().ifBlank { "Archivo personal" }.take(80)
            val cipherTitle = DripzCryptoEngine.encryptText(cleanTitle, masterKey)
            val cipherArtist = DripzCryptoEngine.encryptText(cleanArtist, masterKey)
            userDocRef(uid).collection("tracks").document(trackId).update(
                mapOf(
                    "cipherTitleB64" to cipherTitle,
                    "cipherArtistB64" to cipherArtist,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val path = "users/$userId/tracks/$trackId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = newTitle.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "El título no puede estar vacío" }
            val cleanArtist = newArtist.trim().ifBlank { "Archivo personal" }.take(80)
            val cipherTitle = DripzCryptoEngine.encryptText(cleanTitle, masterKey)
            val cipherArtist = DripzCryptoEngine.encryptText(cleanArtist, masterKey)

            val updates = mutableMapOf<String, Any>(
                "cipherTitleB64" to cipherTitle,
                "cipherArtistB64" to cipherArtist,
                "urbanGenre" to newGenre.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (clearCover) {
                updates["cipherCoverB64"] = ""
            } else if (newCoverBytes != null) {
                val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)
                val encryptedCoverB64 = DripzCryptoEngine.encryptBytesToB64(newCoverBytes, dek)
                require(encryptedCoverB64.length <= 200_000) {
                    "La imagen de carátula supera el tamaño permitido"
                }
                updates["cipherCoverB64"] = encryptedCoverB64
            }

            userDocRef(uid).collection("tracks").document(trackId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateTrackLyrics(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        lyricsText: String,
        masterKey: SecretKey
    ): Result<Unit> {
        val path = "users/$userId/tracks/$trackId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val clean = lyricsText.trim().take(40_000)
            val cipherLyricsB64 = if (clean.isNotEmpty()) {
                val dek = DripzCryptoEngine.unwrapDek(wrappedDekB64, masterKey)
                val encoded = DripzCryptoEngine.encryptBytesToB64(clean.toByteArray(Charsets.UTF_8), dek)
                require(encoded.length <= 120_000) { "La letra excede el tamaño máximo permitido" }
                encoded
            } else {
                ""
            }
            userDocRef(uid).collection("tracks").document(trackId).update(
                mapOf(
                    "cipherLyricsB64" to cipherLyricsB64,
                    "hasSyncedLyrics" to (clean.isNotEmpty() && LrcParser.hasSyncedTimestamps(clean)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun moveTrackToFolder(
        userId: String,
        trackId: String,
        oldFolderId: String,
        newFolderId: String
    ): Result<Unit> {
        val path = "users/$userId/tracks/$trackId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDocRef(uid).collection("tracks").document(trackId).update(
                mapOf(
                    "folderId" to newFolderId.take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (oldFolderId.isNotBlank() && oldFolderId != newFolderId) {
                try {
                    userDocRef(uid).collection("folders").document(oldFolderId).update(
                        mapOf(
                            "trackCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }
            if (newFolderId.isNotBlank() && newFolderId != oldFolderId) {
                try {
                    userDocRef(uid).collection("folders").document(newFolderId).update(
                        mapOf(
                            "trackCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTrack(
        userId: String,
        trackId: String,
        folderId: String,
        originalSizeBytes: Long
    ): Result<Unit> {
        val path = "users/$userId/tracks/$trackId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val trackRef = userDocRef(uid).collection("tracks").document(trackId)
            val chunks = trackRef.collection("chunks").get().await()
            if (!chunks.isEmpty) {
                chunks.documents.chunked(200).forEach { docs ->
                    val batch = db.batch()
                    docs.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            trackRef.delete().await()
            offlineStorage.deleteOfflineTrack(uid, trackId)

            if (originalSizeBytes > 0L) {
                try {
                    val profileSnap = userDocRef(uid).get().await()
                    val currentBytes = profileSnap.getLong("totalBytesUsed") ?: 0L
                    val nextBytes = (currentBytes - originalSizeBytes).coerceAtLeast(0L)
                    userDocRef(uid).update(
                        mapOf(
                            "totalBytesUsed" to nextBytes,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }
            if (folderId.isNotBlank()) {
                try {
                    val folderSnap = userDocRef(uid).collection("folders").document(folderId).get().await()
                    if (folderSnap.exists()) {
                        val currentCount = folderSnap.getLong("trackCount") ?: 0L
                        userDocRef(uid).collection("folders").document(folderId).update(
                            mapOf(
                                "trackCount" to (currentCount - 1L).coerceAtLeast(0L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun registerOrHeartbeatDevice(
        userId: String,
        deviceId: String,
        keyFingerprint: String,
        offlineTracksCount: Long,
        platform: DevicePlatform,
        customName: String?
    ): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val deviceRef = userDocRef(uid).collection("devices").document(deviceId)
            val existingSnap = deviceRef.get().await()
            val name = customName?.trim()?.take(80)
                ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(80)

            if (existingSnap.exists()) {
                deviceRef.update(
                    mapOf(
                        "deviceName" to name,
                        "appVersion" to "1.0.0",
                        "keyFingerprint" to keyFingerprint.take(64),
                        "offlineTracksCount" to offlineTracksCount.coerceAtLeast(0L),
                        "syncStatus" to SyncStatus.SYNCED.name,
                        "lastSyncAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                deviceRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to name,
                        "platform" to platform.name,
                        "appVersion" to "1.0.0",
                        "keyFingerprint" to keyFingerprint.take(64),
                        "offlineTracksCount" to offlineTracksCount.coerceAtLeast(0L),
                        "syncStatus" to SyncStatus.SYNCED.name,
                        "lastSyncAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun removeDevice(userId: String, deviceId: String): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDocRef(uid).collection("devices").document(deviceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun createPlaylist(
        userId: String,
        plainName: String,
        initialTrackIds: List<String>,
        dolbyAtmosEnabled: Boolean,
        masterKey: SecretKey
    ): Result<String> {
        val playlistId = "ply_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val trimmed = plainName.trim().take(60)
            require(trimmed.isNotEmpty()) { "El nombre de la playlist no puede estar vacío" }
            val cipherName = DripzCryptoEngine.encryptText(trimmed, masterKey)
            val boundedIds = initialTrackIds.distinct().take(200)
            val payload = mapOf(
                "userId" to uid,
                "cipherNameB64" to cipherName,
                "trackIds" to boundedIds,
                "dolbyAtmosEnabled" to dolbyAtmosEnabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDocRef(uid).collection("playlists").document(playlistId).set(payload).await()
            Result.success(playlistId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updatePlaylistTracks(
        userId: String,
        playlistId: String,
        trackIds: List<String>
    ): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val boundedIds = trackIds.distinct().take(200)
            userDocRef(uid).collection("playlists").document(playlistId).update(
                mapOf(
                    "trackIds" to boundedIds,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updatePlaylistDolbyAtmos(
        userId: String,
        playlistId: String,
        dolbyAtmosEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDocRef(uid).collection("playlists").document(playlistId).update(
                mapOf(
                    "dolbyAtmosEnabled" to dolbyAtmosEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDocRef(uid).collection("playlists").document(playlistId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val CHUNK_PLAIN_BYTES = 650_000 // ~867 KB in Base64, safely below 1 MiB Firestore limit
        const val CHUNKS_PER_BATCH = 6 // ~5.2 MB per WriteBatch, safely below 10 MiB RPC limit
        const val MAX_PARALLEL_CHUNK_BATCHES = 2
        const val MAX_CLOUD_AUDIO_BYTES = 165_000_000 // ~254 chunks max (<= 260 rule limit)
        val USERNAME_REGEX = Regex("""^[a-zA-Z0-9._-]{3,30}$""")
    }
}
