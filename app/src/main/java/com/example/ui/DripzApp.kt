package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.crypto.DeviceKeyStoreManager
import com.example.data.local.AudioLyricsExtractor
import com.example.data.local.LocalGuestRepository
import com.example.data.local.NetworkStatusMonitor
import com.example.data.local.OfflineVaultStorage
import com.example.data.local.ThemePreferencesRepository
import com.example.data.model.DecryptedFolder
import com.example.data.model.DecryptedTrack
import com.example.data.model.ThemeConfig
import com.example.data.remote.DripzLibraryRepository
import com.example.data.remote.VaultRepository
import com.example.ai.MechanicHealthLevel
import com.example.notifications.OfflineDownloadNotifier
import com.example.player.DripzAudioPlayer
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.AddTrackToPlaylistDialog
import com.example.ui.components.CenterNeonPlayerButton
import com.example.ui.components.CurvedNeonBottomBar
import com.example.ui.components.DeleteTrackConfirmDialog
import com.example.ui.components.DripzStarIcon
import com.example.ui.components.EditTrackTagsAndCoverDialog
import com.example.ui.components.LyricsEditorDialog
import com.example.ui.components.MechanicAiSheet
import com.example.ui.components.MeltingCupIcon
import com.example.ui.components.MoveTrackDialog
import com.example.ui.components.PlayerAndPlaylistSheetContent
import com.example.ui.components.ProfileSheetContent
import com.example.ui.components.QuickSearchOverlay
import com.example.ui.components.RenameTrackDialog
import com.example.ui.components.TrackActionsSheetContent
import com.example.ui.components.UploadAudioDialog
import com.example.ui.components.UploadTransferManagerSheet
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.FoldersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.DripzSuccess
import com.example.ui.theme.DripzTheme
import com.example.ui.vault.VaultLockScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val ROUTE_FOLDERS = "folders"
private const val ROUTE_EQUALIZER = "equalizer"
private const val ROUTE_UPLOAD = "upload"
private const val ROUTE_SETTINGS = "settings"

private fun routeOrder(route: String?): Int = when (route) {
    ROUTE_FOLDERS -> 0
    ROUTE_EQUALIZER -> 1
    ROUTE_UPLOAD -> 2
    ROUTE_SETTINGS -> 3
    else -> 0
}

@Composable
fun DripzRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeRepo = remember { ThemePreferencesRepository(context.applicationContext) }
    val themeConfig by themeRepo.themeConfigFlow.collectAsState(initial = ThemeConfig())
    val isGuestMode by themeRepo.isGuestModeFlow.collectAsState(initial = false)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    DripzTheme(
        palette = themeConfig.palette,
        accent = themeConfig.accent
    ) {
        val user = currentUser
        if (user == null && !isGuestMode) {
            AuthScreen(
                onAuthSuccess = {
                    scope.launch { themeRepo.setGuestMode(false) }
                    currentUser = Firebase.auth.currentUser
                },
                onContinueAsGuest = {
                    scope.launch { themeRepo.setGuestMode(true) }
                }
            )
        } else {
            val isGuest = (user == null)
            val uid = user?.uid ?: LocalGuestRepository.GUEST_USER_ID
            val displayName = user?.displayName ?: user?.email?.substringBefore('@') ?: "Invitado"
            val email = user?.email ?: "Invitado local"
            key(uid, isGuest) {
                AuthenticatedDripzShell(
                    currentUserId = uid,
                    userDisplayName = displayName,
                    userEmail = email,
                    isGuestSession = isGuest,
                    onExitGuestToGoogle = {
                        scope.launch { themeRepo.setGuestMode(false) }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedDripzShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    isGuestSession: Boolean,
    onExitGuestToGoogle: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: DripzViewModel = viewModel(
        key = "${currentUserId}_$isGuestSession",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val offline = OfflineVaultStorage(app)
                val repo: DripzLibraryRepository = if (isGuestSession) {
                    LocalGuestRepository(app, offline)
                } else {
                    val dbId = app.getString(R.string.firestore_database_id)
                    VaultRepository(FirebaseFirestore.getInstance(dbId), offline)
                }
                val keyStore = DeviceKeyStoreManager(app)
                val themeRepo = ThemePreferencesRepository(app)
                val networkMonitor = NetworkStatusMonitor(app)
                val downloadNotifier = OfflineDownloadNotifier(app)
                lateinit var vmRef: DripzViewModel
                val player = DripzAudioPlayer(app) { track ->
                    vmRef.prepareTrackForPlayback(track)
                }
                vmRef = DripzViewModel(
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    repository = repo,
                    offlineStorage = offline,
                    keyStoreManager = keyStore,
                    themeRepository = themeRepo,
                    networkMonitor = networkMonitor,
                    downloadNotifier = downloadNotifier,
                    player = player,
                    isGuestSession = isGuestSession
                )
                vmRef
            }
        }
    )

    val lockState by viewModel.vaultLockState.collectAsStateWithLifecycle()
    val foldersState by viewModel.foldersState.collectAsStateWithLifecycle()
    val tracksState by viewModel.tracksState.collectAsStateWithLifecycle()
    val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val networkTransport by viewModel.networkTransport.collectAsStateWithLifecycle()
    val serverHealth by viewModel.serverHealth.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val trackFilter by viewModel.trackFilter.collectAsStateWithLifecycle()
    val transferStatus by viewModel.transferStatus.collectAsStateWithLifecycle()
    val uploadQueueState by viewModel.uploadQueueState.collectAsStateWithLifecycle()
    val mechanicReport by viewModel.mechanicReport.collectAsStateWithLifecycle()
    val mechanicAiState by viewModel.mechanicAiState.collectAsStateWithLifecycle()
    val mechanicMessages by viewModel.mechanicMessages.collectAsStateWithLifecycle()
    val vaultError by viewModel.vaultError.collectAsStateWithLifecycle()
    val profileError by viewModel.profileErrorMessage.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isUnlockBusy by viewModel.isUnlockBusy.collectAsStateWithLifecycle()

    val performSignOut: () -> Unit = {
        if (isGuestSession) {
            scope.launch {
                viewModel.cleanupBeforeSignOut()
                onExitGuestToGoogle()
            }
        } else {
            signOut(
                credentialManager = credentialManager,
                scope = scope,
                onPreSignOutCleanup = { viewModel.cleanupBeforeSignOut() }
            )
        }
    }

    when (val currentLock = lockState) {
        is VaultLockState.Checking,
        is VaultLockState.NeedsSetup,
        is VaultLockState.Locked -> {
            VaultLockScreen(
                lockState = currentLock,
                defaultDisplayName = userDisplayName,
                defaultRecoveryEmail = userEmail,
                isBusy = isUnlockBusy,
                errorMessage = vaultError,
                profileErrorMessage = profileError,
                onCreateProfile = { displayName, username, recoveryEmail ->
                    viewModel.clearVaultError()
                    viewModel.createProfile(displayName, username, recoveryEmail)
                },
                onUnlockLegacyProfile = { pass, prof ->
                    viewModel.clearVaultError()
                    viewModel.unlockLegacyProfile(pass, prof)
                },
                onSignOut = performSignOut
            )
        }
        is VaultLockState.Unlocked -> {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_FOLDERS
            val snackbarHostState = remember { SnackbarHostState() }

            var showUploadModal by remember { mutableStateOf(false) }
            var uploadDefaultFolderId by remember { mutableStateOf("") }
            var pendingUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
            var pendingFileNames by remember { mutableStateOf<List<String>>(emptyList()) }
            var pendingSourceFolderName by remember { mutableStateOf<String?>(null) }
            var isScanningFolder by remember { mutableStateOf(false) }
            var pendingUploadLyrics by remember { mutableStateOf("") }

            var activeMenuTrack by remember { mutableStateOf<DecryptedTrack?>(null) }
            var trackPendingRename by remember { mutableStateOf<DecryptedTrack?>(null) }
            var trackPendingTagsEdit by remember { mutableStateOf<DecryptedTrack?>(null) }
            var pickedCoverUri by remember { mutableStateOf<Uri?>(null) }
            var clearCoverRequested by remember { mutableStateOf(false) }
            var trackPendingLyrics by remember { mutableStateOf<DecryptedTrack?>(null) }
            var importedEditorLyrics by remember { mutableStateOf<String?>(null) }
            var trackPendingDelete by remember { mutableStateOf<DecryptedTrack?>(null) }
            var trackPendingMove by remember { mutableStateOf<DecryptedTrack?>(null) }
            var trackPendingPlaylist by remember { mutableStateOf<DecryptedTrack?>(null) }
            var trackPendingExport by remember { mutableStateOf<DecryptedTrack?>(null) }
            var trackPendingOfflineDownload by remember { mutableStateOf<DecryptedTrack?>(null) }
            var folderPendingOfflineDownload by remember { mutableStateOf<DecryptedFolder?>(null) }
            var folderPendingSafExport by remember { mutableStateOf<DecryptedFolder?>(null) }
            var lyricsPickForEditor by remember { mutableStateOf(false) }
            var showPlayerHub by remember { mutableStateOf(false) }
            var showDevicesSheet by remember { mutableStateOf(false) }
            var showProfileSheet by remember { mutableStateOf(false) }
            var showQuickSearch by remember { mutableStateOf(false) }
            var showMechanicSheet by remember { mutableStateOf(false) }
            var showTransferManagerSheet by remember { mutableStateOf(false) }
            var pendingOpenFolderId by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(uploadQueueState.totalCount) {
                if (uploadQueueState.totalCount == 0) {
                    showTransferManagerSheet = false
                }
            }

            val openAudioLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    val merged = (pendingUris + uris).distinctBy { it.toString() }
                    pendingUris = merged
                    pendingSourceFolderName = null
                    scope.launch {
                        pendingFileNames = viewModel.readUriDisplayNames(merged)
                    }
                }
            }

            val openFolderTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    isScanningFolder = true
                    scope.launch {
                        val scan = viewModel.scanFolderTree(treeUri)
                        pendingUris = scan.audioUris
                        pendingFileNames = viewModel.readUriDisplayNames(scan.audioUris)
                        pendingSourceFolderName = scan.folderName
                        isScanningFolder = false
                        if (scan.audioUris.isEmpty()) {
                            snackbarHostState.showSnackbar("No se encontraron audios compatibles en \"${scan.folderName}\"")
                        }
                    }
                }
            }

            val exportFolderTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { targetTreeUri ->
                val targetFolder = folderPendingSafExport
                folderPendingSafExport = null
                if (targetTreeUri != null && targetFolder != null) {
                    viewModel.exportFolderToSaf(targetFolder, targetTreeUri)
                }
            }

            val pickCoverLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    pickedCoverUri = uri
                    clearCoverRequested = false
                }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ ->
                trackPendingOfflineDownload?.let { viewModel.downloadTrackOffline(it) }
                trackPendingOfflineDownload = null
                folderPendingOfflineDownload?.let { viewModel.downloadFolderOffline(it) }
                folderPendingOfflineDownload = null
            }

            val triggerOfflineDownload: (DecryptedTrack) -> Unit = { track ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    trackPendingOfflineDownload = track
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.downloadTrackOffline(track)
                }
            }

            val triggerFolderOfflineDownload: (DecryptedFolder) -> Unit = { folder ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    folderPendingOfflineDownload = folder
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.downloadFolderOffline(folder)
                }
            }

            val openLyricsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    val loaded = AudioLyricsExtractor.readLyricsFile(context, uri)
                    if (lyricsPickForEditor) {
                        importedEditorLyrics = loaded
                    } else {
                        pendingUploadLyrics = loaded
                    }
                }
            }

            val exportAudioLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("audio/*")
            ) { uri ->
                val track = trackPendingExport
                trackPendingExport = null
                if (uri != null && track != null) {
                    context.contentResolver.openOutputStream(uri)?.let { os ->
                        viewModel.exportTrackToUri(track, os)
                    }
                }
            }

            LaunchedEffect(showPlayerHub) {
                if (showPlayerHub) {
                    viewModel.refreshMediaVolume()
                }
            }

            LaunchedEffect(toastMessage) {
                val msg = toastMessage
                if (msg != null) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.consumeToast()
                }
            }

            LaunchedEffect(playerState.errorMessage) {
                val err = playerState.errorMessage
                if (err != null) {
                    snackbarHostState.showSnackbar(err)
                    viewModel.dismissPlayerError()
                }
            }

            val folders = (foldersState as? UiState.Success)?.data ?: emptyList()
            val playlists = (playlistsState as? UiState.Success)?.data ?: emptyList()

            val navigateToRoute: (String) -> Unit = { route ->
                if (currentRoute != route) {
                    navController.navigate(route) {
                        popUpTo(ROUTE_FOLDERS) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }

            val selectedIndex = when (currentRoute) {
                ROUTE_FOLDERS -> 0
                ROUTE_EQUALIZER -> 1
                ROUTE_UPLOAD -> 3
                ROUTE_SETTINGS -> 4
                else -> 0
            }

            val activeProfileDisplayName = currentLock.profile.displayName.ifBlank { userDisplayName }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.height(12.dp))
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_FOLDERS,
                                onClick = { navigateToRoute(ROUTE_FOLDERS) },
                                icon = {
                                    MeltingCupIcon(
                                        color = if (currentRoute == ROUTE_FOLDERS) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_folders)) }
                            )
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_EQUALIZER,
                                onClick = { navigateToRoute(ROUTE_EQUALIZER) },
                                icon = {
                                    DripzStarIcon(
                                        color = if (currentRoute == ROUTE_EQUALIZER) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_equalizer)) }
                            )
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_UPLOAD,
                                onClick = { navigateToRoute(ROUTE_UPLOAD) },
                                icon = {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.nav_upload))
                                },
                                label = { Text(stringResource(R.string.nav_upload)) }
                            )
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_SETTINGS,
                                onClick = { navigateToRoute(ROUTE_SETTINGS) },
                                icon = {
                                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.nav_settings))
                                },
                                label = { Text(stringResource(R.string.nav_settings)) }
                            )
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            DripzTopHeaderBar(
                                userDisplayName = activeProfileDisplayName,
                                isGuestSession = isGuestSession,
                                mechanicHealthLevel = mechanicReport.level,
                                onMechanicClick = {
                                    viewModel.runMechanicTelemetryScan()
                                    showMechanicSheet = true
                                },
                                onQuickSearchClick = { showQuickSearch = true },
                                onProfileClick = { showProfileSheet = true }
                            )
                        },
                        bottomBar = {
                            if (!useRail) {
                                CurvedNeonBottomBar(
                                    selectedIndex = selectedIndex,
                                    playerState = playerState,
                                    onSelectFolders = { navigateToRoute(ROUTE_FOLDERS) },
                                    onSelectEqualizer = { navigateToRoute(ROUTE_EQUALIZER) },
                                    onOpenPlayerHub = { showPlayerHub = true },
                                    onSelectUpload = { navigateToRoute(ROUTE_UPLOAD) },
                                    onSelectSettings = { navigateToRoute(ROUTE_SETTINGS) }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_FOLDERS,
                                enterTransition = {
                                    val from = routeOrder(initialState.destination.route)
                                    val to = routeOrder(targetState.destination.route)
                                    val forward = to >= from
                                    slideInHorizontally(
                                        animationSpec = tween(durationMillis = 270, easing = FastOutSlowInEasing),
                                        initialOffsetX = { fullWidth ->
                                            if (forward) (fullWidth * 0.14f).toInt() else -(fullWidth * 0.14f).toInt()
                                        }
                                    ) + fadeIn(
                                        animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
                                    ) + scaleIn(
                                        initialScale = 0.985f,
                                        animationSpec = tween(durationMillis = 270, easing = FastOutSlowInEasing)
                                    )
                                },
                                exitTransition = {
                                    val from = routeOrder(initialState.destination.route)
                                    val to = routeOrder(targetState.destination.route)
                                    val forward = to >= from
                                    slideOutHorizontally(
                                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                        targetOffsetX = { fullWidth ->
                                            if (forward) -(fullWidth * 0.10f).toInt() else (fullWidth * 0.10f).toInt()
                                        }
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                    )
                                },
                                popEnterTransition = {
                                    val from = routeOrder(initialState.destination.route)
                                    val to = routeOrder(targetState.destination.route)
                                    val forward = to >= from
                                    slideInHorizontally(
                                        animationSpec = tween(durationMillis = 270, easing = FastOutSlowInEasing),
                                        initialOffsetX = { fullWidth ->
                                            if (forward) (fullWidth * 0.14f).toInt() else -(fullWidth * 0.14f).toInt()
                                        }
                                    ) + fadeIn(
                                        animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
                                    ) + scaleIn(
                                        initialScale = 0.985f,
                                        animationSpec = tween(durationMillis = 270, easing = FastOutSlowInEasing)
                                    )
                                },
                                popExitTransition = {
                                    val from = routeOrder(initialState.destination.route)
                                    val to = routeOrder(targetState.destination.route)
                                    val forward = to >= from
                                    slideOutHorizontally(
                                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                        targetOffsetX = { fullWidth ->
                                            if (forward) -(fullWidth * 0.10f).toInt() else (fullWidth * 0.10f).toInt()
                                        }
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                    )
                                }
                            ) {
                                composable(ROUTE_FOLDERS) {
                                    FoldersScreen(
                                        foldersState = foldersState,
                                        tracksState = tracksState,
                                        playerState = playerState,
                                        isCloudBacked = viewModel.isCloudBacked,
                                        transferStatus = transferStatus,
                                        uploadQueueState = uploadQueueState,
                                        compactMode = themeConfig.compactMode,
                                        onOpenTransferManager = { showTransferManagerSheet = true },
                                        onPauseAllUploads = viewModel::pauseAllUploadTransfers,
                                        onResumeAllUploads = viewModel::resumeAllUploadTransfers,
                                        onDeleteAllOrClearUploads = viewModel::deleteAllUploadTransfers,
                                        onCreateFolder = viewModel::createFolder,
                                        onRenameFolder = viewModel::renameFolder,
                                        onMoveFolder = viewModel::moveFolder,
                                        onCopyFolder = viewModel::copyFolder,
                                        onDownloadFolderOffline = triggerFolderOfflineDownload,
                                        onExportFolderToDevice = { folder ->
                                            folderPendingSafExport = folder
                                            exportFolderTreeLauncher.launch(null)
                                        },
                                        onDeleteFolder = viewModel::deleteFolder,
                                        onUploadToFolder = { fId ->
                                            uploadDefaultFolderId = fId
                                            pendingUris = emptyList()
                                            pendingFileNames = emptyList()
                                            pendingSourceFolderName = null
                                            showUploadModal = true
                                        },
                                        onPlayTrack = { track, queue ->
                                            if (playerState.currentTrack?.id == track.id) {
                                                viewModel.togglePlayPause()
                                            } else {
                                                viewModel.playTrack(track, queue)
                                            }
                                        },
                                        onRenameTrack = viewModel::renameTrack,
                                        onMoveTracksToFolder = viewModel::moveTracksToFolder,
                                        onDeleteTracks = viewModel::deleteTracks,
                                        onTrackMenuClick = { activeMenuTrack = it },
                                        externalFolderIdRequest = pendingOpenFolderId,
                                        onExternalFolderIdConsumed = { pendingOpenFolderId = null }
                                    )
                                }

                                composable(ROUTE_EQUALIZER) {
                                    EqualizerScreen(
                                        playerState = playerState,
                                        equalizerConfig = themeConfig.equalizer,
                                        onToggleDolbyAtmos = viewModel::toggleDolbyAtmos,
                                        onToggleEqualizer = viewModel::setEqualizerEnabled,
                                        onSelectPreset = viewModel::selectEqualizerPreset,
                                        onBandChange = viewModel::setEqualizerBand,
                                        onBassBoostChange = viewModel::setBassBoost,
                                        onSpatialStrengthChange = viewModel::setSpatialStrength,
                                        onLoudnessGainChange = viewModel::setLoudnessGain,
                                        onToggleAntiDistortion = viewModel::setAntiDistortionLimiter,
                                        onOpenAiMechanicBassTune = {
                                            showMechanicSheet = true
                                            viewModel.runAiFullMechanicDiagnosis(
                                                "Ajusta mi ecualizador para tener bajos profundos y limpios sin nada de distorsión en 60Hz y 230Hz."
                                            )
                                        },
                                        onResetEqualizer = viewModel::resetEqualizer
                                    )
                                }

                                composable(ROUTE_UPLOAD) {
                                    VaultScreen(
                                        profile = currentLock.profile,
                                        keyFingerprint = currentLock.keyFingerprint,
                                        isCloudBacked = viewModel.isCloudBacked,
                                        tracksState = tracksState,
                                        playerState = playerState,
                                        searchQuery = searchQuery,
                                        activeFilter = trackFilter,
                                        transferStatus = transferStatus,
                                        uploadQueueState = uploadQueueState,
                                        compactMode = themeConfig.compactMode,
                                        offlineBytes = viewModel.offlineStorageBytes(),
                                        onOpenTransferManager = { showTransferManagerSheet = true },
                                        onPauseAllUploads = viewModel::pauseAllUploadTransfers,
                                        onResumeAllUploads = viewModel::resumeAllUploadTransfers,
                                        onDeleteAllOrClearUploads = viewModel::deleteAllUploadTransfers,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onFilterChange = viewModel::updateTrackFilter,
                                        onUploadClick = {
                                            uploadDefaultFolderId = ""
                                            pendingUris = emptyList()
                                            pendingFileNames = emptyList()
                                            pendingSourceFolderName = null
                                            showUploadModal = true
                                        },
                                        onGenerateSampleWavClick = {
                                            viewModel.generateAndUploadSampleWav("", "DRIPZ Beat Master 48kHz")
                                        },
                                        onPlayTrack = { track, queue ->
                                            if (playerState.currentTrack?.id == track.id) {
                                                viewModel.togglePlayPause()
                                            } else {
                                                viewModel.playTrack(track, queue)
                                            }
                                        },
                                        onDownloadOffline = triggerOfflineDownload,
                                        onTrackMenuClick = { activeMenuTrack = it }
                                    )
                                }

                                composable(ROUTE_SETTINGS) {
                                    SettingsScreen(
                                        themeConfig = themeConfig,
                                        isCloudBacked = viewModel.isCloudBacked,
                                        userEmail = userEmail,
                                        keyFingerprint = currentLock.keyFingerprint,
                                        cloudBytesUsed = currentLock.profile.totalBytesUsed,
                                        offlineBytesUsed = viewModel.offlineStorageBytes(),
                                        networkTransport = networkTransport,
                                        serverHealth = serverHealth,
                                        onSelectPalette = viewModel::setPalette,
                                        onSelectAccent = viewModel::setAccent,
                                        onToggleWaveform = viewModel::setShowWaveform,
                                        onToggleCompactMode = viewModel::setCompactMode,
                                        onToggleOfflineOnly = viewModel::setOfflineOnlyMode,
                                        onToggleAllowWifi = viewModel::setAllowWifi,
                                        onToggleAllowMobileData = viewModel::setAllowMobileData,
                                        onToggleSyncServer = viewModel::setSyncServerEnabled,
                                        onSelectOrAddServer = viewModel::selectOrAddServer,
                                        onRemoveServer = viewModel::removeCustomServer,
                                        onTestServer = { viewModel.testActiveServerConnection() },
                                        onClearPlaybackCache = viewModel::clearPlaybackCache,
                                        onOpenDevices = { showDevicesSheet = true },
                                        onSignOut = performSignOut
                                    )
                                }
                            }

                            if (useRail) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                    tonalElevation = 8.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(bottom = 12.dp)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                        CenterNeonPlayerButton(
                                            playerState = playerState,
                                            onClick = { showPlayerHub = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showQuickSearch,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150))
                ) {
                    val allTracks = (tracksState as? UiState.Success)?.data ?: emptyList()
                    QuickSearchOverlay(
                        folders = folders,
                        tracks = allTracks,
                        playlists = playlists,
                        playerState = playerState,
                        onDismiss = { showQuickSearch = false },
                        onPlayTrack = { track, queue ->
                            if (playerState.currentTrack?.id == track.id) {
                                viewModel.togglePlayPause()
                            } else {
                                viewModel.playTrack(track, queue)
                            }
                        },
                        onTrackMenuClick = { track ->
                            activeMenuTrack = track
                        },
                        onOpenFolder = { folder ->
                            showQuickSearch = false
                            pendingOpenFolderId = folder.id
                            navigateToRoute(ROUTE_FOLDERS)
                        },
                        onPlayPlaylist = { playlist ->
                            showQuickSearch = false
                            viewModel.playPlaylist(playlist)
                        }
                    )
                }
            }

            if (showUploadModal) {
                UploadAudioDialog(
                    folders = folders,
                    initialFolderId = uploadDefaultFolderId,
                    selectedUris = pendingUris,
                    selectedFileNames = pendingFileNames,
                    pickedSourceFolderName = pendingSourceFolderName,
                    isScanningFolder = isScanningFolder,
                    selectedLyricsText = pendingUploadLyrics,
                    onPickAudioClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                    onPickFolderClick = { openFolderTreeLauncher.launch(null) },
                    onRemoveUriAt = { index ->
                        if (index in pendingUris.indices) {
                            pendingUris = pendingUris.toMutableList().apply { removeAt(index) }
                            pendingFileNames = pendingFileNames.toMutableList().apply { removeAt(index) }
                        }
                    },
                    onClearSelectionClick = {
                        pendingUris = emptyList()
                        pendingFileNames = emptyList()
                        pendingSourceFolderName = null
                    },
                    onPickLyricsClick = {
                        lyricsPickForEditor = false
                        openLyricsLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                    },
                    onClearLyricsClick = { pendingUploadLyrics = "" },
                    onDismiss = {
                        showUploadModal = false
                        pendingUris = emptyList()
                        pendingFileNames = emptyList()
                        pendingSourceFolderName = null
                        pendingUploadLyrics = ""
                    },
                    onUploadUris = { uris, folderId, title, artist, genre, lyrics, autoCreateFolderName ->
                        viewModel.uploadAudioUris(
                            uris = uris,
                            folderId = folderId,
                            customTitle = title,
                            customArtist = artist,
                            selectedGenre = genre,
                            customLyrics = lyrics,
                            autoCreateFolderName = autoCreateFolderName
                        )
                        showUploadModal = false
                        pendingUris = emptyList()
                        pendingFileNames = emptyList()
                        pendingSourceFolderName = null
                        pendingUploadLyrics = ""
                    },
                    onGenerateSampleWav = { folderId, title, genre ->
                        viewModel.generateAndUploadSampleWav(folderId, title, genre)
                        showUploadModal = false
                        pendingUris = emptyList()
                        pendingFileNames = emptyList()
                        pendingSourceFolderName = null
                        pendingUploadLyrics = ""
                    }
                )
            }

            activeMenuTrack?.let { track ->
                ModalBottomSheet(
                    onDismissRequest = { activeMenuTrack = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ) {
                    TrackActionsSheetContent(
                        track = track,
                        onPlayNow = {
                            val allTracks = (tracksState as? UiState.Success)?.data ?: listOf(track)
                            viewModel.playTrack(track, allTracks)
                            activeMenuTrack = null
                        },
                        onRenameTrack = {
                            trackPendingRename = track
                            activeMenuTrack = null
                        },
                        onEditTagsAndCover = {
                            pickedCoverUri = null
                            clearCoverRequested = false
                            trackPendingTagsEdit = track
                            activeMenuTrack = null
                        },
                        onEditLyrics = {
                            importedEditorLyrics = null
                            trackPendingLyrics = track
                            activeMenuTrack = null
                        },
                        onAddToPlaylist = {
                            trackPendingPlaylist = track
                            activeMenuTrack = null
                        },
                        onRemoveOffline = {
                            viewModel.removeOfflineCache(track)
                            activeMenuTrack = null
                        },
                        onDownloadOffline = {
                            triggerOfflineDownload(track)
                            activeMenuTrack = null
                        },
                        onExportDecrypted = {
                            trackPendingExport = track
                            activeMenuTrack = null
                            exportAudioLauncher.launch("${track.title}.${track.audioFormat.fileExtension}")
                        },
                        onToggleFavorite = {
                            viewModel.toggleFavorite(track)
                            activeMenuTrack = null
                        },
                        onMoveToFolder = {
                            trackPendingMove = track
                            activeMenuTrack = null
                        },
                        onDeleteTrack = {
                            trackPendingDelete = track
                            activeMenuTrack = null
                        }
                    )
                }
            }

            trackPendingRename?.let { track ->
                RenameTrackDialog(
                    track = track,
                    onDismiss = { trackPendingRename = null },
                    onConfirm = { newTitle, newArtist ->
                        viewModel.renameTrack(track, newTitle, newArtist)
                        trackPendingRename = null
                    }
                )
            }

            trackPendingTagsEdit?.let { track ->
                EditTrackTagsAndCoverDialog(
                    track = track,
                    pickedCoverUri = pickedCoverUri,
                    clearCoverRequested = clearCoverRequested,
                    onPickCoverClick = {
                        pickCoverLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearCoverClick = {
                        pickedCoverUri = null
                        clearCoverRequested = true
                    },
                    onDismiss = {
                        trackPendingTagsEdit = null
                        pickedCoverUri = null
                        clearCoverRequested = false
                    },
                    onConfirm = { newTitle, newArtist, newGenre, coverUri, clearCover ->
                        viewModel.updateTrackTagsAndCover(
                            track = track,
                            newTitle = newTitle,
                            newArtist = newArtist,
                            newGenre = newGenre,
                            newCoverUri = coverUri,
                            clearCover = clearCover
                        )
                        trackPendingTagsEdit = null
                        pickedCoverUri = null
                        clearCoverRequested = false
                    }
                )
            }

            trackPendingLyrics?.let { track ->
                LyricsEditorDialog(
                    track = track,
                    importedLyricsText = importedEditorLyrics,
                    onConsumeImportedLyrics = { importedEditorLyrics = null },
                    onPickLrcFile = {
                        lyricsPickForEditor = true
                        openLyricsLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                    },
                    onDismiss = {
                        trackPendingLyrics = null
                        importedEditorLyrics = null
                    },
                    onSave = { updatedLyrics ->
                        viewModel.updateTrackLyrics(track, updatedLyrics)
                        trackPendingLyrics = null
                        importedEditorLyrics = null
                    }
                )
            }

            trackPendingDelete?.let { track ->
                DeleteTrackConfirmDialog(
                    tracksToDelete = listOf(track),
                    onDismiss = { trackPendingDelete = null },
                    onConfirm = {
                        viewModel.deleteTrack(track)
                        trackPendingDelete = null
                    }
                )
            }

            trackPendingMove?.let { track ->
                MoveTrackDialog(
                    track = track,
                    folders = folders,
                    onMoveTo = { targetFolderId ->
                        viewModel.moveTrackToFolder(track, targetFolderId)
                        trackPendingMove = null
                    },
                    onDismiss = { trackPendingMove = null }
                )
            }

            trackPendingPlaylist?.let { track ->
                AddTrackToPlaylistDialog(
                    track = track,
                    playlists = playlists,
                    onSelectPlaylist = { pl ->
                        viewModel.addTrackToPlaylist(pl, track.id)
                        trackPendingPlaylist = null
                    },
                    onQuickCreatePlaylist = { name ->
                        viewModel.createPlaylist(name, listOf(track.id), dolbyAtmosEnabled = true)
                        trackPendingPlaylist = null
                    },
                    onDismiss = { trackPendingPlaylist = null }
                )
            }

            if (showDevicesSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showDevicesSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ) {
                    Box(modifier = Modifier.height(540.dp)) {
                        DevicesScreen(
                            devicesState = devicesState,
                            keyFingerprint = currentLock.keyFingerprint,
                            activeServerHost = themeConfig.syncServerHost,
                            syncServerEnabled = themeConfig.syncServerEnabled,
                            serverHealth = serverHealth,
                            onSyncNow = viewModel::syncNow,
                            onRegisterCompanion = viewModel::registerCompanionDevice,
                            onRemoveDevice = viewModel::removeDevice
                        )
                    }
                }
            }

            if (showProfileSheet) {
                val tracksCount = (tracksState as? UiState.Success)?.data?.size ?: 0
                ModalBottomSheet(
                    onDismissRequest = { showProfileSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ) {
                    ProfileSheetContent(
                        userDisplayName = activeProfileDisplayName,
                        username = currentLock.profile.username,
                        recoveryEmail = currentLock.profile.recoveryEmail.ifBlank { if (isGuestSession) "" else userEmail },
                        userEmail = userEmail,
                        isGuestSession = isGuestSession,
                        activeServerHost = themeConfig.syncServerHost,
                        tracksCount = tracksCount,
                        foldersCount = folders.size,
                        playlistsCount = playlists.size,
                        cloudBytesUsed = currentLock.profile.totalBytesUsed,
                        offlineBytesUsed = viewModel.offlineStorageBytes(),
                        onUpdateAccountInfo = viewModel::updateProfileAccountInfo,
                        onOpenDevices = {
                            showProfileSheet = false
                            showDevicesSheet = true
                        },
                        onOpenSettings = {
                            showProfileSheet = false
                            navigateToRoute(ROUTE_SETTINGS)
                        },
                        onSignOut = {
                            showProfileSheet = false
                            performSignOut()
                        }
                    )
                }
            }

            if (showPlayerHub) {
                ModalBottomSheet(
                    onDismissRequest = { showPlayerHub = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ) {
                    PlayerAndPlaylistSheetContent(
                        playerState = playerState,
                        tracksState = tracksState,
                        playlistsState = playlistsState,
                        showWaveform = themeConfig.showWaveform,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekTo = viewModel::seekTo,
                        onNext = viewModel::playNext,
                        onPrevious = viewModel::playPrevious,
                        onToggleShuffle = viewModel::toggleShuffle,
                        onToggleRepeat = viewModel::toggleRepeatOne,
                        onToggleDolbyAtmos = viewModel::toggleDolbyAtmos,
                        onVolumeChange = viewModel::setMediaVolumeFraction,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onEditTagsAndCover = { track ->
                            pickedCoverUri = null
                            clearCoverRequested = false
                            trackPendingTagsEdit = track
                        },
                        onExportTrack = { track ->
                            trackPendingExport = track
                            exportAudioLauncher.launch("${track.title}.${track.audioFormat.fileExtension}")
                        },
                        onEditTrackLyrics = { track ->
                            importedEditorLyrics = null
                            trackPendingLyrics = track
                        },
                        onPlayTrack = viewModel::playTrack,
                        onPlayPlaylist = viewModel::playPlaylist,
                        onCreatePlaylist = viewModel::createPlaylist,
                        onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                        onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                        onTogglePlaylistDolbyAtmos = viewModel::togglePlaylistDolbyAtmos,
                        onDeletePlaylist = viewModel::deletePlaylist
                    )
                }
            }

            if (showTransferManagerSheet && uploadQueueState.totalCount > 0) {
                UploadTransferManagerSheet(
                    queueState = uploadQueueState,
                    onDismiss = { showTransferManagerSheet = false },
                    onToggleSelectAll = viewModel::toggleSelectAllUploadTransfers,
                    onToggleSelectItem = viewModel::toggleSelectUploadTransfer,
                    onPauseSelectedOrAll = viewModel::pauseSelectedOrAllTransfers,
                    onResumeSelectedOrAll = viewModel::resumeSelectedOrAllTransfers,
                    onDeleteSelectedOrAll = viewModel::deleteSelectedOrAllTransfers,
                    onPauseSingle = viewModel::pauseUploadTransfer,
                    onResumeSingle = viewModel::resumeUploadTransfer,
                    onDeleteSingle = viewModel::deleteUploadTransfer,
                    onRetryFailed = viewModel::retryFailedUploadTransfers,
                    onClearCompleted = viewModel::clearCompletedUploadTransfers
                )
            }
            if (showMechanicSheet) {
                MechanicAiSheet(
                    report = mechanicReport,
                    aiState = mechanicAiState,
                    messages = mechanicMessages,
                    autoCheckEvery5Min = themeConfig.mechanicAutoCheckEnabled,
                    onDismiss = { showMechanicSheet = false },
                    onToggleAutoCheck5Min = viewModel::setMechanicAutoCheckEnabled,
                    onScanNow = { viewModel.runMechanicTelemetryScan() },
                    onAutoRepairAll = viewModel::autoRepairSafeIssues,
                    onExecuteRepair = viewModel::executeMechanicRepair,
                    onApplyEqSuggestion = viewModel::applyAiEqSuggestion,
                    onRunAiDiagnosis = viewModel::runAiFullMechanicDiagnosis,
                    onAskQuestion = viewModel::askMechanicQuestion,
                    onClearChat = viewModel::clearMechanicChat
                )
            }
        }
    }
}

@Composable
private fun DripzTopHeaderBar(
    userDisplayName: String,
    isGuestSession: Boolean,
    mechanicHealthLevel: MechanicHealthLevel,
    onMechanicClick: () -> Unit,
    onQuickSearchClick: () -> Unit,
    onProfileClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val initial = userDisplayName.trim().firstOrNull()?.uppercaseChar()?.toString()

    Surface(
        color = MaterialTheme.colorScheme.surface
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_dripz_brand_logo),
                        contentDescription = "DRIPZ",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(30.dp)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isGuestSession) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "INVITADO",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val healthDotColor = when (mechanicHealthLevel) {
                        MechanicHealthLevel.OPTIMAL -> DripzSuccess
                        MechanicHealthLevel.ATTENTION -> MaterialTheme.colorScheme.tertiary
                        MechanicHealthLevel.CRITICAL -> MaterialTheme.colorScheme.error
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                onClickLabel = "Abrir Mecánico IA",
                                onClick = onMechanicClick
                            )
                            .testTag("top_ai_mechanic_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(primary.copy(alpha = 0.14f))
                                .border(1.dp, primary.copy(alpha = 0.5f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Mecánico IA DRIPZ",
                                tint = primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(healthDotColor)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                onClickLabel = "Buscador rápido",
                                onClick = onQuickSearchClick
                            )
                            .testTag("top_quick_search_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .border(1.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Buscador rápido",
                                tint = primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                onClickLabel = "Abrir perfil",
                                onClick = onProfileClick
                            )
                            .testTag("top_profile_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(primary.copy(alpha = 0.16f))
                                .border(1.5.dp, primary, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (initial != null) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = "Abrir perfil",
                                    tint = primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            )
        }
    }
}
