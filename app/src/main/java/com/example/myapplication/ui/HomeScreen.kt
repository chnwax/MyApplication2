@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.SeriesViewModel
import com.example.myapplication.ui.components.BannerPickerDialog

// ═════════════════════════════════════════════════════════════════════════════
//  TERAZ — ekran „wejdź i oglądaj"
//
//  Nie jest katalogiem. Ma jedno zadanie: doprowadzić do odtwarzania w jednym
//  dotknięciu. Kolejność: wznów → reszta zaczętych → ostatnio → wejście do zbioru.
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun HomeScreen(
    onSeriesClick:   (String) -> Unit,
    onSeriesPlay:    (String, Int) -> Unit,
    onSettingsClick: () -> Unit,
    onHistoryClick:  () -> Unit,
    onLibraryClick:  () -> Unit,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val state           by viewModel.seriesScreenState.collectAsStateWithLifecycle()
    val imageUrls       by viewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val progress        by viewModel.progress.collectAsStateWithLifecycle()
    val heroBanner      by viewModel.heroBanner.collectAsStateWithLifecycle()
    val heroInfo        by viewModel.heroInfo.collectAsStateWithLifecycle()
    val continueBanners by viewModel.continueBanners.collectAsStateWithLifecycle()
    val continueSource  by viewModel.continueSource.collectAsStateWithLifecycle()
    val history         by viewModel.history.collectAsStateWithLifecycle()
    val seasonLayouts   by viewModel.seasonLayouts.collectAsStateWithLifecycle()
    val bannerPickerFor by viewModel.bannerPickerFor.collectAsStateWithLifecycle()
    val bannerOptions   by viewModel.bannerOptions.collectAsStateWithLifecycle()
    val bannerLoading   by viewModel.bannerOptionsLoading.collectAsStateWithLifecycle()
    val offsetX         by viewModel.heroBannerOffsetX.collectAsStateWithLifecycle()
    val offsetY         by viewModel.heroBannerOffsetY.collectAsStateWithLifecycle()
    val adjustMode      by viewModel.heroAdjustMode.collectAsStateWithLifecycle()
    val pickerIsHero    by viewModel.bannerPickerIsHero.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.retryMissingImages() }

    // Ostatnio oglądana — chyba że już skończona; wtedy pierwsza zaczęta.
    // Skończona seria w bloku „wznów" proponowałaby odcinek, którego nie ma.
    val heroSeries = remember(state.series, progress.lastSeries, progress.series) {
        val last = state.series.find { it.name == progress.lastSeries }
        if (last != null && !seriesStat(last, progress.series[last.name]).finished) last
        else state.series.firstOrNull {
            val st = seriesStat(it, progress.series[it.name])
            st.started && !st.finished
        } ?: last ?: state.series.firstOrNull()
    }
    LaunchedEffect(heroSeries?.name) { heroSeries?.let { viewModel.loadHeroInfo(it.name) } }

    // Zaczęte i nieskończone serie — bez tej, która stoi w bloku „wznów".
    val inProgress = remember(state.series, progress.series, heroSeries) {
        state.series.filter { s ->
            if (s.name == heroSeries?.name) return@filter false
            val sp = progress.series[s.name] ?: return@filter false
            if (seriesStat(s, sp).finished) return@filter false
            val eps = realEpisodes(sp, s.episodeCount)
            val first = eps["0"]
            val qualifies = (first?.time ?: 0.0) >= 300.0 || first?.watched == true
            if (!qualifies) return@filter false
            val lastDone = eps[sp.lastEp.toString()]?.watched == true
            eps.values.any { it.time > 0.0 && !it.watched } || !lastDone
        }
    }

    // Z półki — nietknięte serie, losowane raz na dzień (stała kolejność przez
    // cały dzień, więc odświeżenie ekranu nie tasuje rzędu pod palcem).
    val shelf = remember(state.series, progress.series, heroSeries) {
        val day = java.time.LocalDate.now().toEpochDay()
        state.series
            .filter { it.name != heroSeries?.name && !seriesStat(it, progress.series[it.name]).started }
            .shuffled(kotlin.random.Random(day))
            .take(8)
    }

    // Ostatnio oglądane — z lokalnego dziennika, tylko serie nadal w bibliotece.
    val recent = remember(history, state.series) {
        val known = state.series.associateBy { it.name }
        history.asSequence()
            .filter { it.series in known }
            .distinctBy { it.series }
            .take(4)
            .toList()
    }

    val bottomInset = navBarInset()
    val heroArt = heroSeries?.let { heroBanner ?: imageUrls[it.name] }

    Box(Modifier.fillMaxSize().background(ColorBackground)) {
        LazyColumn(
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset + K.s6)
        ) {
            // ── 01 · WZNÓW ────────────────────────────────────────────────────
            item(key = "resume") {
                if (heroSeries != null) {
                    ResumeBlock(
                        series       = heroSeries,
                        artPath      = heroArt,
                        offsetX      = offsetX,
                        offsetY      = offsetY,
                        adjustMode   = adjustMode,
                        year         = heroInfo?.year,
                        score        = heroInfo?.score,
                        nextEp       = nextEpisodeIndex(progress.series[heroSeries.name]),
                        seasonName   = seasonOfEpisode(
                            seasonLayouts[heroSeries.name].orEmpty(),
                            nextEpisodeIndex(progress.series[heroSeries.name])
                        ),
                        progressPct  = progress.series[heroSeries.name]
                            ?.episodes?.get(nextEpisodeIndex(progress.series[heroSeries.name]).toString())
                            ?.percentWatched ?: 0f,
                        remainingMin = remainingMinutes(
                            progress.series[heroSeries.name]
                                ?.episodes?.get(nextEpisodeIndex(progress.series[heroSeries.name]).toString())
                        ),
                        onPlay       = { idx -> onSeriesPlay(heroSeries.name, idx) },
                        onEpisodes   = { onSeriesClick(heroSeries.name) },
                        onPickArt    = { viewModel.openBannerPicker(heroSeries.name) },
                        onAdjust     = viewModel::updateHeroAdjust,
                        onAdjustSave = viewModel::saveHeroAdjust,
                        onAdjustCancel = viewModel::cancelHeroAdjust,
                        onSettings   = onSettingsClick
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(360.dp)) { Skeleton(Modifier.fillMaxSize()) }
                }
            }

            // ── 02 · W TOKU ───────────────────────────────────────────────────
            if (inProgress.isNotEmpty()) {
                item(key = "inprogress_head") {
                    Column {
                        Spacer(Modifier.height(K.section))
                        SectionLabel(
                            text     = "W toku",
                            trailing = inProgress.size.toString(),
                            modifier = Modifier.padding(horizontal = K.gutter)
                        )
                        Spacer(Modifier.height(K.s4))
                    }
                }
                item(key = "inprogress_row") {
                    LazyRow(
                        contentPadding        = PaddingValues(horizontal = K.gutter),
                        horizontalArrangement = Arrangement.spacedBy(K.s3)
                    ) {
                        items(inProgress, key = { it.name }) { series ->
                            LaunchedEffect(series.name, continueSource) {
                                viewModel.requestContinueBanner(series.name)
                            }
                            val sp  = progress.series[series.name]
                            val idx = nextEpisodeIndex(sp)
                            val ep  = sp?.episodes?.get(idx.toString())
                            ContinueCard(
                                title        = series.name,
                                artPath      = continueBanners[series.name] ?: imageUrls[series.name],
                                epNumber     = idx + 1,
                                seasonName   = seasonOfEpisode(seasonLayouts[series.name].orEmpty(), idx),
                                progress     = ep?.percentWatched ?: 0f,
                                remainingMin = remainingMinutes(ep),
                                onClick      = { onSeriesPlay(series.name, idx) },
                                onLongClick  = { viewModel.openContinuePicker(series.name) }
                            )
                        }
                    }
                }
            }

            // ── 03 · OSTATNIO ─────────────────────────────────────────────────
            if (recent.isNotEmpty()) {
                item(key = "recent_head") {
                    Column {
                        Spacer(Modifier.height(K.section))
                        SectionLabel(
                            text            = "Ostatnio",
                            trailing        = "Historia",
                            onTrailingClick = onHistoryClick,
                            modifier        = Modifier.padding(horizontal = K.gutter)
                        )
                        Spacer(Modifier.height(K.s3))
                        Hairline()
                    }
                }
                items(recent, key = { "recent_${it.series}_${it.epIndex}" }) { entry ->
                    val sp = progress.series[entry.series]
                    val ep = sp?.episodes?.get(entry.epIndex.toString())
                    HistoryRow(
                        title      = entry.series,
                        posterPath = imageUrls[entry.series],
                        showPoster = true,
                        epNumber   = entry.epIndex + 1,
                        whenLabel  = relativeTimePl(entry.at),
                        progress   = ep?.percentWatched ?: 0f,
                        watched    = ep?.watched == true,
                        onClick    = { onSeriesPlay(entry.series, entry.epIndex) },
                        onLongClick = { onSeriesClick(entry.series) }
                    )
                }
            }

            // ── 04 · Z PÓŁKI ──────────────────────────────────────────────────
            if (shelf.isNotEmpty()) {
                item(key = "shelf_head") {
                    Column {
                        Spacer(Modifier.height(K.section))
                        SectionLabel(
                            text            = "Z półki",
                            trailing        = "Cały zbiór",
                            onTrailingClick = onLibraryClick,
                            modifier        = Modifier.padding(horizontal = K.gutter)
                        )
                        Spacer(Modifier.height(K.s4))
                    }
                }
                item(key = "shelf_row") {
                    LazyRow(
                        contentPadding        = PaddingValues(horizontal = K.gutter),
                        horizontalArrangement = Arrangement.spacedBy(K.s3)
                    ) {
                        items(shelf, key = { "shelf_${it.name}" }) { series ->
                            PosterTile(
                                series     = series,
                                posterPath = imageUrls[series.name],
                                stat       = seriesStat(series, progress.series[series.name]),
                                modifier   = Modifier.width(112.dp),
                                onClick    = { onSeriesClick(series.name) }
                            )
                        }
                    }
                }
            }

            // ── 05 · ZBIÓR ────────────────────────────────────────────────────
            item(key = "library_jump") {
                Column {
                    Spacer(Modifier.height(K.section))
                    Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .kClickable(onClick = onLibraryClick)
                            .padding(horizontal = K.gutter),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.GridView, null,
                            tint = ColorAccent, modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(K.s3))
                        Column(Modifier.weight(1f)) {
                            Text("ZBIÓR", style = T.label, color = ColorTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text  = "${state.series.size} ${plSeries(state.series.size)}",
                                style = T.meta,
                                color = ColorTextMuted
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward, null,
                            tint = ColorTextMuted, modifier = Modifier.size(18.dp)
                        )
                    }
                    Hairline()
                }
            }

            if (state.error != null && state.series.isEmpty()) {
                item(key = "error") {
                    EmptyState(
                        label = "Brak połączenia",
                        hint  = state.error,
                        action = { KButton("Ustawienia", filled = false, onClick = onSettingsClick) }
                    )
                }
            }
        }

        if (state.isLoading) {
            ProgressRail(
                progress   = 0.25f,
                modifier   = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                height     = 2.dp,
                trackColor = ColorHairline
            )
        }
    }

    bannerPickerFor?.let { name ->
        BannerPickerDialog(
            animeName  = name,
            options    = bannerOptions,
            loading    = bannerLoading,
            adjustable = pickerIsHero,
            onPick     = { url, off -> viewModel.chooseBanner(name, url, off) },
            onDismiss  = { viewModel.closeBannerPicker() }
        )
    }
}

// ── Blok „wznów" ──────────────────────────────────────────────────────────────

/**
 * Pierwszy ekran aplikacji. Kadr wsiąka w papier, tytuł leży na krawędzi obrazu,
 * a jedyna akcja główna („ODTWÓRZ") jest tuż nad paskiem nawigacji — w zasięgu
 * kciuka. Bez okładki-plakatu, bez karuzeli, bez przycisków przy górnej krawędzi.
 */
@Composable
private fun ResumeBlock(
    series: AnimeSeriesInfo,
    artPath: String?,
    offsetX: Float,
    offsetY: Float,
    adjustMode: Boolean,
    year: Int?,
    score: Double?,
    nextEp: Int,
    seasonName: String?,
    progressPct: Float,
    remainingMin: Int,
    onPlay: (Int) -> Unit,
    onEpisodes: () -> Unit,
    onPickArt: () -> Unit,
    onAdjust: (Float, Float) -> Unit,
    onAdjustSave: () -> Unit,
    onAdjustCancel: () -> Unit,
    onSettings: () -> Unit
) {
    val screenH = LocalConfiguration.current.screenHeightDp
    val artH    = (screenH * 0.62f).dp.coerceIn(340.dp, 560.dp)
    val statusH = statusBarInset()
    val density = LocalDensity.current

    // Gest kadrowania żyje w pointerInput(Unit), więc jego ciało nigdy się nie
    // restartuje i zamraża wartości z pierwszej kompozycji. Każde zdarzenie
    // liczyłoby wtedy od tego samego punktu wyjścia, a drag to delta jednej
    // klatki — kadr drgałby wokół startu zamiast jechać za palcem. Te uchwyty
    // czyta się dopiero w chwili wywołania, więc zawsze dają bieżący stan.
    val liveOffsetX by rememberUpdatedState(offsetX)
    val liveOffsetY by rememberUpdatedState(offsetY)
    val liveAdjust  by rememberUpdatedState(onAdjust)

    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(artH)) {
            Art(
                path               = artPath,
                contentDescription = series.name,
                border             = false,
                radius             = K.rSharp,
                alignment          = BiasAlignment(offsetX * 2f - 1f, offsetY * 2f - 1f),
                modifier           = Modifier
                    .fillMaxSize()
                    .fadeOutBottom(from = 0.4f)
                    .then(
                        if (adjustMode) Modifier.pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                liveAdjust(
                                    (liveOffsetX - drag.x / size.width).coerceIn(0f, 1f),
                                    (liveOffsetY - drag.y / size.height).coerceIn(0f, 1f)
                                )
                            }
                        } else Modifier.kClickable(
                            onLongClick = onPickArt,
                            onClick     = onEpisodes
                        )
                    )
            )
            // Góra: przyciemnienie pod pasek stanu + wejście do ustawień.
            InkWash(height = statusH + 64.dp, alignment = Alignment.TopCenter, color = ColorBackground, strength = 0.75f)
            // Dół: sam obraz gaśnie (fadeOutBottom), a cień pod tytułem schodzi
            // przy krawędzi do zera — kadr przechodzi w ekran bez kreski.
            TextScrim(height = artH * 0.6f)

            // Numer odcinka do wznowienia — sam kontur, czytelny z daleka,
            // a nie zasłania kadru. Stoi u góry, więc nie zderza się z tytułem.
            if (!adjustMode) {
                Text(
                    text     = "%02d".format(nextEp + 1),
                    style    = T.display.copy(
                        fontSize      = 112.sp,
                        lineHeight    = 112.sp,
                        letterSpacing = (-5).sp,
                        fontWeight    = FontWeight(200),
                        drawStyle     = Stroke(width = with(density) { 1.4.dp.toPx() })
                    ),
                    color    = ColorTextPrimary.copy(alpha = 0.62f),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = statusH + 52.dp, end = K.gutter)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = statusH + K.s1, end = K.s2)
            ) {
                KIconButton(
                    icon               = Icons.Outlined.Tune,
                    contentDescription = "Ustawienia",
                    tint               = ColorTextPrimary,
                    onClick            = onSettings
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = K.gutter)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("WZNÓW", style = T.label, color = ColorAccent)
                    Spacer(Modifier.width(K.s2))
                    Text("·", style = T.label, color = ColorTextMuted)
                    Spacer(Modifier.width(K.s2))
                    if (seasonName != null) {
                        Text(
                            text     = seasonName.uppercase(),
                            style    = T.label,
                            color    = ColorTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(K.s2))
                        Text("·", style = T.label, color = ColorTextMuted)
                        Spacer(Modifier.width(K.s2))
                    }
                    Text("ODC ${"%02d".format(nextEp + 1)}", style = T.label, color = ColorTextPrimary)
                    if (year != null) {
                        Spacer(Modifier.width(K.s2))
                        Text("·", style = T.label, color = ColorTextMuted)
                        Spacer(Modifier.width(K.s2))
                        Text("$year", style = T.label, color = ColorTextMuted)
                    }
                    if (score != null) {
                        Spacer(Modifier.width(K.s2))
                        Text("·", style = T.label, color = ColorTextMuted)
                        Spacer(Modifier.width(K.s2))
                        Text("%.1f".format(score), style = T.label, color = ColorStarGold)
                    }
                }
                Spacer(Modifier.height(K.s3))
                AutoFitText(
                    text     = series.name,
                    style    = T.display.copy(
                        fontSize = 44.sp, lineHeight = 45.sp, letterSpacing = (-1.9).sp,
                        shadow = TitleShadow
                    ),
                    color    = ColorTextPrimary,
                    maxLines = 3
                )
            }
        }

        Spacer(Modifier.height(K.s4))

        if (adjustMode) {
            // Tryb kadrowania grafiki — przeciągnij obraz, potem zapisz.
            Column(Modifier.padding(horizontal = K.gutter)) {
                Text("PRZECIĄGNIJ, ABY USTAWIĆ KADR", style = T.meta, color = ColorTextMuted)
                Spacer(Modifier.height(K.s3))
                Row(horizontalArrangement = Arrangement.spacedBy(K.s2)) {
                    KButton("Anuluj", filled = false, modifier = Modifier.weight(1f), onClick = onAdjustCancel)
                    KButton("Zapisz", modifier = Modifier.weight(1f), onClick = onAdjustSave)
                }
            }
        } else {
            Column(Modifier.padding(horizontal = K.gutter)) {
                ProgressRail(progressPct, Modifier.fillMaxWidth(), height = 2.dp)
                Spacer(Modifier.height(K.s2))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text  = if (remainingMin > 0) "$remainingMin MIN DO KOŃCA"
                                else if (progressPct > 0f) "ROZPOCZĘTY" else "NOWY ODCINEK",
                        style = T.meta,
                        color = ColorTextMuted
                    )
                    Spacer(Modifier.weight(1f))
                    Text("${(progressPct * 100).toInt()}%", style = T.meta, color = ColorTextMuted)
                }
                Spacer(Modifier.height(K.s4))
                Row(horizontalArrangement = Arrangement.spacedBy(K.s2)) {
                    KButton(
                        label    = "Odtwórz",
                        icon     = Icons.Filled.PlayArrow,
                        modifier = Modifier.weight(1f),
                        height   = 54.dp,
                        onClick  = { onPlay(nextEp) }
                    )
                    KButton(
                        label    = "Odcinki",
                        icon     = Icons.Outlined.FormatListNumbered,
                        filled   = false,
                        height   = 54.dp,
                        onClick  = onEpisodes
                    )
                }
            }
        }
    }
}
