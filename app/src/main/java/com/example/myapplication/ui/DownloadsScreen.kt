@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import android.os.StatFs
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.ActiveDownload
import com.example.myapplication.DownloadViewModel
import com.example.myapplication.DownloadedEpisode
import com.example.myapplication.SeriesImageStore
import com.example.myapplication.prettyEpisodeName

// ═════════════════════════════════════════════════════════════════════════════
//  POBRANE — co leży na urządzeniu
//
//  Miejsce na dysku jako jedna szyna, serie jako rozwijane wiersze indeksu.
//  Usuwanie wymaga drugiego dotknięcia w tym samym wierszu (bez okien dialogowych).
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun DownloadsScreen(
    onBack: () -> Unit = {},
    viewModel: DownloadViewModel = hiltViewModel()
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val active    by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val context   = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refreshDownloads() }

    val totalBytes    = remember(downloads) { downloads.values.flatten().sumOf { it.sizeBytes } }
    val totalEpisodes = remember(downloads) { downloads.values.sumOf { it.size } }

    val availableBytes = remember {
        try {
            val stat = StatFs(context.getExternalFilesDir(null)?.path ?: context.filesDir.path)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (_: Exception) { 0L }
    }

    val imageStore = remember { SeriesImageStore(context) }

    Column(Modifier.fillMaxSize().background(ColorBackground)) {
        Spacer(Modifier.height(statusBarInset() + K.s3))
        Row(
            modifier          = Modifier.fillMaxWidth().padding(horizontal = K.s2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz", onClick = onBack)
        }
        Spacer(Modifier.height(K.s2))
        ScreenHeader(title = "Pobrane", eyebrow = "Offline")
        Spacer(Modifier.height(K.s6))

        if (downloads.isEmpty() && active.isEmpty()) {
            EmptyState(
                label = "Nic nie pobrano",
                hint  = "Odcinki pobrane na urządzenie pojawią się tutaj."
            )
            return@Column
        }

        LazyColumn(
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = systemNavInset() + K.s8)
        ) {
            if (active.isNotEmpty()) {
                item(key = "active_header") {
                    Column {
                        SectionLabel(
                            "W trakcie",
                            trailing = "${active.size}",
                            modifier = Modifier.padding(horizontal = K.gutter)
                        )
                        Spacer(Modifier.height(K.s3))
                        Hairline()
                    }
                }
                active.forEach { dl ->
                    item(key = "active_${dl.seriesName}_${dl.filename}") { ActiveDownloadRow(dl) }
                }
                item(key = "active_gap") { Spacer(Modifier.height(K.section)) }
            }

            if (downloads.isNotEmpty()) {
                item(key = "storage") {
                    StorageBlock(
                        usedBytes      = totalBytes,
                        availableBytes = availableBytes,
                        totalEpisodes  = totalEpisodes,
                        seriesCount    = downloads.size
                    )
                }

                item(key = "offline_header") {
                    Column {
                        Spacer(Modifier.height(K.section))
                        SectionLabel(
                            "Dostępne offline",
                            trailing = "${downloads.size}",
                            modifier = Modifier.padding(horizontal = K.gutter)
                        )
                        Spacer(Modifier.height(K.s3))
                        Hairline()
                    }
                }

                downloads.entries.sortedBy { it.key }.forEach { (seriesName, episodes) ->
                    item(key = "series_$seriesName") {
                        SeriesDownloadSection(
                            seriesName      = seriesName,
                            episodes        = episodes,
                            posterPath      = remember(seriesName) { imageStore.getLocalPath(seriesName) },
                            onDeleteEpisode = { filename -> viewModel.deleteDownloadedEpisode(seriesName, filename) },
                            onDeleteAll     = { viewModel.deleteSeriesDownloads(seriesName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadRow(dl: ActiveDownload) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier          = Modifier.fillMaxWidth().padding(horizontal = K.gutter, vertical = K.s3),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text     = dl.seriesName,
                    style    = T.titleSmall,
                    color    = ColorTextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text     = prettyEpisodeName(dl.filename, dl.seriesName),
                    style    = T.meta,
                    color    = ColorTextMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(K.s3))
            Column(horizontalAlignment = Alignment.End) {
                if (dl.bytesPerSec > 0) {
                    Text(formatSpeed(dl.bytesPerSec), style = T.meta, color = ColorAccent)
                }
                Text(
                    text  = if (dl.etaSeconds >= 0) formatEta(dl.etaSeconds)
                            else "${(dl.progress * 100).toInt()}%",
                    style = T.meta,
                    color = ColorTextMuted
                )
            }
        }
        ProgressRail(dl.progress, Modifier.fillMaxWidth(), height = 2.dp)
    }
}

@Composable
private fun StorageBlock(
    usedBytes: Long,
    availableBytes: Long,
    totalEpisodes: Int,
    seriesCount: Int
) {
    val usedGb  = usedBytes.toFloat() / (1024 * 1024 * 1024)
    val availGb = availableBytes.toFloat() / (1024 * 1024 * 1024)
    val totalGb = usedGb + availGb
    val fill    = if (totalGb > 0f) (usedGb / totalGb).coerceIn(0f, 1f) else 0f

    Column(Modifier.fillMaxWidth().padding(horizontal = K.gutter).padding(top = K.s6)) {
        Text("%.1f GB".format(usedGb), style = T.display, color = ColorTextPrimary)
        Spacer(Modifier.height(K.s3))
        ProgressRail(fill, Modifier.fillMaxWidth(), height = 2.dp)
        Spacer(Modifier.height(K.s2))
        Row(Modifier.fillMaxWidth()) {
            Text(
                text  = "$totalEpisodes ${plEpisodes(totalEpisodes).uppercase()} · $seriesCount ${plSeries(seriesCount).uppercase()}",
                style = T.meta,
                color = ColorTextMuted
            )
            Spacer(Modifier.weight(1f))
            if (availableBytes > 0) {
                Text("%.1f GB WOLNE".format(availGb), style = T.meta, color = ColorTextMuted)
            }
        }
    }
}

@Composable
private fun SeriesDownloadSection(
    seriesName: String,
    episodes: List<DownloadedEpisode>,
    posterPath: String?,
    onDeleteEpisode: (String) -> Unit,
    onDeleteAll: () -> Unit
) {
    var expanded  by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val haptics   = rememberHaptics()
    val totalMb   = episodes.sumOf { it.sizeBytes }.toFloat() / (1024 * 1024)

    LaunchedEffect(confirming) {
        if (confirming) { kotlinx.coroutines.delay(3_000); confirming = false }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .kClickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(K.gutter))
            Art(
                path               = posterPath,
                contentDescription = null,
                modifier           = Modifier.padding(vertical = K.s2).width(36.dp).fillMaxHeight()
            )
            Spacer(Modifier.width(K.s3))
            Column(Modifier.weight(1f)) {
                Text(
                    text     = seriesName,
                    style    = T.titleSmall,
                    color    = ColorTextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row {
                    Text("${episodes.size} ODC", style = T.meta, color = ColorAccent)
                    Spacer(Modifier.width(K.s2))
                    Text("·", style = T.meta, color = ColorTextMuted)
                    Spacer(Modifier.width(K.s2))
                    Text("%.0f MB".format(totalMb), style = T.meta, color = ColorTextMuted)
                }
            }
            if (confirming) {
                Text(
                    text     = "USUŃ WSZYSTKO?",
                    style    = T.meta,
                    color    = ColorError,
                    modifier = Modifier
                        .kClickable { haptics.confirm(); confirming = false; onDeleteAll() }
                        .padding(horizontal = K.s3, vertical = K.s4)
                )
            } else {
                KIconButton(
                    icon               = Icons.Filled.Delete,
                    contentDescription = "Usuń wszystkie odcinki serii",
                    tint               = ColorTextMuted,
                    size               = 44.dp,
                    iconSize           = 16.dp,
                    onClick            = { haptics.tick(); confirming = true }
                )
            }
            KIconButton(
                icon               = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Zwiń" else "Rozwiń",
                tint               = ColorTextMuted,
                size               = 44.dp,
                iconSize           = 18.dp,
                onClick            = { expanded = !expanded }
            )
            Spacer(Modifier.width(K.s2))
        }
        Hairline()

        AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.background(ColorSurface)) {
                episodes.forEach { ep ->
                    EpisodeDownloadRow(
                        episode    = ep,
                        seriesName = seriesName,
                        onDelete   = { onDeleteEpisode(ep.filename) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeDownloadRow(
    episode: DownloadedEpisode,
    seriesName: String,
    onDelete: () -> Unit
) {
    var confirming by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()

    LaunchedEffect(confirming) {
        if (confirming) { kotlinx.coroutines.delay(3_000); confirming = false }
    }

    Column {
        Row(
            modifier          = Modifier.fillMaxWidth().height(K.rowDense).padding(start = K.gutter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text     = prettyEpisodeName(episode.filename, seriesName),
                    style    = T.titleSmall,
                    color    = ColorTextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text("%.1f MB".format(episode.sizeMb), style = T.meta, color = ColorTextMuted)
            }
            if (confirming) {
                Text(
                    text     = "USUŃ?",
                    style    = T.meta,
                    color    = ColorError,
                    modifier = Modifier
                        .kClickable { haptics.confirm(); confirming = false; onDelete() }
                        .padding(horizontal = K.s3, vertical = K.s4)
                )
            } else {
                KIconButton(
                    icon               = Icons.Filled.Delete,
                    contentDescription = "Usuń odcinek",
                    tint               = ColorTextMuted.copy(alpha = 0.7f),
                    size               = 44.dp,
                    iconSize           = 15.dp,
                    onClick            = { haptics.tick(); confirming = true }
                )
            }
            Spacer(Modifier.width(K.s2))
        }
        Hairline(Modifier.padding(start = K.gutter))
    }
}
