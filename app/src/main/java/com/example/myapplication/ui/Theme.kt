package com.example.myapplication.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.myapplication.R

// ── Theme identifier ──────────────────────────────────────────────────────────

enum class AppTheme(val label: String) {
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
    val isDark: Boolean
)

// ── Theme definitions ─────────────────────────────────────────────────────────

// "Galeria" — 1:1 z wersją PC (base.css tokens): near-black + tuszowa czerwień, Outfit
private val galeriaColors = AppColors(
    background  = Color(0xFF101012),
    surface     = Color(0xFF17171B),
    surface2    = Color(0xFF1E1E24),
    border      = Color(0x12FFFFFF),
    textPrimary = Color(0xFFF1EEE8),
    textMuted   = Color(0xFF9B978F),
    accent      = Color(0xFFE8452E),
    accentDim   = Color(0xFFB3301F),
    accentSoft  = Color(0x24E8452E),
    onAccent    = Color(0xFFFFFFFF),
    error       = Color(0xFFFF5C42),
    goodGreen   = Color(0xFF4ADE80),
    isDark      = true
)

// "Cinematic Dark Pro" — deep neutral black base, red accent (remake-preview.html)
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
    AppTheme.GALERIA   -> galeriaColors
    AppTheme.CINEMATIC -> cinematicColors
    AppTheme.NAVY   -> navyColors
    AppTheme.AMOLED -> amoledColors
    AppTheme.DARK   -> darkColors
    AppTheme.LIGHT  -> lightColors
    AppTheme.RED    -> redColors
    AppTheme.PURPLE -> purpleColors
}

// ── CompositionLocal ──────────────────────────────────────────────────────────

val LocalAppColors = staticCompositionLocalOf { galeriaColors }

// ── Drop-in @Composable accessors ─────────────────────────────────────────────

val ColorBackground:  Color @Composable get() = LocalAppColors.current.background
val ColorSurface:     Color @Composable get() = LocalAppColors.current.surface
val ColorSurface2:    Color @Composable get() = LocalAppColors.current.surface2
val ColorBorder:      Color @Composable get() = LocalAppColors.current.border
val ColorTextPrimary: Color @Composable get() = LocalAppColors.current.textPrimary
val ColorTextMuted:   Color @Composable get() = LocalAppColors.current.textMuted
val ColorAccent:      Color @Composable get() = LocalAppColors.current.accent
val ColorAccentDim:   Color @Composable get() = LocalAppColors.current.accentDim
val ColorAccentSoft:  Color @Composable get() = LocalAppColors.current.accentSoft
val ColorOnAccent:    Color @Composable get() = LocalAppColors.current.onAccent
val ColorError:       Color @Composable get() = LocalAppColors.current.error
val ColorGoodGreen:   Color @Composable get() = LocalAppColors.current.goodGreen

// ── Design-system brushes & elevations (derive from active accent) ─────────────

/** Vivid brand gradient — accent → hot tint. Primary CTAs, wordmark, accent bars. */
val BrandGradient: Brush @Composable get() {
    val a = LocalAppColors.current.accent
    return Brush.horizontalGradient(listOf(a, lerp(a, Color(0xFFFF5C42), 0.5f)))
}

/** Vertical variant for tall pills / bars. */
val BrandGradientV: Brush @Composable get() {
    val a = LocalAppColors.current.accent
    return Brush.verticalGradient(listOf(lerp(a, Color(0xFFFF5C42), 0.5f), a))
}

/** Same-hue accent gradient (jaśniejszy → ciemniejszy). Widoczny w każdym motywie. */
val AccentSheenV: Brush @Composable get() {
    val a = LocalAppColors.current.accent
    return Brush.verticalGradient(listOf(lerp(a, Color.White, 0.14f), lerp(a, Color.Black, 0.26f)))
}

/** Poziomy wariant do cienkich kresek pod nagłówkami. */
val AccentSheenH: Brush @Composable get() {
    val a = LocalAppColors.current.accent
    return Brush.horizontalGradient(listOf(lerp(a, Color.White, 0.14f), lerp(a, Color.Black, 0.26f)))
}

/** Soft top-down brand glow behind hero / headers. */
val BrandGlow: Brush @Composable get() {
    val a = LocalAppColors.current.accent
    return Brush.verticalGradient(listOf(a.copy(alpha = 0.18f), Color.Transparent))
}

/** Translucent glass fill for floating chrome (nav bar, top bar). */
val ColorGlass: Color @Composable get() =
    LocalAppColors.current.surface.copy(alpha = 0.72f)

// ── Czcionki 1:1 z wersją PC (variable TTF, oś wagi) ────────────────────────────
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun vFont(resId: Int, weight: Int, style: FontStyle = FontStyle.Normal) = Font(
    resId,
    weight            = FontWeight(weight),
    style             = style,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

/** Outfit — UI/nagłówki (base.css: font-family 'Outfit'). */
val Outfit = FontFamily(
    vFont(R.font.outfit_variable, 300), vFont(R.font.outfit_variable, 400),
    vFont(R.font.outfit_variable, 500), vFont(R.font.outfit_variable, 600),
    vFont(R.font.outfit_variable, 700), vFont(R.font.outfit_variable, 800),
    vFont(R.font.outfit_variable, 900)
)

/** Cormorant Garamond — serifowe tytuły + wielki numer (layout.css .hero-title / #hero-ep-num). */
val CormorantSerif = FontFamily(
    vFont(R.font.cormorant_variable, 500),
    vFont(R.font.cormorant_variable, 600),
    vFont(R.font.cormorant_variable, 700),
    vFont(R.font.cormorant_italic_variable, 500, FontStyle.Italic),
    vFont(R.font.cormorant_italic_variable, 600, FontStyle.Italic),
    vFont(R.font.cormorant_italic_variable, 700, FontStyle.Italic)
)

/** JetBrains Mono — techniczne liczby (numery/czas odcinków). */
val MonoNumber = FontFamily(
    vFont(R.font.jetbrains_mono, 400),
    vFont(R.font.jetbrains_mono, 500),
    vFont(R.font.jetbrains_mono, 700)
)

/** Display family — Outfit (nagłówki sekcji, wordmark). */
val SerifDisplay = Outfit

/** Gold used for MAL star ratings across the app. */
val ColorStarGold = Color(0xFFFFC53D)

/** Hairline stroke for glass surfaces & dividers. */
val ColorHairline: Color @Composable get() =
    if (LocalAppColors.current.isDark) Color.White.copy(alpha = 0.08f)
    else Color.Black.copy(alpha = 0.07f)

// ── Typography ────────────────────────────────────────────────────────────────

private val AnimeTypography = Typography(
    displayMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Black,     fontSize = 34.sp, letterSpacing = (-1.0).sp, lineHeight = 38.sp),
    displaySmall  = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Black,     fontSize = 28.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, letterSpacing = (-0.4).sp),
    titleLarge    = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Bold,      fontSize = 22.sp, letterSpacing = (-0.3).sp),
    titleMedium   = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold,  fontSize = 17.sp, letterSpacing = (-0.1).sp),
    titleSmall    = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold,  fontSize = 15.sp, letterSpacing = 0.sp),
    bodyLarge     = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal,    fontSize = 16.sp, letterSpacing = 0.1.sp),
    bodyMedium    = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal,    fontSize = 14.sp, letterSpacing = 0.1.sp),
    bodySmall     = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal,    fontSize = 13.sp),
    labelLarge    = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold,  fontSize = 14.sp, letterSpacing = 0.1.sp),
    labelMedium   = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium,    fontSize = 12.sp, letterSpacing = 0.4.sp),
    labelSmall    = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium,    fontSize = 11.sp, letterSpacing = 0.5.sp),
)

// ── Theme composable ──────────────────────────────────────────────────────────

@Composable
fun AnimeTheme(theme: AppTheme = AppTheme.GALERIA, content: @Composable () -> Unit) {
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
        MaterialTheme(colorScheme = colorScheme, typography = AnimeTypography, content = content)
    }
}
