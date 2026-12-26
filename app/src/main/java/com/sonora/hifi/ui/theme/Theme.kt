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
    // Sonora v2 — Monochrome Architectural Dark
    val Obsidian = Color(0xFF070709)          // Pure Carbon OLED background
    val SurfaceDark = Color(0xFF111114)       // Smoked Graphite surface
    val SurfaceElevated = Color(0xFF19191E)   // Elevated pill / tile
    val Hairline = Color(0x14FFFFFF)          // Whisper-thin 8% rim
    val HairlineSoft = Color(0x10FFFFFF)      // Subtle 6.5% rim
    val Alabaster = Color(0xFFF4F3EF)         // Platinum Bone White primary text
    val StoneMuted = Color(0xFF8E8E96)        // Brushed Zinc secondary text
    val StoneDim = Color(0xFF54545C)          // Dim inactive text / icons
    val SignalCoral = Color(0xFFF4F3EF)       // Monochrome Platinum primary accent
    val HiResGold = Color(0xFFCBB384)         // Understated Champagne Brass micro-accent
    val HardwareLive = Color(0xFFCBB384)      // Subtle Brass telemetry dot
    val AppleSilver = Color(0xFFE4E4E7)       // Brushed Silver
    val CarBlue = Color(0xFFE4E4E7)           // Crisp monochrome hardware highlight
    val DangerRed = Color(0xFFD66A6A)
}

private val SonoraMonochromeColorScheme = darkColorScheme(
    primary = SonoraColors.Alabaster,
    onPrimary = SonoraColors.Obsidian,
    secondary = SonoraColors.HiResGold,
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

private val SonoraTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.7).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.35).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp
    )
)

@Composable
fun SonoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SonoraMonochromeColorScheme,
        typography = SonoraTypography,
        content = content
    )
}
