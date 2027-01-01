package com.sonora.hifi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object SonoraColors {
    // Symphonia — Soft Matte Atelier (100% solid opaque canvas & matte pastel planes)
    val Obsidian = Color(0xFFF7F3EC)          // Canvas Linen
    val SurfaceDark = Color(0xFFFDFBF7)       // Card Soft Cream
    val SurfaceElevated = Color(0xFFF2ECE2)   // Warm muted card / dialog surface
    val Hairline = Color(0xFFEAE2D5)          // Warm Sand Line border
    val HairlineSoft = Color(0xFFEAE2D5)      // Subtle rim border
    val Alabaster = Color(0xFF232026)         // Deep Ink primary text
    val StoneMuted = Color(0xFF7B7480)        // Muted Taupe secondary text
    val StoneDim = Color(0xFFABA4AE)          // Dim inactive text / icons
    val SignalCoral = Color(0xFFB86B5E)       // Terracotta Clay primary accent
    val HiResGold = Color(0xFFB86B5E)         // Clay accent for badges/active highlights
    val HardwareLive = Color(0xFF5E916D)      // Sage live status dot
    val AppleSilver = Color(0xFF21394D)       // Sky ink for hardware icon
    val CarBlue = Color(0xFF21394D)
    val DangerRed = Color(0xFFB85450)

    // Soft Matte Atelier dedicated pastel tokens
    val Linen = Color(0xFFF7F3EC)
    val CardCream = Color(0xFFFDFBF7)
    val LineWarm = Color(0xFFEAE2D5)
    val TrackBox = Color(0xFFF4EFE6)
    val DeepInk = Color(0xFF232026)
    val VelvetInk = Color(0xFF2C2633)
    val Clay = Color(0xFFB86B5E)

    val SageBg = Color(0xFFDDE8DF)
    val SageInk = Color(0xFF2A4B34)
    val SageDot = Color(0xFF5E916D)

    val LavenderBg = Color(0xFFE7E0F0)
    val LavenderInk = Color(0xFF34274A)
    val LavenderWash = Color(0xFFEEE8F4)

    val PeachBg = Color(0xFFF3E2D6)
    val PeachInk = Color(0xFF543220)

    val ButterBg = Color(0xFFF4EDD6)
    val ButterInk = Color(0xFF4A3D1C)

    val SkyBg = Color(0xFFDDE7F0)
    val SkyInk = Color(0xFF21394D)

    val RoseBg = Color(0xFFF1DFE4)
    val RoseInk = Color(0xFF4E2733)
}

private val SymphoniaAtelierColorScheme = lightColorScheme(
    primary = SonoraColors.VelvetInk,
    onPrimary = SonoraColors.CardCream,
    secondary = SonoraColors.Clay,
    onSecondary = SonoraColors.CardCream,
    background = SonoraColors.Linen,
    onBackground = SonoraColors.DeepInk,
    surface = SonoraColors.CardCream,
    onSurface = SonoraColors.DeepInk,
    surfaceVariant = SonoraColors.SurfaceElevated,
    onSurfaceVariant = SonoraColors.StoneMuted,
    outline = SonoraColors.LineWarm,
    error = SonoraColors.DangerRed
)

private val SonoraTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 33.sp,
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
        colorScheme = SymphoniaAtelierColorScheme,
        typography = SonoraTypography,
        content = content
    )
}
