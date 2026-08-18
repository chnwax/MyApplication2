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
import kotlinx.coroutines.flow.first

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerDeps {
        fun downloadService(): DownloadService
        fun notificationManager(): DownloadNotificationManager
        fun settingsStore(): SettingsStore
        fun apiService(): ApiService
        fun segmentsCache(): SegmentsCacheStore
    }

    companion object {
        const val KEY_BASE_URL    = "base_url"
        const val KEY_SERIES_NAME = "series_name"
        const val KEY_FILENAME    = "filename"
        const val KEY_PROGRESS    = "progress"
        const val KEY_SPEED       = "speed_bps"
        const val KEY_ETA         = "eta_seconds"
        private const val CHANNEL_ID = "anime_downloads"
        private const val MAX_RETRIES = 3

        // Stable per-episode notification id. Pair-hash (not string concat) so
        // distinct series/file pairs can't collide. Must match
        // DownloadNotificationManager.notifId exactly.
        fun notifIdFor(seriesName: String, filename: String): Int =
            (seriesName.hashCode() * 31 + filename.hashCode()) xor 2000
    }

    private val deps by lazy {
        EntryPointAccessors.fromApplication(applicationContext, WorkerDeps::class.java)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        buildForegroundInfo(
            inputData.getString(KEY_SERIES_NAME) ?: "",
            inputData.getString(KEY_FILENAME) ?: "",
            0f, 0L
        )

    override suspend fun doWork(): Result {
        val baseUrl    = inputData.getString(KEY_BASE_URL)    ?: return Result.failure()
        val seriesName = inputData.getString(KEY_SERIES_NAME) ?: return Result.failure()
        val filename   = inputData.getString(KEY_FILENAME)    ?: return Result.failure()

        val downloadService = deps.downloadService()
        val notifManager    = deps.notificationManager()
        // Read credentials here instead of via WorkManager input, so they are never
        // persisted in plaintext in the androidx.work database on disk.
        val authHeader = deps.settingsStore().authHeader.first()

        ensureChannel()
        setForeground(buildForegroundInfo(seriesName, filename, 0f, 0L))

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val id = notifId(seriesName, filename)

        val result = downloadService.download(
            baseUrl    = baseUrl,
            seriesName = seriesName,
            filename   = filename,
            onProgress = { downloaded, total, bps ->
                val frac = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                val eta  = if (bps > 0 && total > downloaded) (total - downloaded) / bps else -1L
                setProgress(workDataOf(
                    KEY_PROGRESS    to frac,
                    KEY_SPEED       to bps,
                    KEY_ETA         to eta,
                    KEY_SERIES_NAME to seriesName,
                    KEY_FILENAME    to filename
                ))
                nm.notify(id, buildNotifBuilder(seriesName, filename, frac, bps).build())
            },
            authHeader = authHeader
        )

        return when {
            result.isSuccess -> {
                // Network is up now — grab intro/outro markers so auto-skip works offline
                // even for episodes never played online. Best-effort; empty results skipped.
                runCatching {
                    val seg = deps.apiService().fetchTracks(baseUrl, seriesName, filename, authHeader)
                    if (seg != EpisodeSegments()) deps.segmentsCache().put(seriesName, filename, seg)
                }
                notifManager.done(seriesName, filename)
                Result.success()
            }
            // Paused/cancelled: partial is preserved by the service for later resume.
            isStopped -> Result.failure()
            // Transient failure (network blip, etc.): let WorkManager retry with backoff.
            runAttemptCount < MAX_RETRIES -> Result.retry()
            else -> {
                notifManager.error(seriesName, filename)
                Result.failure()
            }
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

    private fun buildNotifBuilder(seriesName: String, filename: String, progress: Float, bytesPerSec: Long) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(seriesName)
            .setContentText(
                if (bytesPerSec > 0) "$filename  •  ${formatSpeed(bytesPerSec)}" else filename
            )
            .setProgress(100, (progress * 100).toInt(), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)

    private fun buildForegroundInfo(seriesName: String, filename: String, progress: Float, bytesPerSec: Long) =
        ForegroundInfo(
            notifId(seriesName, filename),
            buildNotifBuilder(seriesName, filename, progress, bytesPerSec).build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

    private fun formatSpeed(bytesPerSec: Long): String {
        val mb = bytesPerSec / (1024.0 * 1024.0)
        return if (mb >= 1.0) "%.1f MB/s".format(mb)
        else "%.0f KB/s".format(bytesPerSec / 1024.0)
    }

    private fun notifId(seriesName: String, filename: String) =
        notifIdFor(seriesName, filename)
}
