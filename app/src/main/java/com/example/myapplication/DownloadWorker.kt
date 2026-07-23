package com.example.myapplication

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.*
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerDeps {
        fun downloadService(): DownloadService
        fun notificationManager(): DownloadNotificationManager
    }

    companion object {
        const val KEY_BASE_URL    = "base_url"
        const val KEY_SERIES_NAME = "series_name"
        const val KEY_FILENAME    = "filename"
        const val KEY_PROGRESS    = "progress"
        const val KEY_AUTH_HEADER = "auth_header"
        private const val CHANNEL_ID = "anime_downloads"
    }

    private val deps by lazy {
        EntryPointAccessors.fromApplication(applicationContext, WorkerDeps::class.java)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        buildForegroundInfo(
            inputData.getString(KEY_SERIES_NAME) ?: "",
            inputData.getString(KEY_FILENAME) ?: "",
            0f
        )

    override suspend fun doWork(): Result {
        val baseUrl    = inputData.getString(KEY_BASE_URL)    ?: return Result.failure()
        val seriesName = inputData.getString(KEY_SERIES_NAME) ?: return Result.failure()
        val filename   = inputData.getString(KEY_FILENAME)    ?: return Result.failure()
        val authHeader = inputData.getString(KEY_AUTH_HEADER)

        val downloadService = deps.downloadService()
        val notifManager    = deps.notificationManager()

        ensureChannel()
        setForeground(buildForegroundInfo(seriesName, filename, 0f))

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val id = notifId(seriesName, filename)

        val result = downloadService.download(
            baseUrl    = baseUrl,
            seriesName = seriesName,
            filename   = filename,
            onProgress = { progress ->
                setProgress(workDataOf(KEY_PROGRESS to progress))
                nm.notify(id, buildNotifBuilder(seriesName, filename, progress).build())
            },
            authHeader = authHeader
        )

        return if (result.isSuccess) {
            notifManager.done(seriesName, filename)
            Result.success()
        } else {
            if (!isStopped) notifManager.error(seriesName, filename)
            Result.failure()
        }
    }

    private fun ensureChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Episode download progress" }
            )
        }
    }

    private fun buildNotifBuilder(seriesName: String, filename: String, progress: Float) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(seriesName)
            .setContentText(filename)
            .setProgress(100, (progress * 100).toInt(), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)

    private fun buildForegroundInfo(seriesName: String, filename: String, progress: Float) =
        ForegroundInfo(
            notifId(seriesName, filename),
            buildNotifBuilder(seriesName, filename, progress).build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

    private fun notifId(seriesName: String, filename: String) =
        (seriesName + filename).hashCode() xor 2000
}
