package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.myapplication.ui.ColorSurface2
import java.io.File

/** One editorial bento block: a tall feature tile + a stacked pair, then a row of up to two. */
@Composable
fun BentoBlock(
    group: List<AnimeSeriesInfo>,
    flip: Boolean,
    imageUrls: Map<String, String?>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (group.isEmpty()) return
    Column(
        modifier            = modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier              = Modifier.fillMaxWidth().height(300.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val big = group[0]
            val bigTile: @Composable RowScope.() -> Unit = {
                BentoTile(big, imageUrls[big.name], Modifier.weight(1.5f).fillMaxHeight()) { onClick(big.name) }
            }
            val rightCol: @Composable RowScope.() -> Unit = {
                Column(
                    modifier            = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    group.getOrNull(1)?.let { s ->
                        BentoTile(s, imageUrls[s.name], Modifier.fillMaxWidth().weight(1f)) { onClick(s.name) }
                    }
                    group.getOrNull(2)?.let { s ->
                        BentoTile(s, imageUrls[s.name], Modifier.fillMaxWidth().weight(1f)) { onClick(s.name) }
                    }
                }
            }
            if (flip) { rightCol(); bigTile() } else { bigTile(); rightCol() }
        }

        val rest = group.drop(3)
        if (rest.isNotEmpty()) {
            Row(
                modifier              = Modifier.fillMaxWidth().height(150.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rest.forEach { s ->
                    BentoTile(s, imageUrls[s.name], Modifier.weight(1f).fillMaxHeight()) { onClick(s.name) }
                }
                repeat(2 - rest.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun BentoTile(
    series: AnimeSeriesInfo,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(ColorSurface2)
            .clickable(onClick = onClick)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.40f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.88f)
                    )
                )
        )
        Text(
            text       = series.name,
            color      = Color.White,
            fontSize   = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines   = 2,
            overflow   = TextOverflow.Ellipsis,
            modifier   = Modifier.align(Alignment.BottomStart).padding(11.dp)
        )
    }
}
