package com.example.myapplication

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    // Credentials live in EncryptedSharedPreferences, not the (backed-up) DataStore.
    private val secureAuth = SecureAuthStore(context)

    companion object {
        private val KEY_SERVER_URL      = stringPreferencesKey("server_url")
        private val KEY_SERVER_URL_HOME = stringPreferencesKey("server_url_home")
        private val KEY_SERVER_URL_AWAY = stringPreferencesKey("server_url_away")
        private val KEY_THEME           = stringPreferencesKey("app_theme")
        private val KEY_HOME_SUBNET     = stringPreferencesKey("home_wifi_ssid") // same DataStore key, repurposed
        private val KEY_AUTH_USER       = stringPreferencesKey("auth_user")
        private val KEY_AUTH_PASS       = stringPreferencesKey("auth_pass")
        private val KEY_THUMB_FAST_MODE = booleanPreferencesKey("thumb_fast_mode")
        private val KEY_OFFLINE_MODE    = booleanPreferencesKey("offline_mode")
        private val KEY_BANNER_HERO     = stringPreferencesKey("banner_source_hero")
        private val KEY_BANNER_CONTINUE = stringPreferencesKey("banner_source_continue")
        private val KEY_DESIGN_KADR     = booleanPreferencesKey("design_kadr_applied")
        private val KEY_LIBRARY_GRID    = booleanPreferencesKey("library_grid")
        const val DEFAULT_URL           = BuildConfig.DEFAULT_SERVER_URL
        const val HOME_SUBNET           = "192.168.0"
    }

    // ── Local IP detection (no location permission needed) ────────────────────

    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Shared so every collector (multiple ViewModels + sync) reuses ONE network
    // callback registration instead of registering its own.
    private val sharedIpFlow: Flow<String?> = rawIpFlow()
        .distinctUntilChanged()  // onCapabilitiesChanged / onLinkPropertiesChanged fire often;
                                 // skip re-emissions when the actual IP hasn't changed to
                                 // prevent spurious serverUrl combine triggers → loadSeries() calls
        .shareIn(storeScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    fun localIpFlow(): Flow<String?> = sharedIpFlow

    private fun rawIpFlow(): Flow<String?> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)

        // Scan all networks — active network may be VPN/overlay, not WiFi
        @Suppress("DEPRECATION")
        fun getIp(): String? {
            for (network in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
                val lp = cm.getLinkProperties(network) ?: continue
                val ip = lp.linkAddresses
                    .mapNotNull { it.address.hostAddress }
                    .firstOrNull { addr -> addr.contains('.') && !addr.startsWith("127.") }
                if (ip != null) return ip
            }
            return null
        }

        trySend(getIp())

        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network)                                   { trySend(getIp()) }
            override fun onLost(n: Network)                                        { trySend(getIp()) }
            override fun onLinkPropertiesChanged(n: Network, lp: LinkProperties)   { trySend(getIp()) }
            override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) { trySend(getIp()) }
        }
        cm.registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
            cb
        )
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }

    // ── URL helpers ───────────────────────────────────────────────────────────

    private fun normalize(url: String): String {
        val t = url.trimEnd('/')
        return if (t.isNotBlank() && !t.startsWith("http://") && !t.startsWith("https://"))
            "http://$t" else t
    }

    // ── Home / Away URLs ──────────────────────────────────────────────────────

    val serverUrlHome: Flow<String> = context.dataStore.data
        .map { prefs -> normalize(prefs[KEY_SERVER_URL_HOME] ?: "") }

    val serverUrlAway: Flow<String> = context.dataStore.data
        .map { prefs -> normalize(prefs[KEY_SERVER_URL_AWAY] ?: "") }

    suspend fun saveServerUrlHome(url: String) =
        context.dataStore.edit { prefs -> prefs[KEY_SERVER_URL_HOME] = normalize(url) }

    suspend fun saveServerUrlAway(url: String) =
        context.dataStore.edit { prefs -> prefs[KEY_SERVER_URL_AWAY] = normalize(url) }

    // ── Active server URL: exact IP match → home, else → away ───────────────

    val serverUrl: Flow<String> = combine(
        context.dataStore.data,
        localIpFlow()
    ) { prefs, localIp ->
        val home = normalize(prefs[KEY_SERVER_URL_HOME] ?: "")
        val away = normalize(prefs[KEY_SERVER_URL_AWAY] ?: "")
        when {
            home.isNotBlank() && away.isNotBlank() -> {
                val savedIp = prefs[KEY_HOME_SUBNET] ?: HOME_SUBNET
                val onHome  = localIp != null &&
                    (localIp == savedIp || localIp.startsWith(savedIp.trimEnd('.') + "."))
                if (onHome) home else away
            }
            home.isNotBlank() -> home
            away.isNotBlank() -> away
            else -> normalize(prefs[KEY_SERVER_URL] ?: DEFAULT_URL)
        }
    }

    suspend fun saveServerUrl(url: String) {
        context.dataStore.edit { prefs -> prefs[KEY_SERVER_URL] = normalize(url) }
    }

    // ── Home subnet ───────────────────────────────────────────────────────────

    val homeSubnet: Flow<String> = context.dataStore.data
        .map { prefs -> prefs[KEY_HOME_SUBNET] ?: HOME_SUBNET }

    suspend fun saveHomeSubnet(subnet: String) =
        context.dataStore.edit { prefs -> prefs[KEY_HOME_SUBNET] = subnet.trim() }

    // ── Auth ──────────────────────────────────────────────────────────────────

    val authUser: Flow<String> = secureAuth.user
    val authPass: Flow<String> = secureAuth.pass

    val authHeader: Flow<String?> = combine(authUser, authPass) { u, p ->
        if (u.isBlank() && p.isBlank()) null
        else "Basic " + Base64.encodeToString(
            "$u:$p".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
    }

    suspend fun saveAuth(user: String, pass: String) {
        secureAuth.save(user, pass)
        // Clear any plaintext leftovers in DataStore.
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_AUTH_USER)
            prefs.remove(KEY_AUTH_PASS)
        }
    }

    /** One-time move of legacy plaintext DataStore creds into encrypted storage. */
    suspend fun migrateAuthIfNeeded() {
        if (secureAuth.hasCredentials()) return
        val prefs = context.dataStore.data.first()
        val u = prefs[KEY_AUTH_USER] ?: ""
        val p = prefs[KEY_AUTH_PASS] ?: ""
        if (u.isNotEmpty() || p.isNotEmpty()) {
            secureAuth.save(u, p)
            context.dataStore.edit { e ->
                e.remove(KEY_AUTH_USER)
                e.remove(KEY_AUTH_PASS)
            }
        }
    }

    // ── Theme ─────────────────────────────────────────────────────────────────

    val themeId: Flow<String> = context.dataStore.data
        .map { prefs -> prefs[KEY_THEME] ?: "KADR" }

    /**
     * Jednorazowa migracja na design KADR: przy pierwszym uruchomieniu nowej
     * wersji przestawia zapisany motyw na "KADR". Później użytkownik może wybrać
     * dowolny inny — flaga pilnuje, żeby wybór nie był nadpisywany.
     */
    suspend fun applyKadrDesignOnce() {
        context.dataStore.edit { prefs ->
            if (prefs[KEY_DESIGN_KADR] != true) {
                prefs[KEY_DESIGN_KADR] = true
                prefs[KEY_THEME] = "KADR"
            }
        }
    }

    // ── Źródła bannerów ───────────────────────────────────────────────────────

    val heroBannerSource: Flow<String> = context.dataStore.data
        .map { prefs -> prefs[KEY_BANNER_HERO] ?: BannerSource.DEFAULT_HERO.name }

    val continueBannerSource: Flow<String> = context.dataStore.data
        .map { prefs -> prefs[KEY_BANNER_CONTINUE] ?: BannerSource.DEFAULT_CONTINUE.name }

    suspend fun saveHeroBannerSource(id: String) =
        context.dataStore.edit { prefs -> prefs[KEY_BANNER_HERO] = id }

    suspend fun saveContinueBannerSource(id: String) =
        context.dataStore.edit { prefs -> prefs[KEY_BANNER_CONTINUE] = id }

    suspend fun saveThemeId(id: String) {
        context.dataStore.edit { prefs -> prefs[KEY_THEME] = id }
    }

    // ── Thumbnail prefetch ────────────────────────────────────────────────────

    val thumbFastMode: Flow<Boolean> = context.dataStore.data
        .map { prefs -> prefs[KEY_THUMB_FAST_MODE] ?: true }  // hardcode z eksportu

    suspend fun saveThumbFastMode(fast: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_THUMB_FAST_MODE] = fast }
    }

    // ── Widok Zbioru ──────────────────────────────────────────────────────────

    val libraryGrid: Flow<Boolean> = context.dataStore.data
        .map { prefs -> prefs[KEY_LIBRARY_GRID] ?: true }

    suspend fun saveLibraryGrid(grid: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_LIBRARY_GRID] = grid }
    }

    // ── Tryb offline ──────────────────────────────────────────────────────────
    // When on, the app makes no server/network attempts — list, images, progress
    // sync and Tailscale auto-connect are all skipped; only local data is used.

    val offlineMode: Flow<Boolean> = context.dataStore.data
        .map { prefs -> prefs[KEY_OFFLINE_MODE] ?: false }

    // Latest value cached for hot paths that can't suspend (Activity.onStart, worker).
    @Volatile var offlineNow: Boolean = false
        private set

    suspend fun saveOfflineMode(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_OFFLINE_MODE] = enabled }
    }

    init {
        storeScope.launch { offlineMode.collect { offlineNow = it } }
    }

}
