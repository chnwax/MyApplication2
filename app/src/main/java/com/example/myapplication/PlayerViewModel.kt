package com.example.myapplication

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val apiService: ApiService,
    private val downloadService: DownloadService,
    private val settingsStore: SettingsStore,
    private val seasonsCache: SeasonsCacheStore,
    private val segmentsCache: SegmentsCacheStore,
    val progressRepository: ProgressRepository
) : ViewModel() {

    val playerState: StateFlow<PlayerState>
        get() = _playerState.asStateFlow()
    private val _playerState = MutableStateFlow(PlayerState())

    val serverUrl: StateFlow<String> = settingsStore.serverUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_URL)

    val authHeader: StateFlow<String?> = settingsStore.authHeader
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Lista plików odcinków bieżącej serii — zasila wybór odcinka w playerze.
    private val _episodeList = MutableStateFlow<List<String>>(emptyList())
    val episodeList: StateFlow<List<String>> = _episodeList.asStateFlow()

    private val _segments = MutableStateFlow(EpisodeSegments())
    val segments: StateFlow<EpisodeSegments> = _segments.asStateFlow()

    private val _autoSkip = MutableStateFlow(emptySet<String>())
    val autoSkip: StateFlow<Set<String>> = _autoSkip.asStateFlow()

    fun toggleAutoSkip(key: String) {
        _autoSkip.value = _autoSkip.value.let { if (key in it) it - key else it + key }
    }

    fun initAutoSkip(keys: Set<String>) {
        _autoSkip.value = keys
    }

    private var episodeFiles: List<String>  = emptyList()
    private var pendingSeriesName: String   = ""
    private var pendingEpIndex: Int         = -1
    private var pendingTime: Double         = 0.0
    private var pendingDuration: Double     = 0.0
    private var completedEpisodeKey: String = ""
    private var periodicSyncJob: Job?       = null
    private var segmentsFetchJob: Job?      = null
    private var segmentsPrefetchJob: Job?   = null

    fun preparePlayer(seriesName: String, episodeIndex: Int) {
        viewModelScope.launch {
            val files    = ensureEpisodesFor(seriesName)
            if (files.isEmpty()) return@launch
            val filename = files.getOrNull(episodeIndex) ?: return@launch
            val ep       = progressRepository.progressFor(seriesName, episodeIndex)
            val startMs  = if (ep.watched) 0L else ep.time.times(1000).toLong()
            val uri      = buildMediaUri(seriesName, filename)

            _playerState.value = PlayerState(
                seriesName      = seriesName,
                episodeIndex    = episodeIndex,
                episodeFilename = filename,
                mediaUri        = uri,
                startPositionMs = startMs,
                totalEpisodes   = files.size
            )
            progressRepository.updateMeta(seriesName, episodeIndex)
            completedEpisodeKey = ""
            startPeriodicSync()

            _segments.value = EpisodeSegments()
            segmentsFetchJob?.cancel()
            segmentsFetchJob = viewModelScope.launch {
                // Offline: markers come from the local cache (written at download/play time).
                if (settingsStore.offlineNow) {
                    _segments.value = segmentsCache.get(seriesName, filename)
                    return@launch
                }
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                // Retry: przy auto-przejściu na następny odcinek serwer (Pi) bywa
                // zajęty startem streamu i pierwszy fetch potrafi paść — bez retry
                // znikały znaczniki intro/outro aż do ponownego wejścia z menu.
                repeat(4) { attempt ->
                    val seg = try {
                        apiService.fetchTracks(url, seriesName, filename, auth)
                    } catch (e: Exception) {
                        EpisodeSegments()
                    }
                    if (seg != EpisodeSegments()) {
                        _segments.value = seg
                        segmentsCache.put(seriesName, filename, seg)   // warm cache for offline
                        return@launch
                    }
                    if (attempt < 3) delay(3_000)
                }
                // Server gave nothing after retries — fall back to any cached copy.
                _segments.value = segmentsCache.get(seriesName, filename)
            }

            // Prefetch: ogrzej cache ffprobe na Pi dla NASTĘPNEGO odcinka w trakcie
            // oglądania bieżącego. Bez tego po skipie Pi robi ffprobe równocześnie
            // ze startem streamu (Pi Zero W + USB HDD) i znaczniki ładują się ~30 s.
            segmentsPrefetchJob?.cancel()
            segmentsPrefetchJob = viewModelScope.launch {
                if (settingsStore.offlineNow) return@launch
                val nextFilename = files.getOrNull(episodeIndex + 1) ?: return@launch
                delay(20_000)  // najpierw niech stream bieżącego się ustabilizuje
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                try {
                    val seg = apiService.fetchTracks(url, seriesName, nextFilename, auth)
                    if (seg != EpisodeSegments()) segmentsCache.put(seriesName, nextFilename, seg)
                } catch (_: Exception) {}
            }
        }
    }

    private suspend fun ensureEpisodesFor(seriesName: String): List<String> {
        if (_playerState.value.seriesName == seriesName && episodeFiles.isNotEmpty()) {
            _episodeList.value = episodeFiles
            return episodeFiles
        }
        // Offline: use the cached full layout so episodeIndex matches the list screen and
        // progress writes land on the right episode (never the downloaded-only subset,
        // whose shifted indexes would corrupt other seasons' watched state).
        if (settingsStore.offlineNow) {
            val files = offlineEpisodeFiles(seriesName)
            episodeFiles = files
            _episodeList.value = files
            return files
        }
        val url     = settingsStore.serverUrl.first()
        val authHdr = settingsStore.authHeader.first()
        return try {
            val seasons = apiService.fetchSeasons(url, seriesName, authHdr)
            seasonsCache.put(seriesName, seasons)   // keep the offline layout warm
            val files = seasons.toEpisodeFiles()
            episodeFiles = files
            _episodeList.value = files
            files
        } catch (e: Exception) {
            val files = offlineEpisodeFiles(seriesName)
            if (files.isNotEmpty()) episodeFiles = files
            _episodeList.value = files
            files
        }
    }

    private suspend fun offlineEpisodeFiles(seriesName: String): List<String> {
        val cached = seasonsCache.get(seriesName).toEpisodeFiles()
        return cached.ifEmpty {
            downloadService.listDownloads()[seriesName]?.map { it.filename } ?: emptyList()
        }
    }

    private fun buildMediaUri(seriesName: String, filename: String): Uri {
        val localFile = downloadService.localFile(seriesName, filename)
        return if (localFile.exists()) Uri.fromFile(localFile)
               else Uri.parse(apiService.streamUrl(serverUrl.value, seriesName, filename))
    }

    fun onPlaybackPositionChanged(positionMs: Long, durationMs: Long) {
        val state = _playerState.value
        if (state.seriesName.isEmpty()) return
        pendingSeriesName = state.seriesName
        pendingEpIndex    = state.episodeIndex
        pendingTime       = positionMs / 1000.0
        if (durationMs > 0) pendingDuration = durationMs / 1000.0
    }

    private fun commitPendingProgress(watched: Boolean) {
        progressRepository.commitProgress(
            pendingSeriesName, pendingEpIndex, pendingTime, pendingDuration, watched
        )
    }

    fun onEpisodeCompleted() {
        val state = _playerState.value
        val epKey = "${state.seriesName}:${state.episodeIndex}"
        if (completedEpisodeKey == epKey) return
        completedEpisodeKey = epKey

        commitPendingProgress(watched = true)
        progressRepository.saveToFirestoreAsync(viewModelScope)

        val nextIndex = state.episodeIndex + 1
        if (nextIndex < state.totalEpisodes) {
            preparePlayer(state.seriesName, nextIndex)
        }
    }

    fun onPlayerClosed() {
        stopPeriodicSync()
        commitPendingProgress(watched = false)
        progressRepository.saveToFirestoreAsync(viewModelScope)
    }

    // Commits local progress every 3s. Firestore auto-save handled by ProgressRepository.debounce(15s).
    private fun startPeriodicSync() {
        periodicSyncJob?.cancel()
        periodicSyncJob = viewModelScope.launch {
            while (isActive) {
                delay(3_000)
                commitPendingProgress(watched = false)
            }
        }
    }

    private fun stopPeriodicSync() {
        periodicSyncJob?.cancel()
        periodicSyncJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopPeriodicSync()
        commitPendingProgress(watched = false)
    }
}
