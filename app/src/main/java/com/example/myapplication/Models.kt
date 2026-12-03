package com.example.myapplication

import android.net.Uri

// ── API models ────────────────────────────────────────────────────────────────

data class AnimeSeriesInfo(
    val name: String,
    val episodeCount: Int
)

data class SeasonInfo(
    val name: String,
    val episodes: List<String>
)

// Flatten seasons into the ordered relative-path list the rest of the app indexes by.
// The ORDER here is load-bearing: watch progress is keyed by an episode's position in
// this list, so the same seasons must always flatten the same way.
fun List<SeasonInfo>.toEpisodeFiles(): List<String> =
    flatMap { s -> s.episodes.map { ep -> if (s.name.isEmpty()) ep else "${s.name}/$ep" } }

// ── Jikan / MAL models ────────────────────────────────────────────────────────

data class JikanAnimeInfo(
    val malId: Int,
    val title: String,
    val titleEnglish: String?,
    val score: Double?,
    val synopsis: String?,
    val genres: List<String>,
    val status: String?,
    val episodes: Int?,
    val imageUrl: String?,
    val year: Int? = null,
    // Japanese title + synonyms — lets the library search find a series by any name.
    val altTitles: List<String> = emptyList()
)

// ── Progress / Firestore models ───────────────────────────────────────────────

data class EpisodeProgress(
    val time: Double = 0.0,
    val duration: Double = 0.0,
    val watched: Boolean = false
) {
    val percentWatched: Float
        get() = if (duration > 0.0) (time / duration).toFloat().coerceIn(0f, 1f) else 0f
}

data class SeriesProgress(
    val lastEp: Int = 0,
    val episodes: Map<String, EpisodeProgress> = emptyMap()
)

data class AppProgress(
    val lastSeries: String = "",
    val series: Map<String, SeriesProgress> = emptyMap()
)

// ── Download state ────────────────────────────────────────────────────────────

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(
        val progress: Float,            // 0f–1f
        val bytesPerSec: Long = 0L,     // 0 = unknown
        val etaSeconds: Long = -1L      // -1 = unknown
    ) : DownloadState()
    data class Paused(val progress: Float) : DownloadState()        // 0f–1f, frozen at pause
    object Done : DownloadState()
    data class Error(val message: String) : DownloadState()
}

// Active (in-flight) download surfaced on the Downloads screen.
data class ActiveDownload(
    val seriesName: String,
    val filename: String,
    val progress: Float,
    val bytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L
)

// ── UI state ──────────────────────────────────────────────────────────────────

data class EpisodeUiState(
    val index: Int,
    val filename: String,       // full relative path: "Sezon 1/ep.mp4" or just "ep.mp4"
    val displayName: String,
    val seasonName: String,     // "Sezon 1" or "" for flat structure
    val progress: EpisodeProgress,
    val downloadState: DownloadState,
    val isDownloaded: Boolean
)

// ── Screen-level UI states ────────────────────────────────────────────────────

data class SeriesScreenState(
    val series: List<AnimeSeriesInfo> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

data class EpisodesScreenState(
    val episodes: List<EpisodeUiState> = emptyList(),
    val seasons: List<String> = emptyList(),
    val selectedSeason: String = "",
    val isLoading: Boolean = false,
    val error: String? = null
)

data class PlayerState(
    val seriesName: String = "",
    val episodeIndex: Int = 0,
    val episodeFilename: String = "",
    val mediaUri: Uri = Uri.EMPTY,
    val startPositionMs: Long = 0L,
    val totalEpisodes: Int = 0
)

data class BookmarkUiState(
    val bookmarks: List<Pair<String, JikanAnimeInfo?>> = emptyList()
)

sealed class JikanLinkState {
    object Idle      : JikanLinkState()
    object Searching : JikanLinkState()
    data class Results(val results: List<JikanAnimeInfo>) : JikanLinkState()
    data class Linked(val info: JikanAnimeInfo)           : JikanLinkState()
    data class Error(val message: String)                 : JikanLinkState()
}

// ── Episode segments (intro / outro / credits from MKV chapters) ──────────────

data class EpisodeSegment(val start: Double, val end: Double)

data class EpisodeSegments(
    val intro:    EpisodeSegment? = null,
    val opening:  EpisodeSegment? = null,
    val outro:    EpisodeSegment? = null,
    val ending:   EpisodeSegment? = null,
    val credits:  EpisodeSegment? = null,
    val prologue: EpisodeSegment? = null,
    val epilogue: EpisodeSegment? = null
)

fun EpisodeSegments.activeAt(posSec: Double): Pair<String, EpisodeSegment>? = when {
    prologue != null && posSec >= prologue.start && posSec < prologue.end -> "prologue" to prologue
    intro    != null && posSec >= intro.start    && posSec < intro.end    -> "intro"    to intro
    opening  != null && posSec >= opening.start  && posSec < opening.end  -> "opening"  to opening
    outro    != null && posSec >= outro.start    && posSec < outro.end    -> "outro"    to outro
    ending   != null && posSec >= ending.start   && posSec < ending.end   -> "ending"   to ending
    credits  != null && posSec >= credits.start  && posSec < credits.end  -> "credits"  to credits
    epilogue != null && posSec >= epilogue.start && posSec < epilogue.end -> "epilogue" to epilogue
    else -> null
}
