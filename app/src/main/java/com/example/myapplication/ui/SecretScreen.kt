package com.example.myapplication.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.myapplication.AnimeSeriesInfo
import com.example.myapplication.SecretViewModel
import java.net.URLEncoder

private fun isVideo(name: String): Boolean {
    val ext = name.lowercase()
    return ext.endsWith(".mkv") || ext.endsWith(".mp4") ||
           ext.endsWith(".avi") || ext.endsWith(".webm")
}

private fun secretStreamUrl(serverUrl: String, seriesName: String, filename: String): String {
    val encSeries = URLEncoder.encode(seriesName, "UTF-8").replace("+", "%20")
    val encFile   = URLEncoder.encode(filename,   "UTF-8").replace("+", "%20")
    return "${serverUrl.trimEnd('/')}/stream/x/$encSeries/$encFile"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretScreen(
    viewModel: SecretViewModel = hiltViewModel()
) {
    val seriesList     by viewModel.seriesList.collectAsStateWithLifecycle()
    val selectedSeries by viewModel.selectedSeries.collectAsStateWithLifecycle()
    val textFiles      by viewModel.textFiles.collectAsStateWithLifecycle()
    val fileContent    by viewModel.fileContent.collectAsStateWithLifecycle()
    val isLoading      by viewModel.isLoading.collectAsStateWithLifecycle()
    val isFileLoading  by viewModel.isFileLoading.collectAsStateWithLifecycle()
    val error          by viewModel.error.collectAsStateWithLifecycle()
    val serverUrl      by viewModel.serverUrl.collectAsStateWithLifecycle()
    val authHeader     by viewModel.authHeader.collectAsStateWithLifecycle()

    var showFileSheet    by remember { mutableStateOf(false) }
    var selectedFilename by remember { mutableStateOf("") }
    var playingVideoUrl  by remember { mutableStateOf<String?>(null) }
    val context          = LocalContext.current
    val sheetState       = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) { viewModel.loadSeries() }

    // ── Video player fullscreen overlay ──────────────────────────────────────
    playingVideoUrl?.let { url ->
        SecretVideoPlayer(
            url        = url,
            authHeader = authHeader,
            onBack     = { playingVideoUrl = null }
        )
        return@SecretScreen
    }

    // ── Main content ──────────────────────────────────────────────────────────
    Box(Modifier.fillMaxSize().background(ColorBackground)) {
        if (selectedSeries == null) {
            // Series list
            LazyColumn(
                modifier            = Modifier.fillMaxSize(),
                contentPadding      = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    Row(
                        modifier              = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Text("X", color = ColorAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        IconButton(onClick = { viewModel.loadSeries() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Odśwież", tint = ColorTextMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                when {
                    isLoading -> item {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ColorAccent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        }
                    }
                    error != null -> item {
                        Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                    }
                    seriesList.isEmpty() -> item {
                        Text("Brak anime w Anime/x/", color = ColorTextMuted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                    }
                    else -> items(seriesList) { series ->
                        SecretSeriesRow(series = series, onClick = { viewModel.selectSeries(series.name) })
                    }
                }
            }
        } else {
            // Files list (video + txt)
            LazyColumn(
                modifier            = Modifier.fillMaxSize(),
                contentPadding      = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    Row(
                        modifier          = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć", tint = ColorTextPrimary)
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text       = selectedSeries!!,
                            color      = ColorTextPrimary,
                            fontSize   = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier   = Modifier.weight(1f)
                        )
                    }
                }
                when {
                    isLoading -> item {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ColorAccent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        }
                    }
                    error != null -> item {
                        Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                    }
                    textFiles.isEmpty() && !isLoading -> item {
                        Text("Brak plików.", color = ColorTextMuted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                    }
                    else -> items(textFiles) { filename ->
                        if (isVideo(filename)) {
                            SecretVideoRow(
                                filename = filename,
                                onClick  = {
                                    playingVideoUrl = secretStreamUrl(serverUrl, selectedSeries!!, filename)
                                }
                            )
                        } else {
                            SecretFileRow(
                                filename = filename,
                                onClick  = {
                                    selectedFilename = filename
                                    viewModel.loadFileContent(selectedSeries!!, filename)
                                    showFileSheet = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Text file bottom sheet ─────────────────────────────────────────────────
    if (showFileSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showFileSheet = false
                viewModel.clearFileContent()
            },
            sheetState     = sheetState,
            containerColor = ColorSurface,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Text(
                        text       = selectedFilename,
                        color      = ColorTextPrimary,
                        fontSize   = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier   = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("file_content", fileContent ?: ""))
                        }
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Kopiuj", tint = ColorAccent)
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = ColorTextMuted.copy(alpha = 0.15f))
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = 500.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (isFileLoading) {
                        Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ColorAccent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    } else {
                        Text(
                            text       = fileContent ?: "",
                            color      = ColorTextPrimary,
                            fontSize   = 13.sp,
                            lineHeight  = 20.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

// ── Video fullscreen player ───────────────────────────────────────────────────

@Composable
private fun SecretVideoPlayer(
    url:        String,
    authHeader: String?,
    onBack:     () -> Unit
) {
    val context = LocalContext.current

    val exoPlayer = remember {
        val httpFactory = DefaultHttpDataSource.Factory().apply {
            if (authHeader != null) setDefaultRequestProperties(mapOf("Authorization" to authHeader))
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(Unit) { onDispose { exoPlayer.release() } }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player        = exoPlayer
                    useController = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

// ── Row composables ───────────────────────────────────────────────────────────

@Composable
private fun SecretSeriesRow(series: AnimeSeriesInfo, onClick: () -> Unit) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .background(ColorSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Filled.Folder, contentDescription = null, tint = ColorAccent, modifier = Modifier.size(20.dp))
        Text(series.name, color = ColorTextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SecretVideoRow(filename: String, onClick: () -> Unit) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .background(ColorSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ColorAccent, modifier = Modifier.size(20.dp))
        Text(filename, color = ColorTextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SecretFileRow(filename: String, onClick: () -> Unit) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .background(ColorSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Filled.Description, contentDescription = null, tint = ColorAccent, modifier = Modifier.size(20.dp))
        Text(filename, color = ColorTextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}
