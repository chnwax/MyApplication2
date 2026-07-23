package com.example.myapplication

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.seriesOrderDataStore: DataStore<Preferences>
    by preferencesDataStore(name = "series_order_v2")

class SeriesOrderStore(private val context: Context) {

    private val ORDER_KEY = stringPreferencesKey("order")

    suspend fun getOrder(): List<String> =
        context.seriesOrderDataStore.data
            .map { prefs ->
                val raw = prefs[ORDER_KEY] ?: return@map emptyList()
                if (raw.startsWith("[")) {
                    // JSON array format (current)
                    val arr = JSONArray(raw)
                    (0 until arr.length()).map { arr.getString(it) }
                } else {
                    // Migrate from legacy newline-separated format
                    raw.split("\n").filter { it.isNotBlank() }
                }
            }
            .first()

    suspend fun saveOrder(names: List<String>) {
        val json = JSONArray(names).toString()
        context.seriesOrderDataStore.edit { prefs -> prefs[ORDER_KEY] = json }
    }
}
