package com.example.myapplication

import android.content.Context
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

class DownloadService(private val context: Context, private val apiService: ApiService) {

    companion object {
        private const val CHUNKS = 6
        private const val BUFFER = 2 * 1024 * 1024 // 2 MB
    }

    private fun baseDir(): File =
        File(context.getExternalFilesDir(null), "anime")

    private fun seriesDir(seriesName: String): File =
        File(baseDir(), seriesName).also { it.mkdirs() }

    fun localFile(seriesName: String, filename: String): File =
        File(seriesDir(seriesName), filename)

    fun isDownloaded(seriesName: String, filename: String): Boolean =
        localFile(seriesName, filename).exists()

    // ── List all downloads ────────────────────────────────────────────────────

    fun listDownloads(): Map<String, List<DownloadedEpisode>> {
        val base = baseDir()
        if (!base.exists()) return emptyMap()
        return base.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { seriesDir ->
                val episodes = seriesDir.walkTopDown()
                    .filter { it.isFile && !it.name.endsWith(".part") && !it.name.contains(".chunk") }
                    .map {
                        val relPath = it.relativeTo(seriesDir).path.replace("\\", "/")
                        DownloadedEpisode(relPath, it.length())
                    }
                    .sortedBy { it.filename }
                    .toList()
                if (episodes.isEmpty()) null else seriesDir.name to episodes
            }
            ?.toMap()
            ?: emptyMap()
    }

    fun deleteEpisode(seriesName: String, filename: String) {
        val file = localFile(seriesName, filename)
        file.delete()
        // Remove now-empty season/series dirs left behind (stop at the anime root).
        val root = baseDir()
        var dir = file.parentFile
        while (dir != null && dir != root && dir.isDirectory && dir.list()?.isEmpty() == true) {
            dir.delete()
            dir = dir.parentFile
        }
    }

    fun deleteSeries(seriesName: String) {
        seriesDir(seriesName).deleteRecursively()
    }

    // Cancel cleanup: drop the in-flight .part temp only. Never touches a finished file.
    fun deletePartial(seriesName: String, filename: String) {
        val dest = localFile(seriesName, filename)
        File(dest.parent, "${dest.name}.part").delete()
    }

    fun cleanupOrphanedFiles() {
        val base = baseDir()
        if (!base.exists()) return
        base.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".part") || it.name.contains(".chunk")) }
            .forEach { it.delete() }
    }

    // ── Download (parallel 4-chunk if server supports Range) ─────────────────

    private fun bestQualityHeaders(conn: HttpURLConnection, authHeader: String? = null) {
        conn.setRequestProperty("Connection", "keep-alive")
        conn.setRequestProperty("Accept", "video/x-matroska,video/mp4,video/webm,video/*,*/*")
        conn.setRequestProperty("Accept-Encoding", "identity")
        if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
    }

    suspend fun download(
        baseUrl: String,
        seriesName: String,
        filename: String,
        onProgress: suspend (Float) -> Unit,
        authHeader: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val destFile = localFile(seriesName, filename)
        destFile.parentFile?.mkdirs()
        val urlStr = apiService.downloadUrl(baseUrl, seriesName, filename)

        try {
            // Probe file size and Range support
            val head = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 10_000
                readTimeout = 10_000
                bestQualityHeaders(this, authHeader)
                connect()
            }
            val totalSize = head.contentLengthLong
            val acceptsRanges = head.getHeaderField("Accept-Ranges") == "bytes"
            head.disconnect()

            if (totalSize > 0 && acceptsRanges) {
                val result = downloadParallel(urlStr, destFile, totalSize, onProgress, authHeader)
                if (result.isFailure) downloadSimple(urlStr, destFile, onProgress, authHeader) else result
            } else {
                downloadSimple(urlStr, destFile, onProgress, authHeader)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Parallel chunked download ─────────────────────────────────────────────

    private suspend fun downloadParallel(
        urlStr: String,
        destFile: File,
        totalSize: Long,
        onProgress: suspend (Float) -> Unit,
        authHeader: String? = null
    ): Result<File> = coroutineScope {
        val tempFile = File(destFile.parent, "${destFile.name}.part")

        try {
            // Preallocate the full file once so each chunk writes straight into its
            // byte range (no per-chunk temp files, no merge/copy pass afterwards).
            RandomAccessFile(tempFile, "rw").use { it.setLength(totalSize) }

            val bytesPerChunk = totalSize / CHUNKS
            val downloaded   = AtomicLong(0)
            val lastReportMs = AtomicLong(0)

            val jobs = (0 until CHUNKS).map { i ->
                async(Dispatchers.IO) {
                    val start = i * bytesPerChunk
                    val end = if (i == CHUNKS - 1) totalSize - 1 else start + bytesPerChunk - 1
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15_000
                        readTimeout = 60_000
                        setRequestProperty("Range", "bytes=$start-$end")
                        bestQualityHeaders(this, authHeader)
                        connect()
                    }
                    if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                        conn.disconnect()
                        throw Exception("Server returned ${conn.responseCode} for range request; expected 206")
                    }
                    try {
                        // Own handle per chunk; regions never overlap, so concurrent
                        // writes to non-overlapping offsets of the same file are safe.
                        conn.inputStream.use { input ->
                            RandomAccessFile(tempFile, "rw").use { raf ->
                                raf.seek(start)
                                val buf = ByteArray(BUFFER)
                                var n: Int
                                while (input.read(buf).also { n = it } >= 0) {
                                    if (!isActive) return@async
                                    raf.write(buf, 0, n)
                                    val total = downloaded.addAndGet(n.toLong())
                                    val now  = System.currentTimeMillis()
                                    val prev = lastReportMs.get()
                                    if (now - prev > 300L && lastReportMs.compareAndSet(prev, now)) {
                                        onProgress((total.toFloat() / totalSize).coerceIn(0f, 1f))
                                    }
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
            }

            jobs.awaitAll()

            if (!isActive) {
                tempFile.delete()
                return@coroutineScope Result.failure(Exception("Cancelled"))
            }

            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(1f)
            Result.success(destFile)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }

    // ── Simple single-connection fallback ─────────────────────────────────────

    private suspend fun downloadSimple(
        urlStr: String,
        destFile: File,
        onProgress: suspend (Float) -> Unit,
        authHeader: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val tempFile = File(destFile.parent, "${destFile.name}.part")
        try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                bestQualityHeaders(this, authHeader)
                connect()
            }
            val contentLength = conn.contentLengthLong
            var bytesRead = 0L
            var lastReportMs = 0L
            var lastReportPct = 0f

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(BUFFER)
                    var n: Int
                    while (input.read(buf).also { n = it } >= 0) {
                        if (!isActive) {
                            tempFile.delete()
                            return@withContext Result.failure(Exception("Cancelled"))
                        }
                        out.write(buf, 0, n)
                        bytesRead += n
                        if (contentLength > 0) {
                            val now = System.currentTimeMillis()
                            val pct = (bytesRead.toFloat() / contentLength).coerceIn(0f, 1f)
                            if (now - lastReportMs > 300L || pct - lastReportPct > 0.01f) {
                                onProgress(pct)
                                lastReportMs = now
                                lastReportPct = pct
                            }
                        }
                    }
                }
            }
            conn.disconnect()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(destFile)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }
}

data class DownloadedEpisode(
    val filename: String,
    val sizeBytes: Long
) {
    val sizeMb: Float get() = sizeBytes.toFloat() / (1024 * 1024)
}
