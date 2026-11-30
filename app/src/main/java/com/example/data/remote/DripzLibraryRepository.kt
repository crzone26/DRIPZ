package com.example.data.remote

import com.example.data.local.ParsedAudioFile
import com.example.data.model.AudioTrack
import com.example.data.model.DevicePlatform
import com.example.data.model.EncryptedPlaylist
import com.example.data.model.SyncedDevice
import com.example.data.model.UrbanGenre
import com.example.data.model.VaultFolder
import com.example.data.model.VaultProfile
import kotlinx.coroutines.flow.Flow
import java.io.OutputStream
import javax.crypto.SecretKey

interface DripzLibraryRepository {
    val isCloudBacked: Boolean

    fun observeVaultProfile(userId: String): Flow<VaultProfile?>
    fun observeFolders(userId: String): Flow<List<VaultFolder>>
    fun observeTracks(userId: String): Flow<List<AudioTrack>>
    fun observeDevices(userId: String): Flow<List<SyncedDevice>>
    fun observePlaylists(userId: String): Flow<List<EncryptedPlaylist>>

    suspend fun createVaultProfile(
        userId: String,
        displayName: String,
        username: String,
        recoveryEmail: String,
        saltB64: String,
        verifierB64: String,
        iterations: Int
    ): Result<Unit>

    suspend fun updateProfileAccountInfo(
        userId: String,
        displayName: String?,
        username: String,
        recoveryEmail: String
    ): Result<Unit>

    suspend fun createFolder(
        userId: String,
        plainName: String,
        colorToken: com.example.data.model.FolderColorToken,
        iconKey: com.example.data.model.FolderIconKey,
        masterKey: SecretKey,
        parentFolderId: String = ""
    ): Result<String>

    suspend fun renameFolder(
        userId: String,
        folderId: String,
        newName: String,
        colorToken: com.example.data.model.FolderColorToken,
        iconKey: com.example.data.model.FolderIconKey,
        masterKey: SecretKey
    ): Result<Unit>

    suspend fun moveFolder(
        userId: String,
        folderId: String,
        newParentFolderId: String
    ): Result<Unit>

    suspend fun copyFolder(
        userId: String,
        sourceFolderId: String,
        targetParentFolderId: String,
        newName: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit = {}
    ): Result<String>

    suspend fun deleteFolder(userId: String, folderId: String): Result<Unit>

    suspend fun uploadEncryptedTrack(
        userId: String,
        parsed: ParsedAudioFile,
        folderId: String,
        deviceId: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit = {}
    ): Result<String>

    suspend fun streamTrackPlainBytes(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey
    ): Result<ByteArray>

    suspend fun downloadTrackForOffline(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit>

    suspend fun exportDecryptedTrack(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        masterKey: SecretKey,
        outputStream: OutputStream
    ): Result<Unit>

    suspend fun toggleFavorite(userId: String, trackId: String, newFavorite: Boolean): Result<Unit>

    suspend fun renameTrack(
        userId: String,
        trackId: String,
        newTitle: String,
        newArtist: String,
        masterKey: SecretKey
    ): Result<Unit>

    suspend fun updateTrackTagsAndCover(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        newTitle: String,
        newArtist: String,
        newGenre: UrbanGenre,
        newCoverBytes: ByteArray?,
        clearCover: Boolean,
        masterKey: SecretKey
    ): Result<Unit>

    suspend fun updateTrackLyrics(
        userId: String,
        trackId: String,
        wrappedDekB64: String,
        lyricsText: String,
        masterKey: SecretKey
    ): Result<Unit>

    suspend fun moveTrackToFolder(
        userId: String,
        trackId: String,
        oldFolderId: String,
        newFolderId: String
    ): Result<Unit>

    suspend fun deleteTrack(
        userId: String,
        trackId: String,
        folderId: String,
        originalSizeBytes: Long
    ): Result<Unit>

    suspend fun registerOrHeartbeatDevice(
        userId: String,
        deviceId: String,
        keyFingerprint: String,
        offlineTracksCount: Long,
        platform: DevicePlatform = DevicePlatform.ANDROID,
        customName: String? = null
    ): Result<Unit>

    suspend fun removeDevice(userId: String, deviceId: String): Result<Unit>

    suspend fun createPlaylist(
        userId: String,
        plainName: String,
        initialTrackIds: List<String>,
        dolbyAtmosEnabled: Boolean,
        masterKey: SecretKey
    ): Result<String>

    suspend fun updatePlaylistTracks(
        userId: String,
        playlistId: String,
        trackIds: List<String>
    ): Result<Unit>

    suspend fun updatePlaylistDolbyAtmos(
        userId: String,
        playlistId: String,
        dolbyAtmosEnabled: Boolean
    ): Result<Unit>

    suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit>
}
