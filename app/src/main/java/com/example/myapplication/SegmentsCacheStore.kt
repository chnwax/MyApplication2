package com.example.myapplication

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local cache of intro/outro/credits segments at filesDir/segments.json.
 *
 * Segments are derived server-side (ffprobe over MKV chapters) and normally fetched
 * per-episode from /api/tracks. That fails offline, so markers are cached here — written
 * when an episode is downloaded (network is up) and when it is played online, then read
 * back so auto-skip works with no server.
 *
 * Layout: { seriesName: { relativeFilename: { intro: {start,end}, outro: {...}, ... } } }.
 * Writes are atomic (temp + rename); a corrupt/empty read yields empty segments.
 */
@Singleton
class SegmentsCacheStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val file = File(context.filesDir, "segments.json")
    private val tmp  = File(context.filesDir, "segments.json.tmp")
    private val mutex = Mutex()

    suspend fun get(seriesName: String, filename: String): EpisodeSegments = withContext(Dispatchers.IO) {
        val root = loadRoot() ?: return@withContext EpisodeSegments()
        val series = root.optJSONObject(seriesName) ?: return@withContext EpisodeSegments()
        val obj = series.optJSONObject(filename) ?: return@withContext EpisodeSegments()
        parseSegments(obj)
    }

    suspend fun put(seriesName: String, filename: String, seg: EpisodeSegments) = withContext(Dispatchers.IO) {
        if (seg == EpisodeSegments()) return@withContext   // nothing to cache
        mutex.withLock {
            val root   = loadRoot() ?: JSONObject()
            val series = root.optJSONObject(seriesName) ?: JSONObject().also { root.put(seriesName, it) }
            series.put(filename, buildSegments(seg))
            try {
                tmp.writeText(root.toString())
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            } catch (_: Exception) {
                runCatching { tmp.delete() }
            }
        }
    }

    private fun loadRoot(): JSONObject? {
        if (!file.exists()) return null
        return try {
            val body = file.readText()
            if (body.isBlank()) null else JSONObject(body)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildSegments(seg: EpisodeSegments): JSONObject {
        val o = JSONObject()
        fun put(key: String, s: EpisodeSegment?) {
            if (s != null) o.put(key, JSONObject().put("start", s.start).put("end", s.end))
        }
        put("intro", seg.intro)
        put("opening", seg.opening)
        put("outro", seg.outro)
        put("ending", seg.ending)
        put("credits", seg.credits)
        put("prologue", seg.prologue)
        put("epilogue", seg.epilogue)
        return o
    }

    private fun parseSegments(o: JSONObject): EpisodeSegments {
        fun seg(key: String): EpisodeSegment? {
            val s = o.optJSONObject(key) ?: return null
            return EpisodeSegment(s.optDouble("start", 0.0), s.optDouble("end", 0.0))
        }
        return EpisodeSegments(
            intro    = seg("intro"),
            opening  = seg("opening"),
            outro    = seg("outro"),
            ending   = seg("ending"),
            credits  = seg("credits"),
            prologue = seg("prologue"),
            epilogue = seg("epilogue")
        )
    }
}
