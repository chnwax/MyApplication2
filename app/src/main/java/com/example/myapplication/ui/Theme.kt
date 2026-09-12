package com.example.myapplication.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.R

// ═════════════════════════════════════════════════════════════════════════════
//  KADR — system projektowy
//
//  Język wizualny: prywatne archiwum filmowe w formie redakcyjnej.
//  Zamiast kart na kartach — treść leży na "papierze", a strukturę budują
//  włoski (hairline), światło i typografia. Geometria ostra (promień 0–2 dp),
//  wielkie cienkie tytuły, monospace jako głos techniczny (numery, czasy,
//  etykiety sekcji). Ciepła sadza + kostny tekst + zimny akcent.
// ═════════════════════════════════════════════════════════════════════════════

// ── Theme identifier ──────────────────────────────────────────────────────────

enum class AppTheme(val label: String) {
    KADR("Kadr"),
    GALERIA("Galeria"),
    CINEMATIC("Cinematic"),
    NAVY("Navy"),
    AMOLED("AMOLED"),
    DARK("Dark"),
    LIGHT("Light"),
    RED("Red"),
    PURPLE("Purple")
}

// ── Color data class ──────────────────────────────────────────────────────────

data class AppColors(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val border: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDim: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val error: Color,
    val goodGreen: Color,
    val isDark: Boolean,
    /** Warstwa nad `surface` — arkusze, wiersze aktywne, pola edycji. */
    val elevated: Color = surface2,
    /** Kolor treści już obejrzanej (wygaszony, ale wciąż czytelny). */
    val watched: Color = textMuted
)

// ── Theme definitions ─────────────────────────────────────────────────────────

// "KADR" — ciepła sadza + kostny tekst + zimny lodowy akcent (domyślny).
// Akcent jest dokładnie po przeciwnej stronie koła barw niż stara czerwień.
private val kadrColors = AppColors(
    background  = Color(0xFF0B0B0C),
    surface     = Color(0xFF131315),
    surface2    = Color(0xFF1A1A1D),
    border      = Color(0xFF232327),
    textPrimary = Color(0xFFF2EFE9),
    textMuted   = Color(0xFF8B8781),
    accent      = Color(0xFF5FDDC4),
    accentDim   = Color(0xFF2C8476),
    accentSoft  = Color(0xFF0E2320),
    onAccent    = Color(0xFF04211C),
    error       = Color(0xFFFF6B57),
    goodGreen   = Color(0xFF7BD88F),
    isDark      = true,
    elevated    = Color(0xFF212125),
    watched     = Color(0xFF6C6862)
)

// "Galeria" — near-black + tuszowa czerwień (poprzednia tożsamość, zachowana)
private val galeriaColors = AppColors(
    background  = Color(0xFF101012),
    surface     = Color(0xFF17171B),
    surface2    = Color(0xFF1E1E24),
    border      = Color(0xFF26262C),
    textPrimary = Color(0xFFF1EEE8),
    textMuted   = Color(0xFF9B978F),
    accent      = Color(0xFFE8452E),
    accentDim   = Color(0xFFB3301F),
    accentSoft  = Color(0xFF2A1210),
    onAccent    = Color(0xFFFFFFFF),
    error       = Color(0xFFFF5C42),
    goodGreen   = Color(0xFF4ADE80),
    isDark      = true
)

private val cinematicColors = AppColors(
    background  = Color(0xFF08090B),
    surface     = Color(0xFF121316),
    surface2    = Color(0xFF191B20),
    border      = Color(0xFF23252B),
    textPrimary = Color(0xFFF4F6FB),
    textMuted   = Color(0xFFB3B8C2),
    accent      = Color(0xFFFF2E4D),
    accentDim   = Color(0xFFB31C36),
    accentSoft  = Color(0xFF2A0D14),
    onAccent    = Color(0xFFFFFFFF),
    error       = Color(0xFFFF5F78),
    goodGreen   = Color(0xFF3DDC84),
    isDark      = true
)

private val navyColors = AppColors(
    background  = Color(0xFF070C17),
    surface     = Color(0xFF0D1525),
    surface2    = Color(0xFF142035),
    border      = Color(0xFF1D2D45),
    textPrimary = Color(0xFFEEF3FF),
    textMuted   = Color(0xFF627A9E),
    accent      = Color(0xFF38BDF8),
    accentDim   = Color(0xFF0B5A8C),
    accentSoft  = Color(0xFF081C30),
    onAccent    = Color(0xFF000E1C),
    error       = Color(0xFFFF5E72),
    goodGreen   = Color(0xFF34D399),
    isDark      = true
)

private val amoledColors = AppColors(
    background  = Color(0xFF000000),
    surface     = Color(0xFF0A0A0A),
    surface2    = Color(0xFF141414),
    border      = Color(0xFF1F1F1F),
    textPrimary = Color(0xFFFFFFFF),
    textMuted   = Color(0xFF8A8A8E),
    accent      = Color(0xFFF5F5F7),
    accentDim   = Color(0xFF2C2C2E),
    accentSoft  = Color(0xFF1C1C1E),
    onAccent    = Color(0xFF000000),
    error       = Color(0xFFE50914),
    goodGreen   = Color(0xFF30D158),
    isDark      = true
)

private val darkColors = AppColors(
    background  = Color(0xFF0F0F0F),
    surface     = Color(0xFF181818),
    surface2    = Color(0xFF202020),
    border      = Color(0xFF2C2C2C),
    textPrimary = Color(0xFFF0F0F0),
    textMuted   = Color(0xFF727272),
    accent      = Color(0xFFD4D4D4),
    accentDim   = Color(0xFF484848),
    accentSoft  = Color(0xFF222222),
    onAccent    = Color(0xFF0A0A0A),
    error       = Color(0xFFFF5252),
    goodGreen   = Color(0xFF69F0AE),
    isDark      = true
)

private val lightColors = AppColors(
    background  = Color(0xFFF0F5FB),
    surface     = Color(0xFFFFFFFF),
    surface2    = Color(0xFFE6EEF8),
    border      = Color(0xFFB8CCE4),
    textPrimary = Color(0xFF080F1E),
    textMuted   = Color(0xFF4E6888),
    accent      = Color(0xFF1565C0),
    accentDim   = Color(0xFF0D47A1),
    accentSoft  = Color(0xFFBBDEFB),
    onAccent    = Color(0xFFFFFFFF),
    error       = Color(0xFFC62828),
    goodGreen   = Color(0xFF2E7D32),
    isDark      = false
)

private val redColors = AppColors(
    background  = Color(0xFF09070A),
    surface     = Color(0xFF16080C),
    surface2    = Color(0xFF1E1010),
    border      = Color(0xFF2C1414),
    textPrimary = Color(0xFFF5EAEA),
    textMuted   = Color(0xFF8A6060),
    accent      = Color(0xFFFF2D44),
    accentDim   = Color(0xFF8B0000),
    accentSoft  = Color(0xFF280606),
    onAccent    = Color(0xFFFFFFFF),
    error       = Color(0xFFFF8A80),
    goodGreen   = Color(0xFF4CAF50),
    isDark      = true
)

private val purpleColors = AppColors(
    background  = Color(0xFF08071A),
    surface     = Color(0xFF110E2A),
    surface2    = Color(0xFF1A1638),
    border      = Color(0xFF2A2450),
    textPrimary = Color(0xFFECE8FF),
    textMuted   = Color(0xFF7A6FAE),
    accent      = Color(0xFFB57BEE),
    accentDim   = Color(0xFF5C189A),
    accentSoft  = Color(0xFF180B38),
    onAccent    = Color(0xFF0C0520),
    error       = Color(0xFFFF6B7A),
    goodGreen   = Color(0xFFA5D6A7),
    isDark      = true
)

fun AppTheme.colors(): AppColors = when (this) {
    AppTheme.KADR      -> kadrColors
    AppTheme.GALERIA   -> galeriaColors
    AppTheme.CINEMATIC -> cinematicColors
    AppTheme.NAVY      -> navyColors
    AppTheme.AMOLED    -> amoledColors
    AppTheme.DARK      -> darkColors
    AppTheme.LIGHT     -> lightColors
    AppTheme.RED       -> redColors
    AppTheme.PURPLE    -> purpleColors
}

// ── CompositionLocal ──────────────────────────────────────────────────────────

val LocalAppColors = staticCompositionLocalOf { kadrColors }

// ── Drop-in @Composable accessors ─────────────────────────────────────────────

val ColorBackground:  Color @Composable get() = LocalAppColors.current.background
val ColorSurface:     Color @Composable get() = LocalAppColors.current.surface
val ColorSurface2:    Color @Composable get() = LocalAppColors.current.surface2
val ColorElevated:    Color @Composable get() = LocalAppColors.current.elevated
val ColorBorder:      Color @Composable get() = LocalAppColors.current.border
val ColorTextPrimary: Color @Composable get() = LocalAppColors.current.textPrimary
val ColorTextMuted:   Color @Composable get() = LocalAppColors.current.textMuted
val ColorAccent:      Color @Composable get() = LocalAppColors.current.accent
val ColorAccentDim:   Color @Composable get() = LocalAppColors.current.accentDim
val ColorAccentSoft:  Color @Composable get() = LocalAppColors.current.accentSoft
val ColorOnAccent:    Color @Composable get() = LocalAppColors.current.onAccent
val ColorError:       Color @Composable get() = LocalAppColors.current.error
val ColorGoodGreen:   Color @Composable get() = LocalAppColors.current.goodGreen
val ColorWatched:     Color @Composable get() = LocalAppColors.current.watched

/** Złoto ocen MAL — jedyny „ciepły" kolor w poza-błędowej części systemu. */
val ColorStarGold = Color(0xFFF2C14E)

/** Włosek — jedyny separator w systemie. Nigdy grubszy niż 1 dp. */
val ColorHairline: Color @Composable get() =
    if (LocalAppColors.current.isDark) Color.White.copy(alpha = 0.09f)
    else Color.Black.copy(alpha = 0.10f)

/** Mocniejszy włosek — krawędź paska nawigacji / dolnego paska akcji. */
val ColorHairlineStrong: Color @Composable get() =
    if (LocalAppColors.current.isDark) Color.White.copy(alpha = 0.16f)
    else Color.Black.copy(alpha = 0.18f)

// ── Tokeny wymiarów i ruchu ───────────────────────────────────────────────────

/** Skala odstępów (bazowa 4 dp) + promienie + czasy animacji. */
object K {
    // odstępy
    val s1  = 4.dp
    val s2  = 8.dp
    val s3  = 12.dp
    val s4  = 16.dp
    val s5  = 20.dp
    val s6  = 24.dp
    val s8  = 32.dp
    val s10 = 40.dp
    val s12 = 48.dp

    /** Margines boczny treści — jeden na całą aplikację. */
    val gutter = 20.dp

    /** Odstęp między sekcjami ekranu. */
    val section = 36.dp

    // promienie — geometria jest ostra; zaokrąglenie to wyjątek, nie reguła
    val rSharp = 0.dp
    val rImage = 2.dp
    val rSheet = 4.dp

    // wysokości
    val row      = 64.dp     // wiersz listy (odcinek, pozycja biblioteki)
    val rowDense = 56.dp
    val touch    = 48.dp     // minimalny cel dotykowy (Material)
    val navBar   = 58.dp
    val actionBar = 64.dp    // dolny pasek akcji (strefa kciuka)

    // ruch
    const val ENTER = 180
    const val EXIT  = 120
    const val TAP   = 90

    /** Wejście — szybkie wyhamowanie. */
    val EaseOut: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    /** Wyjście — krótsze niż wejście (~65%). */
    val EaseIn:  Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
}

// ── Kroje ─────────────────────────────────────────────────────────────────────

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun vFont(resId: Int, weight: Int, style: FontStyle = FontStyle.Normal) = Font(
    resId,
    weight            = FontWeight(weight),
    style             = style,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

/**
 * Outfit — głos „ludzki": tytuły (lekkie, wielkie) i tekst ciągły.
 * W KADR używany celowo w niskich wagach — odwrotnie niż w poprzednim designie.
 */
val Outfit = FontFamily(
    vFont(R.font.outfit_variable, 200), vFont(R.font.outfit_variable, 300),
    vFont(R.font.outfit_variable, 400), vFont(R.font.outfit_variable, 500),
    vFont(R.font.outfit_variable, 600), vFont(R.font.outfit_variable, 700)
)

/**
 * JetBrains Mono — głos „techniczny": etykiety sekcji, numery odcinków,
 * czasy, metadane, nawigacja. To on niesie tożsamość interfejsu.
 */
val Mono = FontFamily(
    vFont(R.font.jetbrains_mono, 400),
    vFont(R.font.jetbrains_mono, 500),
    vFont(R.font.jetbrains_mono, 700)
)

/** Alias zgodności — liczby zawsze monospace (tabelaryczne, bez skakania). */
val MonoNumber = Mono

// ── Role typograficzne ────────────────────────────────────────────────────────

object T {
    /** Tytuł ekranu / serii — wielki, cienki, ciasny. Łamie się do 2–3 linii. */
    val display = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight(300),
        fontSize = 38.sp, lineHeight = 40.sp, letterSpacing = (-1.6).sp
    )
    /** Mniejszy wariant display — nagłówki kart, tytuły w wierszach hero. */
    val displaySmall = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight(300),
        fontSize = 26.sp, lineHeight = 29.sp, letterSpacing = (-1.0).sp
    )
    /** Tytuł pozycji listy. */
    val title = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight(500),
        fontSize = 17.sp, lineHeight = 21.sp, letterSpacing = (-0.3).sp
    )
    /** Tytuł drugorzędny (odcinek na liście). */
    val titleSmall = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight(500),
        fontSize = 15.sp, lineHeight = 19.sp, letterSpacing = (-0.2).sp
    )
    /** Tekst ciągły (opis). */
    val body = TextStyle(
        fontFamily = Outfit, fontWeight = FontWeight(400),
        fontSize = 15.sp, lineHeight = 23.sp, letterSpacing = 0.sp
    )
    /** Etykieta sekcji — MONO, wersaliki, szeroki trakt. Sygnatura systemu. */
    val label = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight(500),
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.6.sp
    )
    /** Metadane w wierszu (czas, stan, sezon). */
    val meta = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight(400),
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.6.sp
    )
    /** Liczby — numer odcinka, timecode. Tabelaryczne z natury kroju. */
    val num = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight(500),
        fontSize = 13.sp, lineHeight = 15.sp, letterSpacing = 0.sp
    )
    /** Wielki numer — indeks odcinka w hero / w playerze. */
    val numBig = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight(700),
        fontSize = 22.sp, lineHeight = 24.sp, letterSpacing = (-0.5).sp
    )
    /** Etykieta przycisku — MONO, wersaliki. */
    val button = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight(700),
        fontSize = 13.sp, lineHeight = 15.sp, letterSpacing = 1.4.sp
    )
    /** Etykieta nawigacji. */
    val nav = TextStyle(
        fontFamily = Mono, fontWeight = FontWeight(500),
        fontSize = 9.sp, lineHeight = 11.sp, letterSpacing = 1.4.sp
    )
}

// ── Typography (dla komponentów Material 3, które nie znają ról KADR) ─────────

private val KadrTypography = Typography(
    displayMedium = T.display,
    displaySmall  = T.displaySmall,
    headlineSmall = T.displaySmall,
    titleLarge    = T.title,
    titleMedium   = T.title,
    titleSmall    = T.titleSmall,
    bodyLarge     = T.body,
    bodyMedium    = T.body.copy(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall     = T.body.copy(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge    = T.button,
    labelMedium   = T.label,
    labelSmall    = T.meta,
)

// ── Theme composable ──────────────────────────────────────────────────────────

@Composable
fun AnimeTheme(theme: AppTheme = AppTheme.KADR, content: @Composable () -> Unit) {
    val c = theme.colors()
    val colorScheme = if (c.isDark) {
        darkColorScheme(
            primary            = c.accent,      onPrimary           = c.onAccent,
            primaryContainer   = c.accentDim,   onPrimaryContainer  = c.textPrimary,
            secondary          = c.textMuted,   onSecondary         = c.background,
            background         = c.background,  onBackground        = c.textPrimary,
            surface            = c.surface,     onSurface           = c.textPrimary,
            surfaceVariant     = c.surface2,    onSurfaceVariant    = c.textMuted,
            outline            = c.border,      outlineVariant      = c.border,
            error              = c.error,       onError             = c.background,
        )
    } else {
        lightColorScheme(
            primary            = c.accent,      onPrimary           = c.onAccent,
            primaryContainer   = c.accentSoft,  onPrimaryContainer  = c.accentDim,
            secondary          = c.textMuted,   onSecondary         = c.background,
            background         = c.background,  onBackground        = c.textPrimary,
            surface            = c.surface,     onSurface           = c.textPrimary,
            surfaceVariant     = c.surface2,    onSurfaceVariant    = c.textMuted,
            outline            = c.border,      outlineVariant      = c.border,
            error              = c.error,       onError             = c.onAccent,
        )
    }
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(colorScheme = colorScheme, typography = KadrTypography, content = content)
    }
}
