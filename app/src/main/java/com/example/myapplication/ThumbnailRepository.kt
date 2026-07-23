package com.example.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThumbnailRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: ApiService,
    private val settingsStore: SettingsStore
) {
    @Volatile private var thumbSem = Semaphore(2)
    // Background prefetch runs at most ONE retriever at a time so it never
    // saturates the Pi Zero W and starve foreground requests / episode-list API.
    private val prefetchSem = Semaphore(1)
    private val thumbInFlight = ConcurrentHashMap<Int, Boolean>()
    private val thumbDir by lazy { File(context.filesDir, "ep_thumbs").also { it.mkdirs() } }

    private val repoScope  = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var prefetchJob: Job? = null
    // When the user opens a series, prefetch backs off for a few seconds so the
    // foreground (visible) thumbnails and the seasons API get the Pi to themselves.
    @Volatile private var pausePrefetchUntil = 0L

    init {
        repoScope.launch {
            settingsStore.thumbFastMode.collect { fast ->
                thumbSem = if (fast) Semaphore(3) else Semaphore(2)
            }
        }
    }

    /** Grab a frame ~1/4 (or 1/2 for short clips) into the video. Null on failure. */
    private suspend fun grabFrame(streamUrl: String): Bitmap? {
        var bmp: Bitmap? = null
        for (attempt in 1..2) {
            bmp = withTimeoutOrNull(40_000L) {
                val mmr = MediaMetadataRetriever()
                try {
                    val auth    = settingsStore.authHeader.first()
                    val headers = if (!auth.isNullOrEmpty()) mapOf("Authorization" to auth) else emptyMap()
                    mmr.setDataSource(streamUrl, headers)
                    val durUs = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L) * 1000L
                    val tUs = if (durUs > 10_000_000L) durUs / 4 else durUs / 2
                    mmr.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    mmr.release()
                }
            }
            if (bmp != null) break
        }
        return bmp
    }

    private val _localThumbs = MutableStateFlow<Map<Int, String>>(emptyMap())
    val localThumbs: StateFlow<Map<Int, String>> = _localThumbs.asStateFlow()

    // Live console feed shown in Settings.
    private val _logLines = MutableStateFlow<List<String>>(emptyList())
    val logLines: StateFlow<List<String>> = _logLines.asStateFlow()

    private fun tlog(msg: String) {
        android.util.Log.d("ThumbnailRepo", msg)
        val ts = android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())
        _logLines.update { (it + "$ts  $msg").takeLast(150) }
    }

    fun clearLog() { _logLines.value = emptyList() }

    private fun shortName(path: String): String =
        path.substringAfterLast('/').substringBeforeLast('.')

    @Volatile private var activeSeries: String = ""

    private fun safeName(s: String): String = s.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    private fun seriesDir(series: String): File =
        File(thumbDir, safeName(series)).also { it.mkdirs() }

    /** Reset the in-memory index when switching series (map is keyed by episode
     *  index, which is only unique within one series). Call from loadEpisodes. */
    fun setActiveSeries(series: String) {
        // Give the just-opened series 12 s of unobstructed Pi access.
        pausePrefetchUntil = System.currentTimeMillis() + 12_000L
        if (series == activeSeries) return
        activeSeries = series
        _localThumbs.value = emptyMap()
        thumbInFlight.clear()
    }

    /** Delete cached thumbnails for series no longer present on the server. */
    fun cleanup(validSeries: Set<String>) {
        val valid = validSeries.map { safeName(it) }.toSet()
        thumbDir.listFiles()?.forEach { entry ->
            when {
                entry.isDirectory && entry.name !in valid -> entry.deleteRecursively()
                entry.isFile -> entry.delete()  // legacy flat-layout leftovers
            }
        }
        if (activeSeries.isNotEmpty() && safeName(activeSeries) !in valid) {
            _localThumbs.value = emptyMap()
        }
    }

    fun request(
        scope: CoroutineScope,
        episodeIndex: Int,
        seriesName: String,
        episodePath: String,
        serverUrl: String
    ) {
        if (_localThumbs.value.containsKey(episodeIndex)) return
        if (thumbInFlight.putIfAbsent(episodeIndex, true) != null) return

        val key  = safeName(episodePath).take(180)
        val file = File(seriesDir(seriesName), "$key.jpg")

        if (file.exists()) {
            _localThumbs.update { it + (episodeIndex to file.absolutePath) }
            thumbInFlight.remove(episodeIndex)
            return
        }

        val streamUrl = apiService.streamUrl(serverUrl, seriesName, episodePath)
        scope.launch(Dispatchers.IO) {
            thumbSem.withPermit {
                val startMs = System.currentTimeMillis()
                try {
                    val bmp = grabFrame(streamUrl)
                    if (bmp != null) {
                        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                        _localThumbs.update { it + (episodeIndex to file.absolutePath) }
                        tlog("✓ ${shortName(episodePath)}  (${System.currentTimeMillis() - startMs}ms)")
                    } else {
                        tlog("✗ ${shortName(episodePath)}  timeout")
                    }
                } catch (e: Exception) {
                    tlog("✗ ${shortName(episodePath)}  ${e.javaClass.simpleName}")
                } finally {
                    thumbInFlight.remove(episodeIndex)
                }
            }
        }
    }

    /** Fetch thumbnails for every episode of every series in the background.
     *  Runs gently (one retriever at a time) and yields to foreground activity.
     *  Cancels any in-progress prefetch first. Safe to call repeatedly. */
    fun startPrefetchAll() {
        // Idempotent: loadSeries() fires on every serverUrl emit. Cancelling +
        // restarting here meant a 2nd emit a few seconds in killed the in-flight
        // prefetch (cancellation surfaced as the bogus "brak połączenia" log).
        // If a run is already going, let it finish instead.
        if (prefetchJob?.isActive == true) return
        prefetchJob = repoScope.launch(Dispatchers.IO) {
            delay(5_000L) // let the UI and network settle after series list loads
            try {
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                val series = apiService.fetchSeries(url, auth)
                var done = 0
                var missing = 0
                tlog("— Prefetch start (${series.size} serii) —")
                for (s in series.filter { it.name.lowercase() != "x" }) {
                    if (!isActive) return@launch
                    val seasons = try { apiService.fetchSeasons(url, s.name, auth) } catch (_: Exception) { continue }
                    for (season in seasons) {
                        for (episodeFile in season.episodes) {
                            if (!isActive) return@launch
                            val episodePath = if (season.name.isNotEmpty()) "${season.name}/$episodeFile" else episodeFile
                            val fileKey = safeName(episodePath).take(180)
                            val file    = File(seriesDir(s.name), "$fileKey.jpg")
                            if (file.exists()) continue
                            missing++

                            // Back off while the user is actively browsing a series.
                            while (System.currentTimeMillis() < pausePrefetchUntil) {
                                if (!isActive) return@launch
                                delay(2_000L)
                            }

                            prefetchSem.withPermit {
                                val startMs = System.currentTimeMillis()
                                try {
                                    val streamUrl = apiService.streamUrl(url, s.name, episodePath)
                                    val bmp = grabFrame(streamUrl)
                                    if (bmp != null) {
                                        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                                        done++
                                        tlog("✓ ${s.name} · ${shortName(episodePath)}  (${System.currentTimeMillis() - startMs}ms)")
                                    } else {
                                        tlog("✗ ${s.name} · ${shortName(episodePath)}  timeout")
                                    }
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    tlog("✗ ${s.name} · ${shortName(episodePath)}  błąd")
                                }
                            }
                            delay(500L) // gap between episodes — keep the Pi breathing
                        }
                    }
                }
                if (missing == 0) tlog("— Wszystkie miniatury już pobrane —")
                else tlog("— Prefetch gotowy: $done nowych —")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e   // job cancelled — not a network failure, don't mislabel
            } catch (_: Exception) {
                tlog("— Prefetch przerwany (brak połączenia) —")
            }
        }
    }
}
