package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiEqSuggestion
import com.example.ai.AppTelemetrySnapshot
import com.example.ai.DripzAiMechanic
import com.example.ai.DripzTelemetryInspector
import com.example.ai.MechanicAiState
import com.example.ai.MechanicChatMessage
import com.example.ai.MechanicHealthReport
import com.example.ai.MechanicRepairAction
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
import com.example.ui.transfers.UploadQueueState
import com.example.ui.transfers.UploadTransferItem
import com.example.ui.transfers.UploadTransferStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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

    private val uploadQueueMutex = Mutex()
    private val uploadQueueItems = LinkedHashMap<String, UploadTransferItem>()
    private val uploadSelectedIds = LinkedHashSet<String>()
    private val liveProgressById = ConcurrentHashMap<String, Float>()
    private val activeUploadJobs = ConcurrentHashMap<String, Job>()
    private val reservedCloudBytes = AtomicLong(0L)
    private val progressEmitPending = AtomicBoolean(false)
    private val _uploadQueueState = MutableStateFlow(UploadQueueState(isCloudBacked = repository.isCloudBacked))
    val uploadQueueState: StateFlow<UploadQueueState> = _uploadQueueState.asStateFlow()

    private data class CachedDecryptedFolder(val signature: Int, val value: DecryptedFolder)
    private data class CachedDecryptedTrack(val signature: Int, val value: DecryptedTrack)
    private data class CachedDecryptedPlaylist(val signature: Int, val value: DecryptedPlaylist)

    private val folderDecryptCache = ConcurrentHashMap<String, CachedDecryptedFolder>()
    private val trackDecryptCache = ConcurrentHashMap<String, CachedDecryptedTrack>()
    private val playlistDecryptCache = ConcurrentHashMap<String, CachedDecryptedPlaylist>()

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

    private val aiMechanic = DripzAiMechanic()
    private val _mechanicReport = MutableStateFlow(MechanicHealthReport())
    val mechanicReport: StateFlow<MechanicHealthReport> = _mechanicReport.asStateFlow()

    private val _mechanicAiState = MutableStateFlow<MechanicAiState>(MechanicAiState.Idle)
    val mechanicAiState: StateFlow<MechanicAiState> = _mechanicAiState.asStateFlow()

    private val _mechanicMessages = MutableStateFlow<List<MechanicChatMessage>>(emptyList())
    val mechanicMessages: StateFlow<List<MechanicChatMessage>> = _mechanicMessages.asStateFlow()

    private var mechanicChatJob: Job? = null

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
                    val keySig = System.identityHashCode(key)
                    val decrypted = state.data.map { folder ->
                        var sig = keySig
                        sig = 31 * sig + folder.cipherNameB64.hashCode()
                        sig = 31 * sig + folder.colorToken.hashCode()
                        sig = 31 * sig + folder.iconKey.hashCode()
                        sig = 31 * sig + folder.parentFolderId.hashCode()
                        sig = 31 * sig + folder.trackCount.hashCode()
                        val cached = folderDecryptCache[folder.id]
                        if (cached != null && cached.signature == sig) {
                            cached.value
                        } else {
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
                            ).also { folderDecryptCache[folder.id] = CachedDecryptedFolder(sig, it) }
                        }
                    }.sortedBy { it.name.lowercase() }
                    UiState.Success(decrypted)
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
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
                    val keySig = System.identityHashCode(key)
                    val cachedIds = offlineStorage.getCachedTrackIds(currentUserId)
                    val decrypted = state.data.map { track ->
                        val isCachedOffline = track.id in cachedIds
                        var sig = keySig
                        sig = 31 * sig + track.folderId.hashCode()
                        sig = 31 * sig + track.cipherTitleB64.hashCode()
                        sig = 31 * sig + track.cipherArtistB64.hashCode()
                        sig = 31 * sig + track.cipherCoverB64.hashCode()
                        sig = 31 * sig + track.cipherLyricsB64.hashCode()
                        sig = 31 * sig + track.urbanGenre.hashCode()
                        sig = 31 * sig + track.favorite.hashCode()
                        sig = 31 * sig + track.cloudSynced.hashCode()
                        sig = 31 * sig + isCachedOffline.hashCode()
                        val cached = trackDecryptCache[track.id]
                        if (cached != null && cached.signature == sig) {
                            cached.value
                        } else {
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
                                cachedOffline = isCachedOffline,
                                spatialAudio = track.spatialAudio,
                                uploadedFromDeviceId = track.uploadedFromDeviceId,
                                createdAt = track.createdAt
                            ).also { trackDecryptCache[track.id] = CachedDecryptedTrack(sig, it) }
                        }
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    UiState.Success(decrypted)
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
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
                    val keySig = System.identityHashCode(key)
                    val decrypted = state.data.map { pl ->
                        var sig = keySig
                        sig = 31 * sig + pl.cipherNameB64.hashCode()
                        sig = 31 * sig + pl.trackIds.hashCode()
                        sig = 31 * sig + pl.dolbyAtmosEnabled.hashCode()
                        val cached = playlistDecryptCache[pl.id]
                        if (cached != null && cached.signature == sig) {
                            cached.value
                        } else {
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
                            ).also { playlistDecryptCache[pl.id] = CachedDecryptedPlaylist(sig, it) }
                        }
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    UiState.Success(decrypted)
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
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
                runMechanicTelemetryScan()
            }
        }

        // Reactive telemetry monitoring when player errors, track list, network, or upload queue change
        viewModelScope.launch {
            combine(
                playerState.map { it.errorMessage },
                uploadQueueState.map { it.failedCount },
                tracksState.map { (it as? UiState.Success)?.data?.size ?: 0 },
                networkTransport
            ) { _, _, _, _ -> Unit }.collect {
                runMechanicTelemetryScan()
            }
        }

        // 5-minute periodic mechanic check loop (auto-monitors app health like a car mechanic)
        viewModelScope.launch {
            while (true) {
                delay(MechanicHealthReport.FIVE_MINUTES_MS)
                if (themeConfig.value.mechanicAutoCheckEnabled) {
                    runMechanicTelemetryScan()
                }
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

    suspend fun readUriDisplayNames(uris: List<Uri>): List<String> =
        offlineStorage.readUriDisplayNames(uris)

    private fun emitUploadQueueSnapshotLocked() {
        _uploadQueueState.value = UploadQueueState(
            items = uploadQueueItems.values.map { item ->
                if (item.status == UploadTransferStatus.UPLOADING) {
                    item.copy(progress = liveProgressById[item.id] ?: item.progress)
                } else {
                    item
                }
            },
            selectedIds = uploadSelectedIds.toSet(),
            isCloudBacked = isCloudBacked
        )
    }

    private fun scheduleThrottledUploadProgressEmit() {
        if (!progressEmitPending.compareAndSet(false, true)) return
        viewModelScope.launch {
            delay(140L)
            uploadQueueMutex.withLock {
                emitUploadQueueSnapshotLocked()
                progressEmitPending.set(false)
            }
        }
    }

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
            val isSingle = uris.size == 1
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

            val names = offlineStorage.readUriDisplayNames(uris)
            val newItems = uris.mapIndexed { idx, uri ->
                val rawName = names.getOrElse(idx) { "audio_${idx + 1}" }
                val baseTitle = if (isSingle && !customTitle.isNullOrBlank()) {
                    customTitle.trim()
                } else {
                    rawName.substringBeforeLast('.').ifBlank { rawName }
                }
                UploadTransferItem(
                    id = "upl_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    uri = uri,
                    fileName = rawName,
                    displayTitle = baseTitle,
                    folderId = targetFolderId,
                    customTitle = if (isSingle) customTitle else null,
                    customArtist = if (isSingle) customArtist else null,
                    selectedGenre = selectedGenre,
                    customLyrics = if (isSingle) customLyrics else null,
                    status = UploadTransferStatus.QUEUED,
                    progress = 0f
                )
            }

            uploadQueueMutex.withLock {
                newItems.forEach { item -> uploadQueueItems[item.id] = item }
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    private fun pumpUploadQueue() {
        val key = _masterKey.value ?: return
        viewModelScope.launch {
            val toLaunch = mutableListOf<UploadTransferItem>()
            uploadQueueMutex.withLock {
                while (activeUploadJobs.size + toLaunch.size < MAX_CONCURRENT_UPLOADS) {
                    val next = uploadQueueItems.values.firstOrNull { item ->
                        item.status == UploadTransferStatus.QUEUED &&
                            !activeUploadJobs.containsKey(item.id) &&
                            toLaunch.none { it.id == item.id }
                    } ?: break
                    uploadQueueItems[next.id] = next.copy(
                        status = UploadTransferStatus.ANALYZING,
                        progress = 0.02f,
                        errorMessage = null
                    )
                    toLaunch.add(next)
                }
                if (toLaunch.isNotEmpty()) {
                    emitUploadQueueSnapshotLocked()
                }
            }
            if (toLaunch.isNotEmpty()) {
                val deviceId = keyStoreManager.getOrCreateDeviceId(currentUserId)
                toLaunch.forEach { item ->
                    val job = viewModelScope.launch {
                        runSingleUploadWorker(item, deviceId, key)
                    }
                    activeUploadJobs[item.id] = job
                }
            }
        }
    }

    private suspend fun runSingleUploadWorker(
        seedItem: UploadTransferItem,
        deviceId: String,
        key: SecretKey
    ) {
        var reservedBytes = 0L
        try {
            val parsedRaw = offlineStorage.readAndParseAudioUri(
                uri = seedItem.uri,
                selectedGenre = seedItem.selectedGenre,
                customLyrics = seedItem.customLyrics
            )
            val parsed = parsedRaw.copy(
                title = seedItem.customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: parsedRaw.title,
                artist = seedItem.customArtist?.trim()?.takeIf { it.isNotEmpty() } ?: parsedRaw.artist
            )
            val fileBytes = parsed.bytes.size.toLong()

            if (isCloudBacked) {
                val baseUsed = (vaultLockState.value as? VaultLockState.Unlocked)?.profile?.totalBytesUsed ?: 0L
                val totalAfter = baseUsed + reservedCloudBytes.addAndGet(fileBytes)
                reservedBytes = fileBytes
                if (totalAfter > CLOUD_STORAGE_QUOTA_BYTES) {
                    reservedCloudBytes.addAndGet(-reservedBytes)
                    reservedBytes = 0L
                    markTransferFailed(seedItem.id, "Límite de 50 GB alcanzado.")
                    return
                }
            }

            val stillUploading = uploadQueueMutex.withLock {
                val current = uploadQueueItems[seedItem.id]
                if (current == null || current.status == UploadTransferStatus.PAUSED) {
                    false
                } else {
                    uploadQueueItems[seedItem.id] = current.copy(
                        displayTitle = parsed.title,
                        sizeBytes = fileBytes,
                        status = UploadTransferStatus.UPLOADING,
                        progress = 0.05f
                    )
                    emitUploadQueueSnapshotLocked()
                    true
                }
            }
            if (!stillUploading) return

            val uploadResult = repository.uploadEncryptedTrack(
                userId = currentUserId,
                parsed = parsed,
                folderId = seedItem.folderId,
                deviceId = deviceId,
                masterKey = key,
                onProgress = { pct ->
                    liveProgressById[seedItem.id] = pct.coerceIn(0f, 0.99f)
                    scheduleThrottledUploadProgressEmit()
                }
            )

            uploadResult.onSuccess {
                var allBatchFinished = false
                var completedTotal = 0
                uploadQueueMutex.withLock {
                    liveProgressById.remove(seedItem.id)
                    val current = uploadQueueItems[seedItem.id]
                    if (current != null) {
                        uploadQueueItems[seedItem.id] = current.copy(
                            status = UploadTransferStatus.COMPLETED,
                            progress = 1f,
                            errorMessage = null
                        )
                    }
                    val remaining = uploadQueueItems.values.any {
                        it.status == UploadTransferStatus.QUEUED ||
                            it.status == UploadTransferStatus.ANALYZING ||
                            it.status == UploadTransferStatus.UPLOADING
                    }
                    if (!remaining) {
                        allBatchFinished = true
                        completedTotal = uploadQueueItems.values.count { it.status == UploadTransferStatus.COMPLETED }
                    }
                    emitUploadQueueSnapshotLocked()
                }
                _offlineCacheTick.update { it + 1 }
                if (allBatchFinished && completedTotal > 0) {
                    syncCurrentDevice(DripzCryptoEngine.keyFingerprint(key))
                    _toastMessage.value = if (completedTotal == 1) {
                        if (isCloudBacked) "Canción subida a tu nube de 50 GB" else "Canción guardada en modo invitado"
                    } else {
                        if (isCloudBacked) "$completedTotal canciones subidas a tu nube" else "$completedTotal canciones guardadas localmente"
                    }
                }
            }.onFailure { err ->
                markTransferFailed(seedItem.id, err.localizedMessage ?: "Error al subir ${parsed.title}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            markTransferFailed(seedItem.id, e.localizedMessage ?: "No se pudo leer el archivo")
        } finally {
            if (reservedBytes > 0L) {
                reservedCloudBytes.addAndGet(-reservedBytes)
            }
            activeUploadJobs.remove(seedItem.id)
            pumpUploadQueue()
        }
    }

    private suspend fun markTransferFailed(id: String, message: String) {
        uploadQueueMutex.withLock {
            val current = uploadQueueItems[id]
            if (current != null && current.status != UploadTransferStatus.PAUSED) {
                uploadQueueItems[id] = current.copy(
                    status = UploadTransferStatus.FAILED,
                    errorMessage = message
                )
                emitUploadQueueSnapshotLocked()
            }
        }
    }

    fun toggleSelectUploadTransfer(id: String) {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                if (id in uploadQueueItems) {
                    if (!uploadSelectedIds.add(id)) {
                        uploadSelectedIds.remove(id)
                    }
                    emitUploadQueueSnapshotLocked()
                }
            }
        }
    }

    fun toggleSelectAllUploadTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                if (uploadSelectedIds.size == uploadQueueItems.size && uploadQueueItems.isNotEmpty()) {
                    uploadSelectedIds.clear()
                } else {
                    uploadSelectedIds.clear()
                    uploadSelectedIds.addAll(uploadQueueItems.keys)
                }
                emitUploadQueueSnapshotLocked()
            }
        }
    }

    fun pauseUploadTransfer(id: String) {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                pauseIdsLocked(setOf(id))
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun resumeUploadTransfer(id: String) {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                resumeIdsLocked(setOf(id))
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun deleteUploadTransfer(id: String) {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                deleteIdsLocked(setOf(id))
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun pauseAllUploadTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                pauseIdsLocked(uploadQueueItems.keys.toSet())
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun resumeAllUploadTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                resumeIdsLocked(uploadQueueItems.keys.toSet())
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun deleteAllUploadTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                deleteIdsLocked(uploadQueueItems.keys.toSet())
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun pauseSelectedOrAllTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                val targetIds = if (uploadSelectedIds.isNotEmpty()) uploadSelectedIds.toSet() else uploadQueueItems.keys.toSet()
                pauseIdsLocked(targetIds)
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun resumeSelectedOrAllTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                val targetIds = if (uploadSelectedIds.isNotEmpty()) uploadSelectedIds.toSet() else uploadQueueItems.keys.toSet()
                resumeIdsLocked(targetIds)
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun deleteSelectedOrAllTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                val targetIds = if (uploadSelectedIds.isNotEmpty()) uploadSelectedIds.toSet() else uploadQueueItems.keys.toSet()
                deleteIdsLocked(targetIds)
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun retryFailedUploadTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                val failedIds = uploadQueueItems.values
                    .filter { it.status == UploadTransferStatus.FAILED }
                    .map { it.id }
                    .toSet()
                resumeIdsLocked(failedIds)
                emitUploadQueueSnapshotLocked()
            }
            pumpUploadQueue()
        }
    }

    fun clearCompletedUploadTransfers() {
        viewModelScope.launch {
            uploadQueueMutex.withLock {
                val doneIds = uploadQueueItems.values
                    .filter { it.status == UploadTransferStatus.COMPLETED }
                    .map { it.id }
                    .toSet()
                deleteIdsLocked(doneIds)
                emitUploadQueueSnapshotLocked()
            }
        }
    }

    private fun pauseIdsLocked(targetIds: Set<String>) {
        targetIds.forEach { id ->
            val current = uploadQueueItems[id] ?: return@forEach
            if (current.isPausable) {
                liveProgressById.remove(id)
                uploadQueueItems[id] = current.copy(
                    status = UploadTransferStatus.PAUSED,
                    progress = 0f
                )
                activeUploadJobs.remove(id)?.cancel()
            }
        }
    }

    private fun resumeIdsLocked(targetIds: Set<String>) {
        targetIds.forEach { id ->
            val current = uploadQueueItems[id] ?: return@forEach
            if (current.isResumable) {
                liveProgressById.remove(id)
                uploadQueueItems[id] = current.copy(
                    status = UploadTransferStatus.QUEUED,
                    progress = 0f,
                    errorMessage = null
                )
            }
        }
    }

    private fun deleteIdsLocked(targetIds: Set<String>) {
        targetIds.forEach { id ->
            liveProgressById.remove(id)
            activeUploadJobs.remove(id)?.cancel()
            uploadQueueItems.remove(id)
            uploadSelectedIds.remove(id)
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
            preset = EqualizerPreset.CLEAN_DEEP_BASS,
            bandLevelsMb = EqualizerPreset.CLEAN_DEEP_BASS.defaultBandsMb,
            bassBoostStrength = 350,
            spatialStrength = 750,
            loudnessGainMb = 150,
            antiDistortionLimiter = true
        )
        viewModelScope.launch {
            themeRepository.setEqualizerConfig(next)
            _toastMessage.value = "Ecualizador ajustado con bajos limpios anti-distorsión"
        }
    }

    fun setAntiDistortionLimiter(enabled: Boolean) {
        val next = themeConfig.value.equalizer.copy(antiDistortionLimiter = enabled)
        viewModelScope.launch {
            themeRepository.setEqualizerConfig(next)
            _toastMessage.value = if (enabled) {
                "Protección anti-distorsión activada"
            } else {
                "Protección anti-distorsión desactivada"
            }
        }
    }

    fun setMechanicAutoCheckEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themeRepository.setMechanicAutoCheckEnabled(enabled)
            if (enabled) runMechanicTelemetryScan()
            _toastMessage.value = if (enabled) {
                "Mecánico automático cada 5 min activado"
            } else {
                "Escaneo automático pausado (puedes escanear manualmente)"
            }
        }
    }

    private fun buildTelemetrySnapshot(): AppTelemetrySnapshot {
        val allTracks = (tracksState.value as? UiState.Success)?.data ?: emptyList()
        val brokenZeroChunk = if (isCloudBacked) {
            allTracks.count { it.cloudSynced && it.chunkCount == 0L && !it.cachedOffline }
        } else {
            0
        }
        val cloudBytes = (vaultLockState.value as? VaultLockState.Unlocked)?.profile?.totalBytesUsed ?: 0L
        return AppTelemetrySnapshot(
            isCloudBacked = isCloudBacked,
            isGuestSession = isGuestSession,
            networkTransport = networkTransport.value,
            themeConfig = themeConfig.value,
            playerState = playerState.value,
            uploadQueueState = uploadQueueState.value,
            totalTracks = allTracks.size,
            brokenZeroChunkTracksCount = brokenZeroChunk,
            cloudBytesUsed = cloudBytes,
            offlineBytesUsed = offlineStorage.getTotalOfflineBytes(currentUserId),
            playbackCacheBytes = offlineStorage.getPlaybackCacheBytes(),
            serverHealth = serverHealth.value
        )
    }

    fun runMechanicTelemetryScan(): MechanicHealthReport {
        val report = DripzTelemetryInspector.inspect(buildTelemetrySnapshot())
        _mechanicReport.value = report
        return report
    }

    fun applyAiEqSuggestion(suggestion: AiEqSuggestion) {
        val next = EqualizerConfig(
            enabled = true,
            preset = EqualizerPreset.CUSTOM,
            bandLevelsMb = suggestion.bandLevelsMb,
            bassBoostStrength = suggestion.bassBoostStrength,
            spatialStrength = suggestion.spatialStrength,
            loudnessGainMb = suggestion.loudnessGainMb,
            antiDistortionLimiter = suggestion.antiDistortionLimiter
        )
        viewModelScope.launch {
            themeRepository.setEqualizerConfig(next)
            _toastMessage.value = "Ajuste IA \"${suggestion.presetLabel}\" aplicado al ecualizador"
            runMechanicTelemetryScan()
        }
    }

    fun executeMechanicRepair(action: MechanicRepairAction) {
        when (action) {
            MechanicRepairAction.FIX_EQ_CLEAN_BASS -> {
                val clean = EqualizerConfig(
                    enabled = true,
                    preset = EqualizerPreset.CLEAN_DEEP_BASS,
                    bandLevelsMb = EqualizerPreset.CLEAN_DEEP_BASS.defaultBandsMb,
                    bassBoostStrength = 350,
                    spatialStrength = themeConfig.value.equalizer.spatialStrength,
                    loudnessGainMb = 120,
                    antiDistortionLimiter = true
                )
                viewModelScope.launch {
                    themeRepository.setEqualizerConfig(clean)
                    _toastMessage.value = "Ecualizador calibrado: bajos limpios sin distorsión"
                    runMechanicTelemetryScan()
                }
            }
            MechanicRepairAction.ENABLE_ANTI_DISTORTION -> setAntiDistortionLimiter(true)
            MechanicRepairAction.RETRY_FAILED_UPLOADS -> {
                retryFailedUploadTransfers()
                _toastMessage.value = "Reintentando transferencias fallidas..."
            }
            MechanicRepairAction.CLEAR_PLAYER_ERROR -> {
                player.dismissError()
                clearPlaybackCache()
                runMechanicTelemetryScan()
            }
            MechanicRepairAction.CLEAR_PLAYBACK_CACHE -> {
                clearPlaybackCache()
                runMechanicTelemetryScan()
            }
            MechanicRepairAction.TEST_SYNC_SERVER -> testActiveServerConnection()
            MechanicRepairAction.DISABLE_OFFLINE_BLOCK -> setOfflineOnlyMode(false)
            MechanicRepairAction.DELETE_BROKEN_ZERO_CHUNK_TRACKS -> {
                val broken = ((tracksState.value as? UiState.Success)?.data ?: emptyList())
                    .filter { it.cloudSynced && it.chunkCount == 0L && !it.cachedOffline }
                if (broken.isNotEmpty()) {
                    deleteTracks(broken)
                } else {
                    _toastMessage.value = "No hay pistas dañadas pendientes"
                }
            }
        }
    }

    fun autoRepairSafeIssues() {
        val findings = runMechanicTelemetryScan().findings
        val safeActions = findings.mapNotNull { it.repairAction }
            .filter { it != MechanicRepairAction.DELETE_BROKEN_ZERO_CHUNK_TRACKS }
            .distinct()
        if (safeActions.isEmpty()) {
            _toastMessage.value = "Todo está afinado al 100%, no hubo reparaciones automáticas pendientes"
            return
        }
        safeActions.forEach { executeMechanicRepair(it) }
    }

    fun runAiFullMechanicDiagnosis(userGoal: String) {
        mechanicChatJob?.cancel()
        val cleanGoal = userGoal.trim().ifBlank { "Revisa toda la app, corrige errores y ajusta el ecualizador sin distorsión." }
        val userMsg = MechanicChatMessage(
            id = "msg_${UUID.randomUUID().toString().take(8)}",
            isUser = true,
            text = cleanGoal
        )
        _mechanicMessages.update { it + userMsg }
        mechanicChatJob = viewModelScope.launch {
            _mechanicAiState.value = MechanicAiState.Analyzing
            val snapshot = buildTelemetrySnapshot()
            val result = aiMechanic.diagnoseAndTune(snapshot, cleanGoal)
            result.onSuccess { diag ->
                val formatted = buildString {
                    appendLine(diag.diagnosisSummary)
                    if (diag.warningsAndPrevention.isNotEmpty()) {
                        appendLine()
                        appendLine("Puntos detectados y prevención:")
                        diag.warningsAndPrevention.forEach { appendLine("• $it") }
                    }
                    if (diag.recommendedSteps.isNotEmpty()) {
                        appendLine()
                        appendLine("Ajustes recomendados:")
                        diag.recommendedSteps.forEach { appendLine("• $it") }
                    }
                    diag.eqSuggestion?.bassExplanation?.takeIf { it.isNotBlank() }?.let { tip ->
                        appendLine()
                        append("Tip bajos limpios: $tip")
                    }
                }.trim()
                val reply = MechanicChatMessage(
                    id = "msg_${UUID.randomUUID().toString().take(8)}",
                    isUser = false,
                    text = formatted,
                    eqSuggestion = diag.eqSuggestion,
                    repairActions = diag.repairActions
                )
                _mechanicMessages.update { it + reply }
                _mechanicAiState.value = MechanicAiState.Idle
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "No se pudo completar el diagnóstico con Gemini AI."
                _mechanicAiState.value = MechanicAiState.Error(msg)
                _mechanicMessages.update {
                    it + MechanicChatMessage(
                        id = "msg_${UUID.randomUUID().toString().take(8)}",
                        isUser = false,
                        text = msg,
                        isError = true
                    )
                }
            }
        }
    }

    fun askMechanicQuestion(question: String) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        mechanicChatJob?.cancel()
        val userMsg = MechanicChatMessage(
            id = "msg_${UUID.randomUUID().toString().take(8)}",
            isUser = true,
            text = clean
        )
        val historySnapshot = _mechanicMessages.value
        _mechanicMessages.update { it + userMsg }
        mechanicChatJob = viewModelScope.launch {
            _mechanicAiState.value = MechanicAiState.Analyzing
            val snapshot = buildTelemetrySnapshot()
            var latestText = ""
            try {
                aiMechanic.streamQuestion(snapshot, historySnapshot, clean).collect { partial ->
                    latestText = partial
                    _mechanicAiState.value = MechanicAiState.Streaming(partial)
                }
                if (latestText.isNotBlank()) {
                    _mechanicMessages.update {
                        it + MechanicChatMessage(
                            id = "msg_${UUID.randomUUID().toString().take(8)}",
                            isUser = false,
                            text = latestText
                        )
                    }
                    _mechanicAiState.value = MechanicAiState.Idle
                } else {
                    _mechanicAiState.value = MechanicAiState.Error("El Mecánico IA no devolvió respuesta.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Error al consultar al Mecánico IA."
                _mechanicAiState.value = MechanicAiState.Error(msg)
                _mechanicMessages.update {
                    it + MechanicChatMessage(
                        id = "msg_${UUID.randomUUID().toString().take(8)}",
                        isUser = false,
                        text = msg,
                        isError = true
                    )
                }
            }
        }
    }

    fun clearMechanicChat() {
        mechanicChatJob?.cancel()
        _mechanicMessages.value = emptyList()
        _mechanicAiState.value = MechanicAiState.Idle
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
        const val MAX_CONCURRENT_UPLOADS = 3
    }
}
