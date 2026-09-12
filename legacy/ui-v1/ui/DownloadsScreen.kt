package com.example.myapplication.ui

import android.os.StatFs
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.example.myapplication.ActiveDownload
import com.example.myapplication.DownloadViewModel
import com.example.myapplication.DownloadedEpisode
import com.example.myapplication.SeriesImageStore
import com.example.myapplication.ui.components.ProgressBarThin
import com.example.myapplication.ui.components.ShimmerPlaceholder
import java.io.File

@Composable
fun DownloadsScreen(
    onBack: () -> Unit = {},
    viewModel: DownloadViewModel = hiltViewModel()
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val active by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refreshDownloads() }

    val totalBytes = remember(downloads) { downloads.values.flatten().sumOf { it.sizeBytes } }
    val totalEpisodes = remember(downloads) { downloads.values.sumOf { it.size } }

    val availableBytes = remember {
        try {
            val stat = StatFs(context.getExternalFilesDir(null)?.path ?: context.filesDir.path)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (_: Exception) { 0L }
    }

    val imageStore = remember { SeriesImageStore(context) }

    Column(modifier = Modifier.fillMaxSize().background(ColorBackground)) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint     = ColorTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                "Downloads",
                color    = ColorTextPrimary,
                style    = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        if (downloads.isEmpty() && active.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint     = ColorBorder,
                        modifier = Modifier.size(56.dp)
                    )
                    Text("Nothing downloaded", color = ColorTextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Episodes you download appear here",
                        color = ColorTextMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier       = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (active.isNotEmpty()) {
                    item(key = "active_header") {
                        Text(
                            "Downloading",
                            color    = ColorTextMuted,
                            style    = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
                        )
                    }
                    active.forEach { dl ->
                        item(key = "active_${dl.seriesName}_${dl.filename}") {
                            ActiveDownloadCard(dl)
                        }
                    }
                }

                if (downloads.isNotEmpty()) {
                    item(key = "storage_card") {
                        StorageCard(
                            usedBytes      = totalBytes,
                            availableBytes = availableBytes,
                            totalEpisodes  = totalEpisodes,
                            seriesCount    = downloads.size
                        )
                    }

                    item(key = "offline_header") {
                        Text(
                            "Available offline",
                            color    = ColorTextMuted,
                            style    = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 8.dp, start = 2.dp, bottom = 4.dp)
                        )
                    }

                    downloads.entries.sortedBy { it.key }.forEach { (seriesName, episodes) ->
                        item(key = "series_$seriesName") {
                            SeriesDownloadSection(
                                seriesName      = seriesName,
                                episodes        = episodes,
                                imageUrl        = remember(seriesName) { imageStore.getLocalPath(seriesName) },
                                onDeleteEpisode = { filename -> viewModel.deleteDownloadedEpisode(seriesName, filename) },
                                onDeleteAll     = { viewModel.deleteSeriesDownloads(seriesName) }
                            )
                        }
                    }
                }

                item(key = "bottom_space") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ActiveDownloadCard(dl: ActiveDownload) {
    val cleanName = remember(dl.filename) {
        dl.filename.substringAfterLast("/")
            .substringBeforeLast(".")
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .replace(Regex("\\([^)]*\\)"), "")
            .replace('_', ' ').trim()
            .ifBlank { dl.filename.substringBeforeLast(".") }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ColorSurface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    dl.seriesName,
                    color      = ColorTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style      = MaterialTheme.typography.bodyMedium,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    cleanName,
                    color    = ColorTextMuted,
                    style    = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (dl.bytesPerSec > 0) {
                    Text(
                        formatSpeed(dl.bytesPerSec),
                        color      = ColorAccent,
                        fontSize   = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    if (dl.etaSeconds >= 0) formatEta(dl.etaSeconds)
                    else "${(dl.progress * 100).toInt()}%",
                    color    = ColorTextMuted,
                    fontSize = 10.sp
                )
            }
        }
        LinearProgressIndicator(
            progress   = { dl.progress },
            modifier   = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color      = ColorAccent,
            trackColor = ColorBorder
        )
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

@Composable
private fun StorageCard(
    usedBytes: Long,
    availableBytes: Long,
    totalEpisodes: Int,
    seriesCount: Int
) {
    val usedGb  = usedBytes.toFloat() / (1024 * 1024 * 1024)
    val availGb = availableBytes.toFloat() / (1024 * 1024 * 1024)
    val totalGb = usedGb + availGb
    val fillFraction = if (totalGb > 0f) (usedGb / totalGb).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ColorSurface)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            Icons.Default.Storage,
            contentDescription = null,
            tint     = ColorAccent,
            modifier = Modifier.size(28.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "$totalEpisodes episodes  ·  $seriesCount series",
                    color = ColorTextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "%.1f GB".format(usedGb),
                    color = ColorTextMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            LinearProgressIndicator(
                progress   = { fillFraction },
                modifier   = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color      = ColorAccent,
                trackColor = ColorBorder
            )
            if (availableBytes > 0) {
                Text(
                    "%.1f GB available".format(availGb),
                    color = ColorTextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun SeriesDownloadSection(
    seriesName: String,
    episodes: List<DownloadedEpisode>,
    imageUrl: String?,
    onDeleteEpisode: (String) -> Unit,
    onDeleteAll: () -> Unit
) {
    var expanded          by remember { mutableStateOf(false) }
    var showDeleteDialog  by remember { mutableStateOf(false) }
    val totalMb = episodes.sumOf { it.sizeBytes }.toFloat() / (1024 * 1024)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ColorSurface)
    ) {
        // Series header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Poster thumbnail
            Box(
                modifier = Modifier.width(56.dp).fillMaxHeight().background(ColorSurface2)
            ) {
                if (imageUrl != null) {
                    AsyncImage(
                        model              = File(imageUrl),
                        contentDescription = seriesName,
                        contentScale       = ContentScale.Crop,
                        modifier           = Modifier.fillMaxSize()
                    )
                } else {
                    ShimmerPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        shape    = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    seriesName,
                    color      = ColorTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style      = MaterialTheme.typography.bodyMedium,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${episodes.size} ep",
                        color      = ColorAccent,
                        fontSize   = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("·", color = ColorBorder, fontSize = 11.sp)
                    Text("%.0f MB".format(totalMb), color = ColorTextMuted, fontSize = 11.sp)
                }
            }

            IconButton(onClick = { showDeleteDialog = true }) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete all",
                    tint     = ColorError.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint     = ColorTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
        }

        AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
            Column {
                HorizontalDivider(color = ColorBorder, thickness = 0.5.dp)
                episodes.forEachIndexed { index, ep ->
                    EpisodeDownloadItem(episode = ep, onDelete = { onDeleteEpisode(ep.filename) })
                    if (index < episodes.lastIndex) {
                        HorizontalDivider(
                            color     = ColorBorder.copy(alpha = 0.5f),
                            thickness = 0.5.dp,
                            modifier  = Modifier.padding(start = 16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title     = { Text("Delete all?", color = ColorTextPrimary, fontWeight = FontWeight.Bold) },
            text      = {
                Text(
                    "Remove all ${episodes.size} downloaded episodes of \"$seriesName\"?",
                    color = ColorTextMuted,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showDeleteDialog = false; onDeleteAll() }) {
                    Text("Delete", color = ColorError, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = ColorTextMuted)
                }
            },
            containerColor = ColorSurface,
            shape          = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun EpisodeDownloadItem(episode: DownloadedEpisode, onDelete: () -> Unit) {
    var showDialog by remember { mutableStateOf(false) }
    val cleanName = remember(episode.filename) {
        episode.filename.substringAfterLast("/")
            .substringBeforeLast(".")
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .replace(Regex("\\([^)]*\\)"), "")
            .replace('_', ' ').trim()
            .ifBlank { episode.filename.substringBeforeLast(".") }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                cleanName,
                color    = ColorTextPrimary,
                style    = MaterialTheme.typography.bodySmall,
                maxLines = 2
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "%.1f MB".format(episode.sizeMb),
                color = ColorTextMuted,
                style = MaterialTheme.typography.labelSmall
            )
        }
        IconButton(onClick = { showDialog = true }) {
            Icon(
                Icons.Default.Delete,
                contentDescription = "Delete",
                tint     = ColorTextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title     = { Text("Delete episode?", color = ColorTextPrimary, fontWeight = FontWeight.Bold) },
            text      = { Text(cleanName, color = ColorTextMuted, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { showDialog = false; onDelete() }) {
                    Text("Delete", color = ColorError, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cancel", color = ColorTextMuted) }
            },
            containerColor = ColorSurface,
            shape          = RoundedCornerShape(16.dp)
        )
    }
}
