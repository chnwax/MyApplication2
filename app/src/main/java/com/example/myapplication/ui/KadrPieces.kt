@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.DownloadState
import com.example.myapplication.EpisodeProgress
import com.example.myapplication.EpisodeUiState
import com.example.myapplication.SeasonInfo
import com.example.myapplication.SeriesProgress
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

// ═════════════════════════════════════════════════════════════════════════════
//  KADR — elementy specyficzne dla aplikacji
// ═════════════════════════════════════════════════════════════════════════════

// ── Język ─────────────────────────────────────────────────────────────────────

fun plEpisodes(n: Int): String = when {
    n == 1 -> "odcinek"
    n % 100 in 12..14 -> "odcinków"
    n % 10 in 2..4 -> "odcinki"
    else -> "odcinków"
}

fun plSeries(n: Int): String = when {
    n == 1 -> "seria"
    n % 100 in 12..14 -> "serii"
    n % 10 in 2..4 -> "serie"
    else -> "serii"
}

fun plResults(n: Int): String = when {
    n == 1 -> "wynik"
    n % 100 in 12..14 -> "wyników"
    n % 10 in 2..4 -> "wyniki"
    else -> "wyników"
}

/** „dziś 21:40", „wczoraj 23:05", „3 dni temu", „14.08". */
fun relativeTimePl(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0L) return "—"
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    fun day(c: Calendar) = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    val diffDays = day(today) - day(cal)
    val hhmm = "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    return when {
        diffDays == 0 -> "dziś $hhmm"
        diffDays == 1 -> "wczoraj $hhmm"
        diffDays in 2..6 -> "$diffDays dni temu"
        diffDays in 7..13 -> "tydzień temu"
        diffDays in 14..30 -> "${diffDays / 7} tyg. temu"
        else -> "%02d.%02d".format(cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1)
    }
}

/** Numer odcinka do wznowienia: ostatni, a jeśli obejrzany — następny. */
fun nextEpisodeIndex(sp: SeriesProgress?): Int {
    if (sp == null) return 0
    val ep = sp.episodes[sp.lastEp.toString()]
    return if (ep?.watched == true) sp.lastEp + 1 else sp.lastEp
}

/**
 * Nazwa sezonu, do którego należy odcinek o globalnym numerze [epIndex].
 * Kolejność sezonów jest ta sama, którą indeksuje postęp oglądania.
 */
fun seasonOfEpisode(seasons: List<SeasonInfo>, epIndex: Int): String? {
    var offset = 0
    for (season in seasons) {
        if (epIndex < offset + season.episodes.size) return season.name.ifBlank { null }
        offset += season.episodes.size
    }
    return null
}

/** Ile minut zostało do końca odcinka (0 = nie wiadomo). */
fun remainingMinutes(ep: EpisodeProgress?): Int {
    if (ep == null || ep.duration <= 0.0) return 0
    return ((ep.duration - ep.time) / 60.0).toInt().coerceAtLeast(0)
}

fun formatMinutes(sec: Double): String =
    if (sec <= 0.0) "—" else "${(sec / 60.0).roundToInt()} MIN"

// ── Stan serii w bibliotece ───────────────────────────────────────────────────

enum class WatchStatus(val label: String) {
    ALL("Wszystko"),
    IN_PROGRESS("W toku"),
    UNSEEN("Nietknięte"),
    DONE("Skończone"),
    DOWNLOADED("Pobrane")
}

/** Pełny stan oglądania serii wyliczony z postępu. */
data class SeriesStat(
    val watched: Int,
    val total: Int,
    val started: Boolean,
    val finished: Boolean,
    val fraction: Float,
    val lastEpIndex: Int
)

fun seriesStat(info: AnimeSeriesInfo, sp: SeriesProgress?): SeriesStat {
    val total   = info.episodeCount.coerceAtLeast(0)
    val eps     = realEpisodes(sp, total)
    val watched = eps.count { it.value.watched }
    val touched = eps.any { it.value.watched || it.value.time > 0.0 }
    val done    = total > 0 && watched >= total
    return SeriesStat(
        watched     = watched,
        total       = total,
        started     = touched,
        finished    = done,
        fraction    = if (total > 0) (watched.toFloat() / total).coerceIn(0f, 1f) else 0f,
        lastEpIndex = sp?.lastEp ?: 0
    )
}

/**
 * Wpisy postępu tylko dla odcinków, które seria naprawdę ma. W danych potrafi
 * wisieć „duch" — np. wpis dla indeksu 9 przy trzech filmach, zaczęty na
 * sekundę — i bez tego filtra skończona seria wracałaby do „W toku".
 * Przy nieznanej liczbie odcinków (0) nie ma czego odciąć.
 */
fun realEpisodes(sp: SeriesProgress?, episodeCount: Int): Map<String, EpisodeProgress> {
    val eps = sp?.episodes.orEmpty()
    if (episodeCount <= 0) return eps
    return eps.filterKeys { k -> k.toIntOrNull()?.let { it in 0 until episodeCount } == true }
}

// ── Wiersz indeksu (Zbiór — widok listy) ──────────────────────────────────────

/**
 * Pozycja biblioteki w formie wiersza indeksu: numer porządkowy MONO, tytuł
 * dużym cienkim krojem, metadane MONO, mały kadr plakatu przy prawej krawędzi
 * i szyna postępu na dolnej linii. Gęste — na ekranie mieści się 7–8 pozycji.
 */
@Composable
fun SeriesIndexRow(
    index: Int,
    series: AnimeSeriesInfo,
    posterPath: String?,
    stat: SeriesStat,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null
) {
    val active = stat.started && !stat.finished
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .kClickable(onLongClick = onLongClick, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Krawędź stanu — akcent tylko dla serii w toku.
            Box(
                Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(if (active) ColorAccent else Color.Transparent)
            )
            Spacer(Modifier.width(K.gutter - 2.dp))
            Text(
                text     = "%02d".format(index + 1),
                style    = T.meta,
                color    = if (active) ColorAccent else ColorTextMuted.copy(alpha = 0.7f),
                modifier = Modifier.width(24.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = K.s3)
            ) {
                Text(
                    text     = series.name,
                    style    = T.title,
                    color    = if (stat.finished) ColorWatched else ColorTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text  = buildString {
                            if (stat.total > 0) append("${stat.watched}/${stat.total}")
                            else append("${series.episodeCount}")
                            append(" ODC")
                        },
                        style = T.meta,
                        color = ColorTextMuted
                    )
                    if (active) {
                        Spacer(Modifier.width(K.s2))
                        Text("·", style = T.meta, color = ColorTextMuted)
                        Spacer(Modifier.width(K.s2))
                        Text("ODC ${stat.lastEpIndex + 1}", style = T.meta, color = ColorAccent)
                    } else if (stat.finished) {
                        Spacer(Modifier.width(K.s2))
                        Text("·", style = T.meta, color = ColorTextMuted)
                        Spacer(Modifier.width(K.s2))
                        Text("SKOŃCZONE", style = T.meta, color = ColorWatched)
                    }
                }
            }
            if (onPlay != null && active) {
                KIconButton(
                    icon               = Icons.Filled.PlayArrow,
                    contentDescription = "Wznów ${series.name}",
                    tint               = ColorAccent,
                    size               = 44.dp,
                    iconSize           = 22.dp,
                    onClick            = onPlay
                )
            }
            Art(
                path               = posterPath,
                contentDescription = null,
                dimmed             = stat.finished,
                modifier           = Modifier
                    .padding(vertical = 10.dp)
                    .width(44.dp)
                    .fillMaxHeight()
            )
            Spacer(Modifier.width(K.gutter))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(ColorHairline)) {
            if (stat.fraction > 0f && !stat.finished) {
                Box(
                    Modifier
                        .fillMaxWidth(stat.fraction)
                        .fillMaxHeight()
                        .background(ColorAccent)
                )
            }
        }
    }
}

// ── Kafel siatki (Zbiór — widok kadrów) ───────────────────────────────────────

@Composable
fun PosterTile(
    series: AnimeSeriesInfo,
    posterPath: String?,
    stat: SeriesStat,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(modifier = modifier.kClickableScale(onLongClick = onLongClick, onClick = onClick)) {
        Box {
            Art(
                path               = posterPath,
                contentDescription = series.name,
                dimmed             = stat.finished,
                modifier           = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
            )
            if (stat.fraction > 0f) {
                ProgressRail(
                    progress   = stat.fraction,
                    modifier   = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                    height     = 2.dp,
                    trackColor = Color.Black.copy(alpha = 0.45f)
                )
            }
            if (stat.finished) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(18.dp)
                        .background(ColorBackground.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Check, null, tint = ColorWatched, modifier = Modifier.size(12.dp))
                }
            } else if (stat.started) {
                // Seria w toku: na okładce widać, na którym odcinku się stoi.
                Text(
                    text     = "ODC ${"%02d".format(stat.lastEpIndex + 1)}",
                    style    = T.meta.copy(fontSize = 10.sp),
                    color    = ColorAccent,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(ColorBackground.copy(alpha = 0.82f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(K.s2))
        Text(
            text     = series.name,
            style    = T.titleSmall,
            color    = if (stat.finished) ColorWatched else ColorTextPrimary,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text  = if (stat.total > 0) "${stat.watched}/${stat.total}" else "${series.episodeCount}",
            style = T.meta,
            color = ColorTextMuted
        )
    }
}

// ── Karta „w toku" (Teraz) ────────────────────────────────────────────────────

/**
 * Kadr 16:9 z tytułem wpisanym w dolną krawędź obrazu i szyną postępu leżącą
 * dokładnie na tej krawędzi. Metadane MONO nad tytułem.
 */
@Composable
fun ContinueCard(
    title: String,
    artPath: String?,
    epNumber: Int,
    seasonName: String?,
    progress: Float,
    remainingMin: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(modifier = modifier.width(248.dp).kClickableScale(onLongClick = onLongClick, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            Art(
                path               = artPath,
                contentDescription = title,
                modifier           = Modifier.fillMaxSize()
            )
            InkWash(height = 74.dp, color = Color.Black, strength = 0.82f)
            Text(
                text     = title,
                style    = T.titleSmall,
                color    = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = K.s3)
                    .padding(bottom = 10.dp)
            )
            ProgressRail(
                progress   = progress,
                modifier   = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                height     = 2.dp,
                trackColor = Color.White.copy(alpha = 0.18f)
            )
        }
        Spacer(Modifier.height(K.s2))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ODC ${"%02d".format(epNumber)}", style = T.meta, color = ColorAccent)
            if (!seasonName.isNullOrBlank()) {
                Spacer(Modifier.width(K.s2))
                Text(
                    text     = seasonName.uppercase(),
                    style    = T.meta,
                    color    = ColorTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(Modifier.weight(1f))
            if (remainingMin > 0) {
                Text("$remainingMin MIN", style = T.meta, color = ColorTextMuted)
            }
        }
    }
}

// ── Wiersz historii ───────────────────────────────────────────────────────────

/**
 * Wiersz historii. Z plakatem (`posterPath`) jest wyższy i numer odcinka
 * schodzi do metadanych — seria rozpoznawana jest po okładce, nie po tytule.
 */
@Composable
fun HistoryRow(
    title: String,
    epNumber: Int,
    whenLabel: String,
    progress: Float,
    watched: Boolean,
    modifier: Modifier = Modifier,
    posterPath: String? = null,
    showPoster: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (showPoster) 76.dp else K.rowDense)
                .kClickable(onLongClick = onLongClick, onClick = onClick)
                .padding(horizontal = K.gutter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showPoster) {
                Box(Modifier.width(40.dp).aspectRatio(2f / 3f)) {
                    Art(
                        path               = posterPath,
                        contentDescription = null,
                        dimmed             = watched,
                        modifier           = Modifier.fillMaxSize()
                    )
                    if (!watched && progress > 0f) {
                        ProgressRail(
                            progress   = progress,
                            modifier   = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                            height     = 2.dp,
                            trackColor = Color.Black.copy(alpha = 0.5f)
                        )
                    }
                }
                Spacer(Modifier.width(K.s4))
            } else {
                Text(
                    text     = "%02d".format(epNumber),
                    style    = T.num,
                    color    = if (watched) ColorWatched else ColorAccent,
                    modifier = Modifier.width(30.dp)
                )
            }
            Column(Modifier.weight(1f).padding(end = K.s3)) {
                Text(
                    text     = title,
                    style    = T.titleSmall,
                    color    = if (watched) ColorWatched else ColorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showPoster) {
                        Text(
                            "ODC ${"%02d".format(epNumber)}",
                            style = T.meta,
                            color = if (watched) ColorWatched else ColorAccent
                        )
                        Spacer(Modifier.width(K.s2))
                        Text("·", style = T.meta, color = ColorTextMuted)
                        Spacer(Modifier.width(K.s2))
                    }
                    Text(
                        text  = if (watched) "OBEJRZANY" else "${(progress * 100).toInt()}%",
                        style = T.meta,
                        color = ColorTextMuted
                    )
                }
            }
            Text(whenLabel.uppercase(), style = T.meta, color = ColorTextMuted)
        }
        Hairline(Modifier.padding(start = K.gutter))
    }
}

// ── Wiersz odcinka ────────────────────────────────────────────────────────────

/** Wysokość wiersza odcinka — kadr 16:9 musi być rozpoznawalny po obrazku. */
private val EP_ROW = 82.dp

/**
 * Wiersz odcinka: duży kadr 16:9 z numerem wpisanym w róg i postępem leżącym
 * na dolnej krawędzi obrazu, obok tytuł (do dwóch linii) i stan. Odcinek
 * rozpoznaje się po klatce, nie po numerze. Bieżący ma akcentową krawędź
 * i podświetlone tło; pozostałe wiersze są przezroczyste, żeby spod listy
 * przebijała poświata serii.
 *
 * Przeciągnięcie w lewo uruchamia szybką akcję pobierania; przycisk pobierania
 * zostaje widoczny, bo gest nie może być jedyną drogą do funkcji.
 */
@Composable
fun EpisodeRow(
    episode: EpisodeUiState,
    thumbPath: String?,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    showSeason: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val watched = episode.progress.watched
    val pct     = episode.progress.percentWatched
    val density = LocalDensity.current
    val haptics = rememberHaptics()

    var dragX by remember { mutableFloatStateOf(0f) }
    val threshold = with(density) { 76.dp.toPx() }
    val offsetX by animateFloatAsState(dragX, tween(K.EXIT, easing = K.EaseOut), label = "epSwipe")

    Box(modifier = modifier.fillMaxWidth()) {
        // Warstwa akcji odsłaniana przez przeciągnięcie w lewo.
        val swipeLabel = when {
            episode.isDownloaded -> null                                   // nic do zrobienia
            episode.downloadState is DownloadState.Downloading -> "PAUZA"
            episode.downloadState is DownloadState.Paused      -> "WZNÓW"
            else -> "POBIERZ"
        }
        // Warstwa istnieje tylko w trakcie gestu — wiersz jest przezroczysty,
        // więc w spoczynku przebijałaby spod niego.
        if (swipeLabel != null && offsetX < -0.5f) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EP_ROW)
                    .background(ColorAccentSoft)
                    .padding(end = K.gutter),
                horizontalArrangement = Arrangement.End,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Text(swipeLabel, style = T.meta, color = ColorAccent)
            }
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .fillMaxWidth()
                .background(
                    when {
                        // W trakcie gestu wiersz musi być pełny, inaczej przez
                        // niego prześwituje warstwa „POBIERZ".
                        offsetX < -0.5f -> if (isCurrent) ColorElevated else ColorBackground
                        isCurrent       -> ColorElevated.copy(alpha = 0.78f)
                        else            -> Color.Transparent
                    }
                )
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragX = (dragX + delta).coerceIn(-140f, 0f)
                    },
                    enabled = swipeLabel != null,
                    onDragStopped = {
                        if (abs(dragX) > threshold) {
                            haptics.confirm()
                            when {
                                episode.downloadState is DownloadState.Downloading -> onPause()
                                episode.downloadState is DownloadState.Paused      -> onResume()
                                else -> onDownload()
                            }
                        }
                        dragX = 0f
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EP_ROW)
                    .kClickable(onLongClick = onLongClick, onClick = onClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(if (isCurrent) ColorAccent else Color.Transparent)
                )
                Spacer(Modifier.width(K.gutter - 2.dp))
                Box(Modifier.width(116.dp).aspectRatio(16f / 9f)) {
                    Art(
                        path               = thumbPath,
                        contentDescription = null,
                        dimmed             = watched && !isCurrent,
                        modifier           = Modifier.fillMaxSize()
                    )
                    if (isCurrent) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow, null,
                                tint = ColorAccent, modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    // Numer wpisany w róg klatki — na ciemnej płytce, żeby był
                    // czytelny na każdym obrazie.
                    Text(
                        text     = "%02d".format(episode.index + 1),
                        style    = T.meta.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)),
                        color    = if (isCurrent) ColorAccent else Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                    if (watched) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                                .background(Color.Black.copy(alpha = 0.62f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Check, null, tint = ColorWatched, modifier = Modifier.size(11.dp))
                        }
                    } else if (pct > 0f) {
                        ProgressRail(
                            progress   = pct,
                            modifier   = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                            height     = 3.dp,
                            trackColor = Color.Black.copy(alpha = 0.5f)
                        )
                    }
                }
                Spacer(Modifier.width(K.s3))
                Column(Modifier.weight(1f)) {
                    Text(
                        text     = episode.displayName,
                        style    = T.titleSmall,
                        color    = if (watched && !isCurrent) ColorWatched else ColorTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val minutes = (episode.progress.duration / 60.0).toInt()
                        val stateLabel = when {
                            isCurrent          -> "TERAZ"
                            watched            -> "OBEJRZANY"
                            pct > 0f           -> "${(pct * 100).toInt()}%"
                            minutes > 0        -> "$minutes MIN"
                            else               -> null
                        }
                        if (stateLabel != null) {
                            Text(
                                text  = stateLabel,
                                style = T.meta,
                                color = when {
                                    isCurrent -> ColorAccent
                                    watched   -> ColorWatched
                                    else      -> ColorTextMuted
                                }
                            )
                        }
                        if (minutes > 0 && stateLabel != null && stateLabel != "$minutes MIN") {
                            Spacer(Modifier.width(K.s2))
                            Text("·", style = T.meta, color = ColorTextMuted)
                            Spacer(Modifier.width(K.s2))
                            Text("$minutes MIN", style = T.meta, color = ColorTextMuted)
                        }
                        if (showSeason && episode.seasonName.isNotEmpty()) {
                            if (stateLabel != null) {
                                Spacer(Modifier.width(K.s2))
                                Text("·", style = T.meta, color = ColorTextMuted)
                                Spacer(Modifier.width(K.s2))
                            }
                            Text(
                                text     = episode.seasonName.uppercase(),
                                style    = T.meta,
                                color    = ColorTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                EpisodeDownloadControl(
                    state        = episode.downloadState,
                    isDownloaded = episode.isDownloaded,
                    onDownload   = onDownload,
                    onPause      = onPause,
                    onResume     = onResume,
                    onCancel     = onCancel
                )
                Spacer(Modifier.width(K.s2))
            }
            // Postęp leży już na kadrze — tu zostaje sam włosek.
            Hairline(Modifier.padding(start = K.gutter))
        }
    }
}

@Composable
private fun EpisodeDownloadControl(
    state: DownloadState,
    isDownloaded: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    when {
        isDownloaded && state !is DownloadState.Downloading && state !is DownloadState.Paused ->
            Box(Modifier.size(K.touch), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.DownloadDone, "Pobrany",
                    tint = ColorGoodGreen, modifier = Modifier.size(17.dp)
                )
            }

        state is DownloadState.Downloading -> Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.bytesPerSec > 0) {
                Text(formatSpeed(state.bytesPerSec), style = T.meta, color = ColorTextMuted)
                Spacer(Modifier.width(K.s2))
            }
            DownloadRing(state.progress, ColorAccent, Icons.Filled.Pause, "Pauza", onPause)
            KIconButton(Icons.Filled.Close, "Anuluj", size = 38.dp, iconSize = 15.dp,
                tint = ColorTextMuted, onClick = onCancel)
        }

        state is DownloadState.Paused -> Row(verticalAlignment = Alignment.CenterVertically) {
            DownloadRing(state.progress, ColorTextMuted, Icons.Filled.PlayArrow, "Wznów", onResume)
            KIconButton(Icons.Filled.Close, "Anuluj", size = 38.dp, iconSize = 15.dp,
                tint = ColorTextMuted, onClick = onCancel)
        }

        else -> KIconButton(
            icon               = Icons.Filled.Download,
            contentDescription = "Pobierz",
            size               = K.touch,
            iconSize           = 17.dp,
            tint               = if (state is DownloadState.Error) ColorError else ColorTextMuted.copy(alpha = 0.75f),
            onClick            = onDownload
        )
    }
}

@Composable
private fun DownloadRing(
    progress: Float,
    ringColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    Box(
        modifier         = Modifier.size(K.touch).kClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress    = { progress },
            modifier    = Modifier.size(26.dp),
            color       = ringColor,
            trackColor  = ColorHairline,
            strokeWidth = 1.5.dp
        )
        Icon(icon, desc, tint = ColorTextPrimary, modifier = Modifier.size(12.dp))
    }
}

fun formatSpeed(bytesPerSec: Long): String {
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.1f MB/S".format(mb) else "%.0f KB/S".format(bytesPerSec / 1024.0)
}

fun formatEta(seconds: Long): String = when {
    seconds >= 3600 -> "%dH %dM".format(seconds / 3600, (seconds % 3600) / 60)
    seconds >= 60   -> "%dM %02dS".format(seconds / 60, seconds % 60)
    else            -> "${seconds}S"
}

// ── Nagłówek ekranu ───────────────────────────────────────────────────────────

/**
 * Nagłówek podstrony: mała etykieta MONO + wielki cienki tytuł + akcje.
 * Nie jest to pasek — nie ma tła i nie przykleja się do góry.
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    actions: (@Composable () -> Unit)? = null
) {
    Row(
        modifier          = modifier.fillMaxWidth().padding(horizontal = K.gutter),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(eyebrow.uppercase(), style = T.label, color = ColorAccent)
                Spacer(Modifier.height(K.s2))
            }
            Text(title, style = T.display, color = ColorTextPrimary)
        }
        if (actions != null) {
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(K.s1)
            ) { actions() }
        }
    }
}
