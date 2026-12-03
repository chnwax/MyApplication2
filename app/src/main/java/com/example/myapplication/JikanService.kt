package com.example.myapplication

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

sealed interface MalMatch {
    data class Found(val info: JikanAnimeInfo) : MalMatch
    /** Searched fine, nothing fits. */
    data object None : MalMatch
    /** Server / network down — try again later. */
    data object Failed : MalMatch
}

/**
 * MAL metadata. Goes through the Pi's `/api/jikan/...` routes, which forward to
 * Tenrai (a drop-in Jikan-v4-schema MAL API — the public Jikan is gone) and
 * fall back to AniList on the server side, so responses keep the Jikan shape.
 */
@Singleton
class JikanService @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsStore: SettingsStore
) {

    private fun readUrl(url: String, auth: String? = null): String {
        val conn = URL(url).openConnection() as java.net.HttpURLConnection
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
        conn.connectTimeout = 8_000
        conn.readTimeout    = 12_000
        if (auth != null) conn.setRequestProperty("Authorization", auth)
        return conn.inputStream.use { it.bufferedReader().readText() }.also { conn.disconnect() }
    }

    private suspend fun readUrlWithRetry(url: String, auth: String? = null): String {
        var last: Exception? = null
        repeat(3) { attempt ->
            try { return readUrl(url, auth) } catch (e: Exception) {
                last = e
                if (attempt < 2) delay(600L * (attempt + 1))
            }
        }
        throw last ?: IllegalStateException("readUrlWithRetry: all 3 attempts failed")
    }

    private companion object {
        const val STRONG_MATCH = 0.85
        const val WEAK_MATCH   = 0.6
    }

    private suspend fun baseUrl(): String = settingsStore.serverUrl.first()
    private suspend fun auth(): String?   = settingsStore.authHeader.first()

    // ── AniList: szeroki banner serii (hero) ─────────────────────────────────
    // Publiczne API GraphQL, bez klucza. Wynik cache'owany w pamięci na nazwę
    // ("" = brak bannera, żeby nie odpytywać w kółko).
    private val bannerCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val bannerPrefs by lazy {
        appContext.getSharedPreferences("banner_cache", Context.MODE_PRIVATE)
    }

    suspend fun fetchBannerUrl(animeName: String): String? = withContext(Dispatchers.IO) {
        // 1) pamięć  2) dysk (SharedPreferences — banner od razu przy starcie)  3) sieć
        bannerCache[animeName]?.let { return@withContext it.ifBlank { null } }
        bannerPrefs.getString(animeName, null)?.let {
            bannerCache[animeName] = it
            return@withContext it.ifBlank { null }
        }
        try {
            val gql = "query(\$search:String){Media(search:\$search,type:ANIME){bannerImage}}"
            val body = JSONObject()
                .put("query", gql)
                .put("variables", JSONObject().put("search", animeName))
                .toString()

            val conn = URL("https://graphql.anilist.co").openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            conn.connectTimeout = 8_000
            conn.readTimeout    = 12_000
            conn.doOutput       = true
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val json = conn.inputStream.use { it.bufferedReader().readText() }.also { conn.disconnect() }

            val banner = JSONObject(json)
                .optJSONObject("data")
                ?.optJSONObject("Media")
                ?.optString("bannerImage")
                ?.takeIf { it.isNotBlank() && it != "null" }

            bannerCache[animeName] = banner ?: ""
            // Na dysk tylko realne bannery — brak bannera sprawdzamy ponownie
            // w następnej sesji (seria mogła go dostać).
            if (banner != null) bannerPrefs.edit().putString(animeName, banner).apply()
            banner
        } catch (_: Exception) { null }
    }

    suspend fun searchAnime(query: String): List<JikanAnimeInfo> = withContext(Dispatchers.IO) {
        try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8").replace("+", "%20")
            val json    = readUrlWithRetry("${baseUrl()}/api/jikan/search?q=$encoded&limit=10", auth())
            val data    = JSONObject(json).getJSONArray("data")
            (0 until data.length()).map { i -> parseAnimeInfo(data.getJSONObject(i)) }
        } catch (_: Exception) { emptyList() }
    }

    suspend fun fetchAnimeInfo(malId: Int): JikanAnimeInfo? = withContext(Dispatchers.IO) {
        try {
            val json = readUrlWithRetry("${baseUrl()}/api/jikan/anime/$malId", auth())
            val data = JSONObject(json).getJSONObject("data")
            parseAnimeInfo(data)
        } catch (_: Exception) { null }
    }

    /**
     * Automatic MAL match for a series folder name. MAL text search (Tenrai) is
     * tried first and its candidates are ranked by title similarity (MAL's own
     * order often puts a movie or a sequel first). When nothing is close enough,
     * AniList's fuzzy search supplies the MAL ID — it also catches glued folder
     * names like "marriagetoxin" that MAL search misses entirely.
     */
    suspend fun autoMatch(seriesName: String): MalMatch = withContext(Dispatchers.IO) {
        val query = TitleMatch.cleanSeriesName(seriesName)
        val candidates: List<JSONObject>? = try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8").replace("+", "%20")
            val json    = readUrlWithRetry("${baseUrl()}/api/jikan/search?q=$encoded&limit=10", auth())
            val data    = JSONObject(json).getJSONArray("data")
            (0 until data.length()).map { data.getJSONObject(it) }
        } catch (_: Exception) { null }

        val ranked = candidates.orEmpty()
            .map { it to TitleMatch.bestSimilarity(query, titlesOf(it)) + typeBonus(it) }
            .maxByOrNull { it.second }
        if (ranked != null && ranked.second >= STRONG_MATCH) {
            return@withContext MalMatch.Found(parseAnimeInfo(ranked.first))
        }

        val malId = fetchMalIdViaAniList(query)
        if (malId != null) {
            val info = candidates?.firstOrNull { it.optInt("mal_id") == malId }?.let(::parseAnimeInfo)
                ?: fetchAnimeInfo(malId)
            if (info != null) return@withContext MalMatch.Found(info)
        }

        when {
            ranked != null && ranked.second >= WEAK_MATCH -> MalMatch.Found(parseAnimeInfo(ranked.first))
            candidates == null                            -> MalMatch.Failed
            else                                          -> MalMatch.None
        }
    }

    private fun titlesOf(obj: JSONObject): List<String> = buildList {
        add(obj.optString("title"))
        add(obj.optString("title_english"))
        add(obj.optString("title_japanese"))
        obj.optJSONArray("title_synonyms")?.let { arr ->
            for (i in 0 until arr.length()) add(arr.optString(i))
        }
        obj.optJSONArray("titles")?.let { arr ->
            for (i in 0 until arr.length()) add(arr.optJSONObject(i)?.optString("title").orEmpty())
        }
    }.filter { it.isNotBlank() && it != "null" }.distinct()

    // Folders hold episodes, so a TV entry beats a same-named movie or recap.
    private fun typeBonus(obj: JSONObject): Double = when (obj.optString("type")) {
        "TV"                         -> 0.04
        "Movie", "Music", "PV", "CM" -> -0.04
        else                         -> 0.0
    }

    private suspend fun fetchMalIdViaAniList(animeName: String): Int? = withContext(Dispatchers.IO) {
        try {
            val gql = "query(\$search:String){Media(search:\$search,type:ANIME){idMal}}"
            val body = JSONObject()
                .put("query", gql)
                .put("variables", JSONObject().put("search", animeName))
                .toString()

            val conn = URL("https://graphql.anilist.co").openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            conn.connectTimeout = 8_000
            conn.readTimeout    = 12_000
            conn.doOutput       = true
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val json = conn.inputStream.use { it.bufferedReader().readText() }.also { conn.disconnect() }

            JSONObject(json)
                .optJSONObject("data")
                ?.optJSONObject("Media")
                ?.optInt("idMal", 0)
                ?.takeIf { it > 0 }
        } catch (_: Exception) { null }
    }

    private fun parseAnimeInfo(obj: JSONObject): JikanAnimeInfo {
        val genres = obj.optJSONArray("genres")?.let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }
        } ?: emptyList()
        val imageUrl = try {
            obj.getJSONObject("images").getJSONObject("jpg").getString("large_image_url")
                .takeIf { it.isNotBlank() }
        } catch (_: Exception) { null }
        val score = obj.optDouble("score").takeIf { !it.isNaN() && it > 0 }
        val year = obj.optInt("year").takeIf { it > 0 }
            ?: obj.optJSONObject("aired")
                ?.optJSONObject("prop")?.optJSONObject("from")
                ?.optInt("year")?.takeIf { it > 0 }
        val main = listOf(obj.optString("title"), obj.optString("title_english"))
        return JikanAnimeInfo(
            malId        = obj.getInt("mal_id"),
            title        = obj.optString("title", ""),
            titleEnglish = obj.optString("title_english").takeIf { it.isNotBlank() },
            score        = score,
            synopsis     = obj.optString("synopsis").takeIf { it.isNotBlank() },
            genres       = genres,
            status       = obj.optString("status").takeIf { it.isNotBlank() },
            episodes     = obj.optInt("episodes").takeIf { it > 0 },
            imageUrl     = imageUrl,
            year         = year,
            altTitles    = titlesOf(obj).filter { it !in main }
        )
    }
}
