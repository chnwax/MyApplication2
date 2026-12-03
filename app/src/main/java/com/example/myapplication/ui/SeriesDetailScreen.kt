@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.example.myapplication.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.DownloadState
import com.example.myapplication.EpisodesViewModel
import com.example.myapplication.JikanAnimeInfo
import com.example.myapplication.JikanLinkState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ═════════════════════════════════════════════════════════════════════════════
//  SERIA — kadr, sezony, odcinki
//
//  Nagłówek zajmuje mniej niż połowę ekranu i zwija się przy przewijaniu.
//  Opis nie blokuje drogi do odcinków — siedzi w arkuszu pod dotknięciem kadru.
//  Akcja główna („KONTYNUUJ") jest przyklejona do dołu, więc nigdy nie ucieka
//  ze strefy kciuka, choćby lista miała 300 pozycji.
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun SeriesDetailScreen(
    seriesName: String,
    onBack: () -> Unit,
    onEpisodeClick: (Int) -> Unit,
    viewModel: EpisodesViewModel = hiltViewModel()
) {
    val state          by viewModel.episodesScreenState.collectAsStateWithLifecycle()
    val jikanLinkState by viewModel.jikanLinkState.collectAsStateWithLifecycle()
    val progress       by viewModel.progress.collectAsStateWithLifecycle()
    val localThumbs    by viewModel.localThumbs.collectAsStateWithLifecycle()
    val posterPath     by viewModel.posterPath.collectAsStateWithLifecycle()
    val banner         by viewModel.banner.collectAsStateWithLifecycle()
    val info           by viewModel.malInfo.collectAsStateWithLifecycle()
    val malMatching    by viewModel.malMatching.collectAsStateWithLifecycle()
    val bookmarked     by viewModel.bookmarked.collectAsStateWithLifecycle()

    var infoSheet   by remember { mutableStateOf(false) }
    var moreSheet   by remember { mutableStateOf(false) }
    var seasonSheet by remember { mutableStateOf(false) }
    var linkSheet   by remember { mutableStateOf(false) }

    val haptics   = rememberHaptics()
    val scope     = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val uriHandler = LocalUriHandler.current

    fun openLinkSheet() {
        viewModel.searchJikanForSeries(seriesName)
        linkSheet = true
    }

    val sp        = progress.series[seriesName]
    val nextEp    = remember(sp) { nextEpisodeIndex(sp) }
    val nextEpPct = sp?.episodes?.get(nextEp.toString())?.percentWatched ?: 0f
    val started   = sp?.episodes?.isNotEmpty() == true

    LaunchedEffect(seriesName) { viewModel.loadEpisodes(seriesName) }

    val screenH = LocalConfiguration.current.screenHeightDp
    val artH    = (screenH * 0.48f).dp.coerceIn(300.dp, 430.dp)

    // O tyle kadr zostaje w tyle za listą. W dp, nie w pikselach — inaczej ten
    // sam dystans znaczyłby co innego na każdej gęstości ekranu.
    val heroShift = 30.dp

    // Nagłówek zwija się: obraz odjeżdża wolniej niż lista i gaśnie.
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 600f).coerceIn(0f, 1f)
        }
    }

    val manySeasons = state.seasons.size > 5
    val hasSeasons  = state.seasons.size > 1

    // Pozycja pierwszego odcinka na liście — potrzebna do skoku „do bieżącego".
    // Elementy przed listą: kadr, postęp, [sezony], nagłówek „Odcinki".
    val epStart = 3 + (if (hasSeasons) 1 else 0)

    val currentEpPos = remember(state.episodes, nextEp) {
        state.episodes.indexOfFirst { it.index == nextEp }
    }

    // Auto-skok do bieżącego odcinka, ale tylko gdy jest daleko — inaczej
    // wejście na ekran „zjadałoby" nagłówek bez powodu.
    var autoScrolledFor by remember { mutableStateOf("") }
    LaunchedEffect(seriesName, state.selectedSeason, currentEpPos, state.episodes.size) {
        val token = "$seriesName/${state.selectedSeason}"
        if (autoScrolledFor == token || currentEpPos < 7 || state.episodes.isEmpty()) return@LaunchedEffect
        autoScrolledFor = token
        delay(80)
        listState.scrollToItem(epStart + currentEpPos)
    }

    Box(Modifier.fillMaxSize().background(ColorBackground)) {
        // Barwa banera rozlewa się pod listę odcinków.
        AmbientGlow(path = banner ?: posterPath)

        LazyColumn(
            state          = listState,
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = K.actionBar + systemNavInset() + K.s6)
        ) {
            // ── Kadr + tytuł ──────────────────────────────────────────────────
            item(key = "hero") {
                // Kadr jedzie na parallaksie, a Box domyślnie nie tnie dzieci —
                // bez tego obraz wylewa się pod spód, poza zasięg gradientu, i
                // pod nim widać goły, jasny pas urwany ostrą krechą.
                Box(Modifier.fillMaxWidth().height(artH).clipToBounds()) {
                    Art(
                        path               = banner ?: posterPath,
                        contentDescription = seriesName,
                        contentScale       = ContentScale.Crop,
                        border             = false,
                        radius             = K.rSharp,
                        modifier           = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = heroShift.toPx() * collapse
                                alpha        = 1f - collapse * 0.75f
                            }
                            .fadeOutBottom(from = 0.4f)
                            .kClickable(onClick = { infoSheet = true })
                    )
                    InkWash(height = statusBarInset() + 72.dp, alignment = Alignment.TopCenter, strength = 0.8f)
                    // Kadr zjeżdża w dół, więc cień skraca się o tyle samo — górna
                    // krawędź trzyma się obrazu, dolna zostaje przy dole kadru,
                    // żeby przejście w tło listy nie pękło ostrą krechą.
                    // Obraz sam gaśnie w przezroczystość (pod spodem jest poświata),
                    // a cień pod tytułem przy krawędzi schodzi do zera — bez kreski
                    // między kadrem a listą.
                    TextScrim(height = artH * 0.7f - heroShift * collapse)

                    // Plakat jak okładka płyty położona na banerze, obok niego
                    // metadane i tytuł. Slot tytułu ma stałą wysokość — długa nazwa
                    // zmniejsza krój, zamiast rozpychać nagłówek.
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = K.gutter)
                            .graphicsLayer { alpha = 1f - collapse },
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Art(
                            path               = posterPath ?: banner,
                            contentDescription = null,
                            modifier           = Modifier
                                .width(98.dp)
                                .aspectRatio(2f / 3f)
                                .kClickable(onClick = { infoSheet = true })
                        )
                        Spacer(Modifier.width(K.s4))
                        Column(Modifier.weight(1f)) {
                            val meta = buildList {
                                add("${state.episodes.size.coerceAtLeast(0)} ODC" to ColorAccent)
                                info?.score?.let { add("%.2f".format(it) to ColorStarGold) }
                                info?.year?.let { add("$it" to ColorTextMuted) }
                                info?.status?.let { add(it.uppercase() to ColorTextMuted) }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(K.s2),
                                verticalArrangement   = Arrangement.spacedBy(2.dp)
                            ) {
                                // Kropka jedzie razem ze swoją pozycją — przy zawinięciu
                                // nie zostaje sama na końcu linii.
                                meta.forEachIndexed { i, (text, color) ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (i > 0) {
                                            Text("·", style = T.label, color = ColorTextMuted)
                                            Spacer(Modifier.width(K.s2))
                                        }
                                        Text(text, style = T.label, color = color, maxLines = 1)
                                    }
                                }
                            }
                            Spacer(Modifier.height(K.s3))
                            AutoFitText(
                                text     = seriesName,
                                style    = T.display.copy(
                                    fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-1.4).sp,
                                    shadow = TitleShadow
                                ),
                                color    = ColorTextPrimary,
                                maxLines = 3
                            )
                        }
                    }
                }
            }

            // ── Postęp serii ──────────────────────────────────────────────────
            item(key = "progress") {
                val watchedCount = sp?.episodes?.count { it.value.watched } ?: 0
                val total        = state.episodes.size
                Column(Modifier.padding(horizontal = K.gutter).padding(top = K.s5)) {
                    ProgressRail(
                        progress = if (total > 0) watchedCount.toFloat() / total else 0f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(K.s2))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text  = if (total > 0) "$watchedCount / $total OBEJRZANE" else "BRAK DANYCH",
                            style = T.meta, color = ColorTextMuted
                        )
                        Spacer(Modifier.weight(1f))
                        if (state.isLoading) Text("ŁADOWANIE…", style = T.meta, color = ColorAccent)
                    }
                    Spacer(Modifier.height(K.s6))
                }
            }

            // ── Sezony ────────────────────────────────────────────────────────
            if (hasSeasons) {
                item(key = "seasons") {
                    Column {
                        if (manySeasons) {
                            // Dużo sezonów → jeden wiersz + arkusz wyboru.
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(K.touch)
                                    .kClickable { seasonSheet = true }
                                    .padding(horizontal = K.gutter),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("SEZON", style = T.label, color = ColorTextMuted)
                                Spacer(Modifier.width(K.s3))
                                Text(
                                    text  = (state.selectedSeason.ifEmpty { "Wszystkie" }).uppercase(),
                                    style = T.label, color = ColorAccent, maxLines = 1
                                )
                                Spacer(Modifier.weight(1f))
                                Text("${state.seasons.size}", style = T.meta, color = ColorTextMuted)
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = K.gutter),
                                horizontalArrangement = Arrangement.spacedBy(K.s2)
                            ) {
                                KChip("Wszystkie", state.selectedSeason.isEmpty()) {
                                    haptics.tick(); viewModel.selectSeason("")
                                }
                                state.seasons.forEach { season ->
                                    KChip(season, state.selectedSeason == season) {
                                        haptics.tick(); viewModel.selectSeason(season)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(K.s5))
                    }
                }
            }

            // ── Nagłówek listy odcinków ───────────────────────────────────────
            item(key = "ep_head") {
                Column {
                    SectionLabel(
                        text     = "Odcinki",
                        trailing = if (currentEpPos >= 0) "Do bieżącego" else null,
                        onTrailingClick = if (currentEpPos >= 0) ({
                            scope.launch { listState.animateScrollToItem(epStart + currentEpPos) }
                        }) else null,
                        modifier = Modifier.padding(horizontal = K.gutter)
                    )
                    Spacer(Modifier.height(K.s3))
                    Hairline()
                }
            }

            // ── Odcinki ───────────────────────────────────────────────────────
            when {
                state.error != null && state.episodes.isEmpty() -> item(key = "error") {
                    EmptyState(
                        label  = "Nie udało się wczytać",
                        hint   = state.error,
                        action = { KButton("Ponów", filled = false) { viewModel.loadEpisodes(seriesName) } }
                    )
                }

                state.isLoading && state.episodes.isEmpty() -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = ColorAccent, strokeWidth = 1.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                state.episodes.isEmpty() -> item(key = "empty") {
                    EmptyState(label = "Brak odcinków", hint = "Ta seria nie ma nic do odtworzenia.")
                }

                else -> itemsIndexed(state.episodes, key = { _, ep -> ep.index }) { _, episode ->
                    LaunchedEffect(episode.index) {
                        viewModel.requestThumb(episode.index, seriesName, episode.filename)
                    }
                    EpisodeRow(
                        episode    = episode,
                        thumbPath  = localThumbs[episode.index],
                        isCurrent  = episode.index == nextEp,
                        showSeason = state.selectedSeason.isEmpty(),
                        onClick    = { haptics.confirm(); onEpisodeClick(episode.index) },
                        onDownload = { viewModel.downloadEpisode(seriesName, episode) },
                        onPause    = { viewModel.pauseDownload(seriesName, episode) },
                        onResume   = { viewModel.downloadEpisode(seriesName, episode) },
                        onCancel   = { viewModel.cancelDownload(seriesName, episode) }
                    )
                }
            }
        }

        // ── Górna chroma: wstecz / zakładka / więcej ───────────────────────────
        // Box, nie Row: każdy element ma swoją kotwicę. W Row tytuł z wagą
        // „fill = false" nie oddawał niewykorzystanego miejsca i ikony z prawej
        // podjeżdżały do niego, zamiast stać przy krawędzi.
        val barShade = ((collapse - 0.4f) / 0.6f).coerceIn(0f, 1f)
        Column(Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // Po zwinięciu nagłówka pasek dostaje tło — tytuł nie może
                    // leżeć na przewijanej liście odcinków.
                    .background(ColorBackground.copy(alpha = 0.96f * barShade))
                    .padding(top = statusBarInset() + K.s1, start = K.s2, end = K.s2, bottom = K.s1)
            ) {
                KIconButton(
                    Icons.AutoMirrored.Filled.ArrowBack, "Wstecz",
                    modifier = Modifier.align(Alignment.CenterStart),
                    onClick  = onBack
                )
                // Tytuł pojawia się dopiero, gdy nagłówek się zwinie — wyśrodkowany
                // względem całego ekranu; poziomy margines rezerwuje miejsce na
                // dwie ikony po prawej (i tyle samo po lewej, żeby środek był środkiem).
                if (collapse > 0.6f) {
                    Text(
                        text      = seriesName,
                        style     = T.label,
                        color     = ColorTextPrimary,
                        maxLines  = 1,
                        overflow  = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier  = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = K.touch * 2 + K.s2)
                    )
                }
                Row(
                    modifier          = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KIconButton(
                        icon               = if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (bookmarked) "Usuń z listy" else "Dodaj do listy",
                        tint               = if (bookmarked) ColorAccent else ColorTextPrimary,
                        onClick            = { haptics.tick(); viewModel.toggleBookmark(seriesName) }
                    )
                    KIconButton(Icons.Filled.MoreHoriz, "Więcej", onClick = { moreSheet = true })
                }
            }
            if (barShade > 0.99f) Hairline()
        }

        // ── Przyklejona akcja główna ──────────────────────────────────────────
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(ColorBackground)
        ) {
            Hairline(color = ColorHairlineStrong)
            Box(Modifier.padding(horizontal = K.gutter, vertical = K.s2)) {
                KButton(
                    label    = if (started && nextEp > 0) "Kontynuuj" else "Odtwórz",
                    icon     = Icons.Filled.PlayArrow,
                    trailing = "ODC ${"%02d".format(nextEp + 1)}" +
                               (if (nextEpPct > 0.02f) "  ${(nextEpPct * 100).toInt()}%" else ""),
                    height   = 52.dp,
                    modifier = Modifier.fillMaxWidth(),
                    onClick  = { haptics.confirm(); onEpisodeClick(nextEp) }
                )
            }
            Spacer(Modifier.height(systemNavInset()))
        }
    }

    // ── Arkusz: opis ──────────────────────────────────────────────────────────
    if (infoSheet) {
        KSheet(onDismiss = { infoSheet = false }, label = seriesName) {
            Column(
                Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = K.gutter)
                    .padding(bottom = K.s10)
            ) {
                val linked   = info
                val synopsis = linked?.synopsis?.takeIf { it.isNotBlank() }
                when {
                    synopsis != null -> Text(synopsis, style = T.body, color = ColorTextMuted)
                    linked != null   -> Text("MyAnimeList nie ma opisu tej serii.", style = T.body, color = ColorTextMuted)
                    malMatching      -> Text("SZUKAM W MYANIMELIST…", style = T.meta, color = ColorAccent)
                    else -> {
                        Text(
                            "Nie udało się samo powiązać serii z MyAnimeList. Wybierz ją ręcznie.",
                            style = T.body, color = ColorTextMuted
                        )
                        Spacer(Modifier.height(K.s4))
                        KButton("Powiąż z MAL", filled = false) {
                            infoSheet = false
                            openLinkSheet()
                        }
                    }
                }
                val genres = info?.genres.orEmpty()
                if (genres.isNotEmpty()) {
                    Spacer(Modifier.height(K.s6))
                    SectionLabel("Gatunki")
                    Spacer(Modifier.height(K.s3))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(K.s2),
                        verticalArrangement   = Arrangement.spacedBy(K.s2)
                    ) {
                        genres.forEach { g -> KChip(g, selected = false) {} }
                    }
                }
                if (linked != null) {
                    Spacer(Modifier.height(K.s6))
                    SectionLabel(
                        "MyAnimeList",
                        trailing = if (viewModel.isManualMalLink(seriesName)) "Ręcznie" else "Automatycznie"
                    )
                    Spacer(Modifier.height(K.s3))
                    Text(
                        linked.titleEnglish ?: linked.title,
                        style = T.titleSmall, color = ColorTextPrimary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        buildList {
                            add("#${linked.malId}")
                            linked.episodes?.let { add("$it ODC") }
                            linked.year?.let { add("$it") }
                        }.joinToString("  ·  "),
                        style = T.meta, color = ColorTextMuted
                    )
                    Spacer(Modifier.height(K.s4))
                    Row(horizontalArrangement = Arrangement.spacedBy(K.s2)) {
                        KButton("Otwórz w MAL", filled = false) {
                            uriHandler.openUri("https://myanimelist.net/anime/${linked.malId}")
                        }
                        KButton("Zmień", filled = false) {
                            infoSheet = false
                            openLinkSheet()
                        }
                    }
                }
            }
        }
    }

    // ── Arkusz: więcej ────────────────────────────────────────────────────────
    if (moreSheet) {
        KSheet(onDismiss = { moreSheet = false }, label = "Seria") {
            Column(Modifier.padding(bottom = K.s8)) {
                SheetOption(label = "Opis i gatunki", selected = false) {
                    moreSheet = false; infoSheet = true
                }
                SheetOption(label = "Odśwież listę odcinków", selected = false) {
                    moreSheet = false; viewModel.loadEpisodes(seriesName)
                }
                SheetOption(label = "Pobierz wszystkie brakujące", selected = false) {
                    moreSheet = false
                    scope.launch {
                        state.episodes
                            .filter { !it.isDownloaded && it.downloadState !is DownloadState.Downloading }
                            .forEach { ep -> viewModel.downloadEpisode(seriesName, ep); delay(200) }
                    }
                }
                SheetOption(
                    label    = if (info != null) "Zmień powiązanie z MAL" else "Powiąż z MyAnimeList",
                    selected = false
                ) {
                    moreSheet = false
                    openLinkSheet()
                }
                SheetOption(label = if (bookmarked) "Usuń z listy" else "Dodaj do listy", selected = false) {
                    moreSheet = false
                    viewModel.toggleBookmark(seriesName)
                }
            }
        }
    }

    // ── Arkusz: sezony ────────────────────────────────────────────────────────
    if (seasonSheet) {
        KSheet(onDismiss = { seasonSheet = false }, label = "Sezon") {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(bottom = K.s8)) {
                SheetOption(label = "Wszystkie", selected = state.selectedSeason.isEmpty()) {
                    haptics.tick(); viewModel.selectSeason(""); seasonSheet = false
                }
                state.seasons.forEach { season ->
                    SheetOption(label = season, selected = state.selectedSeason == season) {
                        haptics.tick(); viewModel.selectSeason(season); seasonSheet = false
                    }
                }
            }
        }
    }

    // ── Arkusz: powiązanie z MAL ──────────────────────────────────────────────
    if (linkSheet) {
        MalLinkSheet(
            linkState  = jikanLinkState,
            onSearch   = { viewModel.searchJikanForSeries(it) },
            initialQuery = seriesName,
            onSelect   = { picked ->
                viewModel.linkManually(seriesName, picked)
                linkSheet = false
                viewModel.resetJikanLinkState()
            },
            onPlain    = {
                // Seria bez MAL — automat też jej już nie wiąże.
                viewModel.unlinkMal(seriesName)
                linkSheet = false
                viewModel.resetJikanLinkState()
            },
            onDismiss  = { linkSheet = false; viewModel.resetJikanLinkState() }
        )
    }
}

// ── Powiązanie z MyAnimeList ──────────────────────────────────────────────────

@Composable
private fun MalLinkSheet(
    initialQuery: String,
    linkState: JikanLinkState,
    onSearch: (String) -> Unit,
    onSelect: (JikanAnimeInfo) -> Unit,
    onPlain: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf(initialQuery) }

    KSheet(onDismiss = onDismiss, label = "MyAnimeList") {
        Column(Modifier.heightIn(max = 560.dp).padding(bottom = K.s8)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = K.gutter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("›", style = T.numBig, color = ColorAccent)
                Spacer(Modifier.width(K.s3))
                BasicTextField(
                    value         = query,
                    onValueChange = { query = it },
                    singleLine    = true,
                    textStyle     = T.titleSmall.copy(color = ColorTextPrimary),
                    cursorBrush   = SolidColor(ColorAccent),
                    modifier      = Modifier.weight(1f)
                )
                KIconButton(Icons.Filled.Search, "Szukaj", tint = ColorAccent) { onSearch(query) }
            }
            Box(Modifier.padding(horizontal = K.gutter).fillMaxWidth().height(1.dp).background(ColorHairlineStrong))
            Text(
                "MOŻNA WKLEIĆ ID Z MAL, NP. 21 = ONE PIECE",
                style    = T.meta,
                color    = ColorTextMuted,
                modifier = Modifier.padding(horizontal = K.gutter, vertical = K.s3)
            )

            when (linkState) {
                is JikanLinkState.Idle, is JikanLinkState.Searching ->
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = ColorAccent, strokeWidth = 1.5.dp, modifier = Modifier.size(20.dp)
                        )
                    }

                is JikanLinkState.Error -> Column {
                    Text(
                        linkState.message,
                        style = T.body, color = ColorError,
                        modifier = Modifier.padding(horizontal = K.gutter)
                    )
                    Spacer(Modifier.height(K.s4))
                    KButton(
                        "Bez powiązania z MAL", filled = false,
                        modifier = Modifier.padding(horizontal = K.gutter).fillMaxWidth(),
                        onClick = onPlain
                    )
                }

                is JikanLinkState.Results -> Column(
                    Modifier.verticalScroll(rememberScrollState())
                ) {
                    linkState.results.forEach { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .kClickable { onSelect(r) }
                                .padding(horizontal = K.gutter),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Art(
                                path               = r.imageUrl,
                                contentDescription = null,
                                modifier           = Modifier.width(36.dp).height(52.dp)
                            )
                            Spacer(Modifier.width(K.s3))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    r.titleEnglish ?: r.title,
                                    style = T.titleSmall, color = ColorTextPrimary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    buildList {
                                        r.score?.let { add("★ %.2f".format(it)) }
                                        r.episodes?.let { add("$it ODC") }
                                        r.status?.let { add(it.uppercase()) }
                                    }.joinToString("  ·  "),
                                    style = T.meta, color = ColorTextMuted,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Hairline(Modifier.padding(start = K.gutter))
                    }
                    Spacer(Modifier.height(K.s4))
                    KButton(
                        "Bez powiązania z MAL", filled = false,
                        modifier = Modifier.padding(horizontal = K.gutter).fillMaxWidth(),
                        onClick = onPlain
                    )
                }

                is JikanLinkState.Linked -> Text(
                    "POWIĄZANO",
                    style = T.label, color = ColorAccent,
                    modifier = Modifier.padding(K.gutter)
                )
            }
        }
    }
}
