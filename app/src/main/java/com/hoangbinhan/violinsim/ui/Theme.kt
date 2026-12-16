package com.hoangbinhan.violinsim.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val bg = Color(0xFF14111C)
    val panel = Color(0xFF221D2E)
    val pull = Color(0xFFFF8A3D)   // kéo
    val push = Color(0xFF3DC8FF)   // đẩy
    val perfect = Color(0xFF5BE37D)
    val good = Color(0xFFFFD447)
    val miss = Color(0xFFFF4D5E)
    val text = Color(0xFFF4F0FA)
    val dim = Color(0xFFA79FB8)
}

@Composable
fun ViolinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.pull,
            secondary = Palette.push,
            background = Palette.bg,
            surface = Palette.panel,
            onBackground = Palette.text,
            onSurface = Palette.text,
        ),
        content = content,
    )
}
