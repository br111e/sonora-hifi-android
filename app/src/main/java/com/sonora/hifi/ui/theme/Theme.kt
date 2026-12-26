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
    val Obsidian = Color(0xFF121212)       // Spotify true deep matte charcoal
    val SurfaceDark = Color(0xFF181818)    // Elevated surface
    val SurfaceElevated = Color(0xFF282828)// Interactive tile / pill surface
    val Hairline = Color(0xFF2E2E32)
    val Alabaster = Color(0xFFFFFFFF)
    val StoneMuted = Color(0xFFB3B3B3)
    val StoneDim = Color(0xFF727272)
    val SignalCoral = Color(0xFF1ED760)    // Spotify vibrant emerald primary accent
    val HiResGold = Color(0xFFF5B841)
    val HardwareLive = Color(0xFF1ED760)
    val AppleSilver = Color(0xFFE4E4E7)
    val CarBlue = Color(0xFF38BDF8)
    val DangerRed = Color(0xFFEF4444)
}

private val SpotifyDarkColorScheme = darkColorScheme(
    primary = SonoraColors.SignalCoral,
    onPrimary = Color(0xFF000000),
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

private val SpotifyTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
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
        letterSpacing = 0.2.sp
    )
)

@Composable
fun SonoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpotifyDarkColorScheme,
        typography = SpotifyTypography,
        content = content
    )
}
