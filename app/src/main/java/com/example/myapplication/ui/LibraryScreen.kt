@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.SeriesViewModel
import com.example.myapplication.ui.components.BannerPickerDialog
import kotlinx.coroutines.launch

// ═════════════════════════════════════════════════════════════════════════════
//  ZBIÓR — biblioteka jako indeks
//
//  Domyślnie NIE siatka plakatów, tylko gęsty indeks: numer, tytuł, stan,
//  mały kadr. Siedem–osiem pozycji na ekran, więc szukanie oczami jest szybsze
//  niż w siatce. Siatka kadrów jest dostępna jednym dotknięciem.
//  Filtry i sortowanie mieszkają w arkuszu — nie zabierają miejsca na ekranie.
// ═════════════════════════════════════════════════════════════════════════════

private enum class LibSort(val label: String) {
    DEFAULT("Kolejność zbioru"),
    ALPHA("Alfabetycznie"),
    RECENT("Ostatnio oglądane"),
    PROGRESS("Postęp"),
    EPISODES("Liczba odcinków")
}

@Composable
fun LibraryScreen(
    onSeriesClick:   (String) -> Unit,
    onSeriesPlay:    (String, Int) -> Unit,
    onSettingsClick: () -> Unit,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val state       by viewModel.seriesScreenState.collectAsStateWithLifecycle()
    val imageUrls   by viewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val progress    by viewModel.progress.collectAsStateWithLifecycle()
    val history     by viewModel.history.collectAsStateWithLifecycle()
    val downloaded  by viewModel.downloadedSeries.collectAsStateWithLifecycle()
    val pickerFor   by viewModel.bannerPickerFor.collectAsStateWithLifecycle()
    val pickerOpts  by viewModel.bannerOptions.collectAsStateWithLifecycle()
    val pickerBusy  by viewModel.bannerOptionsLoading.collectAsStateWithLifecycle()

    var grid   by rememberSaveable { mutableStateOf(false) }
    var sort   by rememberSaveable { mutableStateOf(LibSort.DEFAULT) }
    var status by rememberSaveable { mutableStateOf(WatchStatus.ALL) }
    var sheet  by remember { mutableStateOf(false) }

    val haptics    = rememberHaptics()
    val listState  = rememberLazyListState()
    val scope      = rememberCoroutineScope()
    val bottomInset = navBarInset()

    val recentOrder = remember(history) {
        history.mapIndexed { i, e -> e.series to i }.toMap()
    }

    val items = remember(state.series, progress.series, sort, status, downloaded, recentOrder) {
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
        when (sort) {
            LibSort.DEFAULT  -> filtered
            LibSort.ALPHA    -> filtered.sortedBy { it.name.lowercase() }
            LibSort.RECENT   -> filtered.sortedBy { recentOrder[it.name] ?: Int.MAX_VALUE }
            LibSort.PROGRESS -> filtered.sortedByDescending { stats[it]!!.fraction }
            LibSort.EPISODES -> filtered.sortedByDescending { it.episodeCount }
        }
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

    Column(Modifier.fillMaxSize().background(ColorBackground)) {
        Spacer(Modifier.height(statusBarInset() + K.s5))

        ScreenHeader(
            title   = "Zbiór",
            eyebrow = "Biblioteka",
            actions = {
                KIconButton(
                    icon               = if (grid) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                    contentDescription = if (grid) "Widok indeksu" else "Widok kadrów",
                    tint               = ColorTextMuted,
                    onClick            = { grid = !grid; haptics.tick() }
                )
                KIconButton(
                    icon               = Icons.Outlined.Tune,
                    contentDescription = "Ustawienia",
                    tint               = ColorTextMuted,
                    onClick            = onSettingsClick
                )
            }
        )

        Spacer(Modifier.height(K.s5))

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
            Text("${items.size}", style = T.meta, color = ColorTextMuted)
        }
        Hairline()

        if (items.isEmpty()) {
            EmptyState(
                label  = if (state.series.isEmpty()) "Zbiór jest pusty" else "Nic tu nie pasuje",
                hint   = state.error ?: "Zmień filtr, żeby zobaczyć więcej.",
                action = if (status != WatchStatus.ALL) ({
                    KButton("Pokaż wszystko", filled = false) { status = WatchStatus.ALL }
                }) else null
            )
        } else if (grid) {
            LazyVerticalGrid(
                columns               = GridCells.Fixed(3),
                modifier              = Modifier.fillMaxSize(),
                contentPadding        = PaddingValues(
                    start = K.gutter, end = K.gutter, top = K.s4, bottom = bottomInset + K.s6
                ),
                horizontalArrangement = Arrangement.spacedBy(K.s2),
                verticalArrangement   = Arrangement.spacedBy(K.s5)
            ) {
                items(items, key = { it.name }) { series ->
                    PosterTile(
                        series      = series,
                        posterPath  = imageUrls[series.name],
                        stat        = seriesStat(series, progress.series[series.name]),
                        onClick     = { onSeriesClick(series.name) },
                        onLongClick = { haptics.long(); viewModel.openPosterPicker(series.name) }
                    )
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state          = listState,
                    modifier       = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomInset + K.s6)
                ) {
                    itemsIndexed(items, key = { _, s -> s.name }) { index, series ->
                        val stat = seriesStat(series, progress.series[series.name])
                        SeriesIndexRow(
                            index       = index,
                            series      = series,
                            posterPath  = imageUrls[series.name],
                            stat        = stat,
                            onClick     = { onSeriesClick(series.name) },
                            onLongClick = { haptics.long(); viewModel.openPosterPicker(series.name) },
                            onPlay      = {
                                haptics.confirm()
                                onSeriesPlay(series.name, nextEpisodeIndex(progress.series[series.name]))
                            }
                        )
                    }
                }

                // Szyna liter — tylko przy sortowaniu alfabetycznym i długiej liście.
                if (sort == LibSort.ALPHA && items.size >= 24) {
                    AlphabetRail(
                        items    = items,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(bottom = bottomInset),
                        onJump   = { idx ->
                            haptics.tick()
                            scope.launch { listState.scrollToItem(idx) }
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
        modifier            = modifier.width(26.dp),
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
