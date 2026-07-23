package com.example.myapplication

import android.content.Context

class TrackPrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("track_prefs_v2", Context.MODE_PRIVATE)

    fun getPreferredAudioLang(seriesName: String): String? =
        prefs.getString("${seriesName}_audio_lang", null)

    fun setPreferredAudioLang(seriesName: String, lang: String?) =
        prefs.edit().putString("${seriesName}_audio_lang", lang).apply()

    fun getPreferredSubLang(seriesName: String): String? =
        prefs.getString("${seriesName}_sub_lang", null)

    fun setPreferredSubLang(seriesName: String, lang: String?) =
        prefs.edit().putString("${seriesName}_sub_lang", lang).apply()

    fun getPreferredSubLabel(seriesName: String): String? =
        prefs.getString("${seriesName}_sub_label", null)

    fun setPreferredSubLabel(seriesName: String, label: String?) =
        prefs.edit().putString("${seriesName}_sub_label", label).apply()

    fun isSubsEnabled(seriesName: String): Boolean =
        prefs.getBoolean("${seriesName}_subs_enabled", false)

    fun setSubsEnabled(seriesName: String, enabled: Boolean) =
        prefs.edit().putBoolean("${seriesName}_subs_enabled", enabled).apply()

    fun getAutoSkip(): Set<String> =
        prefs.getStringSet("autoskip_keys", emptySet()) ?: emptySet()

    fun setAutoSkip(keys: Set<String>) =
        prefs.edit().putStringSet("autoskip_keys", keys).apply()
}
