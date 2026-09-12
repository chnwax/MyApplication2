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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.SeriesViewModel
import com.example.myapplication.ui.components.BannerPickerDialog
import kotlinx.coroutines.delay

// ═════════════════════════════════════════════════════════════════════════════
//  SZUKAJ — bez przycisku „szukaj"
//
//  Wejście = kursor w polu i klawiatura. Wyniki filtrują się przy każdym znaku.
//  Pole nie jest kartą ani pigułką — to linia z monospace'owym znakiem zachęty.
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun SearchScreen(
    onSeriesClick: (String) -> Unit,
    onSeriesPlay:  (String, Int) -> Unit,
    autoFocus: Boolean = true,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val state      by viewModel.seriesScreenState.collectAsStateWithLifecycle()
    val imageUrls  by viewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val progress   by viewModel.progress.collectAsStateWithLifecycle()
    val history    by viewModel.history.collectAsStateWithLifecycle()
    val pickerFor  by viewModel.bannerPickerFor.collectAsStateWithLifecycle()
    val pickerOpts by viewModel.bannerOptions.collectAsStateWithLifecycle()
    val pickerBusy by viewModel.bannerOptionsLoading.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    val recent = remember { mutableStateListOf<String>() }

    val focus    = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val haptics  = rememberHaptics()
    val scope    = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (state.series.isEmpty()) viewModel.loadSeries()
    }

    // Wejście w zakładkę = kursor w polu + klawiatura, ale dopiero gdy Szukaj
    // naprawdę stoi na wierzchu. Wcześniej fokus łapał się już wtedy, gdy strona
    // była tylko współwidoczna w trakcie przewijania — a aktywne pole tekstowe
    // przyciąga pager do siebie, więc wejście w Zbiór odbijało do Szukaj.
    LaunchedEffect(autoFocus) {
        if (!autoFocus) return@LaunchedEffect
        delay(120)                       // po ustaniu animacji przewijania pagera
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    // Zapamiętaj frazę dopiero, gdy przestaje być pisana (0,8 s ciszy) i coś znalazła.
    LaunchedEffect(query) {
        if (query.isBlank()) return@LaunchedEffect
        delay(800)
        val q = query.trim()
        if (q.length >= 2 && state.series.any { it.name.contains(q, true) }) {
            recent.remove(q)
            recent.add(0, q)
            while (recent.size > 8) recent.removeAt(recent.lastIndex)
        }
    }

    val results = remember(state.series, query) {
        val q = query.trim()
        if (q.isBlank()) emptyList()
        else state.series
            .filter { it.name.contains(q, ignoreCase = true) }
            // Trafienia od początku nazwy wyżej — tak działa pamięć, nie alfabet.
            .sortedBy { if (it.name.startsWith(q, ignoreCase = true)) 0 else 1 }
    }

    val suggestions = remember(state.series, progress.series, history) {
        val known = state.series.associateBy { it.name }
        history.asSequence()
            .mapNotNull { known[it.series] }
            .distinct()
            .take(6)
            .toList()
    }

    val bottomInset = navBarInset()

    Column(
        Modifier
            .fillMaxSize()
            .background(ColorBackground)
            .imePadding()
    ) {
        Spacer(Modifier.height(statusBarInset() + K.s5))

        ScreenHeader(title = "Szukaj", eyebrow = "Zbiór lokalny")

        Spacer(Modifier.height(K.s5))

        // ── Pole: linia, nie karta ────────────────────────────────────────────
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
                    Text("wpisz tytuł…", style = T.title, color = ColorTextMuted.copy(alpha = 0.7f))
                }
                BasicTextField(
                    value           = query,
                    onValueChange   = { query = it },
                    singleLine      = true,
                    textStyle       = T.title.copy(color = ColorTextPrimary),
                    cursorBrush     = SolidColor(ColorAccent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier        = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                )
            }
            if (query.isNotEmpty()) {
                KIconButton(
                    icon               = Icons.Filled.Close,
                    contentDescription = "Wyczyść",
                    tint               = ColorTextMuted,
                    size               = 40.dp,
                    iconSize           = 16.dp,
                    onClick            = { query = "" }
                )
            }
        }
        Box(
            Modifier
                .padding(horizontal = K.gutter)
                .fillMaxWidth()
                .height(1.dp)
                .background(if (query.isNotEmpty()) ColorAccent else ColorHairlineStrong)
        )

        when {
            query.isNotBlank() && results.isNotEmpty() -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .padding(horizontal = K.gutter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${results.size} ${plResults(results.size).uppercase()}",
                        style = T.meta, color = ColorTextMuted
                    )
                }
                LazyColumn(
                    modifier       = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomInset + K.s6)
                ) {
                    itemsIndexed(results, key = { _, s -> s.name }) { index, series ->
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

            query.isNotBlank() -> {
                EmptyState(
                    label = "Brak trafień",
                    hint  = "Nic nie pasuje do „$query”."
                )
            }

            else -> {
                LazyColumn(
                    modifier       = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = K.s5, bottom = bottomInset + K.s6)
                ) {
                    if (recent.isNotEmpty()) {
                        item(key = "recent_label") {
                            SectionLabel(
                                "Ostatnie frazy",
                                modifier = Modifier.padding(horizontal = K.gutter)
                            )
                        }
                        item(key = "recent_chips") {
                            LazyRow(
                                contentPadding        = PaddingValues(horizontal = K.gutter, vertical = K.s3),
                                horizontalArrangement = Arrangement.spacedBy(K.s2)
                            ) {
                                items(recent.toList(), key = { it }) { phrase ->
                                    KChip(phrase, selected = false) { query = phrase }
                                }
                            }
                        }
                        item(key = "recent_gap") { Spacer(Modifier.height(K.s5)) }
                    }

                    if (suggestions.isNotEmpty()) {
                        item(key = "suggest_label") {
                            Column {
                                SectionLabel(
                                    "Skoki",
                                    trailing = "Ostatnio oglądane",
                                    modifier = Modifier.padding(horizontal = K.gutter)
                                )
                                Spacer(Modifier.height(K.s3))
                                Hairline()
                            }
                        }
                        itemsIndexed(suggestions, key = { _, s -> "sug_${s.name}" }) { index, series ->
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
                    } else if (state.series.isEmpty()) {
                        item(key = "empty") {
                            EmptyState(label = "Zbiór jest pusty", hint = state.error)
                        }
                    }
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
