@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.example.myapplication.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

// ═════════════════════════════════════════════════════════════════════════════
//  KADR — prymitywy interfejsu
//
//  Zasady:
//   • Struktura z włosków i światła, nie z kart. Prawie nic nie ma własnego tła.
//   • Geometria ostra. Promień > 2 dp tylko dla arkuszy.
//   • MONO niesie technikę (numery, czasy, etykiety), Outfit niesie treść.
//   • Każdy cel dotykowy ≥ 48 dp; sprzężenie zwrotne dotyku ≤ 100 ms.
// ═════════════════════════════════════════════════════════════════════════════

// ── Dotyk: klik z natychmiastowym przyciemnieniem (bez ripple) ────────────────

/**
 * Klik w stylu KADR — bez ripple, z natychmiastowym rozjaśnieniem podłoża.
 * Ripple Material rozmywa ostrą geometrię; tu reakcja jest twarda i błyskawiczna.
 */
@Composable
fun Modifier.kClickable(
    enabled: Boolean = true,
    pressAlpha: Float = 0.07f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val src     = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val tint    = if (pressed && enabled)
        LocalAppColors.current.textPrimary.copy(alpha = pressAlpha) else Color.Transparent
    return this
        .drawBehind { drawRect(tint) }
        .combinedClickable(
            interactionSource = src,
            indication        = null,
            enabled           = enabled,
            onLongClick       = onLongClick,
            onClick           = onClick
        )
}

/** Wariant dla elementów na grafice — reaguje przygaszeniem zamiast rozjaśnienia. */
@Composable
fun Modifier.kClickableScale(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val src     = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue   = if (pressed && enabled) 0.975f else 1f,
        animationSpec = tween(K.TAP, easing = K.EaseOut),
        label         = "pressScale"
    )
    return this
        .scale(s)
        .combinedClickable(
            interactionSource = src,
            indication        = null,
            enabled           = enabled,
            onLongClick       = onLongClick,
            onClick           = onClick
        )
}

// ── Haptyka ───────────────────────────────────────────────────────────────────

/**
 * Bardzo oszczędna haptyka. Tylko: zmiana odcinka/sezonu, przełącznik, akcja
 * kontekstowa. Zwykłe kliknięcia NIE wibrują.
 */
class Haptics(private val view: View) {
    /** Ledwo wyczuwalny stuk — przełączenie sezonu, filtra, zakładki. */
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    /** Potwierdzenie — zmiana odcinka, zapis, włączenie trybu. */
    fun confirm() = view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    /** Długie przytrzymanie — otwarcie menu kontekstowego. */
    fun long() = view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

// ── Wcięcia systemowe ─────────────────────────────────────────────────────────

/** Wysokość paska nawigacji aplikacji + pasek systemowy — dolne wcięcie list. */
@Composable
fun navBarInset(): Dp {
    val density = LocalDensity.current
    val sys = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    return K.navBar + 1.dp + sys
}

/** Wysokość paska stanu (notch / wyspa) — górne wcięcie treści pełnoekranowej. */
@Composable
fun statusBarInset(): Dp {
    val density = LocalDensity.current
    return with(density) { WindowInsets.statusBars.getTop(density).toDp() }
}

/** Wcięcie dolnego paska systemowego (gest / przyciski). */
@Composable
fun systemNavInset(): Dp {
    val density = LocalDensity.current
    return with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
}

// ── Włosek ────────────────────────────────────────────────────────────────────

/** Poziomy separator — jedyna linia w systemie. */
@Composable
fun Hairline(
    modifier: Modifier = Modifier,
    color: Color = ColorHairline
) = Box(modifier.fillMaxWidth().height(1.dp).background(color))

/** Pionowy włosek — rozdziela kolumny w pasku sterowania. */
@Composable
fun HairlineV(
    modifier: Modifier = Modifier,
    color: Color = ColorHairline
) = Box(modifier.width(1.dp).fillMaxHeight().background(color))

// ── Etykieta sekcji ───────────────────────────────────────────────────────────

/**
 * Sygnatura systemu: numer indeksu + wersalikowa etykieta MONO + włosek ciągnący
 * się do prawej krawędzi + opcjonalna wartość na końcu.
 *
 *     01 — KONTYNUUJ ────────────────────────────── 4
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    index: String? = null,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Row(
        modifier          = modifier.fillMaxWidth().heightIn(min = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (index != null) {
            Text(index, style = T.label, color = ColorAccent)
            Spacer(Modifier.width(K.s2))
        }
        Text(
            text     = text.uppercase(),
            style    = T.label,
            color    = ColorTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = K.s3)
                .height(1.dp)
                .background(ColorHairline)
        )
        if (trailing != null) {
            if (onTrailingClick != null) {
                Text(
                    text     = trailing.uppercase(),
                    style    = T.label,
                    color    = ColorAccent,
                    modifier = Modifier
                        .kClickable(onClick = onTrailingClick)
                        .padding(horizontal = K.s2, vertical = K.s3)
                )
            } else {
                Text(trailing.uppercase(), style = T.label, color = ColorTextMuted)
            }
        }
    }
}

// ── Przyciski ─────────────────────────────────────────────────────────────────

/**
 * Główna akcja — prostokąt na całą szerokość kolumny, etykieta MONO wersalikami.
 * Bez zaokrągleń, bez gradientu, bez cienia.
 */
@Composable
fun KButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = true,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    trailing: String? = null,
    onClick: () -> Unit
) {
    val bg      = if (filled) ColorAccent else Color.Transparent
    val fg      = if (filled) ColorOnAccent else ColorTextPrimary
    val alpha   = if (enabled) 1f else 0.38f
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(K.rImage))
            .background(bg.copy(alpha = bg.alpha * alpha))
            .then(
                if (filled) Modifier
                else Modifier.border(1.dp, ColorHairlineStrong, RoundedCornerShape(K.rImage))
            )
            .kClickable(enabled = enabled, pressAlpha = if (filled) 0.12f else 0.07f, onClick = onClick)
            .padding(horizontal = K.s5),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg.copy(alpha = alpha), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(K.s3))
        }
        Text(label.uppercase(), style = T.button, color = fg.copy(alpha = alpha), maxLines = 1)
        if (trailing != null) {
            Spacer(Modifier.width(K.s2))
            Text(trailing, style = T.num, color = fg.copy(alpha = alpha * 0.7f), maxLines = 1)
        }
    }
}

/** Kwadratowy przycisk ikonowy — 48 dp celu dotykowego, ikona 20 dp. */
@Composable
fun KIconButton(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = ColorTextPrimary,
    size: Dp = K.touch,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(K.rImage))
            .kClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Żeton filtra / sezonu — prostokąt, MONO, stan zaznaczenia przez wypełnienie. */
@Composable
fun KChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    count: Int? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(K.rImage))
            .background(if (selected) ColorAccent else Color.Transparent)
            .then(
                if (selected) Modifier
                else Modifier.border(1.dp, ColorHairlineStrong, RoundedCornerShape(K.rImage))
            )
            .kClickable(onClick = onClick)
            .padding(horizontal = K.s3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text     = label.uppercase(),
            style    = T.meta,
            color    = if (selected) ColorOnAccent else ColorTextMuted,
            maxLines = 1
        )
        if (count != null) {
            Spacer(Modifier.width(K.s2))
            Text(
                text  = count.toString(),
                style = T.meta,
                color = if (selected) ColorOnAccent.copy(alpha = 0.6f) else ColorTextMuted.copy(alpha = 0.6f)
            )
        }
    }
}

// ── Pasek postępu ─────────────────────────────────────────────────────────────

/**
 * Szyna postępu — włosek na dolnej krawędzi kadru albo pod wierszem listy.
 * Zawsze prostokątna: to pomiar, nie ozdoba.
 */
@Composable
fun ProgressRail(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 2.dp,
    color: Color = ColorAccent,
    trackColor: Color = ColorHairline
) {
    val p = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(height)
            .background(trackColor)
    ) {
        Box(
            Modifier
                .fillMaxWidth(p)
                .fillMaxHeight()
                .background(color)
        )
    }
}

// ── Grafika ───────────────────────────────────────────────────────────────────

/** Zamienia ścieżkę lokalną / URL na model Coila (stabilny między rekompozycjami). */
@Composable
fun rememberArtModel(path: String?): Any? = remember(path) {
    when {
        path.isNullOrBlank()        -> null
        path.startsWith("http")     -> path
        path.startsWith("file://")  -> path
        else                        -> File(path)
    }
}

/**
 * Kadr — grafika z twardą krawędzią i włoskiem obramowania. Bez cienia,
 * bez zaokrągleń poza 2 dp „cięcia kliszy".
 */
@Composable
fun Art(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    dimmed: Boolean = false,
    radius: Dp = K.rImage,
    border: Boolean = true
) {
    val model = rememberArtModel(path)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(ColorSurface)
            .then(if (border) Modifier.border(1.dp, ColorHairline, RoundedCornerShape(radius)) else Modifier)
    ) {
        if (model != null) {
            AsyncImage(
                model              = model,
                contentDescription = contentDescription,
                contentScale       = contentScale,
                alignment          = alignment,
                modifier           = Modifier.fillMaxSize()
            )
            if (dimmed) Box(Modifier.fillMaxSize().background(ColorBackground.copy(alpha = 0.55f)))
        } else {
            // Statyczne pole — świadomie BEZ animacji. Animowany połysk w każdym
            // kaflu siatki oznaczałby dziesiątki niezależnych animacji na klatkę.
            Box(Modifier.fillMaxSize().background(ColorSurface2.copy(alpha = 0.6f)))
        }
    }
}

/**
 * Wypłukanie tuszem — dolne przejście grafiki w tło. Zastępuje „scrim" z kart:
 * obraz nie kończy się krawędzią, tylko wsiąka w papier.
 */
@Composable
fun BoxScope.InkWash(
    height: Dp,
    alignment: Alignment = Alignment.BottomCenter,
    color: Color = ColorBackground,
    strength: Float = 1f
) {
    val top = if (alignment == Alignment.TopCenter) color.copy(alpha = 0.85f * strength) else Color.Transparent
    val bot = if (alignment == Alignment.TopCenter) Color.Transparent else color.copy(alpha = strength)
    Box(
        Modifier
            .align(alignment)
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    0.0f  to top,
                    0.45f to if (alignment == Alignment.TopCenter) Color.Transparent
                             else color.copy(alpha = 0.55f * strength),
                    1.0f  to bot
                )
            )
    )
}

/** Zastępnik ładowania — powolny, ledwo widoczny przesuw światła. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, radius: Dp = K.rImage) {
    val base  = ColorSurface
    val sheen = ColorSurface2
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val x by t.animateFloat(
        initialValue  = 0f,
        targetValue   = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label         = "sheen"
    )
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .drawWithCache {
                val w = size.width
                val brush = Brush.linearGradient(
                    colors = listOf(base, sheen, base),
                    start  = Offset(w * (x * 2f - 1f), 0f),
                    end    = Offset(w * (x * 2f - 0.4f), 0f)
                )
                onDrawBehind { drawRect(brush) }
            }
    )
}

// ── Stany puste ───────────────────────────────────────────────────────────────

@Composable
fun EmptyState(
    label: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier            = modifier.fillMaxWidth().padding(horizontal = K.gutter, vertical = K.s12),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(K.s3)
    ) {
        Box(Modifier.width(28.dp).height(1.dp).background(ColorAccent))
        Spacer(Modifier.height(K.s1))
        Text(label.uppercase(), style = T.label, color = ColorTextPrimary)
        if (hint != null) {
            Text(
                text  = hint,
                style = T.body.copy(fontSize = 14.sp),
                color = ColorTextMuted
            )
        }
        if (action != null) { Spacer(Modifier.height(K.s3)); action() }
    }
}

// ── Arkusz dolny ──────────────────────────────────────────────────────────────

/**
 * Arkusz KADR — wjeżdża od dołu, ma płaską górną krawędź z włoskiem i wąskim
 * uchwytem-kreską. Tło przyciemnia treść pod spodem (blur jest zbyt kosztowny
 * na dużych powierzchniach i psuje płynność przewijania).
 */
@Composable
fun KSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    content: @Composable () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor   = ColorSurface,
        contentColor     = ColorTextPrimary,
        scrimColor       = Color.Black.copy(alpha = 0.62f),
        shape            = RoundedCornerShape(topStart = K.rSheet, topEnd = K.rSheet),
        tonalElevation   = 0.dp,
        dragHandle       = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(K.s3))
                Box(Modifier.width(32.dp).height(2.dp).background(ColorHairlineStrong))
                Spacer(Modifier.height(K.s3))
                if (label != null) {
                    SectionLabel(label, modifier = Modifier.padding(horizontal = K.gutter))
                    Spacer(Modifier.height(K.s3))
                }
            }
        },
        modifier = modifier
    ) {
        content()
    }
}

// ── Poświata ──────────────────────────────────────────────────────────────────

/**
 * Poświata — grafika bieżącej serii rozmyta do samej barwy, leżąca pod całym
 * ekranem. Z kadru zostaje tylko kolor, który rozlewa się pod listę i nagłówki,
 * więc każda seria ma własną temperaturę ekranu, a treść dalej leży na sadzy.
 *
 * Obraz idzie w miniaturze (64 px): rozmycie i tak zjada szczegóły, a mała
 * bitmapa nic nie kosztuje. Warstwa jest statyczna — przewijana treść nad nią
 * nie zmusza jej do ponownego rysowania.
 */
@Composable
fun AmbientGlow(
    path: String?,
    modifier: Modifier = Modifier,
    strength: Float = 0.5f
) {
    val model   = rememberArtModel(path)
    val context = LocalContext.current
    val request = remember(model) {
        model?.let { ImageRequest.Builder(context).data(it).size(64).crossfade(700).build() }
    }
    Box(modifier.fillMaxSize().background(ColorBackground)) {
        if (request != null) {
            AsyncImage(
                model              = request,
                contentDescription = null,
                contentScale       = ContentScale.Crop,
                modifier           = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha  = strength
                        scaleX = 1.25f
                        scaleY = 1.25f
                    }
                    .blur(56.dp, BlurredEdgeTreatment.Unbounded)
            )
        }
        // Barwa najmocniejsza u góry, w dół wraca papier — długie listy czyta
        // się na sadzy, nie na kolorowej plamie.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to ColorBackground.copy(alpha = 0.10f),
                        0.45f to ColorBackground.copy(alpha = 0.62f),
                        1.00f to ColorBackground.copy(alpha = 0.94f)
                    )
                )
        )
    }
}

/**
 * Obraz gaśnie ku dołowi do pełnej przezroczystości (zamiast przechodzić
 * w kolor tła). Dzięki temu pod spodem może leżeć poświata i między kadrem
 * a listą nie powstaje pas innej barwy.
 */
fun Modifier.fadeOutBottom(from: Float = 0.5f): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush     = Brush.verticalGradient(from to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Cień pod tytuł leżący na kadrze, który gaśnie (`fadeOutBottom`). Najciemniej
 * jest tam, gdzie obraz jeszcze widać, a przy samej dolnej krawędzi schodzi do
 * zera — inaczej kończyłby się ostrą kreską w miejscu, gdzie zaczyna się
 * poświata, i kadr odcinałby się od reszty ekranu.
 */
@Composable
fun BoxScope.TextScrim(height: Dp, color: Color = ColorBackground, strength: Float = 0.55f) {
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.55f to color.copy(alpha = strength),
                    0.80f to color.copy(alpha = strength * 0.6f),
                    1.00f to Color.Transparent
                )
            )
    )
}

/** Cień liter — tytuł zostaje czytelny na jasnej klatce bez ciemnego pasa pod spodem. */
val TitleShadow = androidx.compose.ui.graphics.Shadow(
    color      = Color.Black.copy(alpha = 0.6f),
    offset     = Offset(0f, 2f),
    blurRadius = 18f
)

// ── Tytuł dopasowany do slotu ─────────────────────────────────────────────────

/**
 * Tekst, który zmniejsza krój, dopóki nie zmieści się w `maxLines`. Slot ma
 * stałą wysokość niezależnie od tytułu — „Naruto" i czterdziestoznakowa nazwa
 * zajmują to samo miejsce, długa po prostu jest drobniejsza. Do czasu, aż
 * rozmiar się ustali, tekst nie jest rysowany, więc nie widać przeskoku.
 */
@Composable
fun AutoFitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 3,
    minScale: Float = 0.6f
) {
    var scale by remember(text, style) { mutableStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    Text(
        text         = text,
        style        = style.copy(
            fontSize   = style.fontSize * scale,
            lineHeight = style.lineHeight * scale
        ),
        color        = color,
        maxLines     = maxLines,
        overflow     = TextOverflow.Ellipsis,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && scale > minScale) scale = (scale - 0.08f).coerceAtLeast(minScale)
            else ready = true
        },
        modifier     = modifier.drawWithContent { if (ready) drawContent() }
    )
}
