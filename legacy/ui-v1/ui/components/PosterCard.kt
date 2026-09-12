package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.ColorBorder
import com.example.myapplication.ui.ColorSurface2
import com.example.myapplication.ui.ColorTextMuted
import java.io.File

@Composable
fun PosterCard(
    series: AnimeSeriesInfo,
    imageUrl: String?,
    width: Dp = 116.dp,
    progress: Float? = null,
    badge: String? = null,
    showTitle: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)

    val columnMod = if (width == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(width)
    Column(modifier = columnMod) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(ColorSurface2)
                .border(1.dp, ColorBorder, shape)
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

            // Tag pill, top-left (preview: .art .tag)
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text          = badge,
                        color         = Color.White,
                        fontSize      = 9.sp,
                        fontWeight    = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    )
                }
            }

            if (progress != null && progress > 0f) {
                ProgressBarThin(
                    progress      = progress,
                    height        = 3.dp,
                    modifier      = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                    trackColor    = Color.White.copy(alpha = 0.2f),
                    progressColor = ColorAccent
                )
            }
        }

        // Title below art (preview: .poster .pt)
        if (showTitle) {
            Text(
                text       = series.name,
                color      = ColorTextMuted,
                fontSize   = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                minLines   = 2,
                maxLines   = 2,
                overflow   = TextOverflow.Ellipsis,
                modifier   = Modifier.padding(top = 8.dp)
            )
        }
    }
}
