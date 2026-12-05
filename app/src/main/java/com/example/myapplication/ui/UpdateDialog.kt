package com.example.myapplication.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.myapplication.update.AppUpdater
import com.example.myapplication.update.UpdateUi

/**
 * „Dostępna aktualizacja” jako arkusz KADR: etykieta MONO z włoskiem, cienki tytuł Outfit,
 * lista zmian z myślnikami akcentu, prostokątne przyciski na całą szerokość i szyna postępu.
 * Zamknięcie arkusza w trakcie pobierania nie przerywa go — instalator otworzy się sam.
 */
@Composable
fun UpdateDialog() {
    val u = UpdateUi.available ?: return
    if (!UpdateUi.showDialog) return
    val ctx = LocalContext.current
    // Zgoda na instalację mogła się zmienić w ustawieniach systemu — sprawdzamy przy każdym powrocie.
    var canInstall by remember { mutableStateOf(AppUpdater.canInstall(ctx)) }
    LifecycleResumeEffect(Unit) {
        canInstall = AppUpdater.canInstall(ctx)
        onPauseOrDispose { }
    }
    val progress = UpdateUi.progress
    val apk = UpdateUi.apk
    val error = UpdateUi.error
    val needsPermission = apk != null && !canInstall

    KSheet(onDismiss = { UpdateUi.showDialog = false }) {
        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(horizontal = K.gutter)
                .padding(bottom = K.s8)
        ) {
            SectionLabel("Aktualizacja", trailing = u.sizeLabel.ifEmpty { null })
            Spacer(Modifier.height(K.s5))
            Text(u.title, style = T.display, color = ColorTextPrimary)
            Spacer(Modifier.height(K.s2))
            Text("masz ${AppUpdater.installedVersionName(ctx)}".uppercase(), style = T.label, color = ColorTextMuted)

            val notes = u.noteLines
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(K.s6))
                Hairline()
                Column(
                    Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = K.s4)
                ) {
                    notes.forEach { line ->
                        Row(Modifier.padding(vertical = K.s1)) {
                            Text("—", style = T.body, color = ColorAccent)
                            Spacer(Modifier.width(K.s3))
                            Text(line, style = T.body, color = ColorTextPrimary)
                        }
                    }
                }
                Hairline()
            }

            if (error != null) {
                Spacer(Modifier.height(K.s4))
                Text(error, style = T.meta, color = ColorError)
            }
            if (needsPermission) {
                Spacer(Modifier.height(K.s4))
                Text(
                    "Android potrzebuje jednorazowej zgody na instalowanie aktualizacji z tej aplikacji. Włącz ją i wróć tutaj.",
                    style = T.body, color = ColorTextMuted
                )
            }

            Spacer(Modifier.height(K.s6))
            if (progress != null) {
                val known = progress >= 0f
                val shown by animateFloatAsState(if (known) progress else 0f, tween(K.ENTER), label = "dl")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("POBIERANIE", style = T.label, color = ColorTextPrimary, modifier = Modifier.weight(1f))
                    if (known) Text("${(progress * 100).toInt()}%", style = T.num, color = ColorAccent)
                }
                Spacer(Modifier.height(K.s3))
                ProgressRail(if (known) shown else 0.3f, Modifier.fillMaxWidth(), height = 2.dp)
                Spacer(Modifier.height(K.s4))
            } else {
                when {
                    apk == null -> KButton(
                        label = if (error != null) "Spróbuj ponownie" else "Pobierz",
                        icon = if (error != null) Icons.Default.Refresh else Icons.Default.Download,
                        trailing = u.sizeLabel.ifEmpty { null },
                        modifier = Modifier.fillMaxWidth()
                    ) { UpdateUi.download(ctx) }
                    needsPermission -> KButton(
                        label = "Otwórz ustawienia", icon = Icons.Default.Settings,
                        modifier = Modifier.fillMaxWidth()
                    ) { AppUpdater.openInstallPermission(ctx) }
                    else -> KButton(
                        label = "Zainstaluj", icon = Icons.Default.SystemUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) { AppUpdater.install(ctx, apk) }
                }
                Spacer(Modifier.height(K.s3))
                KButton(label = "Później", filled = false, modifier = Modifier.fillMaxWidth()) {
                    UpdateUi.showDialog = false
                }
            }
        }
    }
}
