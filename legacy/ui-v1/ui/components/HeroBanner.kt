package com.example.myapplication.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.JikanAnimeInfo
import com.example.myapplication.SeriesProgress
import com.example.myapplication.ui.BrandGradient
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.ColorBackground
import com.example.myapplication.ui.ColorOnAccent
import com.example.myapplication.ui.ColorTextMuted
import java.io.File

@Composable
fun HeroBanner(
    series: AnimeSeriesInfo,
    backdropPath: String?,
    info: JikanAnimeInfo?,
    progress: SeriesProgress?,
    onPlay: (Int) -> Unit,
    onMoreInfo: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(470.dp)
    ) {
        if (backdropPath != null) {
            AsyncImage(
                model              = File(backdropPath),
                contentDescription = series.name,
                contentScale       = ContentScale.Crop,
                alignment          = Alignment.TopCenter,
                modifier           = Modifier.fillMaxSize()
            )
        } else {
            ShimmerPlaceholder(
                modifier = Modifier.fillMaxSize(),
                shape    = RoundedCornerShape(0.dp)
            )
        }

        // Scrim fades into screen background, not pure black (preview: .a-hero .scrim)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.30f),
                        0.40f to Color.Transparent,
                        0.74f to ColorBackground.copy(alpha = 0.55f),
                        1.00f to ColorBackground
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            // Title (preview: .a-hero h2 — 36px/700, tight leading)
            Text(
                text          = series.name,
                fontSize      = 36.sp,
                lineHeight    = 38.sp,
                fontWeight    = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                color         = Color.White,
                maxLines      = 2,
                overflow      = TextOverflow.Ellipsis
            )

            // Meta row (preview: .a-meta — ★ 8.4 · 24 odc. · Akcja)
            Spacer(Modifier.height(12.dp))
            val metaParts = buildList {
                info?.score?.let { add("★ %.1f".format(it)) }
                add("${series.episodeCount} eps")
                info?.genres?.firstOrNull()?.let { add(it) }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                metaParts.forEachIndexed { i, part ->
                    if (i > 0) {
                        Box(
                            Modifier
                                .size(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF71757F))
                        )
                    }
                    Text(
                        text       = part,
                        color      = if (part.startsWith("★")) Color(0xFFFFC53D) else ColorTextMuted,
                        fontSize   = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            val nextEpIndex = nextEpisodeIndex(progress)
            val playLabel   = if (nextEpIndex > 0) "Play EP ${nextEpIndex + 1}" else "Play"

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                // Orange gradient play button
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BrandGradient)
                        .clickable { onPlay(nextEpIndex) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null,
                        tint = ColorOnAccent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(playLabel, color = ColorOnAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                }

                // Glass ghost button
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onMoreInfo),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Text("Episodes", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }

            val currentEpPct = progress?.episodes?.get(progress.lastEp.toString())?.percentWatched ?: 0f
            if (currentEpPct > 0f) {
                Spacer(Modifier.height(14.dp))
                ProgressBarThin(
                    progress = currentEpPct,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun nextEpisodeIndex(progress: SeriesProgress?): Int {
    if (progress == null) return 0
    val ep = progress.episodes[progress.lastEp.toString()]
    return if (ep?.watched == true) progress.lastEp + 1 else progress.lastEp
}
