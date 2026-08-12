package com.example.myapplication

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local mirror of each series' season/episode layout at filesDir/seasons.json.
 *
 * The layout is fetched from the server only; it is cached here so offline mode can
 * rebuild the FULL ordered episode list. That ordering is load-bearing: watch progress
 * is keyed by an episode's position in the full list, so an offline view built from the
 * downloaded subset alone would renumber episodes and read the wrong watched flags.
 *
 * Writes are atomic (temp + rename) and never truncate an existing file to empty.
 */
@Singleton
class SeasonsCacheStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val file = File(context.filesDir, "seasons.json")
    private val tmp  = File(context.filesDir, "seasons.json.tmp")
    private val mutex = Mutex()

    // series name -> ordered seasons
    suspend fun load(): Map<String, List<SeasonInfo>> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyMap()
        try {
            val body = file.readText()
            if (body.isBlank()) return@withContext emptyMap()
            parse(JSONObject(body))
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun get(seriesName: String): List<SeasonInfo> = load()[seriesName] ?: emptyList()

    suspend fun put(seriesName: String, seasons: List<SeasonInfo>) = withContext(Dispatchers.IO) {
        if (seasons.isEmpty()) return@withContext
        mutex.withLock {
            val current = load().toMutableMap()
            current[seriesName] = seasons
            try {
                tmp.writeText(build(current))
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            } catch (_: Exception) {
                runCatching { tmp.delete() }
            }
        }
    }

    private fun build(all: Map<String, List<SeasonInfo>>): String {
        val root = JSONObject()
        for ((name, seasons) in all) {
            val arr = JSONArray()
            for (s in seasons) {
                val epArr = JSONArray()
                s.episodes.forEach { epArr.put(it) }
                arr.put(JSONObject().apply {
                    put("season", s.name)
                    put("episodes", epArr)
                })
            }
            root.put(name, arr)
        }
        return root.toString()
    }

    private fun parse(obj: JSONObject): Map<String, List<SeasonInfo>> {
        val out = mutableMapOf<String, List<SeasonInfo>>()
        for (name in obj.keys()) {
            val arr = obj.optJSONArray(name) ?: continue
            val seasons = ArrayList<SeasonInfo>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val epArr = s.optJSONArray("episodes") ?: JSONArray()
                seasons.add(
                    SeasonInfo(
                        name = s.optString("season", ""),
                        episodes = List(epArr.length()) { epArr.getString(it) }
                    )
                )
            }
            out[name] = seasons
        }
        return out
    }
}
