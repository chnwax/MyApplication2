package com.example.myapplication

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.app.ActivityCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.myapplication.ui.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var progressRepository: ProgressRepository
    @Inject lateinit var settingsStore: SettingsStore
    private val settingsViewModel: SettingsViewModel by viewModels()

    // Auto Tailscale: connect on foreground when on cellular. The DISCONNECT is
    // delegated to the Bateria app — a backgrounded Activity gets frozen/killed by
    // Android before a postDelayed timer fires, so its persistent FGS runs the
    // grace timer + disconnect reliably instead. Only manage a tunnel WE started.
    private var vpnManaged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        lifecycleScope.launch { progressRepository.loadFromFirestore() }
        setContent {
            val theme by settingsViewModel.selectedTheme.collectAsStateWithLifecycle()
            AnimeTheme(theme = theme) {
                AppNavigation()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        BateriaBridge.signalForeground(this)         // cancel any pending disconnect
        if (!settingsStore.offlineNow && TailscaleController.isCellular(this)) {
            vpnManaged = true
            TailscaleController.connect(this)
        }
    }

    override fun onStop() {
        super.onStop()
        progressRepository.saveToFirestoreAsync(lifecycleScope)
        if (vpnManaged) {
            // Hand the disconnect to Bateria's persistent service — its grace timer
            // survives this Activity being frozen/killed in the background.
            BateriaBridge.signalBackground(this)
        }
    }
}

private data class TabItem(
    val route:        String,
    val icon:         ImageVector,
    val iconSelected: ImageVector,
    val label:        String
)

private val allTabs = listOf(
    TabItem("home",     Icons.Outlined.Home,   Icons.Filled.Home,   "Główna"),
    TabItem("search",   Icons.Outlined.Search, Icons.Filled.Search, "Szukaj"),
    TabItem("settings", Icons.Outlined.Menu,   Icons.Filled.Menu,   "Więcej"),
    TabItem("secret",   Icons.Outlined.Lock,   Icons.Filled.Lock,   "X"),
)

@Composable
private fun AppNavigation() {
    val navController  = rememberNavController()
    val seriesViewModel: SeriesViewModel = hiltViewModel()
    val seriesState    by seriesViewModel.seriesScreenState.collectAsStateWithLifecycle()
    val serverUrl      by seriesViewModel.serverUrl.collectAsStateWithLifecycle()
    val progressLoaded by seriesViewModel.progressLoaded.collectAsStateWithLifecycle()
    val thumbFetch     by seriesViewModel.thumbFetch.collectAsStateWithLifecycle()
    val missingThumbs  by seriesViewModel.missingThumbPrompt.collectAsStateWithLifecycle()

    // Delay lets wifiSsidFlow callback fire and serverUrl stabilize before first load.
    // LaunchedEffect restarts on each serverUrl change — intermediate URLs cancel the delay.
    LaunchedEffect(serverUrl) {
        delay(300L)
        seriesViewModel.loadSeries()
    }

    var splashVisible by remember { mutableStateOf(true) }
    LaunchedEffect(seriesState.isLoading, seriesState.series.size, seriesState.error, progressLoaded) {
        if (splashVisible && !seriesState.isLoading &&
            (seriesState.series.isNotEmpty() || seriesState.error != null) &&
            progressLoaded
        ) {
            splashVisible = false
        }
    }

    // Missing-thumbnails prompt drives a frosted blur over the whole app behind it.
    // Blur is applied instantly (no tween) so it appears in lock-step with the card —
    // an animated blur lagged a beat behind the dialog.
    val promptVisible = missingThumbs != null && missingThumbs!! > 0 && !thumbFetch.active && !splashVisible
    val contentBlur = if (promptVisible) 22.dp else 0.dp

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController    = navController,
            startDestination = Tabs,
            modifier         = Modifier.fillMaxSize().blur(contentBlur)
        ) {
            composable<Tabs> {
                TabsScreen(
                    onSeriesClick    = { seriesName -> navController.navigate(Details(seriesName)) },
                    onSeriesPlay     = { seriesName, episodeIdx -> navController.navigate(Player(seriesName, episodeIdx)) },
                    onDownloadsClick = { navController.navigate(Downloads) },
                    seriesViewModel  = seriesViewModel
                )
            }

            composable<Downloads> {
                DownloadsScreen(onBack = { navController.popBackStack() })
            }

            composable<Details> { back ->
                val args = back.toRoute<Details>()
                SeriesDetailScreen(
                    seriesName     = args.seriesName,
                    onBack         = { navController.popBackStack() },
                    onEpisodeClick = { idx -> navController.navigate(Player(args.seriesName, idx)) }
                )
            }

            composable<Player> { back ->
                val args = back.toRoute<Player>()
                PlayerScreen(
                    seriesName   = args.seriesName,
                    episodeIndex = args.episodeIdx,
                    onBack       = { navController.popBackStack() }
                )
            }
        }

        // Full-screen splash overlay (manual fade — AnimatedVisibility mis-sized it)
        val splashAlpha by animateFloatAsState(
            targetValue   = if (splashVisible) 1f else 0f,
            animationSpec = tween(400),
            label         = "splashFade"
        )
        if (splashAlpha > 0f) {
            Box(modifier = Modifier.fillMaxSize().alpha(splashAlpha)) {
                SplashScreen()
            }
        }

        // Modal loading screen while the user's "Pobierz teraz" bulk fetch runs.
        // App is unusable until missing thumbnails finish (input blocked).
        if (thumbFetch.active) {
            ThumbDownloadOverlay(
                done     = thumbFetch.done,
                total    = thumbFetch.total,
                onCancel = { seriesViewModel.cancelThumbFetch() }
            )
        }

        // On entry: if thumbnails are missing, ask whether to download them.
        if (promptVisible) {
            MissingThumbsDialog(
                count     = missingThumbs ?: 0,
                onConfirm = { seriesViewModel.confirmThumbDownload() },
                onDismiss = { seriesViewModel.dismissThumbPrompt() }
            )
        }
    }
}

/** Polish plural for "miniatura" (thumbnail): 1 → miniatura, 2-4 → miniatury, else miniatur. */
private fun thumbPlural(n: Int): String = when {
    n == 1 -> "miniatura"
    n % 10 in 2..4 && (n % 100 < 12 || n % 100 > 14) -> "miniatury"
    else -> "miniatur"
}

/**
 * Modern, frosted "missing thumbnails" prompt. Full-screen dim scrim (the app behind is
 * blurred by the caller), centered glass card with an accent halo icon, gradient primary
 * action and ghost dismiss. Tapping the scrim dismisses.
 */
@Composable
private fun MissingThumbsDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    // Gentle breathing halo behind the icon badge.
    val pulse by rememberInfiniteTransition(label = "haloPulse").animateFloat(
        initialValue  = 0.55f,
        targetValue   = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label         = "halo"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    0f to ColorAccent.copy(alpha = 0.10f),
                    0.6f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Black.copy(alpha = 0.72f)
                )
            )
            // Tap outside the card = dismiss.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .padding(horizontal = 30.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.16f),
                        1f to Color.White.copy(alpha = 0.03f)
                    ),
                    shape = RoundedCornerShape(30.dp)
                )
                .background(
                    Brush.verticalGradient(
                        0f to lerp(ColorSurface, ColorAccent, 0.05f).copy(alpha = 0.97f),
                        1f to ColorBackground.copy(alpha = 0.97f)
                    )
                )
                // Consume taps on the card so they don't bubble to the scrim.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(horizontal = 26.dp, vertical = 30.dp)
        ) {
            // Accent halo + icon badge.
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .alpha(pulse * 0.5f)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                0f to ColorAccent.copy(alpha = 0.55f),
                                1f to Color.Transparent
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                0f to lerp(ColorAccent, Color.White, 0.18f),
                                1f to ColorAccent
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector        = Icons.Default.Image,
                        contentDescription = null,
                        tint               = ColorOnAccent,
                        modifier           = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text       = "Brakuje miniatur",
                color      = ColorTextPrimary,
                fontFamily = SerifDisplay,
                fontSize   = 23.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text      = "Znaleziono $count ${thumbPlural(count)} do pobrania. Pobrać je teraz?",
                color     = ColorTextMuted,
                fontSize  = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Row(
                modifier              = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Ghost dismiss.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Nie", color = ColorTextMuted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                // Gradient primary.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                0f to lerp(ColorAccent, Color.White, 0.12f),
                                1f to ColorAccent
                            )
                        )
                        .clickable { onConfirm() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Tak, pobierz", color = ColorOnAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ThumbDownloadOverlay(done: Int, total: Int, onCancel: () -> Unit) {
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Swallow ALL taps so the app underneath can't be used mid-fetch.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .background(
                Brush.verticalGradient(
                    0.00f to lerp(ColorBackground, ColorAccent, 0.30f),
                    0.35f to lerp(ColorBackground, ColorAccent, 0.10f),
                    0.70f to ColorBackground,
                    1.00f to lerp(ColorBackground, ColorAccent, 0.16f)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp)
        ) {
            Text(
                text       = "Pobieranie miniatur",
                color      = ColorTextPrimary,
                fontFamily = SerifDisplay,
                fontSize   = 22.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text     = if (total > 0) "$done / $total" else "Szukam brakujących…",
                color    = ColorTextMuted,
                fontSize = 14.sp
            )
            LinearProgressIndicator(
                progress   = { fraction },
                modifier   = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color      = ColorAccent,
                trackColor = ColorSurface2
            )
            TextButton(onClick = onCancel) {
                Text("Anuluj", color = ColorTextMuted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun TabsScreen(
    onSeriesClick:    (String) -> Unit,
    onSeriesPlay:     (String, Int) -> Unit,
    onDownloadsClick: () -> Unit,
    seriesViewModel:  SeriesViewModel
) {
    var secretUnlocked by remember { mutableStateOf(false) }
    val tabCount        = if (secretUnlocked) 4 else 3
    val visibleTabs     = remember(tabCount) { allTabs.take(tabCount) }
    val pagerState      = rememberPagerState(pageCount = { tabCount })
    val scope           = rememberCoroutineScope()
    val focusManager    = LocalFocusManager.current

    // Defeat process-death restore. Two restored bits conspire to open on Search:
    //  1) pagerState's saver restores the last-viewed page (1 = Search).
    //  2) Compose restores focus to SearchScreen's text field, and a focused child
    //     pulls the pager back to its page — so scrolling to 0 alone loses the race
    //     while that field stays composed. beyondViewportPageCount = 0 (below) keeps
    //     the off-screen Search page out of composition, so there's no field to refocus.
    LaunchedEffect(Unit) {
        pagerState.scrollToPage(0)
        focusManager.clearFocus(force = true)
    }

    Box(
        modifier = Modifier.fillMaxSize().background(ColorBackground)
    ) {
        // Pager — full screen, content scrolls under nav bar
        HorizontalPager(
            state                   = pagerState,
            modifier                = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,   // don't precompose Search off-screen — its restored-focus field yanks the pager to it on cold start
            flingBehavior           = PagerDefaults.flingBehavior(
                state                   = pagerState,
                snapPositionalThreshold = 0.15f
            )
        ) { page ->
            when (page) {
                0 -> HomeScreen(
                    onSeriesClick = onSeriesClick,
                    onSeriesPlay  = onSeriesPlay,
                    viewModel     = seriesViewModel
                )
                1 -> SearchScreen(
                    onSeriesClick = onSeriesClick,
                    viewModel     = seriesViewModel
                )
                2 -> SettingsScreen(
                    onDownloadsClick = onDownloadsClick,
                    onSecretUnlock   = { secretUnlocked = true }
                )
                3 -> SecretScreen()
            }
        }

        // ── Gradient pod navem — miękki, półprzezroczysty scrim ─────────────────
        // Treść pozostaje widoczna pod pillem (prześwituje przez gradient),
        // tylko stopniowo ciemnieje ku dolnej krawędzi — jak na mockupie.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(170.dp)
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.40f to ColorBackground.copy(alpha = 0.35f),
                        0.70f to ColorBackground.copy(alpha = 0.65f),
                        1.00f to ColorBackground.copy(alpha = 0.90f)
                    )
                )
        )

        // ── Floating glass nav pill ────────────────────────────────────────────
        val density = LocalDensity.current
        val sysNavBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        val inactive  = ColorTextMuted
        val pillShape = RoundedCornerShape(26.dp)

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start  = 22.dp,
                    end    = 22.dp,
                    bottom = (if (sysNavBottom > 0.dp) sysNavBottom else 14.dp) + 6.dp
                )
                .fillMaxWidth()
                .shadow(18.dp, pillShape, clip = false)
                .clip(pillShape)
                .background(ColorGlass)
                .border(1.dp, ColorHairline, pillShape)
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            visibleTabs.forEachIndexed { index, tab ->
                val selected = pagerState.currentPage == index
                val scale by animateFloatAsState(
                    targetValue   = if (selected) 1.05f else 1.0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label         = "tab_scale_$index"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication        = null
                        ) { scope.launch { pagerState.animateScrollToPage(index) } }
                        .padding(horizontal = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .width(52.dp)
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (selected) Modifier.background(
                                    Brush.verticalGradient(
                                        listOf(
                                            lerp(ColorAccent, Color.White, 0.14f),
                                            lerp(ColorAccent, Color.Black, 0.26f)
                                        )
                                    )
                                ) else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector        = if (selected) tab.iconSelected else tab.icon,
                            contentDescription = tab.label,
                            tint               = if (selected) ColorOnAccent else inactive,
                            modifier           = Modifier.size(21.dp).scale(scale)
                        )
                    }
                    Text(
                        text       = tab.label,
                        color      = if (selected) ColorTextPrimary else inactive,
                        fontSize   = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    val transition = rememberInfiniteTransition(label = "splash")
    val pulse by transition.animateFloat(
        initialValue  = 1f,
        targetValue   = 1.09f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )

    // Full-bleed gradient across the whole screen (no flat-grey band, no edges).
    // Opaque accent-tinted stops so it reads as one continuous wash top→bottom.
    val bg     = ColorBackground
    val accent = ColorAccent
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to lerp(bg, accent, 0.30f),
                    0.35f to lerp(bg, accent, 0.10f),
                    0.70f to bg,
                    1.00f to lerp(bg, accent, 0.16f)
                )
            )
    ) {
        // Centered badge + name
        Column(
            modifier            = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .scale(pulse)
                    .clip(RoundedCornerShape(28.dp))
                    .background(ColorAccent),
                contentAlignment = Alignment.Center
            ) {
                Text("A", color = ColorOnAccent, fontFamily = SerifDisplay, fontSize = 50.sp, fontWeight = FontWeight.Medium)
            }
            Text(
                text          = "Anime",
                color         = ColorTextPrimary,
                fontFamily    = SerifDisplay,
                fontSize      = 26.sp,
                fontWeight    = FontWeight.Medium,
                letterSpacing = 1.sp
            )
        }

        // Loading bar pinned near the bottom
        Column(
            modifier            = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LinearProgressIndicator(
                modifier   = Modifier.width(140.dp).height(3.dp).clip(CircleShape),
                color      = ColorAccent,
                trackColor = ColorSurface2
            )
            Text("Ładowanie…", color = ColorTextMuted, fontSize = 12.sp, letterSpacing = 1.sp)
        }
    }
}
