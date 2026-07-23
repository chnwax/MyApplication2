package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ScrimDirection { BottomToTop, TopToBottom, Center }

@Composable
fun BoxScope.GradientScrim(
    direction: ScrimDirection = ScrimDirection.BottomToTop,
    startAlpha: Float = 0f,
    endAlpha: Float = 0.95f,
    color: Color = Color.Black
) {
    val colors = when (direction) {
        ScrimDirection.BottomToTop -> listOf(color.copy(alpha = startAlpha), color.copy(alpha = endAlpha))
        ScrimDirection.TopToBottom -> listOf(color.copy(alpha = endAlpha), color.copy(alpha = startAlpha))
        ScrimDirection.Center      -> listOf(color.copy(alpha = endAlpha), color.copy(alpha = startAlpha), color.copy(alpha = endAlpha))
    }
    Box(modifier = Modifier.matchParentSize().background(Brush.verticalGradient(colors)))
}
