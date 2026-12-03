@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.SeriesViewModel
import com.example.myapplication.TitleMatch
import com.example.myapplication.ui.components.BannerPickerDialog
import kotlinx.coroutines.launch

// ═════════════════════════════════════════════════════════════════════════════
//  ZBIÓR — biblioteka i wyszukiwarka w jednym
//
//  Domyślnie siatka kadrów; gęsty indeks (numer, tytuł, stan, mały kadr) jest
//  jednym dotknięciem dalej i wybór zostaje zapamiętany. Pole szukania leży
//  nad zbiorem i zawęża dokładnie to, co widać — pisze się bez przycisku,
//  a fraza trafia też w tytuły z MyAnimeList (angielski, japoński, synonimy).
//  Filtry i sortowanie mieszkają w arkuszu — nie zabierają miejsca na ekranie.
// ═════════════════════════════════════════════════════════════════════════════

private enum class LibSort(val label: String) {
    DEFAULT("Kolejność zbioru"),
    ALPHA("Alfabetycznie"),
    RECENT("Ostatnio oglądane"),
    PROGRESS("Postęp"),
    EPISODES("Liczba odcinków")
}

/** Klucze wyszukiwania jednej serii: nazwa folderu i wszystkie tytuły z MAL. */
private class SearchKeys(val name: String, val mal: List<String>)

@Composable
fun LibraryScreen(
    onSeriesClick:   (String) -> Unit,
    onSeriesPlay:    (String, Int) -> Unit,
    onSettingsClick: () -> Unit,
    active: Boolean = true,              // strona pagera stoi na wierzchu
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val state       by viewModel.seriesScreenState.collectAsStateWithLifecycle()
    val imageUrls   by viewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val progress    by viewModel.progress.collectAsStateWithLifecycle()
    val history     by viewModel.history.collectAsStateWithLifecycle()
    val downloaded  by viewModel.downloadedSeries.collectAsStateWithLifecycle()
    val malLinks    by viewModel.malLinks.collectAsStateWithLifecycle()
    val grid        by viewModel.libraryGrid.collectAsStateWithLifecycle()
    val pickerFor   by viewModel.bannerPickerFor.collectAsStateWithLifecycle()
    val pickerOpts  by viewModel.bannerOptions.collectAsStateWithLifecycle()
    val pickerBusy  by viewModel.bannerOptionsLoading.collectAsStateWithLifecycle()

    var query  by rememberSaveable { mutableStateOf("") }
    var sort   by rememberSaveable { mutableStateOf(LibSort.DEFAULT) }
    var status by rememberSaveable { mutableStateOf(WatchStatus.ALL) }
    var sheet  by remember { mutableStateOf(false) }

    val haptics      = rememberHaptics()
    val listState    = rememberLazyListState()
    val gridState    = rememberLazyGridState()
    val scope        = rememberCoroutineScope()
    val keyboard     = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val bottomInset  = navBarInset()

    val recentOrder = remember(history) {
        history.mapIndexed { i, e -> e.series to i }.toMap()
    }

    val searchKeys = remember(state.series, malLinks) {
        state.series.associate { s ->
            val mal = malLinks[s.name]?.let { listOfNotNull(it.title, it.titleEnglish) + it.altTitles }
            s.name to SearchKeys(TitleMatch.key(s.name), mal.orEmpty().map(TitleMatch::key))
        }
    }

    val q = remember(query) { TitleMatch.key(query) }
    val searching = query.isNotBlank()

    val items = remember(state.series, progress.series, sort, status, downloaded, recentOrder, q, searchKeys) {
        val stats = state.series.associateWith { seriesStat(it, progress.series[it.name]) }
        val filtered = state.series.filter { s ->
            val st = stats[s]!!
            when (status) {
                WatchStatus.ALL         -> true
                WatchStatus.IN_PROGRESS -> st.started && !st.finished
                WatchStatus.UNSEEN      -> !st.started
                WatchStatus.DONE        -> st.finished
                WatchStatus.DOWNLOADED  -> s.name in downloaded
            }
        }
        val sorted = when (sort) {
            LibSort.DEFAULT  -> filtered
            LibSort.ALPHA    -> filtered.sortedBy { it.name.lowercase() }
            LibSort.RECENT   -> filtered.sortedBy { recentOrder[it.name] ?: Int.MAX_VALUE }
            LibSort.PROGRESS -> filtered.sortedByDescending { stats[it]!!.fraction }
            LibSort.EPISODES -> filtered.sortedByDescending { it.episodeCount }
        }
        if (q.isEmpty()) sorted
        else sorted
            .mapNotNull { s -> searchRank(searchKeys[s.name], q)?.let { s to it } }
            // Stabilne: w obrębie jednej rangi zostaje wybrane sortowanie.
            .sortedBy { it.second }
            .map { it.first }
    }

    val counts = remember(state.series, progress.series, downloaded) {
        val stats = state.series.associateWith { seriesStat(it, progress.series[it.name]) }
        mapOf(
            WatchStatus.ALL         to state.series.size,
            WatchStatus.IN_PROGRESS to stats.count { it.value.started && !it.value.finished },
            WatchStatus.UNSEEN      to stats.count { !it.value.started },
            WatchStatus.DONE        to stats.count { it.value.finished },
            WatchStatus.DOWNLOADED  to state.series.count { it.name in downloaded }
        )
    }

    // Nowa fraza / filtr / sortowanie → na górę. Klucz jest zapisywany, więc
    // powrót ze szczegółów serii nie gubi miejsca, w którym stała lista.
    var appliedView by rememberSaveable { mutableStateOf("") }
    val viewKey = "$q|$status|$sort"
    LaunchedEffect(viewKey) {
        if (appliedView == viewKey) return@LaunchedEffect
        val first = appliedView.isEmpty()
        appliedView = viewKey
        if (!first) { if (grid) gridState.scrollToItem(0) else listState.scrollToItem(0) }
    }

    // Przewinięcie palcem chowa klawiaturę — wyniki mają cały ekran.
    val gridDragged by gridState.interactionSource.collectIsDraggedAsState()
    val listDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(gridDragged || listDragged) {
        if (gridDragged || listDragged) { keyboard?.hide(); focusManager.clearFocus() }
    }

    // Tylko gdy Zbiór naprawdę widać — skomponowany obok TERAZ nie może łapać Wstecz.
    BackHandler(enabled = active && searching) { query = ""; focusManager.clearFocus() }

    val showRail = sort == LibSort.ALPHA && !searching && items.size >= 24

    Column(
        Modifier
            .fillMaxSize()
            .background(ColorBackground)
            .imePadding()
    ) {
        Spacer(Modifier.height(statusBarInset() + K.s5))

        ScreenHeader(
            title   = "Zbiór",
            eyebrow = "Biblioteka",
            actions = {
                KIconButton(
                    icon               = if (grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                    contentDescription = if (grid) "Widok listy" else "Widok siatki",
                    tint               = ColorTextMuted,
                    onClick            = { viewModel.setLibraryGrid(!grid); haptics.tick() }
                )
                KIconButton(
                    icon               = Icons.Outlined.Tune,
                    contentDescription = "Ustawienia",
                    tint               = ColorTextMuted,
                    onClick            = onSettingsClick
                )
            }
        )

        Spacer(Modifier.height(K.s4))

        SearchLine(
            query    = query,
            onChange = { query = it },
            onDone   = { keyboard?.hide() }
        )

        // Pasek stanu widoku: co widać, jak posortowane, ile pozycji.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .kClickable { sheet = true }
                .padding(horizontal = K.gutter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.FilterList, null, tint = ColorAccent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(K.s2))
            Text(status.label.uppercase(), style = T.meta, color = ColorTextPrimary)
            Spacer(Modifier.width(K.s2))
            Text("·", style = T.meta, color = ColorTextMuted)
            Spacer(Modifier.width(K.s2))
            Text(sort.label.uppercase(), style = T.meta, color = ColorTextMuted, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(
                if (searching) "${items.size} ${plResults(items.size).uppercase()}" else "${items.size}",
                style = T.meta,
                color = if (searching) ColorAccent else ColorTextMuted
            )
        }
        Hairline()

        when {
            state.series.isEmpty() -> EmptyState(
                label = "Zbiór jest pusty",
                hint  = state.error ?: "Brak serii na serwerze."
            )

            items.isEmpty() && searching -> EmptyState(
                label  = "Brak trafień",
                hint   = "Nic nie pasuje do „${query.trim()}”.",
                action = if (status != WatchStatus.ALL) ({
                    KButton("Szukaj we wszystkich", filled = false) { status = WatchStatus.ALL }
                }) else null
            )

            items.isEmpty() -> EmptyState(
                label  = "Nic tu nie pasuje",
                hint   = "Zmień filtr, żeby zobaczyć więcej.",
                action = {
                    KButton("Pokaż wszystko", filled = false) { status = WatchStatus.ALL }
                }
            )

            else -> Box(Modifier.fillMaxSize()) {
                if (grid) {
                    LazyVerticalGrid(
                        state                 = gridState,
                        columns               = GridCells.Fixed(3),
                        modifier              = Modifier.fillMaxSize(),
                        contentPadding        = PaddingValues(
                            start  = K.gutter,
                            end    = if (showRail) RAIL_WIDTH + K.s1 else K.gutter,
                            top    = K.s4,
                            bottom = bottomInset + K.s6
                        ),
                        horizontalArrangement = Arrangement.spacedBy(K.s2),
                        verticalArrangement   = Arrangement.spacedBy(K.s5)
                    ) {
                        items(items, key = { it.name }) { series ->
                            PosterTile(
                                series      = series,
                                posterPath  = imageUrls[series.name],
                                stat        = seriesStat(series, progress.series[series.name]),
                                onClick     = { keyboard?.hide(); onSeriesClick(series.name) },
                                onLongClick = { haptics.long(); viewModel.openPosterPicker(series.name) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state          = listState,
                        modifier       = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomInset + K.s6)
                    ) {
                        itemsIndexed(items, key = { _, s -> s.name }) { index, series ->
                            SeriesIndexRow(
                                index       = index,
                                series      = series,
                                posterPath  = imageUrls[series.name],
                                stat        = seriesStat(series, progress.series[series.name]),
                                onClick     = { keyboard?.hide(); onSeriesClick(series.name) },
                                onLongClick = { haptics.long(); viewModel.openPosterPicker(series.name) },
                                onPlay      = {
                                    haptics.confirm()
                                    keyboard?.hide()
                                    onSeriesPlay(series.name, nextEpisodeIndex(progress.series[series.name]))
                                }
                            )
                        }
                    }
                }

                // Szyna liter — tylko przy sortowaniu alfabetycznym i długim zbiorze.
                if (showRail) {
                    AlphabetRail(
                        items    = items,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(bottom = bottomInset),
                        onJump   = { idx ->
                            haptics.tick()
                            scope.launch {
                                if (grid) gridState.scrollToItem(idx) else listState.scrollToItem(idx)
                            }
                        }
                    )
                }
            }
        }
    }

    if (sheet) {
        KSheet(onDismiss = { sheet = false }, label = "Widok zbioru") {
            Column(Modifier.padding(bottom = K.s8)) {
                Text(
                    "UKŁAD",
                    style    = T.label,
                    color    = ColorTextMuted,
                    modifier = Modifier.padding(horizontal = K.gutter, vertical = K.s2)
                )
                SheetOption(label = "Siatka", selected = grid) {
                    viewModel.setLibraryGrid(true); haptics.tick()
                }
                SheetOption(label = "Lista", selected = !grid) {
                    viewModel.setLibraryGrid(false); haptics.tick()
                }
                Spacer(Modifier.height(K.s5))
                Text(
                    "POKAŻ",
                    style    = T.label,
                    color    = ColorTextMuted,
                    modifier = Modifier.padding(horizontal = K.gutter, vertical = K.s2)
                )
                WatchStatus.entries.forEach { s ->
                    SheetOption(
                        label    = s.label,
                        trailing = counts[s]?.toString(),
                        selected = status == s
                    ) { status = s; haptics.tick() }
                }
                Spacer(Modifier.height(K.s5))
                Text(
                    "SORTOWANIE",
                    style    = T.label,
                    color    = ColorTextMuted,
                    modifier = Modifier.padding(horizontal = K.gutter, vertical = K.s2)
                )
                LibSort.entries.forEach { s ->
                    SheetOption(label = s.label, selected = sort == s) { sort = s; haptics.tick() }
                }
            }
        }
    }

    pickerFor?.let { name ->
        BannerPickerDialog(
            animeName  = name,
            options    = pickerOpts,
            loading    = pickerBusy,
            adjustable = false,
            onPick     = { url, off -> viewModel.chooseBanner(name, url, off) },
            onDismiss  = { viewModel.closeBannerPicker() }
        )
    }
}

private val RAIL_WIDTH = 26.dp

/**
 * 0 = nazwa zaczyna się od frazy, 1 = zawiera ją, 2 = trafienie tylko w tytułach
 * z MAL, null = brak trafienia. Porównanie po samych literach i cyfrach, więc
 * „one piece", „onepiece" i „One-Piece" znaczą to samo.
 */
private fun searchRank(keys: SearchKeys?, q: String): Int? {
    keys ?: return null
    return when {
        keys.name.startsWith(q)         -> 0
        q in keys.name                  -> 1
        keys.mal.any { q in it }        -> 2
        else                            -> null
    }
}

/** Pole szukania: linia z monospace'owym znakiem zachęty, nie karta ani pigułka. */
@Composable
private fun SearchLine(
    query: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier          = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = K.gutter),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("›", style = T.numBig, color = ColorAccent)
        Spacer(Modifier.width(K.s3))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("szukaj w zbiorze…", style = T.title, color = ColorTextMuted.copy(alpha = 0.7f))
            }
            BasicTextField(
                value           = query,
                onValueChange   = onChange,
                singleLine      = true,
                textStyle       = T.title.copy(color = ColorTextPrimary),
                cursorBrush     = SolidColor(ColorAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onDone() }),
                modifier        = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        if (query.isNotEmpty()) {
            KIconButton(
                icon               = Icons.Filled.Close,
                contentDescription = "Wyczyść",
                tint               = ColorTextMuted,
                size               = 40.dp,
                iconSize           = 16.dp,
                onClick            = { onChange("") }
            )
        }
    }
    Box(
        Modifier
            .padding(horizontal = K.gutter)
            .fillMaxWidth()
            .height(1.dp)
            .background(if (focused || query.isNotEmpty()) ColorAccent else ColorHairlineStrong)
    )
}

/** Pozycja listy w arkuszu — pełna szerokość, znacznik po lewej, licznik po prawej. */
@Composable
fun SheetOption(
    label: String,
    selected: Boolean,
    trailing: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(K.touch)
            .kClickable(onClick = onClick)
            .padding(horizontal = K.gutter),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Filled.Check, null, tint = ColorAccent, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(K.s3))
        Text(
            text  = label,
            style = T.titleSmall,
            color = if (selected) ColorTextPrimary else ColorTextMuted
        )
        Spacer(Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = T.meta, color = ColorTextMuted)
    }
}

/** Pionowa szyna liter przy prawej krawędzi — skok do sekcji alfabetu. */
@Composable
private fun AlphabetRail(
    items: List<AnimeSeriesInfo>,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val letters = remember(items) {
        val map = linkedMapOf<Char, Int>()
        items.forEachIndexed { i, s ->
            val c = s.name.firstOrNull()?.uppercaseChar() ?: return@forEachIndexed
            val key = if (c.isLetter()) c else '#'
            if (key !in map) map[key] = i
        }
        map
    }
    Column(
        modifier            = modifier.width(RAIL_WIDTH),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        letters.forEach { (letter, index) ->
            Text(
                text      = letter.toString(),
                style     = T.meta,
                color     = ColorTextMuted,
                textAlign = TextAlign.Center,
                modifier  = Modifier
                    .fillMaxWidth()
                    .kClickable { onJump(index) }
                    .padding(vertical = 3.dp)
            )
        }
    }
}
