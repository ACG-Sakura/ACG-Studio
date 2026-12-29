package com.acgstudio.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val ACGLightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = SurfaceWhite,
    primaryContainer = BrandBlueContainer,
    onPrimaryContainer = BrandBlueDark,
    secondary = ColorTokens.Secondary,
    onSecondary = SurfaceWhite,
    background = Canvas,
    onBackground = TextPrimary,
    surface = SurfaceWhite,
    onSurface = TextPrimary,
    surfaceVariant = ColorTokens.SurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSoft,
    error = ColorTokens.Error
)

private object ColorTokens {
    val Secondary = androidx.compose.ui.graphics.Color(0xFF527C88)
    val SurfaceVariant = androidx.compose.ui.graphics.Color(0xFFF0F3F8)
    val Error = androidx.compose.ui.graphics.Color(0xFFBA1A1A)
}

@Composable
fun ACGStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ACGLightColors,
        content = content
    )
}
