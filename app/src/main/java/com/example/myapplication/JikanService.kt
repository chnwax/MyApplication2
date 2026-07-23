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

    suspend fun fetchImageUrl(animeName: String): String? = withContext(Dispatchers.IO) {
        try {
            val encoded = java.net.URLEncoder.encode(animeName, "UTF-8").replace("+", "%20")
            val json    = readUrlWithRetry("${baseUrl()}/api/jikan/search?q=$encoded&limit=1", auth())
            val data    = JSONObject(json).getJSONArray("data")
            if (data.length() == 0) return@withContext null
            data.getJSONObject(0)
                .getJSONObject("images")
                .getJSONObject("jpg")
                .getString("large_image_url")
                .takeIf { it.isNotBlank() }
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

    suspend fun fetchAnimeInfoByName(animeName: String): JikanAnimeInfo? = withContext(Dispatchers.IO) {
        val direct = try {
            val encoded = java.net.URLEncoder.encode(animeName, "UTF-8").replace("+", "%20")
            val json    = readUrlWithRetry("${baseUrl()}/api/jikan/search?q=$encoded&limit=1", auth())
            val data    = JSONObject(json).getJSONArray("data")
            if (data.length() == 0) null else parseAnimeInfo(data.getJSONObject(0))
        } catch (_: Exception) { null }
        if (direct != null) return@withContext direct
        // Fallback: MAL-owe wyszukiwanie tekstowe gubi część tytułów (np. sklejone
        // jednowyrazowe nazwy folderów jak "marriagetoxin"), mimo że anime jest na
        // MAL — AniList znajduje je i daje idMal, a pobranie z Jikan po ID działa.
        val malId = fetchMalIdViaAniList(animeName) ?: return@withContext null
        fetchAnimeInfo(malId)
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
            year         = year
        )
    }
}
