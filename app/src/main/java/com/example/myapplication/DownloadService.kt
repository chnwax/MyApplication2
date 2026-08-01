package com.example.myapplication

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
        private const val META_VERSION = "v1"
        // Weak servers (Pi Zero W) choke when many episodes each open CHUNKS
        // connections at once. Gate whole-file downloads so at most this many run
        // concurrently; a single file still gets all its chunks.
        private const val MAX_CONCURRENT_DOWNLOADS = 2
    }

    // Progress callback: bytes done, total bytes (0 if unknown), bytes/sec (0 if unknown).
    fun interface ProgressListener {
        suspend fun onProgress(downloaded: Long, total: Long, bytesPerSec: Long)
    }

    private val downloadGate = Semaphore(MAX_CONCURRENT_DOWNLOADS)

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
                    .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".part.meta") }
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

    // Cancel cleanup: drop the in-flight .part temp and its resume sidecar.
    // Never touches a finished file.
    fun deletePartial(seriesName: String, filename: String) {
        val dest = localFile(seriesName, filename)
        File(dest.parent, "${dest.name}.part").delete()
        File(dest.parent, "${dest.name}.part.meta").delete()
    }

    fun cleanupOrphanedFiles() {
        val base = baseDir()
        if (!base.exists()) return
        base.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".part") || it.name.endsWith(".part.meta")) }
            .forEach { it.delete() }
    }

    // ── Download (parallel resumable chunks if server supports Range) ─────────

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
        onProgress: ProgressListener,
        authHeader: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        downloadGate.withPermit {
            val destFile = localFile(seriesName, filename)
            destFile.parentFile?.mkdirs()
            val urlStr = apiService.downloadUrl(baseUrl, seriesName, filename)

            try {
                // Probe file size, Range support and ETag.
                val head = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    bestQualityHeaders(this, authHeader)
                    connect()
                }
                val totalSize = head.contentLengthLong
                val acceptsRanges = head.getHeaderField("Accept-Ranges") == "bytes"
                val etag = head.getHeaderField("ETag")
                head.disconnect()

                if (totalSize > 0 && acceptsRanges) {
                    val result = downloadParallel(urlStr, destFile, totalSize, etag, onProgress, authHeader)
                    // Fall back to a plain download only on a real failure — never after a
                    // user pause/cancel (which would overwrite the kept partial from zero).
                    if (result.isFailure && isActive) {
                        downloadSimple(urlStr, destFile, onProgress, authHeader)
                    } else result
                } else {
                    downloadSimple(urlStr, destFile, onProgress, authHeader)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    // ── Parallel resumable chunked download ──────────────────────────────────

    private suspend fun downloadParallel(
        urlStr: String,
        destFile: File,
        totalSize: Long,
        etag: String?,
        onProgress: ProgressListener,
        authHeader: String? = null
    ): Result<File> = coroutineScope {
        val tempFile = File(destFile.parent, "${destFile.name}.part")
        val metaFile = File(destFile.parent, "${destFile.name}.part.meta")

        try {
            // Resume if a valid sidecar exists for the same file (size + ETag match);
            // otherwise start fresh: reserve space and preallocate the full length.
            val completed = loadResumeState(metaFile, tempFile, totalSize, etag)
            if (completed == null) {
                val free = (destFile.parentFile?.usableSpace ?: 0L)
                if (free in 1 until totalSize) {
                    return@coroutineScope Result.failure(
                        Exception("Not enough space: need ${totalSize / (1024 * 1024)} MB, free ${free / (1024 * 1024)} MB")
                    )
                }
                RandomAccessFile(tempFile, "rw").use { it.setLength(totalSize) }
            }
            val doneBytes = completed ?: LongArray(CHUNKS)

            val bytesPerChunk = totalSize / CHUNKS
            val downloaded   = AtomicLong(doneBytes.sum())
            val lastReportMs = AtomicLong(0)
            val lastReportBytes = AtomicLong(downloaded.get())
            val metaLock = Any()

            fun chunkStart(i: Int) = i * bytesPerChunk
            fun chunkEnd(i: Int) = if (i == CHUNKS - 1) totalSize - 1 else chunkStart(i) + bytesPerChunk - 1

            fun persistMeta() = synchronized(metaLock) { writeResumeState(metaFile, totalSize, etag, doneBytes) }

            val jobs = (0 until CHUNKS).map { i ->
                async(Dispatchers.IO) {
                    val start = chunkStart(i)
                    val end = chunkEnd(i)
                    val chunkLen = end - start + 1
                    val already = doneBytes[i].coerceIn(0, chunkLen)
                    if (already >= chunkLen) return@async   // chunk already complete from a prior run

                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15_000
                        readTimeout = 60_000
                        setRequestProperty("Range", "bytes=${start + already}-$end")
                        bestQualityHeaders(this, authHeader)
                        connect()
                    }
                    if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                        conn.disconnect()
                        throw Exception("Server returned ${conn.responseCode} for range request; expected 206")
                    }
                    // If the file changed server-side mid-transfer, the resumed bytes are
                    // stale — bail so the caller can discard and restart cleanly.
                    val liveTag = conn.getHeaderField("ETag")
                    if (etag != null && liveTag != null && liveTag != etag) {
                        conn.disconnect()
                        throw Exception("Remote file changed during download (ETag mismatch)")
                    }
                    try {
                        // Own handle per chunk; regions never overlap, so concurrent
                        // writes to non-overlapping offsets of the same file are safe.
                        conn.inputStream.use { input ->
                            RandomAccessFile(tempFile, "rw").use { raf ->
                                raf.seek(start + already)
                                val buf = ByteArray(BUFFER)
                                var n: Int
                                while (input.read(buf).also { n = it } >= 0) {
                                    if (!isActive) return@async
                                    raf.write(buf, 0, n)
                                    doneBytes[i] += n
                                    val total = downloaded.addAndGet(n.toLong())
                                    val now  = System.currentTimeMillis()
                                    val prev = lastReportMs.get()
                                    if (now - prev > 300L && lastReportMs.compareAndSet(prev, now)) {
                                        val prevBytes = lastReportBytes.getAndSet(total)
                                        val bps = if (now > prev && prev > 0)
                                            ((total - prevBytes) * 1000 / (now - prev)) else 0L
                                        persistMeta()
                                        onProgress.onProgress(total, totalSize, bps)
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
                // Paused/cancelled: keep .part + meta so the next run resumes.
                persistMeta()
                return@coroutineScope Result.failure(Exception("Cancelled"))
            }

            // Integrity: every byte must be present before we publish the file.
            if (tempFile.length() != totalSize || downloaded.get() != totalSize) {
                tempFile.delete(); metaFile.delete()
                return@coroutineScope Result.failure(
                    Exception("Size mismatch: got ${tempFile.length()} of $totalSize bytes")
                )
            }

            metaFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            onProgress.onProgress(totalSize, totalSize, 0L)
            Result.success(destFile)
        } catch (e: Exception) {
            // Keep the partial on cooperative cancellation so a resume can pick it up;
            // drop it on genuine errors (corrupt/stale state) to force a clean retry.
            if (isActive) { tempFile.delete(); metaFile.delete() }
            Result.failure(e)
        }
    }

    // Returns per-chunk done-byte counts if a valid resume sidecar matches this file,
    // or null if the caller should start fresh.
    private fun loadResumeState(metaFile: File, tempFile: File, totalSize: Long, etag: String?): LongArray? {
        if (!metaFile.exists() || !tempFile.exists() || tempFile.length() != totalSize) return null
        return try {
            val lines = metaFile.readLines()
            if (lines.size < 4 || lines[0] != META_VERSION) return null
            if (lines[1].toLongOrNull() != totalSize) return null
            val savedTag = lines[2].takeIf { it != "-" }
            if (etag != null && savedTag != null && etag != savedTag) return null
            val parts = lines[3].split(",").mapNotNull { it.toLongOrNull() }
            if (parts.size != CHUNKS) return null
            parts.toLongArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun writeResumeState(metaFile: File, totalSize: Long, etag: String?, done: LongArray) {
        try {
            metaFile.writeText(
                "$META_VERSION\n$totalSize\n${etag ?: "-"}\n${done.joinToString(",")}"
            )
        } catch (_: Exception) { /* best-effort; resume just falls back to restart */ }
    }

    // ── Simple single-connection fallback (no resume) ────────────────────────

    private suspend fun downloadSimple(
        urlStr: String,
        destFile: File,
        onProgress: ProgressListener,
        authHeader: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val tempFile = File(destFile.parent, "${destFile.name}.part")
        val metaFile = File(destFile.parent, "${destFile.name}.part.meta")
        metaFile.delete()  // no resume on this path; drop any stale sidecar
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
            var lastReportBytes = 0L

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
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs > 300L) {
                            val bps = if (now > lastReportMs && lastReportMs > 0)
                                ((bytesRead - lastReportBytes) * 1000 / (now - lastReportMs)) else 0L
                            onProgress.onProgress(bytesRead, contentLength.coerceAtLeast(0), bps)
                            lastReportMs = now
                            lastReportBytes = bytesRead
                        }
                    }
                }
            }
            conn.disconnect()
            if (contentLength > 0 && tempFile.length() != contentLength) {
                tempFile.delete()
                return@withContext Result.failure(
                    Exception("Size mismatch: got ${tempFile.length()} of $contentLength bytes")
                )
            }
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            onProgress.onProgress(bytesRead, contentLength.coerceAtLeast(0), 0L)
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
