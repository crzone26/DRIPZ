package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DecryptedFolder

fun collectFolderSubtreeIds(
    rootFolderId: String,
    allFolders: List<DecryptedFolder>
): Set<String> {
    val result = linkedSetOf<String>()
    val queue = ArrayDeque<String>()
    queue.add(rootFolderId)
    result.add(rootFolderId)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        allFolders.filter { it.parentFolderId == current }.forEach { child ->
            if (result.add(child.id)) {
                queue.addLast(child.id)
            }
        }
    }
    return result
}

enum class FolderDestinationMode {
    MOVE,
    COPY
}

@Composable
fun FolderActionsSheetContent(
    folder: DecryptedFolder,
    tracksCount: Int,
    subfoldersCount: Int,
    totalBytes: Long,
    isCloudBacked: Boolean,
    allCachedOffline: Boolean,
    onDownloadOffline: () -> Unit,
    onExportToDevice: () -> Unit,
    onMoveFolder: () -> Unit,
    onCopyFolder: () -> Unit,
    onRenameFolder: () -> Unit,
    onDeleteFolder: () -> Unit
) {
    val accent = folderColor(folder.colorToken)
    val summaryParts = buildList {
        if (subfoldersCount > 0) {
            add("$subfoldersCount ${if (subfoldersCount == 1) "subcarpeta" else "subcarpetas"}")
        }
        add("$tracksCount ${if (tracksCount == 1) "audio" else "audios"}")
        add(formatBytes(totalBytes))
    }.joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = folderIcon(folder.iconKey),
                    contentDescription = folder.name,
                    tint = accent,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summaryParts,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        )

        if (isCloudBacked) {
            FolderActionRow(
                icon = Icons.Rounded.CloudDownload,
                label = if (allCachedOffline && tracksCount > 0) {
                    "Descargar sin conexión (ya descargada)"
                } else {
                    "Descargar sin conexión en DRIPZ"
                },
                enabled = tracksCount > 0 && !allCachedOffline,
                testTag = "folder_action_download_offline",
                onClick = onDownloadOffline
            )
        }

        FolderActionRow(
            icon = Icons.Rounded.Download,
            label = "Descargar carpeta en el teléfono",
            enabled = tracksCount > 0,
            testTag = "folder_action_export_device",
            onClick = onExportToDevice
        )

        FolderActionRow(
            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
            label = "Mover carpeta",
            testTag = "folder_action_move",
            onClick = onMoveFolder
        )

        FolderActionRow(
            icon = Icons.Rounded.ContentCopy,
            label = "Copiar carpeta",
            testTag = "folder_action_copy",
            onClick = onCopyFolder
        )

        FolderActionRow(
            icon = Icons.Rounded.DriveFileRenameOutline,
            label = "Renombrar carpeta",
            testTag = "folder_action_rename",
            onClick = onRenameFolder
        )

        FolderActionRow(
            icon = Icons.Rounded.DeleteOutline,
            label = "Eliminar carpeta",
            tint = MaterialTheme.colorScheme.error,
            testTag = "folder_action_delete",
            onClick = onDeleteFolder
        )

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun FolderActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    val resolvedTint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = resolvedTint)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = resolvedTint
        )
    }
}

@Composable
fun FolderMoveOrCopyDialog(
    folder: DecryptedFolder,
    mode: FolderDestinationMode,
    allFolders: List<DecryptedFolder>,
    onDismiss: () -> Unit,
    onConfirmMove: (targetParentFolderId: String) -> Unit,
    onConfirmCopy: (targetParentFolderId: String, newName: String) -> Unit
) {
    var copyName by remember(folder.id, mode) { mutableStateOf("${folder.name} (Copia)") }
    val excludedIds = remember(folder.id, allFolders, mode) {
        if (mode == FolderDestinationMode.MOVE) {
            collectFolderSubtreeIds(folder.id, allFolders)
        } else {
            emptySet()
        }
    }
    val validTargets = remember(allFolders, excludedIds) {
        allFolders.filter { it.id !in excludedIds }.sortedBy { it.name.lowercase() }
    }
    var selectedParentId by remember(folder.id, mode) {
        mutableStateOf(
            if (mode == FolderDestinationMode.MOVE) folder.parentFolderId else folder.parentFolderId
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(8.dp),
        title = {
            Text(
                if (mode == FolderDestinationMode.MOVE) {
                    "Mover \"${folder.name}\""
                } else {
                    "Copiar \"${folder.name}\""
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (mode == FolderDestinationMode.COPY) {
                    OutlinedTextField(
                        value = copyName,
                        onValueChange = { copyName = it },
                        label = { Text("Nombre de la carpeta copiada") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_folder_name_input")
                    )
                }

                Text(
                    text = "Selecciona la ubicación destino:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "__root__") {
                        val isSelected = selectedParentId.isBlank()
                        DestinationFolderOptionRow(
                            name = "Raíz (Carpetas principales)",
                            accent = MaterialTheme.colorScheme.primary,
                            icon = Icons.Rounded.Folder,
                            isSelected = isSelected,
                            isCurrent = mode == FolderDestinationMode.MOVE && folder.parentFolderId.isBlank(),
                            onClick = { selectedParentId = "" }
                        )
                    }

                    items(validTargets, key = { it.id }) { target ->
                        val isSelected = selectedParentId == target.id
                        DestinationFolderOptionRow(
                            name = target.name,
                            accent = folderColor(target.colorToken),
                            icon = folderIcon(target.iconKey),
                            isSelected = isSelected,
                            isCurrent = mode == FolderDestinationMode.MOVE && folder.parentFolderId == target.id,
                            onClick = { selectedParentId = target.id }
                        )
                    }
                }
            }
        },
        confirmButton = {
            val canConfirm = when (mode) {
                FolderDestinationMode.MOVE -> selectedParentId != folder.parentFolderId
                FolderDestinationMode.COPY -> copyName.trim().isNotEmpty()
            }
            Button(
                onClick = {
                    if (mode == FolderDestinationMode.MOVE) {
                        onConfirmMove(selectedParentId)
                    } else {
                        onConfirmCopy(selectedParentId, copyName.trim())
                    }
                },
                enabled = canConfirm,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("folder_destination_confirm_button")
            ) {
                Text(if (mode == FolderDestinationMode.MOVE) "Mover aquí" else "Copiar aquí")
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
private fun DestinationFolderOptionRow(
    name: String,
    accent: Color,
    icon: ImageVector,
    isSelected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isSelected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = if (isSelected) BorderStroke(1.dp, primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isCurrent) {
                Text(
                    text = "Actual",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Seleccionada",
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
