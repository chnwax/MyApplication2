package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.SeriesViewModel
import com.example.myapplication.ui.components.BannerPickerDialog
import com.example.myapplication.ui.components.GalleryCollageBlock
import com.example.myapplication.ui.components.GalleryContinueCard
import com.example.myapplication.ui.components.GalleryHeroCard
import com.example.myapplication.ui.components.GalleryHeaderRule
import com.example.myapplication.ui.components.GallerySectionTitle
import com.example.myapplication.ui.components.buildCollagePlan

@Composable
fun HomeScreen(
    onSeriesClick: (String) -> Unit,
    onSeriesPlay:  (String, Int) -> Unit,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val state      by viewModel.seriesScreenState.collectAsStateWithLifecycle()
    val imageUrls  by viewModel.seriesImageUrls.collectAsStateWithLifecycle()
    val progress   by viewModel.progress.collectAsStateWithLifecycle()
    val heroInfo   by viewModel.heroInfo.collectAsStateWithLifecycle()
    val heroBanner      by viewModel.heroBanner.collectAsStateWithLifecycle()
    val heroBannerReady by viewModel.heroBannerReady.collectAsStateWithLifecycle()
    val continueBanners by viewModel.continueBanners.collectAsStateWithLifecycle()
    val continueSource  by viewModel.continueSource.collectAsStateWithLifecycle()
    val bannerPickerFor by viewModel.bannerPickerFor.collectAsStateWithLifecycle()
    val bannerOptions   by viewModel.bannerOptions.collectAsStateWithLifecycle()
    val bannerOptionsLoading by viewModel.bannerOptionsLoading.collectAsStateWithLifecycle()
    val heroBannerOffsetX   by viewModel.heroBannerOffsetX.collectAsStateWithLifecycle()
    val heroBannerOffsetY   by viewModel.heroBannerOffsetY.collectAsStateWithLifecycle()
    val heroAdjustMode      by viewModel.heroAdjustMode.collectAsStateWithLifecycle()
    val bannerPickerIsHero  by viewModel.bannerPickerIsHero.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.retryMissingImages() }

    // Hero = ostatnio oglądana seria (albo pierwsza z biblioteki)
    val heroSeries = remember(state.series, progress.lastSeries) {
        state.series.find { it.name == progress.lastSeries } ?: state.series.firstOrNull()
    }
    LaunchedEffect(heroSeries?.name) {
        heroSeries?.let { viewModel.loadHeroInfo(it.name) }
    }

    // Kontynuuj — każda zaczęta i nieukończona seria; hero pomijamy tylko
    // wtedy, gdy zostaje coś jeszcze (sekcja nie może przez to znikać).
    // Warunek wejścia: pierwszy odcinek obejrzany min. 5 minut (albo do końca).
    // Dalej: coś zaczętego i nieskończonego.
    val continueWatching = remember(state.series, progress.series) {
        val base = state.series.filter { s ->
            val sp      = progress.series[s.name] ?: return@filter false
            val firstEp = sp.episodes["0"]
            val firstEpQualifies = (firstEp?.time ?: 0.0) >= 300.0 || firstEp?.watched == true
            if (!firstEpQualifies) return@filter false
            val lastEpDone = sp.episodes[sp.lastEp.toString()]?.watched == true
            sp.episodes.values.any { it.time > 0.0 && !it.watched } || !lastEpDone
        }
        base
    }

    // Biblioteka — losowy (deterministyczny) plan kolażu
    val collagePlan = remember(state.series) { buildCollagePlan(state.series) }

    Box(modifier = Modifier.fillMaxSize().background(ColorBackground)) {
        LazyColumn(
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            // ── Hero — pełna szerokość, pod pasek statusu ─────────────────────
            item(key = "hero") {
                if (heroSeries != null) {
                    GalleryHeroCard(
                        series       = heroSeries,
                        bannerUrl    = heroBanner,
                        bannerReady  = heroBannerReady,
                        bannerOffsetX = heroBannerOffsetX,
                        bannerOffsetY = heroBannerOffsetY,
                        backdropPath = imageUrls[heroSeries.name],
                        info         = heroInfo,
                        progress     = progress.series[heroSeries.name],
                        onPlay       = { idx -> onSeriesPlay(heroSeries.name, idx) },
                        onEpisodes   = { onSeriesClick(heroSeries.name) },
                        onPickBanner = { viewModel.openBannerPicker(heroSeries.name) },
                        adjustMode     = heroAdjustMode,
                        onAdjust       = viewModel::updateHeroAdjust,
                        onAdjustSave   = viewModel::saveHeroAdjust,
                        onAdjustCancel = viewModel::cancelHeroAdjust
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .background(ColorSurface2)
                    )
                }
            }

            // ── Kontynuuj — poziomy rząd kart ─────────────────────────────────
            if (continueWatching.isNotEmpty()) {
                item(key = "continue_header") {
                    Column {
                        Spacer(Modifier.height(22.dp))
                        GallerySectionTitle(
                            "Kontynuuj oglądanie",
                            centered = false,
                            count    = continueWatching.size,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                item(key = "continue_row") {
                    LazyRow(
                        contentPadding        = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(continueWatching, key = { it.name }) { series ->
                            LaunchedEffect(series.name, continueSource) {
                                viewModel.requestContinueBanner(series.name)
                            }
                            val sp  = progress.series[series.name]
                            val ep  = sp?.episodes?.get(sp.lastEp.toString())
                            val pct = ep?.percentWatched ?: 0f
                            val remainingMin = ep?.let {
                                if (it.duration > 0.0) ((it.duration - it.time) / 60.0).toInt().coerceAtLeast(0) else 0
                            } ?: 0
                            GalleryContinueCard(
                                series       = series,
                                bannerUrl    = continueBanners[series.name],
                                imageUrl     = imageUrls[series.name],
                                progress     = pct,
                                epNumber     = (sp?.lastEp ?: 0) + 1,
                                remainingMin = remainingMin,
                                onClick      = { onSeriesClick(series.name) },
                                onPickImage  = { viewModel.openContinuePicker(series.name) }
                            )
                        }
                    }
                }
            }

            // ── Biblioteka — losowy kolaż na całą szerokość ───────────────────
            if (state.series.isNotEmpty()) {
                item(key = "lib_header") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier            = Modifier.fillMaxWidth()
                    ) {
                        Spacer(Modifier.height(24.dp))
                        GallerySectionTitle("BIBLIOTEKA", centered = true, modifier = Modifier.padding(horizontal = 14.dp))
                        Spacer(Modifier.height(8.dp))
                        GalleryHeaderRule()
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            itemsIndexed(collagePlan, key = { _, g -> g.items.first().name }) { _, group ->
                Column {
                    GalleryCollageBlock(
                        group       = group,
                        imageUrls   = imageUrls,
                        onClick     = onSeriesClick,
                        wideBanners = continueBanners,
                        onRequestWideBanner = viewModel::requestContinueBanner,
                        onLongPress     = viewModel::openPosterPicker,
                        onLongPressWide = viewModel::openContinuePicker,
                        modifier    = Modifier.padding(horizontal = 8.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (state.error != null && state.series.isEmpty()) {
                item(key = "error") {
                    Box(
                        modifier         = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(state.error!!, color = ColorError, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (state.isLoading) {
            LinearProgressIndicator(
                modifier   = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                color      = ColorAccent,
                trackColor = ColorSurface2
            )
        }
    }

    bannerPickerFor?.let { name ->
        BannerPickerDialog(
            animeName  = name,
            options    = bannerOptions,
            loading    = bannerOptionsLoading,
            adjustable = bannerPickerIsHero,
            onPick     = { url, off -> viewModel.chooseBanner(name, url, off) },
            onDismiss  = { viewModel.closeBannerPicker() }
        )
    }
}
