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
    @AppScope private val appScope: CoroutineScope
) {
    private val _progress = MutableStateFlow(AppProgress())
    val progress: StateFlow<AppProgress> = _progress.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoadedFlow: StateFlow<Boolean> = _isLoaded.asStateFlow()

    @Volatile private var firestoreLoaded = false
        set(value) { field = value; _isLoaded.value = value }

    init {
        // Auto-save: 15s after the last progress change, push to Firestore.
        // Explicit saves (episode complete, player closed, app stop) still fire immediately.
        appScope.launch {
            _progress
                .drop(1)
                .debounce(15_000)
                .collect { snapshot ->
                    if (firestoreLoaded && snapshot.series.isNotEmpty()) {
                        try { firestoreService.saveProgress(snapshot) }
                        catch (_: Exception) {}
                    }
                }
        }
    }

    suspend fun loadFromFirestore() {
        firestoreLoaded = false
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
    }

    fun saveToFirestoreAsync(scope: CoroutineScope) {
        if (!firestoreLoaded || _progress.value.series.isEmpty()) return
        scope.launch { firestoreService.saveProgress(_progress.value) }
    }

    fun progressFor(seriesName: String, epIndex: Int): EpisodeProgress =
        _progress.value.series[seriesName]?.episodes?.get(epIndex.toString()) ?: EpisodeProgress()

    fun updateMeta(seriesName: String, epIndex: Int) {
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
