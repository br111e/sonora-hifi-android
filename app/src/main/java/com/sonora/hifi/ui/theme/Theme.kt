package com.sonora.hifi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object SonoraColors {
    val Obsidian = Color(0xFF0A0A0C)
    val SurfaceDark = Color(0xFF131317)
    val SurfaceElevated = Color(0xFF1A1A20)
    val Hairline = Color(0xFF272730)
    val Alabaster = Color(0xFFF3F2EE)
    val StoneMuted = Color(0xFF8E8E98)
    val StoneDim = Color(0xFF5A5A64)
    val SignalCoral = Color(0xFFE85D2A)
    val HiResGold = Color(0xFFF59E0B)
    val HardwareLive = Color(0xFF22C55E)
    val AppleSilver = Color(0xFFD4D4D8)
    val CarBlue = Color(0xFF38BDF8)
    val DangerRed = Color(0xFFEF4444)
}

private val StudioDarkColorScheme = darkColorScheme(
    primary = SonoraColors.SignalCoral,
    onPrimary = Color(0xFF0A0A0C),
    secondary = SonoraColors.Alabaster,
    onSecondary = SonoraColors.Obsidian,
    background = SonoraColors.Obsidian,
    onBackground = SonoraColors.Alabaster,
    surface = SonoraColors.SurfaceDark,
    onSurface = SonoraColors.Alabaster,
    surfaceVariant = SonoraColors.SurfaceElevated,
    onSurfaceVariant = SonoraColors.StoneMuted,
    outline = SonoraColors.Hairline,
    error = SonoraColors.DangerRed
)

private val StudioTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

@Composable
fun SonoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        content = content
    )
}
