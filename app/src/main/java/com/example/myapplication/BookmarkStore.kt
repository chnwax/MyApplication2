package com.example.myapplication

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists bookmarked anime (series name → MAL ID mapping + cached JikanAnimeInfo).
 * Stored in SharedPreferences as JSON so no extra dependencies are needed.
 */
class BookmarkStore(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("anime_bookmarks", Context.MODE_PRIVATE)
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /** Returns all bookmarked series names (ordered by insertion). */
    fun getBookmarkedNames(): List<String> {
        val raw = prefs.getString(KEY_ORDER, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    /** Returns the cached JikanAnimeInfo for [seriesName], or null if not bookmarked / no cache. */
    fun getInfo(seriesName: String): JikanAnimeInfo? {
        val raw = prefs.getString(infoKey(seriesName), null) ?: return null
        return try { parseInfo(JSONObject(raw)) } catch (_: Exception) { null }
    }

    /** Returns the MAL ID linked to this series, or null. */
    fun getMalId(seriesName: String): Int? {
        val id = prefs.getInt(malIdKey(seriesName), -1)
        return if (id == -1) null else id
    }

    fun isBookmarked(seriesName: String): Boolean =
        getBookmarkedNames().contains(seriesName)

    /**
     * Adds a bookmark, linking [seriesName] to the given [info].
     * Safe to call multiple times (idempotent by seriesName).
     */
    suspend fun addBookmark(seriesName: String, info: JikanAnimeInfo) =
        withContext(Dispatchers.IO) {
            val order = getBookmarkedNames().toMutableList()
            if (!order.contains(seriesName)) order.add(seriesName)
            prefs.edit()
                .putString(KEY_ORDER, JSONArray(order).toString())
                .putInt(malIdKey(seriesName), info.malId)
                .putString(infoKey(seriesName), serializeInfo(info))
                .apply()
        }

    /** Removes bookmark for [seriesName]. */
    suspend fun removeBookmark(seriesName: String) = withContext(Dispatchers.IO) {
        val order = getBookmarkedNames().toMutableList().also { it.remove(seriesName) }
        prefs.edit()
            .putString(KEY_ORDER, JSONArray(order).toString())
            .remove(malIdKey(seriesName))
            .remove(infoKey(seriesName))
            .apply()
    }

    /** Caches JikanAnimeInfo for any series (no bookmark entry needed). */
    suspend fun cacheHeroInfo(seriesName: String, info: JikanAnimeInfo) = withContext(Dispatchers.IO) {
        prefs.edit().putString(infoKey(seriesName), serializeInfo(info)).apply()
    }

    /** Updates the cached JikanAnimeInfo for an already-bookmarked series. */
    suspend fun updateInfo(seriesName: String, info: JikanAnimeInfo) = withContext(Dispatchers.IO) {
        prefs.edit()
            .putInt(malIdKey(seriesName), info.malId)
            .putString(infoKey(seriesName), serializeInfo(info))
            .apply()
    }

    // ── Serialization ─────────────────────────────────────────────────────────

    private fun serializeInfo(info: JikanAnimeInfo): String = JSONObject().apply {
        put("malId",        info.malId)
        put("title",        info.title)
        putOpt("titleEnglish", info.titleEnglish)
        putOpt("score",     info.score)
        putOpt("synopsis",  info.synopsis)
        put("genres",       JSONArray(info.genres))
        putOpt("status",    info.status)
        putOpt("episodes",  info.episodes)
        putOpt("imageUrl",  info.imageUrl)
        putOpt("year",      info.year)
    }.toString()

    private fun parseInfo(obj: JSONObject): JikanAnimeInfo {
        val genres = obj.optJSONArray("genres")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }
        } ?: emptyList()
        return JikanAnimeInfo(
            malId        = obj.getInt("malId"),
            title        = obj.optString("title", ""),
            titleEnglish = obj.optString("titleEnglish").takeIf { it.isNotBlank() },
            score        = obj.optDouble("score").takeIf { !it.isNaN() && it > 0 },
            synopsis     = obj.optString("synopsis").takeIf { it.isNotBlank() },
            genres       = genres,
            status       = obj.optString("status").takeIf { it.isNotBlank() },
            episodes     = obj.optInt("episodes").takeIf { it > 0 },
            imageUrl     = obj.optString("imageUrl").takeIf { it.isNotBlank() },
            year         = obj.optInt("year").takeIf { it > 0 }
        )
    }

    // ── Keys ──────────────────────────────────────────────────────────────────

    private fun infoKey(name: String)  = "info::$name"
    private fun malIdKey(name: String) = "malid::$name"

    companion object {
        private const val KEY_ORDER = "bookmark_order"
    }
}
