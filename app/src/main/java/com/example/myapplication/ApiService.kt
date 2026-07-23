package com.example.myapplication

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class ApiService {

    private suspend fun <T> withRetry(times: Int = 3, block: suspend () -> T): T {
        var last: Exception? = null
        repeat(times) { attempt ->
            try { return block() } catch (e: Exception) {
                last = e
                if (attempt < times - 1) delay(800L * (attempt + 1))
            }
        }
        throw last ?: IllegalStateException("withRetry: all $times attempts failed with no exception")
    }

    suspend fun fetchSeries(baseUrl: String, authHeader: String? = null): List<AnimeSeriesInfo> = withContext(Dispatchers.IO) {
        withRetry {
            val conn = URL("$baseUrl/api/anime").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 6_000
                conn.readTimeout = 6_000
                conn.requestMethod = "GET"
                if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
                val body = conn.inputStream.bufferedReader().readText()
                val arr = JSONArray(body)
                List(arr.length()) { i ->
                    val obj = arr.getJSONObject(i)
                    AnimeSeriesInfo(
                        name = obj.getString("name"),
                        episodeCount = obj.getInt("episodeCount")
                    )
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun fetchSeasons(baseUrl: String, seriesName: String, authHeader: String? = null): List<SeasonInfo> =
        withContext(Dispatchers.IO) {
            withRetry {
                val encoded = java.net.URLEncoder.encode(seriesName, "UTF-8").replace("+", "%20")
                val fullUrl = "$baseUrl/api/anime/$encoded/seasons"
                val conn = URL(fullUrl).openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 8_000
                    conn.readTimeout = 8_000
                    conn.requestMethod = "GET"
                    if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
                    val code = conn.responseCode
                    if (code != 200) {
                        val errBody = conn.errorStream?.bufferedReader()?.readText()?.take(200) ?: ""
                        throw Exception("HTTP $code for $fullUrl — $errBody")
                    }
                    val body = conn.inputStream.bufferedReader().readText()
                    val arr = JSONArray(body)
                    List(arr.length()) { i ->
                        val obj = arr.getJSONObject(i)
                        val seasonName = if (obj.isNull("season")) "" else obj.optString("season", "")
                            .let { if (it == "null") "" else it }
                        val epArr = obj.getJSONArray("episodes")
                        SeasonInfo(
                            name = seasonName,
                            episodes = List(epArr.length()) { j -> epArr.getString(j) }
                        )
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    fun streamUrl(baseUrl: String, seriesName: String, episodePath: String): String {
        val encodedSeries = java.net.URLEncoder.encode(seriesName, "UTF-8").replace("+", "%20")
        val encodedPath = episodePath.split("/")
            .joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        return "$baseUrl/stream/$encodedSeries/$encodedPath"
    }

    fun downloadUrl(baseUrl: String, seriesName: String, episodePath: String): String =
        streamUrl(baseUrl, seriesName, episodePath)

    suspend fun fetchSecretSeries(baseUrl: String, authHeader: String? = null): List<AnimeSeriesInfo> = withContext(Dispatchers.IO) {
        withRetry {
            val conn = URL("$baseUrl/api/x").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 6_000
                conn.readTimeout    = 6_000
                conn.requestMethod  = "GET"
                if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
                val body = conn.inputStream.bufferedReader().readText()
                val arr  = JSONArray(body)
                List(arr.length()) { i ->
                    val obj = arr.getJSONObject(i)
                    AnimeSeriesInfo(name = obj.getString("name"), episodeCount = obj.optInt("episodeCount", 0))
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun fetchSecretTextFiles(baseUrl: String, seriesName: String, authHeader: String? = null): List<String> = withContext(Dispatchers.IO) {
        withRetry {
            val encoded = java.net.URLEncoder.encode(seriesName, "UTF-8").replace("+", "%20")
            val conn    = URL("$baseUrl/api/x/$encoded/files").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 6_000
                conn.readTimeout    = 6_000
                conn.requestMethod  = "GET"
                if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
                val body = conn.inputStream.bufferedReader().readText()
                val arr  = JSONArray(body)
                List(arr.length()) { i -> arr.getString(i) }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun fetchTracks(baseUrl: String, seriesName: String, episodePath: String, authHeader: String? = null): EpisodeSegments =
        withContext(Dispatchers.IO) {
            try {
                val encodedSeries = java.net.URLEncoder.encode(seriesName, "UTF-8").replace("+", "%20")
                val encodedPath   = episodePath.split("/")
                    .joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                val conn = URL("$baseUrl/api/tracks?path=$encodedSeries/$encodedPath")
                    .openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 5_000
                    conn.readTimeout    = 15_000
                    conn.requestMethod  = "GET"
                    if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
                    val body = conn.inputStream.bufferedReader().readText()
                    val json = org.json.JSONObject(body)
                    fun seg(key: String): EpisodeSegment? {
                        val obj = json.optJSONObject(key) ?: return null
                        return EpisodeSegment(obj.optDouble("start", 0.0), obj.optDouble("end", 0.0))
                    }
                    EpisodeSegments(intro = seg("intro"), opening = seg("opening"), outro = seg("outro"), ending = seg("ending"), credits = seg("credits"), prologue = seg("prologue"), epilogue = seg("epilogue"))
                } finally { conn.disconnect() }
            } catch (e: Exception) { EpisodeSegments() }
        }

    suspend fun fetchSecretTextContent(baseUrl: String, seriesName: String, filename: String, authHeader: String? = null): String = withContext(Dispatchers.IO) {
        withRetry {
            val encodedSeries = java.net.URLEncoder.encode(seriesName, "UTF-8").replace("+", "%20")
            val encodedFile   = java.net.URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
            val conn          = URL("$baseUrl/api/x/$encodedSeries/file/$encodedFile").openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 5_000
                conn.readTimeout    = 10_000
                conn.requestMethod  = "GET"
                if (authHeader != null) conn.setRequestProperty("Authorization", authHeader)
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn.disconnect()
            }
        }
    }

}
