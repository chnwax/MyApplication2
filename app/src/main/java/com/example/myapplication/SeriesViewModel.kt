package com.example.myapplication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SeriesViewModel @Inject constructor(
    private val apiService: ApiService,
    private val downloadService: DownloadService,
    private val settingsStore: SettingsStore,
    private val orderStore: SeriesOrderStore,
    private val imageStore: SeriesImageStore,
    private val bookmarkStore: BookmarkStore,
    private val malLinker: MalLinker,
    private val bannerService: BannerService,
    private val progressRepository: ProgressRepository,
    private val thumbnailRepository: ThumbnailRepository,
    private val watchHistory: WatchHistoryStore,
    private val seasonsCache: SeasonsCacheStore
) : ViewModel() {

    // Układ sezonów z lokalnego cache'u — pozwala pokazać nazwę sezonu przy
    // kartach „w toku" bez odpytywania serwera o każdą serię z osobna.
    private val _seasonLayouts = MutableStateFlow<Map<String, List<SeasonInfo>>>(emptyMap())
    val seasonLayouts: StateFlow<Map<String, List<SeasonInfo>>> = _seasonLayouts.asStateFlow()

    val progress: StateFlow<AppProgress> = progressRepository.progress

    /** Dziennik „kiedy oglądane" — najnowsze na początku. */
    val history: StateFlow<List<HistoryEntry>> = watchHistory.entries

    fun forgetHistory(seriesName: String) = watchHistory.forget(seriesName)
    fun clearHistory() = watchHistory.clear()
    val progressLoaded: StateFlow<Boolean> = progressRepository.isLoadedFlow

    // Drives the modal loading overlay while the user's bulk thumbnail fetch runs.
    val thumbFetch: StateFlow<ThumbFetchState> = thumbnailRepository.fetchState
    fun cancelThumbFetch() = thumbnailRepository.cancelDownloadNow()

    // Startup "brakuje X miniatur — pobrać?" prompt (null = brak).
    val missingThumbPrompt: StateFlow<Int?> = thumbnailRepository.missingPrompt
    fun dismissThumbPrompt() = thumbnailRepository.dismissMissingPrompt()
    fun confirmThumbDownload() = thumbnailRepository.confirmDownload()

    private val _seriesScreenState = MutableStateFlow(SeriesScreenState())
    val seriesScreenState: StateFlow<SeriesScreenState> = _seriesScreenState.asStateFlow()

    private val _seriesImageUrls = MutableStateFlow<Map<String, String?>>(emptyMap())
    val seriesImageUrls: StateFlow<Map<String, String?>> = _seriesImageUrls.asStateFlow()

    // Serie, które mają cokolwiek pobrane — filtr „Pobrane" w Zbiorze.
    private val _downloadedSeries = MutableStateFlow<Set<String>>(emptySet())
    val downloadedSeries: StateFlow<Set<String>> = _downloadedSeries.asStateFlow()

    val serverUrl: StateFlow<String> = settingsStore.serverUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_URL)

    private var imageFetchJob: Job? = null

    private var autoLinkJob: Job? = null

    /** Powiązania z MAL (nazwa serii → dane) — ocena w hero, wyszukiwanie po tytułach MAL. */
    val malLinks: StateFlow<Map<String, JikanAnimeInfo>> = malLinker.links

    // Dane MAL serii z hero (ocena, rok) — z automatycznego powiązania.
    private val _heroName = MutableStateFlow<String?>(null)
    val heroInfo: StateFlow<JikanAnimeInfo?> = combine(_heroName, malLinker.links) { name, links -> links[name] }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private var heroInfoName: String? = null

    /** Zbiór: siatka kadrów (domyślnie) albo lista-indeks. Zapamiętane między uruchomieniami. */
    val libraryGrid: StateFlow<Boolean> = settingsStore.libraryGrid
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setLibraryGrid(grid: Boolean) {
        viewModelScope.launch { settingsStore.saveLibraryGrid(grid) }
    }

    // Wybrane w ustawieniach źródła grafik
    val heroSource: StateFlow<BannerSource> = settingsStore.heroBannerSource
        .map { BannerSource.from(it, BannerSource.DEFAULT_HERO) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BannerSource.DEFAULT_HERO)

    val continueSource: StateFlow<BannerSource> = settingsStore.continueBannerSource
        .map { BannerSource.from(it, BannerSource.DEFAULT_CONTINUE) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BannerSource.DEFAULT_CONTINUE)

    // Grafiki kart "Kontynuuj" (nazwa → URL) z wybranego źródła
    private val _continueBanners = MutableStateFlow<Map<String, String?>>(emptyMap())
    val continueBanners: StateFlow<Map<String, String?>> = _continueBanners.asStateFlow()
    private val continueRequested = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun requestContinueBanner(seriesName: String) {
        val src = continueSource.value
        val key = "${src.name}::$seriesName"
        if (!continueRequested.add(key)) return
        viewModelScope.launch {
            val path = runCatching { bannerService.continueBanner(seriesName, src) }.getOrNull()
            _continueBanners.value = _continueBanners.value + (seriesName to path)
        }
    }

    // Szeroki banner hero z wybranego źródła — null gdy brak, wtedy fallback na plakat
    private val _heroBanner = MutableStateFlow<String?>(null)
    val heroBanner: StateFlow<String?> = _heroBanner.asStateFlow()

    // false = jeszcze nie wiemy, czy jest banner → hero pokazuje shimmer zamiast
    // plakatu (bez "mignięcia" plakat → banner przy starcie)
    private val _heroBannerReady = MutableStateFlow(false)
    val heroBannerReady: StateFlow<Boolean> = _heroBannerReady.asStateFlow()

    // Poziome dopasowanie bannera hero (0..1) — ustawiane w pickerze po wyborze
    private val _heroBannerOffsetX = MutableStateFlow(0.5f)
    val heroBannerOffsetX: StateFlow<Float> = _heroBannerOffsetX.asStateFlow()

    // Pionowe dopasowanie bannera hero (0..1)
    private val _heroBannerOffsetY = MutableStateFlow(0.5f)
    val heroBannerOffsetY: StateFlow<Float> = _heroBannerOffsetY.asStateFlow()

    // Tryb dopasowania kadru na żywo (2D) wprost na realnym hero banerze
    private val _heroAdjustMode = MutableStateFlow(false)
    val heroAdjustMode: StateFlow<Boolean> = _heroAdjustMode.asStateFlow()
    private var heroAdjustName: String? = null
    private var heroAdjustPrevX = 0.5f
    private var heroAdjustPrevY = 0.5f

    private var heroBannerSourceUsed: BannerSource? = null

    // ── Picker bannerów (jak grid na PC) ──────────────────────────────────────
    enum class PickerKind { HERO, CONTINUE, POSTER }

    private val _bannerPickerFor = MutableStateFlow<String?>(null)   // nazwa serii lub null (ukryty)
    val bannerPickerFor: StateFlow<String?> = _bannerPickerFor.asStateFlow()
    private var pickerKind: PickerKind = PickerKind.HERO

    private val _bannerPickerIsHero = MutableStateFlow(true)
    val bannerPickerIsHero: StateFlow<Boolean> = _bannerPickerIsHero.asStateFlow()

    private val _bannerOptions = MutableStateFlow<List<BannerOption>>(emptyList())
    val bannerOptions: StateFlow<List<BannerOption>> = _bannerOptions.asStateFlow()

    private val _bannerOptionsLoading = MutableStateFlow(false)
    val bannerOptionsLoading: StateFlow<Boolean> = _bannerOptionsLoading.asStateFlow()

    private fun openPicker(seriesName: String, kind: PickerKind) {
        pickerKind = kind
        _bannerPickerIsHero.value = kind == PickerKind.HERO
        _bannerPickerFor.value = seriesName
        _bannerOptions.value = emptyList()
        _bannerOptionsLoading.value = true
        viewModelScope.launch {
            _bannerOptions.value = runCatching { bannerService.fetchOptions(seriesName) }.getOrDefault(emptyList())
            _bannerOptionsLoading.value = false
        }
    }

    fun openBannerPicker(seriesName: String)   = openPicker(seriesName, PickerKind.HERO)
    fun openContinuePicker(seriesName: String) = openPicker(seriesName, PickerKind.CONTINUE)
    fun openPosterPicker(seriesName: String)   = openPicker(seriesName, PickerKind.POSTER)

    fun closeBannerPicker() { _bannerPickerFor.value = null }

    fun chooseBanner(seriesName: String, url: String, offsetX: Float = 0.5f) {
        when (pickerKind) {
            PickerKind.HERO -> {
                // Natychmiastowy podgląd z URL; w tle pobierz na dysk i podmień na
                // lokalną ścieżkę, żeby kolejne ładowania były bez sieci.
                if (heroInfoName == seriesName) {
                    _heroBanner.value = url
                }
                viewModelScope.launch {
                    val local = bannerService.setChosenHero(seriesName, url)
                    if (heroInfoName == seriesName) _heroBanner.value = local
                }
                // Wejdź w tryb dopasowania 2D na żywo na realnym hero banerze.
                heroAdjustName  = seriesName
                heroAdjustPrevX = _heroBannerOffsetX.value
                heroAdjustPrevY = _heroBannerOffsetY.value
                _heroBannerOffsetX.value = 0.5f
                _heroBannerOffsetY.value = 0.5f
                _heroAdjustMode.value = true
            }
            PickerKind.CONTINUE -> {
                // Pobierz na dysk, potem podmień na lokalną ścieżkę (fallback: URL).
                _continueBanners.value = _continueBanners.value + (seriesName to url)
                viewModelScope.launch {
                    val path = bannerService.setChosenContinue(seriesName, url)
                    if (path != null) {
                        _continueBanners.value = _continueBanners.value + (seriesName to path)
                    }
                }
            }
            PickerKind.POSTER -> {
                // Podmień lokalny plakat serii (kafle i wiersze Zbioru).
                viewModelScope.launch {
                    val path = imageStore.downloadPoster(seriesName, url)
                    if (path != null) {
                        // Ta sama ścieżka pliku co wcześniej — wymuś emisję mapy
                        // (null → path), żeby kafle się przeładowały.
                        _seriesImageUrls.update { it + (seriesName to null) }
                        _seriesImageUrls.update { it + (seriesName to path) }
                    }
                }
            }
        }
        _bannerPickerFor.value = null
    }

    // ── Dopasowanie kadru hero na żywo (2D: pion + poziom naraz) ──────────────
    fun updateHeroAdjust(offsetX: Float, offsetY: Float) {
        _heroBannerOffsetX.value = offsetX.coerceIn(0f, 1f)
        _heroBannerOffsetY.value = offsetY.coerceIn(0f, 1f)
    }

    fun saveHeroAdjust() {
        val name = heroAdjustName
        if (name != null) {
            bannerService.setOffsetX(name, _heroBannerOffsetX.value)
            bannerService.setOffsetY(name, _heroBannerOffsetY.value)
        }
        heroAdjustName = null
        _heroAdjustMode.value = false
    }

    fun cancelHeroAdjust() {
        _heroBannerOffsetX.value = heroAdjustPrevX
        _heroBannerOffsetY.value = heroAdjustPrevY
        heroAdjustName = null
        _heroAdjustMode.value = false
    }

    init {
        viewModelScope.launch {
            _seasonLayouts.value = runCatching { seasonsCache.load() }.getOrDefault(emptyMap())
        }
        // Zmiana źródła w ustawieniach → przeładuj grafiki (hero + Kontynuuj)
        viewModelScope.launch {
            continueSource.collect {
                continueRequested.clear()
                _continueBanners.value = emptyMap()
            }
        }
        viewModelScope.launch {
            heroSource.collect { src ->
                val name = heroInfoName ?: return@collect
                if (heroBannerSourceUsed == src) return@collect
                heroBannerSourceUsed = src
                _heroBannerReady.value = false
                _heroBanner.value = bannerService.heroBanner(name, src)
                _heroBannerReady.value = true
            }
        }
    }

    fun loadHeroInfo(seriesName: String) {
        val src = heroSource.value
        if (heroInfoName == seriesName && heroBannerSourceUsed == src) return
        heroInfoName = seriesName
        _heroName.value = seriesName
        heroBannerSourceUsed = src
        _heroBanner.value = null
        _heroBannerReady.value = false
        _heroBannerOffsetX.value = bannerService.offsetX(seriesName)
        _heroBannerOffsetY.value = bannerService.offsetY(seriesName)
        viewModelScope.launch {
            launch {
                _heroBanner.value = bannerService.heroBanner(seriesName, src)
                _heroBannerReady.value = true
            }
            runCatching { malLinker.ensure(seriesName) }
        }
    }

    suspend fun getBookmarkedNames(): List<String> = bookmarkStore.getBookmarkedNames()

    fun loadSeries() {
        viewModelScope.launch {
            _seriesScreenState.update { it.copy(isLoading = true, error = null) }
            val downloaded = downloadService.listDownloads()
            _downloadedSeries.value = downloaded.keys.toSet()

            // Offline mode: never touch the server — show downloads only.
            if (settingsStore.offlineMode.first()) {
                val list = downloaded.entries.sortedBy { it.key }
                    .map { (name, eps) -> AnimeSeriesInfo(name, eps.size) }
                _seriesScreenState.update {
                    it.copy(
                        series    = list,
                        isLoading = false,
                        error     = if (list.isEmpty()) "Tryb offline — brak pobranych odcinków." else null
                    )
                }
                fetchSeriesImages(list)
                return@launch
            }

            try {
                val url        = serverUrl.value
                val authHdr    = settingsStore.authHeader.first()
                val serverList = apiService.fetchSeries(url, authHdr)
                    .filter { it.name.lowercase() != "x" }
                val serverNames = serverList.map { it.name }.toSet()
                val localOnly   = downloaded.entries
                    .filter { it.key !in serverNames }
                    .map { (name, eps) -> AnimeSeriesInfo(name, eps.size) }
                val merged  = serverList + localOnly
                val ordered = applyCustomOrder(merged, orderStore.getOrder())
                _seriesScreenState.update { it.copy(series = ordered, isLoading = false) }
                fetchSeriesImages(ordered)
                autoLinkMal(ordered)
                // Server reachable & list authoritative — drop thumbs/posters for
                // series deleted on the server. NEVER do this in the catch/offline
                // branch, or a dropped connection would wipe everything.
                val keep = merged.map { it.name }.toSet()
                thumbnailRepository.cleanup(keep)
                imageStore.cleanup(keep)
                // Thumbnails no longer auto-download. On entry, check for missing ones
                // and prompt the user (Tak/Nie); manual fetch also in Settings.
                thumbnailRepository.checkMissingThumbs()
            } catch (e: Exception) {
                val currentSeries = _seriesScreenState.value.series
                when {
                    currentSeries.isNotEmpty() -> {
                        // already have server content — don't replace on transient failure
                        _seriesScreenState.update { it.copy(isLoading = false) }
                    }
                    downloaded.isNotEmpty() -> {
                        val list = downloaded.entries.sortedBy { it.key }
                            .map { (name, eps) -> AnimeSeriesInfo(name, eps.size) }
                        _seriesScreenState.update { it.copy(series = list, isLoading = false, error = null) }
                        fetchSeriesImages(list)
                    }
                    else -> {
                        _seriesScreenState.update {
                            it.copy(isLoading = false, error = "No server connection and no downloads.")
                        }
                    }
                }
            }
        }
    }

    /** Cały zbiór wiąże się z MAL w tle — po kolei, w tempie, na które pozwala Tenrai. */
    private fun autoLinkMal(seriesList: List<AnimeSeriesInfo>) {
        autoLinkJob?.cancel()
        autoLinkJob = viewModelScope.launch {
            runCatching { malLinker.linkAll(seriesList.map { it.name }) }
        }
    }

    private fun applyCustomOrder(
        series: List<AnimeSeriesInfo>,
        savedOrder: List<String>
    ): List<AnimeSeriesInfo> {
        if (savedOrder.isEmpty()) return series
        val map   = series.associateBy { it.name }
        val known = savedOrder.mapNotNull { map[it] }
        val new   = series.filter { it.name !in savedOrder }
        return known + new
    }

    fun moveSeriesByName(fromName: String, toName: String) {
        val current = _seriesScreenState.value.series.toMutableList()
        val fromIdx = current.indexOfFirst { it.name == fromName }
        val toIdx   = current.indexOfFirst { it.name == toName }
        if (fromIdx < 0 || toIdx < 0) return
        current.add(toIdx, current.removeAt(fromIdx))
        _seriesScreenState.update { it.copy(series = current) }
        viewModelScope.launch { orderStore.saveOrder(current.map { it.name }) }
    }

    fun retryMissingImages() {
        val series = _seriesScreenState.value.series
        if (series.isNotEmpty()) fetchSeriesImages(series)
    }

    private fun fetchSeriesImages(seriesList: List<AnimeSeriesInfo>) {
        imageFetchJob?.cancel()
        imageFetchJob = viewModelScope.launch {
            _seriesImageUrls.value = seriesList.associate { it.name to imageStore.getLocalPath(it.name) }
            if (settingsStore.offlineMode.first()) return@launch   // no network fetch in offline mode
            val base    = serverUrl.value
            val authHdr = settingsStore.authHeader.first()
            val missing = seriesList.filter { imageStore.getLocalPath(it.name) == null }
            missing.forEachIndexed { i, series ->
                if (i > 0) delay(50L)
                launch {
                    val localPath = imageStore.downloadFromServer(series.name, base, authHdr)
                        ?: run {
                            // Plakat z MAL tej samej pozycji, z którą seria jest powiązana.
                            val url = runCatching { malLinker.ensure(series.name) }.getOrNull()
                                ?.imageUrl ?: return@launch
                            imageStore.downloadPoster(series.name, url)
                        } ?: return@launch
                    _seriesImageUrls.update { it + (series.name to localPath) }
                }
            }
        }
    }
}
