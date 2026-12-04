package com.example.myapplication

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.myapplication.ui.*
import com.example.myapplication.ui.UpdateDialog
import com.example.myapplication.update.UpdateUi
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
        // Jednorazowo po przejściu na design KADR: przestaw motyw na nowy.
        lifecycleScope.launch { settingsStore.applyKadrDesignOnce() }
        setContent {
            val theme by settingsViewModel.selectedTheme.collectAsStateWithLifecycle()
            AnimeTheme(theme = theme) {
                AppNavigation()
                UpdateDialog()
            }
        }
        // Nowsza wersja na GitHub Releases → okno „Dostępna aktualizacja” (raz na uruchomienie).
        UpdateUi.checkOnStart(this)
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

// ═════════════════════════════════════════════════════════════════════════════
//  Nawigacja
//
//  Dwa szczyty: TERAZ / ZBIÓR — przesuwane palcem w bok, zawsze w zasięgu
//  kciuka. Szukanie mieszka w Zbiorze, nad samą biblioteką. Ustawienia,
//  Historia, Pobrane i „X" żyją poza paskiem: wchodzi się do nich z nagłówków
//  ekranów, bo używa się ich rzadko.
// ═════════════════════════════════════════════════════════════════════════════

private data class TabItem(val icon: ImageVector, val label: String)

private val kadrTabs = listOf(
    TabItem(Icons.Outlined.PlayCircleOutline, "Teraz"),
    TabItem(Icons.Outlined.GridView,          "Zbiór"),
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

    val promptVisible = missingThumbs != null && missingThumbs!! > 0 && !thumbFetch.active && !splashVisible

    Box(Modifier.fillMaxSize().background(ColorBackground)) {
        NavHost(
            navController    = navController,
            startDestination = Tabs,
            modifier         = Modifier.fillMaxSize()
        ) {
            // Bez wygaszania przy powrocie: ekran schodzący z wierzchu odsłania
            // zakładki od razu, inaczej przez moment prześwituje czarne tło.
            composable<Tabs>(popEnterTransition = { EnterTransition.None }) {
                TabsScreen(
                    onSeriesClick    = { seriesName -> navController.navigate(Details(seriesName)) },
                    onSeriesPlay     = { seriesName, episodeIdx -> navController.navigate(Player(seriesName, episodeIdx)) },
                    onSettingsClick  = { navController.navigate(Settings) },
                    onHistoryClick   = { navController.navigate(History) },
                    seriesViewModel  = seriesViewModel
                )
            }

            composable<Downloads> {
                DownloadsScreen(onBack = { navController.popBackStack() })
            }

            composable<Settings>(
                enterTransition   = { slideInVertically(tween(K.ENTER, easing = K.EaseOut)) { -it } },
                popExitTransition = { slideOutVertically(tween(K.EXIT, easing = K.EaseIn)) { -it } }
            ) {
                SettingsScreen(
                    onBack           = { navController.popBackStack() },
                    onDownloadsClick = { navController.navigate(Downloads) },
                    onSecretUnlock   = { navController.navigate(Secret) }
                )
            }

            composable<Secret> {
                SecretScreen()
            }

            composable<History> {
                HistoryScreen(
                    onBack        = { navController.popBackStack() },
                    onSeriesPlay  = { name, idx -> navController.navigate(Player(name, idx)) },
                    onSeriesClick = { name -> navController.navigate(Details(name)) },
                    seriesViewModel = seriesViewModel
                )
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

        // Ekran startowy — znika miękko, gdy dane i postęp są gotowe.
        val splashAlpha by animateFloatAsState(
            targetValue   = if (splashVisible) 1f else 0f,
            animationSpec = tween(260, easing = K.EaseIn),
            label         = "splashFade"
        )
        if (splashAlpha > 0f) {
            Box(modifier = Modifier.fillMaxSize().alpha(splashAlpha)) { SplashScreen() }
        }

        if (thumbFetch.active) {
            ThumbDownloadOverlay(
                done     = thumbFetch.done,
                total    = thumbFetch.total,
                onCancel = { seriesViewModel.cancelThumbFetch() }
            )
        }

        if (promptVisible) {
            MissingThumbsPrompt(
                count     = missingThumbs ?: 0,
                onConfirm = { seriesViewModel.confirmThumbDownload() },
                onDismiss = { seriesViewModel.dismissThumbPrompt() }
            )
        }
    }
}

// ── Powłoka zakładek ──────────────────────────────────────────────────────────

@Composable
private fun TabsScreen(
    onSeriesClick:   (String) -> Unit,
    onSeriesPlay:    (String, Int) -> Unit,
    onSettingsClick: () -> Unit,
    onHistoryClick:  () -> Unit,
    seriesViewModel: SeriesViewModel
) {
    // TERAZ i ZBIÓR leżą obok siebie — przechodzi się palcem w bok albo
    // dotknięciem paska. Stan pagera jest zapisywany, więc powrót ze szczegółów
    // serii wraca na tę samą stronę; zimny start zawsze otwiera TERAZ.
    val pagerState   = rememberPagerState(pageCount = { kadrTabs.size })
    val scope        = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val haptics      = rememberHaptics()

    // Ruszenie strony zdejmuje fokus z pola szukania w Zbiorze — aktywne pole
    // tekstowe przyciągałoby pager z powrotem do swojej strony.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { moving ->
            if (moving) focusManager.clearFocus(force = true)
        }
    }

    fun goTo(index: Int) {
        if (pagerState.currentPage != index) haptics.tick()
        focusManager.clearFocus(force = true)
        scope.launch { pagerState.animateScrollToPage(index) }
    }

    BackHandler(enabled = pagerState.currentPage != 0) { goTo(0) }

    // Znacznik w pasku jedzie razem z palcem, nie dopiero po puszczeniu strony.
    val markerPosition by remember {
        derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (kadrTabs.size - 1).toFloat())
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ColorBackground)) {
        HorizontalPager(
            state                   = pagerState,
            modifier                = Modifier.fillMaxSize(),
            // Zbiór skomponowany z góry — pierwsze przesunięcie bez szarpnięcia.
            // Bezpieczne, bo jego pole szukania nie łapie fokusu samo.
            beyondViewportPageCount = 1,
            flingBehavior           = PagerDefaults.flingBehavior(
                state                   = pagerState,
                snapPositionalThreshold = 0.15f
            )
        ) { page ->
            when (page) {
                0 -> HomeScreen(
                    onSeriesClick   = onSeriesClick,
                    onSeriesPlay    = onSeriesPlay,
                    onSettingsClick = onSettingsClick,
                    onHistoryClick  = onHistoryClick,
                    onLibraryClick  = { goTo(1) },
                    viewModel       = seriesViewModel
                )
                1 -> LibraryScreen(
                    onSeriesClick   = onSeriesClick,
                    onSeriesPlay    = onSeriesPlay,
                    onSettingsClick = onSettingsClick,
                    active          = pagerState.currentPage == 1,
                    viewModel       = seriesViewModel
                )
            }
        }

        KadrNavBar(
            selected       = pagerState.currentPage,
            markerPosition = markerPosition,
            onSelect       = ::goTo,
            modifier       = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * Pasek nawigacji — pełna szerokość, płaski, z włoskiem u góry. Aktywną pozycję
 * znaczy odcinek akcentu leżący DOKŁADNIE na tym włosku i przesuwający się
 * między polami razem ze stroną pagera. Bez pływających pigułek, bez szkła, bez cieni.
 */
@Composable
private fun KadrNavBar(
    selected: Int,
    markerPosition: Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(ColorBackground)
    ) {
        val slotWidth = maxWidth / kadrTabs.size
        val markerX   = slotWidth * markerPosition

        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(ColorHairline)) {
                Box(
                    Modifier
                        .offset(x = markerX)
                        .width(slotWidth)
                        .height(2.dp)
                        .background(ColorAccent)
                )
            }
            Row(
                // Kolejność ma znaczenie: najpierw wcięcie systemowe, potem wysokość —
                // inaczej pasek gestów zjadałby wysokość samego paska nawigacji.
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(K.navBar),
                verticalAlignment = Alignment.CenterVertically
            ) {
                kadrTabs.forEachIndexed { index, tab ->
                    val active = selected == index
                    Column(
                        modifier = Modifier
                            .width(slotWidth)
                            .height(K.navBar)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication        = null
                            ) { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector        = tab.icon,
                            contentDescription = tab.label,
                            tint               = if (active) ColorAccent else ColorTextMuted,
                            modifier           = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text      = tab.label.uppercase(),
                            style     = T.nav,
                            color     = if (active) ColorTextPrimary else ColorTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

// ── Ekran startowy ────────────────────────────────────────────────────────────

@Composable
private fun SplashScreen() {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(0.92f, tween(2200, easing = K.EaseOut))
    }
    Box(Modifier.fillMaxSize().background(ColorBackground)) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = K.gutter)
                .padding(bottom = 64.dp)
                .navigationBarsPadding()
        ) {
            Text("Anime", style = T.display, color = ColorTextPrimary)
            Spacer(Modifier.height(K.s3))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ŁADOWANIE BIBLIOTEKI", style = T.label, color = ColorTextMuted)
            }
            Spacer(Modifier.height(K.s4))
            ProgressRail(progress.value, Modifier.fillMaxWidth(), height = 2.dp)
        }
    }
}

// ── Miniatury: pytanie i pobieranie ───────────────────────────────────────────

/** Polish plural for "miniatura" (thumbnail): 1 → miniatura, 2-4 → miniatury, else miniatur. */
private fun thumbPlural(n: Int): String = when {
    n == 1 -> "miniatura"
    n % 10 in 2..4 && (n % 100 < 12 || n % 100 > 14) -> "miniatury"
    else -> "miniatur"
}

/**
 * Pytanie o brakujące miniatury — panel przy dolnej krawędzi (strefa kciuka),
 * a nie okno na środku ekranu. Dotknięcie tła = „nie teraz".
 */
@Composable
private fun MissingThumbsPrompt(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null
            ) { onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(ColorSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication        = null
                ) {}
                .navigationBarsPadding()
                .padding(horizontal = K.gutter)
                .padding(top = K.s5, bottom = K.s5)
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(ColorAccent))
            Spacer(Modifier.height(K.s5))
            SectionLabel("Brakuje miniatur", index = "!")
            Spacer(Modifier.height(K.s4))
            Text(
                text  = "Znaleziono $count ${thumbPlural(count)} do pobrania.",
                style = T.body,
                color = ColorTextMuted
            )
            Spacer(Modifier.height(K.s5))
            Row(horizontalArrangement = Arrangement.spacedBy(K.s2)) {
                KButton(
                    label    = "Nie teraz",
                    filled   = false,
                    modifier = Modifier.weight(1f),
                    onClick  = onDismiss
                )
                KButton(
                    label    = "Pobierz",
                    modifier = Modifier.weight(1f),
                    onClick  = onConfirm
                )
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
            .background(ColorBackground)
            // Blokada dotyku — aplikacja jest nieużywalna do końca pobierania.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null
            ) {}
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = K.gutter)
                .padding(bottom = 64.dp)
                .navigationBarsPadding()
        ) {
            SectionLabel("Pobieranie miniatur")
            Spacer(Modifier.height(K.s5))
            Text(
                text  = if (total > 0) "$done / $total" else "—",
                style = T.display,
                color = ColorTextPrimary
            )
            Spacer(Modifier.height(K.s5))
            ProgressRail(fraction, Modifier.fillMaxWidth(), height = 2.dp)
            Spacer(Modifier.height(K.s5))
            KButton("Anuluj", filled = false, onClick = onCancel)
        }
    }
}
