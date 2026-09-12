package com.example.myapplication.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.myapplication.AnimeSeriesInfo

@Composable
fun SeriesRow(
    title: String,
    items: List<AnimeSeriesInfo>,
    imageUrls: Map<String, String?>,
    progressMap: Map<String, Float> = emptyMap(),
    onItemClick: (AnimeSeriesInfo) -> Unit
) {
    if (items.isEmpty()) return

    Column {
        SectionHeader(title = title)
        LazyRow(
            contentPadding        = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.name }) { series ->
                PosterCard(
                    series   = series,
                    imageUrl = imageUrls[series.name],
                    progress = progressMap[series.name],
                    onClick  = { onItemClick(series) }
                )
            }
        }
    }
}
