package com.ahmad.esp32alarm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

@Composable
fun MithaqLiquidGlassTheme(content: @Composable () -> Unit) {
    val lightColorScheme = lightColorScheme(
        primary = MithaqTokens.PrimaryBlue,
        secondary = MithaqTokens.AmbientIndigo,
        tertiary = MithaqTokens.AmbientPurple,
        background = MithaqTokens.BaseBackground,
        surface = MithaqTokens.GlassSurfaceHigh,
        onPrimary = MithaqTokens.White,
        onBackground = MithaqTokens.PrimaryText,
        onSurface = MithaqTokens.PrimaryText,
        error = MithaqTokens.Error
    )

    MaterialTheme(
        colorScheme = lightColorScheme,
        content = content
    )
}
