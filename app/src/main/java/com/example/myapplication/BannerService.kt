package com.example.myapplication

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Źródła grafik dla bannerów (hero + karty "Kontynuuj"). */
enum class BannerSource(val label: String, val hint: String) {
    ANILIST       ("AniList",       "Szeroki banner serii"),
    TMDB          ("TMDB",          "Kadr z serialu (16:9)"),
    FANART        ("Fanart.tv",     "Grafiki fanowskie HD"),
    KITSU         ("Kitsu",         "Okładka Kitsu"),
    ANILIST_COVER ("AniList okładka", "Pionowa okładka AniList");

    companion object {
        val DEFAULT_HERO     = TMDB      // hardcode z eksportu ustawień Petera
        val DEFAULT_CONTINUE = FANART    // hardcode z eksportu ustawień Petera

        fun from(id: String?, fallback: BannerSource): BannerSource =
            values().find { it.name == id } ?: fallback
    }
}

/** Jedna opcja w pickerze bannerów (jak grid na PC): grafika + etykieta źródła. */
data class BannerOption(val url: String, val source: String)

/**
 * Pobiera URL grafiki dla serii z wybranego źródła.
 * Cache: pamięć + dysk (SharedPreferences) per (źródło, nazwa) — dzięki temu
 * banner jest gotowy od razu przy starcie, bez czekania na sieć.
 */
@Singleton
class BannerService @Inject constructor(
    @ApplicationContext private val appContext: Context
) {
    private val memCache = ConcurrentHashMap<String, String>()
    private val prefs by lazy {
        appContext.getSharedPreferences("banner_cache_v2", Context.MODE_PRIVATE)
    }
    // Ręczny wybór bannera per-seria (jak picker na PC). Nadpisuje źródło z ustawień.
    private val choicePrefs by lazy {
        appContext.getSharedPreferences("banner_choice_v1", Context.MODE_PRIVATE)
    }
    // Poziome dopasowanie bannera hero per-seria: 0 = lewa krawędź, 0.5 = środek, 1 = prawa.
    private val offsetPrefs by lazy {
        appContext.getSharedPreferences("banner_offset_v1", Context.MODE_PRIVATE)
    }
    // Pionowe dopasowanie bannera hero per-seria: 0 = góra, 0.5 = środek, 1 = dół.
    private val offsetYPrefs by lazy {
        appContext.getSharedPreferences("banner_offset_y_v1", Context.MODE_PRIVATE)
    }
    // Ręczny wybór grafiki karty "Kontynuuj" — odrębny od hero (jak _cw.jpg na PC).
    private val cwChoicePrefs by lazy {
        appContext.getSharedPreferences("cw_choice_v1", Context.MODE_PRIVATE)
    }
    // Wybrane grafiki "Kontynuuj" trzymamy jako pliki na dysku (jak _cw.jpg na PC),
    // żeby ładowały się natychmiast i offline.
    private val cwDir by lazy { File(appContext.filesDir, "cw_banners").apply { mkdirs() } }
    // Auto-pobrane grafiki "Kontynuuj" (nie wybrane ręcznie) — też na dysk, per źródło,
    // żeby ładować z cache zamiast z sieci przy każdym wejściu.
    private val cwCacheDir by lazy { File(appContext.cacheDir, "cw_auto").apply { mkdirs() } }
    // Wybrany banner hero trzymamy jako plik na dysku — ładuje się natychmiast
    // i offline, zamiast pobierać zdalny URL przez sieć przy każdym wejściu.
    private val heroDir by lazy { File(appContext.filesDir, "hero_banners").apply { mkdirs() } }
    // Auto-pobrane banery hero (nie wybrane ręcznie) — na dysk, per źródło,
    // żeby ładować z cache zamiast z sieci przy każdym wejściu.
    private val heroCacheDir by lazy { File(appContext.cacheDir, "hero_auto").apply { mkdirs() } }

    private fun key(source: BannerSource, name: String) = "${source.name}::$name"

    private fun fileKey(name: String) =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    /** URL wybrany ręcznie dla serii (hero), albo null. */
    fun chosen(animeName: String): String? =
        choicePrefs.getString(animeName, null).orNullIfBlank()

    /** Zapisz ręczny wybór bannera dla serii (hero). */
    fun setChosen(animeName: String, url: String) {
        choicePrefs.edit().putString(animeName, url).apply()
    }

    /**
     * Pobierz wybrany banner hero na dysk i zapisz lokalną ścieżkę jako wybór
     * (chosen). Dzięki temu następne wejścia ładują z pliku natychmiast.
     * Fallback: zapisuje zdalny URL, gdy pobranie się nie uda.
     */
    suspend fun setChosenHero(animeName: String, url: String): String =
        withContext(Dispatchers.IO) {
            val dst = File(heroDir, "${fileKey(animeName)}.jpg")
            val ok  = runCatching { downloadTo(url, dst) }.getOrDefault(false)
            val stored = if (ok) dst.absolutePath else url
            choicePrefs.edit().putString(animeName, stored).apply()
            stored
        }

    /** Poziome dopasowanie bannera hero (0..1, domyślnie środek). */
    fun offsetX(animeName: String): Float =
        offsetPrefs.getFloat(animeName, 0.5f)

    fun setOffsetX(animeName: String, value: Float) {
        offsetPrefs.edit().putFloat(animeName, value.coerceIn(0f, 1f)).apply()
    }

    /** Pionowe dopasowanie bannera hero (0..1, domyślnie środek). */
    fun offsetY(animeName: String): Float =
        offsetYPrefs.getFloat(animeName, 0.5f)

    fun setOffsetY(animeName: String, value: Float) {
        offsetYPrefs.edit().putFloat(animeName, value.coerceIn(0f, 1f)).apply()
    }

    /**
     * Lokalna ścieżka wybranej grafiki karty "Kontynuuj", albo null.
     * Zwraca tylko gdy plik nadal istnieje na dysku.
     */
    fun chosenContinue(animeName: String): String? {
        val path = cwChoicePrefs.getString(animeName, null).orNullIfBlank() ?: return null
        return if (File(path).exists()) path else null
    }

    /**
     * Pobierz wybraną grafikę na dysk (jak /api/cw/choose → _cw.jpg na PC) i zapisz
     * ścieżkę. Zwraca lokalną ścieżkę pliku albo null przy błędzie.
     */
    suspend fun setChosenContinue(animeName: String, url: String): String? =
        withContext(Dispatchers.IO) {
            val dst = File(cwDir, "${fileKey(animeName)}.jpg")
            val ok = runCatching { downloadTo(url, dst) }.getOrDefault(false)
            if (!ok) return@withContext null
            cwChoicePrefs.edit().putString(animeName, dst.absolutePath).apply()
            dst.absolutePath
        }

    /**
     * Grafika karty "Kontynuuj" jako lokalna ścieżka pliku:
     *  1. ręczny wybór (jeśli jest),
     *  2. cache na dysku dla (źródło, nazwa) — jeśli plik istnieje,
     *  3. pobranie z sieci → zapis do cache → ścieżka.
     * Fallback: URL, gdy pobranie na dysk się nie uda.
     */
    suspend fun continueBanner(animeName: String, source: BannerSource): String? {
        chosenContinue(animeName)?.let { return it }
        return withContext(Dispatchers.IO) {
            val dst = File(cwCacheDir, "${source.name}_${fileKey(animeName)}.jpg")
            if (dst.exists() && dst.length() > 0L) return@withContext dst.absolutePath
            val url = runCatching { fetch(animeName, source) }.getOrNull() ?: return@withContext null
            val ok = runCatching { downloadTo(url, dst) }.getOrDefault(false)
            if (ok) dst.absolutePath else url
        }
    }

    /**
     * Banner hero jako ścieżka/URL gotowy do wyświetlenia:
     *  1. ręczny wybór (chosen) — lokalna ścieżka lub URL,
     *  2. cache na dysku dla (źródło, nazwa) — jeśli plik istnieje,
     *  3. pobranie z sieci → zapis do cache → ścieżka.
     * Fallback: URL, gdy pobranie na dysk się nie uda; null gdy brak grafiki.
     */
    suspend fun heroBanner(animeName: String, source: BannerSource): String? {
        val choice = chosen(animeName)
        if (choice != null) {
            // Lokalna ścieżka z pliku — gotowa od razu.
            if (!choice.startsWith("http")) {
                if (File(choice).exists()) return choice
                // Plik zniknął — pobierz ponownie niżej jak zwykły wybór.
            } else {
                // Stary wybór zapisany jako zdalny URL — zmigruj na dysk raz,
                // żeby kolejne wejścia były natychmiastowe i offline.
                return withContext(Dispatchers.IO) {
                    val dst = File(heroDir, "${fileKey(animeName)}.jpg")
                    if (dst.exists() && dst.length() > 0L) {
                        choicePrefs.edit().putString(animeName, dst.absolutePath).apply()
                        return@withContext dst.absolutePath
                    }
                    val ok = runCatching { downloadTo(choice, dst) }.getOrDefault(false)
                    if (ok) {
                        choicePrefs.edit().putString(animeName, dst.absolutePath).apply()
                        dst.absolutePath
                    } else choice
                }
            }
        }
        return withContext(Dispatchers.IO) {
            val dst = File(heroCacheDir, "${source.name}_${fileKey(animeName)}.jpg")
            if (dst.exists() && dst.length() > 0L) return@withContext dst.absolutePath
            val url = runCatching { fetch(animeName, source) }.getOrNull() ?: return@withContext null
            val ok = runCatching { downloadTo(url, dst) }.getOrDefault(false)
            if (ok) dst.absolutePath else url
        }
    }

    private fun downloadTo(url: String, dst: File): Boolean {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            connectTimeout = 8_000
            readTimeout    = 20_000
        }
        return try {
            if (conn.responseCode !in 200..299) return false
            val tmp = File(dst.parentFile, "${dst.name}.tmp")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (tmp.length() == 0L) { tmp.delete(); return false }
            if (dst.exists()) dst.delete()
            tmp.renameTo(dst)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Wszystkie dostępne grafiki serii ze wszystkich źródeł (jak /options na PC).
     * Pobiera równolegle; kolejność jak w pickerze PC.
     */
    suspend fun fetchOptions(animeName: String): List<BannerOption> = coroutineScope {
        val jobs = mapOf(
            BannerSource.TMDB          to async(Dispatchers.IO) { runCatching { tmdbBackdrop(animeName) }.getOrNull() },
            BannerSource.FANART        to async(Dispatchers.IO) { runCatching { fanart(animeName) }.getOrNull() },
            BannerSource.ANILIST       to async(Dispatchers.IO) { runCatching { aniList(animeName, cover = false) }.getOrNull() },
            BannerSource.KITSU         to async(Dispatchers.IO) { runCatching { kitsu(animeName) }.getOrNull() },
            BannerSource.ANILIST_COVER to async(Dispatchers.IO) { runCatching { aniList(animeName, cover = true) }.getOrNull() },
        )
        jobs.mapNotNull { (src, job) ->
            job.await()?.let { BannerOption(it, src.label) }
        }
    }

    suspend fun fetch(animeName: String, source: BannerSource): String? =
        withContext(Dispatchers.IO) {
            val k = key(source, animeName)
            memCache[k]?.let { return@withContext it.ifBlank { null } }
            prefs.getString(k, null)?.let {
                memCache[k] = it
                return@withContext it.ifBlank { null }
            }

            val url = try {
                when (source) {
                    BannerSource.ANILIST       -> aniList(animeName, cover = false)
                    BannerSource.ANILIST_COVER -> aniList(animeName, cover = true)
                    BannerSource.TMDB          -> tmdbBackdrop(animeName)
                    BannerSource.FANART        -> fanart(animeName)
                    BannerSource.KITSU         -> kitsu(animeName)
                }
            } catch (_: Exception) { null }

            memCache[k] = url ?: ""
            // Na dysk tylko trafienia — brak grafiki sprawdzamy ponownie później.
            if (url != null) prefs.edit().putString(k, url).apply()
            url
        }

    /** Czyści cache grafik (np. po zmianie źródła w ustawieniach). */
    fun clearCache() {
        memCache.clear()
        prefs.edit().clear().apply()
        runCatching { cwCacheDir.listFiles()?.forEach { it.delete() } }
    }

    // ── HTTP helpers ─────────────────────────────────────────────────────────

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            connectTimeout = 8_000
            readTimeout    = 12_000
        }
        return conn.inputStream.use { it.bufferedReader().readText() }.also { conn.disconnect() }
    }

    private fun post(url: String, body: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            connectTimeout = 8_000
            readTimeout    = 12_000
            doOutput = true
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return conn.inputStream.use { it.bufferedReader().readText() }.also { conn.disconnect() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun String?.orNullIfBlank(): String? =
        this?.takeIf { it.isNotBlank() && it != "null" }

    // ── AniList (banner / okładka) ───────────────────────────────────────────

    private fun aniList(name: String, cover: Boolean): String? {
        val gql = "query(\$search:String){Media(search:\$search,type:ANIME){" +
                  "bannerImage coverImage{extraLarge}}}"
        val body = JSONObject()
            .put("query", gql)
            .put("variables", JSONObject().put("search", name))
            .toString()
        val media = JSONObject(post("https://graphql.anilist.co", body))
            .optJSONObject("data")?.optJSONObject("Media") ?: return null
        return if (cover) media.optJSONObject("coverImage")?.optString("extraLarge").orNullIfBlank()
        else              media.optString("bannerImage").orNullIfBlank()
    }

    // ── TMDB (kadr 16:9) ─────────────────────────────────────────────────────

    private fun tmdbId(name: String): Pair<Int, Boolean>? {   // id + isTv
        val key = BuildConfig.TMDB_API_KEY
        val tv = JSONObject(get("https://api.themoviedb.org/3/search/tv?api_key=$key&query=${enc(name)}"))
            .optJSONArray("results")
        if (tv != null && tv.length() > 0) return tv.getJSONObject(0).getInt("id") to true
        val mv = JSONObject(get("https://api.themoviedb.org/3/search/movie?api_key=$key&query=${enc(name)}"))
            .optJSONArray("results")
        if (mv != null && mv.length() > 0) return mv.getJSONObject(0).getInt("id") to false
        return null
    }

    private fun tmdbBackdrop(name: String): String? {
        val key = BuildConfig.TMDB_API_KEY
        val (id, isTv) = tmdbId(name) ?: return null
        val path = JSONObject(get("https://api.themoviedb.org/3/${if (isTv) "tv" else "movie"}/$id?api_key=$key"))
            .optString("backdrop_path").orNullIfBlank() ?: return null
        return "https://image.tmdb.org/t/p/original$path"
    }

    // ── Fanart.tv (przez TVDB id z TMDB) ─────────────────────────────────────

    private fun fanart(name: String): String? {
        val tmdbKey   = BuildConfig.TMDB_API_KEY
        val fanartKey = BuildConfig.FANART_API_KEY
        val (id, isTv) = tmdbId(name) ?: return null

        val json = if (isTv) {
            val ext = JSONObject(get("https://api.themoviedb.org/3/tv/$id/external_ids?api_key=$tmdbKey"))
            val tvdb = ext.optInt("tvdb_id").takeIf { it > 0 } ?: return null
            get("https://webservice.fanart.tv/v3/tv/$tvdb?api_key=$fanartKey")
        } else {
            get("https://webservice.fanart.tv/v3/movies/$id?api_key=$fanartKey")
        }

        val obj = JSONObject(json)
        // Kolejność: szeroki background → art → thumb
        val fields = if (isTv) listOf("showbackground", "tvthumb", "hdtvlogo")
                     else      listOf("moviebackground", "moviethumb", "hdmovielogo")
        for (f in fields) {
            obj.optJSONArray(f)?.let { arr ->
                if (arr.length() > 0) {
                    arr.getJSONObject(0).optString("url").orNullIfBlank()?.let { return it }
                }
            }
        }
        return null
    }

    // ── Kitsu (okładka) ──────────────────────────────────────────────────────

    private fun kitsu(name: String): String? {
        val json = get("https://kitsu.io/api/edge/anime?filter[text]=${enc(name)}&page[limit]=1")
        val item = JSONObject(json).optJSONArray("data")?.takeIf { it.length() > 0 }
            ?.getJSONObject(0) ?: return null
        val attrs = item.optJSONObject("attributes") ?: return null
        val cover = attrs.optJSONObject("coverImage")
        return (cover?.optString("original").orNullIfBlank()
            ?: cover?.optString("large").orNullIfBlank()
            ?: attrs.optJSONObject("posterImage")?.optString("original").orNullIfBlank())
    }
}
