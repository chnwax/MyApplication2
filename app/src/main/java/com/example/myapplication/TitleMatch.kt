package com.example.myapplication

import java.text.Normalizer

/**
 * Title comparison shared by MAL auto-linking and the library search.
 * Folder names on the server are loose ("marriagetoxin", "Shingeki_no_Kyojin",
 * "[Group] Frieren (2023)"), so titles are compared by letters and digits only.
 */
object TitleMatch {

    private val MARKS    = Regex("\\p{Mn}+")
    // Każdy nawias zamykający escape'owany: ICU (regex Androida) odrzuca gołe
    // "]" i "}", które java.util.regex na JVM — i w testach — przepuszcza.
    private val BRACKETS = Regex("\\[[^\\]]*\\]|\\([^)]*\\)|\\{[^}]*\\}")
    private val SPACERS  = Regex("[._]+")
    private val SPACES   = Regex("\\s+")

    /** Lowercase, no diacritics, letters and digits only: "Shingeki no Kyojin!" → "shingekinokyojin". */
    fun key(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase()
            .replace('ł', 'l')
            .filter { it.isLetterOrDigit() }

    /** Folder name → search query: drops [tags] / (years), dots and underscores. */
    fun cleanSeriesName(name: String): String {
        val cleaned = name
            .replace(BRACKETS, " ")
            .replace(SPACERS, " ")
            .replace(SPACES, " ")
            .trim()
        return cleaned.ifBlank { name.trim() }
    }

    /** 0..1 — 1 for the same title written differently, bigram overlap otherwise. */
    fun similarity(a: String, b: String): Double {
        val x = key(a)
        val y = key(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        if (x.length < 2 || y.length < 2) return 0.0
        val bx = x.windowed(2).groupingBy { it }.eachCount()
        val by = y.windowed(2).groupingBy { it }.eachCount()
        val common = bx.entries.sumOf { (gram, n) -> minOf(n, by[gram] ?: 0) }
        return 2.0 * common / ((x.length - 1) + (y.length - 1))
    }

    /** Best similarity of [name] against any of [titles]. */
    fun bestSimilarity(name: String, titles: List<String>): Double =
        titles.maxOfOrNull { similarity(name, it) } ?: 0.0
}
