package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.DeviceKeyStoreManager
import com.example.crypto.DripzCryptoEngine
import com.example.data.local.FolderTreeAudioScan
import com.example.data.local.NetworkStatusMonitor
import com.example.data.local.NetworkTransport
import com.example.data.local.OfflineVaultStorage
import com.example.data.local.ThemePreferencesRepository
import com.example.data.model.AudioFormat
import com.example.data.model.AudioTrack
import com.example.data.model.CLOUD_STORAGE_QUOTA_BYTES
import com.example.data.model.DEFAULT_SYNC_SERVER_HOST
import com.example.data.model.DecryptedFolder
import com.example.data.model.DecryptedPlaylist
import com.example.data.model.DecryptedTrack
import com.example.data.model.DevicePlatform
import com.example.data.model.EncryptedPlaylist
import com.example.data.model.EqualizerConfig
import com.example.data.model.EqualizerPreset
import com.example.data.model.FolderColorToken
import com.example.data.model.FolderIconKey
import com.example.data.model.LrcParser
import com.example.data.model.ServerCheckStatus
import com.example.data.model.ServerHealthResult
import com.example.data.model.SyncedDevice
import com.example.data.model.ThemeConfig
import com.example.data.model.UrbanGenre
import com.example.data.model.VaultFolder
import com.example.data.model.VaultProfile
import com.example.data.remote.DripzLibraryRepository
import com.example.data.remote.ServerSyncClient
import com.example.data.remote.VaultRepository
import com.example.notifications.OfflineDownloadNotifier
import com.example.player.DripzAudioPlayer
import com.example.player.PlayerUiState
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.DarkPalettePreset
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import javax.crypto.SecretKey

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface VaultLockState {
    data object Checking : VaultLockState
    data object NeedsSetup : VaultLockState
    data class Locked(val profile: VaultProfile) : VaultLockState
    data class Unlocked(
        val profile: VaultProfile,
        val masterKey: SecretKey,
        val keyFingerprint: String
    ) : VaultLockState
}

enum class TrackFilter(val label: String) {
    ALL("Todas"),
    OFFLINE("Sin conexión"),
    LOSSLESS("Hi-Fi Lossless"),
    FAVORITES("Favoritas")
}

data class TransferStatus(
    val label: String,
    val progress: Float
)

class DripzViewModel(
    private val currentUserId: String,
    private val userDisplayName: String,
    private val repository: DripzLibraryRepository,
    private val offlineStorage: OfflineVaultStorage,
    private val keyStoreManager: DeviceKeyStoreManager,
    private val themeRepository: ThemePreferencesRepository,
    private val networkMonitor: NetworkStatusMonitor,
    private val downloadNotifier: OfflineDownloadNotifier,
    private val player: DripzAudioPlayer,
    val isGuestSession: Boolean = false
) : ViewModel() {

    val isCloudBacked: Boolean = repository.isCloudBacked

    private val _masterKey = MutableStateFlow<SecretKey?>(null)
    private val _autoUnlockAttemptedForProfile = MutableStateFlow<String?>(null)
    private val _offlineCacheTick = MutableStateFlow(0)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _trackFilter = MutableStateFlow(TrackFilter.ALL)
    val trackFilter: StateFlow<TrackFilter> = _trackFilter.asStateFlow()

    private val _transferStatus = MutableStateFlow<TransferStatus?>(null)
    val transferStatus: StateFlow<TransferStatus?> = _transferStatus.asStateFlow()

    private val _vaultError = MutableStateFlow<String?>(null)
    val vaultError: StateFlow<String?> = _vaultError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isUnlockBusy = MutableStateFlow(false)
    val isUnlockBusy: StateFlow<Boolean> = _isUnlockBusy.asStateFlow()

    private val _serverHealth = MutableStateFlow(
        ServerHealthResult(
            host = DEFAULT_SYNC_SERVER_HOST,
            status = ServerCheckStatus.IDLE,
            message = "Servidor HTTPS listo"
        )
    )
    val serverHealth: StateFlow<ServerHealthResult> = _serverHealth.asStateFlow()

    val playerState: StateFlow<PlayerUiState> = player.state

    val networkTransport: StateFlow<NetworkTransport> = networkMonitor.transportFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = networkMonitor.currentTransport()
        )

    val themeConfig: StateFlow<ThemeConfig> = themeRepository.themeConfigFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ThemeConfig()
        )

    private val profileState: StateFlow<UiState<VaultProfile?>> = repository
        .observeVaultProfile(currentUserId)
        .map<VaultProfile?, UiState<VaultProfile?>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError(error, "Error al cargar tu perfil DRIPZ")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val rawFoldersState: StateFlow<UiState<List<VaultFolder>>> = repository
        .observeFolders(currentUserId)
        .map<List<VaultFolder>, UiState<List<VaultFolder>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError(error, "Error al sincronizar carpetas")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val rawTracksState: StateFlow<UiState<List<AudioTrack>>> = repository
        .observeTracks(currentUserId)
        .map<List<AudioTrack>, UiState<List<AudioTrack>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError(error, "Error al sincronizar canciones")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val rawPlaylistsState: StateFlow<UiState<List<EncryptedPlaylist>>> = repository
        .observePlaylists(currentUserId)
        .map<List<EncryptedPlaylist>, UiState<List<EncryptedPlaylist>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError(error, "Error al sincronizar playlists")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val devicesState: StateFlow<UiState<List<SyncedDevice>>> = repository
        .observeDevices(currentUserId)
        .map<List<SyncedDevice>, UiState<List<SyncedDevice>>> { list ->
            UiState.Success(list.sortedByDescending { it.lastSyncAt?.seconds ?: 0L })
        }
        .catch { error -> emit(unwrapFirestoreError(error, "Error al cargar dispositivos")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val vaultLockState: StateFlow<VaultLockState> = combine(
        profileState,
        _masterKey,
        _autoUnlockAttemptedForProfile
    ) { profState, masterKey, attemptedId ->
        when (profState) {
            is UiState.Loading -> VaultLockState.Checking
            is UiState.Error -> VaultLockState.Checking
            is UiState.Success -> {
                val profile = profState.data
                if (profile == null) {
                    if (isGuestSession) VaultLockState.Checking else VaultLockState.NeedsSetup
                } else if (masterKey != null &&
                    DripzCryptoEngine.verifyMasterKey(masterKey, profile.vaultVerifierB64)
                ) {
                    VaultLockState.Unlocked(
                        profile = profile,
                        masterKey = masterKey,
                        keyFingerprint = DripzCryptoEngine.keyFingerprint(masterKey)
                    )
                } else if (attemptedId != profile.userId) {
                    VaultLockState.Checking
                } else {
                    VaultLockState.Locked(profile)
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = VaultLockState.Checking
    )

    val foldersState: StateFlow<UiState<List<DecryptedFolder>>> = combine(
        rawFoldersState,
        _masterKey
    ) { state, key ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(state.message)
            is UiState.Success -> {
                if (key == null) {
                    UiState.Success(emptyList())
                } else {
                    val decrypted = state.data.map { folder ->
                        val name = try {
                            DripzCryptoEngine.decryptText(folder.cipherNameB64, key)
                        } catch (_: Exception) {
                            "Carpeta cifrada"
                        }
                        DecryptedFolder(
                            id = folder.id,
                            name = name,
                            colorToken = FolderColorToken.fromRaw(folder.colorToken),
                            iconKey = FolderIconKey.fromRaw(folder.iconKey),
                            parentFolderId = folder.parentFolderId,
                            trackCount = folder.trackCount,
                            createdAt = folder.createdAt
                        )
                    }.sortedBy { it.name.lowercase() }
                    UiState.Success(decrypted)
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    val tracksState: StateFlow<UiState<List<DecryptedTrack>>> = combine(
        rawTracksState,
        _masterKey,
        _offlineCacheTick
    ) { state, key, _ ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(state.message)
            is UiState.Success -> {
                if (key == null) {
                    UiState.Success(emptyList())
                } else {
                    val cachedIds = offlineStorage.getCachedTrackIds(currentUserId)
                    val decrypted = state.data.map { track ->
                        val title = try {
                            DripzCryptoEngine.decryptText(track.cipherTitleB64, key)
                        } catch (_: Exception) {
                            "Audio cifrado"
                        }
                        val artist = try {
                            DripzCryptoEngine.decryptText(track.cipherArtistB64, key)
                        } catch (_: Exception) {
                            "Desconocido"
                        }
                        val dek = if (track.cipherCoverB64.isNotBlank() || track.cipherLyricsB64.isNotBlank()) {
                            try {
                                DripzCryptoEngine.unwrapDek(track.wrappedDekB64, key)
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            null
                        }
                        val coverBytes = if (track.cipherCoverB64.isNotBlank() && dek != null) {
                            try {
                                DripzCryptoEngine.decryptBytesFromB64(track.cipherCoverB64, dek)
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            null
                        }
                        val lyricsText = if (track.cipherLyricsB64.isNotBlank() && dek != null) {
                            try {
                                String(DripzCryptoEngine.decryptBytesFromB64(track.cipherLyricsB64, dek), Charsets.UTF_8)
                            } catch (_: Exception) {
                                ""
                            }
                        } else {
                            ""
                        }
                        DecryptedTrack(
                            id = track.id,
                            folderId = track.folderId,
                            title = title,
                            artist = artist,
                            coverBytes = coverBytes,
                            lyricsText = lyricsText,
                            hasSyncedLyrics = track.hasSyncedLyrics || LrcParser.hasSyncedTimestamps(lyricsText),
                            urbanGenre = UrbanGenre.fromRaw(track.urbanGenre),
                            wrappedDekB64 = track.wrappedDekB64,
                            audioFormat = AudioFormat.fromRaw(track.audioFormat),
                            mimeType = track.mimeType,
                            sampleRateHz = track.sampleRateHz,
                            bitDepth = track.bitDepth,
                            bitrateKbps = track.bitrateKbps,
                            durationMs = track.durationMs,
                            originalSizeBytes = track.originalSizeBytes,
                            chunkCount = track.chunkCount,
                            sha256Hex = track.sha256Hex,
                            favorite = track.favorite,
                            cloudSynced = track.cloudSynced,
                            cachedOffline = track.id in cachedIds,
                            spatialAudio = track.spatialAudio,
                            uploadedFromDeviceId = track.uploadedFromDeviceId,
                            createdAt = track.createdAt
                        )
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    UiState.Success(decrypted)
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    val playlistsState: StateFlow<UiState<List<DecryptedPlaylist>>> = combine(
        rawPlaylistsState,
        _masterKey
    ) { state, key ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(state.message)
            is UiState.Success -> {
                if (key == null) {
                    UiState.Success(emptyList())
                } else {
                    val decrypted = state.data.map { pl ->
                        val name = try {
                            DripzCryptoEngine.decryptText(pl.cipherNameB64, key)
                        } catch (_: Exception) {
                            "Playlist cifrada"
                        }
                        DecryptedPlaylist(
                            id = pl.id,
                            name = name,
                            trackIds = pl.trackIds,
                            dolbyAtmosEnabled = pl.dolbyAtmosEnabled,
                            createdAt = pl.createdAt
                        )
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    UiState.Success(decrypted)
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    val profileErrorMessage: StateFlow<String?> = profileState.map {
        (it as? UiState.Error)?.message
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    init {
        // Attempt automatic key resolution so users go straight into DRIPZ without any vault lock screen
        viewModelScope.launch {
            profileState.collect { profState ->
                if (profState is UiState.Success) {
                    val profile = profState.data
                    if (profile == null) {
                        if (isGuestSession) {
                            provisionDefaultGuestProfile()
                        }
                    } else if (_masterKey.value == null ||
                        !DripzCryptoEngine.verifyMasterKey(_masterKey.value!!, profile.vaultVerifierB64)
                    ) {
                        val savedKey = keyStoreManager.loadMasterKeyIfSaved(currentUserId)
                        if (savedKey != null && DripzCryptoEngine.verifyMasterKey(savedKey, profile.vaultVerifierB64)) {
                            _masterKey.value = savedKey
                            _autoUnlockAttemptedForProfile.value = profile.userId
                        } else {
                            val autoDerived = withContext(Dispatchers.Default) {
                                DripzCryptoEngine.verifyVaultPassphrase(
                                    passphrase = defaultProfileKeySeed(profile.userId),
                                    saltB64 = profile.vaultSaltB64,
                                    verifierB64 = profile.vaultVerifierB64,
                                    iterations = profile.kdfIterations.toInt()
                                )
                            }
                            if (autoDerived != null) {
                                keyStoreManager.saveMasterKeyForQuickUnlock(currentUserId, autoDerived)
                                _masterKey.value = autoDerived
                            }
                            _autoUnlockAttemptedForProfile.value = profile.userId
                        }
                    }
                }
            }
        }

        // Register/heartbeat current Android device whenever session opens
        viewModelScope.launch {
            vaultLockState.collect { lock ->
                if (lock is VaultLockState.Unlocked) {
                    syncCurrentDevice(lock.keyFingerprint)
                }
            }
        }

        // Sync persisted equalizer settings to player DSP
        viewModelScope.launch {
            themeConfig.collect { cfg ->
                player.applyEqualizerConfig(cfg.equalizer)
            }
        }
    }

    private fun defaultProfileKeySeed(uid: String): CharArray =
        "DRIPZ_PROFILE_KEY:$uid".toCharArray()

    private suspend fun provisionDefaultGuestProfile() {
        val salt = DripzCryptoEngine.generateSalt()
        val masterKey = withContext(Dispatchers.Default) {
            DripzCryptoEngine.deriveMasterKey(defaultProfileKeySeed(currentUserId), salt)
        }
        val verifier = DripzCryptoEngine.createVaultVerifier(masterKey)
        val saltB64 = DripzCryptoEngine.encodeB64(salt)
        repository.createVaultProfile(
            userId = currentUserId,
            displayName = "Invitado DRIPZ",
            username = "invitado",
            recoveryEmail = "",
            saltB64 = saltB64,
            verifierB64 = verifier,
            iterations = DripzCryptoEngine.DEFAULT_KDF_ITERATIONS
        ).onSuccess {
            keyStoreManager.saveMasterKeyForQuickUnlock(currentUserId, masterKey)
            _masterKey.value = masterKey
        }
    }

    private fun checkCloudTransferAllowed(): String? {
        if (!isCloudBacked) return null
        val cfg = themeConfig.value
        if (cfg.offlineOnlyMode) {
            return "Modo sin conexión activo. Desactívalo en Ajustes para usar la nube."
        }
        return when (networkMonitor.currentTransport()) {
            NetworkTransport.NONE -> "Sin conexión a internet."
            NetworkTransport.WIFI -> if (!cfg.allowWifi) "Conexión Wi-Fi desactivada en Ajustes de DRIPZ." else null
            NetworkTransport.CELLULAR -> if (!cfg.allowMobileData) "Uso de datos móviles desactivado en Ajustes de DRIPZ." else null
            NetworkTransport.OTHER -> null
        }
    }

    private fun unwrapFirestoreError(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallback, rootError)
        return UiState.Error(rootError.message ?: fallback)
    }

    fun createProfile(
        displayName: String,
        username: String,
        recoveryEmail: String
    ) {
        val cleanDisplay = displayName.trim().ifBlank { userDisplayName }
        val cleanUser = username.trim().removePrefix("@")
        if (cleanUser.contains(' ') || !VaultRepository.USERNAME_REGEX.matches(cleanUser)) {
            _vaultError.value = "Crea un usuario sin espacios (3-30 caracteres: letras, números, . _ -)."
            return
        }
        val cleanEmail = recoveryEmail.trim()
        if (cleanEmail.isNotEmpty() && (!cleanEmail.contains('@') || !cleanEmail.contains('.'))) {
            _vaultError.value = "Ingresa un correo electrónico válido."
            return
        }
        viewModelScope.launch {
            _isUnlockBusy.value = true
            _vaultError.value = null
            try {
                val salt = DripzCryptoEngine.generateSalt()
                val masterKey = withContext(Dispatchers.Default) {
                    DripzCryptoEngine.deriveMasterKey(defaultProfileKeySeed(currentUserId), salt)
                }
                val verifier = DripzCryptoEngine.createVaultVerifier(masterKey)
                val saltB64 = DripzCryptoEngine.encodeB64(salt)

                val result = repository.createVaultProfile(
                    userId = currentUserId,
                    displayName = cleanDisplay,
                    username = cleanUser,
                    recoveryEmail = cleanEmail,
                    saltB64 = saltB64,
                    verifierB64 = verifier,
                    iterations = DripzCryptoEngine.DEFAULT_KDF_ITERATIONS
                )
                result.onSuccess {
                    keyStoreManager.saveMasterKeyForQuickUnlock(currentUserId, masterKey)
                    themeRepository.setKeepVaultUnlocked(true)
                    _masterKey.value = masterKey
                    _toastMessage.value = "Perfil @$cleanUser creado · 50 GB listos"
                }.onFailure { err ->
                    _vaultError.value = err.localizedMessage ?: "No se pudo crear tu perfil"
                }
            } finally {
                _isUnlockBusy.value = false
            }
        }
    }

    fun updateProfileAccountInfo(displayName: String, username: String, recoveryEmail: String) {
        val cleanUser = username.trim().removePrefix("@")
        if (cleanUser.contains(' ') || !VaultRepository.USERNAME_REGEX.matches(cleanUser)) {
            _toastMessage.value = "El usuario no puede tener espacios (3-30 caracteres)."
            return
        }
        val cleanEmail = recoveryEmail.trim()
        if (cleanEmail.isNotEmpty() && (!cleanEmail.contains('@') || !cleanEmail.contains('.'))) {
            _toastMessage.value = "Ingresa un correo electrónico válido."
            return
        }
        viewModelScope.launch {
            repository.updateProfileAccountInfo(currentUserId, displayName, cleanUser, cleanEmail)
                .onSuccess { _toastMessage.value = "Perfil @$cleanUser actualizado" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al actualizar perfil" }
        }
    }

    fun unlockLegacyProfile(passphrase: String, profile: VaultProfile) {
        if (passphrase.isBlank()) {
            _vaultError.value = "Ingresa tu contraseña de acceso anterior."
            return
        }
        viewModelScope.launch {
            _isUnlockBusy.value = true
            _vaultError.value = null
            try {
                val derived = withContext(Dispatchers.Default) {
                    DripzCryptoEngine.verifyVaultPassphrase(
                        passphrase = passphrase.toCharArray(),
                        saltB64 = profile.vaultSaltB64,
                        verifierB64 = profile.vaultVerifierB64,
                        iterations = profile.kdfIterations.toInt()
                    )
                }
                if (derived == null) {
                    _vaultError.value = "Contraseña incorrecta. Intenta de nuevo."
                } else {
                    keyStoreManager.saveMasterKeyForQuickUnlock(currentUserId, derived)
                    themeRepository.setKeepVaultUnlocked(true)
                    _masterKey.value = derived
                }
            } finally {
                _isUnlockBusy.value = false
            }
        }
    }

    suspend fun cleanupBeforeSignOut() {
        player.stopAndClear()
        offlineStorage.clearPlaybackCache()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateTrackFilter(filter: TrackFilter) {
        _trackFilter.value = filter
    }

    fun createFolder(
        name: String,
        colorToken: FolderColorToken,
        iconKey: FolderIconKey,
        parentFolderId: String = ""
    ) {
        val key = _masterKey.value ?: return
        viewModelScope.launch {
            repository.createFolder(currentUserId, name, colorToken, iconKey, key, parentFolderId)
                .onSuccess { _toastMessage.value = "Carpeta creada" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al crear carpeta" }
        }
    }

    fun renameFolder(folderId: String, name: String, colorToken: FolderColorToken, iconKey: FolderIconKey) {
        val key = _masterKey.value ?: return
        viewModelScope.launch {
            repository.renameFolder(currentUserId, folderId, name, colorToken, iconKey, key)
                .onSuccess { _toastMessage.value = "Carpeta renombrada" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al renombrar carpeta" }
        }
    }

    fun moveFolder(folderId: String, newParentFolderId: String) {
        viewModelScope.launch {
            repository.moveFolder(currentUserId, folderId, newParentFolderId)
                .onSuccess { _toastMessage.value = "Carpeta movida" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al mover carpeta" }
        }
    }

    fun copyFolder(
        sourceFolder: DecryptedFolder,
        targetParentFolderId: String,
        newName: String
    ) {
        val key = _masterKey.value ?: return
        val cleanName = newName.trim().take(60)
        if (cleanName.isEmpty()) {
            _toastMessage.value = "El nombre de la copia no puede estar vacío"
            return
        }
        viewModelScope.launch {
            try {
                _transferStatus.value = TransferStatus("Copiando carpeta \"${sourceFolder.name}\"...", 0.05f)
                repository.copyFolder(
                    userId = currentUserId,
                    sourceFolderId = sourceFolder.id,
                    targetParentFolderId = targetParentFolderId,
                    newName = cleanName,
                    masterKey = key,
                    onProgress = { pct ->
                        _transferStatus.value = TransferStatus(
                            label = "Copiando \"${sourceFolder.name}\" (${(pct * 100).toInt()}%)",
                            progress = pct
                        )
                    }
                ).onSuccess {
                    _offlineCacheTick.update { it + 1 }
                    _toastMessage.value = "Carpeta copiada como \"$cleanName\""
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Error al copiar carpeta"
                }
            } finally {
                _transferStatus.value = null
            }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            repository.deleteFolder(currentUserId, folderId)
                .onSuccess { _toastMessage.value = "Carpeta eliminada" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al eliminar carpeta" }
        }
    }

    suspend fun scanFolderTree(treeUri: Uri): FolderTreeAudioScan =
        offlineStorage.collectAudioUrisFromFolderTree(treeUri)

    fun readUriDisplayName(uri: Uri): String =
        offlineStorage.readUriDisplayName(uri)

    fun uploadAudioUris(
        uris: List<Uri>,
        folderId: String,
        customTitle: String?,
        customArtist: String?,
        selectedGenre: UrbanGenre = UrbanGenre.DEFAULT,
        customLyrics: String? = null,
        autoCreateFolderName: String? = null
    ) {
        val key = _masterKey.value ?: return
        if (uris.isEmpty()) return
        checkCloudTransferAllowed()?.let { blockReason ->
            _toastMessage.value = blockReason
            return
        }
        viewModelScope.launch {
            val total = uris.size
            val isSingle = total == 1
            var targetFolderId = folderId
            if (targetFolderId.isBlank() && !autoCreateFolderName.isNullOrBlank()) {
                val createdFolder = repository.createFolder(
                    userId = currentUserId,
                    plainName = autoCreateFolderName.trim(),
                    colorToken = FolderColorToken.CYAN,
                    iconKey = FolderIconKey.FOLDER,
                    masterKey = key
                )
                createdFolder.onSuccess { newId ->
                    targetFolderId = newId
                }
            }
            var currentUsedBytes = (vaultLockState.value as? VaultLockState.Unlocked)?.profile?.totalBytesUsed ?: 0L
            val deviceId = keyStoreManager.getOrCreateDeviceId(currentUserId)
            var uploadedCount = 0
            var lastError: String? = null

            try {
                uris.forEachIndexed { index, uri ->
                    val prefix = if (total > 1) "(${index + 1}/$total) " else ""
                    try {
                        _transferStatus.value = TransferStatus("${prefix}Analizando etiquetas...", (index.toFloat() / total))
                        val parsedRaw = offlineStorage.readAndParseAudioUri(
                            uri = uri,
                            selectedGenre = selectedGenre,
                            customLyrics = if (isSingle) customLyrics else null
                        )
                        val parsed = if (isSingle) {
                            parsedRaw.copy(
                                title = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: parsedRaw.title,
                                artist = customArtist?.trim()?.takeIf { it.isNotEmpty() } ?: parsedRaw.artist
                            )
                        } else {
                            parsedRaw
                        }

                        if (isCloudBacked && currentUsedBytes + parsed.bytes.size.toLong() > CLOUD_STORAGE_QUOTA_BYTES) {
                            lastError = "Límite de 50 GB alcanzado."
                            return@forEachIndexed
                        }

                        repository.uploadEncryptedTrack(
                            userId = currentUserId,
                            parsed = parsed,
                            folderId = targetFolderId,
                            deviceId = deviceId,
                            masterKey = key,
                            onProgress = { itemPct ->
                                val totalPct = (index + itemPct) / total.toFloat()
                                val actionWord = if (isCloudBacked) "Subiendo a la nube" else "Guardando local"
                                _transferStatus.value = TransferStatus(
                                    label = "${prefix}$actionWord: ${parsed.title} (${(itemPct * 100).toInt()}%)",
                                    progress = totalPct
                                )
                            }
                        ).onSuccess {
                            uploadedCount++
                            currentUsedBytes += parsed.bytes.size.toLong()
                        }.onFailure { err ->
                            lastError = err.localizedMessage ?: "Error al subir ${parsed.title}"
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e.localizedMessage ?: "No se pudo leer el archivo"
                    }
                }

                _offlineCacheTick.update { it + 1 }
                if (uploadedCount > 0) {
                    syncCurrentDevice(DripzCryptoEngine.keyFingerprint(key))
                }
                _toastMessage.value = when {
                    uploadedCount == total && total == 1 ->
                        if (isCloudBacked) "Canción subida a tu nube de 50 GB" else "Canción guardada en modo invitado"
                    uploadedCount == total ->
                        if (isCloudBacked) "$uploadedCount canciones subidas a tu nube (sin llenar el teléfono)" else "$uploadedCount canciones guardadas localmente"
                    uploadedCount > 0 ->
                        "$uploadedCount/$total canciones subidas · ${lastError ?: ""}".trim()
                    else ->
                        lastError ?: "No se pudieron subir los archivos seleccionados"
                }
            } finally {
                _transferStatus.value = null
            }
        }
    }

    fun generateAndUploadSampleWav(
        folderId: String,
        title: String,
        genre: UrbanGenre = UrbanGenre.DEFAULT
    ) {
        val key = _masterKey.value ?: return
        checkCloudTransferAllowed()?.let { blockReason ->
            _toastMessage.value = blockReason
            return
        }
        viewModelScope.launch {
            try {
                _transferStatus.value = TransferStatus("Generando WAV 48kHz...", 0.05f)
                val parsed = withContext(Dispatchers.Default) {
                    offlineStorage.createStudioWavSample(
                        title = title.ifBlank { "DRIPZ Studio Master 48kHz" },
                        genre = genre
                    )
                }
                val deviceId = keyStoreManager.getOrCreateDeviceId(currentUserId)
                repository.uploadEncryptedTrack(
                    userId = currentUserId,
                    parsed = parsed,
                    folderId = folderId,
                    deviceId = deviceId,
                    masterKey = key,
                    onProgress = { pct ->
                        _transferStatus.value = TransferStatus("Subiendo WAV (${(pct * 100).toInt()}%)", pct)
                    }
                ).onSuccess {
                    _offlineCacheTick.update { it + 1 }
                    _toastMessage.value = "Pista WAV 48kHz (${genre.label}) lista"
                    syncCurrentDevice(DripzCryptoEngine.keyFingerprint(key))
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Error al subir WAV"
                }
            } finally {
                _transferStatus.value = null
            }
        }
    }

    fun downloadTrackOffline(track: DecryptedTrack) {
        if (!isCloudBacked) {
            _toastMessage.value = "En modo invitado tus canciones ya están en este dispositivo"
            return
        }
        val key = _masterKey.value ?: return
        checkCloudTransferAllowed()?.let { blockReason ->
            _toastMessage.value = blockReason
            return
        }
        viewModelScope.launch {
            try {
                _transferStatus.value = TransferStatus("Descargando ${track.title}...", 0.08f)
                downloadNotifier.showProgress(track, 0.08f)
                repository.downloadTrackForOffline(
                    userId = currentUserId,
                    trackId = track.id,
                    wrappedDekB64 = track.wrappedDekB64,
                    masterKey = key,
                    onProgress = { pct ->
                        _transferStatus.value = TransferStatus("Descargando offline (${(pct * 100).toInt()}%)", pct)
                        downloadNotifier.showProgress(track, pct)
                    }
                ).onSuccess {
                    _offlineCacheTick.update { it + 1 }
                    downloadNotifier.showCompleted(track)
                    _toastMessage.value = "Disponible sin conexión: ${track.title}"
                    syncCurrentDevice(DripzCryptoEngine.keyFingerprint(key))
                }.onFailure { err ->
                    downloadNotifier.showFailed(track, err.localizedMessage)
                    _toastMessage.value = err.localizedMessage ?: "Error al descargar"
                }
            } finally {
                _transferStatus.value = null
            }
        }
    }

    fun removeOfflineCache(track: DecryptedTrack) {
        viewModelScope.launch {
            offlineStorage.deleteOfflineTrack(currentUserId, track.id)
            _offlineCacheTick.update { it + 1 }
            _toastMessage.value = "Copia offline eliminada (sigue segura en la nube)"
        }
    }

    fun exportTrackToUri(track: DecryptedTrack, outputStream: OutputStream) {
        val key = _masterKey.value ?: return
        viewModelScope.launch {
            _transferStatus.value = TransferStatus("Exportando ${track.title}...", 0.5f)
            repository.exportDecryptedTrack(
                userId = currentUserId,
                trackId = track.id,
                wrappedDekB64 = track.wrappedDekB64,
                masterKey = key,
                outputStream = outputStream
            ).onSuccess {
                _offlineCacheTick.update { it + 1 }
                _toastMessage.value = "Canción guardada en tu almacenamiento"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Error al exportar"
            }
            _transferStatus.value = null
        }
    }

    private fun collectFolderSubtreeWithPaths(rootFolder: DecryptedFolder): List<Pair<List<String>, DecryptedTrack>> {
        val allFolders = (foldersState.value as? UiState.Success)?.data ?: emptyList()
        val allTracks = (tracksState.value as? UiState.Success)?.data ?: emptyList()
        val pathByFolderId = linkedMapOf<String, List<String>>()
        val queue = ArrayDeque<Pair<DecryptedFolder, List<String>>>()
        queue.add(rootFolder to emptyList())
        pathByFolderId[rootFolder.id] = emptyList()
        while (queue.isNotEmpty()) {
            val (cur, relPath) = queue.removeFirst()
            allFolders.filter { it.parentFolderId == cur.id }.forEach { child ->
                if (child.id !in pathByFolderId) {
                    val nextPath = relPath + child.name
                    pathByFolderId[child.id] = nextPath
                    queue.addLast(child to nextPath)
                }
            }
        }
        return allTracks.mapNotNull { track ->
            pathByFolderId[track.folderId]?.let { rel -> rel to track }
        }
    }

    fun downloadFolderOffline(folder: DecryptedFolder) {
        if (!isCloudBacked) {
            _toastMessage.value = "En modo invitado tus archivos ya están guardados en este dispositivo"
            return
        }
        val key = _masterKey.value ?: return
        val folderTracks = collectFolderSubtreeWithPaths(folder).map { it.second }
        if (folderTracks.isEmpty()) {
            _toastMessage.value = "La carpeta \"${folder.name}\" no tiene canciones para descargar"
            return
        }
        val pendingTracks = folderTracks.filter { !it.cachedOffline && it.cloudSynced }
        if (pendingTracks.isEmpty()) {
            _toastMessage.value = "Todas las canciones de \"${folder.name}\" ya están disponibles sin conexión"
            return
        }
        checkCloudTransferAllowed()?.let { blockReason ->
            _toastMessage.value = blockReason
            return
        }
        viewModelScope.launch {
            val total = pendingTracks.size
            var completed = 0
            var lastError: String? = null
            try {
                pendingTracks.forEachIndexed { idx, track ->
                    _transferStatus.value = TransferStatus(
                        label = "Descargando (${idx + 1}/$total): ${track.title}",
                        progress = idx.toFloat() / total
                    )
                    downloadNotifier.showFolderProgress(
                        folderId = folder.id,
                        folderName = folder.name,
                        completedCount = idx,
                        totalCount = total,
                        currentTrackTitle = track.title,
                        progress = idx.toFloat() / total
                    )
                    repository.downloadTrackForOffline(
                        userId = currentUserId,
                        trackId = track.id,
                        wrappedDekB64 = track.wrappedDekB64,
                        masterKey = key,
                        onProgress = { itemPct ->
                            val overall = (idx + itemPct) / total.toFloat()
                            _transferStatus.value = TransferStatus(
                                label = "Descargando (${idx + 1}/$total): ${track.title}",
                                progress = overall
                            )
                            downloadNotifier.showFolderProgress(
                                folderId = folder.id,
                                folderName = folder.name,
                                completedCount = idx,
                                totalCount = total,
                                currentTrackTitle = track.title,
                                progress = overall
                            )
                        }
                    ).onSuccess {
                        completed++
                    }.onFailure { err ->
                        lastError = err.localizedMessage
                    }
                }
                _offlineCacheTick.update { it + 1 }
                if (completed > 0) {
                    downloadNotifier.showFolderCompleted(folder.id, folder.name, completed)
                    syncCurrentDevice(DripzCryptoEngine.keyFingerprint(key))
                } else {
                    downloadNotifier.showFolderFailed(folder.id, folder.name, lastError)
                }
                _toastMessage.value = when {
                    completed == total -> "Carpeta \"${folder.name}\" lista sin conexión ($completed audios)"
                    completed > 0 -> "$completed/$total audios descargados de \"${folder.name}\""
                    else -> lastError ?: "No se pudo descargar la carpeta"
                }
            } finally {
                _transferStatus.value = null
            }
        }
    }

    fun exportFolderToSaf(folder: DecryptedFolder, targetTreeUri: Uri) {
        val key = _masterKey.value ?: return
        val items = collectFolderSubtreeWithPaths(folder)
        if (items.isEmpty()) {
            _toastMessage.value = "La carpeta \"${folder.name}\" no tiene canciones para guardar"
            return
        }
        val needsCloud = items.any { (_, t) -> !offlineStorage.isTrackCachedOffline(currentUserId, t.id) }
        if (needsCloud) {
            checkCloudTransferAllowed()?.let { blockReason ->
                _toastMessage.value = blockReason
                return
            }
        }
        viewModelScope.launch {
            try {
                _transferStatus.value = TransferStatus("Preparando carpeta \"${folder.name}\"...", 0.05f)
                val exportedCount = offlineStorage.exportFolderTreeToSaf(
                    targetTreeUri = targetTreeUri,
                    rootFolderName = folder.name,
                    tracksToExport = items,
                    readPlainBytes = { track ->
                        repository.streamTrackPlainBytes(
                            userId = currentUserId,
                            trackId = track.id,
                            wrappedDekB64 = track.wrappedDekB64,
                            masterKey = key
                        ).getOrThrow()
                    },
                    onProgress = { done, total, title ->
                        val pct = if (total > 0) done.toFloat() / total else 1f
                        _transferStatus.value = TransferStatus(
                            label = "Guardando en teléfono ($done/$total): $title",
                            progress = pct
                        )
                    }
                )
                _toastMessage.value = "Carpeta \"${folder.name}\" guardada en tu teléfono ($exportedCount archivos)"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.value = e.localizedMessage ?: "Error al guardar la carpeta en el dispositivo"
            } finally {
                _transferStatus.value = null
            }
        }
    }

    fun playTrack(track: DecryptedTrack, queue: List<DecryptedTrack>) {
        player.playTrack(track, queue)
    }

    fun playPlaylist(playlist: DecryptedPlaylist) {
        val allTracks = (tracksState.value as? UiState.Success)?.data ?: emptyList()
        player.playPlaylist(playlist, allTracks)
    }

    suspend fun prepareTrackForPlayback(track: DecryptedTrack): java.io.File? {
        val key = _masterKey.value ?: return null
        val dek = DripzCryptoEngine.unwrapDek(track.wrappedDekB64, key)
        if (offlineStorage.isTrackCachedOffline(currentUserId, track.id)) {
            return offlineStorage.preparePlaybackFile(
                userId = currentUserId,
                trackId = track.id,
                extension = track.audioFormat.fileExtension,
                dek = dek
            )
        }
        checkCloudTransferAllowed()?.let { reason ->
            throw IllegalStateException(reason)
        }
        val plainBytes = repository.streamTrackPlainBytes(
            userId = currentUserId,
            trackId = track.id,
            wrappedDekB64 = track.wrappedDekB64,
            masterKey = key
        ).getOrElse { err ->
            throw err
        }
        return offlineStorage.writeStreamingTempFile(
            trackId = track.id,
            extension = track.audioFormat.fileExtension,
            plainBytes = plainBytes
        )
    }

    fun togglePlayPause() = player.togglePlayPause()
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun playNext() = player.playNext()
    fun playPrevious() = player.playPrevious()
    fun toggleRepeatOne() = player.toggleRepeatOne()
    fun toggleShuffle() = player.toggleShuffle()
    fun toggleDolbyAtmos() = player.toggleDolbyAtmos()
    fun setMediaVolumeFraction(fraction: Float) = player.setMediaVolumeFraction(fraction)
    fun refreshMediaVolume() = player.refreshMediaVolume()
    fun dismissPlayerError() = player.dismissError()

    fun createPlaylist(name: String, initialTrackIds: List<String>, dolbyAtmosEnabled: Boolean) {
        val key = _masterKey.value ?: return
        viewModelScope.launch {
            repository.createPlaylist(currentUserId, name, initialTrackIds, dolbyAtmosEnabled, key)
                .onSuccess { _toastMessage.value = "Playlist personalizada creada" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al crear playlist" }
        }
    }

    fun addTrackToPlaylist(playlist: DecryptedPlaylist, trackId: String) {
        if (trackId in playlist.trackIds) {
            _toastMessage.value = "La pista ya está en \"${playlist.name}\""
            return
        }
        viewModelScope.launch {
            repository.updatePlaylistTracks(currentUserId, playlist.id, playlist.trackIds + trackId)
                .onSuccess { _toastMessage.value = "Agregada a \"${playlist.name}\"" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al actualizar playlist" }
        }
    }

    fun removeTrackFromPlaylist(playlist: DecryptedPlaylist, trackId: String) {
        viewModelScope.launch {
            repository.updatePlaylistTracks(currentUserId, playlist.id, playlist.trackIds - trackId)
                .onSuccess { _toastMessage.value = "Pista quitada de \"${playlist.name}\"" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al actualizar playlist" }
        }
    }

    fun togglePlaylistDolbyAtmos(playlist: DecryptedPlaylist) {
        viewModelScope.launch {
            repository.updatePlaylistDolbyAtmos(currentUserId, playlist.id, !playlist.dolbyAtmosEnabled)
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al cambiar Dolby Atmos" }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(currentUserId, playlistId)
                .onSuccess { _toastMessage.value = "Playlist eliminada" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al eliminar playlist" }
        }
    }

    fun toggleFavorite(track: DecryptedTrack) {
        viewModelScope.launch {
            repository.toggleFavorite(currentUserId, track.id, !track.favorite)
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al actualizar" }
        }
    }

    fun renameTrack(track: DecryptedTrack, newTitle: String, newArtist: String) {
        val key = _masterKey.value ?: return
        val cleanTitle = newTitle.trim().take(80)
        if (cleanTitle.isEmpty()) {
            _toastMessage.value = "El nombre del archivo no puede estar vacío"
            return
        }
        val cleanArtist = newArtist.trim().ifBlank { track.artist.ifBlank { "Archivo personal" } }.take(80)
        viewModelScope.launch {
            repository.renameTrack(
                userId = currentUserId,
                trackId = track.id,
                newTitle = cleanTitle,
                newArtist = cleanArtist,
                masterKey = key
            ).onSuccess {
                player.refreshTrackMetadata(track.id, cleanTitle, cleanArtist)
                _toastMessage.value = "Archivo renombrado a \"$cleanTitle\""
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Error al renombrar archivo"
            }
        }
    }

    fun updateTrackTagsAndCover(
        track: DecryptedTrack,
        newTitle: String,
        newArtist: String,
        newGenre: UrbanGenre,
        newCoverUri: Uri?,
        clearCover: Boolean
    ) {
        val key = _masterKey.value ?: return
        val cleanTitle = newTitle.trim().take(80)
        if (cleanTitle.isEmpty()) {
            _toastMessage.value = "El título no puede estar vacío"
            return
        }
        val cleanArtist = newArtist.trim().ifBlank { "Archivo personal" }.take(80)
        viewModelScope.launch {
            val coverBytes = if (!clearCover && newCoverUri != null) {
                offlineStorage.compressCoverUri(newCoverUri)
                    ?: run {
                        _toastMessage.value = "No se pudo procesar la imagen seleccionada"
                        return@launch
                    }
            } else {
                null
            }
            repository.updateTrackTagsAndCover(
                userId = currentUserId,
                trackId = track.id,
                wrappedDekB64 = track.wrappedDekB64,
                newTitle = cleanTitle,
                newArtist = cleanArtist,
                newGenre = newGenre,
                newCoverBytes = coverBytes,
                clearCover = clearCover,
                masterKey = key
            ).onSuccess {
                player.refreshTrackArtworkAndTags(
                    trackId = track.id,
                    newTitle = cleanTitle,
                    newArtist = cleanArtist,
                    newGenre = newGenre,
                    newCoverBytes = coverBytes,
                    clearCover = clearCover
                )
                _toastMessage.value = "Etiquetas y carátula actualizadas"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Error al actualizar etiquetas"
            }
        }
    }

    fun updateTrackLyrics(track: DecryptedTrack, rawLyrics: String) {
        val key = _masterKey.value ?: return
        val clean = rawLyrics.trim()
        val hasSynced = LrcParser.hasSyncedTimestamps(clean)
        viewModelScope.launch {
            repository.updateTrackLyrics(
                userId = currentUserId,
                trackId = track.id,
                wrappedDekB64 = track.wrappedDekB64,
                lyricsText = clean,
                masterKey = key
            ).onSuccess {
                player.refreshTrackLyrics(track.id, clean, hasSynced)
                _toastMessage.value = if (clean.isEmpty()) {
                    "Letra eliminada"
                } else if (hasSynced) {
                    "Letra sincronizada guardada con E2EE"
                } else {
                    "Letra guardada con E2EE"
                }
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Error al guardar letra"
            }
        }
    }

    fun moveTrackToFolder(track: DecryptedTrack, newFolderId: String) {
        viewModelScope.launch {
            repository.moveTrackToFolder(currentUserId, track.id, track.folderId, newFolderId)
                .onSuccess { _toastMessage.value = "Pista movida de carpeta" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al mover" }
        }
    }

    fun moveTracksToFolder(tracks: List<DecryptedTrack>, newFolderId: String) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            var movedCount = 0
            tracks.forEach { track ->
                if (track.folderId != newFolderId) {
                    val res = repository.moveTrackToFolder(currentUserId, track.id, track.folderId, newFolderId)
                    if (res.isSuccess) movedCount++
                }
            }
            _toastMessage.value = if (movedCount == 1) {
                "1 archivo movido"
            } else {
                "$movedCount archivos movidos"
            }
        }
    }

    fun deleteTrack(track: DecryptedTrack) {
        viewModelScope.launch {
            if (playerState.value.currentTrack?.id == track.id) {
                player.stopAndClear()
            }
            repository.deleteTrack(
                userId = currentUserId,
                trackId = track.id,
                folderId = track.folderId,
                originalSizeBytes = track.originalSizeBytes
            ).onSuccess {
                _offlineCacheTick.update { it + 1 }
                _toastMessage.value = "Pista eliminada de la nube y del dispositivo"
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Error al eliminar pista"
            }
        }
    }

    fun deleteTracks(tracks: List<DecryptedTrack>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val currentId = playerState.value.currentTrack?.id
            if (currentId != null && tracks.any { it.id == currentId }) {
                player.stopAndClear()
            }
            var deletedCount = 0
            tracks.forEach { track ->
                val res = repository.deleteTrack(
                    userId = currentUserId,
                    trackId = track.id,
                    folderId = track.folderId,
                    originalSizeBytes = track.originalSizeBytes
                )
                if (res.isSuccess) deletedCount++
            }
            _offlineCacheTick.update { it + 1 }
            _toastMessage.value = if (deletedCount == 1) {
                "1 archivo eliminado"
            } else {
                "$deletedCount archivos eliminados"
            }
        }
    }

    fun syncNow() {
        val lock = vaultLockState.value as? VaultLockState.Unlocked ?: return
        checkCloudTransferAllowed()?.let { reason ->
            _toastMessage.value = reason
            return
        }
        viewModelScope.launch {
            syncCurrentDevice(lock.keyFingerprint)
            val cfg = themeConfig.value
            if (cfg.syncServerEnabled && isCloudBacked) {
                val res = ServerSyncClient.checkServerReachability(cfg.syncServerHost)
                _serverHealth.value = res
                _toastMessage.value = if (res.status == ServerCheckStatus.ONLINE) {
                    "Sincronizado con ${cfg.syncServerHost} (${res.latencyMs} ms)"
                } else {
                    "Biblioteca sincronizada · ${cfg.syncServerHost}: ${res.message}"
                }
            } else {
                _toastMessage.value = if (isCloudBacked) "Biblioteca sincronizada" else "Biblioteca local actualizada"
            }
        }
    }

    fun registerCompanionDevice(name: String, platform: DevicePlatform) {
        val lock = vaultLockState.value as? VaultLockState.Unlocked ?: return
        viewModelScope.launch {
            val id = "${platform.name.lowercase().take(3)}_${java.util.UUID.randomUUID().toString().replace("-", "").take(12)}"
            repository.registerOrHeartbeatDevice(
                userId = currentUserId,
                deviceId = id,
                keyFingerprint = lock.keyFingerprint,
                offlineTracksCount = 0L,
                platform = platform,
                customName = name
            ).onSuccess {
                _toastMessage.value = "${platform.label} vinculado a tu cuenta DRIPZ"
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "No se pudo vincular dispositivo"
            }
        }
    }

    fun removeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.removeDevice(currentUserId, deviceId)
                .onSuccess { _toastMessage.value = "Dispositivo desvinculado" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Error al desvincular" }
        }
    }

    private suspend fun syncCurrentDevice(fingerprint: String) {
        val deviceId = keyStoreManager.getOrCreateDeviceId(currentUserId)
        val offlineCount = offlineStorage.getCachedTrackIds(currentUserId).size.toLong()
        repository.registerOrHeartbeatDevice(
            userId = currentUserId,
            deviceId = deviceId,
            keyFingerprint = fingerprint,
            offlineTracksCount = offlineCount,
            platform = DevicePlatform.ANDROID
        )
    }

    fun setPalette(palette: DarkPalettePreset) {
        viewModelScope.launch { themeRepository.setPalette(palette) }
    }

    fun setAccent(accent: AccentPreset) {
        viewModelScope.launch { themeRepository.setAccent(accent) }
    }

    fun setShowWaveform(enabled: Boolean) {
        viewModelScope.launch { themeRepository.setShowWaveform(enabled) }
    }

    fun setCompactMode(enabled: Boolean) {
        viewModelScope.launch { themeRepository.setCompactMode(enabled) }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setOfflineOnlyMode(enabled)
            _toastMessage.value = if (enabled) "Modo sin conexión activado" else "Conexión a la nube habilitada"
        }
    }

    fun setAllowWifi(enabled: Boolean) {
        viewModelScope.launch { themeRepository.setAllowWifi(enabled) }
    }

    fun setAllowMobileData(enabled: Boolean) {
        viewModelScope.launch { themeRepository.setAllowMobileData(enabled) }
    }

    fun setSyncServerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setSyncServerEnabled(enabled)
            _toastMessage.value = if (enabled) {
                "Servidor ${themeConfig.value.syncServerHost} activado"
            } else {
                "Servidor remoto desactivado"
            }
        }
    }

    fun selectOrAddServer(rawHost: String) {
        val validated = ServerSyncClient.validateServerHost(rawHost).getOrElse { err ->
            _toastMessage.value = err.message ?: "Dominio inválido"
            return
        }
        viewModelScope.launch {
            themeRepository.selectOrAddServer(validated)
            _serverHealth.value = ServerHealthResult(
                host = validated,
                status = ServerCheckStatus.IDLE,
                message = "Servidor HTTPS seleccionado"
            )
            _toastMessage.value = "Servidor configurado: $validated"
            if (checkCloudTransferAllowed() == null) {
                testActiveServerConnection(validated)
            }
        }
    }

    fun removeCustomServer(host: String) {
        if (host == DEFAULT_SYNC_SERVER_HOST) {
            _toastMessage.value = "El servidor principal $DEFAULT_SYNC_SERVER_HOST no se puede eliminar"
            return
        }
        viewModelScope.launch {
            themeRepository.removeServer(host)
            _toastMessage.value = "Servidor $host eliminado"
        }
    }

    fun testActiveServerConnection(overrideHost: String? = null) {
        val targetHost = overrideHost ?: themeConfig.value.syncServerHost
        checkCloudTransferAllowed()?.let { reason ->
            _serverHealth.value = ServerHealthResult(
                host = targetHost,
                status = ServerCheckStatus.OFFLINE_BLOCKED,
                message = reason
            )
            _toastMessage.value = reason
            return
        }
        viewModelScope.launch {
            _serverHealth.value = ServerHealthResult(
                host = targetHost,
                status = ServerCheckStatus.CHECKING,
                message = "Verificando conexión TLS..."
            )
            val result = ServerSyncClient.checkServerReachability(targetHost)
            _serverHealth.value = result
            _toastMessage.value = "${result.host}: ${result.message}"
        }
    }

    fun clearPlaybackCache() {
        viewModelScope.launch {
            offlineStorage.clearPlaybackCache()
            _toastMessage.value = "Caché temporal de reproducción liberada"
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val next = themeConfig.value.equalizer.copy(enabled = enabled)
        viewModelScope.launch { themeRepository.setEqualizerConfig(next) }
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        val next = themeConfig.value.equalizer.copy(
            enabled = true,
            preset = preset,
            bandLevelsMb = preset.defaultBandsMb
        )
        viewModelScope.launch { themeRepository.setEqualizerConfig(next) }
    }

    fun setEqualizerBand(bandIndex: Int, levelMb: Int) {
        val current = themeConfig.value.equalizer
        val mutable = current.bandLevelsMb.toMutableList()
        while (mutable.size < 5) mutable.add(0)
        if (bandIndex in 0..4) {
            mutable[bandIndex] = levelMb.coerceIn(-1200, 1200)
        }
        val next = current.copy(
            enabled = true,
            preset = EqualizerPreset.CUSTOM,
            bandLevelsMb = mutable
        )
        viewModelScope.launch { themeRepository.setEqualizerConfig(next) }
    }

    fun setBassBoost(strength: Int) {
        val next = themeConfig.value.equalizer.copy(
            enabled = true,
            bassBoostStrength = strength.coerceIn(0, 1000)
        )
        viewModelScope.launch { themeRepository.setEqualizerConfig(next) }
    }

    fun setSpatialStrength(strength: Int) {
        val next = themeConfig.value.equalizer.copy(
            spatialStrength = strength.coerceIn(0, 1000)
        )
        viewModelScope.launch { themeRepository.setEqualizerConfig(next) }
    }

    fun setLoudnessGain(gainMb: Int) {
        val next = themeConfig.value.equalizer.copy(
            enabled = true,
            loudnessGainMb = gainMb.coerceIn(0, 1000)
        )
        viewModelScope.launch { themeRepository.setEqualizerConfig(next) }
    }

    fun resetEqualizer() {
        val next = EqualizerConfig(
            enabled = true,
            preset = EqualizerPreset.STUDIO_FLAT,
            bandLevelsMb = EqualizerPreset.STUDIO_FLAT.defaultBandsMb,
            bassBoostStrength = 0,
            spatialStrength = 750,
            loudnessGainMb = 0
        )
        viewModelScope.launch {
            themeRepository.setEqualizerConfig(next)
            _toastMessage.value = "Ecualizador restablecido a plano"
        }
    }

    fun clearVaultError() {
        _vaultError.value = null
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun offlineStorageBytes(): Long = offlineStorage.getTotalOfflineBytes(currentUserId)

    override fun onCleared() {
        super.onCleared()
        player.release()
    }

    private companion object {
        const val TAG = "DripzVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
