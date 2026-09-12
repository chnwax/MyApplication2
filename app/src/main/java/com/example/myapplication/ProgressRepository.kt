package com.example.myapplication

import com.example.myapplication.di.AppScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

// Pure function — extracted for testability; never goes backward on time/watched state
internal fun mergeProgress(mem: AppProgress, srv: AppProgress): AppProgress {
    if (srv.series.isEmpty()) return mem
    if (mem.series.isEmpty()) return srv
    val allKeys = mem.series.keys + srv.series.keys
    val merged = allKeys.associateWith { name ->
        val m = mem.series[name]
        val s = srv.series[name]
        when {
            m == null -> s!!
            s == null -> m
            else -> {
                val allEps    = m.episodes.keys + s.episodes.keys
                val mergedEps = allEps.associateWith { key ->
                    val mEp = m.episodes[key]
                    val sEp = s.episodes[key]
                    when {
                        mEp == null -> sEp!!
                        sEp == null -> mEp
                        else -> EpisodeProgress(
                            time     = maxOf(mEp.time, sEp.time),
                            duration = if (sEp.duration > 0) sEp.duration else mEp.duration,
                            watched  = mEp.watched || sEp.watched
                        )
                    }
                }
                SeriesProgress(lastEp = maxOf(m.lastEp, s.lastEp), episodes = mergedEps)
            }
        }
    }
    return AppProgress(
        lastSeries = srv.lastSeries.ifEmpty { mem.lastSeries },
        series     = merged
    )
}

@OptIn(FlowPreview::class)
@Singleton
class ProgressRepository @Inject constructor(
    private val firestoreService: FirestoreService,
    private val cacheStore: ProgressCacheStore,
    private val settingsStore: SettingsStore,
    private val watchHistory: WatchHistoryStore,
    @AppScope private val appScope: CoroutineScope
) {
    private val _progress = MutableStateFlow(AppProgress())
    val progress: StateFlow<AppProgress> = _progress.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoadedFlow: StateFlow<Boolean> = _isLoaded.asStateFlow()

    @Volatile private var firestoreLoaded = false
        set(value) { field = value; _isLoaded.value = value }

    init {
        // Local disk mirror: 2s after the last change, persist to progress.json.
        // Runs REGARDLESS of connectivity so offline watches survive process death.
        // cacheStore.save() is atomic and never truncates existing data to empty.
        appScope.launch {
            _progress
                .drop(1)
                .debounce(2_000)
                .collect { snapshot -> cacheStore.save(snapshot) }
        }

        // Server auto-save: 15s after the last change, push to the Pi (deep-merge
        // endpoint). Skipped entirely in offline mode.
        appScope.launch {
            _progress
                .drop(1)
                .debounce(15_000)
                .collect { snapshot ->
                    if (!settingsStore.offlineNow && firestoreLoaded && snapshot.series.isNotEmpty()) {
                        try { firestoreService.saveProgress(snapshot) }
                        catch (_: Exception) {}
                    }
                }
        }
    }

    suspend fun loadFromFirestore() {
        firestoreLoaded = false

        // 1) Local disk first — instant and offline-safe. Merge so we never drop
        //    anything already in memory or on disk.
        cacheStore.load()?.let { disk ->
            _progress.update { current -> mergeProgress(current, disk) }
        }

        // 2) Offline mode: never contact the server.
        if (settingsStore.offlineNow) {
            firestoreLoaded = true
            return
        }

        // 3) Server merge (server is authoritative but mergeProgress guards against
        //    an empty/failed response wiping local data).
        var success = false
        repeat(3) { attempt ->
            if (success) return@repeat
            try {
                val serverData = firestoreService.loadProgress()
                if (serverData != null) {
                    _progress.update { current -> mergeProgress(current, serverData) }
                    success = true
                } else if (attempt < 2) {
                    kotlinx.coroutines.delay(500L * (attempt + 1))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (attempt < 2) kotlinx.coroutines.delay(500L * (attempt + 1))
            }
        }
        firestoreLoaded = true

        // 4) Persist the merged result (server + local) back to disk.
        cacheStore.save(_progress.value)
    }

    fun saveToFirestoreAsync(scope: CoroutineScope) {
        val snapshot = _progress.value
        // Always flush to disk (offline-safe, survives process death).
        scope.launch { cacheStore.save(snapshot) }
        if (settingsStore.offlineNow || !firestoreLoaded || snapshot.series.isEmpty()) return
        scope.launch { firestoreService.saveProgress(snapshot) }
    }

    fun progressFor(seriesName: String, epIndex: Int): EpisodeProgress =
        _progress.value.series[seriesName]?.episodes?.get(epIndex.toString()) ?: EpisodeProgress()

    fun updateMeta(seriesName: String, epIndex: Int) {
        watchHistory.record(seriesName, epIndex)
        _progress.update { current ->
            val sp = current.series[seriesName] ?: SeriesProgress()
            current.copy(
                lastSeries = seriesName,
                series = current.series + (seriesName to sp.copy(lastEp = epIndex))
            )
        }
    }

    fun commitProgress(seriesName: String, epIndex: Int, time: Double, duration: Double, watched: Boolean) {
        if (seriesName.isEmpty() || epIndex < 0) return
        // Dziennik „kiedy oglądane" (lokalny) — sam dławi zapisy do 1/30 s.
        watchHistory.record(seriesName, epIndex)
        _progress.update { current ->
            val sp       = current.series[seriesName] ?: SeriesProgress()
            val ep       = sp.episodes[epIndex.toString()] ?: EpisodeProgress()
            val isWatched = watched || ep.watched || (duration > 0 && time / duration >= 0.99)
            val updEp = ep.copy(
                time     = time,
                duration = if (duration > 0) duration else ep.duration,
                watched  = isWatched
            )
            val updSp = sp.copy(lastEp = epIndex, episodes = sp.episodes + (epIndex.toString() to updEp))
            current.copy(lastSeries = seriesName, series = current.series + (seriesName to updSp))
        }
    }
}
