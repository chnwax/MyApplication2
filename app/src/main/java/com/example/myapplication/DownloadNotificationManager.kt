package com.example.myapplication

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class DownloadNotificationManager(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "anime_downloads"
    }

    init {
        val channel = NotificationChannel(
            CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Episode download progress" }
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
    }

    // Single source of truth in DownloadWorker so progress, done, error and cancel
    // all address the same notification.
    private fun notifId(seriesName: String, filename: String): Int =
        DownloadWorker.notifIdFor(seriesName, filename)

    fun progress(seriesName: String, filename: String, progress: Float) {
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(seriesName)
            .setContentText(filename)
            .setProgress(100, (progress * 100).toInt(), false)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(notifId(seriesName, filename), n) }
        catch (_: SecurityException) {}
    }

    fun done(seriesName: String, filename: String) {
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(seriesName)
            .setContentText("Downloaded: $filename")
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(notifId(seriesName, filename), n) }
        catch (_: SecurityException) {}
    }

    fun error(seriesName: String, filename: String) {
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Download failed")
            .setContentText("$seriesName — $filename")
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(notifId(seriesName, filename), n) }
        catch (_: SecurityException) {}
    }

    fun cancel(seriesName: String, filename: String) =
        NotificationManagerCompat.from(context).cancel(notifId(seriesName, filename))
}
