package com.example.myapplication

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class EpisodesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: ApiService,
    private val downloadService: DownloadService,
    private val settingsStore: SettingsStore,
    private val bookmarkStore: BookmarkStore,
    private val progressRepository: ProgressRepository,
    private val imageStore: SeriesImageStore,
    private val jikanService: JikanService,
    private val malLinker: MalLinker,
    private val bannerService: BannerService,
    private val notificationManager: DownloadNotificationManager,
    private val seasonsCache: SeasonsCacheStore,
    val thumbnailRepository: ThumbnailRepository
) : ViewModel() {

    val progress: StateFlow<AppProgress> = progressRepository.progress

    private val _episodesScreenState = MutableStateFlow(EpisodesScreenState())
    val episodesScreenState: StateFlow<EpisodesScreenState> = _episodesScreenState.asStateFlow()

    // Szeroki banner nagłówka szczegółów — wybrany/pobrany z aktywnego źródła hero.
    private val _banner = MutableStateFlow<String?>(null)
    val banner: StateFlow<String?> = _banner.asStateFlow()

    private val _currentEpisodeFiles = MutableStateFlow<List<String>>(emptyList())
    val currentEpisodeFiles: StateFlow<List<String>> = _currentEpisodeFiles.asStateFlow()

    private val _jikanLinkState = MutableStateFlow<JikanLinkState>(JikanLinkState.Idle)
    val jikanLinkState: StateFlow<JikanLinkState> = _jikanLinkState.asStateFlow()

    // Dane z MAL bieżącej serii — powiązanie robi się samo, w tle.
    private val _seriesName = MutableStateFlow("")
    val malInfo: StateFlow<JikanAnimeInfo?> = combine(_seriesName, malLinker.links) { name, links -> links[name] }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _malMatching = MutableStateFlow(false)
    val malMatching: StateFlow<Boolean> = _malMatching.asStateFlow()

    private val _bookmarked = MutableStateFlow(false)
    val bookmarked: StateFlow<Boolean> = _bookmarked.asStateFlow()

    private val _posterPath = MutableStateFlow<String?>(null)
    val posterPath: StateFlow<String?> = _posterPath.asStateFlow()

    val serverUrl: StateFlow<String> = settingsStore.serverUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_URL)

    val localThumbs: StateFlow<Map<Int, String>> = thumbnailRepository.localThumbs

    private var currentSeriesName: String = ""
    private var rawSeasons: List<SeasonInfo> = emptyList()

    // Offline: the list is shown for downloaded episodes only, but the underlying
    // _currentEpisodeFiles still holds the FULL cached layout so each row keeps its
    // true global index (and therefore the correct watched flag).
    private var offlineDownloadedOnly: Boolean = false

    // One WorkInfo observer per unique download, keyed by "series::file".
    private val observationJobs = mutableMapOf<String, Job>()

    init {
        viewModelScope.launch {
            progressRepository.progress
                // Only rebuild the episode list when watched-status changes for the current
                // series — not on every time-position update (which happens every ~3 s during
                // playback and would rebuild the whole list for no visible UI change).
                .distinctUntilChanged { old, new ->
                    old.series[currentSeriesName]?.episodes
                        ?.mapValues { it.value.watched } ==
                    new.series[currentSeriesName]?.episodes
                        ?.mapValues { it.value.watched }
                }
                .collect {
                    if (currentSeriesName.isNotEmpty() && _currentEpisodeFiles.value.isNotEmpty()) {
                        buildEpisodesUiState(currentSeriesName, _currentEpisodeFiles.value)
                    }
                }
        }
    }

    fun loadEpisodes(seriesName: String) {
        currentSeriesName = seriesName
        _seriesName.value = seriesName
        _bookmarked.value = bookmarkStore.isBookmarked(seriesName)
        viewModelScope.launch {
            _malMatching.value = malLinker.links.value[seriesName] == null
            try { malLinker.ensure(seriesName) } finally { _malMatching.value = false }
        }
        thumbnailRepository.setActiveSeries(seriesName)
        _banner.value = null
        viewModelScope.launch {
            _banner.value = bannerService.chosen(seriesName)
            if (_banner.value == null && !settingsStore.offlineMode.first()) {
                val src = BannerSource.from(settingsStore.heroBannerSource.first(), BannerSource.DEFAULT_HERO)
                _banner.value = runCatching { bannerService.fetch(seriesName, src) }.getOrNull()
            }
        }
        viewModelScope.launch {
            _posterPath.value = imageStore.getLocalPath(seriesName)
            _episodesScreenState.update { it.copy(isLoading = true, error = null) }

            // Offline mode: never touch the server — rebuild from the cached layout.
            if (settingsStore.offlineMode.first()) {
                showOfflineEpisodes(seriesName, error = null)
                return@launch
            }

            try {
                val url     = settingsStore.serverUrl.first()
                val authHdr = settingsStore.authHeader.first()
                if (_posterPath.value == null) {
                    val p = imageStore.downloadFromServer(seriesName, url, authHdr)
                    if (p != null) _posterPath.value = p
                }
                val seasons = apiService.fetchSeasons(url, seriesName, authHdr)
                rawSeasons = seasons
                seasonsCache.put(seriesName, seasons)   // keep the offline layout warm
                offlineDownloadedOnly = false
                val files = seasons.toEpisodeFiles()
                _currentEpisodeFiles.value = files
                val seasonNames = seasons.map { it.name }.filter { it.isNotEmpty() }
                buildEpisodesUiState(seriesName, files)
                _episodesScreenState.update { prev ->
                    prev.copy(isLoading = false, seasons = seasonNames, selectedSeason = "")
                }
                autoSelectActiveSeason(seriesName, files, seasonNames)
            } catch (e: Exception) {
                val reason = "${e.javaClass.simpleName}: ${e.message?.take(300)}"
                android.util.Log.e("EpisodesVM", "fetchSeasons failed: $reason")
                showOfflineEpisodes(seriesName, error = "Server error (showing downloads):\n$reason")
            }
        }
    }

    // Build the episode list without the server. Prefers the cached full season layout so
    // each downloaded episode keeps its TRUE global index (and thus the right watched flag);
    // the display is then filtered to downloaded episodes only. Falls back to the downloaded
    // files alone only if this series was never opened online (no cached layout) — indexes
    // can't be recovered then, but the episodes are at least watchable.
    private suspend fun showOfflineEpisodes(seriesName: String, error: String?) {
        val cached    = seasonsCache.get(seriesName)
        val downloads = downloadService.listDownloads()[seriesName].orEmpty()

        if (cached.isEmpty() && downloads.isEmpty()) {
            _episodesScreenState.update {
                it.copy(isLoading = false, error = error ?: "Tryb offline — brak pobranych odcinków.")
            }
            return
        }

        val files: List<String>
        if (cached.isNotEmpty()) {
            files = cached.toEpisodeFiles()
            rawSeasons = cached
            offlineDownloadedOnly = true
        } else {
            files = downloads.map { it.filename }
            rawSeasons = emptyList()
            offlineDownloadedOnly = false
        }
        _currentEpisodeFiles.value = files

        // Season chips reflect only seasons that actually have downloads.
        val all = buildAllEpisodes(seriesName, files)
        val downloadedSeasons = all.filter { it.isDownloaded }
            .map { it.seasonName }
            .filter { it.isNotEmpty() }
            .distinct()

        buildEpisodesUiState(seriesName, files)
        _episodesScreenState.update { prev ->
            prev.copy(isLoading = false, error = error, seasons = downloadedSeasons, selectedSeason = "")
        }
        autoSelectActiveSeason(seriesName, files, downloadedSeasons)
    }

    fun selectSeason(seasonName: String) {
        val all     = buildAllEpisodes(currentSeriesName, _currentEpisodeFiles.value)
        val bySeason = if (seasonName.isEmpty()) all else all.filter { it.seasonName == seasonName }
        _episodesScreenState.update { it.copy(selectedSeason = seasonName, episodes = applyVisibilityFilter(bySeason)) }
    }

    private fun autoSelectActiveSeason(seriesName: String, files: List<String>, seasonNames: List<String>) {
        if (seasonNames.size <= 1) return
        val all    = buildAllEpisodes(seriesName, files)
        val target = seasonNames.firstOrNull { season ->
            applyVisibilityFilter(all.filter { it.seasonName == season }).any { !it.progress.watched }
        } ?: return
        _episodesScreenState.update { prev ->
            val bySeason = all.filter { it.seasonName == target }
            prev.copy(selectedSeason = target, episodes = applyVisibilityFilter(bySeason))
        }
    }

    // Offline shows only downloaded rows; online shows everything.
    private fun applyVisibilityFilter(list: List<EpisodeUiState>): List<EpisodeUiState> =
        if (offlineDownloadedOnly) list.filter { it.isDownloaded } else list

    private fun buildAllEpisodes(seriesName: String, files: List<String>): List<EpisodeUiState> {
        val seriesProgress = progressRepository.progress.value.series[seriesName]
        return files.mapIndexed { index, filename ->
            val ep         = seriesProgress?.episodes?.get(index.toString()) ?: EpisodeProgress()
            val downloaded = downloadService.isDownloaded(seriesName, filename)
            val parts      = filename.split("/")
            val seasonName = if (parts.size > 1) parts.dropLast(1).joinToString("/") else ""
            // Preserve any in-flight download state across list rebuilds; otherwise a
            // rebuild (e.g. when a *different* episode finishes) would wipe active rows
            // back to Idle even though their worker is still running.
            val existing = _episodesScreenState.value.episodes
                .firstOrNull { it.index == index }?.downloadState
            EpisodeUiState(
                index         = index,
                filename      = filename,
                displayName   = prettyEpisodeName(filename, seriesName, index),
                seasonName    = seasonName,
                progress      = ep,
                downloadState = if (downloaded) DownloadState.Idle else existing ?: DownloadState.Idle,
                isDownloaded  = downloaded
            )
        }
    }

    private fun buildEpisodesUiState(seriesName: String, files: List<String>) {
        val all      = buildAllEpisodes(seriesName, files)
        val selected = _episodesScreenState.value.selectedSeason
        val bySeason = if (selected.isEmpty()) all else all.filter { it.seasonName == selected }
        _episodesScreenState.update { it.copy(episodes = applyVisibilityFilter(bySeason)) }
    }


    // Start a fresh download OR resume a paused one. The worker resumes from the
    // kept .part via HTTP Range, so a resume continues instead of restarting.
    fun downloadEpisode(seriesName: String, episodeUiState: EpisodeUiState) {
        val idx      = episodeUiState.index
        val filename = episodeUiState.filename
        updateEpisodeDownloadState(idx, DownloadState.Downloading(0f))
        enqueueDownload(seriesName, idx, filename)
    }

    // Pause: stop the worker (frees network/battery), keep the row so the user can resume.
    fun pauseDownload(seriesName: String, episodeUiState: EpisodeUiState) {
        val idx      = episodeUiState.index
        val filename = episodeUiState.filename
        val frozen   = (currentDownloadState(idx) as? DownloadState.Downloading)?.progress ?: 0f
        WorkManager.getInstance(context).cancelUniqueWork("${seriesName}::${filename}")
        notificationManager.cancel(seriesName, filename)
        updateEpisodeDownloadState(idx, DownloadState.Paused(frozen))
    }

    // Cancel: stop the worker, drop the partial file, return the row to Idle.
    fun cancelDownload(seriesName: String, episodeUiState: EpisodeUiState) {
        val idx      = episodeUiState.index
        val filename = episodeUiState.filename
        WorkManager.getInstance(context).cancelUniqueWork("${seriesName}::${filename}")
        notificationManager.cancel(seriesName, filename)
        downloadService.deletePartial(seriesName, filename)
        updateEpisodeDownloadState(idx, DownloadState.Idle)
    }

    private fun currentDownloadState(index: Int): DownloadState =
        _episodesScreenState.value.episodes.firstOrNull { it.index == index }?.downloadState
            ?: DownloadState.Idle

    private fun enqueueDownload(seriesName: String, idx: Int, filename: String) {
        // Credentials are read inside the worker (never persisted in WorkManager input).
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(
                DownloadWorker.KEY_BASE_URL    to serverUrl.value,
                DownloadWorker.KEY_SERIES_NAME to seriesName,
                DownloadWorker.KEY_FILENAME    to filename
            ))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag("anime_download")
            .build()

        val uniqueName = "${seriesName}::${filename}"
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.KEEP, request)

        // One observer per episode: cancel the previous one so repeated pause/resume
        // doesn't stack collectors all writing the same row.
        observationJobs.remove(uniqueName)?.cancel()
        observationJobs[uniqueName] = wm.getWorkInfoByIdFlow(request.id)
            .onEach { info ->
                when (info?.state) {
                    WorkInfo.State.ENQUEUED ->
                        if (currentDownloadState(idx) !is DownloadState.Paused) {
                            updateEpisodeDownloadState(idx, DownloadState.Downloading(0f))
                        }
                    WorkInfo.State.RUNNING -> {
                        // Ignore late RUNNING emissions after a user pause so they don't un-pause the UI.
                        if (currentDownloadState(idx) !is DownloadState.Paused) {
                            val p   = info.progress.getFloat(DownloadWorker.KEY_PROGRESS, 0f)
                            val bps = info.progress.getLong(DownloadWorker.KEY_SPEED, 0L)
                            val eta = info.progress.getLong(DownloadWorker.KEY_ETA, -1L)
                            updateEpisodeDownloadState(idx, DownloadState.Downloading(p, bps, eta))
                        }
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        updateEpisodeDownloadState(idx, DownloadState.Done)
                        buildEpisodesUiState(seriesName, _currentEpisodeFiles.value)
                        observationJobs.remove(uniqueName)?.cancel()
                    }
                    // CANCELLED = user pause/cancel; terminal state is already set at the call site.
                    WorkInfo.State.CANCELLED -> observationJobs.remove(uniqueName)
                    WorkInfo.State.FAILED -> {
                        updateEpisodeDownloadState(idx, DownloadState.Error("Download failed"))
                        observationJobs.remove(uniqueName)
                    }
                    else -> {}
                }
            }
            .launchIn(viewModelScope)
    }

    private fun updateEpisodeDownloadState(index: Int, state: DownloadState) {
        _episodesScreenState.update { screen ->
            screen.copy(episodes = screen.episodes.map { ep ->
                if (ep.index == index) ep.copy(downloadState = state) else ep
            })
        }
    }

    fun requestThumb(episodeIndex: Int, seriesName: String, episodePath: String) {
        thumbnailRepository.request(viewModelScope, episodeIndex, seriesName, episodePath, serverUrl.value)
    }

    // ── Lista / MAL ───────────────────────────────────────────────────────────

    fun toggleBookmark(seriesName: String) {
        val add = !_bookmarked.value
        _bookmarked.value = add
        viewModelScope.launch {
            if (add) bookmarkStore.addBookmark(seriesName) else bookmarkStore.removeBookmark(seriesName)
        }
    }

    /** Powiązanie wybrane ręcznie — automat już go nie ruszy. */
    fun linkManually(seriesName: String, info: JikanAnimeInfo) {
        viewModelScope.launch {
            malLinker.linkManually(seriesName, info)
            _jikanLinkState.value = JikanLinkState.Linked(info)
            val url = info.imageUrl ?: return@launch
            imageStore.downloadPoster(seriesName, url)
        }
    }

    fun isManualMalLink(seriesName: String): Boolean = malLinker.isManual(seriesName)

    fun unlinkMal(seriesName: String) {
        viewModelScope.launch { malLinker.unlink(seriesName) }
    }

    fun searchJikanForSeries(query: String) {
        val trimmed = query.trim()
        _jikanLinkState.value = JikanLinkState.Searching
        viewModelScope.launch {
            val malId = trimmed.toIntOrNull()
            if (malId != null) {
                val info = jikanService.fetchAnimeInfo(malId)
                _jikanLinkState.value = if (info == null)
                    JikanLinkState.Error("Brak anime o ID $malId w MyAnimeList")
                else JikanLinkState.Results(listOf(info))
            } else {
                val results = jikanService.searchAnime(trimmed)
                _jikanLinkState.value = if (results.isEmpty())
                    JikanLinkState.Error("Brak wyników w MyAnimeList")
                else JikanLinkState.Results(results)
            }
        }
    }

    fun resetJikanLinkState() { _jikanLinkState.value = JikanLinkState.Idle }
}
