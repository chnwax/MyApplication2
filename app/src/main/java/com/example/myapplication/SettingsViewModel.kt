package com.example.myapplication

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.ui.AppTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

sealed class TestResult {
    object Idle    : TestResult()
    object Testing : TestResult()
    data class Ok(val info: String)    : TestResult()
    data class Fail(val error: String) : TestResult()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsStore: SettingsStore,
    private val bannerService: BannerService,
    private val thumbnailRepository: ThumbnailRepository
) : ViewModel() {

    // ── Eksport ustawień (personalizacja → JSON do skopiowania) ───────────────

    private val _exportJson = MutableStateFlow<String?>(null)
    val exportJson: StateFlow<String?> = _exportJson.asStateFlow()

    fun generateSettingsExport() {
        viewModelScope.launch { _exportJson.value = buildSettingsExport() }
    }

    fun dismissSettingsExport() { _exportJson.value = null }

    private suspend fun buildSettingsExport(): String {
        val theme   = settingsStore.themeId.first()
        val heroSrc = settingsStore.heroBannerSource.first()
        val contSrc = settingsStore.continueBannerSource.first()
        val fast    = settingsStore.thumbFastMode.first()

        return JSONObject().apply {
            put("app",                  "AnimeApp")
            put("exportVersion",        1)
            put("theme",                theme)
            put("heroBannerSource",     heroSrc)
            put("continueBannerSource", contSrc)
            put("thumbFastMode",        fast)
        }.toString(2)
    }

    // ── Źródła bannerów ───────────────────────────────────────────────────────

    val heroBannerSource: StateFlow<BannerSource> = settingsStore.heroBannerSource
        .map { BannerSource.from(it, BannerSource.DEFAULT_HERO) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BannerSource.DEFAULT_HERO)

    val continueBannerSource: StateFlow<BannerSource> = settingsStore.continueBannerSource
        .map { BannerSource.from(it, BannerSource.DEFAULT_CONTINUE) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BannerSource.DEFAULT_CONTINUE)

    fun saveHeroBannerSource(source: BannerSource) {
        viewModelScope.launch { settingsStore.saveHeroBannerSource(source.name) }
    }

    fun saveContinueBannerSource(source: BannerSource) {
        viewModelScope.launch { settingsStore.saveContinueBannerSource(source.name) }
    }

    /** Kasuje zapamiętane URL-e grafik — wymusza ponowne pobranie ze źródła. */
    fun clearBannerCache() {
        viewModelScope.launch { withContext(Dispatchers.IO) { bannerService.clearCache() } }
    }

    val thumbLog: StateFlow<List<String>> = thumbnailRepository.logLines
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun downloadThumbsNow() { thumbnailRepository.downloadMissingNow() }
    fun clearThumbLog()     { thumbnailRepository.clearLog() }
    /** Test: preview the "missing thumbnails" prompt + its blocking download screen. */
    fun testMissingThumbs() { thumbnailRepository.previewMissingPrompt() }

    // ── Video stream cache (ExoPlayer SimpleCache "exo_stream") ────────────────
    private val streamCacheDir = File(appContext.cacheDir, "exo_stream")

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    private val _cacheClearing = MutableStateFlow(false)
    val cacheClearing: StateFlow<Boolean> = _cacheClearing.asStateFlow()

    init { refreshCacheSize() }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheBytes.value = dirSize(streamCacheDir)
        }
    }

    fun clearStreamCache() {
        if (_cacheClearing.value) return
        _cacheClearing.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val cache = AnimeApp.streamCache
            if (cache != null) {
                runCatching { HashSet(cache.keys).forEach { cache.removeResource(it) } }
            } else {
                // Cache not yet open — delete files directly.
                runCatching { streamCacheDir.deleteRecursively() }
            }
            _cacheBytes.value = dirSize(streamCacheDir)
            _cacheClearing.value = false
        }
    }

    private fun dirSize(dir: File): Long =
        if (!dir.exists()) 0L
        else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    val serverUrl: StateFlow<String> = settingsStore.serverUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_URL)

    val homeUrl: StateFlow<String> = settingsStore.serverUrlHome
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val awayUrl: StateFlow<String> = settingsStore.serverUrlAway
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    // Current device local IP (null = not on WiFi)
    val currentIp: StateFlow<String?> = settingsStore.localIpFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Saved home subnet prefix (e.g. "192.168.0")
    val homeSubnet: StateFlow<String> = settingsStore.homeSubnet
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.HOME_SUBNET)

    // Block once on the persisted theme so the very first frame paints the real
    // theme — avoids a red CINEMATIC flash before DataStore's async value lands.
    private val initialTheme: AppTheme = runBlocking {
        val id = settingsStore.themeId.first()
        AppTheme.values().find { it.name == id } ?: AppTheme.GALERIA
    }

    val selectedTheme: StateFlow<AppTheme> = settingsStore.themeId
        .map { id -> AppTheme.values().find { it.name == id } ?: AppTheme.GALERIA }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialTheme)

    val authUser: StateFlow<String> = settingsStore.authUser
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val authPass: StateFlow<String> = settingsStore.authPass
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val thumbFastMode: StateFlow<Boolean> = settingsStore.thumbFastMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val offlineMode: StateFlow<Boolean> = settingsStore.offlineMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _testResult = MutableStateFlow<TestResult>(TestResult.Idle)
    val testResult: StateFlow<TestResult> = _testResult.asStateFlow()

    fun saveServerUrl(url: String)  { viewModelScope.launch { settingsStore.saveServerUrl(url) } }
    fun saveHomeUrl(url: String)    { viewModelScope.launch { settingsStore.saveServerUrlHome(url) } }
    fun saveAwayUrl(url: String)    { viewModelScope.launch { settingsStore.saveServerUrlAway(url) } }
    fun saveTheme(theme: AppTheme)  { viewModelScope.launch { settingsStore.saveThemeId(theme.name) } }
    fun saveHomeSubnet(subnet: String) { viewModelScope.launch { settingsStore.saveHomeSubnet(subnet) } }
    fun saveAuth(user: String, pass: String) { viewModelScope.launch { settingsStore.saveAuth(user, pass) } }
    fun setThumbFastMode(fast: Boolean)     { viewModelScope.launch { settingsStore.saveThumbFastMode(fast) } }
    fun setOfflineMode(enabled: Boolean)    { viewModelScope.launch { settingsStore.saveOfflineMode(enabled) } }
    fun testConnection(urlInput: String) {
        val base = urlInput.trimEnd('/')
        if (base.isBlank()) { _testResult.value = TestResult.Fail("URL is empty"); return }
        _testResult.value = TestResult.Testing
        viewModelScope.launch {
            val authHdr = settingsStore.authHeader.first()
            _testResult.value = withContext(Dispatchers.IO) {
                try {
                    val start = System.currentTimeMillis()
                    val conn = URL("$base/api/anime").openConnection() as HttpURLConnection
                    conn.connectTimeout = 5_000
                    conn.readTimeout    = 5_000
                    conn.requestMethod  = "GET"
                    if (authHdr != null) conn.setRequestProperty("Authorization", authHdr)
                    try {
                        val code    = conn.responseCode
                        val latency = System.currentTimeMillis() - start
                        val body = try { conn.inputStream.bufferedReader().readText() } catch (e: Exception) {
                            try { conn.errorStream?.bufferedReader()?.readText() ?: "" } catch (_: Exception) { "" }
                        }
                        if (code == 200) {
                            val count = try { JSONArray(body).length() } catch (_: Exception) { -1 }
                            val countStr = if (count >= 0) "$count series found" else "series count unknown"
                            TestResult.Ok("HTTP 200 · ${latency}ms — $countStr\n$base/api/anime")
                        } else {
                            TestResult.Fail("HTTP $code\n${body.take(120)}")
                        }
                    } finally {
                        conn.disconnect()
                    }
                } catch (e: Exception) {
                    TestResult.Fail("${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    fun clearTestResult() { _testResult.value = TestResult.Idle }
}
