package com.example.myapplication

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Persists series-name → local image file path across app restarts.
 * Obrazek jest zapisany fizycznie na dysku w filesDir/anime_posters/
 * i ładuje się bez internetu.
 */
class SeriesImageStore(context: Context) {
    private val prefs = context.getSharedPreferences("series_images_v2", Context.MODE_PRIVATE)
    private val postersDir = File(context.filesDir, "anime_posters").also { it.mkdirs() }

    fun getLocalPath(name: String): String? {
        val saved = prefs.getString(name, null) ?: return null
        // Sprawdź czy plik nadal istnieje na dysku
        return if (File(saved).exists()) saved else null
    }

    fun saveLocalPath(name: String, path: String) =
        prefs.edit().putString(name, path).apply()

    fun remove(name: String) {
        val path = prefs.getString(name, null)
        if (path != null) File(path).delete()
        prefs.edit().remove(name).apply()
    }

    /** Drop posters for series no longer present on the server. */
    fun cleanup(validSeries: Set<String>) {
        prefs.all.keys.toList()
            .filter { it !in validSeries }
            .forEach { remove(it) }
    }

    fun posterFile(name: String): File {
        val safe = name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return File(postersDir, "$safe.jpg")
    }

    suspend fun downloadPoster(name: String, url: String): String? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
                connectTimeout = 10_000
                readTimeout    = 15_000
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            if (bytes.size < 100) return@withContext null
            val file = posterFile(name)
            file.writeBytes(bytes)
            saveLocalPath(name, file.absolutePath)
            file.absolutePath
        } catch (_: Exception) { null }
    }

    /** Fetch poster from server's /api/anime/:name/poster endpoint. Returns null on 202/error. */
    suspend fun downloadFromServer(name: String, baseUrl: String, authHeader: String?): String? = withContext(Dispatchers.IO) {
        try {
            val encoded = java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            val conn = (URL("$baseUrl/api/anime/$encoded/poster").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout    = 12_000
                if (authHeader != null) setRequestProperty("Authorization", authHeader)
            }
            if (conn.responseCode != 200) { conn.disconnect(); return@withContext null }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            if (bytes.size < 100) return@withContext null
            val file = posterFile(name)
            file.writeBytes(bytes)
            saveLocalPath(name, file.absolutePath)
            file.absolutePath
        } catch (_: Exception) { null }
    }
}
