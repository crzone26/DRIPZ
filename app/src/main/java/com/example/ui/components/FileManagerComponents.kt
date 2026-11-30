package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DecryptedFolder
import com.example.data.model.DecryptedTrack
import com.example.data.model.FolderColorToken
import com.example.data.model.FolderIconKey
import com.example.ui.theme.DripzSuccess
import com.example.ui.theme.LocalDripzTokens

enum class FileSortOption(val label: String) {
    RECENT("Recientes"),
    NAME_ASC("A–Z"),
    FORMAT("Formato"),
    SIZE_DESC("Tamaño")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileManagerAudioRow(
    track: DecryptedTrack,
    isPlayingNow: Boolean,
    isCurrentlyLoaded: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    compactMode: Boolean,
    onRowClick: () -> Unit,
    onRowLongClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalDripzTokens.current
    val primary = MaterialTheme.colorScheme.primary
    val borderColor = when {
        isSelected -> primary
        isCurrentlyLoaded -> primary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }
    val containerColor = when {
        isSelected -> primary.copy(alpha = 0.12f)
        isCurrentlyLoaded -> tokens.surfaceElevated
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .combinedClickable(
                onClick = onRowClick,
                onLongClick = onRowLongClick
            )
            .testTag("file_row_${track.id}"),
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 4.dp,
                    top = if (compactMode) 8.dp else 10.dp,
                    bottom = if (compactMode) 8.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compactMode) 42.dp else 46.dp)
                    .clip(RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                TrackCoverArt(
                    coverBytes = track.coverBytes,
                    contentDescription = "Carátula de ${track.title}",
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            when {
                                isSelected -> primary.copy(alpha = 0.78f)
                                isCurrentlyLoaded -> Color.Black.copy(alpha = 0.58f)
                                else -> Color.Black.copy(alpha = 0.28f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectionMode) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isSelected) Color.Black.copy(alpha = 0.85f)
                                    else Color.Black.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.75f),
                                    shape = RoundedCornerShape(4.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Seleccionado",
                                    tint = primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = if (isPlayingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlayingNow) "Pausar" else "Reproducir",
                            tint = if (isCurrentlyLoaded) primary else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCurrentlyLoaded) primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = if (track.audioFormat.isLossless || track.spatialAudio) {
                            primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = ".${track.audioFormat.fileExtension}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (track.audioFormat.isLossless || track.spatialAudio) {
                                primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${track.artist} · ${track.urbanGenre.label} · ${formatBytes(track.originalSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.hasSyncedLyrics) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "LRC",
                                style = MaterialTheme.typography.labelSmall,
                                color = primary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (track.cachedOffline) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = "Disponible sin conexión",
                            tint = DripzSuccess,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Cifrado E2EE",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            if (!selectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRenameClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("file_rename_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DriveFileRenameOutline,
                            contentDescription = "Renombrar ${track.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("file_delete_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar ${track.title}",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.88f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("file_more_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Más opciones de ${track.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FileSelectionActionBar(
    selectedCount: Int,
    allSelected: Boolean,
    onSelectAllToggle: () -> Unit,
    onMoveSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancelSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = LocalDripzTokens.current.surfaceElevated,
        border = BorderStroke(1.dp, primary.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onCancelSelection,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Salir de selección",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "$selectedCount selec.",
                    style = MaterialTheme.typography.titleSmall,
                    color = primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSelectAllToggle,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SelectAll,
                        contentDescription = if (allSelected) "Deseleccionar todos" else "Seleccionar todos",
                        tint = if (allSelected) primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onMoveSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("batch_move_files_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                        contentDescription = "Mover seleccionados",
                        tint = if (selectedCount > 0) primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
                IconButton(
                    onClick = onDeleteSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("batch_delete_files_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar seleccionados",
                        tint = if (selectedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
}

@Composable
fun FolderEditorDialog(
    initialName: String,
    initialColor: FolderColorToken,
    initialIcon: FolderIconKey,
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, FolderColorToken, FolderIconKey) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedColor by remember { mutableStateOf(initialColor) }
    var selectedIcon by remember { mutableStateOf(initialIcon) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la carpeta") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("folder_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Color", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FolderColorToken.entries.forEach { token ->
                            val c = folderColor(token)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(c)
                                    .then(
                                        if (selectedColor == token) {
                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(4.dp))
                                        } else Modifier
                                    )
                                    .clickable { selectedColor = token }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ícono", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FolderIconKey.entries.forEach { iconKey ->
                            val active = selectedIcon == iconKey
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { selectedIcon = iconKey },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = folderIcon(iconKey),
                                    contentDescription = iconKey.label,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, selectedColor, selectedIcon) },
                enabled = name.trim().isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("folder_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun DeleteFolderConfirmDialog(
    folder: DecryptedFolder,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Eliminar carpeta") },
        text = {
            Text("¿Seguro que deseas eliminar \"${folder.name}\"? Las canciones y subcarpetas dentro pasarán a la ubicación superior.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Eliminar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
