package com.example.myapplication.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.myapplication.DownloadState
import com.example.myapplication.EpisodesViewModel
import com.example.myapplication.JikanAnimeInfo
import com.example.myapplication.JikanLinkState
import com.example.myapplication.ui.components.EpisodeListItem
import com.example.myapplication.ui.components.ProgressBarThin
import com.example.myapplication.ui.components.ShimmerPlaceholder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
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

    val isBookmarked   = remember(seriesName) { viewModel.isBookmarked(seriesName) }
    var bookmarked     by remember { mutableStateOf(isBookmarked) }
    var showJikanDialog by remember { mutableStateOf(false) }
    var synopsisExpanded by remember { mutableStateOf(false) }
    var detailTab by remember { mutableStateOf(0) }   // 0 = Episodes, 1 = About

    val context = LocalContext.current
    val backdropPath = posterPath

    // Nagłówek: szeroki banner (URL http lub lokalna ścieżka), fallback → plakat.
    val heroModel: Any? = banner?.let { if (it.startsWith("http")) it else File(it) }
        ?: backdropPath?.let { File(it) }

    val cachedInfo = remember(seriesName, bookmarked) {
        if (bookmarked) viewModel.getBookmarkInfo(seriesName) else null
    }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val parallaxOffset by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0)
                listState.firstVisibleItemScrollOffset * 0.2f
            else 0f
        }
    }

    val nextEpIndex = remember(progress, seriesName) {
        val sp = progress.series[seriesName] ?: return@remember 0
        val ep = sp.episodes[sp.lastEp.toString()]
        if (ep?.watched == true) sp.lastEp + 1 else sp.lastEp
    }

    LaunchedEffect(seriesName) { viewModel.loadEpisodes(seriesName) }

    if (showJikanDialog) {
        JikanLinkDialog(
            seriesName     = seriesName,
            linkState      = jikanLinkState,
            onSearch       = { viewModel.searchJikanForSeries(it) },
            onSelectResult = { info ->
                viewModel.linkAndBookmark(seriesName, info)
                bookmarked = true
                showJikanDialog = false
                viewModel.resetJikanLinkState()
            },
            onDismiss = {
                showJikanDialog = false
                viewModel.resetJikanLinkState()
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(ColorBackground)) {
        LazyColumn(
            state          = listState,
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // ── Hero: szeroki banner + tytuł/meta na dole ──────────────────────
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    if (heroModel != null) {
                        AsyncImage(
                            model              = heroModel,
                            contentDescription = seriesName,
                            contentScale       = ContentScale.Crop,
                            modifier           = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationY = parallaxOffset }
                        )
                    } else {
                        ShimmerPlaceholder(
                            modifier = Modifier.fillMaxSize(),
                            shape    = RoundedCornerShape(0.dp)
                        )
                    }
                    // Gradient góra — czytelność przycisków na pasku statusu
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)
                                )
                            )
                    )
                    // Gradient dół — banner wtapia się w tło pod tytułem.
                    // Ten sam parallax co baner, żeby cień nie uciekał od grafiki.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { translationY = parallaxOffset }
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.55f to ColorBackground.copy(alpha = 0.65f),
                                    1.0f to ColorBackground
                                )
                            )
                    )
                    // Tytuł + meta nałożone na dolną krawędź bannera
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Box(
                            Modifier
                                .width(40.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ColorAccent)
                        )
                        Spacer(Modifier.height(10.dp))
                        val titleSize = when {
                            seriesName.length <= 20 -> 30
                            seriesName.length <= 36 -> 25
                            seriesName.length <= 54 -> 21
                            else -> 18
                        }
                        Text(
                            text       = seriesName,
                            color      = ColorTextPrimary,
                            fontFamily = SerifDisplay,
                            fontWeight = FontWeight.Bold,
                            fontSize   = titleSize.sp,
                            lineHeight = (titleSize + 4).sp,
                            letterSpacing = (-0.5).sp,
                            maxLines   = 3,
                            overflow   = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement   = Arrangement.spacedBy(2.dp)
                        ) {
                            cachedInfo?.score?.let { score ->
                                Row(
                                    verticalAlignment     = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint     = ColorStarGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        "%.2f".format(score),
                                        color      = ColorStarGold,
                                        fontSize   = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text("·", color = ColorTextMuted, fontSize = 13.sp)
                                }
                            }
                            Text("${state.episodes.size} odc.", color = ColorTextMuted, fontSize = 13.sp)
                            cachedInfo?.status?.let {
                                Row(
                                    verticalAlignment     = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("·", color = ColorTextMuted, fontSize = 13.sp)
                                    Text(it, color = ColorTextMuted, fontSize = 13.sp)
                                }
                            }
                        }
                        val genres = cachedInfo?.genres?.take(3) ?: emptyList()
                        if (genres.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement   = Arrangement.spacedBy(6.dp)
                            ) {
                                genres.forEach { genre ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, ColorHairline, RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(genre, color = ColorTextMuted, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Przyciski akcji ────────────────────────────────────────────────
            item(key = "actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp)
                ) {
                    // Action buttons
                    val hasProgress = (progress.series[seriesName]?.episodes?.isNotEmpty() == true)
                    val playLabel = when {
                        hasProgress && nextEpIndex > 0 -> "Kontynuuj odc. ${nextEpIndex + 1}"
                        else -> "Odtwórz"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ColorAccent)
                            .clickable { onEpisodeClick(nextEpIndex) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null,
                            tint = ColorOnAccent, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(playLabel, color = ColorOnAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier              = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick  = {
                                if (bookmarked) {
                                    viewModel.removeBookmark(seriesName)
                                    bookmarked = false
                                } else {
                                    viewModel.linkAndBookmark(
                                        seriesName,
                                        JikanAnimeInfo(
                                            malId        = 0,
                                            title        = seriesName,
                                            titleEnglish = null,
                                            score        = null,
                                            synopsis     = null,
                                            genres       = emptyList(),
                                            status       = null,
                                            episodes     = null,
                                            imageUrl     = null
                                        )
                                    )
                                    bookmarked = true
                                }
                            },
                            border   = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            colors   = ButtonDefaults.outlinedButtonColors(
                                contentColor   = ColorTextPrimary,
                                containerColor = Color(0xFF1F1D20)
                            ),
                            shape    = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(
                                if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint     = if (bookmarked) ColorAccent else ColorTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (bookmarked) "Na liście" else "Do listy", fontSize = 14.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    state.episodes
                                        .filter { !it.isDownloaded && it.downloadState !is DownloadState.Downloading }
                                        .forEach { ep ->
                                            viewModel.downloadEpisode(seriesName, ep)
                                            delay(200)
                                        }
                                }
                            },
                            border   = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            colors   = ButtonDefaults.outlinedButtonColors(
                                contentColor   = ColorTextPrimary,
                                containerColor = Color(0xFF1F1D20)
                            ),
                            shape    = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Pobierz", fontSize = 14.sp)
                        }
                    }

                }
            }

            // ── Episodes / About tab bar ───────────────────────────────────────
            item(key = "tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 14.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DetailTab("Odcinki", detailTab == 0) { detailTab = 0 }
                    DetailTab("Opis",    detailTab == 1) { detailTab = 1 }
                }
            }

            if (detailTab == 1) {
                item(key = "about") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val synopsis = cachedInfo?.synopsis?.takeIf { it.isNotBlank() }
                        if (synopsis != null) {
                            Text(
                                text       = synopsis,
                                color      = ColorTextMuted,
                                style      = MaterialTheme.typography.bodyMedium,
                                maxLines   = if (synopsisExpanded) Int.MAX_VALUE else 6,
                                overflow   = TextOverflow.Ellipsis,
                                lineHeight = 21.sp
                            )
                            TextButton(onClick = { synopsisExpanded = !synopsisExpanded }) {
                                Text(
                                    if (synopsisExpanded) "Mniej" else "Więcej",
                                    color = ColorAccent,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        } else {
                            Text(
                                "Brak opisu.",
                                color = ColorTextMuted,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        val allGenres = cachedInfo?.genres ?: emptyList()
                        if (allGenres.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Text("Gatunki", color = ColorTextPrimary, fontFamily = SerifDisplay, fontWeight = FontWeight.Medium, fontSize = 18.sp)
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement   = Arrangement.spacedBy(8.dp)
                            ) {
                                allGenres.forEach { g ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(ColorSurface2)
                                            .border(1.dp, ColorHairline, RoundedCornerShape(50))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(g, color = ColorTextMuted, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Season chips (Episodes tab) ────────────────────────────────────
            if (detailTab == 0 && state.seasons.size > 1) {
                item(key = "seasons") {
                    Column {
                        val scrollState = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(scrollState)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SeasonChipDetail(
                                label    = "Wszystkie",
                                selected = state.selectedSeason.isEmpty(),
                                onClick  = { viewModel.selectSeason("") }
                            )
                            state.seasons.forEach { season ->
                                SeasonChipDetail(
                                    label    = season,
                                    selected = state.selectedSeason == season,
                                    onClick  = { viewModel.selectSeason(season) }
                                )
                            }
                        }
                        HorizontalDivider(color = ColorBorder, thickness = 0.5.dp)
                    }
                }
            }

            // ── Episode list (Episodes tab) ───────────────────────────────────
            if (detailTab == 0) {
            item(key = "ep_header") {
                Row(
                    modifier              = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Text(
                        text       = "Odcinki",
                        color      = ColorTextPrimary,
                        fontFamily = SerifDisplay,
                        fontWeight = FontWeight.Medium,
                        fontSize   = 22.sp
                    )
                    IconButton(
                        onClick  = { viewModel.loadEpisodes(seriesName) },
                        enabled  = !state.isLoading
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint     = if (state.isLoading) ColorTextMuted else ColorAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (state.error != null) {
                item(key = "error") {
                    Box(
                        modifier         = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(state.error!!, color = ColorError, style = MaterialTheme.typography.bodyMedium)
                            Button(
                                onClick = { viewModel.loadEpisodes(seriesName) },
                                colors  = ButtonDefaults.buttonColors(containerColor = ColorAccent),
                                shape   = RoundedCornerShape(8.dp)
                            ) {
                                Text("Ponów", color = ColorOnAccent)
                            }
                        }
                    }
                }
            } else if (state.isLoading && state.episodes.isEmpty()) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ColorAccent, strokeWidth = 2.dp, modifier = Modifier.size(32.dp))
                    }
                }
            } else {
                itemsIndexed(state.episodes, key = { _, ep -> ep.index }) { _, episode ->
                    LaunchedEffect(episode.index) {
                        viewModel.requestThumb(episode.index, seriesName, episode.filename)
                    }
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        EpisodeListItem(
                            episode    = episode,
                            thumbUrl   = localThumbs[episode.index]?.let { "file://$it" },
                            onClick    = { onEpisodeClick(episode.index) },
                            onDownload = { viewModel.downloadEpisode(seriesName, episode) },
                            onPause    = { viewModel.pauseDownload(seriesName, episode) },
                            onResume   = { viewModel.downloadEpisode(seriesName, episode) },
                            onCancel   = { viewModel.cancelDownload(seriesName, episode) }
                        )
                    }
                }
            }
            } // end Episodes tab
        }

        // ── Floating buttons (always on top) ───────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint     = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable {
                        if (bookmarked) {
                            viewModel.removeBookmark(seriesName)
                            bookmarked = false
                        } else {
                            viewModel.searchJikanForSeries(seriesName)
                            showJikanDialog = true
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = null,
                    tint     = if (bookmarked) ColorAccent else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DetailTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) ColorAccent else Color(0xFF1F1D20))
            .border(1.dp, if (selected) Color.Transparent else Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            color      = if (selected) ColorOnAccent else ColorTextMuted,
            fontSize   = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SeasonChipDetail(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ColorAccent else Color(0xFF1F1D20))
            .border(1.dp, if (selected) Color.Transparent else Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text       = label,
            color      = if (selected) ColorOnAccent else ColorTextMuted,
            fontSize   = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun JikanLinkDialog(
    seriesName: String,
    linkState: JikanLinkState,
    onSearch: (String) -> Unit,
    onSelectResult: (JikanAnimeInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf(seriesName) }
    LaunchedEffect(Unit) { onSearch(seriesName) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape          = RoundedCornerShape(16.dp),
            color          = ColorSurface,
            tonalElevation = 4.dp,
            modifier       = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "Link to MyAnimeList",
                    color      = ColorTextPrimary,
                    fontSize   = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value         = query,
                    onValueChange = { query = it },
                    placeholder   = { Text("Title or MAL ID…", color = ColorTextMuted, fontSize = 13.sp) },
                    singleLine    = true,
                    trailingIcon  = {
                        IconButton(onClick = { onSearch(query) }) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = ColorAccent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape    = RoundedCornerShape(10.dp),
                    colors   = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor      = ColorAccent,
                        unfocusedBorderColor    = ColorBorder,
                        cursorColor             = ColorAccent,
                        focusedTextColor        = ColorTextPrimary,
                        unfocusedTextColor      = ColorTextPrimary,
                        focusedContainerColor   = ColorSurface2,
                        unfocusedContainerColor = ColorSurface2
                    )
                )
                Text(
                    "Tip: paste MAL ID for exact match (e.g. One Piece = 21)",
                    color    = ColorTextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )

                Spacer(Modifier.height(14.dp))

                when (linkState) {
                    is JikanLinkState.Idle,
                    is JikanLinkState.Searching -> Box(
                        modifier         = Modifier.fillMaxWidth().height(80.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color       = ColorAccent,
                            strokeWidth = 2.dp,
                            modifier    = Modifier.size(28.dp)
                        )
                    }
                    is JikanLinkState.Error -> Text(linkState.message, color = ColorError, fontSize = 13.sp)
                    is JikanLinkState.Results -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        linkState.results.forEach { info ->
                            JikanResultRow(info = info, onClick = { onSelectResult(info) })
                        }
                    }
                    is JikanLinkState.Linked -> Text("Linked!", color = ColorAccent, fontSize = 13.sp)
                }

                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancel", color = ColorTextMuted)
                }
            }
        }
    }
}

@Composable
private fun JikanResultRow(info: JikanAnimeInfo, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ColorSurface2)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (info.imageUrl != null) {
            AsyncImage(
                model              = info.imageUrl,
                contentDescription = info.title,
                contentScale       = ContentScale.Crop,
                modifier           = Modifier.width(38.dp).height(52.dp).clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = info.titleEnglish ?: info.title,
                color      = ColorTextPrimary,
                fontSize   = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines   = 1,
                overflow   = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            val meta = buildList {
                info.score?.let { add("★ ${"%.2f".format(it)}") }
                info.episodes?.let { add("$it eps") }
                info.status?.let { add(it) }
            }.joinToString("  ·  ")
            if (meta.isNotEmpty()) {
                Text(meta, color = ColorTextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.Add, contentDescription = null, tint = ColorAccent, modifier = Modifier.size(20.dp))
    }
}
