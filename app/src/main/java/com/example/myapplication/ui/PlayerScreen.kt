package com.example.myapplication.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.AnimeApp
import com.example.myapplication.EpisodeSegment
import com.example.myapplication.EpisodeSegments
import com.example.myapplication.activeAt
import com.example.myapplication.PlayerViewModel
import com.example.myapplication.TrackPrefsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ── Design tokens ─────────────────────────────────────────────────────────────

private val PlayerRed = Color(0xFFE50914)
private val PlayerBg  = Color(0xFF000000)

// ── Track model ───────────────────────────────────────────────────────────────

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean
)

// ── Player Screen ─────────────────────────────────────────────────────────────

@Composable
fun PlayerScreen(
    seriesName: String,
    episodeIndex: Int,
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val context        = LocalContext.current
    val activity       = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerState    by viewModel.playerState.collectAsStateWithLifecycle()
    val authHeader     by viewModel.authHeader.collectAsStateWithLifecycle()
    val segments       by viewModel.segments.collectAsStateWithLifecycle()
    val autoSkip       by viewModel.autoSkip.collectAsStateWithLifecycle()
    val scope          = rememberCoroutineScope()
    val trackPrefs     = remember { TrackPrefsStore(context) }
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            // Back to portrait — menu is portrait-locked (matches manifest default).
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            // Ensure screen-on flag is always cleared on exit, even if the
            // LaunchedEffect(isPlaying) below didn't fire a final clear.
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(Unit) {
        val ctrl = activity?.window?.insetsController
        ctrl?.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
        ctrl?.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose { ctrl?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()) }
    }

    LaunchedEffect(seriesName, episodeIndex) {
        viewModel.preparePlayer(seriesName, episodeIndex)
    }

    LaunchedEffect(Unit) {
        viewModel.initAutoSkip(trackPrefs.getAutoSkip())
    }

    fun buildExoPlayer(): ExoPlayer {
        // No custom track-selector params — let ExoPlayer's adaptive logic pick
        // the optimal quality/bitrate for the device. Forcing Int.MAX_VALUE on
        // bitrate/resolution/framerate disabled all power-saving adaptation and
        // was the primary cause of excessive battery drain.
        val trackSelector = DefaultTrackSelector(context)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(30_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .apply {
                if (authHeader != null) {
                    setDefaultRequestProperties(mapOf("Authorization" to authHeader!!))
                }
            }
        val cache: SimpleCache? = AnimeApp.streamCache
        val remoteFactory = if (cache != null) {
            CacheDataSource.Factory()
                .setCache(cache as Cache)
                .setUpstreamDataSourceFactory(httpFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            httpFactory
        }
        // Route by URI scheme. DefaultDataSource sends file:// (downloaded episodes)
        // to FileDataSource and http(s):// streaming to the cache+auth upstream above.
        // Previously the media source used the HTTP-only factory directly, so every
        // downloaded file:// episode failed to open → black screen / infinite load.
        val dataSourceFactory = DefaultDataSource.Factory(context, remoteFactory)
        // Add software FFmpeg renderers AFTER the platform ones (MODE_ON, not PREFER):
        // hardware decoders stay first for AAC/AC3/video, and FFmpeg is used only as a
        // fallback for formats with no hardware decoder — i.e. E-AC3/DTS/TrueHD. PREFER
        // would route even hardware-decodable AAC through software, wasting battery.
        val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context)
            .setExtensionRendererMode(
                androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            )

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(context)
                    .setDataSourceFactory(dataSourceFactory)
            )
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    // Start playback after ~1s buffered; resume after a stall at 5s.
                    // Lower thresholds = faster first frame on slow cellular.
                    .setBufferDurationsMs(30_000, 120_000, 1_000, 5_000)
                    // Commit to playback as soon as the time-buffer is met, without
                    // waiting to also satisfy a byte-size target — the win on slow links.
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build()
            .apply { playWhenReady = true }
    }

    val exoPlayer = remember(authHeader) { buildExoPlayer() }

    // ── Track state ───────────────────────────────────────────────────────────

    var audioTracks    by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var showTrackPanel by remember { mutableStateOf(false) }
    var playbackSpeed  by remember { mutableStateOf(1f) }

    fun refreshTracks() {
        val tracks = exoPlayer.currentTracks
        val audio  = mutableListOf<TrackOption>()
        val subs   = mutableListOf<TrackOption>()
        for (gIdx in 0 until tracks.groups.size) {
            val group = tracks.groups[gIdx]
            val type  = group.type
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) continue
            for (tIdx in 0 until group.length) {
                val format   = group.getTrackFormat(tIdx)
                val selected = group.isTrackSelected(tIdx)
                val lang     = format.language?.uppercase() ?: "Track ${tIdx + 1}"
                val label    = buildString {
                    append(lang)
                    if (!format.label.isNullOrBlank()) append(" – ${format.label}")
                    if (type == C.TRACK_TYPE_AUDIO && format.channelCount > 0)
                        append(" (${format.channelCount}ch)")
                }
                if (type == C.TRACK_TYPE_AUDIO) audio.add(TrackOption(gIdx, tIdx, label, selected))
                else subs.add(TrackOption(gIdx, tIdx, label, selected))
            }
        }
        audioTracks    = audio
        subtitleTracks = subs
    }

    var playbackError     by remember { mutableStateOf<String?>(null) }
    var skipCooldown      by remember { mutableStateOf(false) }
    var prefsApplied      by remember { mutableStateOf(false) }
    var autoRetryCount    by remember { mutableStateOf(0) }
    LaunchedEffect(playerState.mediaUri) { prefsApplied = false; playbackError = null; autoRetryCount = 0 }

    LaunchedEffect(audioTracks, subtitleTracks) {
        if (prefsApplied || audioTracks.isEmpty()) return@LaunchedEffect
        prefsApplied = true

        val prefAudio = trackPrefs.getPreferredAudioLang(seriesName)
        if (prefAudio != null) {
            val match = audioTracks.firstOrNull {
                it.label.uppercase().startsWith(prefAudio) && !it.isSelected
            }
            if (match != null) {
                val group = exoPlayer.currentTracks.groups[match.groupIndex]
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setOverrideForType(androidx.media3.common.TrackSelectionOverride(
                        group.mediaTrackGroup, match.trackIndex))
                    .build()
            }
        }

        if (!trackPrefs.isSubsEnabled(seriesName)) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        } else if (subtitleTracks.isNotEmpty()) {
            val prefLabel = trackPrefs.getPreferredSubLabel(seriesName)
            val prefLang  = trackPrefs.getPreferredSubLang(seriesName)
            val match = subtitleTracks.firstOrNull { it.label == prefLabel }
                ?: subtitleTracks.firstOrNull { prefLang != null && it.label.uppercase().startsWith(prefLang) }
            if (match != null) {
                val group = exoPlayer.currentTracks.groups[match.groupIndex]
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(androidx.media3.common.TrackSelectionOverride(
                        group.mediaTrackGroup, match.trackIndex))
                    .build()
            }
        }
    }

    fun extractLang(label: String): String =
        label.trimStart().substringBefore(' ').trim().uppercase()

    fun selectAudioTrack(opt: TrackOption) {
        val group = exoPlayer.currentTracks.groups[opt.groupIndex]
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(
                group.mediaTrackGroup, opt.trackIndex))
            .build()
        trackPrefs.setPreferredAudioLang(seriesName, extractLang(opt.label))
        refreshTracks()
    }

    fun selectSubtitleTrack(opt: TrackOption?) {
        if (opt == null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            trackPrefs.setSubsEnabled(seriesName, false)
        } else {
            val group = exoPlayer.currentTracks.groups[opt.groupIndex]
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(androidx.media3.common.TrackSelectionOverride(
                    group.mediaTrackGroup, opt.trackIndex))
                .build()
            trackPrefs.setSubsEnabled(seriesName, true)
            trackPrefs.setPreferredSubLang(seriesName, extractLang(opt.label))
            trackPrefs.setPreferredSubLabel(seriesName, opt.label)
        }
        refreshTracks()
    }

    val subtitlesEnabled: Boolean = subtitleTracks.any { it.isSelected } &&
            !exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    LaunchedEffect(exoPlayer, playerState.mediaUri, playerState.startPositionMs) {
        if (playerState.mediaUri.toString().isNotEmpty() &&
            playerState.mediaUri != android.net.Uri.EMPTY
        ) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            val mimeType = when (playerState.episodeFilename.substringAfterLast('.').lowercase()) {
                "mp4"  -> "video/mp4"
                "webm" -> "video/webm"
                "avi"  -> "video/x-msvideo"
                else   -> "video/x-matroska"  // mkv default
            }
            exoPlayer.setMediaItem(
                MediaItem.Builder().setUri(playerState.mediaUri).setMimeType(mimeType).build()
            )
            exoPlayer.prepare()
            if (playerState.startPositionMs > 0L) exoPlayer.seekTo(playerState.startPositionMs)
            exoPlayer.playWhenReady = true
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
    }

    // Seek strategy per network. On cellular use CLOSEST_SYNC: snap to the nearest
    // keyframe and resume immediately, skipping the slow exact-position forward-decode
    // of HEVC 10-bit over a slow link. On Wi-Fi keep EXACT (frame-accurate) seeking.
    DisposableEffect(exoPlayer) {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                as android.net.ConnectivityManager
        // NetworkCallback fires on ConnectivityThread; ExoPlayer must be touched on
        // main only — hop threads or it throws "accessed on the wrong thread".
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        fun applyOnMain(cellular: Boolean) = mainHandler.post {
            exoPlayer.setSeekParameters(
                if (cellular) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT
            )
        }
        fun apply(caps: android.net.NetworkCapabilities?) {
            applyOnMain(caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true)
        }
        apply(cm.getNetworkCapabilities(cm.activeNetwork))
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: android.net.Network,
                caps: android.net.NetworkCapabilities,
            ) = apply(caps)
            override fun onLost(network: android.net.Network) { applyOnMain(false) }
        }
        cm.registerDefaultNetworkCallback(cb)
        onDispose {
            cm.unregisterNetworkCallback(cb)
            mainHandler.removeCallbacksAndMessages(null)
        }
    }

    // ── Playback state ────────────────────────────────────────────────────────

    var isPlaying         by remember { mutableStateOf(true) }
    var buffering         by remember { mutableStateOf(false) }

    // Gate screen-on flag on actual playback state. The screen is the single
    // largest battery consumer — keeping it forced-on during pause/error/buffering
    // is wasteful. isPlaying goes false on pause, so the flag releases immediately.
    LaunchedEffect(isPlaying) {
        if (isPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else           activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // Real playback resumed — clear the strike count so a later
                // transient network blip isn't counted toward the fatal limit.
                if (playing) autoRetryCount = 0
            }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) viewModel.onEpisodeCompleted()
            }
            override fun onTracksChanged(tracks: Tracks) { refreshTracks() }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                buffering = false
                // IO/network errors (ERROR_CODE_IO_* = 2000..2999) need a different
                // recovery than decode errors. On cellular the old "seek forward +
                // re-prepare instantly" path skipped real content AND hammered a slow
                // link, burning all retries in seconds and getting stuck for good.
                val isNetworkError = error.errorCode in 2000..2999
                val maxRetries     = if (isNetworkError) 6 else 3
                if (autoRetryCount < maxRetries) {
                    autoRetryCount++
                    if (isNetworkError) {
                        // Keep our place, back off, then retry from the same spot.
                        val pos = exoPlayer.currentPosition
                        scope.launch {
                            delay(1_000L * autoRetryCount)   // linear back-off
                            if (!isActive) return@launch
                            exoPlayer.seekTo(pos)
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = true
                        }
                    } else {
                        // Decode/container error — advance past the bad MKV cluster.
                        val pos = exoPlayer.currentPosition
                        val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                        exoPlayer.seekTo((pos + autoRetryCount * 1_500L).coerceAtMost(dur))
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }
                } else {
                    // Do NOT reset autoRetryCount here — the old reset caused an infinite
                    // retry loop on a persistently broken stream (reconnect/decode thrash).
                    // Only the manual "Ponów" button resets the counter.
                    playbackError = error.message ?: "Błąd odtwarzania"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE  -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> if (exoPlayer.playbackState != Player.STATE_ENDED) exoPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.onPlayerClosed() }
    }

    // ── Controls visibility ───────────────────────────────────────────────────

    var controlsVisible by remember { mutableStateOf(true) }
    var hideJob         by remember { mutableStateOf<Job?>(null) }

    fun scheduleHide() {
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(3_500)
            if (!showTrackPanel) controlsVisible = false
        }
    }

    fun showControls() { controlsVisible = true; scheduleHide() }
    LaunchedEffect(Unit) { scheduleHide() }

    // ── Center flash ──────────────────────────────────────────────────────────

    var flashVisible  by remember { mutableStateOf(false) }
    var flashIsPaused by remember { mutableStateOf(false) }

    val flashAlpha by animateFloatAsState(
        targetValue   = if (flashVisible) 1f else 0f,
        animationSpec = tween(if (flashVisible) 80 else 380),
        label = "flashAlpha"
    )

    fun triggerFlash(paused: Boolean) {
        flashIsPaused = paused
        flashVisible  = true
        scope.launch { delay(550); flashVisible = false }
    }

    val episodeTitle = run {
        val raw = playerState.episodeFilename
        val seasonPart = if (raw.contains("/")) "  " + raw.substringBefore("/").trim() else ""
        "Odcinek ${playerState.episodeIndex + 1}$seasonPart"
    }

    // ── UI ────────────────────────────────────────────────────────────────────

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null
            ) {
                if (showTrackPanel) { showTrackPanel = false; return@clickable }
                if (controlsVisible) { hideJob?.cancel(); controlsVisible = false }
                else showControls()
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
            update = { view -> view.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering) {
            CircularProgressIndicator(
                modifier    = Modifier.size(48.dp).align(Alignment.Center),
                color       = PlayerRed,
                strokeWidth = 3.dp
            )
        }

        if (playbackError != null) {
            Column(
                modifier            = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector        = Icons.Default.Warning,
                    contentDescription = null,
                    tint               = PlayerRed,
                    modifier           = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text      = playbackError ?: "",
                    color     = Color.White,
                    fontSize  = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier  = Modifier.padding(horizontal = 32.dp)
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = {
                        playbackError = null
                        autoRetryCount = 0  // manual reset — user explicitly chose to retry
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    shape  = RoundedCornerShape(8.dp)
                ) {
                    Text("Ponów", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Box(
            modifier = Modifier
                .size(80.dp)
                .align(Alignment.Center)
                .alpha(flashAlpha)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector        = if (flashIsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = null,
                tint               = Color.White,
                modifier           = Modifier.size(38.dp)
            )
        }

        PlayerPositionTracker(
            exoPlayer      = exoPlayer,
            segments       = segments,
            autoSkip       = autoSkip,
            isSkipCooldown = { skipCooldown },
            onSaveProgress = { pos, dur -> viewModel.onPlaybackPositionChanged(pos, dur) }
        ) { posMs, durMs, sliderPos, activeSeg, seekTo, seekDone ->
            if (activeSeg != null && controlsVisible && !skipCooldown) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SkipSegmentButton(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 20.dp, bottom = 90.dp),
                        onClick = {
                            skipCooldown = true
                            exoPlayer.seekTo((activeSeg.second.end * 1000).toLong() + 500L)
                            showControls()
                            scope.launch { delay(2_000); skipCooldown = false }
                        }
                    )
                }
            }
            if (controlsVisible) {
                NetflixControls(
                    title             = episodeTitle,
                    seriesName        = playerState.seriesName,
                    episodeIndex      = playerState.episodeIndex,
                    totalEpisodes     = playerState.totalEpisodes,
                    isPlaying         = isPlaying,
                    sliderPosition    = sliderPos,
                    currentPositionMs = posMs,
                    durationMs        = durMs,
                    segments          = segments,
                    subtitlesEnabled  = subtitlesEnabled,
                    hasAudioTracks    = audioTracks.size > 1,
                    hasSubTracks      = subtitleTracks.isNotEmpty(),
                    playbackSpeed     = playbackSpeed,
                    autoSkip          = autoSkip,
                    onSpeedChange     = { speed -> playbackSpeed = speed; exoPlayer.setPlaybackSpeed(speed) },
                    onToggleAutoSkip  = { key ->
                        viewModel.toggleAutoSkip(key)
                        val newSet = if (key in autoSkip) autoSkip - key else autoSkip + key
                        trackPrefs.setAutoSkip(newSet)
                    },
                    onBack            = { exoPlayer.pause(); viewModel.onPlayerClosed(); onBack() },
                    onPlayPause = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        scheduleHide()
                    },
                    onSeek     = { v -> seekTo(v) },
                    onSeekDone = { v -> seekDone(v); scheduleHide() },
                    onSkipBack = {
                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                        scheduleHide()
                    },
                    onSkipForward = {
                        val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                        exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(dur))
                        scheduleHide()
                    },
                    onPrevEpisode = {
                        val prev = playerState.episodeIndex - 1
                        if (prev >= 0) { viewModel.preparePlayer(playerState.seriesName, prev); scheduleHide() }
                    },
                    onNextEpisode = {
                        viewModel.onEpisodeCompleted()
                        scheduleHide()
                    },
                    onShowTrackPanel = {
                        showTrackPanel = !showTrackPanel
                        if (showTrackPanel) hideJob?.cancel()
                    },
                    onInteract = { scheduleHide() }
                )
            }
        }

        // Netflix Audio+Subtitle two-column panel
        if (showTrackPanel && controlsVisible) {
            NetflixTrackPanel(
                audioTracks    = audioTracks,
                subtitleTracks = subtitleTracks,
                subsEnabled    = subtitlesEnabled,
                onSelectAudio  = { selectAudioTrack(it) },
                onSelectSub    = { selectSubtitleTrack(it) },
                onDismiss      = { showTrackPanel = false }
            )
        }
    }
}

// ── Position tracker — owns poll loop; limits recomposition scope ─────────────

@Composable
private fun PlayerPositionTracker(
    exoPlayer: ExoPlayer,
    segments: EpisodeSegments,
    autoSkip: Set<String>,
    isSkipCooldown: () -> Boolean = { false },
    onSaveProgress: (Long, Long) -> Unit,
    content: @Composable (
        currentPositionMs: Long,
        durationMs: Long,
        sliderPosition: Float,
        activeSegment: Pair<String, EpisodeSegment>?,
        onSeek: (Float) -> Unit,
        onSeekDone: (Float) -> Unit
    ) -> Unit
) {
    var currentPositionMs by remember { mutableStateOf(0L) }
    var durationMs        by remember { mutableStateOf(0L) }
    var sliderPosition    by remember { mutableStateOf(0f) }
    var isDragging        by remember { mutableStateOf(false) }
    var activeSegment     by remember { mutableStateOf<Pair<String, EpisodeSegment>?>(null) }

    LaunchedEffect(exoPlayer, segments, autoSkip) {
        var lastAutoSkippedEnd = -1L
        var ticks = 0
        while (isActive) {
            val playing = exoPlayer.isPlaying
            // When paused/buffering use a 1.5 s interval — position doesn't change, so
            // there's no need to wake the CPU and trigger Compose recompositions at 500 ms.
            delay(if (playing) 500L else 1_500L)
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            currentPositionMs = pos
            durationMs        = dur
            if (!isDragging && dur > 0L) sliderPosition = (pos.toFloat() / dur).coerceIn(0f, 1f)
            if (!playing) continue  // skip progress save and segment checks while paused
            ticks++
            if (ticks % 2 == 0) onSaveProgress(pos, dur)

            val seg = segments.activeAt(pos / 1000.0)
            activeSegment = seg
            if (!isSkipCooldown() && seg != null && seg.first in autoSkip) {
                val endMs = (seg.second.end * 1000).toLong() + 500L
                if (lastAutoSkippedEnd != endMs) {
                    lastAutoSkippedEnd = endMs
                    exoPlayer.seekTo(endMs)
                }
            }
        }
    }

    content(
        currentPositionMs,
        durationMs,
        sliderPosition,
        activeSegment,
        { v -> isDragging = true; sliderPosition = v },
        { v ->
            isDragging = false
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            if (dur > 0L) exoPlayer.seekTo((v * dur).toLong())
        }
    )
}

// ── Netflix controls overlay ──────────────────────────────────────────────────

@Composable
private fun NetflixControls(
    title: String,
    seriesName: String,
    episodeIndex: Int,
    totalEpisodes: Int,
    isPlaying: Boolean,
    sliderPosition: Float,
    currentPositionMs: Long,
    durationMs: Long,
    segments: EpisodeSegments,
    subtitlesEnabled: Boolean,
    hasAudioTracks: Boolean,
    hasSubTracks: Boolean,
    playbackSpeed: Float,
    autoSkip: Set<String>,
    onSpeedChange: (Float) -> Unit,
    onToggleAutoSkip: (String) -> Unit,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekDone: (Float) -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onShowTrackPanel: () -> Unit,
    onInteract: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {

        // Top bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(0.85f), Color.Transparent)))
        ) {
            Row(
                modifier          = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null,
                        tint = Color.White.copy(0.92f), modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(seriesName, color = Color.White.copy(0.60f), fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    Text(title, color = Color.White, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.width(40.dp))
            }
        }

        // Center skip/play controls
        Row(
            modifier              = Modifier.align(Alignment.Center),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(72.dp)
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) { onSkipBack(); onInteract() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Replay10, null,
                    tint = Color.White.copy(0.90f), modifier = Modifier.size(40.dp))
            }

            Box(
                modifier = Modifier.size(68.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) { onPlayPause(); onInteract() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector        = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint               = Color.White,
                    modifier           = Modifier.size(52.dp)
                )
            }

            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) { onSkipForward(); onInteract() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Forward10, null,
                    tint = Color.White.copy(0.90f), modifier = Modifier.size(40.dp))
            }
        }

        // Bottom area
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.90f))))
                .padding(horizontal = 20.dp)
                .padding(top = 28.dp, bottom = 14.dp)
        ) {
            // Time labels
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(formatMs(currentPositionMs), color = Color.White.copy(0.80f),
                    fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                Text(formatMs(durationMs), color = Color.White.copy(0.40f),
                    fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(6.dp))

            // Progress bar — line + dot + segment markers
            VideoProgressBar(
                progress   = sliderPosition,
                durationMs = durationMs,
                segments   = segments,
                onSeek     = { v -> onSeek(v); onInteract() },
                onSeekDone = { v -> onSeekDone(v) },
                modifier   = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))

            // Bottom row: all icons centered with equal spacing
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                if (episodeIndex > 0)
                    CtrlIconBtn(Icons.Default.SkipPrevious) { onPrevEpisode(); onInteract() }
                if (hasAudioTracks)
                    CtrlIconBtn(Icons.Default.Audiotrack) { onShowTrackPanel(); onInteract() }
                CtrlIconBtn(Icons.Default.Settings) { showSettings = !showSettings; onInteract() }
                if (hasSubTracks)
                    CtrlIconBtn(
                        icon = if (subtitlesEnabled) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                        tint = if (subtitlesEnabled) PlayerRed else Color.White.copy(0.55f)
                    ) { onShowTrackPanel(); onInteract() }
                if (episodeIndex < totalEpisodes - 1)
                    CtrlIconBtn(Icons.Default.SkipNext) { onNextEpisode(); onInteract() }
            }
        }

        // Settings panel — drawn last so it renders above everything
        if (showSettings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) { showSettings = false }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .clickable(interactionSource = remember { MutableInteractionSource() },
                            indication = null) {}
                        .padding(horizontal = 48.dp)
                        .padding(bottom = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(40.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prędkość", color = Color.White, fontWeight = FontWeight.Bold,
                                fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
                            Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                                    NetflixTrackItem(
                                        label    = if (s == 1f) "1×" else "${s}×",
                                        selected = playbackSpeed == s
                                    ) { onSpeedChange(s) }
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-skip", color = Color.White, fontWeight = FontWeight.Bold,
                                fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
                            Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                                listOf("prologue" to "Prologue", "intro" to "Intro", "opening" to "Opening (OP)", "outro" to "Outro", "ending" to "Ending (ED)", "credits" to "Credits", "epilogue" to "Epilogue").forEach { (key, label) ->
                                    NetflixTrackItem(
                                        label    = label,
                                        selected = key in autoSkip
                                    ) { onToggleAutoSkip(key) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    OutlinedButton(
                        onClick = { showSettings = false },
                        border  = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        colors  = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape   = RoundedCornerShape(8.dp)
                    ) {
                        Text("Zamknij", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

// ── Netflix Audio + Subtitles two-column panel ────────────────────────────────

@Composable
private fun NetflixTrackPanel(
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    subsEnabled: Boolean,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSub: (TrackOption?) -> Unit,
    onDismiss: () -> Unit
) {
    // Pending selections — initialized to current state when panel opens
    var pendingAudio   by remember { mutableStateOf(audioTracks.firstOrNull { it.isSelected }) }
    var pendingSubOff  by remember { mutableStateOf(!subsEnabled) }
    var pendingSub     by remember { mutableStateOf(if (subsEnabled) subtitleTracks.firstOrNull { it.isSelected } else null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null,
                onClick           = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null) {}
                .padding(horizontal = 48.dp)
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(40.dp)
            ) {
                // Audio column
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audio", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 10.dp))
                    Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        audioTracks.forEach { opt ->
                            NetflixTrackItem(opt.label, pendingAudio == opt) { pendingAudio = opt }
                        }
                    }
                }
                // Subtitles column
                Column(modifier = Modifier.weight(1f)) {
                    Text("Subtitles", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 10.dp))
                    Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        NetflixTrackItem("Off", pendingSubOff) { pendingSubOff = true; pendingSub = null }
                        subtitleTracks.forEach { opt ->
                            NetflixTrackItem(opt.label, !pendingSubOff && pendingSub == opt) {
                                pendingSubOff = false; pendingSub = opt
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = {
                    pendingAudio?.let { onSelectAudio(it) }
                    if (pendingSubOff) onSelectSub(null) else pendingSub?.let { onSelectSub(it) }
                    onDismiss()
                },
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Apply", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun NetflixTrackItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() },
                indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        } else {
            Spacer(Modifier.width(20.dp))
        }
        Text(
            text     = label,
            color    = if (selected) Color.Black else Color.White.copy(0.85f),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Custom progress bar (line + dot) ──────────────────────────────────────────

@Composable
private fun VideoProgressBar(
    progress: Float,
    durationMs: Long,
    segments: EpisodeSegments,
    onSeek: (Float) -> Unit,
    onSeekDone: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val display = dragProgress ?: progress

    Box(
        modifier = modifier
            .height(24.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val startP = (down.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    dragProgress = startP
                    onSeek(startP)
                    horizontalDrag(down.id) { change ->
                        change.consume()
                        val p = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragProgress = p
                        onSeek(p)
                    }
                    dragProgress?.let { onSeekDone(it) }
                    dragProgress = null
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy     = size.height / 2f
            val trackH = 3.dp.toPx()
            val dotR   = if (dragProgress != null) 8.dp.toPx() else 6.dp.toPx()
            val w      = size.width
            val px     = (w * display).coerceIn(0f, w)

            drawRoundRect(
                color        = Color.White.copy(alpha = 0.30f),
                topLeft      = Offset(0f, cy - trackH / 2f),
                size         = Size(w, trackH),
                cornerRadius = CornerRadius(trackH / 2f)
            )
            // Segment markers (intro/outro/credits)
            if (durationMs > 0L) {
                val durF = durationMs.toFloat()
                fun drawSeg(seg: EpisodeSegment?, color: Color) {
                    if (seg == null) return
                    val x0 = (w * (seg.start.toFloat() * 1000f / durF)).coerceIn(0f, w)
                    val x1 = (w * (seg.end.toFloat()   * 1000f / durF)).coerceIn(0f, w)
                    if (x1 > x0) drawRoundRect(
                        color        = color,
                        topLeft      = Offset(x0, cy - trackH / 2f),
                        size         = Size(x1 - x0, trackH),
                        cornerRadius = CornerRadius(trackH / 2f)
                    )
                }
                drawSeg(segments.prologue, Color(0xFFf87171))
                drawSeg(segments.intro,    Color(0xFFfbbf24))
                drawSeg(segments.opening,  Color(0xFF38bdf8))
                drawSeg(segments.outro,    Color(0xFF818cf8))
                drawSeg(segments.ending,   Color(0xFFf472b6))
                drawSeg(segments.credits,  Color(0xFF34d399))
                drawSeg(segments.epilogue, Color(0xFFfb923c))
            }
            if (px > 0f) {
                drawRoundRect(
                    color        = PlayerRed,
                    topLeft      = Offset(0f, cy - trackH / 2f),
                    size         = Size(px, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )
            }
            drawCircle(
                color  = Color.White,
                radius = dotR,
                center = Offset(px.coerceIn(dotR, w - dotR), cy)
            )
        }
    }
}

// ── Small icon button ─────────────────────────────────────────────────────────

@Composable
private fun CtrlIconBtn(
    icon: ImageVector,
    tint: Color = Color.White.copy(alpha = 0.82f),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() },
                indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

// ── Skip segment button ───────────────────────────────────────────────────────

@Composable
private fun SkipSegmentButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .clickable(interactionSource = remember { MutableInteractionSource() },
                indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.SkipNext, null, tint = Color.Black, modifier = Modifier.size(16.dp))
        Text("Skip", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

private fun formatMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
