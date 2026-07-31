package com.example.footworkai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val FootworkColors = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = CardWhite,
    secondary = SuccessGreen,
    onSecondary = CardWhite,
    background = AppBackground,
    onBackground = Ink,
    surface = CardWhite,
    onSurface = Ink,
    surfaceVariant = SoftBlue,
    onSurfaceVariant = InkMuted,
    outline = OutlineBlue
)

@Composable
fun FootworkAiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FootworkColors, typography = Typography, content = content)
}
