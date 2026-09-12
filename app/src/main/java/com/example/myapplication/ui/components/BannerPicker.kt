package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.myapplication.BannerOption
import com.example.myapplication.ui.Art
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.ColorTextMuted
import com.example.myapplication.ui.EmptyState
import com.example.myapplication.ui.InkWash
import com.example.myapplication.ui.K
import com.example.myapplication.ui.KSheet
import com.example.myapplication.ui.T
import com.example.myapplication.ui.kClickableScale

/**
 * Wybór grafiki serii — arkusz od dołu (kciuk sięga listy bez wyciągania ręki).
 * Kadry są pełnej szerokości i mają twarde krawędzie; źródło opisane monospace'em
 * wpisanym w dolny róg grafiki. Dla hero po wyborze aplikacja przechodzi w tryb
 * ustawiania kadru wprost na ekranie głównym.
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
    KSheet(onDismiss = onDismiss, label = "Grafika · $animeName") {
        when {
            loading -> Box(
                modifier         = Modifier.fillMaxWidth().height(160.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = ColorAccent, strokeWidth = 1.5.dp,
                    modifier = Modifier.height(22.dp).aspectRatio(1f)
                )
            }

            options.isEmpty() -> EmptyState(
                label = "Brak grafik",
                hint  = "Żadne ze źródeł nie zwróciło obrazu dla tej serii."
            )

            else -> LazyColumn(
                modifier            = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                contentPadding      = PaddingValues(horizontal = K.gutter, vertical = K.s2),
                verticalArrangement = Arrangement.spacedBy(K.s3)
            ) {
                items(options, key = { it.url }) { opt ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2.4f)
                            .kClickableScale { onPick(opt.url, 0.5f) }
                    ) {
                        Art(
                            path               = opt.url,
                            contentDescription = opt.source,
                            modifier           = Modifier.fillMaxSize()
                        )
                        InkWash(height = 46.dp, strength = 0.85f, color = androidx.compose.ui.graphics.Color.Black)
                        Text(
                            text     = opt.source.uppercase(),
                            style    = T.label,
                            color    = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(K.s3)
                        )
                    }
                }
                item(key = "hint") {
                    Column {
                        Spacer(Modifier.height(K.s3))
                        Text(
                            text  = if (adjustable) "PO WYBORZE MOŻNA PRZECIĄGNĄĆ KADR NA EKRANIE GŁÓWNYM"
                                    else "PRZYTRZYMAJ KAFEL, ABY ZMIENIĆ GRAFIKĘ PONOWNIE",
                            style = T.meta,
                            color = ColorTextMuted
                        )
                        Spacer(Modifier.height(K.s8))
                    }
                }
            }
        }
    }
}
