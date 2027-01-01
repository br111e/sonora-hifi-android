package com.sonora.hifi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class SymphoniaPalette(
    val isDark: Boolean,
    val linen: Color,
    val cardCream: Color,
    val surfaceElevated: Color,
    val trackBox: Color,
    val lineWarm: Color,
    val lineStrong: Color,
    val deepInk: Color,
    val stoneMuted: Color,
    val stoneDim: Color,
    val velvetInk: Color,
    val clay: Color,
    val sageBg: Color,
    val sageInk: Color,
    val sageDot: Color,
    val lavenderBg: Color,
    val lavenderInk: Color,
    val lavenderWash: Color,
    val peachBg: Color,
    val peachInk: Color,
    val butterBg: Color,
    val butterInk: Color,
    val skyBg: Color,
    val skyInk: Color,
    val roseBg: Color,
    val roseInk: Color,
    val dangerRed: Color,
    val decorativeCircle: Color,
    val waveInactive: Color
)

private val LightAtelierPalette = SymphoniaPalette(
    isDark = false,
    linen = Color(0xFFF7F3EC),
    cardCream = Color(0xFFFDFBF7),
    surfaceElevated = Color(0xFFF2ECE2),
    trackBox = Color(0xFFF4EFE6),
    lineWarm = Color(0xFFEAE2D5),
    lineStrong = Color(0xFFD5CAB8),
    deepInk = Color(0xFF232026),
    stoneMuted = Color(0xFF7B7480),
    stoneDim = Color(0xFFABA4AE),
    velvetInk = Color(0xFF2C2633),
    clay = Color(0xFFB86B5E),
    sageBg = Color(0xFFDDE8DF),
    sageInk = Color(0xFF2A4B34),
    sageDot = Color(0xFF5E916D),
    lavenderBg = Color(0xFFE7E0F0),
    lavenderInk = Color(0xFF34274A),
    lavenderWash = Color(0xFFEEE8F4),
    peachBg = Color(0xFFF3E2D6),
    peachInk = Color(0xFF543220),
    butterBg = Color(0xFFF4EDD6),
    butterInk = Color(0xFF4A3D1C),
    skyBg = Color(0xFFDDE7F0),
    skyInk = Color(0xFF21394D),
    roseBg = Color(0xFFF1DFE4),
    roseInk = Color(0xFF4E2733),
    dangerRed = Color(0xFFB85450),
    decorativeCircle = Color.White.copy(alpha = 0.44f),
    waveInactive = Color(0xFFDFD6C8)
)

// Warm plum-charcoal Dark Atelier palette — muted jewel surfaces, high-contrast soft ivory ink.
private val DarkAtelierPalette = SymphoniaPalette(
    isDark = true,
    linen = Color(0xFF151318),
    cardCream = Color(0xFF1F1C24),
    surfaceElevated = Color(0xFF292530),
    trackBox = Color(0xFF18151C),
    lineWarm = Color(0xFF332E3C),
    lineStrong = Color(0xFF4A4354),
    deepInk = Color(0xFFF2EDE6),
    stoneMuted = Color(0xFFA69EA8),
    stoneDim = Color(0xFF6F6874),
    velvetInk = Color(0xFFEFE9E0),
    clay = Color(0xFFD48A7C),
    sageBg = Color(0xFF1E2C23),
    sageInk = Color(0xFFC4DFCC),
    sageDot = Color(0xFF7CB88E),
    lavenderBg = Color(0xFF2B2538),
    lavenderInk = Color(0xFFDDD2F0),
    lavenderWash = Color(0xFF211C2B),
    peachBg = Color(0xFF332520),
    peachInk = Color(0xFFF2D2C2),
    butterBg = Color(0xFF302A1E),
    butterInk = Color(0xFFEBDFBA),
    skyBg = Color(0xFF1E2934),
    skyInk = Color(0xFFC4D9EC),
    roseBg = Color(0xFF322229),
    roseInk = Color(0xFFEFCCD7),
    dangerRed = Color(0xFFE07E7A),
    decorativeCircle = Color.White.copy(alpha = 0.06f),
    waveInactive = Color(0xFF3A3444)
)

object SonoraColors {
    // Compose-tracked active palette: toggling darkMode recomposes every screen automatically.
    var active by mutableStateOf(LightAtelierPalette)

    val isDark: Boolean get() = active.isDark

    val Obsidian: Color get() = active.linen
    val SurfaceDark: Color get() = active.cardCream
    val SurfaceElevated: Color get() = active.surfaceElevated
    val Hairline: Color get() = active.lineWarm
    val HairlineSoft: Color get() = active.lineWarm
    val Alabaster: Color get() = active.deepInk
    val StoneMuted: Color get() = active.stoneMuted
    val StoneDim: Color get() = active.stoneDim
    val SignalCoral: Color get() = active.clay
    val HiResGold: Color get() = active.clay
    val HardwareLive: Color get() = active.sageDot
    val AppleSilver: Color get() = active.skyInk
    val CarBlue: Color get() = active.skyInk
    val DangerRed: Color get() = active.dangerRed

    val Linen: Color get() = active.linen
    val CardCream: Color get() = active.cardCream
    val LineWarm: Color get() = active.lineWarm
    val LineStrong: Color get() = active.lineStrong
    val TrackBox: Color get() = active.trackBox
    val DeepInk: Color get() = active.deepInk
    val VelvetInk: Color get() = active.velvetInk
    val Clay: Color get() = active.clay

    val SageBg: Color get() = active.sageBg
    val SageInk: Color get() = active.sageInk
    val SageDot: Color get() = active.sageDot

    val LavenderBg: Color get() = active.lavenderBg
    val LavenderInk: Color get() = active.lavenderInk
    val LavenderWash: Color get() = active.lavenderWash

    val PeachBg: Color get() = active.peachBg
    val PeachInk: Color get() = active.peachInk

    val ButterBg: Color get() = active.butterBg
    val ButterInk: Color get() = active.butterInk

    val SkyBg: Color get() = active.skyBg
    val SkyInk: Color get() = active.skyInk

    val RoseBg: Color get() = active.roseBg
    val RoseInk: Color get() = active.roseInk

    val DecorativeCircle: Color get() = active.decorativeCircle
    val WaveInactive: Color get() = active.waveInactive
}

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
fun SonoraTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkAtelierPalette else LightAtelierPalette
    SonoraColors.active = palette

    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.velvetInk,
            onPrimary = palette.cardCream,
            secondary = palette.clay,
            onSecondary = palette.cardCream,
            background = palette.linen,
            onBackground = palette.deepInk,
            surface = palette.cardCream,
            onSurface = palette.deepInk,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.stoneMuted,
            outline = palette.lineWarm,
            error = palette.dangerRed
        )
    } else {
        lightColorScheme(
            primary = palette.velvetInk,
            onPrimary = palette.cardCream,
            secondary = palette.clay,
            onSecondary = palette.cardCream,
            background = palette.linen,
            onBackground = palette.deepInk,
            surface = palette.cardCream,
            onSurface = palette.deepInk,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.stoneMuted,
            outline = palette.lineWarm,
            error = palette.dangerRed
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = SonoraTypography,
        content = content
    )
}
