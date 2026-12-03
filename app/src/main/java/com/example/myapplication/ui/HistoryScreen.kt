@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.HistoryEntry
import com.example.myapplication.SeriesViewModel
import java.util.Calendar

// ═════════════════════════════════════════════════════════════════════════════
//  HISTORIA — dziennik, nie analityka
//
//  Co, który odcinek, kiedy, ile obejrzane. Dotknięcie wraca do oglądania
//  dokładnie tam, gdzie było przerwane. Nic więcej.
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onSeriesPlay: (String, Int) -> Unit,
    onSeriesClick: (String) -> Unit,
    seriesViewModel: SeriesViewModel = hiltViewModel()
) {
    val history  by seriesViewModel.history.collectAsStateWithLifecycle()
    val progress by seriesViewModel.progress.collectAsStateWithLifecycle()
    val posters  by seriesViewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val haptics  = rememberHaptics()

    var confirmClear by remember { mutableStateOf(false) }
    var contextFor   by remember { mutableStateOf<HistoryEntry?>(null) }

    BackHandler(onBack = onBack)

    // Grupowanie po dniu — nagłówki DZIŚ / WCZORAJ / 14.08.
    val grouped = remember(history) {
        history.groupBy { dayLabel(it.at) }.toList()
    }

    Column(Modifier.fillMaxSize().background(ColorBackground)) {
        Spacer(Modifier.height(statusBarInset() + K.s3))
        Row(
            modifier          = Modifier.fillMaxWidth().padding(start = K.s2, end = K.s2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz", onClick = onBack)
            Spacer(Modifier.weight(1f))
            if (history.isNotEmpty()) {
                Text(
                    text     = if (confirmClear) "NA PEWNO?" else "WYCZYŚĆ",
                    style    = T.label,
                    color    = if (confirmClear) ColorError else ColorTextMuted,
                    modifier = Modifier
                        .kClickable {
                            if (confirmClear) {
                                haptics.confirm()
                                seriesViewModel.clearHistory()
                                confirmClear = false
                            } else {
                                haptics.tick()
                                confirmClear = true
                            }
                        }
                        .padding(horizontal = K.s3, vertical = K.s4)
                )
            }
        }
        Spacer(Modifier.height(K.s2))
        ScreenHeader(title = "Historia", eyebrow = "Dziennik")
        Spacer(Modifier.height(K.s6))

        if (history.isEmpty()) {
            EmptyState(
                label = "Pusty dziennik",
                hint  = "Tu wyląduje wszystko, co obejrzysz."
            )
        } else {
            LazyColumn(
                modifier       = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = systemNavInset() + K.s8)
            ) {
                grouped.forEach { (day, entries) ->
                    item(key = "day_$day") {
                        Column {
                            SectionLabel(
                                text     = day,
                                trailing = "${entries.size}",
                                modifier = Modifier.padding(horizontal = K.gutter, vertical = K.s3)
                            )
                            Hairline()
                        }
                    }
                    items(entries.size, key = { i -> "${day}_${entries[i].series}_${entries[i].epIndex}" }) { i ->
                        val entry = entries[i]
                        val ep = progress.series[entry.series]?.episodes?.get(entry.epIndex.toString())
                        HistoryRow(
                            title       = entry.series,
                            posterPath  = posters[entry.series],
                            showPoster  = true,
                            epNumber    = entry.epIndex + 1,
                            whenLabel   = timeOnly(entry.at),
                            progress    = ep?.percentWatched ?: 0f,
                            watched     = ep?.watched == true,
                            onClick     = { onSeriesPlay(entry.series, entry.epIndex) },
                            onLongClick = { haptics.long(); contextFor = entry }
                        )
                    }
                }
            }
        }
    }

    contextFor?.let { entry ->
        KSheet(onDismiss = { contextFor = null }, label = entry.series) {
            Column(Modifier.padding(bottom = K.s8)) {
                SheetOption(label = "Wznów odcinek ${entry.epIndex + 1}", selected = false) {
                    contextFor = null
                    onSeriesPlay(entry.series, entry.epIndex)
                }
                SheetOption(label = "Otwórz serię", selected = false) {
                    contextFor = null
                    onSeriesClick(entry.series)
                }
                SheetOption(label = "Usuń serię z historii", selected = false) {
                    seriesViewModel.forgetHistory(entry.series)
                    contextFor = null
                }
            }
        }
    }
}

private fun dayLabel(millis: Long, now: Long = System.currentTimeMillis()): String {
    val cal   = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    fun day(c: Calendar) = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    return when (day(today) - day(cal)) {
        0 -> "Dziś"
        1 -> "Wczoraj"
        else -> "%02d.%02d.%d".format(
            cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR)
        )
    }
}

private fun timeOnly(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}
