package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.myapplication.DownloadState
import com.example.myapplication.EpisodeUiState
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.ColorBorder
import com.example.myapplication.ui.MonoNumber
import com.example.myapplication.ui.ColorError
import com.example.myapplication.ui.ColorGoodGreen
import com.example.myapplication.ui.ColorSurface
import com.example.myapplication.ui.ColorSurface2
import com.example.myapplication.ui.ColorTextMuted
import com.example.myapplication.ui.ColorTextPrimary

@Composable
fun EpisodeListItem(
    episode: EpisodeUiState,
    thumbUrl: String?,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val watched = episode.progress.watched

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(90.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (watched) ColorSurface.copy(alpha = 0.6f) else ColorSurface)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(160.dp)
                .fillMaxHeight()
                .background(ColorSurface2)
                .alpha(if (watched) 0.5f else 1f),
            contentAlignment = Alignment.Center
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model              = thumbUrl,
                    contentDescription = null,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.fillMaxSize(),
                    colorFilter        = if (watched) ColorFilter.colorMatrix(
                        ColorMatrix().apply { setToSaturation(0.2f) }
                    ) else null
                )
            }
            Text(
                text       = String.format("%02d", episode.index + 1),
                color      = if (thumbUrl != null) Color.White
                             else if (watched) ColorTextMuted
                             else ColorAccent,
                fontFamily = MonoNumber,
                fontWeight = FontWeight.Bold,
                fontSize   = if (thumbUrl != null) 16.sp else 22.sp,
                modifier   = if (thumbUrl != null)
                    Modifier
                        .align(Alignment.BottomStart)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                else Modifier
            )
            if (episode.progress.percentWatched > 0f && !watched) {
                ProgressBarThin(
                    progress = episode.progress.percentWatched,
                    modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .alpha(if (watched) 0.5f else 1f)
        ) {
            Text(
                text       = episode.displayName,
                color      = if (watched) ColorTextMuted else ColorTextPrimary,
                style      = MaterialTheme.typography.bodyMedium,
                fontWeight = if (watched) FontWeight.Normal else FontWeight.SemiBold,
                maxLines   = 2,
                overflow   = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )
            if (episode.seasonName.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text  = episode.seasonName,
                    color = ColorTextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        if (watched) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint     = ColorGoodGreen,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
        }

        EpDownloadButton(
            state        = episode.downloadState,
            isDownloaded = episode.isDownloaded,
            onDownload   = onDownload,
            onPause      = onPause,
            onResume     = onResume,
            onCancel     = onCancel
        )
        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun EpDownloadButton(
    state: DownloadState,
    isDownloaded: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    when {
        isDownloaded && state !is DownloadState.Downloading && state !is DownloadState.Paused -> Icon(
            Icons.Default.DownloadDone,
            contentDescription = null,
            tint     = ColorGoodGreen,
            modifier = Modifier.size(20.dp)
        )
        state is DownloadState.Downloading -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (state.bytesPerSec > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatSpeed(state.bytesPerSec),
                        color = ColorTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (state.etaSeconds >= 0) {
                        Text(formatEta(state.etaSeconds), color = ColorTextMuted, fontSize = 9.sp)
                    }
                }
            }
            RingControl(state.progress, ColorAccent, Icons.Default.Pause, "Pauza", 14.dp, onPause)
            IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Close, "Anuluj", tint = ColorTextMuted, modifier = Modifier.size(18.dp))
            }
        }
        state is DownloadState.Paused -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            RingControl(state.progress, ColorTextMuted, Icons.Default.PlayArrow, "Wznów", 16.dp, onResume)
            IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Close, "Anuluj", tint = ColorTextMuted, modifier = Modifier.size(18.dp))
            }
        }
        else -> IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Default.Download,
                contentDescription = null,
                tint     = if (state is DownloadState.Error) ColorError else ColorTextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RingControl(
    progress: Float,
    ringColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Box(
        modifier         = Modifier.size(34.dp).padding(6.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress    = { progress },
            modifier    = Modifier.fillMaxSize(),
            color       = ringColor,
            trackColor  = ColorBorder,
            strokeWidth = 2.dp
        )
        Icon(icon, desc, tint = ColorTextPrimary, modifier = Modifier.size(iconSize))
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.1f MB/s".format(mb) else "%.0f KB/s".format(bytesPerSec / 1024.0)
}

private fun formatEta(seconds: Long): String = when {
    seconds >= 3600 -> "%dh %dm".format(seconds / 3600, (seconds % 3600) / 60)
    seconds >= 60   -> "%dm %ds".format(seconds / 60, seconds % 60)
    else            -> "${seconds}s"
}
