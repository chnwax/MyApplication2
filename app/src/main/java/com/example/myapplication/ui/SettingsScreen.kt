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
import com.example.myapplication.ui.components.GalleryChip
import com.example.myapplication.ui.components.GalleryHeaderRule
import com.example.myapplication.ui.components.GallerySectionTitle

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
                .padding(horizontal = 14.dp)
        ) {
            // ── Nagłówek: serifowe "Ustawienia" + czerwona linia ──────────────
            Column(
                modifier            = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GallerySectionTitle("Ustawienia", fontSize = 26)
                GalleryHeaderRule()
            }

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

// ── Klocki stylu "Galeria" ────────────────────────────────────────────────────

@Composable
private fun GalleryCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ColorSurface),
        content = content
    )
}

/** Serifowy tytuł sekcji ustawień — echo nagłówków "Biblioteka"/"Kontynuuj". */
@Composable
private fun GalleryGroupTitle(text: String, icon: ImageVector? = null) {
    Row(
        modifier              = Modifier.padding(top = 26.dp, bottom = 10.dp, start = 4.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ColorAccent, modifier = Modifier.size(17.dp))
        }
        Text(
            text       = text,
            color      = ColorTextPrimary,
            fontFamily = SerifDisplay,
            fontWeight = FontWeight.Medium,
            fontSize   = 19.sp
        )
    }
}

/** Wybór źródła grafik — chipy w stylu "Odtwórz"/"Odcinki". */
@Composable
private fun GallerySourcePicker(
    selected: BannerSource,
    onSelect: (BannerSource) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BannerSource.values().toList().chunked(2).forEach { row ->
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
        Text(
            text     = selected.hint,
            color    = ColorTextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun GalleryFieldLabel(text: String) {
    Text(text = text, color = ColorTextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun GalleryDivider() {
    HorizontalDivider(color = ColorBorder.copy(alpha = 0.45f), thickness = 1.dp)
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
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = ColorTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (value != null) {
                Text(text = value, color = ColorTextMuted, fontSize = 12.sp, maxLines = 1)
            }
            if (onClick != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint     = ColorTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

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
    OutlinedTextField(
        value         = value,
        onValueChange = onValueChange,
        modifier      = modifier.height(52.dp),
        placeholder   = { Text(placeholder, color = ColorTextMuted.copy(alpha = 0.45f), fontSize = 13.sp) },
        singleLine    = true,
        textStyle     = TextStyle(fontSize = 13.sp, color = ColorTextPrimary),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Uri,
            imeAction    = imeAction
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor        = ColorTextPrimary, unfocusedTextColor   = ColorTextPrimary,
            focusedBorderColor      = ColorAccent,      unfocusedBorderColor = ColorBorder.copy(alpha = 0.5f),
            cursorColor             = ColorAccent,
            focusedContainerColor   = ColorSurface2,
            unfocusedContainerColor = ColorSurface2
        ),
        shape = RoundedCornerShape(13.dp)
    )
}

/** Kwadratowy przycisk zapisu — czerwony jak chip "Odtwórz", zielony po zapisaniu. */
@Composable
private fun GallerySaveButton(saved: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(shape)
            .background(if (saved) ColorGoodGreen.copy(alpha = 0.16f) else ColorAccent)
            .border(1.dp, if (saved) ColorGoodGreen.copy(alpha = 0.4f) else Color.Transparent, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Check,
            contentDescription = "Zapisz",
            tint     = if (saved) ColorGoodGreen else ColorOnAccent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun GalleryTestButton(testResult: TestResult?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier
            .height(52.dp)
            .clip(shape)
            .background(Color(0xFF262428))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clickable(enabled = testResult !is TestResult.Testing, onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        if (testResult is TestResult.Testing) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ColorAccent)
        } else {
            Text("Test", color = ColorTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun GalleryResultBanner(message: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment     = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(message, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GalleryThemeCard(
    theme: AppTheme,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preview = theme.colors()
    val shape   = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) ColorAccentSoft else ColorSurface)
            .border(
                width = 1.dp,
                color = if (isSelected) ColorAccent.copy(alpha = 0.6f) else Color.Transparent,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(preview.background, preview.surface2, preview.accent).forEach { color ->
                    Box(
                        modifier = Modifier.size(20.dp).clip(CircleShape).background(color)
                            .border(0.5.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                    )
                }
            }
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier              = Modifier.fillMaxWidth()
            ) {
                Text(
                    text       = theme.label,
                    color      = ColorTextPrimary,
                    fontFamily = SerifDisplay,
                    fontSize   = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                if (isSelected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint     = ColorAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
