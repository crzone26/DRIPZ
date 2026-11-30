package com.example.ui.transfers

import android.net.Uri
import com.example.data.model.UrbanGenre

enum class UploadTransferStatus(val label: String) {
    QUEUED("En cola"),
    ANALYZING("Analizando"),
    UPLOADING("Subiendo"),
    PAUSED("Pausado"),
    COMPLETED("Subida"),
    FAILED("Error")
}

data class UploadTransferItem(
    val id: String,
    val uri: Uri,
    val fileName: String,
    val displayTitle: String,
    val folderId: String,
    val customTitle: String? = null,
    val customArtist: String? = null,
    val selectedGenre: UrbanGenre = UrbanGenre.DEFAULT,
    val customLyrics: String? = null,
    val status: UploadTransferStatus = UploadTransferStatus.QUEUED,
    val progress: Float = 0f,
    val sizeBytes: Long = 0L,
    val errorMessage: String? = null
) {
    val isActive: Boolean
        get() = status == UploadTransferStatus.ANALYZING || status == UploadTransferStatus.UPLOADING

    val isPausable: Boolean
        get() = status == UploadTransferStatus.QUEUED ||
            status == UploadTransferStatus.ANALYZING ||
            status == UploadTransferStatus.UPLOADING

    val isResumable: Boolean
        get() = status == UploadTransferStatus.PAUSED || status == UploadTransferStatus.FAILED
}

data class UploadQueueState(
    val items: List<UploadTransferItem> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val isCloudBacked: Boolean = true
) {
    val totalCount: Int get() = items.size
    val activeCount: Int get() = items.count { it.isActive }
    val queuedCount: Int get() = items.count { it.status == UploadTransferStatus.QUEUED }
    val pausedCount: Int get() = items.count { it.status == UploadTransferStatus.PAUSED }
    val completedCount: Int get() = items.count { it.status == UploadTransferStatus.COMPLETED }
    val failedCount: Int get() = items.count { it.status == UploadTransferStatus.FAILED }
    val selectedCount: Int get() = selectedIds.size
    val isAllSelected: Boolean get() = items.isNotEmpty() && selectedIds.size == items.size
    val hasActiveOrQueued: Boolean get() = activeCount > 0 || queuedCount > 0
    val hasPaused: Boolean get() = pausedCount > 0
    val hasFailed: Boolean get() = failedCount > 0
    val hasCompleted: Boolean get() = completedCount > 0

    val overallProgress: Float
        get() {
            if (items.isEmpty()) return 0f
            val sum = items.sumOf { item ->
                when (item.status) {
                    UploadTransferStatus.COMPLETED -> 1.0
                    UploadTransferStatus.FAILED -> 0.0
                    else -> item.progress.coerceIn(0f, 1f).toDouble()
                }
            }
            return (sum / items.size).toFloat().coerceIn(0f, 1f)
        }

    val summaryHeadline: String
        get() {
            if (items.isEmpty()) return ""
            val pct = (overallProgress * 100).toInt()
            return when {
                activeCount > 0 -> {
                    val mode = if (isCloudBacked) "Subiendo ($activeCount en paralelo)" else "Guardando ($activeCount en paralelo)"
                    "$mode · $completedCount/$totalCount · $pct%"
                }
                queuedCount > 0 -> "En cola ($completedCount/$totalCount) · $pct%"
                pausedCount > 0 && completedCount < totalCount -> "Transferencias en pausa ($completedCount/$totalCount) · $pct%"
                failedCount > 0 -> "Finalizado con $failedCount errores ($completedCount/$totalCount)"
                else -> "$completedCount/$totalCount completadas ✓"
            }
        }

    val summarySubline: String
        get() {
            val activeTitles = items.filter { it.isActive }.map { it.displayTitle }
            return when {
                activeTitles.isNotEmpty() -> activeTitles.joinToString(" · ")
                pausedCount > 0 -> "$pausedCount en pausa · Toca para reanudar, marcar o eliminar"
                failedCount > 0 -> "Toca para reintentar o eliminar fallidas"
                completedCount == totalCount && totalCount > 0 -> "Todas las canciones se subieron correctamente · Toca para ver o limpiar"
                else -> "Toca para gestionar transferencias"
            }
        }
}
