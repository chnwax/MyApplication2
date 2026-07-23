package com.example.myapplication

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Progress stored on Pi at /root/progress.json, served via /api/progress HTTP endpoint.
 * Replaces Firebase Firestore — no cloud dependency.
 */
class FirestoreService(private val settingsStore: SettingsStore) {

    private suspend fun baseUrl(): String =
        settingsStore.serverUrl.first().trimEnd('/')

    private suspend fun authHeader(): String? = settingsStore.authHeader.first()

    private fun parseJson(data: Map<String, Any>): AppProgress {
        val lastSeries = data["lastSeries"] as? String ?: ""
        @Suppress("UNCHECKED_CAST")
        val seriesMap = data["series"] as? Map<String, Any> ?: emptyMap()
        val series = seriesMap.mapValues { (_, sv) ->
            @Suppress("UNCHECKED_CAST")
            val s = sv as? Map<String, Any> ?: return@mapValues SeriesProgress()
            val lastEp = (s["lastEp"] as? Number)?.toInt() ?: 0
            @Suppress("UNCHECKED_CAST")
            val episodes = (s["episodes"] as? Map<String, Any> ?: emptyMap()).mapValues { (_, ev) ->
                @Suppress("UNCHECKED_CAST")
                val e = ev as? Map<String, Any> ?: return@mapValues EpisodeProgress()
                EpisodeProgress(
                    time     = (e["time"]     as? Number)?.toDouble() ?: 0.0,
                    duration = (e["duration"] as? Number)?.toDouble() ?: 0.0,
                    watched  = e["watched"]   as? Boolean ?: false
                )
            }
            SeriesProgress(lastEp = lastEp, episodes = episodes)
        }
        return AppProgress(lastSeries = lastSeries, series = series)
    }

    suspend fun loadProgressFromCache(): AppProgress? = null  // no local cache — Pi is source of truth

    suspend fun loadProgress(): AppProgress? = withContext(Dispatchers.IO) {
        try {
            val auth = authHeader()
            val conn = URL("${baseUrl()}/api/progress").openConnection() as HttpURLConnection
            conn.connectTimeout = 6_000
            conn.readTimeout    = 6_000
            conn.requestMethod  = "GET"
            if (auth != null) conn.setRequestProperty("Authorization", auth)
            try {
                val code = conn.responseCode
                if (code != 200) {
                    android.util.Log.w("FirestoreService", "loadProgress HTTP $code")
                    return@withContext null
                }
                val body = conn.inputStream.use { it.bufferedReader().readText() }
                parseJson(jsonObjectToMap(JSONObject(body)))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            android.util.Log.w("FirestoreService", "loadProgress failed", e)
            null
        }
    }

    suspend fun saveProgress(progress: AppProgress) = withContext(Dispatchers.IO) {
        try {
            val auth    = authHeader()
            val payload = buildJsonPayload(progress)
            // POST /api/progress/merge — server deep-merges, so a second device's
            // save never clobbers series this device hasn't seen. (PUT = full replace.)
            val conn = URL("${baseUrl()}/api/progress/merge").openConnection() as HttpURLConnection
            conn.connectTimeout    = 6_000
            conn.readTimeout       = 6_000
            conn.requestMethod     = "POST"
            conn.doOutput          = true
            conn.setRequestProperty("Content-Type", "application/json")
            if (auth != null) conn.setRequestProperty("Authorization", auth)
            try {
                OutputStreamWriter(conn.outputStream).use { it.write(payload) }
                val code = conn.responseCode
                if (code != 200) {
                    android.util.Log.w("FirestoreService", "saveProgress HTTP $code")
                } else {
                    conn.inputStream.use { it.readBytes() }
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            android.util.Log.w("FirestoreService", "saveProgress failed", e)
        }
    }

    private fun buildJsonPayload(progress: AppProgress): String {
        val root = JSONObject()
        root.put("lastSeries", progress.lastSeries)
        val seriesObj = JSONObject()
        for ((name, sp) in progress.series) {
            val spObj = JSONObject()
            spObj.put("lastEp", sp.lastEp)
            val epsObj = JSONObject()
            for ((k, ep) in sp.episodes) {
                val epObj = JSONObject()
                epObj.put("time", ep.time)
                epObj.put("duration", ep.duration)
                epObj.put("watched", ep.watched)
                epsObj.put(k, epObj)
            }
            spObj.put("episodes", epsObj)
            seriesObj.put(name, spObj)
        }
        root.put("series", seriesObj)
        return root.toString()
    }

    @Suppress("UNCHECKED_CAST")
    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        for (key in obj.keys()) {
            when (val v = obj.get(key)) {
                is JSONObject -> map[key] = jsonObjectToMap(v)
                else          -> map[key] = v
            }
        }
        return map
    }
}
