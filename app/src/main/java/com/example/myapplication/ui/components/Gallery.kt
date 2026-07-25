package com.example.myapplication.ui.components

// ─────────────────────────────────────────────────────────────────────────────
//  "Galeria" design language — 1:1 z makiety Figma:
//  • ciepły grafit tła, karty z dużym radiusem
//  • hero-karta: grafika → czerwona linia → serifowy tytuł + wielki numer
//    odcinka + chipy "Odtwórz"/"Odcinki" w jednym rzędzie
//  • kolażowa Biblioteka z LOSOWYMI wzorami kafli + nazwami pod plakatami
//  • pionowy panel Kontynuuj
// ─────────────────────────────────────────────────────────────────────────────

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.JikanAnimeInfo
import com.example.myapplication.SeriesProgress
import com.example.myapplication.ui.AccentSheenH
import com.example.myapplication.ui.AccentSheenV
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.CormorantSerif
import com.example.myapplication.ui.ColorOnAccent
import com.example.myapplication.ui.ColorStarGold
import com.example.myapplication.ui.ColorSurface
import com.example.myapplication.ui.ColorSurface2
import com.example.myapplication.ui.ColorTextMuted
import com.example.myapplication.ui.ColorTextPrimary
import com.example.myapplication.ui.Outfit
import com.example.myapplication.ui.SerifDisplay
import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

// ── Serifowy nagłówek sekcji ("Biblioteka", "Kontynuuj", "Szukaj"…) ───────────

@Composable
fun GallerySectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 24,
    centered: Boolean = true,
    count: Int? = null
) {
    if (centered) {
        Text(
            text       = text,
            color      = ColorTextPrimary,
            fontFamily = SerifDisplay,
            fontWeight = FontWeight.Bold,
            fontSize   = fontSize.sp,
            letterSpacing = (-0.4).sp,
            textAlign  = TextAlign.Center,
            modifier   = modifier.fillMaxWidth()
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
            Box(
                Modifier
                    .width(4.dp)
                    .height((fontSize - 4).dp)
                    .clip(RoundedCornerShape(50))
                    .background(AccentSheenV)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text       = text,
                color      = ColorTextPrimary,
                fontFamily = SerifDisplay,
                fontWeight = FontWeight.Bold,
                fontSize   = fontSize.sp,
                letterSpacing = (-0.4).sp
            )
            if (count != null) {
                Spacer(Modifier.weight(1f))
                Text(
                    text          = "$count ${polishTitles(count)}",
                    color         = ColorTextMuted,
                    fontFamily    = SerifDisplay,
                    fontWeight    = FontWeight.SemiBold,
                    fontSize      = 11.sp,
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}

/** Polska odmiana rzeczownika "tytuł" wg liczby (1 tytuł, 2-4 tytuły, 5+ tytułów). */
private fun polishTitles(n: Int): String {
    val mod100 = n % 100
    val mod10  = n % 10
    return when {
        n == 1 -> "TYTUŁ"
        mod100 in 12..14 -> "TYTUŁÓW"
        mod10 in 2..4 -> "TYTUŁY"
        else -> "TYTUŁÓW"
    }
}

/** Polska odmiana "odcinek" (1 odcinek, 2-4 odcinki, 5+ odcinków). */
fun polishEpisodes(n: Int): String {
    val mod100 = n % 100
    val mod10  = n % 10
    return when {
        n == 1 -> "odcinek"
        mod100 in 12..14 -> "odcinków"
        mod10 in 2..4 -> "odcinki"
        else -> "odcinków"
    }
}

/** Rozmiar tytułu hero dobrany do długości nazwy — długie nazwy schodzą w dół. */
internal fun heroTitleSize(name: String): Int = when {
    name.length <= 12 -> 44
    name.length <= 20 -> 38
    name.length <= 32 -> 32
    name.length <= 48 -> 26
    else -> 22
}

/** Krótka czerwona linia — akcent pod nagłówkami stron (echo linii z hero). */
@Composable
fun GalleryHeaderRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(46.dp)
            .height(3.dp)
            .clip(RoundedCornerShape(50))
            .background(AccentSheenH)
    )
}

// ── Chip w stylu "Odtwórz" / "Odcinki" ────────────────────────────────────────
//  filled → tło = akcent motywu, tekst = onAccent (kontrast zawsze poprawny,
//  także w motywach z jasnym akcentem jak AMOLED).

@Composable
fun GalleryChip(
    label: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    icon: ImageVector? = null,
    fontSize: Int = 14,
    paddingH: Int = 16,
    paddingV: Int = 11,
    iconSize: Int = 17,
    pill: Boolean = false,   // pełne zaokrąglenie — wariant na hero-overlay
    glass: Boolean = false,  // półprzezroczyste "szkło" zamiast litego tła (na obrazie)
    tint: Color? = null,    // nadpisanie koloru: filled → tło, outline → tekst/ikona
    onClick: () -> Unit
) {
    val shape   = if (pill) RoundedCornerShape(50) else RoundedCornerShape(12.dp)
    val content = if (filled) ColorOnAccent else (tint ?: Color(0xFFF2EFEA))
    val bg      = when {
        filled -> tint ?: ColorAccent
        glass  -> Color.White.copy(alpha = 0.14f)
        else   -> Color(0xFF1F1D20)
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                1.dp,
                when {
                    filled -> Color.Transparent
                    glass  -> Color.White.copy(alpha = 0.22f)
                    else   -> Color.White.copy(alpha = 0.12f)
                },
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = paddingH.dp, vertical = paddingV.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(iconSize.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text          = label,
            color         = content,
            fontFamily    = Outfit,
            fontSize      = fontSize.sp,
            fontWeight    = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            maxLines      = 1
        )
    }
}

// ── Hero-karta z makiety ──────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun GalleryHeroCard(
    series:       AnimeSeriesInfo,
    bannerUrl:    String?,          // szeroki banner z AniList (priorytet)
    bannerReady:  Boolean,          // false → shimmer (bez mignięcia plakatu)
    bannerOffsetX: Float = 0.5f,    // 0..1 — poziomy wycinek bannera (0.5 = środek)
    bannerOffsetY: Float = 0.5f,    // 0..1 — pionowy wycinek bannera (0.5 = środek)
    backdropPath: String?,          // lokalny plakat (fallback, gdy brak bannera)
    info:         JikanAnimeInfo?,
    progress:     SeriesProgress?,
    onPlay:       (Int) -> Unit,
    onEpisodes:   () -> Unit,
    onPickBanner: () -> Unit = {},
    adjustMode:   Boolean = false,                 // dopasowanie kadru na żywo (2D)
    onAdjust:     (Float, Float) -> Unit = { _, _ -> },
    onAdjustSave: () -> Unit = {},
    onAdjustCancel: () -> Unit = {}
) {
    // Pełna szerokość ekranu — zaokrąglone tylko dolne rogi, obraz wchodzi
    // pod pasek statusu (bez czarnych pasków po bokach).
    val cardShape   = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)
    val nextEpIndex = nextGalleryEpisodeIndex(progress)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ColorSurface2)
    ) {
        // Grafika — banner z API, a gdy go brak: lokalny plakat.
        // Dopóki nie wiemy, czy banner istnieje (bannerReady=false) → shimmer,
        // żeby plakat nie migał przed banerem przy starcie.
        val curOffX by rememberUpdatedState(bannerOffsetX)
        val curOffY by rememberUpdatedState(bannerOffsetY)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .then(
                    if (adjustMode) Modifier
                        .border(2.dp, ColorAccent)
                        .pointerInput(Unit) {
                            var ax = 0f; var ay = 0f
                            detectDragGestures(
                                onDragStart = { ax = curOffX; ay = curOffY }
                            ) { change, drag ->
                                change.consume()
                                // Drag w dowolnym kierunku odsłania przeciwną część grafiki.
                                ax = (ax - drag.x / size.width).coerceIn(0f, 1f)
                                ay = (ay - drag.y / size.height).coerceIn(0f, 1f)
                                onAdjust(ax, ay)
                            }
                        }
                    else Modifier.combinedClickable(onClick = onEpisodes, onLongClick = onPickBanner)
                )
        ) {
            when {
                !bannerReady -> ShimmerPlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    shape    = RoundedCornerShape(0.dp)
                )
                bannerUrl != null -> {
                    // Banner wypełnia całą kartę (bez rozmytego tła).
                    AsyncImage(
                        model              = if (bannerUrl.startsWith("http")) bannerUrl else File(bannerUrl),
                        contentDescription = series.name,
                        contentScale       = ContentScale.Crop,
                        alignment          = BiasAlignment(bannerOffsetX * 2f - 1f, bannerOffsetY * 2f - 1f),
                        modifier           = Modifier.fillMaxSize()
                    )
                }
                backdropPath != null -> AsyncImage(
                    model              = File(backdropPath),
                    contentDescription = series.name,
                    contentScale       = ContentScale.Crop,
                    alignment          = Alignment.TopCenter,
                    modifier           = Modifier.fillMaxSize()
                )
                else -> ShimmerPlaceholder(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp))
            }

            // Głęboki scrim — czytelność tekstu na banerze + kinowa głębia
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.28f),
                            0.30f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.74f to Color.Black.copy(alpha = 0.55f),
                            1.00f to Color.Black.copy(alpha = 0.92f)
                        )
                    )
            )

            // Numer następnego odcinka — pastylka w prawym górnym rogu banera,
            // z dala od tytułu (długa nazwa nie walczy o miejsce z numerem).
            val badgeShape = RoundedCornerShape(16.dp)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 10.dp, end = 14.dp)
                    .clip(badgeShape)
                    .background(Color.Black.copy(alpha = 0.38f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), badgeShape)
                    .clickable { onPlay(nextEpIndex) }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            ) {
                Text(
                    text          = "ODCINEK",
                    color         = Color.White.copy(alpha = 0.65f),
                    fontFamily    = Outfit,
                    fontSize      = 9.sp,
                    fontWeight    = FontWeight.Medium,
                    letterSpacing = 2.4.sp
                )
                Text(
                    text       = "${nextEpIndex + 1}",
                    color      = ColorTextPrimary,
                    fontFamily = Outfit,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize   = 24.sp,
                    lineHeight = 26.sp
                )
            }

        // Treść NA banerze — hero ma stałą wysokość (aspect ratio) niezależnie
        // od długości nazwy; tekst kotwiczony do dołu, grafika absorbuje różnice.
        // W trybie dopasowania kadru chowamy nakładkę, żeby widzieć cały banner.
        if (!adjustMode) Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
        ) {
            Box(
                Modifier
                    .width(46.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AccentSheenH)
            )
            Spacer(Modifier.height(12.dp))

            // Auto-fit: startuje od rozmiaru wg długości i kurczy się,
            // aż tytuł zmieści się w 2 liniach — zero układania w ciemno.
            var fit by remember(series.name) { mutableStateOf(1f) }
            val size = heroTitleSize(series.name) * fit
            Text(
                text          = series.name,
                color         = ColorTextPrimary,
                fontFamily    = Outfit,
                fontWeight    = FontWeight.ExtraBold,
                fontSize      = size.sp,
                lineHeight    = (size * 1.04f).sp,
                letterSpacing = (-0.5).sp,
                maxLines      = 2,
                overflow      = TextOverflow.Ellipsis,
                onTextLayout  = {
                    if (it.hasVisualOverflow && fit > 0.5f) fit -= 0.06f
                },
                modifier      = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GalleryChip(
                    "Odtwórz",
                    filled   = true,
                    pill     = true,
                    icon     = Icons.Filled.PlayArrow,
                    fontSize = 15,
                    paddingH = 20,
                    paddingV = 13,
                    iconSize = 20,
                    modifier = Modifier.weight(1f)
                ) { onPlay(nextEpIndex) }
                GalleryChip(
                    "Odcinki",
                    pill     = true,
                    glass    = true,
                    icon     = Icons.AutoMirrored.Filled.List,
                    fontSize = 15,
                    paddingH = 18,
                    paddingV = 13,
                    iconSize = 19
                ) { onEpisodes() }
            }

            Spacer(Modifier.height(12.dp))

            // Meta: ★ 8.4 · drama · 24 odcinki · 2017
            val fs = 12.sp
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalArrangement   = Arrangement.spacedBy(4.dp),
                modifier              = Modifier.fillMaxWidth()
            ) {
                info?.score?.let { score ->
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("★", color = ColorStarGold, fontSize = fs)
                        Text(
                            "%.1f".format(score),
                            color = ColorTextPrimary,
                            fontFamily = Outfit,
                            fontSize = fs, fontWeight = FontWeight.Bold
                        )
                    }
                }
                val metaParts = buildList {
                    info?.genres?.firstOrNull()?.let { add(it.lowercase()) }
                    add("${series.episodeCount} ${polishEpisodes(series.episodeCount)}")
                    info?.year?.let { add("$it") }
                    info?.status?.let { if (it.equals("Currently Airing", true)) add("emisja") }
                }
                metaParts.forEachIndexed { i, part ->
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (i > 0 || info?.score != null) MetaDot()
                        Text(
                            part,
                            color = ColorTextMuted,
                            fontFamily = Outfit,
                            fontSize = fs, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Cienki pasek postępu bieżącego odcinka — czerwony seeker
            val pct = progress?.episodes?.get(progress.lastEp.toString())?.percentWatched ?: 0f
            if (pct > 0f) {
                Spacer(Modifier.height(14.dp))
                ProgressBarThin(
                    progress      = pct,
                    height        = 4.dp,
                    trackColor    = Color.White.copy(alpha = 0.18f),
                    progressColor = Color(0xFFFF1A1A),
                    modifier      = Modifier.fillMaxWidth()
                )
            }
        }   // ── koniec nakładki na banerze ──

        // Nakładka trybu dopasowania kadru (pion + poziom naraz) na realnym hero.
        if (adjustMode) {
            Text(
                text          = "Przeciągnij banner w dowolnym kierunku",
                color         = Color.White,
                fontFamily    = Outfit,
                fontSize      = 12.sp,
                fontWeight    = FontWeight.Medium,
                modifier      = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                GalleryChip("Wstecz", pill = true, glass = true, modifier = Modifier.weight(1f)) { onAdjustCancel() }
                GalleryChip("Zapisz", pill = true, filled = true, modifier = Modifier.weight(1f)) { onAdjustSave() }
            }
        }
        }   // ── koniec Box z banerem ──
    }
}

@Composable
private fun MetaDot() {
    Box(
        Modifier
            .size(3.dp)
            .clip(CircleShape)
            .background(ColorTextMuted.copy(alpha = 0.6f))
    )
}


private fun nextGalleryEpisodeIndex(progress: SeriesProgress?): Int {
    if (progress == null) return 0
    val ep = progress.episodes[progress.lastEp.toString()]
    return if (ep?.watched == true) progress.lastEp + 1 else progress.lastEp
}

// ── Kafelek: zaokrąglony plakat + nazwa anime pod spodem ──────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryTile(
    series:    AnimeSeriesInfo,
    imageUrl:  String?,
    modifier:  Modifier = Modifier,
    radius:    Int = 16,
    showTitle: Boolean = false,
    onLongClick: (() -> Unit)? = null,   // przytrzymanie → picker okładek
    onClick:   () -> Unit
) {
    val shape = RoundedCornerShape(radius.dp)
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(shape)
                .background(ColorSurface)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model              = File(imageUrl),
                    contentDescription = series.name,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.fillMaxSize()
                )
            } else {
                ShimmerPlaceholder(modifier = Modifier.fillMaxSize(), shape = shape)
            }
        }
        if (showTitle) {
            Text(
                text       = series.name,
                color      = ColorTextMuted,
                fontSize   = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                minLines   = 2,
                maxLines   = 2,
                overflow   = TextOverflow.Ellipsis,
                textAlign  = TextAlign.Center,
                modifier   = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp)
                    .clickable(onClick = onClick)
            )
        }
    }
}

/** Wariant bez wagi — stała proporcja plakatu (do siatek wyników). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryPoster(
    series:    AnimeSeriesInfo,
    imageUrl:  String?,
    modifier:  Modifier = Modifier,
    radius:    Int = 16,
    onLongClick: (() -> Unit)? = null,   // przytrzymanie → picker okładek
    onClick:   () -> Unit
) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(ColorSurface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model              = File(imageUrl),
                contentDescription = series.name,
                contentScale       = ContentScale.Crop,
                modifier           = Modifier.fillMaxSize()
            )
        } else {
            ShimmerPlaceholder(modifier = Modifier.fillMaxSize(), shape = shape)
        }
    }
}

// ── Losowy kolaż Biblioteki ───────────────────────────────────────────────────
//
//  Wzory (jak nieregularny kolaż z makiety):
//   0: [ duży ][ mały / mały ]        (3 kafle)
//   1: [ mały / mały ][ duży ]        (3 kafle, lustro)
//   2: [ kafel ][ kafel ]             (2 równe)
//   3: [ wysoki / niski ][ niski / wysoki ]  (4 kafle, schodki)
//   4: [ szeroki kafel na całość ]    (1 kafel, landscape)
//
//  Kolejność wzorów losowana DETERMINISTYCZNIE (seed z biblioteki), więc układ
//  nie skacze przy przewijaniu, ale wygląda losowo i może się czasem powtórzyć.

data class CollageGroup(val items: List<AnimeSeriesInfo>, val variant: Int)

fun buildCollagePlan(series: List<AnimeSeriesInfo>): List<CollageGroup> {
    if (series.isEmpty()) return emptyList()
    val rnd = Random(series.size * 31 + series.first().name.hashCode())
    val out = mutableListOf<CollageGroup>()
    var i = 0
    var lastVariant = -1
    while (i < series.size) {
        val remaining  = series.size - i
        val candidates = buildList {
            if (remaining >= 3) { add(0); add(1); add(0); add(1) }  // częstsze
            if (remaining >= 2) add(2)
            if (remaining >= 4) { add(3); add(3) }
            add(4)
        }.filter { it != lastVariant }.ifEmpty { listOf(4) }
        val v    = candidates.random(rnd)
        val take = when (v) { 0, 1 -> 3; 2 -> 2; 3 -> 4; else -> 1 }
        out += CollageGroup(series.subList(i, i + take).toList(), v)
        lastVariant = v
        i += take
    }
    return out
}

@Composable
fun GalleryCollageBlock(
    group:      CollageGroup,
    imageUrls:  Map<String, String?>,
    onClick:    (String) -> Unit,
    modifier:   Modifier = Modifier,
    compact:    Boolean = false,
    showTitles: Boolean = false,    // nazwy pod kaflami — tylko w zakładce Szukaj
    wideBanners: Map<String, String?> = emptyMap(),      // szerokie banery (wariant 4)
    onRequestWideBanner: (String) -> Unit = {},          // lazy fetch banera dla kafla 2×
    onLongPress: (String) -> Unit = {},                  // przytrzymanie plakatu → picker
    onLongPressWide: (String) -> Unit = {}               // przytrzymanie szerokiego kafla
) {
    val items = group.items
    val h     = (if (compact) 236 else 268) + (if (showTitles) 62 else 0)

    @Composable
    fun RowScope.T(s: AnimeSeriesInfo, w: Float, r: Int = 16) = GalleryTile(
        series      = s,
        imageUrl    = imageUrls[s.name],
        radius      = r,
        showTitle   = showTitles,
        modifier    = Modifier.weight(w).fillMaxHeight(),
        onLongClick = { onLongPress(s.name) },
        onClick     = { onClick(s.name) }
    )

    @Composable
    fun ColumnScope.T(s: AnimeSeriesInfo, w: Float, r: Int = 14) = GalleryTile(
        series      = s,
        imageUrl    = imageUrls[s.name],
        radius      = r,
        showTitle   = showTitles,
        modifier    = Modifier.weight(w).fillMaxWidth(),
        onLongClick = { onLongPress(s.name) },
        onClick     = { onClick(s.name) }
    )

    when (group.variant) {
        0, 1 -> Row(
            modifier              = modifier.fillMaxWidth().height(h.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            @Composable fun Big()   { items.getOrNull(0)?.let { T(it, 1.45f, 18) } }
            @Composable fun Small() {
                Column(
                    modifier            = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.getOrNull(1)?.let { T(it, 1f) }
                    items.getOrNull(2)?.let { T(it, 1f) }
                }
            }
            if (group.variant == 0) { Big(); Small() } else { Small(); Big() }
        }

        2 -> Row(
            modifier              = modifier.fillMaxWidth().height(h.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.getOrNull(0)?.let { T(it, 1f, 18) }
            items.getOrNull(1)?.let { T(it, 1f, 18) }
        }

        3 -> Row(
            modifier              = modifier.fillMaxWidth().height((h + 34).dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier            = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.getOrNull(0)?.let { T(it, 1.35f) }
                items.getOrNull(1)?.let { T(it, 1f) }
            }
            Column(
                modifier            = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.getOrNull(2)?.let { T(it, 1f) }
                items.getOrNull(3)?.let { T(it, 1.35f) }
            }
        }

        // Szeroki kafel na całą szerokość (2 kratki) — landscape, więc zamiast
        // pionowego plakatu używa szerokiego banera (jak karty "Kontynuuj").
        // Plakat zostaje jako fallback, dopóki baner się nie pobierze / gdy go brak.
        else -> Row(modifier = modifier.fillMaxWidth().height((if (compact) 170 else 208).dp)) {
            items.getOrNull(0)?.let { s ->
                val hasBanner = wideBanners.containsKey(s.name)
                LaunchedEffect(s.name, hasBanner) {
                    if (!hasBanner) onRequestWideBanner(s.name)
                }
                GalleryTile(
                    series      = s,
                    imageUrl    = wideBanners[s.name] ?: imageUrls[s.name],
                    radius      = 18,
                    showTitle   = showTitles,
                    modifier    = Modifier.weight(1f).fillMaxHeight(),
                    onLongClick = { onLongPressWide(s.name) },
                    onClick     = { onClick(s.name) }
                )
            }
        }
    }
}

// ── Karta "Kontynuuj" — pozioma, do przewijanego rzędu ───────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryContinueCard(
    series:       AnimeSeriesInfo,
    bannerUrl:    String?,     // grafika z wybranego źródła (priorytet)
    imageUrl:     String?,     // lokalny plakat (fallback)
    progress:     Float,
    epNumber:     Int,
    remainingMin: Int,         // 0 = nieznane → bez "zostało"
    onClick:      () -> Unit,
    onPickImage:  () -> Unit = {}
) {
    Column(modifier = Modifier.width(244.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9.5f)
                .clip(RoundedCornerShape(16.dp))
                .background(ColorSurface2)
                .combinedClickable(onClick = onClick, onLongClick = onPickImage)
        ) {
            val model: Any? = bannerUrl?.let { if (it.startsWith("http")) it else File(it) }
                ?: imageUrl?.let { File(it) }
            if (model != null) {
                AsyncImage(
                    model              = model,
                    contentDescription = series.name,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.fillMaxSize()
                )
            } else {
                ShimmerPlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    shape    = RoundedCornerShape(16.dp)
                )
            }

            // Scrim + plakietka odtwarzania + numer odcinka
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1.00f to Color.Black.copy(alpha = 0.62f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 11.dp, end = 11.dp, bottom = 11.dp)
                    .fillMaxWidth()
            ) {
                val titleSize = if (series.name.length <= 22) 20 else 16
                Text(
                    text       = series.name,
                    color      = Color.White,
                    fontFamily = CormorantSerif,
                    fontStyle  = FontStyle.Italic,
                    fontWeight = FontWeight.SemiBold,
                    fontSize   = titleSize.sp,
                    lineHeight = (titleSize + 2).sp,
                    maxLines   = 2,
                    overflow   = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text       = buildString {
                        append("Odcinek $epNumber")
                        if (remainingMin > 0) append(" · zostało $remainingMin min")
                    },
                    color      = Color.White.copy(alpha = 0.72f),
                    fontSize   = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (progress > 0f) {
                ProgressBarThin(
                    progress      = progress,
                    height        = 3.dp,
                    trackColor    = Color.Black.copy(alpha = 0.4f),
                    progressColor = ColorAccent,
                    modifier      = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                )
            }
        }
    }
}
