package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.myapplication.BannerOption
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.ColorSurface
import com.example.myapplication.ui.ColorSurface2
import com.example.myapplication.ui.ColorTextMuted
import com.example.myapplication.ui.ColorTextPrimary
import com.example.myapplication.ui.SerifDisplay

/**
 * Picker bannerów w stylu PC: grid grafik ze wszystkich źródeł, tap = wybór.
 * Dla hero (adjustable=true) po wyborze pojawia się krok dopasowania: podgląd
 * w proporcji hero, przeciąganie lewo/prawo ustawia widoczny wycinek grafiki.
 */
@Composable
fun BannerPickerDialog(
    animeName:  String,
    options:    List<BannerOption>,
    loading:    Boolean,
    adjustable: Boolean = false,
    onPick:     (String, Float) -> Unit,
    onDismiss:  () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(20.dp))
                .background(ColorSurface2)
                .padding(18.dp)
        ) {
            Text(
                text       = "Wybierz banner",
                color      = ColorTextPrimary,
                fontFamily = SerifDisplay,
                fontWeight = FontWeight.Medium,
                fontSize   = 22.sp
            )
            Text(
                text     = animeName,
                color    = ColorTextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
            )

            when {
                loading -> Box(
                    modifier         = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ColorAccent)
                }
                options.isEmpty() -> Box(
                    modifier         = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Brak dostępnych bannerów.", color = ColorTextMuted, fontSize = 14.sp)
                }
                else -> LazyColumn(
                    modifier            = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(options, key = { it.url }) { opt ->
                        // Hero (adjustable) dopasowuje kadr na żywo na realnym banerze
                        // po zamknięciu dialogu; tu tylko wybór grafiki.
                        BannerOptionCard(opt) { onPick(opt.url, 0.5f) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerOptionCard(opt: BannerOption, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(2.4f)
            .clip(RoundedCornerShape(14.dp))
            .background(ColorSurface)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model              = opt.url,
            contentDescription = opt.source,
            contentScale       = ContentScale.Crop,
            modifier           = Modifier.fillMaxWidth().fillMaxHeight()
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.6f)
                    )
                )
        )
        Text(
            text       = opt.source,
            color      = Color.White,
            fontSize   = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier   = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        )
    }
}
