package com.ludocrown.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

object LudoPalette {
    // Exact Ludo King Royal Navy & Gold Palette
    val BgRadialCenter = Color(0xFF235DC0)
    val BgRadialMid = Color(0xFF133B87)
    val BgRadialEdge = Color(0xFF081B47)

    val HeaderTop = Color(0xFF1D4FA8)
    val HeaderBottom = Color(0xFF0E2C6C)
    val NavBarBg = Color(0xFF0E2B68)
    val NavActiveTop = Color(0xFF6AB8FF)
    val NavActiveBottom = Color(0xFF1C56B5)

    val CardBlueTop = Color(0xFF2E68CE)
    val CardBlueBottom = Color(0xFF1A469B)
    val CardGoldTop = Color(0xFFFFD84D)
    val CardGoldMid = Color(0xFFF6B71D)
    val CardGoldBottom = Color(0xFFD9870A)

    val ModalBgTop = Color(0xFF0E327C)
    val ModalBgBottom = Color(0xFF041236)
    val GoldBorder = Color(0xFFF9C93A)
    val GoldGlow = Color(0xFFFFE57F)
    val GoldText = Color(0xFFFFD43B)

    val PillBlueTop = Color(0xFF3976DB)
    val PillBlueBottom = Color(0xFF133882)
    val PillGreenTop = Color(0xFF72D43C)
    val PillGreenBottom = Color(0xFF2E8B18)

    val RibbonRedTop = Color(0xFFE53935)
    val RibbonRedBottom = Color(0xFF8E1414)

    val OnlineGreenDot = Color(0xFF4ADE80)
    val DarkPillBg = Color(0xFF06163B)
}

private val LudoColorScheme = darkColorScheme(
    primary = LudoPalette.GoldBorder,
    secondary = LudoPalette.CardBlueTop,
    background = LudoPalette.BgRadialEdge,
    surface = LudoPalette.ModalBgTop,
    onPrimary = Color(0xFF111827),
    onSecondary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White
)

private val LudoTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = FontFamily.SansSerif),
        displayMedium = base.displayMedium.copy(fontFamily = FontFamily.SansSerif),
        displaySmall = base.displaySmall.copy(fontFamily = FontFamily.SansSerif),
        headlineLarge = base.headlineLarge.copy(fontFamily = FontFamily.SansSerif),
        headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.SansSerif),
        headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.SansSerif),
        titleLarge = base.titleLarge.copy(fontFamily = FontFamily.SansSerif),
        titleMedium = base.titleMedium.copy(fontFamily = FontFamily.SansSerif),
        titleSmall = base.titleSmall.copy(fontFamily = FontFamily.SansSerif),
        bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.SansSerif),
        bodyMedium = base.bodyMedium.copy(fontFamily = FontFamily.SansSerif),
        bodySmall = base.bodySmall.copy(fontFamily = FontFamily.SansSerif),
        labelLarge = base.labelLarge.copy(fontFamily = FontFamily.SansSerif),
        labelMedium = base.labelMedium.copy(fontFamily = FontFamily.SansSerif),
        labelSmall = base.labelSmall.copy(fontFamily = FontFamily.SansSerif)
    )
}

@Composable
fun LudoCrownTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LudoColorScheme,
        typography = LudoTypography,
        content = content
    )
}
