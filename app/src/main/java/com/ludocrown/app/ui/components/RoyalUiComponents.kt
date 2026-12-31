package com.ludocrown.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import java.io.File
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun formatCoins(value: Int): String = NumberFormat.getNumberInstance(Locale.US).format(value)

@Composable
fun royalTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = LudoPalette.GoldGlow,
    unfocusedBorderColor = Color(0xFF3B6FD4),
    focusedLabelColor = LudoPalette.GoldText,
    unfocusedLabelColor = Color(0xFF93C5FD),
    focusedPlaceholderColor = Color(0xFF64748B),
    unfocusedPlaceholderColor = Color(0xFF64748B),
    focusedContainerColor = Color(0xFF071333),
    unfocusedContainerColor = Color(0xFF071333),
    cursorColor = LudoPalette.GoldText
)

/**
 * Custom Crisp Vector 3D Gold Coin Emblem (replaces muddy system coin emoji).
 */
@Composable
fun RoyalCoinBadge(sizeDp: Dp = 18.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(sizeDp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0xFF92400E), radius = r, center = Offset(c.x, c.y + r * 0.08f))
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFF59D), Color(0xFFFACC15), Color(0xFFD97706)),
                center = Offset(c.x - r * 0.25f, c.y - r * 0.25f),
                radius = r * 1.25f
            ),
            radius = r * 0.94f,
            center = c
        )
        drawCircle(Color(0xFFFEF08A), radius = r * 0.72f, center = c, style = Stroke(width = r * 0.14f))
        drawStarPath(c, r * 0.42f, Color(0xFF78350F))
    }
}

/**
 * Custom Crisp Vector Faceted Crystal Diamond Emblem.
 */
@Composable
fun RoyalDiamondBadge(sizeDp: Dp = 18.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * 0.22f, h * 0.14f)
            lineTo(w * 0.78f, h * 0.14f)
            lineTo(w * 0.96f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.92f)
            lineTo(w * 0.04f, h * 0.40f)
            close()
        }
        drawPath(
            outer,
            brush = Brush.linearGradient(
                listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFF0284C7), Color(0xFF1D4ED8))
            )
        )
        val topFacet = Path().apply {
            moveTo(w * 0.24f, h * 0.16f)
            lineTo(w * 0.76f, h * 0.16f)
            lineTo(w * 0.64f, h * 0.40f)
            lineTo(w * 0.36f, h * 0.40f)
            close()
        }
        drawPath(topFacet, Color.White.copy(alpha = 0.55f))
        drawLine(Color.White.copy(alpha = 0.65f), Offset(w * 0.06f, h * 0.40f), Offset(w * 0.94f, h * 0.40f), strokeWidth = w * 0.055f)
        drawPath(outer, Color(0xFFBAE6FD), style = Stroke(width = w * 0.06f, join = StrokeJoin.Round))
    }
}

/**
 * Custom Crisp Vector Emerald-Gold Rupee Emblem.
 */
@Composable
fun RoyalRupeeBadge(sizeDp: Dp = 18.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF34D399), Color(0xFF059669), Color(0xFF064E3B))))
            .border(1.2.dp, LudoPalette.GoldGlow, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text("₹", color = LudoPalette.GoldGlow, fontSize = (sizeDp.value * 0.62f).sp, fontWeight = FontWeight.Black)
    }
}

/**
 * Luxury Royal Sapphire Background with subtle diagonal Ludo board watermark + soft golden spotlight
 * and silky 60fps floating gold bokeh orbs (animation isolated strictly inside Canvas draw phase!).
 */
@Composable
fun LudoBackgroundCanvas(modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "royalBgBokeh")
    val driftState = inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "drift"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    LudoPalette.BgRadialCenter,
                    LudoPalette.BgRadialMid,
                    LudoPalette.BgRadialEdge
                ),
                center = Offset(size.width * 0.5f, size.height * 0.28f),
                radius = size.maxDimension * 0.88f
            )
        )
        // Warm Royal Gold Spotlight Halo behind upper Hero zone
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x28FACC15), Color(0x0A38BDF8), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.22f),
                radius = size.width * 0.72f
            ),
            radius = size.width * 0.72f,
            center = Offset(size.width * 0.5f, size.height * 0.22f)
        )
        // Subtle 45°-tilted Ludo board watermark
        rotate(degrees = -32f, pivot = Offset(size.width / 2f, size.height / 2f)) {
            val tileSize = size.width * 0.55f
            val cols = 4
            val rows = 6
            val startX = -tileSize * 0.8f
            val startY = -tileSize * 0.6f
            val lineCol = Color.White.copy(alpha = 0.042f)
            val yardCol = Color(0xFF030B22).copy(alpha = 0.16f)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val x = startX + c * (tileSize + 24f)
                    val y = startY + r * (tileSize + 24f)
                    drawRect(color = lineCol, topLeft = Offset(x, y), size = Size(tileSize, tileSize), style = Stroke(width = 2.5f))
                    val yard = tileSize * 0.38f
                    val corners = listOf(
                        Offset(x, y),
                        Offset(x + tileSize - yard, y),
                        Offset(x, y + tileSize - yard),
                        Offset(x + tileSize - yard, y + tileSize - yard)
                    )
                    for (pt in corners) {
                        drawRect(color = yardCol, topLeft = pt, size = Size(yard, yard))
                        drawRect(color = lineCol, topLeft = pt, size = Size(yard, yard), style = Stroke(width = 2f))
                        val padR = yard * 0.11f
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.32f, pt.y + yard * 0.32f))
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.68f, pt.y + yard * 0.32f))
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.32f, pt.y + yard * 0.68f))
                        drawCircle(color = lineCol, radius = padR, center = Offset(pt.x + yard * 0.68f, pt.y + yard * 0.68f))
                    }
                    val step = tileSize / 15f
                    for (i in 1..14) {
                        drawLine(lineCol, Offset(x + i * step, y), Offset(x + i * step, y + tileSize), strokeWidth = 1f)
                        drawLine(lineCol, Offset(x, y + i * step), Offset(x + tileSize, y + i * step), strokeWidth = 1f)
                    }
                }
            }
        }
        // Subtle Ambient Golden Floating Bokeh Sparkles
        val phase = driftState.value
        for (i in 0 until 10) {
            val sx = ((i * 79 + 13) % 100) / 100f
            val baseY = ((i * 41 + 7) % 100) / 100f
            val y = ((baseY - phase + 1f) % 1f) * size.height
            val x = sx * size.width + (sin(phase * 2.0 * PI + i * 1.1) * 14.dp.toPx()).toFloat()
            val rad = (2.5f + (i % 3) * 1.8f).dp.toPx()
            drawCircle(
                color = if (i % 3 == 0) Color(0x2AFDE047) else Color(0x1E93C5FD),
                radius = rad,
                center = Offset(x, y)
            )
        }
    }
}

/**
 * Bold arcade typography with clean dark outline & crisp readability.
 */
@Composable
fun OutlinedArcadeText(
    text: String,
    fontSize: TextUnit = 16.sp,
    color: Color = Color.White,
    outlineColor: Color = Color(0xFF070E22),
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
                drawStyle = Stroke(width = 5.5f, join = StrokeJoin.Round)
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
 * Modern Frosted-Glass Royal Top Header Bar with custom vector currency pills & clean 8dp rhythm.
 */
@Composable
fun ProfileAvatarImage(
    avatarImagePath: String,
    fallbackEmoji: String,
    bgHex: Long,
    emojiSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val bmp = remember(avatarImagePath) {
        if (avatarImagePath.isNotBlank()) {
            val f = File(avatarImagePath)
            if (f.exists()) try { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() } catch (_: Exception) { null } else null
        } else null
    }
    Box(
        modifier = modifier.background(
            Brush.radialGradient(listOf(Color(bgHex), Color(bgHex).copy(alpha = 0.72f)))
        ),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "Profile Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(fallbackEmoji, fontSize = emojiSize)
        }
    }
}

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
            .shadow(10.dp)
            .background(
                Brush.verticalGradient(listOf(LudoPalette.HeaderTop, LudoPalette.HeaderBottom))
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar + Level Badge + XP Bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(onClick = onProfileClick)
                    .padding(end = 6.dp)
            ) {
                Box {
                    ProfileAvatarImage(
                        avatarImagePath = profile.avatarImagePath,
                        fallbackEmoji = avatar.emoji,
                        bgHex = avatar.bgHex,
                        emojiSize = 23.sp,
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(6.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.2.dp, Color(frame.borderHex), RoundedCornerShape(12.dp))
                    )
                    // Online emerald pulse dot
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
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.CardGoldBottom))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${profile.level}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1E1B4B)
                        )
                    }
                    Spacer(Modifier.width(3.dp))
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF040D24))
                            .border(0.8.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(xpFraction)
                                .background(Brush.horizontalGradient(listOf(LudoPalette.CardGoldMid, LudoPalette.GoldGlow)))
                        )
                    }
                }
            }

            // Frosted Glass Settings Button
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B2259))
                    .border(1.dp, LudoPalette.GlassBorderSoft, RoundedCornerShape(10.dp))
                    .clickable(onClick = onSettingsClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(5.dp))

            // Frosted Glass Inbox Mail Button
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B2259))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onMailClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Mail,
                    contentDescription = "Mail",
                    tint = LudoPalette.GoldText,
                    modifier = Modifier.size(19.dp)
                )
                if (profile.unreadMailCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .align(Alignment.TopEnd)
                            .offset(x = 1.dp, y = (-1).dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("!", fontSize = 8.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            // Real Money ₹ Cash Wallet Pill (Luxury Emerald-Gold)
            Row(
                modifier = Modifier
                    .weight(0.98f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF064E3B), Color(0xFF047857))))
                    .border(1.5.dp, LudoPalette.GoldGlow.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onCashWalletClick)
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RoyalRupeeBadge(sizeDp = 17.dp)
                Text(
                    text = RmgWalletMath.formatInr(profile.totalCashInr),
                    color = LudoPalette.GoldGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Cash", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }

            Spacer(Modifier.width(5.dp))

            // Coins Pill
            CurrencyPill(
                amountText = formatCoins(profile.coins),
                onClick = onCoinsClick,
                modifier = Modifier.weight(1.02f),
                icon = { RoyalCoinBadge(sizeDp = 17.dp) }
            )

            Spacer(Modifier.width(5.dp))

            // Diamonds Pill
            CurrencyPill(
                amountText = formatCoins(profile.diamonds),
                onClick = onDiamondsClick,
                modifier = Modifier.weight(0.84f),
                icon = { RoyalDiamondBadge(sizeDp = 17.dp) }
            )
        }
        // Metallic Brushed Gold Accent Hairline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            LudoPalette.GoldDeep.copy(alpha = 0.4f),
                            LudoPalette.GoldBorder,
                            LudoPalette.GoldGlow,
                            LudoPalette.GoldBorder,
                            LudoPalette.GoldDeep.copy(alpha = 0.4f)
                        )
                    )
                )
        )
    }
}

@Composable
private fun CurrencyPill(
    amountText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1D4D), LudoPalette.DarkPillBg)))
            .border(1.2.dp, Color(0xFF3B6FD4).copy(alpha = 0.85f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        icon()
        Text(
            text = amountText,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add", tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Center 3D Luxury Hero Logo:
 * Radial ambient gold halo + 3D perspective glossy Ludo board + 4 glossy pawns + beveled 3D dice +
 * crimson-gold jeweled Crown + sculpted L-U-D-O discs!
 */
@Composable
fun LudoCrownHeroLogo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(136.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.56f

            // Ambient golden glow behind centerpiece
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0x3DFACC15), Color(0x163B82F6), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = 96.dp.toPx()
                ),
                radius = 96.dp.toPx(),
                center = Offset(cx, cy)
            )

            // 3D Perspective Board Shadow Lip
            val shadowBoard = Path().apply {
                moveTo(cx - 112.dp.toPx(), cy + 41.dp.toPx())
                lineTo(cx - 64.dp.toPx(), cy - 8.dp.toPx())
                lineTo(cx + 64.dp.toPx(), cy - 8.dp.toPx())
                lineTo(cx + 112.dp.toPx(), cy + 41.dp.toPx())
                close()
            }
            drawPath(shadowBoard, color = Color(0x99020617))

            // Perspective 3D Ludo Board underneath dice
            val boardPath = Path().apply {
                moveTo(cx - 110.dp.toPx(), cy + 36.dp.toPx())
                lineTo(cx - 64.dp.toPx(), cy - 12.dp.toPx())
                lineTo(cx + 64.dp.toPx(), cy - 12.dp.toPx())
                lineTo(cx + 110.dp.toPx(), cy + 36.dp.toPx())
                close()
            }
            drawPath(boardPath, brush = Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0A1D4D))))
            drawPath(boardPath, color = LudoPalette.GoldGlow, style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round))

            // 4 Quadrant patches on the perspective board
            val redQuad = Path().apply {
                moveTo(cx - 60.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx - 14.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx - 18.dp.toPx(), cy + 10.dp.toPx())
                lineTo(cx - 78.dp.toPx(), cy + 10.dp.toPx())
                close()
            }
            drawPath(redQuad, Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C))))

            val greenQuad = Path().apply {
                moveTo(cx + 14.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx + 60.dp.toPx(), cy - 9.dp.toPx())
                lineTo(cx + 78.dp.toPx(), cy + 10.dp.toPx())
                lineTo(cx + 18.dp.toPx(), cy + 10.dp.toPx())
                close()
            }
            drawPath(greenQuad, Brush.verticalGradient(listOf(Color(0xFF22C55E), Color(0xFF15803D))))

            val blueQuad = Path().apply {
                moveTo(cx - 82.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx - 18.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx - 22.dp.toPx(), cy + 34.dp.toPx())
                lineTo(cx - 104.dp.toPx(), cy + 34.dp.toPx())
                close()
            }
            drawPath(blueQuad, Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8))))

            val yellowQuad = Path().apply {
                moveTo(cx + 18.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx + 82.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx + 104.dp.toPx(), cy + 34.dp.toPx())
                lineTo(cx + 22.dp.toPx(), cy + 34.dp.toPx())
                close()
            }
            drawPath(yellowQuad, Brush.verticalGradient(listOf(Color(0xFFFDE047), Color(0xFFD97706))))

            // Back Red & Green Pawns
            drawHeroPawn(Offset(cx - 72.dp.toPx(), cy - 2.dp.toPx()), 14.dp.toPx(), Color(0xFFEF4444))
            drawHeroPawn(Offset(cx + 72.dp.toPx(), cy - 2.dp.toPx()), 14.dp.toPx(), Color(0xFF22C55E))

            // Front Large Blue & Yellow Pawns
            drawHeroPawn(Offset(cx - 104.dp.toPx(), cy + 28.dp.toPx()), 23.dp.toPx(), Color(0xFF38BDF8))
            drawHeroPawn(Offset(cx + 104.dp.toPx(), cy + 28.dp.toPx()), 23.dp.toPx(), Color(0xFFFACC15))

            // Central 3D Tilted White Dice with glossy sheen
            rotate(-14f, pivot = Offset(cx, cy + 4.dp.toPx())) {
                val ds = 44.dp.toPx()
                val dl = cx - ds / 2f
                val dt = cy - ds / 2f + 4.dp.toPx()
                drawRoundRect(
                    color = Color(0x88020617),
                    topLeft = Offset(dl + 5.dp.toPx(), dt + 7.dp.toPx()),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFFCBD5E1),
                    topLeft = Offset(dl + 3.dp.toPx(), dt + 4.dp.toPx()),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color.White, Color(0xFFF1F5F9), Color(0xFFCBD5E1))),
                    topLeft = Offset(dl, dt),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFF334155),
                    topLeft = Offset(dl, dt),
                    size = Size(ds, ds),
                    cornerRadius = CornerRadius(10.dp.toPx()),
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
                pips.forEach {
                    drawCircle(Color(0xFF0F172A), pipR, it)
                    drawCircle(Color.White.copy(alpha = 0.35f), pipR * 0.32f, Offset(it.x - pipR * 0.25f, it.y - pipR * 0.25f))
                }
            }

            // Jeweled Metallic Gold-Crimson Crown perched above the 'L' disc
            val bx = cx - 94.dp.toPx()
            val by = cy - 62.dp.toPx()
            val crownPath = Path().apply {
                moveTo(bx - 16.dp.toPx(), by + 12.dp.toPx())
                lineTo(bx - 22.dp.toPx(), by - 8.dp.toPx())
                lineTo(bx - 6.dp.toPx(), by + 2.dp.toPx())
                lineTo(bx + 2.dp.toPx(), by - 14.dp.toPx())
                lineTo(bx + 10.dp.toPx(), by + 2.dp.toPx())
                lineTo(bx + 22.dp.toPx(), by - 6.dp.toPx())
                lineTo(bx + 18.dp.toPx(), by + 12.dp.toPx())
                close()
            }
            rotate(-18f, pivot = Offset(bx, by + 4.dp.toPx())) {
                drawPath(crownPath, brush = Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFACC15), Color(0xFFDC2626))))
                drawPath(crownPath, color = Color(0xFF450A0A), style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
                drawCircle(Color(0xFF38BDF8), 2.4.dp.toPx(), Offset(bx + 2.dp.toPx(), by + 5.dp.toPx()))
            }
        }

        // 4 Sculpted White-Gold Discs with L - U - D - O letters + CROWN badge
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = (-36).dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(0.76f),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFDC2626), Color(0xFF991B1B))))
                        .border(1.dp, LudoPalette.GoldGlow, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                ) {
                    OutlinedArcadeText(
                        text = "CROWN",
                        fontSize = 13.sp,
                        color = LudoPalette.GoldGlow,
                        outlineColor = Color(0xFF3E0A0A)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val letters = listOf(
                    "L" to Color(0xFF2563EB),
                    "U" to Color(0xFFDC2626),
                    "D" to Color(0xFF16A34A),
                    "O" to Color(0xFFD97706)
                )
                letters.forEach { (ch, col) ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color.White, Color(0xFFF1F5F9), Color(0xFFCBD5E1))))
                            .border(2.2.dp, LudoPalette.GoldBorder, CircleShape),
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
    drawPath(bodyPath, brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.96f), color)))
    drawPath(bodyPath, color = Color(0xFF0F172A), style = Stroke(width = 2.dp.toPx()))
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.85f), color),
            center = Offset(baseCenter.x - radius * 0.22f, baseCenter.y - radius * 1.38f),
            radius = radius * 0.82f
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
 * Luxury 3D Glass-Bevel Mode Card with specular top gloss, raised 3D lip, optional animated shimmer
 * sweep (for flagship Cash Bet card), tactile spring press bounce, and live player pill!
 */
@Composable
fun LudoModeCard(
    title: String,
    subtitlePlayers: String? = null,
    showVoiceBadge: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTop: Color = LudoPalette.CardBlueTop,
    accentBottom: Color = LudoPalette.CardBlueBottom,
    labelBarTop: Color = LudoPalette.CardGoldTop,
    labelBarBottom: Color = LudoPalette.CardGoldBottom,
    shimmer: Boolean = false,
    iconContent: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "cardScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.scale(scale)
    ) {
        Box {
            // Outer 3D Depth Lip Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF78350F))
                    .padding(bottom = 3.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(15.dp))
                        .background(Brush.verticalGradient(listOf(labelBarTop, labelBarBottom)))
                        .border(
                            width = 2.dp,
                            brush = Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder, LudoPalette.GoldDeep)),
                            shape = RoundedCornerShape(15.dp)
                        )
                        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                ) {
                    // Upper Jewel-Glass Icon Bay with top specular highlight
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.28f)
                            .padding(start = 3.dp, end = 3.dp, top = 3.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 5.dp, bottomEnd = 5.dp))
                            .background(Brush.verticalGradient(listOf(accentTop, accentBottom))),
                        contentAlignment = Alignment.Center
                    ) {
                        // Top curved glass specular highlight
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.42f)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent))
                                )
                        )
                        iconContent()
                        if (shimmer) {
                            ShimmerSweepOverlay()
                        }
                    }
                    // Lower Metallic Gold Label Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.72f),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedArcadeText(
                            text = title,
                            fontSize = 13.sp,
                            color = Color.White,
                            outlineColor = Color(0xFF1F1102)
                        )
                    }
                }
            }

            if (showVoiceBadge) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-5).dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF3B82F6), Color(0xFF1E3A8A))))
                        .border(1.5.dp, LudoPalette.GoldGlow, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }

        if (subtitlePlayers != null) {
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99061334))
                    .border(0.8.dp, Color(0x444ADE80), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(LudoPalette.OnlineGreenDot)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = subtitlePlayers,
                    color = Color(0xFFD1FAE5),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ShimmerSweepOverlay() {
    val inf = rememberInfiniteTransition(label = "cardShimmer")
    val xFracState = inf.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "shimmerX"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val x = xFracState.value * size.width
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                start = Offset(x - size.width * 0.28f, 0f),
                end = Offset(x + size.width * 0.28f, size.height)
            )
        )
    }
}

/**
 * Modern Frosted-Glass Floating Royal Bottom Navigation Bar with crisp Rounded Vector Icons
 * & spring-animated active jewel pill!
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
            .shadow(16.dp)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0D255B), LudoPalette.NavBarBg))
            )
            .navigationBarsPadding()
    ) {
        // Metallic Top Rim Accent
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.8.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF1D4ED8),
                            LudoPalette.GoldBorder.copy(alpha = 0.85f),
                            Color(0xFF38BDF8),
                            LudoPalette.GoldBorder.copy(alpha = 0.85f),
                            Color(0xFF1D4ED8)
                        )
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val items = listOf(
                Triple(BottomTab.HOME, com.ludocrown.app.data.AppStrings.tr(language, "home"), Icons.Rounded.Home),
                Triple(BottomTab.EVENT, com.ludocrown.app.data.AppStrings.tr(language, "event"), Icons.Rounded.EmojiEvents),
                Triple(BottomTab.ADDA, com.ludocrown.app.data.AppStrings.tr(language, "adda"), Icons.Rounded.GraphicEq),
                Triple(BottomTab.INVENTORY, com.ludocrown.app.data.AppStrings.tr(language, "inventory"), Icons.Rounded.AutoAwesome),
                Triple(BottomTab.SOCIAL, com.ludocrown.app.data.AppStrings.tr(language, "social"), Icons.Rounded.Forum)
            )
            items.forEach { (tab, label, vecIcon) ->
                val active = tab == selectedTab
                val iconTint by animateColorAsState(
                    targetValue = if (active) LudoPalette.GoldGlow else Color(0xFF93C5FD),
                    label = "navTint"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (active) 1.12f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                    label = "navScale"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .then(
                            if (active) Modifier
                                .background(Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF12357A))))
                                .border(
                                    1.4.dp,
                                    Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder.copy(alpha = 0.6f))),
                                    RoundedCornerShape(14.dp)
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
                                .align(Alignment.TopEnd)
                                .padding(end = 4.dp, top = 2.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFEF4444))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("LIVE", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = vecIcon,
                            contentDescription = label,
                            tint = iconTint,
                            modifier = Modifier.size(23.dp).scale(iconScale)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = if (active) Color.White else Color(0xFFBFDBFE),
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Black else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Luxury Frosted Obsidian-Royal Modal Panel with double metallic gold rim, subtle glass top sheen,
 * sculpted crimson ribbon header, and accessible close badge.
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (ribbonRed) 18.dp else 0.dp)
                .shadow(18.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.ModalBgTop, LudoPalette.ModalBgBottom)))
                .border(
                    width = 2.2.dp,
                    brush = Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder, LudoPalette.GoldDeep)),
                    shape = RoundedCornerShape(20.dp)
                )
        ) {
            // Subtle Top Glass Reflection Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent)))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (title != null && !ribbonRed) {
                    OutlinedArcadeText(
                        text = title,
                        fontSize = 19.sp,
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
        }

        if (title != null && ribbonRed) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .shadow(8.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                    .border(1.8.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 7.dp)
            ) {
                OutlinedArcadeText(text = title, fontSize = 16.sp, color = LudoPalette.GoldGlow)
            }
        }

        if (onClose != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = if (ribbonRed) 6.dp else (-8).dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B))))
                    .border(2.dp, Color.White, CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}

/**
 * 3D Glossy Royal Sapphire Pill Button with top specular reflection, 3dp raised lip & tactile spring press.
 */
@Composable
fun RoyalBluePillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 550f),
        label = "blueBtnScale"
    )
    Box(
        modifier = modifier
            .scale(scale)
            .height(48.dp)
            .shadow(if (enabled) 8.dp else 2.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(if (enabled) LudoPalette.PillBlueLip else Color(0xFF1E293B))
            .padding(bottom = if (enabled) 3.dp else 0.dp)
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.verticalGradient(
                        if (enabled) listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)
                        else listOf(Color(0xFF475569), Color(0xFF334155))
                    )
                )
                .border(
                    width = 1.8.dp,
                    brush = Brush.verticalGradient(
                        if (enabled) listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder)
                        else listOf(Color(0xFF64748B), Color(0xFF475569))
                    ),
                    shape = RoundedCornerShape(22.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (enabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.45f)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent)))
                )
            }
            OutlinedArcadeText(
                text = text,
                fontSize = 15.sp,
                color = if (enabled) Color.White else Color(0xFFCBD5E1),
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }
    }
}

/**
 * 3D Glossy Emerald Pill Button with top specular reflection, 3dp raised lip & tactile spring press.
 */
@Composable
fun RoyalGreenPillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 550f),
        label = "greenBtnScale"
    )
    Box(
        modifier = modifier
            .scale(scale)
            .height(46.dp)
            .shadow(if (enabled) 8.dp else 2.dp, RoundedCornerShape(23.dp))
            .clip(RoundedCornerShape(23.dp))
            .background(if (enabled) LudoPalette.PillGreenLip else Color(0xFF1E293B))
            .padding(bottom = if (enabled) 3.dp else 0.dp)
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(21.dp))
                .background(
                    Brush.verticalGradient(
                        if (enabled) listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenMid, LudoPalette.PillGreenBottom)
                        else listOf(Color(0xFF475569), Color(0xFF334155))
                    )
                )
                .border(
                    width = 1.6.dp,
                    color = if (enabled) Color(0xFFBBF7D0) else Color(0xFF64748B),
                    shape = RoundedCornerShape(21.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (enabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.45f)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)))
                )
            }
            OutlinedArcadeText(
                text = text,
                fontSize = 14.sp,
                color = if (enabled) Color.White else Color(0xFFCBD5E1),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

/**
 * 48x48dp Sculpted 3D Back Button with rounded vector arrow & spring press.
 */
@Composable
fun GoldBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 550f),
        label = "backScale"
    )
    Box(
        modifier = modifier
            .scale(scale)
            .size(48.dp)
            .shadow(8.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(LudoPalette.PillBlueLip)
            .padding(bottom = 3.dp)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)))
                .border(2.dp, Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder)), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = LudoPalette.GoldGlow,
                modifier = Modifier.size(26.dp)
            )
        }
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
        val cr = CornerRadius(w * 0.22f, h * 0.22f)
        rotate(rotationDeg) {
            // Soft cast shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.38f),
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
            // Main 3D Top Face
            drawRoundRect(
                color = Color(skin.bodyColor),
                topLeft = Offset(w * 0.02f, h * 0.02f),
                size = Size(w * 0.86f, h * 0.86f),
                cornerRadius = cr
            )
            // Specular gloss highlight along top edge
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.42f), Color.Transparent)
                ),
                topLeft = Offset(w * 0.06f, h * 0.05f),
                size = Size(w * 0.78f, h * 0.30f),
                cornerRadius = CornerRadius(w * 0.15f, h * 0.15f)
            )
            // Crisp Rim Stroke
            drawRoundRect(
                color = Color(skin.rimColor),
                topLeft = Offset(w * 0.02f, h * 0.02f),
                size = Size(w * 0.86f, h * 0.86f),
                cornerRadius = cr,
                style = Stroke(width = w * 0.045f)
            )
            // Pips with inset specular highlight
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
                    color = Color.White.copy(alpha = 0.36f),
                    radius = r * 0.34f,
                    center = Offset(px - r * 0.25f, py - r * 0.25f)
                )
            }
        }
    }
}

/**
 * Draws any of the 6 custom Token Pawn shapes with enhanced 3D specular gloss, drop shadow,
 * and multi-ring golden legal-move halo.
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
            brush = Brush.radialGradient(
                listOf(Color(0x88FFE57F), Color(0x33FACC15), Color.Transparent),
                center = center,
                radius = radius * 1.75f
            ),
            radius = radius * 1.75f,
            center = center
        )
        drawCircle(
            color = Color.White,
            radius = radius * 1.24f,
            center = center,
            style = Stroke(width = radius * 0.20f)
        )
    }

    // Soft Ground Shadow
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.44f), Color.Transparent),
            center = Offset(center.x, center.y + radius * 0.32f),
            radius = radius * 1.05f
        ),
        radius = radius * 1.05f,
        center = Offset(center.x, center.y + radius * 0.32f)
    )

    when (shapeKey) {
        "star" -> {
            drawCircle(color = color.dark, radius = radius * 0.95f, center = center)
            drawCircle(
                brush = Brush.radialGradient(listOf(color.light, color.primary), Offset(center.x - radius * 0.2f, center.y - radius * 0.2f), radius),
                radius = radius * 0.80f,
                center = center
            )
            drawStarPath(center, radius * 0.52f, Color.White)
            drawCircle(color = Color(0xFF0F172A), radius = radius * 0.95f, center = center, style = Stroke(width = radius * 0.14f))
        }
        "hammer" -> {
            drawRect(
                color = Color(0xFF94A3B8),
                topLeft = Offset(center.x - radius * 0.2f, center.y - radius * 0.1f),
                size = Size(radius * 0.4f, radius * 0.95f)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(color.light, color.primary, color.dark)),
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
            val cone = Path().apply {
                moveTo(center.x - radius * 0.85f, center.y - radius * 0.7f)
                lineTo(center.x + radius * 0.85f, center.y - radius * 0.7f)
                lineTo(center.x, center.y + radius * 0.95f)
                close()
            }
            drawPath(cone, Brush.verticalGradient(listOf(color.light, color.primary, color.dark)))
            drawPath(cone, Color.White, style = Stroke(width = radius * 0.14f))
            drawLine(Color.White, Offset(center.x - radius * 0.55f, center.y - radius * 0.2f), Offset(center.x + radius * 0.55f, center.y - radius * 0.2f), strokeWidth = radius * 0.14f)
        }
        "knight" -> {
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
            drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFACC15), Color(0xFFD97706))))
            drawPath(crown, Color(0xFF451A03), style = Stroke(width = radius * 0.12f))
        }
        else -> {
            // Iconic Ludo Crown Glossy 3D Teardrop Map-Pin Token
            drawCircle(color = color.dark, radius = radius * 0.82f, center = Offset(center.x, center.y + radius * 0.14f))
            val pinPath = Path().apply {
                moveTo(center.x, center.y + radius * 0.76f)
                cubicTo(
                    center.x - radius * 1.06f, center.y - radius * 0.15f,
                    center.x - radius * 0.96f, center.y - radius * 1.26f,
                    center.x, center.y - radius * 1.26f
                )
                cubicTo(
                    center.x + radius * 0.96f, center.y - radius * 1.26f,
                    center.x + radius * 1.06f, center.y - radius * 0.15f,
                    center.x, center.y + radius * 0.76f
                )
                close()
            }
            drawPath(pinPath, Brush.verticalGradient(listOf(Color.White, Color(0xFFE2E8F0))))
            drawPath(pinPath, Color(0xFF0F172A), style = Stroke(width = radius * 0.15f))
            // Inner colored glossy gem
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.light, color.primary, color.dark),
                    center = Offset(center.x - radius * 0.18f, center.y - radius * 0.58f),
                    radius = radius * 0.72f
                ),
                radius = radius * 0.49f,
                center = Offset(center.x, center.y - radius * 0.42f)
            )
            // Specular highlight glint on gem
            drawCircle(
                color = Color.White.copy(alpha = 0.72f),
                radius = radius * 0.15f,
                center = Offset(center.x - radius * 0.16f, center.y - radius * 0.58f)
            )
            drawCircle(
                color = Color(0xFF0F172A),
                radius = radius * 0.49f,
                center = Offset(center.x, center.y - radius * 0.42f),
                style = Stroke(width = radius * 0.09f)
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
