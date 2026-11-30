package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DripzSuccess
import com.example.ui.theme.LocalDripzTokens
import com.example.ui.transfers.UploadQueueState
import com.example.ui.transfers.UploadTransferItem
import com.example.ui.transfers.UploadTransferStatus

@Composable
fun InteractiveUploadProgressBanner(
    queueState: UploadQueueState,
    onOpenManager: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onDeleteAllOrClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalDripzTokens.current
    AnimatedVisibility(
        visible = queueState.totalCount > 0,
        enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenManager)
                .testTag("interactive_upload_banner"),
            shape = RoundedCornerShape(8.dp),
            color = tokens.surfaceElevated,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "3X TURBO",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = queueState.summaryHeadline,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = queueState.summarySubline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { queueState.overallProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .testTag("upload_overall_progress"),
                    color = when {
                        queueState.hasFailed && !queueState.hasActiveOrQueued -> MaterialTheme.colorScheme.error
                        queueState.completedCount == queueState.totalCount -> DripzSuccess
                        else -> MaterialTheme.colorScheme.primary
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (queueState.hasActiveOrQueued) {
                        OutlinedButton(
                            onClick = onPauseAll,
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("banner_pause_all_button")
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pausar", maxLines = 1)
                        }
                    } else if (queueState.hasPaused || queueState.hasFailed) {
                        Button(
                            onClick = onResumeAll,
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("banner_resume_all_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reanudar", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenManager,
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("banner_manage_transfers_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gestionar (${queueState.totalCount})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    IconButton(
                        onClick = onDeleteAllOrClear,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("banner_delete_all_button")
                    ) {
                        Icon(
                            imageVector = if (queueState.hasActiveOrQueued || queueState.hasPaused) {
                                Icons.Rounded.DeleteOutline
                            } else {
                                Icons.Rounded.Close
                            },
                            contentDescription = "Eliminar transferencias",
                            tint = if (queueState.hasActiveOrQueued || queueState.hasPaused) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadTransferManagerSheet(
    queueState: UploadQueueState,
    onDismiss: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onPauseSelectedOrAll: () -> Unit,
    onResumeSelectedOrAll: () -> Unit,
    onDeleteSelectedOrAll: () -> Unit,
    onPauseSingle: (String) -> Unit,
    onResumeSingle: (String) -> Unit,
    onDeleteSingle: (String) -> Unit,
    onRetryFailed: () -> Unit,
    onClearCompleted: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gestor de Transferencias",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = queueState.summaryHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar gestor")
                }
            }

            LinearProgressIndicator(
                progress = { queueState.overallProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            // Status count chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransferStatChip("Subiendo: ${queueState.activeCount}", MaterialTheme.colorScheme.primary)
                TransferStatChip("En cola: ${queueState.queuedCount}", MaterialTheme.colorScheme.onSurfaceVariant)
                TransferStatChip("Pausadas: ${queueState.pausedCount}", MaterialTheme.colorScheme.tertiary)
                TransferStatChip("Listas: ${queueState.completedCount}", DripzSuccess)
                if (queueState.failedCount > 0) {
                    TransferStatChip("Error: ${queueState.failedCount}", MaterialTheme.colorScheme.error)
                }
            }

            // Select All / Deselect All + Quick Cleanup Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onToggleSelectAll,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("transfers_select_all_button")
                ) {
                    Icon(
                        imageVector = if (queueState.isAllSelected) {
                            Icons.Rounded.CheckBox
                        } else {
                            Icons.Rounded.CheckBoxOutlineBlank
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (queueState.isAllSelected) {
                            "Desmarcar todas (${queueState.selectedCount})"
                        } else if (queueState.selectedCount > 0) {
                            "Marcar todas (${queueState.selectedCount}/${queueState.totalCount})"
                        } else {
                            "Marcar todas (${queueState.totalCount})"
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (queueState.hasFailed) {
                        TextButton(
                            onClick = onRetryFailed,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("transfers_retry_failed_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reintentar")
                        }
                    }
                    if (queueState.hasCompleted) {
                        TextButton(
                            onClick = onClearCompleted,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("transfers_clear_completed_button")
                        ) {
                            Text("Limpiar listas")
                        }
                    }
                }
            }

            // Bulk Pause / Resume / Delete Actions
            val hasSelection = queueState.selectedCount > 0
            val scopeSuffix = if (hasSelection) " (${queueState.selectedCount})" else " todo"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPauseSelectedOrAll,
                    enabled = queueState.items.isNotEmpty(),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("transfers_pause_selected_button")
                ) {
                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pausar$scopeSuffix", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onResumeSelectedOrAll,
                    enabled = queueState.items.isNotEmpty(),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("transfers_resume_selected_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reanudar$scopeSuffix", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onDeleteSelectedOrAll,
                    enabled = queueState.items.isNotEmpty(),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("transfers_delete_selected_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Eliminar$scopeSuffix", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(queueState.items, key = { it.id }) { item ->
                    UploadTransferRow(
                        item = item,
                        isSelected = item.id in queueState.selectedIds,
                        onToggleSelect = { onToggleSelectItem(item.id) },
                        onPause = { onPauseSingle(item.id) },
                        onResume = { onResumeSingle(item.id) },
                        onDelete = { onDeleteSingle(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferStatChip(
    text: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = tint.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun UploadTransferRow(
    item: UploadTransferItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onToggleSelect)
            .testTag("transfer_row_${item.id}"),
        shape = RoundedCornerShape(6.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_checkbox_${item.id}")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val pct = (item.progress * 100).toInt()
                    val statusLabel = when (item.status) {
                        UploadTransferStatus.QUEUED -> "En cola"
                        UploadTransferStatus.ANALYZING -> "Analizando audio..."
                        UploadTransferStatus.UPLOADING -> "Subiendo · $pct%"
                        UploadTransferStatus.PAUSED -> "Pausado"
                        UploadTransferStatus.COMPLETED -> "Completada ✓"
                        UploadTransferStatus.FAILED -> item.errorMessage ?: "Error al subir"
                    }
                    val sizeSuffix = if (item.sizeBytes > 0L) " · ${formatBytes(item.sizeBytes)}" else ""
                    Text(
                        text = "$statusLabel$sizeSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (item.status) {
                            UploadTransferStatus.COMPLETED -> DripzSuccess
                            UploadTransferStatus.FAILED -> MaterialTheme.colorScheme.error
                            UploadTransferStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
                            UploadTransferStatus.UPLOADING, UploadTransferStatus.ANALYZING -> MaterialTheme.colorScheme.primary
                            UploadTransferStatus.QUEUED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    item.isPausable -> {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_pause_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = "Pausar ${item.displayTitle}"
                            )
                        }
                    }
                    item.isResumable -> {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_resume_${item.id}")
                        ) {
                            Icon(
                                imageVector = if (item.status == UploadTransferStatus.FAILED) {
                                    Icons.Rounded.Refresh
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = "Reanudar ${item.displayTitle}",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    item.status == UploadTransferStatus.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Subida completa",
                            tint = DripzSuccess,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .size(20.dp)
                        )
                    }
                    item.status == UploadTransferStatus.FAILED -> {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_delete_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar transferencia ${item.displayTitle}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (item.status == UploadTransferStatus.UPLOADING || item.status == UploadTransferStatus.ANALYZING) {
                LinearProgressIndicator(
                    progress = { item.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}
