package com.example.myapplication

import com.example.myapplication.di.AppScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Automatic series ↔ MyAnimeList linking.
 *
 * Every series in the collection gets matched in the background (one request at
 * a time, paced for Jikan's rate limit) and the result is kept for good. A link
 * picked or removed by hand is never touched again. [links] is the single source
 * of MAL data for the UI: hero meta, series details and the library search.
 */
@Singleton
class MalLinker @Inject constructor(
    private val jikan: JikanService,
    private val store: BookmarkStore,
    private val settingsStore: SettingsStore,
    @AppScope appScope: CoroutineScope
) {
    private val _links = MutableStateFlow<Map<String, JikanAnimeInfo>>(emptyMap())
    val links: StateFlow<Map<String, JikanAnimeInfo>> = _links.asStateFlow()

    private val loaded = CompletableDeferred<Unit>()
    private val network = Mutex()
    private val refreshed = Collections.synchronizedSet(mutableSetOf<String>())

    init {
        appScope.launch(Dispatchers.IO) {
            val stored = store.allLinks()
            _links.update { stored + it }
            loaded.complete(Unit)
        }
    }

    fun isManual(seriesName: String): Boolean = store.isManual(seriesName)

    /** The linked info, matched on the spot when the series isn't linked yet. */
    suspend fun ensure(seriesName: String): JikanAnimeInfo? {
        loaded.await()
        _links.value[seriesName]?.let { linked ->
            refreshIfOutdated(seriesName, linked)
            return _links.value[seriesName]
        }
        if (!canAutoLink(seriesName)) return null
        return (match(seriesName) as? MalMatch.Found)?.info
    }

    /** Links every series that isn't linked yet. Stops at the first network failure. */
    suspend fun linkAll(seriesNames: List<String>) {
        loaded.await()
        for (name in seriesNames) {
            val linked = _links.value[name]
            val result = when {
                linked != null         -> if (refreshIfOutdated(name, linked)) MalMatch.Found(linked) else continue
                !canAutoLink(name)     -> continue
                else                   -> match(name)
            }
            if (result == MalMatch.Failed) return   // serwer leży — reszta przy następnym starcie
            delay(PACE_MS)
        }
    }

    suspend fun linkManually(seriesName: String, info: JikanAnimeInfo) {
        store.setLink(seriesName, info, manual = true)
        _links.update { it + (seriesName to info) }
    }

    suspend fun unlink(seriesName: String) {
        store.unlink(seriesName)
        _links.update { it - seriesName }
    }

    private fun canAutoLink(seriesName: String): Boolean {
        if (settingsStore.offlineNow || store.isManual(seriesName)) return false
        val noMatch = store.noMatchSince(seriesName) ?: return true
        return System.currentTimeMillis() - noMatch > RETRY_NO_MATCH_MS
    }

    private suspend fun match(seriesName: String): MalMatch = network.withLock {
        _links.value[seriesName]?.let { return@withLock MalMatch.Found(it) }
        val result = jikan.autoMatch(seriesName)
        when (result) {
            is MalMatch.Found  -> {
                store.setLink(seriesName, result.info, manual = false)
                _links.update { it + (seriesName to result.info) }
            }
            MalMatch.None      -> store.markNoMatch(seriesName)
            MalMatch.Failed    -> Unit
        }
        result
    }

    /** Old cache format (no year / alternative titles): refetch by ID once per run. */
    private suspend fun refreshIfOutdated(seriesName: String, linked: JikanAnimeInfo): Boolean {
        if (settingsStore.offlineNow || !store.isInfoOutdated(seriesName)) return false
        if (!refreshed.add(seriesName)) return false
        val fresh = network.withLock { jikan.fetchAnimeInfo(linked.malId) } ?: return true
        store.setLink(seriesName, fresh, manual = store.isManual(seriesName))
        _links.update { it + (seriesName to fresh) }
        return true
    }

    private companion object {
        const val PACE_MS           = 1_200L                       // Jikan: ~3 req/s, 60/min
        const val RETRY_NO_MATCH_MS = 7L * 24 * 60 * 60 * 1000     // tydzień
    }
}
