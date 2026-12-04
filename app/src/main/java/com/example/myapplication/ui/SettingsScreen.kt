package com.example.myapplication.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.example.myapplication.update.UpdateUi
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.myapplication.BannerSource
import com.example.myapplication.BuildConfig
import com.example.myapplication.SettingsViewModel
import com.example.myapplication.TestResult
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.ui.graphics.vector.ImageVector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack:           () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onSecretUnlock:   () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val activeUrl       by viewModel.serverUrl.collectAsStateWithLifecycle()
    val homeUrl         by viewModel.homeUrl.collectAsStateWithLifecycle()
    val awayUrl         by viewModel.awayUrl.collectAsStateWithLifecycle()
    val currentIp       by viewModel.currentIp.collectAsStateWithLifecycle()
    val homeSubnet      by viewModel.homeSubnet.collectAsStateWithLifecycle()
    val selectedTheme   by viewModel.selectedTheme.collectAsStateWithLifecycle()
    val testResult      by viewModel.testResult.collectAsStateWithLifecycle()
    val authUserStored  by viewModel.authUser.collectAsStateWithLifecycle()
    val authPassStored  by viewModel.authPass.collectAsStateWithLifecycle()
    val thumbFastMode   by viewModel.thumbFastMode.collectAsStateWithLifecycle()
    val thumbLog        by viewModel.thumbLog.collectAsStateWithLifecycle()
    val cacheBytes      by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val cacheClearing   by viewModel.cacheClearing.collectAsStateWithLifecycle()
    val heroSource      by viewModel.heroBannerSource.collectAsStateWithLifecycle()
    val continueSource  by viewModel.continueBannerSource.collectAsStateWithLifecycle()
    val offlineMode     by viewModel.offlineMode.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshCacheSize() }
    var homeInput   by remember(homeUrl)         { mutableStateOf(homeUrl) }
    var awayInput   by remember(awayUrl)         { mutableStateOf(awayUrl) }
    var subnetInput by remember(homeSubnet)      { mutableStateOf(homeSubnet) }
    var authUserIn  by remember(authUserStored)  { mutableStateOf(authUserStored) }
    var authPassIn  by remember(authPassStored)  { mutableStateOf(authPassStored) }
    var homeSaved   by remember { mutableStateOf(false) }
    var awaySaved   by remember { mutableStateOf(false) }
    var subnetSaved by remember { mutableStateOf(false) }
    var authSaved         by remember { mutableStateOf(false) }
    var versionTapCount   by remember { mutableIntStateOf(0) }

    val context      = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scrollState  = rememberScrollState()

    val onHomeNetwork = currentIp?.let { ip ->
        ip == homeSubnet || ip.startsWith(homeSubnet.trimEnd('.') + ".")
    } ?: false

    // Podsieć = pierwsze 3 oktety IP (np. "192.168.0.150" → "192.168.0")
    val detectedSubnet = currentIp?.split(".")?.take(3)?.joinToString(".")

    fun saveHome()   { focusManager.clearFocus(); viewModel.saveHomeUrl(homeInput); homeSaved = true }
    fun saveAway()   { focusManager.clearFocus(); viewModel.saveAwayUrl(awayInput); awaySaved = true }
    fun saveSubnet() { focusManager.clearFocus(); viewModel.saveHomeSubnet(subnetInput); subnetSaved = true }
    fun saveAuth()   { focusManager.clearFocus(); viewModel.saveAuth(authUserIn, authPassIn); authSaved = true }

    LaunchedEffect(homeSaved)   { if (homeSaved)   { kotlinx.coroutines.delay(2_000); homeSaved   = false } }
    LaunchedEffect(awaySaved)   { if (awaySaved)   { kotlinx.coroutines.delay(2_000); awaySaved   = false } }
    LaunchedEffect(subnetSaved) { if (subnetSaved) { kotlinx.coroutines.delay(2_000); subnetSaved = false } }
    LaunchedEffect(authSaved)   { if (authSaved)   { kotlinx.coroutines.delay(2_000); authSaved   = false } }

    Scaffold(containerColor = ColorBackground) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = K.gutter)
        ) {
            // ── Nagłówek ──────────────────────────────────────────────────────
            Spacer(Modifier.height(K.s2))
            Row(
                modifier          = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KIconButton(
                    icon               = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Wstecz",
                    modifier           = Modifier.offset(x = (-12).dp),
                    onClick            = onBack
                )
            }
            Spacer(Modifier.height(K.s2))
            Column {
                Text("SYSTEM", style = T.label, color = ColorAccent)
                Spacer(Modifier.height(K.s2))
                Text("Ustawienia", style = T.display, color = ColorTextPrimary)
            }
            Spacer(Modifier.height(K.s5))

            // ── Status połączenia ─────────────────────────────────────────────
            GalleryCard {
                Row(
                    modifier              = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (onHomeNetwork) ColorGoodGreen.copy(alpha = 0.12f) else ColorSurface2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (currentIp != null) Icons.Default.Wifi else Icons.Default.WifiOff,
                            contentDescription = null,
                            tint     = if (onHomeNetwork) ColorGoodGreen else ColorTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text       = when {
                                onHomeNetwork     -> "Sieć domowa"
                                currentIp != null -> "Poza domem"
                                else              -> "Brak Wi-Fi"
                            },
                            color      = ColorTextPrimary,
                            fontSize   = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text     = currentIp?.let { "IP: $it" } ?: "Adres zewnętrzny",
                            color    = ColorTextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Box(Modifier.size(8.dp).clip(CircleShape)
                        .background(if (onHomeNetwork) ColorGoodGreen else ColorTextMuted))
                }

                if (activeUrl.isNotBlank()) {
                    GalleryDivider()
                    GalleryRow(
                        title   = "Aktywny serwer",
                        value   = activeUrl,
                        onClick = {
                            val url = activeUrl.trimEnd('/') + "/manager"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    )
                }
            }

            // ── Tryb offline ──────────────────────────────────────────────────
            GalleryGroupTitle("Tryb offline", Icons.Default.WifiOff)
            GalleryCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setOfflineMode(!offlineMode) }
                        .padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Nie łącz z serwerem", color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Używaj tylko pobranych odcinków i lokalnego postępu", color = ColorTextMuted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked         = offlineMode,
                        onCheckedChange = { viewModel.setOfflineMode(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor   = Color.White,
                            checkedTrackColor   = ColorAccent,
                            uncheckedThumbColor = ColorTextMuted,
                            uncheckedTrackColor = ColorSurface2
                        )
                    )
                }
            }

            // ── Serwer ────────────────────────────────────────────────────────
            GalleryGroupTitle("Serwer", Icons.Default.Dns)
            GalleryCard {
                Column(
                    modifier            = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GalleryFieldLabel("Twoje IP w sieci domowej")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        GalleryTextField(
                            value         = subnetInput,
                            onValueChange = { subnetInput = it; subnetSaved = false },
                            placeholder   = "192.168.0.150",
                            onDone        = { saveSubnet() },
                            modifier      = Modifier.weight(1f)
                        )
                        if (detectedSubnet != null && detectedSubnet != subnetInput) {
                            GalleryChip("Wykryj") { subnetInput = detectedSubnet; subnetSaved = false }
                        }
                        GallerySaveButton(saved = subnetSaved) { saveSubnet() }
                    }

                    Spacer(Modifier.height(6.dp))
                    GalleryFieldLabel("Adres domowy")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        GalleryTextField(
                            value         = homeInput,
                            onValueChange = { homeInput = it; homeSaved = false },
                            placeholder   = "http://192.168.1.100",
                            onDone        = { saveHome() },
                            modifier      = Modifier.weight(1f)
                        )
                        GalleryTestButton(testResult) { focusManager.clearFocus(); viewModel.testConnection(homeInput) }
                        GallerySaveButton(saved = homeSaved) { saveHome() }
                    }

                    Spacer(Modifier.height(6.dp))
                    GalleryFieldLabel("Adres poza domem")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        GalleryTextField(
                            value         = awayInput,
                            onValueChange = { awayInput = it; awaySaved = false },
                            placeholder   = "https://moj-serwer.duckdns.org",
                            onDone        = { saveAway() },
                            modifier      = Modifier.weight(1f)
                        )
                        GalleryTestButton(testResult) { focusManager.clearFocus(); viewModel.testConnection(awayInput) }
                        GallerySaveButton(saved = awaySaved) { saveAway() }
                    }

                    when (val r = testResult) {
                        is TestResult.Ok   -> GalleryResultBanner(r.info, ColorGoodGreen)
                        is TestResult.Fail -> GalleryResultBanner(r.error, ColorError)
                        else -> {}
                    }
                }
            }

            // ── Logowanie ─────────────────────────────────────────────────────
            GalleryGroupTitle("Logowanie", Icons.Default.Person)
            GalleryCard {
                Column(
                    modifier            = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GalleryFieldLabel("Nazwa użytkownika")
                    GalleryTextField(
                        value         = authUserIn,
                        onValueChange = { authUserIn = it; authSaved = false },
                        placeholder   = "Użytkownik",
                        imeAction     = ImeAction.Next,
                        modifier      = Modifier.fillMaxWidth()
                    )
                    GalleryFieldLabel("Hasło")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        GalleryTextField(
                            value         = authPassIn,
                            onValueChange = { authPassIn = it; authSaved = false },
                            placeholder   = "Hasło",
                            isPassword    = true,
                            onDone        = { saveAuth() },
                            modifier      = Modifier.weight(1f)
                        )
                        GallerySaveButton(saved = authSaved) { saveAuth() }
                    }
                }
            }

            // ── Pobrane ───────────────────────────────────────────────────────
            GalleryGroupTitle("Pobrane", Icons.Default.Download)
            GalleryCard {
                GalleryRow(title = "Zarządzaj pobranymi", onClick = onDownloadsClick)
                GalleryDivider()
                GalleryRow(title = "Miejsce zapisu", value = "Pliki aplikacji")
            }

            // ── Pamięć ────────────────────────────────────────────────────────
            GalleryGroupTitle("Pamięć", Icons.Default.Storage)
            GalleryCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Pamięć odtwarzania", color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Strumieniowane odcinki na urządzeniu", color = ColorTextMuted, fontSize = 12.sp)
                    }
                    Text(formatBytes(cacheBytes), color = ColorTextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                GalleryDivider()
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                    GalleryChip(
                        label    = if (cacheClearing) "Czyszczenie…" else "Wyczyść pamięć",
                        modifier = Modifier.fillMaxWidth()
                    ) { if (!cacheClearing) viewModel.clearStreamCache() }
                }
            }

            // ── Miniatury ─────────────────────────────────────────────────────
            GalleryGroupTitle("Miniatury", Icons.Default.Image)
            GalleryCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setThumbFastMode(!thumbFastMode) }
                        .padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Tryb szybki", color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Więcej zasobów na pobieranie miniatur", color = ColorTextMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked         = thumbFastMode,
                        onCheckedChange = { viewModel.setThumbFastMode(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor  = Color.White,
                            checkedTrackColor  = ColorAccent,
                            uncheckedThumbColor = ColorTextMuted,
                            uncheckedTrackColor = ColorSurface2
                        )
                    )
                }
            }

            // Mini-konsola: podgląd pobierania miniatur
            Spacer(Modifier.height(10.dp))
            GalleryCard {
                Row(
                    modifier              = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    GalleryChip("Pobierz teraz", modifier = Modifier.weight(1f)) { viewModel.downloadThumbsNow() }
                    GalleryChip("Test",          modifier = Modifier.weight(1f)) { viewModel.testMissingThumbs() }
                    GalleryChip("Wyczyść",       modifier = Modifier.weight(1f)) { viewModel.clearThumbLog() }
                }
                GalleryDivider()
                val logScroll = rememberScrollState()
                LaunchedEffect(thumbLog.size) { logScroll.animateScrollTo(logScroll.maxValue) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .verticalScroll(logScroll)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (thumbLog.isEmpty()) {
                        Text("Brak aktywności…", color = ColorTextMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            thumbLog.forEach { line ->
                                val c = when {
                                    line.contains("✓") -> Color(0xFF6BCB77)
                                    line.contains("✗") -> Color(0xFFE26D6D)
                                    else               -> ColorTextMuted
                                }
                                Text(
                                    line,
                                    color = c, fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace, lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }

            // ── Grafiki / bannery ─────────────────────────────────────────────
            GalleryGroupTitle("Grafiki", Icons.Default.Collections)
            GalleryCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Baner główny",
                        color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Grafika anime na górze ekranu głównego",
                        color = ColorTextMuted, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    GallerySourcePicker(selected = heroSource) { viewModel.saveHeroBannerSource(it) }
                }
                GalleryDivider()
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Kontynuuj oglądanie",
                        color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Grafika na kartach w sekcji Kontynuuj",
                        color = ColorTextMuted, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    GallerySourcePicker(selected = continueSource) { viewModel.saveContinueBannerSource(it) }
                }
                GalleryDivider()
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                    GalleryChip("Pobierz grafiki ponownie", modifier = Modifier.fillMaxWidth()) {
                        viewModel.clearBannerCache()
                    }
                }
            }

            // ── Personalizacja ────────────────────────────────────────────────
            GalleryGroupTitle("Personalizacja", Icons.Default.Share)
            GalleryCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Wyeksportuj swój układ hero (pozycje, kolory, rozmiary) " +
                        "i wybrane ustawienia jako JSON — do kopii zapasowej lub wysłania.",
                        color = ColorTextMuted, fontSize = 12.sp, lineHeight = 16.sp
                    )
                    GalleryChip("Eksport ustawień", modifier = Modifier.fillMaxWidth()) {
                        viewModel.generateSettingsExport()
                    }
                }
            }

            val exportJson by viewModel.exportJson.collectAsStateWithLifecycle()
            exportJson?.let { json ->
                val clipboard = LocalClipboardManager.current
                val ctx       = LocalContext.current
                AlertDialog(
                    onDismissRequest = { viewModel.dismissSettingsExport() },
                    containerColor   = ColorSurface,
                    title = {
                        Text(
                            "Eksport ustawień",
                            color = ColorTextPrimary, fontWeight = FontWeight.SemiBold
                        )
                    },
                    text = {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            SelectionContainer {
                                Text(
                                    json,
                                    color      = ColorTextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize   = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(json))
                        }) { Text("Kopiuj", color = ColorAccent) }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                ctx.startActivity(Intent.createChooser(send, "Eksport ustawień"))
                            }) { Text("Udostępnij", color = ColorTextMuted) }
                            TextButton(onClick = { viewModel.dismissSettingsExport() }) {
                                Text("Zamknij", color = ColorTextMuted)
                            }
                        }
                    }
                )
            }

            // ── Motyw ─────────────────────────────────────────────────────────
            GalleryGroupTitle("Motyw", Icons.Default.Palette)
            val themeRows = AppTheme.values().toList().chunked(2)
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in themeRows) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (theme in row) {
                            GalleryThemeCard(
                                theme      = theme,
                                isSelected = selectedTheme == theme,
                                onClick    = { viewModel.saveTheme(theme) },
                                modifier   = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            // ── O aplikacji ───────────────────────────────────────────────────
            GalleryGroupTitle("O aplikacji", Icons.Default.Info)
            GalleryCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            indication        = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {
                            versionTapCount++
                            if (versionTapCount >= 5) {
                                onSecretUnlock()
                                versionTapCount = 0
                            }
                        }
                        .padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Wersja", color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(BuildConfig.VERSION_NAME, color = ColorTextMuted, fontSize = 13.sp)
                }
                GalleryDivider()
                // Osobny wiersz: 5 tapnięć w „Wersja” nadal otwiera ukryty ekran.
                val updateCtx = LocalContext.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            UpdateUi.checkNow(updateCtx) { msg ->
                                Toast.makeText(updateCtx, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(16.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sprawdź aktualizacje", color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("GitHub", color = ColorTextMuted, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(110.dp))
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024        -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024L               -> "%.0f KB".format(bytes / 1024.0)
    else                         -> "$bytes B"
}

// ── Klocki KADR dla ustawień ──────────────────────────────────────────────────
//
//  Ustawienia to arkusz techniczny: grupy oddzielone etykietami MONO i włoskami,
//  bez kart, bez zaokrągleń. Wiersz = tytuł + wartość, nic więcej.

/** Grupa ustawień — bez tła, tylko włosek u góry i u dołu. */
@Composable
private fun GalleryCard(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Hairline()
        Column(content = content)
        Hairline()
    }
}

/** Nagłówek grupy — etykieta MONO z włoskiem ciągnącym się do prawej krawędzi. */
@Composable
private fun GalleryGroupTitle(text: String, icon: ImageVector? = null) {
    Row(
        modifier          = Modifier.fillMaxWidth().padding(top = K.section, bottom = K.s3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ColorAccent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(K.s2))
        }
        SectionLabel(text)
    }
}

/** Żeton akcji / wyboru — cienka ramka albo pełny akcent, zawsze prostokątny. */
@Composable
private fun GalleryChip(
    label: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(K.touch)
            .background(if (filled) ColorAccent else Color.Transparent)
            .then(
                if (filled) Modifier
                else Modifier.border(1.dp, ColorHairlineStrong, RoundedCornerShape(K.rImage))
            )
            .kClickable(onClick = onClick)
            .padding(horizontal = K.s3),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text     = label.uppercase(),
            style    = T.meta,
            color    = if (filled) ColorOnAccent else ColorTextPrimary,
            maxLines = 1
        )
    }
}

/** Wybór źródła grafik — żetony w dwóch kolumnach + podpowiedź pod spodem. */
@Composable
private fun GallerySourcePicker(
    selected: BannerSource,
    onSelect: (BannerSource) -> Unit
) {
    Column(
        modifier            = Modifier.padding(vertical = K.s3),
        verticalArrangement = Arrangement.spacedBy(K.s2)
    ) {
        BannerSource.values().toList().chunked(2).forEach { row ->
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(K.s2)
            ) {
                row.forEach { source ->
                    GalleryChip(
                        label    = source.label,
                        filled   = selected == source,
                        modifier = Modifier.weight(1f)
                    ) { onSelect(source) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Text(selected.hint, style = T.meta, color = ColorTextMuted)
    }
}

@Composable
private fun GalleryFieldLabel(text: String) {
    Text(text.uppercase(), style = T.meta, color = ColorTextMuted)
}

@Composable
private fun GalleryDivider() {
    Hairline()
}

@Composable
private fun GalleryRow(
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = K.touch)
            .then(if (onClick != null) Modifier.kClickable(onClick = onClick) else Modifier)
            .padding(vertical = K.s3),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = T.titleSmall, color = ColorTextPrimary)
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(K.s1)
        ) {
            if (value != null) {
                Text(
                    text     = value,
                    style    = T.meta,
                    color    = ColorTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 190.dp)
                )
            }
            if (onClick != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint     = ColorTextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** Pole tekstowe = linia, nie ramka. Podkreślenie zapala się na akcent przy edycji. */
@Composable
private fun GalleryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onDone: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        Box(
            modifier         = Modifier
                .fillMaxWidth()
                .height(K.touch)
                .background(ColorSurface)
                .padding(horizontal = K.s3),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(placeholder, style = T.titleSmall, color = ColorTextMuted.copy(alpha = 0.55f))
            }
            BasicTextField(
                value                = value,
                onValueChange        = onValueChange,
                singleLine           = true,
                textStyle            = T.titleSmall.copy(color = ColorTextPrimary),
                cursorBrush          = SolidColor(ColorAccent),
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions      = KeyboardOptions(
                    keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Uri,
                    imeAction    = imeAction
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier        = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (focused) ColorAccent else ColorHairlineStrong)
        )
    }
}

/** Zapis — kwadrat z akcentem, zielony znacznik po udanym zapisie. */
@Composable
private fun GallerySaveButton(saved: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(K.touch)
            .background(if (saved) ColorGoodGreen.copy(alpha = 0.18f) else ColorAccent)
            .kClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Check,
            contentDescription = "Zapisz",
            tint     = if (saved) ColorGoodGreen else ColorOnAccent,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun GalleryTestButton(testResult: TestResult?, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(K.touch)
            .border(1.dp, ColorHairlineStrong, RoundedCornerShape(K.rImage))
            .kClickable(enabled = testResult !is TestResult.Testing, onClick = onClick)
            .padding(horizontal = K.s4),
        contentAlignment = Alignment.Center
    ) {
        if (testResult is TestResult.Testing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp, color = ColorAccent
            )
        } else {
            Text("TEST", style = T.meta, color = ColorTextPrimary)
        }
    }
}

@Composable
private fun GalleryResultBanner(message: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = K.s2),
        horizontalArrangement = Arrangement.spacedBy(K.s2),
        verticalAlignment     = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(color))
        Text(message, style = T.meta, color = color)
    }
}

/** Podgląd motywu — trzy pola koloru i nazwa. Bez zaokrągleń, bez kropek. */
@Composable
private fun GalleryThemeCard(
    theme: AppTheme,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preview = theme.colors()
    Column(
        modifier = modifier
            .background(if (isSelected) ColorSurface else Color.Transparent)
            .border(1.dp, if (isSelected) ColorAccent else ColorHairline, RoundedCornerShape(K.rImage))
            .kClickable(onClick = onClick)
            .padding(K.s3)
    ) {
        Row(Modifier.fillMaxWidth().height(22.dp)) {
            listOf(preview.background, preview.surface2, preview.accent).forEach { c ->
                Box(Modifier.weight(1f).fillMaxHeight().background(c))
            }
        }
        Spacer(Modifier.height(K.s3))
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier              = Modifier.fillMaxWidth()
        ) {
            Text(
                text  = theme.label.uppercase(),
                style = T.meta,
                color = if (isSelected) ColorTextPrimary else ColorTextMuted
            )
            if (isSelected) {
                Icon(
                    Icons.Default.Check, contentDescription = null,
                    tint = ColorAccent, modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
