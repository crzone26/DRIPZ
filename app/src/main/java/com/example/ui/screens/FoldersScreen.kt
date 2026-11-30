package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DecryptedFolder
import com.example.data.model.DecryptedTrack
import com.example.data.model.FolderColorToken
import com.example.data.model.FolderIconKey
import com.example.player.PlayerUiState
import com.example.ui.TransferStatus
import com.example.ui.UiState
import com.example.ui.components.DeleteFolderConfirmDialog
import com.example.ui.components.DeleteTrackConfirmDialog
import com.example.ui.components.DripzStaggeredEntrance
import com.example.ui.components.FileManagerAudioRow
import com.example.ui.components.FileSelectionActionBar
import com.example.ui.components.FileSortOption
import com.example.ui.components.FolderActionsSheetContent
import com.example.ui.components.FolderDestinationMode
import com.example.ui.components.FolderEditorDialog
import com.example.ui.components.FolderMoveOrCopyDialog
import com.example.ui.components.InteractiveUploadProgressBanner
import com.example.ui.components.MeltingCupIcon
import com.example.ui.components.MoveTrackDialog
import com.example.ui.components.RenameTrackDialog
import com.example.ui.components.collectFolderSubtreeIds
import com.example.ui.components.folderColor
import com.example.ui.components.folderIcon
import com.example.ui.components.formatBytes
import com.example.ui.transfers.UploadQueueState

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    foldersState: UiState<List<DecryptedFolder>>,
    tracksState: UiState<List<DecryptedTrack>>,
    playerState: PlayerUiState,
    isCloudBacked: Boolean,
    transferStatus: TransferStatus?,
    uploadQueueState: UploadQueueState,
    compactMode: Boolean,
    onOpenTransferManager: () -> Unit,
    onPauseAllUploads: () -> Unit,
    onResumeAllUploads: () -> Unit,
    onDeleteAllOrClearUploads: () -> Unit,
    onCreateFolder: (String, FolderColorToken, FolderIconKey, String) -> Unit,
    onRenameFolder: (String, String, FolderColorToken, FolderIconKey) -> Unit,
    onMoveFolder: (String, String) -> Unit,
    onCopyFolder: (DecryptedFolder, String, String) -> Unit,
    onDownloadFolderOffline: (DecryptedFolder) -> Unit,
    onExportFolderToDevice: (DecryptedFolder) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onUploadToFolder: (String) -> Unit,
    onPlayTrack: (DecryptedTrack, List<DecryptedTrack>) -> Unit,
    onRenameTrack: (DecryptedTrack, String, String) -> Unit,
    onMoveTracksToFolder: (List<DecryptedTrack>, String) -> Unit,
    onDeleteTracks: (List<DecryptedTrack>) -> Unit,
    onTrackMenuClick: (DecryptedTrack) -> Unit,
    externalFolderIdRequest: String? = null,
    onExternalFolderIdConsumed: () -> Unit = {}
) {
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var fileQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(FileSortOption.RECENT) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(externalFolderIdRequest) {
        if (externalFolderIdRequest != null) {
            selectedFolderId = externalFolderIdRequest.takeIf { it.isNotBlank() }
            fileQuery = ""
            selectionMode = false
            selectedTrackIds = emptySet()
            onExternalFolderIdConsumed()
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var activeMenuFolder by remember { mutableStateOf<DecryptedFolder?>(null) }
    var editingFolder by remember { mutableStateOf<DecryptedFolder?>(null) }
    var folderPendingMove by remember { mutableStateOf<DecryptedFolder?>(null) }
    var folderPendingCopy by remember { mutableStateOf<DecryptedFolder?>(null) }
    var folderPendingDelete by remember { mutableStateOf<DecryptedFolder?>(null) }

    var trackPendingRename by remember { mutableStateOf<DecryptedTrack?>(null) }
    var tracksPendingDelete by remember { mutableStateOf<List<DecryptedTrack>>(emptyList()) }
    var tracksPendingBatchMove by remember { mutableStateOf<List<DecryptedTrack>>(emptyList()) }

    val haptics = LocalHapticFeedback.current
    val folders = (foldersState as? UiState.Success)?.data ?: emptyList()
    val tracks = (tracksState as? UiState.Success)?.data ?: emptyList()
    val activeFolder = folders.firstOrNull { it.id == selectedFolderId }

    val currentDirTracks = remember(tracks, activeFolder) {
        if (activeFolder != null) {
            tracks.filter { it.folderId == activeFolder.id }
        } else {
            tracks.filter { it.folderId.isBlank() }
        }
    }

    val filteredSortedTracks = remember(currentDirTracks, fileQuery, sortOption) {
        val q = fileQuery.trim().lowercase()
        val matched = if (q.isEmpty()) {
            currentDirTracks
        } else {
            currentDirTracks.filter { track ->
                track.title.lowercase().contains(q) ||
                    track.artist.lowercase().contains(q) ||
                    track.audioFormat.label.lowercase().contains(q)
            }
        }
        when (sortOption) {
            FileSortOption.RECENT -> matched.sortedByDescending { it.createdAt?.seconds ?: 0L }
            FileSortOption.NAME_ASC -> matched.sortedBy { it.title.lowercase() }
            FileSortOption.FORMAT -> matched.sortedWith(
                compareBy<DecryptedTrack> { it.audioFormat.label }.thenBy { it.title.lowercase() }
            )
            FileSortOption.SIZE_DESC -> matched.sortedByDescending { it.originalSizeBytes }
        }
    }

    val currentParentId = activeFolder?.id.orEmpty()
    val childFolders = remember(folders, currentParentId, fileQuery) {
        val levelFolders = folders.filter { it.parentFolderId == currentParentId }
        val q = fileQuery.trim().lowercase()
        if (q.isEmpty()) levelFolders else levelFolders.filter { it.name.lowercase().contains(q) }
    }

    val currentDirBytes = remember(currentDirTracks) {
        currentDirTracks.sumOf { it.originalSizeBytes }
    }

    val clearSelection = {
        selectionMode = false
        selectedTrackIds = emptySet()
    }

    val navigateUpFolder: () -> Unit = {
        clearSelection()
        val parentId = activeFolder?.parentFolderId?.takeIf { it.isNotBlank() }
        selectedFolderId = parentId
        fileQuery = ""
    }

    BackHandler(enabled = selectionMode || activeFolder != null) {
        if (selectionMode) {
            clearSelection()
        } else {
            navigateUpFolder()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(horizontal = 10.dp)
    ) {
        AnimatedContent(
            targetState = activeFolder,
            transitionSpec = {
                val enteringFolder = targetState != null
                (slideInHorizontally(
                    animationSpec = tween(250, easing = FastOutSlowInEasing),
                    initialOffsetX = { if (enteringFolder) (it * 0.16f).toInt() else -(it * 0.16f).toInt() }
                ) + fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (enteringFolder) -(it * 0.12f).toInt() else (it * 0.12f).toInt() }
                    ) + fadeOut(tween(180, easing = FastOutSlowInEasing)))
            },
            label = "folders_header_transition"
        ) { folderHeaderTarget ->
            if (folderHeaderTarget != null) {
                val accent = folderColor(folderHeaderTarget.colorToken)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = navigateUpFolder,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver atrás"
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = folderIcon(folderHeaderTarget.iconKey),
                            contentDescription = null,
                            tint = accent
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DRIPZ / ${folderHeaderTarget.name.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentDirTracks.size} audios · ${formatBytes(currentDirBytes)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentDirTracks.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (selectionMode) clearSelection() else selectionMode = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_file_selection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = "Seleccionar archivos",
                                tint = if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("create_subfolder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = "Nueva subcarpeta"
                        )
                    }
                    IconButton(
                        onClick = { activeMenuFolder = folderHeaderTarget },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("active_folder_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Opciones de carpeta"
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        MeltingCupIcon(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "DRIPZ / GESTOR",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Carpetas y Archivos",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (currentDirTracks.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    if (selectionMode) clearSelection() else selectionMode = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("toggle_file_selection_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Checklist,
                                    contentDescription = "Seleccionar archivos",
                                    tint = if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledIconButton(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(6.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Crear nueva carpeta"
                            )
                        }
                    }
                }
            }
        }

        // Minimalist Search & Sort Controls
        OutlinedTextField(
            value = fileQuery,
            onValueChange = { fileQuery = it },
            placeholder = {
                Text(
                    if (activeFolder != null) "Buscar archivo en ${activeFolder.name}..."
                    else "Filtrar carpetas o archivos de audio..."
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (fileQuery.isNotEmpty()) {
                    IconButton(onClick = { fileQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("file_manager_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileSortOption.entries.forEach { option ->
                FilterChip(
                    selected = sortOption == option,
                    onClick = { sortOption = option },
                    label = { Text(option.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        InteractiveUploadProgressBanner(
            queueState = uploadQueueState,
            onOpenManager = onOpenTransferManager,
            onPauseAll = onPauseAllUploads,
            onResumeAll = onResumeAllUploads,
            onDeleteAllOrClear = onDeleteAllOrClearUploads,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        transferStatus?.let { status ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { status.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = selectionMode,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
            ) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(160))
        ) {
            val selectedTracksList = filteredSortedTracks.filter { it.id in selectedTrackIds }
            val allSelected = filteredSortedTracks.isNotEmpty() && selectedTracksList.size == filteredSortedTracks.size
            FileSelectionActionBar(
                selectedCount = selectedTracksList.size,
                allSelected = allSelected,
                onSelectAllToggle = {
                    selectedTrackIds = if (allSelected) {
                        emptySet()
                    } else {
                        filteredSortedTracks.map { it.id }.toSet()
                    }
                },
                onMoveSelected = {
                    if (selectedTracksList.isNotEmpty()) {
                        tracksPendingBatchMove = selectedTracksList
                    }
                },
                onDeleteSelected = {
                    if (selectedTracksList.isNotEmpty()) {
                        tracksPendingDelete = selectedTracksList
                    }
                },
                onCancelSelection = clearSelection,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        when (foldersState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = foldersState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is UiState.Success -> {
                AnimatedContent(
                    targetState = activeFolder,
                    contentKey = { it?.id ?: "__root__" },
                    transitionSpec = {
                        val enteringFolder = targetState != null
                        (slideInHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            initialOffsetX = { if (enteringFolder) (it * 0.16f).toInt() else -(it * 0.16f).toInt() }
                        ) + fadeIn(tween(230, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                targetOffsetX = { if (enteringFolder) -(it * 0.10f).toInt() else (it * 0.10f).toInt() }
                            ) + fadeOut(tween(180, easing = FastOutSlowInEasing)))
                    },
                    label = "folders_directory_transition"
                ) { dirFolder ->
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (dirFolder != null) {
                            item {
                                DripzStaggeredEntrance(index = 0, triggerKey = dirFolder.id) {
                                    OutlinedButton(
                                        onClick = { onUploadToFolder(dirFolder.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 2.dp),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text("Subir audio a \"${dirFolder.name}\"")
                                    }
                                }
                            }
                        } else if (folders.isEmpty()) {
                            item {
                                DripzStaggeredEntrance(index = 0, triggerKey = "root_empty") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            MeltingCupIcon(
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(38.dp)
                                            )
                                            Text(
                                                text = "Organiza tu gestor de archivos DRIPZ",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Toca + para crear carpetas de cualquier género o subgénero. Mantén presionada una carpeta para descargar, mover, copiar, renombrar o eliminar.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (childFolders.isNotEmpty()) {
                            item {
                                Text(
                                    text = if (dirFolder == null) {
                                        "CARPETAS (${childFolders.size})"
                                    } else {
                                        "SUBCARPETAS (${childFolders.size})"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            itemsIndexed(
                                items = childFolders.chunked(2),
                                key = { _, pair -> pair.joinToString("_") { it.id } }
                            ) { rowIdx, pair ->
                                DripzStaggeredEntrance(
                                    index = rowIdx,
                                    triggerKey = dirFolder?.id ?: "root",
                                    modifier = Modifier.animateItem()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { folder ->
                                            val subtreeIds = remember(folder.id, folders) {
                                                collectFolderSubtreeIds(folder.id, folders)
                                            }
                                            val folderTracks = tracks.filter { it.folderId in subtreeIds }
                                            val folderBytes = folderTracks.sumOf { it.originalSizeBytes }
                                            val subCount = (subtreeIds.size - 1).coerceAtLeast(0)
                                            val accent = folderColor(folder.colorToken)
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .combinedClickable(
                                                        onClick = {
                                                            clearSelection()
                                                            fileQuery = ""
                                                            selectedFolderId = folder.id
                                                        },
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            activeMenuFolder = folder
                                                        }
                                                    )
                                                    .testTag("folder_card_${folder.id}"),
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(36.dp)
                                                                .clip(RoundedCornerShape(4.dp))
                                                                .background(accent.copy(alpha = 0.16f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = folderIcon(folder.iconKey),
                                                                contentDescription = null,
                                                                tint = accent
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = { activeMenuFolder = folder },
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("folder_menu_${folder.id}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.MoreVert,
                                                                contentDescription = "Opciones de ${folder.name}",
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    Column(
                                                        modifier = Modifier.padding(end = 8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(
                                                            text = folder.name,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val metaLabel = buildString {
                                                            if (subCount > 0) {
                                                                append("$subCount ${if (subCount == 1) "carpeta" else "carpetas"} · ")
                                                            }
                                                            append("${folderTracks.size} ${if (folderTracks.size == 1) "audio" else "audios"} · ${formatBytes(folderBytes)}")
                                                        }
                                                        Text(
                                                            text = metaLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (dirFolder != null) {
                                        "ARCHIVOS (${filteredSortedTracks.size})"
                                    } else {
                                        "ARCHIVOS EN RAÍZ (${filteredSortedTracks.size})"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (filteredSortedTracks.isNotEmpty()) {
                                    Text(
                                        text = formatBytes(filteredSortedTracks.sumOf { it.originalSizeBytes }),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (filteredSortedTracks.isEmpty()) {
                            item {
                                DripzStaggeredEntrance(index = 1, triggerKey = dirFolder?.id ?: "root") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (fileQuery.isNotBlank()) "Sin coincidencias" else "Sin archivos de audio aquí",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (fileQuery.isNotBlank()) {
                                                    "Prueba con otro nombre, artista o formato (FLAC, EC3, WAV, MP3)."
                                                } else {
                                                    "Sube pistas a esta ubicación o mueve canciones desde tu biblioteca."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(filteredSortedTracks, key = { _, track -> track.id }) { idx, track ->
                                val isCurrent = playerState.currentTrack?.id == track.id
                                val isSelected = track.id in selectedTrackIds
                                DripzStaggeredEntrance(
                                    index = idx + 1,
                                    triggerKey = dirFolder?.id ?: "root",
                                    modifier = Modifier.animateItem()
                                ) {
                                    FileManagerAudioRow(
                                        track = track,
                                        isPlayingNow = isCurrent && playerState.isPlaying,
                                        isCurrentlyLoaded = isCurrent,
                                        selectionMode = selectionMode,
                                        isSelected = isSelected,
                                        compactMode = compactMode,
                                        onRowClick = {
                                            if (selectionMode) {
                                                selectedTrackIds = if (isSelected) {
                                                    selectedTrackIds - track.id
                                                } else {
                                                    selectedTrackIds + track.id
                                                }
                                            } else {
                                                onPlayTrack(track, filteredSortedTracks)
                                            }
                                        },
                                        onRowLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            selectionMode = true
                                            selectedTrackIds = selectedTrackIds + track.id
                                        },
                                        onRenameClick = { trackPendingRename = track },
                                        onDeleteClick = { tracksPendingDelete = listOf(track) },
                                        onMoreClick = { onTrackMenuClick(track) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        FolderEditorDialog(
            initialName = "",
            initialColor = FolderColorToken.CYAN,
            initialIcon = FolderIconKey.FOLDER,
            title = if (activeFolder != null) "Nueva subcarpeta en \"${activeFolder.name}\"" else "Nueva carpeta",
            confirmLabel = "Crear",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, color, icon ->
                onCreateFolder(name, color, icon, activeFolder?.id.orEmpty())
                showCreateDialog = false
            }
        )
    }

    activeMenuFolder?.let { menuFolder ->
        val subtreeIds = remember(menuFolder.id, folders) {
            collectFolderSubtreeIds(menuFolder.id, folders)
        }
        val folderTracks = tracks.filter { it.folderId in subtreeIds }
        val totalBytes = folderTracks.sumOf { it.originalSizeBytes }
        val subfoldersCount = (subtreeIds.size - 1).coerceAtLeast(0)
        val allCachedOffline = folderTracks.isNotEmpty() && folderTracks.all { it.cachedOffline }

        ModalBottomSheet(
            onDismissRequest = { activeMenuFolder = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        ) {
            FolderActionsSheetContent(
                folder = menuFolder,
                tracksCount = folderTracks.size,
                subfoldersCount = subfoldersCount,
                totalBytes = totalBytes,
                isCloudBacked = isCloudBacked,
                allCachedOffline = allCachedOffline,
                onDownloadOffline = {
                    activeMenuFolder = null
                    onDownloadFolderOffline(menuFolder)
                },
                onExportToDevice = {
                    activeMenuFolder = null
                    onExportFolderToDevice(menuFolder)
                },
                onMoveFolder = {
                    activeMenuFolder = null
                    folderPendingMove = menuFolder
                },
                onCopyFolder = {
                    activeMenuFolder = null
                    folderPendingCopy = menuFolder
                },
                onRenameFolder = {
                    activeMenuFolder = null
                    editingFolder = menuFolder
                },
                onDeleteFolder = {
                    activeMenuFolder = null
                    folderPendingDelete = menuFolder
                }
            )
        }
    }

    editingFolder?.let { folder ->
        FolderEditorDialog(
            initialName = folder.name,
            initialColor = folder.colorToken,
            initialIcon = folder.iconKey,
            title = "Renombrar carpeta",
            confirmLabel = "Guardar",
            onDismiss = { editingFolder = null },
            onConfirm = { name, color, icon ->
                onRenameFolder(folder.id, name, color, icon)
                editingFolder = null
            }
        )
    }

    folderPendingMove?.let { folder ->
        FolderMoveOrCopyDialog(
            folder = folder,
            mode = FolderDestinationMode.MOVE,
            allFolders = folders,
            onDismiss = { folderPendingMove = null },
            onConfirmMove = { targetParentId ->
                onMoveFolder(folder.id, targetParentId)
                folderPendingMove = null
            },
            onConfirmCopy = { _, _ -> }
        )
    }

    folderPendingCopy?.let { folder ->
        FolderMoveOrCopyDialog(
            folder = folder,
            mode = FolderDestinationMode.COPY,
            allFolders = folders,
            onDismiss = { folderPendingCopy = null },
            onConfirmMove = { _ -> },
            onConfirmCopy = { targetParentId, newName ->
                onCopyFolder(folder, targetParentId, newName)
                folderPendingCopy = null
            }
        )
    }

    folderPendingDelete?.let { folder ->
        DeleteFolderConfirmDialog(
            folder = folder,
            onDismiss = { folderPendingDelete = null },
            onConfirm = {
                onDeleteFolder(folder.id)
                if (selectedFolderId == folder.id) {
                    selectedFolderId = folder.parentFolderId.takeIf { it.isNotBlank() }
                    clearSelection()
                }
                folderPendingDelete = null
            }
        )
    }

    trackPendingRename?.let { track ->
        RenameTrackDialog(
            track = track,
            onDismiss = { trackPendingRename = null },
            onConfirm = { newTitle, newArtist ->
                onRenameTrack(track, newTitle, newArtist)
                trackPendingRename = null
            }
        )
    }

    if (tracksPendingDelete.isNotEmpty()) {
        DeleteTrackConfirmDialog(
            tracksToDelete = tracksPendingDelete,
            onDismiss = { tracksPendingDelete = emptyList() },
            onConfirm = {
                onDeleteTracks(tracksPendingDelete)
                tracksPendingDelete = emptyList()
                if (selectionMode) clearSelection()
            }
        )
    }

    if (tracksPendingBatchMove.isNotEmpty()) {
        MoveTrackDialog(
            title = "Mover ${tracksPendingBatchMove.size} ${if (tracksPendingBatchMove.size == 1) "archivo" else "archivos"}",
            folders = folders,
            onMoveTo = { targetFolderId ->
                onMoveTracksToFolder(tracksPendingBatchMove, targetFolderId)
                tracksPendingBatchMove = emptyList()
                clearSelection()
            },
            onDismiss = { tracksPendingBatchMove = emptyList() }
        )
    }
}
