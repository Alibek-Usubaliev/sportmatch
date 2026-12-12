package com.sportmatch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object SportMatchColors {
    val Emerald = Color(0xFF10B981)
    val EmeraldDark = Color(0xFF059669)
    val Ink = Color(0xFF0F172A)
    val Card = Color(0xFFFFFFFF)
    val Background = Color(0xFFF1F5F9)
    val Muted = Color(0xFF475569)
    val Input = Color(0xFFEDEAF2)
}

private val LightColorScheme = lightColorScheme(
    primary = SportMatchColors.Emerald,
    primaryContainer = SportMatchColors.Emerald,
    onPrimaryContainer = SportMatchColors.Ink,
    secondary = SportMatchColors.EmeraldDark,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    background = SportMatchColors.Background,
    surface = SportMatchColors.Card,
    surfaceVariant = SportMatchColors.Input,
    surfaceTint = Color.Transparent,
    surfaceContainerHighest = SportMatchColors.Card,
    onPrimary = Color.White,
    onBackground = SportMatchColors.Ink,
    onSurface = SportMatchColors.Ink,
    onSurfaceVariant = Color(0xFF334155),
    outline = Color(0xFF94A3B8),
    error = Color(0xFFEF4444)
)

@Composable
fun SportMatchTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography(),
        shapes = Shapes,
        content = content
    )
}

@Composable
private fun Typography() = androidx.compose.material3.Typography(
    displayLarge = TextStyle(
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold
    ),
    displayMedium = TextStyle(
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold
    ),
    headlineLarge = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
)

private val Shapes = androidx.compose.material3.Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
)