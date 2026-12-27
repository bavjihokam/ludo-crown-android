package com.ludocrown.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.BottomTab
import com.ludocrown.app.data.DiceSkin
import com.ludocrown.app.data.GameCatalog
import com.ludocrown.app.data.LudoColor
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.data.RmgWalletMath
import com.ludocrown.app.ui.theme.LudoPalette
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

fun formatCoins(value: Int): String = NumberFormat.getNumberInstance(Locale.US).format(value)

/**
 * Exact Ludo King Royal Navy Background with 45°-tilted translucent Ludo board pattern watermark.
 */
@Composable
fun LudoBackgroundCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    LudoPalette.BgRadialCenter,
                    LudoPalette.BgRadialMid,
                    LudoPalette.BgRadialEdge
                ),
                center = Offset(size.width * 0.5f, size.height * 0.36f),
                radius = size.maxDimension * 0.85f
            )
        )
        // Diagonal subtle Ludo board tile watermark
        rotate(degrees = -32f, pivot = Offset(size.width / 2f, size.height / 2f)) {
            val tileSize = size.width * 0.55f
            val cols = 4
            val rows = 6
            val startX = -tileSize * 0.8f
            val startY = -tileSize * 0.6f
            val lineCol = Color.White.copy(alpha = 0.055f)
            val yardCol = Color(0xFF04102E).copy(alpha = 0.16f)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val x = startX + c * (tileSize + 24f)
                    val y = startY + r * (tileSize + 24f)
                    // Outer board square
                    drawRect(color = lineCol, topLeft = Offset(x, y), size = Size(tileSize, tileSize), style = Stroke(width = 3f))
                    // 4 Corner home yards
                    val yard = tileSize * 0.38f
                    val corners = listOf(
                        Offset(x, y),
                        Offset(x + tileSize - yard, y),
                        Offset(x, y + tileSize - yard),
                        Offset(x + tileSize - yard, y + tileSize - yard)
                    )
                    for (pt in corners) {
                        drawRect(color = yardCol, topLeft = pt, size = Size(yard, yard))
                        drawRect(color = lineCol, topLeft = pt, size = Size(yard, yard), style = Stroke(width = 2.5f))
                        // 4 circular token pads inside yard
                        val padR = yard * 0.12f
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.32f, pt.y + yard * 0.32f))
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.68f, pt.y + yard * 0.32f))
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.32f, pt.y + yard * 0.68f))
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.68f, pt.y + yard * 0.68f))
                    }
                    // Center cross cells
                    val step = tileSize / 15f
                    for (i in 1..14) {
                        drawLine(lineCol, Offset(x + i * step, y), Offset(x + i * step, y + tileSize), strokeWidth = 1.2f)
                        drawLine(lineCol, Offset(x, y + i * step), Offset(x + tileSize, y + i * step), strokeWidth = 1.2f)
                    }
                }
            }
        }
    }
}

/**
 * Bold white arcade typography with heavy black stroke & shadow — iconic Ludo King style.
 */
@Composable
fun OutlinedArcadeText(
    text: String,
    fontSize: TextUnit = 16.sp,
    color: Color = Color.White,
    outlineColor: Color = Color(0xFF0A1229),
    fontWeight: FontWeight = FontWeight.ExtraBold,
    fontStyle: FontStyle = FontStyle.Normal,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 1,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            fontSize = fontSize,
            fontFamily = FontFamily.SansSerif,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            color = outlineColor,
            style = TextStyle(
                drawStyle = Stroke(width = 6f, join = StrokeJoin.Round)
            )
        )
        Text(
            text = text,
            fontSize = fontSize,
            fontFamily = FontFamily.SansSerif,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            color = color
        )
    }
}

/**
 * Persistent Top Header Bar matching Ludo King's exact layout.
 */
@Composable
fun RoyalTopBar(
    profile: PlayerProfile,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onMailClick: () -> Unit,
    onCashWalletClick: () -> Unit,
    onDiamondsClick: () -> Unit,
    onCoinsClick: () -> Unit,
    onCartClick: () -> Unit
) {
    val avatar = GameCatalog.avatars.firstOrNull { it.id == profile.equippedAvatarId } ?: GameCatalog.avatars.first()
    val frame = GameCatalog.frames.firstOrNull { it.id == profile.equippedFrameId } ?: GameCatalog.frames.first()
    val xpFraction = (profile.xp.toFloat() / (profile.level * 200f)).coerceIn(0.08f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(LudoPalette.HeaderTop, LudoPalette.HeaderBottom))
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar + Level Bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(onClick = onProfileClick)
                    .padding(end = 6.dp)
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(avatar.bgHex))
                            .border(2.5.dp, Color(frame.borderHex), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(avatar.emoji, fontSize = 24.sp)
                    }
                    // Green Online Status Dot
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .clip(CircleShape)
                            .background(Color(0xFF22C55E))
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                }
                Spacer(Modifier.height(2.dp))
                // Level Star + XP Pill
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(LudoPalette.GoldBorder),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${profile.level}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1E1B4B)
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF07163B))
                            .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(4.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(xpFraction)
                                .background(LudoPalette.GoldText)
                        )
                    }
                }
            }

            // Settings Gear
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }

            // Inbox Mail with unread badge
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clickable(onClick = onMailClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Email,
                    contentDescription = "Mail",
                    tint = LudoPalette.GoldBorder,
                    modifier = Modifier.size(22.dp)
                )
                if (profile.unreadMailCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.TopEnd)
                            .offset(x = (-1).dp, y = 2.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("!", fontSize = 8.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                }
            }

            Spacer(Modifier.width(4.dp))

            // Real Money ₹ Cash Wallet Pill (Emerald-Gold)
            Row(
                modifier = Modifier
                    .weight(0.96f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF064E3B), Color(0xFF047857))))
                    .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(8.dp))
                    .clickable(onClick = onCashWalletClick)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("💵", fontSize = 13.sp)
                Text(
                    text = RmgWalletMath.formatInr(profile.totalCashInr),
                    color = LudoPalette.GoldText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }

            Spacer(Modifier.width(4.dp))

            // Coins Pill
            CurrencyPill(
                icon = "🪙",
                amountText = formatCoins(profile.coins),
                onClick = onCoinsClick,
                modifier = Modifier.weight(1.02f)
            )

            Spacer(Modifier.width(4.dp))

            // Diamonds Pill
            CurrencyPill(
                icon = "💎",
                amountText = formatCoins(profile.diamonds),
                onClick = onDiamondsClick,
                modifier = Modifier.weight(0.86f)
            )
        }
        // Thin Gold Trim Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(LudoPalette.CardGoldBottom, LudoPalette.GoldGlow, LudoPalette.CardGoldBottom)
                    )
                )
        )
    }
}

@Composable
private fun CurrencyPill(
    icon: String,
    amountText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(LudoPalette.DarkPillBg)
            .border(1.2.dp, Color(0xFF3B6FD4), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(icon, fontSize = 15.sp)
        Text(
            text = amountText,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom))),
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
    }
}

/**
 * Center 3D Hero Logo matching Ludo King's exact Home centerpiece:
 * 4 colored circular discs (L U D O) + tilted Crown + "CROWN" badge + 3D perspective board + giant white dice + 4 pawns!
 */
@Composable
fun LudoCrownHeroLogo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.56f

            // Perspective 3D Ludo Board underneath dice
            val boardPath = Path().apply {
                moveTo(cx - 110.dp.toPx(), cy + 36.dp.toPx())
                lineTo(cx - 64.dp.toPx(), cy - 12.dp.toPx())
                lineTo(cx + 64.dp.toPx(), cy - 12.dp.toPx())
                lineTo(cx + 110.dp.toPx(), cy + 36.dp.toPx())
                close()
            }
            drawPath(boardPath, color = Color(0xFF0A1D4D))
            drawPath(boardPath, color = Color.White, style = Stroke(width = 2.5.dp.toPx()))

            // 4 Quadrant patches on the perspective board
            val redQuad = Path().apply {
                moveTo(cx - 60.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx - 14.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx - 18.dp.toPx(), cy + 10.dp.toPx())
                lineTo(cx - 78.dp.toPx(), cy + 10.dp.toPx())
                close()
            }
            drawPath(redQuad, Color(0xFFDF2929))

            val greenQuad = Path().apply {
                moveTo(cx + 14.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx + 60.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx + 78.dp.toPx(), cy + 10.dp.toPx())
                lineTo(cx + 18.dp.toPx(), cy + 10.dp.toPx())
                close()
            }
            drawPath(greenQuad, Color(0xFF2FA347))

            val blueQuad = Path().apply {
                moveTo(cx - 82.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx - 18.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx - 22.dp.toPx(), cy + 34.dp.toPx())
                lineTo(cx - 104.dp.toPx(), cy + 34.dp.toPx())
                close()
            }
            drawPath(blueQuad, Color(0xFF3A9BE8))

            val yellowQuad = Path().apply {
                moveTo(cx + 18.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx + 82.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx + 104.dp.toPx(), cy + 34.dp.toPx())
                lineTo(cx + 22.dp.toPx(), cy + 34.dp.toPx())
                close()
            }
            drawPath(yellowQuad, Color(0xFFF5CA23))

            // Back Red & Green Pawns
            drawHeroPawn(Offset(cx - 72.dp.toPx(), cy - 2.dp.toPx()), 14.dp.toPx(), Color(0xFFDF2929))
            drawHeroPawn(Offset(cx + 72.dp.toPx(), cy - 2.dp.toPx()), 14.dp.toPx(), Color(0xFF2FA347))

            // Front Large Blue & Yellow Pawns
            drawHeroPawn(Offset(cx - 104.dp.toPx(), cy + 28.dp.toPx()), 23.dp.toPx(), Color(0xFF3A9BE8))
            drawHeroPawn(Offset(cx + 104.dp.toPx(), cy + 28.dp.toPx()), 23.dp.toPx(), Color(0xFFF5CA23))

            // Central 3D Tilted White Dice
            rotate(-14f, pivot = Offset(cx, cy + 4.dp.toPx())) {
                val ds = 44.dp.toPx()
                val dl = cx - ds / 2f
                val dt = cy - ds / 2f + 4.dp.toPx()
                drawRoundRect(
                    color = Color(0xFFCBD5E1),
                    topLeft = Offset(dl + 4.dp.toPx(), dt + 5.dp.toPx()),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(9.dp.toPx())
                )
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color.White, Color(0xFFE2E8F0))),
                    topLeft = Offset(dl, dt),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(9.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFF334155),
                    topLeft = Offset(dl, dt),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(9.dp.toPx()),
                    style = Stroke(width = 1.6.dp.toPx())
                )
                val pipR = 3.8.dp.toPx()
                val pips = listOf(
                    Offset(dl + ds * 0.28f, dt + ds * 0.28f),
                    Offset(dl + ds * 0.72f, dt + ds * 0.28f),
                    Offset(dl + ds * 0.50f, dt + ds * 0.50f),
                    Offset(dl + ds * 0.28f, dt + ds * 0.72f),
                    Offset(dl + ds * 0.72f, dt + ds * 0.72f)
                )
                pips.forEach { drawCircle(Color(0xFF111827), pipR, it) }
            }

            // Red/Gold Crown perched above the 'L' disc
            val crownPath = Path().apply {
                val bx = cx - 94.dp.toPx()
                val by = cy - 62.dp.toPx()
                moveTo(bx - 16.dp.toPx(), by + 12.dp.toPx())
                lineTo(bx - 22.dp.toPx(), by - 8.dp.toPx())
                lineTo(bx - 6.dp.toPx(), by + 2.dp.toPx())
                lineTo(bx + 2.dp.toPx(), by - 14.dp.toPx())
                lineTo(bx + 10.dp.toPx(), by + 2.dp.toPx())
                lineTo(bx + 22.dp.toPx(), by - 6.dp.toPx())
                lineTo(bx + 18.dp.toPx(), by + 12.dp.toPx())
                close()
            }
            rotate(-18f, pivot = Offset(cx - 94.dp.toPx(), cy - 58.dp.toPx())) {
                drawPath(crownPath, brush = Brush.verticalGradient(listOf(Color(0xFFFFD43B), Color(0xFFDC2626))))
                drawPath(crownPath, color = Color(0xFF450A0A), style = Stroke(width = 1.8.dp.toPx()))
            }
        }

        // 4 Iconic White Discs with L - U - D - O letters + CROWN title
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = (-36).dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(0.76f),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedArcadeText(
                    text = "CROWN",
                    fontSize = 16.sp,
                    color = Color(0xFFFF5252),
                    outlineColor = Color(0xFF3E0A0A)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val letters = listOf(
                    "L" to Color(0xFF2896F3),
                    "U" to Color(0xFFDF2929),
                    "D" to Color(0xFF2FA347),
                    "O" to Color(0xFFF5CA23)
                )
                letters.forEach { (ch, col) ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(5.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color.White, Color(0xFFE2E8F0))))
                            .border(2.dp, Color(0xFF334155), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedArcadeText(
                            text = ch,
                            fontSize = 26.sp,
                            color = col,
                            outlineColor = Color(0xFF0F172A)
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawHeroPawn(baseCenter: Offset, radius: Float, color: Color) {
    val bodyPath = Path().apply {
        moveTo(baseCenter.x - radius, baseCenter.y + radius * 0.7f)
        quadraticTo(baseCenter.x - radius * 0.45f, baseCenter.y - radius * 0.7f, baseCenter.x, baseCenter.y - radius * 1.15f)
        quadraticTo(baseCenter.x + radius * 0.45f, baseCenter.y - radius * 0.7f, baseCenter.x + radius, baseCenter.y + radius * 0.7f)
        quadraticTo(baseCenter.x, baseCenter.y + radius * 1.05f, baseCenter.x - radius, baseCenter.y + radius * 0.7f)
        close()
    }
    drawPath(bodyPath, brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.95f), color)))
    drawPath(bodyPath, color = Color(0xFF0F172A), style = Stroke(width = 2.dp.toPx()))
    // Pawn head sphere
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.75f), color),
            center = Offset(baseCenter.x - radius * 0.2f, baseCenter.y - radius * 1.35f),
            radius = radius * 0.8f
        ),
        radius = radius * 0.62f,
        center = Offset(baseCenter.x, baseCenter.y - radius * 1.2f)
    )
    drawCircle(
        color = Color(0xFF0F172A),
        radius = radius * 0.62f,
        center = Offset(baseCenter.x, baseCenter.y - radius * 1.2f),
        style = Stroke(width = 2.dp.toPx())
    )
}

/**
 * Iconic Two-Tone Glossy Royal Blue + Golden Yellow Mode Card (ONLINE / TEAM UP / FRIENDS / COMPUTER / PASS N PLAY).
 */
@Composable
fun LudoModeCard(
    title: String,
    subtitlePlayers: String? = null,
    showVoiceBadge: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable BoxScope.() -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .shadow(7.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom))
                    )
                    .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                    .clickable(onClick = onClick)
            ) {
                // Upper Royal Blue Icon Bay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1.25f)
                        .padding(start = 3.dp, end = 3.dp, top = 3.dp)
                        .clip(RoundedCornerShape(topStart = 11.dp, topEnd = 11.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(
                            Brush.verticalGradient(listOf(LudoPalette.CardBlueTop, LudoPalette.CardBlueBottom))
                        ),
                    contentAlignment = Alignment.Center,
                    content = iconContent
                )
                // Lower Golden Label Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.75f),
                    contentAlignment = Alignment.Center
                ) {
                    OutlinedArcadeText(
                        text = title,
                        fontSize = 14.sp,
                        color = Color.White,
                        outlineColor = Color(0xFF1A1002)
                    )
                }
            }
            if (showVoiceBadge) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-6).dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1D4ED8))
                        .border(1.5.dp, Color(0xFF93C5FD), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Voice", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (subtitlePlayers != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(LudoPalette.OnlineGreenDot)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = subtitlePlayers,
                    color = Color(0xFFBBF7D0),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Persistent 5-Tab Bottom Navigation Bar (HOME, EVENT, ADDA, INVENTORY, SOCIAL).
 */
@Composable
fun RoyalBottomNavBar(
    selectedTab: BottomTab,
    language: String = "English",
    onSelect: (BottomTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LudoPalette.NavBarBg)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color(0xFF3B82F6))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val items = listOf(
                Triple(BottomTab.HOME, com.ludocrown.app.data.AppStrings.tr(language, "home"), "🏠"),
                Triple(BottomTab.EVENT, com.ludocrown.app.data.AppStrings.tr(language, "event"), "📅"),
                Triple(BottomTab.ADDA, com.ludocrown.app.data.AppStrings.tr(language, "adda"), "🎙️"),
                Triple(BottomTab.INVENTORY, com.ludocrown.app.data.AppStrings.tr(language, "inventory"), "🎲"),
                Triple(BottomTab.SOCIAL, com.ludocrown.app.data.AppStrings.tr(language, "social"), "💬")
            )
            items.forEach { (tab, label, emoji) ->
                val active = tab == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (active) Modifier
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                .background(
                                    Brush.verticalGradient(listOf(LudoPalette.NavActiveTop, LudoPalette.NavActiveBottom))
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = Color(0xFFBAE6FD),
                                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                                )
                            else Modifier
                        )
                        .clickable { onSelect(tab) }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (tab == BottomTab.ADDA) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 4.dp, top = 3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFEF4444))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("NEW", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(emoji, fontSize = if (active) 23.sp else 20.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Black else FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable Royal Dark-Navy Modal Panel with glowing Gold Border.
 */
@Composable
fun RoyalModalPanel(
    title: String? = null,
    ribbonRed: Boolean = false,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (ribbonRed) 18.dp else 0.dp)
                .shadow(12.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.ModalBgTop, LudoPalette.ModalBgBottom)))
                .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (title != null && !ribbonRed) {
                OutlinedArcadeText(
                    text = title,
                    fontSize = 20.sp,
                    color = LudoPalette.GoldText,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            if (ribbonRed) {
                Spacer(Modifier.height(14.dp))
            }
            content()
        }

        if (title != null && ribbonRed) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .shadow(6.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 24.dp, vertical = 6.dp)
            ) {
                OutlinedArcadeText(text = title, fontSize = 17.sp, color = LudoPalette.GoldText)
            }
        }

        if (onClose != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = if (ribbonRed) 8.dp else (-8).dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFFDC2626))
                    .border(2.dp, Color.White, CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun RoyalBluePillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .shadow(6.dp, RoundedCornerShape(23.dp))
            .clip(RoundedCornerShape(23.dp))
            .background(
                Brush.verticalGradient(
                    if (enabled) listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)
                    else listOf(Color(0xFF475569), Color(0xFF1E293B))
                )
            )
            .border(2.5.dp, if (enabled) LudoPalette.GoldBorder else Color(0xFF64748B), RoundedCornerShape(23.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        OutlinedArcadeText(text = text, fontSize = 17.sp, color = Color.White)
    }
}

@Composable
fun RoyalGreenPillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .shadow(5.dp, RoundedCornerShape(21.dp))
            .clip(RoundedCornerShape(21.dp))
            .background(
                Brush.verticalGradient(
                    if (enabled) listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)
                    else listOf(Color(0xFF475569), Color(0xFF334155))
                )
            )
            .border(2.dp, if (enabled) Color(0xFFBBF7D0) else Color(0xFF64748B), RoundedCornerShape(21.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        OutlinedArcadeText(text = text, fontSize = 15.sp, color = Color.White)
    }
}

@Composable
fun GoldBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .shadow(6.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)))
            .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Undo,
            contentDescription = "Back",
            tint = LudoPalette.GoldText,
            modifier = Modifier.size(28.dp)
        )
    }
}

/**
 * 3D Isometric Beveled Dice Cube Canvas — renders any of the 12 custom Dice Skins with depth faces,
 * glossy top sheen, realistic shadow, and tumbling rotation!
 */
@Composable
fun DiceFaceCanvas(
    value: Int,
    skin: DiceSkin,
    sizeDp: Dp = 54.dp,
    rotationDeg: Float = 0f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val cr = CornerRadius(w * 0.21f, h * 0.21f)
        rotate(rotationDeg) {
            // Soft cast shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.35f),
                topLeft = Offset(w * 0.10f, h * 0.14f),
                size = Size(w * 0.86f, h * 0.84f),
                cornerRadius = cr
            )
            // 3D Bottom & Right Depth Bevel
            drawRoundRect(
                color = Color(skin.rimColor),
                topLeft = Offset(w * 0.08f, h * 0.09f),
                size = Size(w * 0.86f, h * 0.86f),
                cornerRadius = cr
            )
            // Main 3D Top Face with diagonal lighting gradient
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.35f),
                        Color(skin.bodyColor),
                        Color(skin.bodyColor).copy(alpha = 0.84f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                topLeft = Offset(w * 0.02f, h * 0.02f),
                size = Size(w * 0.86f, h * 0.86f),
                cornerRadius = cr
            )
            drawRoundRect(
                color = Color(skin.bodyColor),
                topLeft = Offset(w * 0.03f, h * 0.03f),
                size = Size(w * 0.84f, h * 0.84f),
                cornerRadius = cr
            )
            // Specular gloss highlight along top edge
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)
                ),
                topLeft = Offset(w * 0.06f, h * 0.05f),
                size = Size(w * 0.78f, h * 0.28f),
                cornerRadius = CornerRadius(w * 0.14f, h * 0.14f)
            )
            // Crisp Rim Stroke
            drawRoundRect(
                color = Color(skin.rimColor),
                topLeft = Offset(w * 0.02f, h * 0.02f),
                size = Size(w * 0.86f, h * 0.86f),
                cornerRadius = cr,
                style = Stroke(width = w * 0.045f)
            )
            // Pips with inset highlight
            val pipCol = Color(skin.pipColor)
            val r = w * 0.092f
            val l = w * 0.25f
            val m = w * 0.45f
            val hi = w * 0.65f
            val coords = when (value.coerceIn(1, 6)) {
                1 -> listOf(m to m)
                2 -> listOf(l to l, hi to hi)
                3 -> listOf(l to l, m to m, hi to hi)
                4 -> listOf(l to l, hi to l, l to hi, hi to hi)
                5 -> listOf(l to l, hi to l, m to m, l to hi, hi to hi)
                else -> listOf(l to l, hi to l, l to m, hi to m, l to hi, hi to hi)
            }
            coords.forEach { (px, py) ->
                drawCircle(color = pipCol, radius = r, center = Offset(px, py))
                drawCircle(
                    color = Color.White.copy(alpha = 0.32f),
                    radius = r * 0.35f,
                    center = Offset(px - r * 0.24f, py - r * 0.24f)
                )
            }
        }
    }
}

/**
 * Draws any of the 6 custom Token Pawn shapes directly inside a DrawScope (used on Board & Setup Carousel).
 */
fun DrawScope.drawLudoTokenShape(
    center: Offset,
    radius: Float,
    color: LudoColor,
    shapeKey: String,
    highlighted: Boolean = false
) {
    if (highlighted) {
        drawCircle(
            color = Color(0xFFFFE57F).copy(alpha = 0.45f),
            radius = radius * 1.45f,
            center = center
        )
        drawCircle(
            color = Color.White,
            radius = radius * 1.25f,
            center = center,
            style = Stroke(width = radius * 0.22f)
        )
    }

    // Ground shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.32f),
        radius = radius * 0.92f,
        center = Offset(center.x, center.y + radius * 0.28f)
    )

    when (shapeKey) {
        "star" -> {
            // Star Disc Coin
            drawCircle(color = color.dark, radius = radius * 0.95f, center = center)
            drawCircle(color = color.primary, radius = radius * 0.80f, center = center)
            drawStarPath(center, radius * 0.52f, Color.White)
            drawCircle(color = Color(0xFF0F172A), radius = radius * 0.95f, center = center, style = Stroke(width = radius * 0.14f))
        }
        "hammer" -> {
            // Thunder Hammer
            drawRect(
                color = Color(0xFF94A3B8),
                topLeft = Offset(center.x - radius * 0.2f, center.y - radius * 0.1f),
                size = Size(radius * 0.4f, radius * 0.95f)
            )
            drawRoundRect(
                color = color.primary,
                topLeft = Offset(center.x - radius * 0.85f, center.y - radius * 0.95f),
                size = Size(radius * 1.7f, radius * 0.95f),
                cornerRadius = CornerRadius(radius * 0.25f)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - radius * 0.85f, center.y - radius * 0.95f),
                size = Size(radius * 1.7f, radius * 0.95f),
                cornerRadius = CornerRadius(radius * 0.25f),
                style = Stroke(width = radius * 0.14f)
            )
        }
        "tornado" -> {
            // Cyclone Tornado
            val cone = Path().apply {
                moveTo(center.x - radius * 0.85f, center.y - radius * 0.7f)
                lineTo(center.x + radius * 0.85f, center.y - radius * 0.7f)
                lineTo(center.x, center.y + radius * 0.95f)
                close()
            }
            drawPath(cone, color.primary)
            drawPath(cone, Color.White, style = Stroke(width = radius * 0.14f))
            drawLine(Color.White, Offset(center.x - radius * 0.55f, center.y - radius * 0.2f), Offset(center.x + radius * 0.55f, center.y - radius * 0.2f), strokeWidth = radius * 0.14f)
        }
        "knight" -> {
            // Masked Hero Shield
            val shield = Path().apply {
                moveTo(center.x - radius * 0.85f, center.y - radius * 0.85f)
                lineTo(center.x + radius * 0.85f, center.y - radius * 0.85f)
                lineTo(center.x + radius * 0.7f, center.y + radius * 0.25f)
                lineTo(center.x, center.y + radius * 0.95f)
                lineTo(center.x - radius * 0.7f, center.y + radius * 0.25f)
                close()
            }
            drawPath(shield, Color.White)
            drawPath(shield, color.dark, style = Stroke(width = radius * 0.2f))
            drawCircle(color.primary, radius * 0.42f, Offset(center.x, center.y - radius * 0.12f))
        }
        "crown" -> {
            // Royal Crown Token
            drawCircle(color = color.dark, radius = radius * 0.92f, center = center)
            val crown = Path().apply {
                moveTo(center.x - radius * 0.65f, center.y + radius * 0.4f)
                lineTo(center.x - radius * 0.7f, center.y - radius * 0.4f)
                lineTo(center.x - radius * 0.25f, center.y)
                lineTo(center.x, center.y - radius * 0.65f)
                lineTo(center.x + radius * 0.25f, center.y)
                lineTo(center.x + radius * 0.7f, center.y - radius * 0.4f)
                lineTo(center.x + radius * 0.65f, center.y + radius * 0.4f)
                close()
            }
            drawPath(crown, Color(0xFFFFD43B))
            drawPath(crown, Color(0xFF451A03), style = Stroke(width = radius * 0.12f))
        }
        else -> {
            // Iconic Ludo King Glossy Teardrop Map-Pin Token!
            // Outer base ring
            drawCircle(color = color.dark, radius = radius * 0.82f, center = Offset(center.x, center.y + radius * 0.12f))
            val pinPath = Path().apply {
                moveTo(center.x, center.y + radius * 0.75f)
                cubicTo(
                    center.x - radius * 1.05f, center.y - radius * 0.15f,
                    center.x - radius * 0.95f, center.y - radius * 1.25f,
                    center.x, center.y - radius * 1.25f
                )
                cubicTo(
                    center.x + radius * 0.95f, center.y - radius * 1.25f,
                    center.x + radius * 1.05f, center.y - radius * 0.15f,
                    center.x, center.y + radius * 0.75f
                )
                close()
            }
            drawPath(pinPath, Color.White)
            drawPath(pinPath, Color(0xFF0F172A), style = Stroke(width = radius * 0.15f))
            // Inner colored glossy gem circle
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.light, color.primary, color.dark),
                    center = Offset(center.x - radius * 0.18f, center.y - radius * 0.58f),
                    radius = radius * 0.7f
                ),
                radius = radius * 0.48f,
                center = Offset(center.x, center.y - radius * 0.42f)
            )
            drawCircle(
                color = Color(0xFF0F172A),
                radius = radius * 0.48f,
                center = Offset(center.x, center.y - radius * 0.42f),
                style = Stroke(width = radius * 0.1f)
            )
        }
    }
}

fun DrawScope.drawStarPath(center: Offset, radius: Float, color: Color, strokeOnly: Boolean = false) {
    val path = Path()
    val inner = radius * 0.44f
    for (i in 0 until 10) {
        val angle = Math.toRadians((-90 + i * 36).toDouble())
        val r = if (i % 2 == 0) radius else inner
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (strokeOnly) {
        drawPath(path, color, style = Stroke(width = radius * 0.14f, join = StrokeJoin.Round))
    } else {
        drawPath(path, color)
    }
}
