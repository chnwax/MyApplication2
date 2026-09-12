package com.example.myapplication

import android.content.Context
import com.example.myapplication.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Jedno wejście historii: seria + odcinek + moment ostatniego oglądania. */
data class HistoryEntry(
    val series: String,
    val epIndex: Int,
    val at: Long
)

/**
 * Kiedy co było oglądane — czysto lokalny dziennik (filesDir/history.json).
 *
 * Postęp oglądania (czas/obejrzane) trzyma [ProgressRepository] i synchronizuje
 * go z serwerem; ten model nie ma jednak żadnego znacznika czasu, więc ekran
 * „Historia" nie miałby czego pokazać w kolumnie „kiedy". Ten dziennik dokłada
 * tylko brakujący wymiar czasu i NIE dotyka formatu synchronizowanego z Pi —
 * dzięki temu nie ma ryzyka rozjechania się danych postępu.
 *
 * Zapis jest atomowy (temp + rename) i odbywa się z opóźnieniem 3 s od ostatniej
 * zmiany, więc odtwarzanie (wpis co ~3 s) nie generuje ruchu na dysku.
 */
@OptIn(FlowPreview::class)
@Singleton
class WatchHistoryStore @Inject constructor(
    @ApplicationContext context: Context,
    @AppScope private val appScope: CoroutineScope
) {
    private val file = File(context.filesDir, "history.json")
    private val tmp  = File(context.filesDir, "history.json.tmp")

    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    /** Najnowsze na początku listy. */
    val entries: StateFlow<List<HistoryEntry>> = _entries.asStateFlow()

    @Volatile private var loaded = false

    init {
        appScope.launch { load() }
        appScope.launch {
            _entries.drop(1).debounce(3_000).collect { persist(it) }
        }
    }

    suspend fun load() {
        if (loaded) return
        val parsed = withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) return@runCatching emptyList<HistoryEntry>()
                val body = file.readText()
                if (body.isBlank()) return@runCatching emptyList<HistoryEntry>()
                val arr = JSONArray(body)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    HistoryEntry(
                        series  = o.optString("series"),
                        epIndex = o.optInt("ep", 0),
                        at      = o.optLong("at", 0L)
                    )
                }.filter { it.series.isNotEmpty() }
            }.getOrDefault(emptyList())
        }
        loaded = true
        // Merge: cokolwiek dopisało się przed zakończeniem odczytu ma pierwszeństwo.
        _entries.value = dedupe(_entries.value + parsed)
    }

    /**
     * Odnotuj oglądanie. Wielokrotne wywołania dla tego samego odcinka tylko
     * odświeżają znacznik czasu — historia nie puchnie od tykania co 3 s.
     */
    fun record(series: String, epIndex: Int, at: Long = System.currentTimeMillis()) {
        if (series.isEmpty() || epIndex < 0) return
        // Odtwarzacz woła to co ~3 s. Dopóki gramy ten sam odcinek, odświeżamy
        // znacznik najwyżej raz na pół minuty — reszta to zbędna praca i emisje.
        val head = _entries.value.firstOrNull()
        if (head != null && head.series == series && head.epIndex == epIndex &&
            at - head.at < 30_000L
        ) return
        _entries.value = dedupe(listOf(HistoryEntry(series, epIndex, at)) + _entries.value)
    }

    fun clear() {
        _entries.value = emptyList()
        appScope.launch { withContext(Dispatchers.IO) { runCatching { file.delete() } } }
    }

    /** Usuwa całą historię jednej serii (akcja kontekstowa na liście). */
    fun forget(series: String) {
        _entries.value = _entries.value.filterNot { it.series == series }
    }

    private fun dedupe(list: List<HistoryEntry>): List<HistoryEntry> =
        list.sortedByDescending { it.at }
            .distinctBy { it.series to it.epIndex }
            .take(MAX_ENTRIES)

    private suspend fun persist(list: List<HistoryEntry>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("series", e.series)
                    put("ep", e.epIndex)
                    put("at", e.at)
                })
            }
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }.onFailure { runCatching { tmp.delete() } }
        Unit
    }

    private companion object {
        const val MAX_ENTRIES = 300
    }
}
