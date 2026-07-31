package com.example.myapplication

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local mirror of watch progress at filesDir/progress.json.
 *
 * Survives offline watching and process death when the Pi server is unreachable,
 * then feeds that data back on reconnect. Writes are atomic (temp + rename) and
 * NEVER truncate an existing file to empty, so a bad/empty in-memory snapshot
 * can't wipe real progress. A corrupt read returns null (keep memory) rather than
 * deleting the file.
 */
@Singleton
class ProgressCacheStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val file = File(context.filesDir, "progress.json")
    private val tmp  = File(context.filesDir, "progress.json.tmp")

    suspend fun load(): AppProgress? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        try {
            val body = file.readText()
            if (body.isBlank()) return@withContext null
            parse(JSONObject(body))
        } catch (_: Exception) {
            null
        }
    }

    suspend fun save(progress: AppProgress) = withContext(Dispatchers.IO) {
        // Guard: never overwrite existing data with an empty snapshot.
        if (progress.series.isEmpty()) return@withContext
        try {
            tmp.writeText(build(progress))
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        } catch (_: Exception) {
            runCatching { tmp.delete() }
        }
    }

    private fun build(progress: AppProgress): String {
        val root = JSONObject()
        root.put("lastSeries", progress.lastSeries)
        val seriesObj = JSONObject()
        for ((name, sp) in progress.series) {
            val spObj = JSONObject()
            spObj.put("lastEp", sp.lastEp)
            val epsObj = JSONObject()
            for ((k, ep) in sp.episodes) {
                epsObj.put(k, JSONObject().apply {
                    put("time", ep.time)
                    put("duration", ep.duration)
                    put("watched", ep.watched)
                })
            }
            spObj.put("episodes", epsObj)
            seriesObj.put(name, spObj)
        }
        root.put("series", seriesObj)
        return root.toString()
    }

    private fun parse(obj: JSONObject): AppProgress {
        val lastSeries = obj.optString("lastSeries", "")
        val seriesObj  = obj.optJSONObject("series") ?: JSONObject()
        val series = mutableMapOf<String, SeriesProgress>()
        for (name in seriesObj.keys()) {
            val sp     = seriesObj.optJSONObject(name) ?: continue
            val epsObj = sp.optJSONObject("episodes") ?: JSONObject()
            val episodes = mutableMapOf<String, EpisodeProgress>()
            for (k in epsObj.keys()) {
                val e = epsObj.optJSONObject(k) ?: continue
                episodes[k] = EpisodeProgress(
                    time     = e.optDouble("time", 0.0),
                    duration = e.optDouble("duration", 0.0),
                    watched  = e.optBoolean("watched", false)
                )
            }
            series[name] = SeriesProgress(lastEp = sp.optInt("lastEp", 0), episodes = episodes)
        }
        return AppProgress(lastSeries = lastSeries, series = series)
    }
}
