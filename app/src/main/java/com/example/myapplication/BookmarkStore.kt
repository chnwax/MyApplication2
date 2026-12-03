package com.example.myapplication

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists two independent things in SharedPreferences (JSON, no extra deps):
 *  - bookmarks: the ordered "Moja lista" set of series names,
 *  - MAL links: series name → MAL ID + cached JikanAnimeInfo. Any series can be
 *    linked (automatically or by hand), bookmarked or not.
 */
class BookmarkStore(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("anime_bookmarks", Context.MODE_PRIVATE)
    }

    // ── Bookmarks ─────────────────────────────────────────────────────────────

    /** Returns all bookmarked series names (ordered by insertion). */
    fun getBookmarkedNames(): List<String> {
        val raw = prefs.getString(KEY_ORDER, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
    }

    fun isBookmarked(seriesName: String): Boolean =
        getBookmarkedNames().contains(seriesName)

    /** Adds [seriesName] to the bookmarks. Idempotent. */
    suspend fun addBookmark(seriesName: String) = withContext(Dispatchers.IO) {
        val order = getBookmarkedNames().toMutableList()
        if (order.contains(seriesName)) return@withContext
        order.add(seriesName)
        prefs.edit().putString(KEY_ORDER, JSONArray(order).toString()).apply()
    }

    /** Removes [seriesName] from the bookmarks. The MAL link stays. */
    suspend fun removeBookmark(seriesName: String) = withContext(Dispatchers.IO) {
        val order = getBookmarkedNames().toMutableList().also { it.remove(seriesName) }
        prefs.edit().putString(KEY_ORDER, JSONArray(order).toString()).apply()
    }

    // ── MAL links ─────────────────────────────────────────────────────────────

    /** Returns the cached JikanAnimeInfo for [seriesName], or null if not linked. */
    fun getInfo(seriesName: String): JikanAnimeInfo? {
        if (getMalId(seriesName) == null) return null
        val raw = prefs.getString(infoKey(seriesName), null) ?: return null
        return try { parseInfo(JSONObject(raw)) } catch (_: Exception) { null }
    }

    /** Returns the MAL ID linked to this series, or null. */
    fun getMalId(seriesName: String): Int? {
        // 0 = old "bookmark without MAL" entries — those count as unlinked.
        val id = prefs.getInt(malIdKey(seriesName), -1)
        return if (id <= 0) null else id
    }

    /** Every linked series with its cached info. */
    fun allLinks(): Map<String, JikanAnimeInfo> =
        prefs.all.keys
            .filter { it.startsWith(MALID_PREFIX) }
            .map { it.removePrefix(MALID_PREFIX) }
            .mapNotNull { name -> getInfo(name)?.let { name to it } }
            .toMap()

    /** True when the user picked (or removed) the link by hand — auto-linking keeps off. */
    fun isManual(seriesName: String): Boolean =
        prefs.getBoolean(manualKey(seriesName), false)

    suspend fun setLink(seriesName: String, info: JikanAnimeInfo, manual: Boolean) =
        withContext(Dispatchers.IO) {
            prefs.edit()
                .putInt(malIdKey(seriesName), info.malId)
                .putString(infoKey(seriesName), serializeInfo(info))
                .putBoolean(manualKey(seriesName), manual)
                .remove(noMatchKey(seriesName))
                .apply()
        }

    /** Drops the link by hand: the series stays unlinked until the user links it again. */
    suspend fun unlink(seriesName: String) = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(malIdKey(seriesName))
            .remove(infoKey(seriesName))
            .putBoolean(manualKey(seriesName), true)
            .apply()
    }

    /** Auto-linking found nothing — remember when, so it isn't retried on every start. */
    suspend fun markNoMatch(seriesName: String) = withContext(Dispatchers.IO) {
        prefs.edit().putLong(noMatchKey(seriesName), System.currentTimeMillis()).apply()
    }

    fun noMatchSince(seriesName: String): Long? =
        prefs.getLong(noMatchKey(seriesName), -1L).takeIf { it > 0 }

    /** Cached info predates the current format (no year / alternative titles) — worth a refetch. */
    fun isInfoOutdated(seriesName: String): Boolean {
        val raw = prefs.getString(infoKey(seriesName), null) ?: return false
        return try { JSONObject(raw).optInt("v", 1) < INFO_VERSION } catch (_: Exception) { true }
    }

    // ── Serialization ─────────────────────────────────────────────────────────

    private fun serializeInfo(info: JikanAnimeInfo): String = JSONObject().apply {
        put("v",            INFO_VERSION)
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
        put("altTitles",    JSONArray(info.altTitles))
    }.toString()

    private fun parseInfo(obj: JSONObject): JikanAnimeInfo {
        fun strings(key: String) = obj.optJSONArray(key)?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }
        } ?: emptyList()
        return JikanAnimeInfo(
            malId        = obj.getInt("malId"),
            title        = obj.optString("title", ""),
            titleEnglish = obj.optString("titleEnglish").takeIf { it.isNotBlank() },
            score        = obj.optDouble("score").takeIf { !it.isNaN() && it > 0 },
            synopsis     = obj.optString("synopsis").takeIf { it.isNotBlank() },
            genres       = strings("genres"),
            status       = obj.optString("status").takeIf { it.isNotBlank() },
            episodes     = obj.optInt("episodes").takeIf { it > 0 },
            imageUrl     = obj.optString("imageUrl").takeIf { it.isNotBlank() },
            year         = obj.optInt("year").takeIf { it > 0 },
            altTitles    = strings("altTitles")
        )
    }

    // ── Keys ──────────────────────────────────────────────────────────────────

    private fun infoKey(name: String)    = "info::$name"
    private fun malIdKey(name: String)   = "$MALID_PREFIX$name"
    private fun manualKey(name: String)  = "malmanual::$name"
    private fun noMatchKey(name: String) = "malnone::$name"

    companion object {
        private const val KEY_ORDER    = "bookmark_order"
        private const val MALID_PREFIX = "malid::"
        private const val INFO_VERSION = 2
    }
}
