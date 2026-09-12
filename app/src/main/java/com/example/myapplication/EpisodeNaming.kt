package com.example.myapplication

// ═════════════════════════════════════════════════════════════════════════════
//  Nazwy odcinków
//
//  Serwer oddaje surowe nazwy plików. Przegląd całej biblioteki (428 plików,
//  25 serii) pokazał sześć powtarzalnych kombinacji:
//
//   1. "S01E02-Curiosity, Shushu, Undress [31356291].mkv"      tag + tytuł + CRC
//   2. "Chained.Soldier.S02E01.1080p.ADN.WEB-DL...mkv"          kropki + ogon wydania
//   3. "Classroom.of.the.Elite.S04E02.Contract.and.Payment.1080p…"  jw. + tytuł
//   4. "[DB]Made in Abyss_-_01_(Dual Audio_10bit_BD1080p_x265).mkv" grupa + podkreślenia
//   5. "002_[Sokudo] Pluto - 02 [1080p AV1][dual audio].mkv"    numer porządkowy z przodu
//   6. "Princess Mononoke (1997) [1080p x265 …].mkv"            film, bez numeru
//
//  Reguła nadrzędna: **tekst PRZED numerem odcinka to nazwa serii (do kosza),
//  tekst PO numerze to tytuł odcinka (zostaje)**. Bez niej nazwa serii powtarza
//  się w każdym wierszu listy — a wiersz i tak ma własną kolumnę z numerem.
//
//  Jedna implementacja dla listy odcinków, playera i ekranu pobranych.
//  Zmiany pilnuje EpisodeNamingTest — przypadki wzięte wprost z serwera.
// ═════════════════════════════════════════════════════════════════════════════

/** Znaczniki wydania: kodek, dźwięk, źródło, język, wersja. */
private val TECH_TOKENS = setOf(
    "4k", "uhd", "fhd", "hd", "sd", "8bit", "10bit", "hi10", "hi10p",
    "x264", "x265", "h264", "h265", "h", "avc", "hevc", "av1", "xvid",
    "aac", "ac3", "eac3", "ddp", "dts", "truehd", "flac", "opus", "mp3", "vorbis",
    "web", "webrip", "webdl", "web-dl", "bluray", "blu-ray", "bd", "bdrip", "bdremux", "brrip",
    "hdtv", "dvdrip", "dvd", "remux", "repack", "proper", "raw", "batch", "final",
    "multi", "multi-subs", "multisubs", "msubs", "subs", "softsubs", "hardsub",
    "dual", "dual-audio", "dualaudio", "audio",
    "eng", "jpn", "jap", "pol", "pldub", "plsub", "napisy", "lektor", "dubbing", "sub", "dub",
    "hdr", "hdr10", "hdr10p", "sdr", "uncensored", "censored", "extended", "unrated",
    "amzn", "adn", "nf", "cr", "funi", "crunchyroll", "netflix", "disney", "hulu",
    "v0", "v1", "v2", "v3"
)

/** Pierwszy znacznik jakości otwiera ogon wydania — wszystko dalej to śmieci. */
private val QUALITY_TAIL = Regex("""(?i)(?<![a-z0-9])(?:bd|web|hd)?\d{3,4}p(?![a-z0-9])""")

/** "S02E01", "S01.E01", "s1e1" — najpewniejszy znacznik numeru odcinka. */
private val SEASON_EPISODE = Regex("""(?i)\bs\d{1,3}[\s._-]?e(\d{1,4})\b""")

/** "Made in Abyss - 01", "Pluto- 03", "Gurren Lagann_-_01" (podkreślenia → spacje). */
private val DASH_EPISODE = Regex("""[-–][\s._]*(\d{1,3})(?![\da-zA-Z])""")

/** "Death Parade 01" — numer na samym końcu, bez myślnika. */
private val TRAILING_EPISODE = Regex("""(?:^|\s)(\d{1,3})\s*$""")

/** Numer porządkowy dopisany przed nazwą: "002_[Sokudo] Pluto - 02". */
private val LEADING_ORDINAL = Regex("""^\d{1,4}\s+""")

private val YEAR = Regex("""^(?:19|20)\d{2}$""")

private const val TRIM_CHARS = " -–—|·.:~_"

/**
 * Czytelna nazwa odcinka.
 *
 * @param path   ścieżka względna z serwera („Sezon 1/plik.mkv") albo sama nazwa
 * @param series nazwa serii — jej powtórzenie w nazwie pliku jest usuwane
 * @param index  globalny numer odcinka (0-based), gdy w pliku numeru nie ma
 */
fun prettyEpisodeName(path: String, series: String? = null, index: Int? = null): String {
    val file = path.substringAfterLast('/').substringAfterLast('\\')
    var text = file.substringBeforeLast('.')

    // Nawiasy kwadratowe to zawsze konwencja wydawnicza ([SubsPlease], [A1B2C3D4],
    // [1080p]) — lecą w całości. Okrągłe bywają treścią ("(Part One)"), więc
    // znikają tylko wtedy, gdy w środku są same znaczniki, rocznik albo suma CRC.
    text = text.replace(Regex("""\[[^\]]*\]"""), " ")
    text = text.replace(Regex("""\{[^}]*\}"""), " ")
    text = Regex("""\(([^)]*)\)""").replace(text) { m ->
        if (isReleaseNoise(m.groupValues[1])) " " else " ${m.groupValues[1]} "
    }
    // Osierocone nawiasy — w bibliotece są nazwy typu "…10bit]Dual-Audio][Multi-Subs]".
    text = text.replace(Regex("""[\[\](){}]"""), " ")
    text = text.replace('_', ' ')
    // Kropki są separatorem tylko w nazwach bez spacji ("Attack.on.Titan.S04E28").
    if (!text.contains(' ')) text = text.replace('.', ' ')
    text = text.replace(Regex("""\s+"""), " ").trim()

    // Ogon wydania: od pierwszego "1080p" / "BD1080p" w prawo nie ma już treści.
    QUALITY_TAIL.find(text)?.let { text = text.substring(0, it.range.first) }
    text = text.trim(*TRIM_CHARS.toCharArray())

    // Numer porządkowy dopisany z przodu przez narzędzie do sortowania.
    text = text.replace(LEADING_ORDINAL, "")

    // Numer odcinka + podział na „przed" (seria) i „po" (tytuł).
    var epNumber: Int? = null
    var title = ""
    val match = SEASON_EPISODE.find(text)
        ?: DASH_EPISODE.find(text)
        ?: TRAILING_EPISODE.find(text)
    if (match != null) {
        epNumber = match.groupValues[1].toIntOrNull()
        title    = text.substring(match.range.last + 1)
    } else {
        // Brak numeru (film / specjal) — zdejmij tylko powtórzoną nazwę serii.
        title = stripSeriesPrefix(text, series)
    }

    title = cleanTokens(title)

    return when {
        title.isNotBlank() && !title.all { it.isDigit() } -> title
        epNumber != null -> "Odcinek $epNumber"
        else -> {
            // Film albo specjal bez numeru — lepiej pokazać całą (oczyszczoną)
            // nazwę niż zmyślać „Odcinek 1".
            val whole = cleanTokens(text)
            when {
                whole.isNotBlank() -> whole
                index != null      -> "Odcinek ${index + 1}"
                else               -> file.substringBeforeLast('.')
            }
        }
    }
}

/**
 * Zdejmuje znaczniki techniczne i samotne roczniki. Myślnik w środku tytułu
 * („Heaven's Feel I - Presage Flower") jest treścią i zostaje; ten sam myślnik
 * na początku lub końcu to osierocony separator po wyciętym numerze i leci.
 */
private fun cleanTokens(text: String): String {
    val kept = mutableListOf<String>()
    for (raw in text.split(' ')) {
        if (raw.isBlank()) continue
        val trimmed = raw.trim(*TRIM_CHARS.toCharArray())
        val key     = trimmed.lowercase().trim(',')
        when {
            trimmed.isEmpty()     -> kept.add("-")   // token był samym separatorem
            key in TECH_TOKENS    -> Unit
            YEAR.matches(trimmed) -> Unit
            else                  -> kept.add(trimmed)
        }
    }
    while (kept.isNotEmpty() && kept.first() == "-") kept.removeAt(0)
    while (kept.isNotEmpty() && kept.last() == "-")  kept.removeAt(kept.lastIndex)
    return kept.joinToString(" ")
}

/**
 * Czy zawartość nawiasu to sam znacznik wydania? Rocznik, suma CRC, kodek,
 * rozdzielczość → tak. Cokolwiek innego (np. „Part One") to treść tytułu.
 */
private fun isReleaseNoise(content: String): Boolean {
    val tokens = content.split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return true
    return tokens.all { token ->
        val t = token.lowercase()
        t in TECH_TOKENS ||
            YEAR.matches(token) ||
            t.all { it.isDigit() } ||
            QUALITY_TAIL.matches(token) ||
            (token.length == 8 && token.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' })
    }
}

/** Zdejmuje z początku nazwy pliku tokeny powtarzające nazwę serii. */
private fun stripSeriesPrefix(text: String, series: String?): String {
    val seriesTokens = series
        ?.lowercase()
        ?.split(Regex("""[^\p{L}\p{N}]+"""))
        ?.filter { it.isNotBlank() }
        .orEmpty()
    if (seriesTokens.isEmpty()) return text

    val tokens = text.split(' ').filter { it.isNotBlank() }.toMutableList()
    var si = 0
    while (tokens.isNotEmpty() && si < seriesTokens.size) {
        val head = tokens.first().lowercase().trim(*TRIM_CHARS.toCharArray())
        if (head == seriesTokens[si]) { tokens.removeAt(0); si++ } else break
    }
    return tokens.joinToString(" ")
}
