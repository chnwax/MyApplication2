package com.example.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.myapplication.ui.ColorAccent
import com.example.myapplication.ui.ColorBorder
import com.example.myapplication.ui.ColorOnAccent
import com.example.myapplication.ui.ColorSurface2
import com.example.myapplication.ui.ColorTextPrimary

@Composable
fun ChipFilter(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) ColorAccent else ColorSurface2)
            .border(1.dp, if (selected) ColorAccent else ColorBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text  = label,
            color = if (selected) ColorOnAccent else ColorTextPrimary,
            style = MaterialTheme.typography.labelLarge
        )
    }
}
