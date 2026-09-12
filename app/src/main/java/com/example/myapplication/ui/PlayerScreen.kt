@file:OptIn(ExperimentalFoundationApi::class)

package com.example.myapplication.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.myapplication.AnimeApp
import com.example.myapplication.EpisodeSegment
import com.example.myapplication.EpisodeSegments
import com.example.myapplication.PlayerViewModel
import com.example.myapplication.prettyEpisodeName
import com.example.myapplication.TrackPrefsStore
import com.example.myapplication.activeAt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

// ═════════════════════════════════════════════════════════════════════════════
//  PLAYER
//
//  Obraz jest ekranem. Sterowanie wygasza się po 3,5 s i wraca po dotknięciu.
//  Dwa osobne układy: poziomy (pełny kadr, nakładka) i pionowy (kadr u góry,
//  panel sterowania i lista odcinków pod spodem). Gesty: podwójne dotknięcie
//  po bokach przewija ±10 s, dotknięcie gdziekolwiek pokazuje/chowa sterowanie.
//  Jasność i głośność zostają przy systemie — od tego są przyciski telefonu.
// ═════════════════════════════════════════════════════════════════════════════

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean
)

private val SegColors = mapOf(
    "prologue" to Color(0xFFF87171),
    "intro"    to Color(0xFFFBBF24),
    "opening"  to Color(0xFF38BDF8),
    "outro"    to Color(0xFF818CF8),
    "ending"   to Color(0xFFF472B6),
    "credits"  to Color(0xFF34D399),
    "epilogue" to Color(0xFFFB923C),
)

/**
 * Przycisk „POMIŃ …" przeżywa schowanie sterowania: stoi jeszcze sekundę w pełnej
 * widoczności, a dopiero potem gaśnie przez pół sekundy. Przez cały ten czas
 * działa, więc da się go trafić długo po zniknięciu paska.
 */
private const val SKIP_HOLD_MS = 1_000
private const val SKIP_FADE_MS = 500

private val SegLabels = listOf(
    "prologue" to "Prolog", "intro" to "Intro", "opening" to "Opening",
    "outro" to "Outro", "ending" to "Ending", "credits" to "Napisy", "epilogue" to "Epilog"
)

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
    val episodeFiles   by viewModel.episodeList.collectAsStateWithLifecycle()
    val scope          = rememberCoroutineScope()
    val trackPrefs     = remember { TrackPrefsStore(context) }
    val haptics        = rememberHaptics()

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Orientacja: wchodzimy w poziom (tak ogląda się seriale), ale użytkownik może
    // przełączyć na pion — wtedy dostaje inny, własny układ sterowania.
    var wantLandscape by remember { mutableStateOf(true) }
    LaunchedEffect(wantLandscape) {
        activity?.requestedOrientation =
            if (wantLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
    DisposableEffect(Unit) {
        onDispose {
            // Back to portrait — menu is portrait-locked (matches manifest default).
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            // Ensure screen-on flag is always cleared on exit, even if the
            // LaunchedEffect(isPlaying) below didn't fire a final clear.
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Poziom = pełny kadr (paski systemowe schowane, wracają gestem). Pion ma
    // własny układ z belką pod paskiem stanu, więc tam paski zostają widoczne.
    LaunchedEffect(isLandscape) {
        val ctrl = activity?.window?.insetsController
        ctrl?.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isLandscape) ctrl?.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
        else             ctrl?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
    }
    DisposableEffect(Unit) {
        onDispose {
            activity?.window?.insetsController
                ?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
        }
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
    var playbackSpeed  by remember { mutableFloatStateOf(1f) }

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
    var autoRetryCount    by remember { mutableIntStateOf(0) }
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

    var isPlaying by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(false) }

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

    // ── Widoczność sterowania ─────────────────────────────────────────────────

    var controlsVisible by remember { mutableStateOf(true) }
    var panel           by remember { mutableStateOf<PlayerPanelKind?>(null) }
    var hideJob         by remember { mutableStateOf<Job?>(null) }

    fun scheduleHide() {
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(3_500)
            if (panel == null) controlsVisible = false
        }
    }
    fun showControls() { controlsVisible = true; scheduleHide() }
    LaunchedEffect(Unit) { scheduleHide() }

    // ── Nakładki gestów: przewijanie, jasność, głośność ───────────────────────

    var seekBadge     by remember { mutableIntStateOf(0) }      // sekundy, +/-
    var seekBadgeSide by remember { mutableIntStateOf(0) }      // -1 lewo, 1 prawo

    LaunchedEffect(seekBadge) {
        if (seekBadge != 0) { delay(800); seekBadge = 0 }
    }

    fun seekBy(deltaMs: Long) {
        val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        exoPlayer.seekTo((exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur))
    }

    val episodeTitle = remember(playerState.episodeFilename, playerState.episodeIndex) {
        prettyEpisodeName(playerState.episodeFilename, playerState.seriesName, playerState.episodeIndex)
    }
    val seasonLabel = remember(playerState.episodeFilename) {
        playerState.episodeFilename.substringBeforeLast('/', "").takeIf { it.isNotBlank() }
    }

    BackHandler {
        if (panel != null) panel = null
        else { exoPlayer.pause(); viewModel.onPlayerClosed(); onBack() }
    }


    // ── UI ────────────────────────────────────────────────────────────────────

    val pos = rememberPlayerPosition(
        exoPlayer      = exoPlayer,
        segments       = segments,
        autoSkip       = autoSkip,
        isSkipCooldown = { skipCooldown },
        onSaveProgress = { p, d -> viewModel.onPlaybackPositionChanged(p, d) }
    )

    val data = ControlsData(
        seriesName    = playerState.seriesName,
        episodeTitle  = episodeTitle,
        seasonLabel   = seasonLabel,
        episodeIndex  = playerState.episodeIndex,
        totalEpisodes = playerState.totalEpisodes,
        isPlaying     = isPlaying,
        segments      = segments,
        speed         = playbackSpeed,
        subsOn        = subtitlesEnabled,
        hasTracks     = audioTracks.size > 1 || subtitleTracks.isNotEmpty()
    )

    val actions = ControlsActions(
        onBack        = { exoPlayer.pause(); viewModel.onPlayerClosed(); onBack() },
        onPlayPause   = {
            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            haptics.tick(); scheduleHide()
        },
        onSeek        = { v -> pos.beginDrag(v) },
        onSeekDone    = { v -> pos.endDrag(exoPlayer, v); scheduleHide() },
        onBack10      = { seekBy(-10_000); scheduleHide() },
        onFwd10       = { seekBy(10_000); scheduleHide() },
        onPrevEpisode = {
            val prev = playerState.episodeIndex - 1
            if (prev >= 0) {
                haptics.confirm()
                viewModel.preparePlayer(playerState.seriesName, prev)
                scheduleHide()
            }
        },
        onNextEpisode = { haptics.confirm(); viewModel.onEpisodeCompleted(); scheduleHide() },
        onPanel       = { kind -> panel = kind; hideJob?.cancel(); controlsVisible = true },
        onRotate      = { wantLandscape = !wantLandscape; haptics.tick(); scheduleHide() },
        onInteract    = { scheduleHide() }
    )

    val onToggleControls: () -> Unit = {
        if (panel != null) panel = null
        else if (controlsVisible) { hideJob?.cancel(); controlsVisible = false }
        else showControls()
    }

    val onRetry: () -> Unit = {
        playbackError  = null
        autoRetryCount = 0  // manual reset — user explicitly chose to retry
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    val onSeekLeft: () -> Unit = {
        seekBy(-10_000)
        seekBadgeSide = -1
        seekBadge = if (seekBadge < 0) seekBadge - 10 else -10
        haptics.tick()
        if (controlsVisible) scheduleHide()
    }

    val onSeekRight: () -> Unit = {
        seekBy(10_000)
        seekBadgeSide = 1
        seekBadge = if (seekBadge > 0) seekBadge + 10 else 10
        haptics.tick()
        if (controlsVisible) scheduleHide()
    }

    val onSkipSegment: (Double) -> Unit = { endSec ->
        skipCooldown = true
        haptics.confirm()
        exoPlayer.seekTo((endSec * 1000).toLong() + 500L)
        if (controlsVisible) showControls()
        scope.launch { delay(2_000); skipCooldown = false }
    }

    Box(Modifier.fillMaxSize().background(if (isLandscape) Color.Black else ColorBackground)) {

        if (isLandscape) {
            VideoStage(
                modifier         = Modifier.fillMaxSize(),
                exoPlayer        = exoPlayer,
                buffering        = buffering,
                error            = playbackError,
                seekBadge        = seekBadge,
                seekBadgeSide    = seekBadgeSide,
                onRetry          = onRetry,
                onToggleControls = onToggleControls,
                onSeekLeft       = onSeekLeft,
                onSeekRight      = onSeekRight
            )

            // Sterowanie nie znika skokiem — wygasza się i wraca po dotknięciu.
            val controlsAlpha by animateFloatAsState(
                targetValue   = if (controlsVisible) 1f else 0f,
                animationSpec = tween(
                    durationMillis = if (controlsVisible) K.ENTER else 280,
                    easing         = K.EaseOut
                ),
                label = "controlsFade"
            )
            if (controlsAlpha > 0.01f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = controlsAlpha }) {
                    LandscapeControls(data = data, actions = actions, pos = pos)
                }
            }

            SkipOverlay(
                pos       = pos,
                cooldown  = skipCooldown,
                uiVisible = controlsVisible,
                modifier  = Modifier
                    .align(Alignment.BottomEnd)
                    // Przycisk pokazuje się już tylko razem ze sterowaniem, więc trzyma stałą
                    // wysokość — inaczej „uciekałby" w dół w trakcie wygaszania.
                    // 62 dp = tuż nad wierszem z czasem, bez zachodzenia na niego.
                    .padding(end = K.gutter, bottom = 62.dp),
                onSkip   = onSkipSegment
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = statusBarInset())
                        .height(44.dp)
                        .padding(horizontal = K.s2),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz",
                        size = 44.dp, onClick = actions.onBack)
                    Spacer(Modifier.weight(1f))
                    KIconButton(Icons.Outlined.ScreenRotation, "Pełny ekran",
                        size = 44.dp, onClick = actions.onRotate)
                }

                Box(Modifier.fillMaxWidth()) {
                    VideoStage(
                        modifier         = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        exoPlayer        = exoPlayer,
                        buffering        = buffering,
                        error            = playbackError,
                        seekBadge        = seekBadge,
                        seekBadgeSide    = seekBadgeSide,
                        onRetry          = onRetry,
                        onToggleControls = onToggleControls,
                        onSeekLeft       = onSeekLeft,
                        onSeekRight      = onSeekRight
                    )
                    SkipOverlay(
                        pos       = pos,
                        cooldown  = skipCooldown,
                        // Pion nie chowa panelu, więc przycisk nie ma za czym znikać.
                        uiVisible = true,
                        modifier  = Modifier.align(Alignment.BottomEnd).padding(K.s3),
                        onSkip    = onSkipSegment
                    )
                }

                PortraitPanel(
                    modifier      = Modifier.weight(1f),
                    data          = data,
                    actions       = actions,
                    pos           = pos,
                    episodeFiles  = episodeFiles,
                    onPickEpisode = { idx ->
                        haptics.confirm()
                        viewModel.preparePlayer(playerState.seriesName, idx)
                    }
                )
            }
        }

        // ── Panele boczne / dolne ─────────────────────────────────────────────
        when (panel) {
            PlayerPanelKind.TRACKS -> PlayerPanel(
                landscape = isLandscape,
                label     = "Ścieżki",
                onDismiss = { panel = null; scheduleHide() }
            ) {
                if (audioTracks.isNotEmpty()) {
                    PanelLabel("Audio")
                    audioTracks.forEach { opt ->
                        PanelOption(opt.label, opt.isSelected) { selectAudioTrack(opt) }
                    }
                }
                if (subtitleTracks.isNotEmpty()) {
                    Spacer(Modifier.height(K.s5))
                    PanelLabel("Napisy")
                    PanelOption("Wyłączone", !subtitlesEnabled) { selectSubtitleTrack(null) }
                    subtitleTracks.forEach { opt ->
                        PanelOption(opt.label, subtitlesEnabled && opt.isSelected) { selectSubtitleTrack(opt) }
                    }
                }
            }

            PlayerPanelKind.SETTINGS -> PlayerPanel(
                landscape = isLandscape,
                label     = "Odtwarzanie",
                onDismiss = { panel = null; scheduleHide() }
            ) {
                PanelLabel("Prędkość")
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                    PanelOption(if (s == 1f) "1×" else "${s}×", playbackSpeed == s) {
                        playbackSpeed = s
                        exoPlayer.setPlaybackSpeed(s)
                    }
                }
                Spacer(Modifier.height(K.s5))
                PanelLabel("Pomijaj automatycznie")
                SegLabels.forEach { (key, label) ->
                    PanelOption(label, key in autoSkip) {
                        viewModel.toggleAutoSkip(key)
                        val newSet = if (key in autoSkip) autoSkip - key else autoSkip + key
                        trackPrefs.setAutoSkip(newSet)
                        haptics.tick()
                    }
                }
            }

            PlayerPanelKind.EPISODES -> PlayerPanel(
                landscape = isLandscape,
                label     = "Odcinki",
                onDismiss = { panel = null; scheduleHide() }
            ) {
                EpisodePicker(
                    files   = episodeFiles,
                    series  = playerState.seriesName,
                    current = playerState.episodeIndex,
                    onPick  = { idx ->
                        haptics.confirm()
                        viewModel.preparePlayer(playerState.seriesName, idx)
                        panel = null
                        scheduleHide()
                    }
                )
            }

            null -> Unit
        }
    }
}
// ── Model danych sterowania ───────────────────────────────────────────────────

private enum class PlayerPanelKind { TRACKS, SETTINGS, EPISODES }

private data class ControlsData(
    val seriesName: String,
    val episodeTitle: String,
    val seasonLabel: String?,
    val episodeIndex: Int,
    val totalEpisodes: Int,
    val isPlaying: Boolean,
    val segments: EpisodeSegments,
    val speed: Float,
    val subsOn: Boolean,
    val hasTracks: Boolean
)

private data class ControlsActions(
    val onBack: () -> Unit,
    val onPlayPause: () -> Unit,
    val onSeek: (Float) -> Unit,
    val onSeekDone: (Float) -> Unit,
    val onBack10: () -> Unit,
    val onFwd10: () -> Unit,
    val onPrevEpisode: () -> Unit,
    val onNextEpisode: () -> Unit,
    val onPanel: (PlayerPanelKind) -> Unit,
    val onRotate: () -> Unit,
    val onInteract: () -> Unit
)

// ── Pozycja odtwarzania ───────────────────────────────────────────────────────

/**
 * Uchwyt stanu pozycji. Trzymany osobno od reszty ekranu, żeby tykanie co 500 ms
 * rekomponowało wyłącznie te elementy, które naprawdę czytają czas — a nie całą
 * powierzchnię wideo z AndroidView i warstwą gestów.
 */
@Stable
private class PlayerPosition {
    var positionMs    by mutableLongStateOf(0L)
    var durationMs    by mutableLongStateOf(0L)
    var slider        by mutableFloatStateOf(0f)
    var dragging      by mutableStateOf(false)
    var activeSegment by mutableStateOf<Pair<String, EpisodeSegment>?>(null)

    fun beginDrag(v: Float) { dragging = true; slider = v }

    fun endDrag(player: ExoPlayer, v: Float) {
        dragging = false
        val dur = player.duration.takeIf { it > 0L } ?: 0L
        if (dur > 0L) player.seekTo((v * dur).toLong())
    }
}

@Composable
private fun rememberPlayerPosition(
    exoPlayer: ExoPlayer,
    segments: EpisodeSegments,
    autoSkip: Set<String>,
    isSkipCooldown: () -> Boolean,
    onSaveProgress: (Long, Long) -> Unit
): PlayerPosition {
    val state = remember { PlayerPosition() }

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
            state.positionMs = pos
            state.durationMs = dur
            if (!state.dragging && dur > 0L) state.slider = (pos.toFloat() / dur).coerceIn(0f, 1f)
            if (!playing) continue  // skip progress save and segment checks while paused
            ticks++
            if (ticks % 2 == 0) onSaveProgress(pos, dur)

            val seg = segments.activeAt(pos / 1000.0)
            state.activeSegment = seg
            if (!isSkipCooldown() && seg != null && seg.first in autoSkip) {
                val endMs = (seg.second.end * 1000).toLong() + 500L
                if (lastAutoSkippedEnd != endMs) {
                    lastAutoSkippedEnd = endMs
                    exoPlayer.seekTo(endMs)
                }
            }
        }
    }
    return state
}

// ── Powierzchnia wideo + gesty ────────────────────────────────────────────────

@Composable
private fun VideoStage(
    modifier: Modifier,
    exoPlayer: ExoPlayer,
    buffering: Boolean,
    error: String?,
    seekBadge: Int,
    seekBadgeSide: Int,
    onRetry: () -> Unit,
    onToggleControls: () -> Unit,
    onSeekLeft: () -> Unit,
    onSeekRight: () -> Unit
) {
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
            update   = { view -> view.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )

        GestureZones(
            onToggleControls = onToggleControls,
            onSeekLeft       = onSeekLeft,
            onSeekRight      = onSeekRight
        )

        if (buffering && error == null) {
            CircularProgressIndicator(
                modifier    = Modifier.size(30.dp).align(Alignment.Center),
                color       = ColorAccent,
                strokeWidth = 1.5.dp
            )
        }

        if (error != null) {
            Column(
                modifier            = Modifier.align(Alignment.Center).fillMaxWidth(0.8f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Warning, null, tint = ColorError, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(K.s3))
                Text("BŁĄD ODTWARZANIA", style = T.label, color = Color.White)
                Spacer(Modifier.height(K.s2))
                Text(
                    text      = error,
                    style     = T.body,
                    color     = Color.White.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                    maxLines  = 3,
                    overflow  = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(K.s5))
                KButton("Ponów", filled = false, onClick = onRetry)
            }
        }

        // Znacznik podwójnego dotknięcia.
        if (seekBadge != 0) {
            Box(
                modifier = Modifier
                    .align(if (seekBadgeSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 40.dp)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = K.s4, vertical = K.s3)
            ) {
                Text(
                    text  = (if (seekBadge > 0) "+" else "") + "$seekBadge S",
                    style = T.numBig,
                    color = ColorAccent
                )
            }
        }
    }
}

/**
 * Trzy pionowe pasy. Środek reaguje na pojedyncze dotknięcie NATYCHMIAST (nie
 * czeka na drugie), więc pokazanie sterowania nie ma opóźnienia. Boki obsługują
 * podwójne dotknięcie (±10 s) i pionowy przeciąg (jasność / głośność).
 */
@Composable
private fun GestureZones(
    onToggleControls: () -> Unit,
    onSeekLeft: () -> Unit,
    onSeekRight: () -> Unit
) {
    Row(Modifier.fillMaxSize()) {
        SideZone(weight = 1f, onDoubleTap = onSeekLeft,  onTap = onToggleControls)
        Box(
            Modifier
                .weight(0.8f)
                .fillMaxHeight()
                .pointerInput(Unit) { detectTapGestures(onTap = { onToggleControls() }) }
        )
        SideZone(weight = 1f, onDoubleTap = onSeekRight, onTap = onToggleControls)
    }
}

@Composable
private fun RowScope.SideZone(
    weight: Float,
    onDoubleTap: () -> Unit,
    onTap: () -> Unit
) {
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() })
            }
    )
}

// ── Pominięcie intro / outro ──────────────────────────────────────────────────

@Composable
private fun SkipOverlay(
    pos: PlayerPosition,
    cooldown: Boolean,
    uiVisible: Boolean,
    modifier: Modifier = Modifier,
    onSkip: (Double) -> Unit
) {
    val seg     = pos.activeSegment
    val visible = seg != null && !cooldown && uiVisible

    // Ostatni segment trzymany osobno, żeby przycisk miał co wygaszać po tym, jak
    // znacznik minął. Zostaje w kompozycji przez cały segment — dzięki temu
    // schowanie i pokazanie sterowania płynnie go wygasza i przywraca, zamiast
    // wstawiać go skokiem od nowa.
    var shown by remember { mutableStateOf<Pair<String, EpisodeSegment>?>(null) }
    LaunchedEffect(seg) {
        if (seg != null) shown = seg
        else { delay((SKIP_HOLD_MS + SKIP_FADE_MS).toLong()); shown = null }
    }

    // Pojawia się szybko (ma być od razu do kliknięcia), znika z opóźnieniem.
    val alpha by animateFloatAsState(
        targetValue   = if (visible) 1f else 0f,
        animationSpec = if (visible) tween(K.ENTER, easing = K.EaseOut)
                        else tween(SKIP_FADE_MS, delayMillis = SKIP_HOLD_MS, easing = LinearEasing),
        label         = "skipFade"
    )
    val current = shown ?: return

    val label = SegLabels.toMap()[current.first] ?: current.first
    Box(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .background(ColorAccent)
            // Klikalny dopóki widać go na tyle, by w niego celować.
            .kClickable(enabled = alpha > 0.15f, pressAlpha = 0.15f) { onSkip(current.second.end) }
            .padding(horizontal = K.s5, vertical = K.s3)
    ) {
        Text("POMIŃ ${label.uppercase()}", style = T.button, color = ColorOnAccent)
    }
}

// ── Sterowanie: poziom ────────────────────────────────────────────────────────


// Sterowanie leży wprost na obrazie — bez przyciemnionych belek. Czytelność
// zapewnia miękki cień pod tekstem, który na jasnych kadrach robi kontrast,
// a na ciemnych jest niewidoczny.
private val VideoTextShadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 10f)

private fun TextStyle.onVideo(): TextStyle = copy(shadow = VideoTextShadow)

@Composable
private fun BoxScope.LandscapeControls(
    data: ControlsData,
    actions: ControlsActions,
    pos: PlayerPosition
) {
    val sideInset = maxOf(displayCutoutInset(), K.s5)

    // Górna belka — bez tła, prosto na obrazie.
    Row(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(horizontal = sideInset, vertical = K.s2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz", tint = Color.White, onClick = actions.onBack)
        Spacer(Modifier.width(K.s2))
        Column(Modifier.weight(1f)) {
            Text(
                text     = data.seriesName.uppercase(),
                style    = T.label.onVideo(),
                color    = Color.White.copy(alpha = 0.65f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("%02d".format(data.episodeIndex + 1), style = T.num.onVideo(), color = ColorAccent)
                Spacer(Modifier.width(K.s2))
                Text(
                    text     = data.episodeTitle,
                    style    = T.titleSmall.onVideo(),
                    color    = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        KIconButton(Icons.Outlined.ScreenRotation, "Obróć", tint = Color.White, onClick = actions.onRotate)
        if (data.hasTracks) {
            KIconButton(
                icon               = Icons.Outlined.ClosedCaption,
                contentDescription = "Ścieżki",
                tint               = if (data.subsOn) ColorAccent else Color.White,
                onClick            = { actions.onPanel(PlayerPanelKind.TRACKS) }
            )
        }
        KIconButton(Icons.Outlined.Tune, "Odtwarzanie", tint = Color.White) {
            actions.onPanel(PlayerPanelKind.SETTINGS)
        }
        KIconButton(Icons.Outlined.FormatListNumbered, "Wybierz odcinek", tint = Color.White) {
            actions.onPanel(PlayerPanelKind.EPISODES)
        }
        // „Następny odcinek" przy samej krawędzi — najczęstsza akcja w playerze.
        if (data.episodeIndex < data.totalEpisodes - 1) {
            KIconButton(Icons.Filled.SkipNext, "Następny odcinek", tint = Color.White,
                onClick = actions.onNextEpisode)
        }
    }

    // Transport na środku.
    Row(
        modifier              = Modifier.align(Alignment.Center),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(56.dp)
    ) {
        TransportButton(Icons.Filled.Replay10, "Cofnij 10 s", 34.dp, actions.onBack10)
        TransportButton(
            icon    = if (data.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            desc    = if (data.isPlaying) "Pauza" else "Odtwórz",
            size    = 54.dp,
            onClick = actions.onPlayPause
        )
        TransportButton(Icons.Filled.Forward10, "Do przodu 10 s", 34.dp, actions.onFwd10)
    }

    // Dolny blok — sam pomiar czasu. Przyciski odcinków przeniosły się do górnej
    // belki, więc tu zostaje czas i oś, a oś leży na samej krawędzi ekranu.
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = sideInset)
            .navigationBarsPadding()
            .padding(bottom = K.s1)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(formatMs(pos.positionMs), style = T.num.onVideo(), color = Color.White)
            Spacer(Modifier.width(K.s2))
            Text("/", style = T.num.onVideo(), color = Color.White.copy(alpha = 0.35f))
            Spacer(Modifier.width(K.s2))
            Text(formatMs(pos.durationMs), style = T.num.onVideo(), color = Color.White.copy(alpha = 0.55f))

            Spacer(Modifier.weight(1f))

            if (data.speed != 1f) {
                Text("${data.speed}×", style = T.num.onVideo(), color = ColorAccent)
            }
        }

        Timeline(
            progress   = pos.slider,
            dragging   = pos.dragging,
            durationMs = pos.durationMs,
            segments   = data.segments,
            onSeek     = { v -> actions.onSeek(v); actions.onInteract() },
            onSeekDone = actions.onSeekDone,
            modifier   = Modifier.fillMaxWidth()
        )
    }
}

// ── Sterowanie: pion ──────────────────────────────────────────────────────────

/**
 * Układ pionowy jest osobnym projektem, nie ściśniętym poziomem: kadr siedzi pod
 * paskiem stanu, a wszystko, czego dotyka kciuk — oś czasu, transport, lista
 * odcinków — leży w dolnej połowie ekranu i nie znika po 3 sekundach.
 */
@Composable
private fun PortraitPanel(
    modifier: Modifier,
    data: ControlsData,
    actions: ControlsActions,
    pos: PlayerPosition,
    episodeFiles: List<String>,
    onPickEpisode: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(data.episodeIndex, episodeFiles.size) {
        if (episodeFiles.isNotEmpty()) {
            runCatching {
                listState.scrollToItem((data.episodeIndex - 1).coerceIn(0, episodeFiles.lastIndex))
            }
        }
    }

    Column(modifier.fillMaxWidth().background(ColorBackground)) {
        Hairline(color = ColorHairlineStrong)

        Column(Modifier.padding(horizontal = K.gutter).padding(top = K.s4)) {
            Text(
                text     = data.seriesName.uppercase(),
                style    = T.label,
                color    = ColorTextMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(K.s2))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("%02d".format(data.episodeIndex + 1), style = T.numBig, color = ColorAccent)
                Spacer(Modifier.width(K.s3))
                Text(
                    text     = data.episodeTitle,
                    style    = T.title,
                    color    = ColorTextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(K.s4))

        Column(Modifier.padding(horizontal = K.gutter)) {
            Timeline(
                progress   = pos.slider,
                dragging   = pos.dragging,
                durationMs = pos.durationMs,
                segments   = data.segments,
                onSeek     = { v -> actions.onSeek(v); actions.onInteract() },
                onSeekDone = actions.onSeekDone,
                modifier   = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(K.s1))
            Row(Modifier.fillMaxWidth()) {
                Text(formatMs(pos.positionMs), style = T.num, color = ColorTextPrimary)
                Spacer(Modifier.weight(1f))
                Text(formatMs(pos.durationMs), style = T.num, color = ColorTextMuted)
            }
        }

        Spacer(Modifier.height(K.s4))

        // Transport — duże cele w zasięgu kciuka.
        Row(
            modifier              = Modifier.fillMaxWidth().padding(horizontal = K.gutter),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            KIconButton(
                icon               = Icons.Filled.SkipPrevious,
                contentDescription = "Poprzedni odcinek",
                tint               = if (data.episodeIndex > 0) ColorTextPrimary
                                     else ColorTextMuted.copy(alpha = 0.35f),
                enabled            = data.episodeIndex > 0,
                onClick            = actions.onPrevEpisode
            )
            TransportButton(Icons.Filled.Replay10, "Cofnij 10 s", 28.dp, actions.onBack10)
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(ColorAccent)
                    .kClickable(pressAlpha = 0.14f, onClick = actions.onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector        = if (data.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (data.isPlaying) "Pauza" else "Odtwórz",
                    tint               = ColorOnAccent,
                    modifier           = Modifier.size(30.dp)
                )
            }
            TransportButton(Icons.Filled.Forward10, "Do przodu 10 s", 28.dp, actions.onFwd10)
            KIconButton(
                icon               = Icons.Filled.SkipNext,
                contentDescription = "Następny odcinek",
                tint               = if (data.episodeIndex < data.totalEpisodes - 1) ColorTextPrimary
                                     else ColorTextMuted.copy(alpha = 0.35f),
                enabled            = data.episodeIndex < data.totalEpisodes - 1,
                onClick            = actions.onNextEpisode
            )
        }

        Spacer(Modifier.height(K.s4))

        Row(
            modifier              = Modifier.fillMaxWidth().padding(horizontal = K.gutter),
            horizontalArrangement = Arrangement.spacedBy(K.s2)
        ) {
            KChip("Ścieżki", selected = false, modifier = Modifier.weight(1f)) {
                actions.onPanel(PlayerPanelKind.TRACKS)
            }
            KChip(
                label    = if (data.speed == 1f) "Prędkość" else "${data.speed}×",
                selected = data.speed != 1f,
                modifier = Modifier.weight(1f)
            ) { actions.onPanel(PlayerPanelKind.SETTINGS) }
        }

        Spacer(Modifier.height(K.s5))
        SectionLabel("Odcinki", trailing = "${data.totalEpisodes}",
            modifier = Modifier.padding(horizontal = K.gutter))
        Spacer(Modifier.height(K.s2))
        Hairline()

        // Lista odcinków wprost pod sterowaniem — zmiana odcinka bez wychodzenia.
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(episodeFiles, key = { i, _ -> i }) { i, file ->
                PlayerEpisodeRow(
                    index     = i,
                    name      = prettyEpisodeName(file, data.seriesName, i),
                    isCurrent = i == data.episodeIndex,
                    onClick   = { onPickEpisode(i) }
                )
            }
        }
        Spacer(Modifier.height(systemNavInset()))
    }
}

// ── Wspólne elementy ──────────────────────────────────────────────────────────

@Composable
private fun TransportButton(icon: ImageVector, desc: String, size: Dp, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(if (size > 40.dp) 76.dp else 56.dp)
            .kClickable(pressAlpha = 0.10f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(size))
    }
}

/**
 * Oś czasu: włosek, wypełnienie akcentem, pionowa kreska zamiast kropki (kursor
 * kadru), a nad linią kolorowe bloki segmentów intro / outro / napisów.
 */
@Composable
private fun Timeline(
    progress: Float,
    dragging: Boolean,
    durationMs: Long,
    segments: EpisodeSegments,
    onSeek: (Float) -> Unit,
    onSeekDone: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = ColorAccent
    Box(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onSeek((down.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    var last = down.position.x
                    horizontalDrag(down.id) { change ->
                        change.consume()
                        last = change.position.x
                        onSeek((last / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                    onSeekDone((last / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy     = size.height / 2f
            val trackH = if (dragging) 4.dp.toPx() else 2.dp.toPx()
            val w      = size.width
            val px     = (w * progress.coerceIn(0f, 1f))

            drawRect(
                color   = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(0f, cy - trackH / 2f),
                size    = Size(w, trackH)
            )
            // Segmenty (intro / outro / napisy) — bloczki nad linią.
            if (durationMs > 0L) {
                val durF = durationMs.toFloat()
                fun drawSeg(seg: EpisodeSegment?, color: Color) {
                    if (seg == null) return
                    val x0 = (w * (seg.start.toFloat() * 1000f / durF)).coerceIn(0f, w)
                    val x1 = (w * (seg.end.toFloat() * 1000f / durF)).coerceIn(0f, w)
                    if (x1 > x0) drawRect(
                        color   = color.copy(alpha = 0.9f),
                        topLeft = Offset(x0, cy - trackH / 2f - 5.dp.toPx()),
                        size    = Size(x1 - x0, 3.dp.toPx())
                    )
                }
                drawSeg(segments.prologue, SegColors.getValue("prologue"))
                drawSeg(segments.intro,    SegColors.getValue("intro"))
                drawSeg(segments.opening,  SegColors.getValue("opening"))
                drawSeg(segments.outro,    SegColors.getValue("outro"))
                drawSeg(segments.ending,   SegColors.getValue("ending"))
                drawSeg(segments.credits,  SegColors.getValue("credits"))
                drawSeg(segments.epilogue, SegColors.getValue("epilogue"))
            }
            if (px > 0f) {
                drawRect(
                    color   = accent,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size    = Size(px, trackH)
                )
            }
            // Kursor — pionowa kreska, nie kropka.
            val cw = 2.dp.toPx()
            val ch = if (dragging) 20.dp.toPx() else 14.dp.toPx()
            drawRect(
                color   = Color.White,
                topLeft = Offset((px - cw / 2f).coerceIn(0f, (w - cw).coerceAtLeast(0f)), cy - ch / 2f),
                size    = Size(cw, ch)
            )
        }
    }
}

// ── Panel (ścieżki / ustawienia / odcinki) ────────────────────────────────────

@Composable
private fun PlayerPanel(
    landscape: Boolean,
    label: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null,
                onClick           = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter)
                .then(
                    if (landscape) Modifier.fillMaxHeight().width(340.dp)
                    else Modifier.fillMaxWidth().heightIn(max = 440.dp)
                )
                .background(ColorSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication        = null
                ) {}
        ) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(ColorAccent))
            Spacer(Modifier.height(K.s4))
            SectionLabel(label, modifier = Modifier.padding(horizontal = K.gutter))
            Spacer(Modifier.height(K.s3))
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = K.s6)
            ) { content() }
            Spacer(Modifier.height(systemNavInset()))
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(
        text.uppercase(),
        style    = T.meta,
        color    = ColorTextMuted,
        modifier = Modifier.padding(horizontal = K.gutter, vertical = K.s2)
    )
}

@Composable
private fun PanelOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(K.touch)
            .kClickable(onClick = onClick)
            .padding(horizontal = K.gutter),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Filled.Check, null, tint = ColorAccent, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.width(K.s3))
        Text(
            text     = label,
            style    = T.titleSmall,
            color    = if (selected) ColorTextPrimary else ColorTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EpisodePicker(
    files: List<String>,
    series: String,
    current: Int,
    onPick: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(current, files.size) {
        if (files.isNotEmpty()) {
            runCatching { listState.scrollToItem((current - 2).coerceIn(0, files.lastIndex)) }
        }
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
        itemsIndexed(files, key = { i, _ -> i }) { i, file ->
            PlayerEpisodeRow(
                index     = i,
                name      = prettyEpisodeName(file, series, i),
                isCurrent = i == current,
                onClick   = { onPick(i) }
            )
        }
    }
}

@Composable
private fun PlayerEpisodeRow(index: Int, name: String, isCurrent: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(K.rowDense)
            .background(if (isCurrent) ColorElevated else Color.Transparent)
            .kClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(if (isCurrent) ColorAccent else Color.Transparent)
        )
        Spacer(Modifier.width(K.gutter - 2.dp))
        Text(
            text     = "%02d".format(index + 1),
            style    = T.num,
            color    = if (isCurrent) ColorAccent else ColorTextMuted,
            modifier = Modifier.width(28.dp)
        )
        Spacer(Modifier.width(K.s2))
        Text(
            text     = name,
            style    = T.titleSmall,
            color    = if (isCurrent) ColorTextPrimary else ColorTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(K.s3))
    }
}

// ── Pomocnicze ────────────────────────────────────────────────────────────────

private fun formatMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Wcięcie wycięcia ekranu (notch / wyspa) — w poziomie leży z boku. */
@Composable
private fun displayCutoutInset(): Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cutout  = androidx.compose.foundation.layout.WindowInsets.displayCutout
    return with(density) {
        maxOf(
            cutout.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr),
            cutout.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr)
        ).toDp()
    }
}
