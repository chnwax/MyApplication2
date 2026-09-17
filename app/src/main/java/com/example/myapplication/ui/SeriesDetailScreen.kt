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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

    var bookmarked  by remember(seriesName) { mutableStateOf(viewModel.isBookmarked(seriesName)) }
    var infoSheet   by remember { mutableStateOf(false) }
    var moreSheet   by remember { mutableStateOf(false) }
    var seasonSheet by remember { mutableStateOf(false) }
    var linkSheet   by remember { mutableStateOf(false) }

    val haptics   = rememberHaptics()
    val scope     = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val info = remember(seriesName, bookmarked) {
        if (bookmarked) viewModel.getBookmarkInfo(seriesName) else null
    }

    val sp        = progress.series[seriesName]
    val nextEp    = remember(sp) { nextEpisodeIndex(sp) }
    val nextEpPct = sp?.episodes?.get(nextEp.toString())?.percentWatched ?: 0f
    val started   = sp?.episodes?.isNotEmpty() == true

    LaunchedEffect(seriesName) { viewModel.loadEpisodes(seriesName) }

    val screenH = LocalConfiguration.current.screenHeightDp
    val artH    = (screenH * 0.38f).dp.coerceIn(240.dp, 340.dp)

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
                            .kClickable(onClick = { infoSheet = true })
                    )
                    InkWash(height = statusBarInset() + 72.dp, alignment = Alignment.TopCenter, strength = 0.8f)
                    // Kadr zjeżdża w dół, więc cień skraca się o tyle samo — górna
                    // krawędź trzyma się obrazu, dolna zostaje przy dole kadru,
                    // żeby przejście w tło listy nie pękło ostrą krechą.
                    InkWash(height = artH * 0.7f - heroShift * collapse, strength = 1f)

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = K.gutter)
                            .graphicsLayer { alpha = 1f - collapse }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${state.episodes.size.coerceAtLeast(0)} ODC",
                                style = T.label, color = ColorAccent
                            )
                            info?.score?.let {
                                Spacer(Modifier.width(K.s2)); Text("·", style = T.label, color = ColorTextMuted)
                                Spacer(Modifier.width(K.s2))
                                Text("%.2f".format(it), style = T.label, color = ColorStarGold)
                            }
                            info?.year?.let {
                                Spacer(Modifier.width(K.s2)); Text("·", style = T.label, color = ColorTextMuted)
                                Spacer(Modifier.width(K.s2))
                                Text("$it", style = T.label, color = ColorTextMuted)
                            }
                            info?.status?.let {
                                Spacer(Modifier.width(K.s2)); Text("·", style = T.label, color = ColorTextMuted)
                                Spacer(Modifier.width(K.s2))
                                Text(it.uppercase(), style = T.label, color = ColorTextMuted, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(K.s3))
                        Text(
                            text     = seriesName,
                            style    = if (seriesName.length > 28) T.displaySmall else T.display,
                            color    = ColorTextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarInset() + K.s1, start = K.s2, end = K.s2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz", onClick = onBack)
            Spacer(Modifier.weight(1f))
            // Tytuł pojawia się dopiero, gdy nagłówek się zwinie.
            if (collapse > 0.6f) {
                Text(
                    text     = seriesName,
                    style    = T.label,
                    color    = ColorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(6f, fill = false).padding(horizontal = K.s2)
                )
                Spacer(Modifier.weight(1f))
            }
            KIconButton(
                icon               = if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                contentDescription = if (bookmarked) "Usuń z listy" else "Dodaj do listy",
                tint               = if (bookmarked) ColorAccent else ColorTextPrimary,
                onClick            = {
                    haptics.tick()
                    if (bookmarked) { viewModel.removeBookmark(seriesName); bookmarked = false }
                    else { viewModel.searchJikanForSeries(seriesName); linkSheet = true }
                }
            )
            KIconButton(Icons.Filled.MoreHoriz, "Więcej", onClick = { moreSheet = true })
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
                val synopsis = info?.synopsis?.takeIf { it.isNotBlank() }
                if (synopsis != null) {
                    Text(synopsis, style = T.body, color = ColorTextMuted)
                } else {
                    Text(
                        "Brak opisu. Powiąż serię z MyAnimeList, żeby pobrać dane.",
                        style = T.body, color = ColorTextMuted
                    )
                    Spacer(Modifier.height(K.s4))
                    KButton("Powiąż z MAL", filled = false) {
                        infoSheet = false
                        viewModel.searchJikanForSeries(seriesName)
                        linkSheet = true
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
                SheetOption(label = "Powiąż z MyAnimeList", selected = false) {
                    moreSheet = false
                    viewModel.searchJikanForSeries(seriesName)
                    linkSheet = true
                }
                if (bookmarked) {
                    SheetOption(label = "Usuń z listy", selected = false) {
                        moreSheet = false
                        viewModel.removeBookmark(seriesName)
                        bookmarked = false
                    }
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
            seriesName = seriesName,
            linkState  = jikanLinkState,
            onSearch   = { viewModel.searchJikanForSeries(it) },
            onSelect   = { picked ->
                viewModel.linkAndBookmark(seriesName, picked)
                bookmarked = true
                linkSheet = false
                viewModel.resetJikanLinkState()
            },
            onPlain    = {
                // Zakładka bez danych z MAL — sama seria trafia na listę.
                viewModel.linkAndBookmark(
                    seriesName,
                    JikanAnimeInfo(0, seriesName, null, null, null, emptyList(), null, null, null)
                )
                bookmarked = true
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
    seriesName: String,
    linkState: JikanLinkState,
    onSearch: (String) -> Unit,
    onSelect: (JikanAnimeInfo) -> Unit,
    onPlain: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf(seriesName) }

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
                        "Dodaj bez MAL", filled = false,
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
                        "Dodaj bez MAL", filled = false,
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
