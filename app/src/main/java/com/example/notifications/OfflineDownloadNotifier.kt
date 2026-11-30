package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.model.DecryptedTrack

class OfflineDownloadNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val manager = NotificationManagerCompat.from(appContext)

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Descargas sin conexión",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progreso de descarga de canciones para uso sin conexión"
                setShowBadge(false)
            }
            val sysManager = appContext.getSystemService(NotificationManager::class.java)
            sysManager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showProgress(track: DecryptedTrack, progress: Float) {
        if (!hasNotificationPermission()) return
        val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(ACCENT_COLOR)
            .setContentTitle("DRIPZ · Descargando offline")
            .setContentText("${track.title} · $pct%")
            .setSubText("${track.urbanGenre.label} · ${track.audioFormat.label}")
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, pct, false)
            .build()

        postSafe(notificationId(track.id), notification)
    }

    fun showCompleted(track: DecryptedTrack) {
        if (!hasNotificationPermission()) return
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setColor(ACCENT_COLOR)
            .setContentTitle("DRIPZ · Lista sin conexión")
            .setContentText("${track.title} — ${track.artist}")
            .setSubText("${track.urbanGenre.label} · ${track.audioFormat.label}")
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, false)
            .build()

        postSafe(notificationId(track.id), notification)
    }

    fun showFailed(track: DecryptedTrack, reason: String?) {
        if (!hasNotificationPermission()) return
        val detail = reason?.takeIf { it.isNotBlank() } ?: "Error durante la descarga"
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setColor(ACCENT_COLOR)
            .setContentTitle("DRIPZ · Error al descargar")
            .setContentText("${track.title}: $detail")
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, false)
            .build()

        postSafe(notificationId(track.id), notification)
    }

    fun showFolderProgress(
        folderId: String,
        folderName: String,
        completedCount: Int,
        totalCount: Int,
        currentTrackTitle: String,
        progress: Float
    ) {
        if (!hasNotificationPermission()) return
        val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(ACCENT_COLOR)
            .setContentTitle("DRIPZ · Carpeta \"$folderName\" ($completedCount/$totalCount)")
            .setContentText("$currentTrackTitle · $pct%")
            .setSubText("Descargando carpeta offline")
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, pct, false)
            .build()

        postSafe(folderNotificationId(folderId), notification)
    }

    fun showFolderCompleted(folderId: String, folderName: String, downloadedCount: Int) {
        if (!hasNotificationPermission()) return
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setColor(ACCENT_COLOR)
            .setContentTitle("DRIPZ · Carpeta lista sin conexión")
            .setContentText("\"$folderName\" · $downloadedCount ${if (downloadedCount == 1) "canción" else "canciones"}")
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, false)
            .build()

        postSafe(folderNotificationId(folderId), notification)
    }

    fun showFolderFailed(folderId: String, folderName: String, reason: String?) {
        if (!hasNotificationPermission()) return
        val detail = reason?.takeIf { it.isNotBlank() } ?: "Error durante la descarga"
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setColor(ACCENT_COLOR)
            .setContentTitle("DRIPZ · Error al descargar carpeta")
            .setContentText("\"$folderName\": $detail")
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, false)
            .build()

        postSafe(folderNotificationId(folderId), notification)
    }

    private fun postSafe(id: Int, notification: android.app.Notification) {
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked or disabled by user
        }
    }

    private fun notificationId(trackId: String): Int =
        10_000 + (trackId.hashCode() and 0x7FFF)

    private fun folderNotificationId(folderId: String): Int =
        50_000 + (folderId.hashCode() and 0x7FFF)

    private companion object {
        const val CHANNEL_ID = "dripz_offline_downloads"
        const val ACCENT_COLOR = 0xFF00E5FF.toInt()
    }
}
