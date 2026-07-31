package com.example.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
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
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThumbnailRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: ApiService,
    private val settingsStore: SettingsStore
) {
    @Volatile private var thumbSem = Semaphore(2)
    private val thumbDir by lazy { File(context.filesDir, "ep_thumbs").also { it.mkdirs() } }

    private val repoScope  = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // User-initiated blocking bulk fetch ("Pobierz teraz" in Settings).
    @Volatile private var fetchJob: Job? = null
    // Startup "some thumbs missing — download?" check. Runs once per process launch.
    @Volatile private var checkJob: Job? = null
    @Volatile private var checkedThisLaunch = false
    // Test/preview: when true, the prompt's "Tak" runs a fake, network-free download.
    @Volatile private var demoMode = false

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

    // Blocking bulk-fetch progress — drives the full-screen loading overlay.
    private val _fetchState = MutableStateFlow(ThumbFetchState())
    val fetchState: StateFlow<ThumbFetchState> = _fetchState.asStateFlow()

    // Startup prompt: null = no prompt; >0 = number of missing thumbnails to offer.
    private val _missingPrompt = MutableStateFlow<Int?>(null)
    val missingPrompt: StateFlow<Int?> = _missingPrompt.asStateFlow()

    fun dismissMissingPrompt() { demoMode = false; _missingPrompt.value = null }

    /** Test/preview: raise the missing-thumbnails prompt with a sample count. Confirming
     *  it runs a fake, network-free download animation so the user can see the flow. */
    fun previewMissingPrompt(count: Int = 12) {
        demoMode = true
        _missingPrompt.value = count
    }

    /** Prompt "Tak" handler: preview animation in demo mode, else the real bulk fetch. */
    fun confirmDownload() {
        val preview = demoMode
        demoMode = false
        _missingPrompt.value = null
        if (preview) runPreview() else downloadMissingNow()
    }

    /** Fake bulk fetch — drives the same overlay/log as the real one, no disk or network. */
    private fun runPreview() {
        if (fetchJob?.isActive == true) return
        fetchJob = repoScope.launch(Dispatchers.IO) {
            val total = 12
            _fetchState.value = ThumbFetchState(active = true, done = 0, total = total)
            clearLog()
            tlog("— PODGLĄD: pobieranie miniatur —")
            try {
                for (i in 1..total) {
                    if (!isActive) break
                    delay(350)
                    _fetchState.update { it.copy(done = i) }
                    tlog("✓ Przykładowa seria · odcinek $i")
                }
                tlog("— Podgląd zakończony —")
                delay(600)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } finally {
                _fetchState.update { it.copy(active = false) }
            }
        }
    }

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
        if (series == activeSeries) return
        activeSeries = series
        _localThumbs.value = emptyMap()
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

    /** Display-only: surface an already-cached thumbnail from disk. NEVER hits the
     *  network — thumbnails download solely via the Settings "Pobierz teraz" action.
     *  scope/serverUrl kept for call-site compatibility. */
    fun request(
        scope: CoroutineScope,
        episodeIndex: Int,
        seriesName: String,
        episodePath: String,
        serverUrl: String
    ) {
        if (_localThumbs.value.containsKey(episodeIndex)) return
        val key  = safeName(episodePath).take(180)
        val file = File(seriesDir(seriesName), "$key.jpg")
        if (file.exists()) {
            _localThumbs.update { it + (episodeIndex to file.absolutePath) }
        }
    }

    /** User-initiated blocking bulk fetch. Enumerates every missing thumbnail, then
     *  downloads them with limited parallelism, publishing done/total progress to
     *  [fetchState] so the UI can show a modal loading screen. No artificial delays —
     *  this runs foreground because the user asked for it. Safe to call repeatedly. */
    fun downloadMissingNow() {
        if (fetchJob?.isActive == true) return
        fetchJob = repoScope.launch(Dispatchers.IO) {
            _fetchState.value = ThumbFetchState(active = true, done = 0, total = 0)
            clearLog()
            try {
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()

                // 1) Enumerate missing thumbnails up front so total is known.
                val missing = enumerateMissing(url, auth)
                val total = missing.size
                _fetchState.update { it.copy(total = total) }
                tlog("— Pobieranie miniatur: $total brakujących —")
                if (total == 0) { tlog("— Wszystkie miniatury już pobrane —"); return@launch }

                // 2) Fetch with limited parallelism (thumbSem permits).
                val doneCount = AtomicInteger(0)
                missing.map { (seriesName, episodePath, file) ->
                    launch {
                        thumbSem.withPermit {
                            if (!isActive) return@withPermit
                            val startMs = System.currentTimeMillis()
                            try {
                                val streamUrl = apiService.streamUrl(url, seriesName, episodePath)
                                val bmp = grabFrame(streamUrl)
                                if (bmp != null) {
                                    FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                                    tlog("✓ $seriesName · ${shortName(episodePath)}  (${System.currentTimeMillis() - startMs}ms)")
                                } else {
                                    tlog("✗ $seriesName · ${shortName(episodePath)}  timeout")
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                tlog("✗ $seriesName · ${shortName(episodePath)}  błąd")
                            } finally {
                                _fetchState.update { it.copy(done = doneCount.incrementAndGet()) }
                            }
                        }
                    }
                }.joinAll()

                tlog("— Gotowe —")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e   // cancelled by user — not a network failure
            } catch (_: Exception) {
                tlog("— Przerwane (brak połączenia) —")
            } finally {
                _fetchState.update { it.copy(active = false) }
            }
        }
    }

    /** Escape hatch: stop the blocking fetch and dismiss the overlay. */
    fun cancelDownloadNow() {
        fetchJob?.cancel()
        _fetchState.update { it.copy(active = false) }
    }

    /** Walk every series/season/episode on the server and return the on-disk-missing
     *  thumbnails as (series, episodePath, destFile). Network-bound; caller runs it off
     *  the main thread. Series that fail to enumerate are skipped. */
    private suspend fun enumerateMissing(url: String, auth: String?): List<Triple<String, String, File>> {
        val out = mutableListOf<Triple<String, String, File>>()
        val series = apiService.fetchSeries(url, auth).filter { it.name.lowercase() != "x" }
        for (s in series) {
            if (!repoScope.isActive) break
            val seasons = try { apiService.fetchSeasons(url, s.name, auth) } catch (_: Exception) { continue }
            for (season in seasons) {
                for (episodeFile in season.episodes) {
                    val episodePath = if (season.name.isNotEmpty()) "${season.name}/$episodeFile" else episodeFile
                    val file = File(seriesDir(s.name), "${safeName(episodePath).take(180)}.jpg")
                    if (!file.exists()) out.add(Triple(s.name, episodePath, file))
                }
            }
        }
        return out
    }

    /** On app entry: if any thumbnails are missing, raise [missingPrompt] with the count
     *  so the UI can ask the user whether to download them. Runs once per launch and never
     *  contacts the server in offline mode. */
    fun checkMissingThumbs() {
        if (checkedThisLaunch || checkJob?.isActive == true) return
        checkedThisLaunch = true
        checkJob = repoScope.launch(Dispatchers.IO) {
            try {
                if (settingsStore.offlineNow) return@launch
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                val missing = enumerateMissing(url, auth).size
                if (missing > 0) _missingPrompt.value = missing
            } catch (_: Exception) {
                // No connection / server error — stay silent, don't nag the user.
            }
        }
    }
}

/** Progress of the blocking "Pobierz teraz" bulk thumbnail fetch. */
data class ThumbFetchState(
    val active: Boolean = false,
    val done:   Int = 0,
    val total:  Int = 0
)
