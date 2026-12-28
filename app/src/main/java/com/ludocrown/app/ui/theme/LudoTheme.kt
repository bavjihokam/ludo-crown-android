package com.ludocrown.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Ludo Crown v7.4 — Royal Luxury 3D Neo-Arcade Design Tokens.
 * Deep Obsidian-Sapphire base + Brushed Metallic Gold + Frosted Glass surfaces + Vibrant Jewel Accents.
 */
object LudoPalette {
    // Deep Royal Sapphire Radial Backdrop
    val BgRadialCenter = Color(0xFF1F54BA)
    val BgRadialMid = Color(0xFF0E2C6E)
    val BgRadialEdge = Color(0xFF050E26)

    // Frosted Glass Header & Floating Nav
    val HeaderTop = Color(0xFF163D8F)
    val HeaderBottom = Color(0xFF091D4B)
    val NavBarBg = Color(0xFF08173B)
    val NavActiveTop = Color(0xFF4CA8FF)
    val NavActiveBottom = Color(0xFF1A54B8)

    // 3D Glossy Card Surfaces
    val CardBlueTop = Color(0xFF2B67D6)
    val CardBlueBottom = Color(0xFF12367E)
    val CardGoldTop = Color(0xFFFFE26A)
    val CardGoldMid = Color(0xFFF6B71D)
    val CardGoldBottom = Color(0xFFC97807)

    // Curated Jewel Accents for Mode Cards & Highlights
    val AccentPurpleTop = Color(0xFF7C3AED)
    val AccentPurpleBottom = Color(0xFF3B0764)
    val AccentRoseTop = Color(0xFFE11D48)
    val AccentRoseBottom = Color(0xFF881337)
    val AccentEmeraldTop = Color(0xFF10B981)
    val AccentEmeraldBottom = Color(0xFF064E3B)
    val AccentCyanTop = Color(0xFF0284C7)
    val AccentCyanBottom = Color(0xFF0C4A6E)
    val AccentAmberTop = Color(0xFFF59E0B)
    val AccentAmberBottom = Color(0xFF92400E)

    // Obsidian-Royal Glass Modals & Surfaces
    val ModalBgTop = Color(0xFF0E2A69)
    val ModalBgBottom = Color(0xFF040F2D)
    val GlassCardTop = Color(0xFF132D6B)
    val GlassCardBottom = Color(0xFF07163B)
    val GlassHighlight = Color(0x38FFFFFF)
    val GlassBorderSoft = Color(0x4560A5FA)

    // Metallic Gold System
    val GoldBorder = Color(0xFFF8C63D)
    val GoldGlow = Color(0xFFFFEA8A)
    val GoldText = Color(0xFFFFD84D)
    val GoldDeep = Color(0xFFB4690E)

    // Tactile 3D Pill Buttons
    val PillBlueTop = Color(0xFF3B82F6)
    val PillBlueBottom = Color(0xFF133B91)
    val PillBlueLip = Color(0xFF091E52)

    val PillGreenTop = Color(0xFF4ADE80)
    val PillGreenMid = Color(0xFF22C55E)
    val PillGreenBottom = Color(0xFF15803D)
    val PillGreenLip = Color(0xFF0A4722)

    // Royal Crimson Ribbon
    val RibbonRedTop = Color(0xFFEF4444)
    val RibbonRedBottom = Color(0xFF991B1B)

    // Sculpted Board Frame Wood & Gold
    val BoardFrameOuter = Color(0xFF451A03)
    val BoardFrameMid = Color(0xFF78350F)
    val BoardFrameInner = Color(0xFFF59E0B)

    // Utility
    val OnlineGreenDot = Color(0xFF4ADE80)
    val DarkPillBg = Color(0xFF061334)
    val TextSecondary = Color(0xFFBFDBFE)
}

private val LudoColorScheme = darkColorScheme(
    primary = LudoPalette.GoldBorder,
    secondary = LudoPalette.CardBlueTop,
    tertiary = LudoPalette.AccentEmeraldTop,
    background = LudoPalette.BgRadialEdge,
    surface = LudoPalette.ModalBgTop,
    surfaceVariant = LudoPalette.DarkPillBg,
    onPrimary = Color(0xFF0F172A),
    onSecondary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = LudoPalette.TextSecondary
)

// Clean 12/14/16/20/28sp typography scale
private val LudoTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
)

@Composable
fun LudoCrownTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LudoColorScheme,
        typography = LudoTypography,
        content = content
    )
}
