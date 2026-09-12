package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.BookmarkStore
import com.example.myapplication.JikanAnimeInfo
import com.example.myapplication.SeriesViewModel
import com.example.myapplication.ui.components.BannerPickerDialog
import com.example.myapplication.ui.components.GalleryChip
import com.example.myapplication.ui.components.GalleryCollageBlock
import com.example.myapplication.ui.components.buildCollagePlan
import com.example.myapplication.ui.components.GalleryHeaderRule
import com.example.myapplication.ui.components.GalleryPoster
import com.example.myapplication.ui.components.GallerySectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SearchScreen(
    onSeriesClick: (String) -> Unit,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val state       by viewModel.seriesScreenState.collectAsStateWithLifecycle()
    val imageUrls   by viewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val wideBanners by viewModel.continueBanners.collectAsStateWithLifecycle()
    val bannerPickerFor      by viewModel.bannerPickerFor.collectAsStateWithLifecycle()
    val bannerOptions        by viewModel.bannerOptions.collectAsStateWithLifecycle()
    val bannerOptionsLoading by viewModel.bannerOptionsLoading.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    val recentSearches = remember { mutableStateListOf<String>() }

    val context = LocalContext.current
    var infoCache by remember { mutableStateOf(emptyMap<String, JikanAnimeInfo>()) }

    LaunchedEffect(Unit) {
        if (state.series.isEmpty()) viewModel.loadSeries()
        withContext(Dispatchers.IO) {
            val store = BookmarkStore(context)
            val names = store.getBookmarkedNames()
            infoCache = names.mapNotNull { name -> store.getInfo(name)?.let { name to it } }.toMap()
        }
    }

    val hasFilters  = infoCache.size >= 3
    val allStatuses = remember(infoCache) {
        infoCache.values.mapNotNull { it.status }.distinct().filter { it.isNotBlank() }
    }
    var selectedStatus by remember { mutableStateOf("") }

    val searchPlan = remember(state.series) { buildCollagePlan(state.series) }

    val results = remember(state.series, query, selectedStatus, infoCache) {
        if (query.isBlank() && selectedStatus.isEmpty()) emptyList()
        else {
            val q = query.trim()
            state.series.filter { series ->
                val nameMatch   = q.isEmpty() || series.name.contains(q, ignoreCase = true)
                val statusMatch = selectedStatus.isEmpty() ||
                    infoCache[series.name]?.status == selectedStatus
                nameMatch && statusMatch
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ColorBackground)
    ) {
        // ── Nagłówek: serifowe "Szukaj" + czerwona linia ─────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp)
                .padding(top = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GallerySectionTitle("Szukaj", fontSize = 26)
            GalleryHeaderRule()

            Spacer(Modifier.height(4.dp))

            // ── Pole wyszukiwania — ciemna zaokrąglona karta ─────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ColorSurface)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint     = if (query.isNotEmpty()) ColorAccent else ColorTextMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Szukaj anime, tytułów…", color = ColorTextMuted, fontSize = 15.sp)
                    }
                    BasicTextField(
                        value         = query,
                        onValueChange = { query = it },
                        singleLine    = true,
                        textStyle     = TextStyle(
                            color      = ColorTextPrimary,
                            fontSize   = 15.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        cursorBrush = SolidColor(ColorAccent),
                        modifier    = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            if (query.isNotBlank() && !recentSearches.contains(query)) {
                                recentSearches.add(0, query)
                                if (recentSearches.size > 8) recentSearches.removeLast()
                            }
                            query = ""
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = "Wyczyść",
                            tint     = ColorTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // ── Filtry statusu — chipy w stylu Odtwórz/Odcinki ───────────────
            if (hasFilters && allStatuses.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier              = Modifier.fillMaxWidth()
                ) {
                    item(key = "all") {
                        GalleryChip("Wszystkie", filled = selectedStatus.isEmpty()) {
                            selectedStatus = ""
                        }
                    }
                    items(allStatuses, key = { it }) { status ->
                        GalleryChip(status, filled = selectedStatus == status) {
                            selectedStatus = if (selectedStatus == status) "" else status
                        }
                    }
                }
            }
        }

        when {
            // ── Wyniki — siatka zaokrąglonych plakatów ───────────────────────
            (query.isNotBlank() || selectedStatus.isNotEmpty()) && results.isNotEmpty() -> {
                LazyVerticalGrid(
                    columns               = GridCells.Fixed(2),
                    modifier              = Modifier.fillMaxSize(),
                    contentPadding        = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement   = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "count", span = { GridItemSpan(2) }) {
                        Text(
                            text      = wynikLabel(results.size),
                            color     = ColorTextMuted,
                            fontSize  = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier  = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                        )
                    }
                    items(results, key = { it.name }) { series ->
                        Column {
                            GalleryPoster(
                                series      = series,
                                imageUrl    = imageUrls[series.name],
                                radius      = 18,
                                modifier    = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f),
                                onLongClick = { viewModel.openPosterPicker(series.name) },
                                onClick     = { onSeriesClick(series.name) }
                            )
                            Text(
                                text       = series.name,
                                color      = ColorTextMuted,
                                fontFamily = SerifDisplay,
                                fontSize   = 13.sp,
                                lineHeight = 16.sp,
                                minLines   = 2,
                                maxLines   = 2,
                                overflow   = TextOverflow.Ellipsis,
                                textAlign  = TextAlign.Center,
                                modifier   = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                        }
                    }
                    item(key = "bottom_space", span = { GridItemSpan(2) }) {
                        Spacer(Modifier.height(96.dp))
                    }
                }
            }

            // ── Brak wyników / ładowanie ─────────────────────────────────────
            (query.isNotBlank() || selectedStatus.isNotEmpty()) && results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = ColorAccent)
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint     = ColorBorder,
                                modifier = Modifier.size(48.dp)
                            )
                            GallerySectionTitle("Brak wyników", fontSize = 20)
                            Text(
                                "Nic nie pasuje do \"$query\"",
                                color     = ColorTextMuted,
                                fontSize  = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // ── Stan domyślny: Ostatnie + kolażowa Biblioteka ────────────────
            else -> {
                LazyColumn(
                    modifier            = Modifier.fillMaxSize(),
                    contentPadding      = PaddingValues(top = 4.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (recentSearches.isNotEmpty()) {
                        item(key = "recent_header") {
                            GallerySectionTitle("Ostatnie", fontSize = 20, centered = false, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        item(key = "recent_chips") {
                            LazyRow(
                                contentPadding        = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(recentSearches) { recent ->
                                    GalleryChip(recent) { query = recent }
                                }
                            }
                        }
                        item(key = "recent_gap") { Spacer(Modifier.height(6.dp)) }
                    }

                    if (state.series.isNotEmpty()) {
                        item(key = "browse_header") {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                GallerySectionTitle("Biblioteka")
                                Text(
                                    text      = seriesLabel(state.series.size),
                                    color     = ColorTextMuted,
                                    fontSize  = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier  = Modifier.fillMaxWidth().padding(top = 2.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        itemsIndexed(searchPlan, key = { _, g -> g.items.first().name }) { _, group ->
                            GalleryCollageBlock(
                                group       = group,
                                imageUrls   = imageUrls,
                                onClick     = onSeriesClick,
                                showTitles  = true,     // nazwy zostają w Szukaj
                                wideBanners = wideBanners,
                                onRequestWideBanner = viewModel::requestContinueBanner,
                                onLongPress     = viewModel::openPosterPicker,
                                onLongPressWide = viewModel::openContinuePicker,
                                modifier    = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    } else if (!state.isLoading) {
                        item(key = "empty") {
                            Box(
                                modifier         = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Wyszukaj cokolwiek…", color = ColorTextMuted, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Picker okładek — przytrzymanie kafla/plakatu otwiera wybór grafiki
    bannerPickerFor?.let { name ->
        BannerPickerDialog(
            animeName  = name,
            options    = bannerOptions,
            loading    = bannerOptionsLoading,
            adjustable = false,
            onPick     = { url, off -> viewModel.chooseBanner(name, url, off) },
            onDismiss  = { viewModel.closeBannerPicker() }
        )
    }
}

private fun wynikLabel(n: Int): String = when {
    n == 1                    -> "1 wynik"
    n % 100 in 12..14         -> "$n wyników"
    n % 10 in 2..4            -> "$n wyniki"
    else                      -> "$n wyników"
}

private fun seriesLabel(n: Int): String = when {
    n == 1            -> "1 seria"
    n % 100 in 12..14 -> "$n serii"
    n % 10 in 2..4    -> "$n serie"
    else              -> "$n serii"
}
