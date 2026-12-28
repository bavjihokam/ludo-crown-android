package com.ludocrown.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Exact Ludo King EVENT Tab (`03_tab_event.png`):
 * - EVENT crimson ribbon header
 * - SEASON 29 card -> expands 15-tier Season Pass reward track
 * - DAILY GOALS card -> live auto-tracked daily missions
 * - DAILY BONUS card -> 7-day escalating streak calendar
 */
@Composable
fun EventsTabScreen(
    profile: PlayerProfile,
    dailyGoals: List<DailyGoal>,
    seasonTiers: List<SeasonTier>,
    canClaimDailyBonus: Boolean,
    sound: SoundEngine,
    onClaimGoal: (DailyGoal) -> Unit,
    onClaimSeasonTier: (SeasonTier) -> Unit,
    onClaimDailyBonus: () -> Unit,
    onOpenSpinWheel: () -> Unit
) {
    var activeSubView by remember { mutableStateOf("hub") } // hub | season | goals | bonus

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // EVENT Crimson Ribbon Header
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 36.dp, vertical = 6.dp)
        ) {
            OutlinedArcadeText("🎉 EVENT 🎉", fontSize = 20.sp, color = Color.White)
        }

        Spacer(Modifier.height(14.dp))

        when (activeSubView) {
            "hub" -> {
                // Card 1: SEASON 29
                EventBannerCard(
                    badgeEmoji = "🛡️",
                    title = "SEASON 29",
                    subtitle = "XP: ${profile.seasonXp} • Get exclusive rewards",
                    bgColors = listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8)),
                    buttonLabel = "OPEN",
                    onClick = {
                        sound.playButtonClick()
                        activeSubView = "season"
                    }
                )
                Spacer(Modifier.height(12.dp))

                // Card 2: DAILY GOALS
                val readyGoals = dailyGoals.count { !it.claimed && it.progress >= it.target }
                EventBannerCard(
                    badgeEmoji = "🎯",
                    title = "DAILY GOALS",
                    subtitle = if (readyGoals > 0) "$readyGoals rewards ready to claim!" else "Complete missions for free coins",
                    bgColors = listOf(Color(0xFF2563EB), Color(0xFF1E3A8A)),
                    buttonLabel = "OPEN",
                    onClick = {
                        sound.playButtonClick()
                        activeSubView = "goals"
                    }
                )
                Spacer(Modifier.height(12.dp))

                // Card 3: DAILY BONUS
                EventBannerCard(
                    badgeEmoji = "📅",
                    title = "DAILY BONUS",
                    subtitle = "Day ${profile.dailyBonusDay} of 7 • Up to 5,000 🪙",
                    bgColors = listOf(Color(0xFFF59E0B), Color(0xFF7E22CE)),
                    buttonLabel = if (canClaimDailyBonus) "CLAIM" else "OPEN",
                    onClick = {
                        sound.playButtonClick()
                        activeSubView = "bonus"
                    }
                )
                Spacer(Modifier.height(12.dp))

                // Card 4: LUCKY SPIN WHEEL
                EventBannerCard(
                    badgeEmoji = "🎡",
                    title = "ROYAL SPIN",
                    subtitle = "${profile.freeSpinsLeft} free spins ready today!",
                    bgColors = listOf(Color(0xFF16A34A), Color(0xFF065F46)),
                    buttonLabel = "SPIN",
                    onClick = {
                        sound.playButtonClick()
                        onOpenSpinWheel()
                    }
                )
            }

            "season" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = { activeSubView = "hub" })
                    OutlinedArcadeText("SEASON 29 PASS", fontSize = 18.sp, color = LudoPalette.GoldText)
                    Text("XP ${profile.seasonXp}", color = Color(0xFFBAE6FD), fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(10.dp))
                seasonTiers.forEach { tier ->
                    val unlocked = profile.seasonXp >= tier.xpRequired
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (unlocked) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                            .border(1.5.dp, if (unlocked) LudoPalette.GoldBorder else Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("TIER ${tier.tier}  (${tier.xpRequired} XP)", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                            Text(tier.rewardLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        when {
                            tier.claimed -> Text("✅ CLAIMED", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            unlocked -> RoyalGreenPillButton("CLAIM", { onClaimSeasonTier(tier) })
                            else -> Text("🔒", fontSize = 18.sp)
                        }
                    }
                }
            }

            "goals" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = { activeSubView = "hub" })
                    OutlinedArcadeText("DAILY GOALS", fontSize = 18.sp, color = LudoPalette.GoldText)
                    Spacer(Modifier.width(40.dp))
                }
                Spacer(Modifier.height(10.dp))
                dailyGoals.forEach { g ->
                    val ready = !g.claimed && g.progress >= g.target
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E2C6C))
                            .border(1.5.dp, if (ready) LudoPalette.GoldGlow else Color(0xFF3B82F6), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Text("Progress: ${g.progress} / ${g.target}  •  +${g.rewardCoins} 🪙", color = LudoPalette.GoldText, fontSize = 12.sp)
                        }
                        when {
                            g.claimed -> Text("✅ DONE", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            ready -> RoyalGreenPillButton("CLAIM", { onClaimGoal(g) })
                            else -> Text("${(g.progress * 100 / g.target)}%", color = Color(0xFF93C5FD), fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            "bonus" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = { activeSubView = "hub" })
                    OutlinedArcadeText("7-DAY DAILY BONUS", fontSize = 18.sp, color = LudoPalette.GoldText)
                    Spacer(Modifier.width(40.dp))
                }
                Spacer(Modifier.height(12.dp))
                RoyalModalPanel(title = "LOGIN STREAK REWARDS") {
                    GameCatalog.dailyBonusRewards.forEachIndexed { idx, reward ->
                        val day = idx + 1
                        val isCurrent = day == profile.dailyBonusDay
                        val passed = day < profile.dailyBonusDay
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isCurrent -> Color(0xFF1D4ED8)
                                        passed -> Color(0xFF14532D)
                                        else -> Color(0xFF0A1D4D)
                                    }
                                )
                                .border(1.5.dp, if (isCurrent) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("DAY $day", color = LudoPalette.GoldText, fontWeight = FontWeight.Black)
                            Text("+${formatCoins(reward)} 🪙", color = Color.White, fontWeight = FontWeight.ExtraBold)
                            Text(
                                when {
                                    passed -> "✅"
                                    isCurrent && canClaimDailyBonus -> "🎁 READY"
                                    isCurrent -> "DONE TODAY"
                                    else -> "🔒"
                                },
                                color = Color(0xFFBBF7D0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    RoyalGreenPillButton(
                        text = if (canClaimDailyBonus) "🎁 CLAIM DAY ${profile.dailyBonusDay} BONUS" else "✅ ALREADY CLAIMED TODAY",
                        enabled = canClaimDailyBonus,
                        onClick = onClaimDailyBonus,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun EventBannerCard(
    badgeEmoji: String,
    title: String,
    subtitle: String,
    bgColors: List<Color>,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(bgColors))
            .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, LudoPalette.GoldGlow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(badgeEmoji, fontSize = 30.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                OutlinedArcadeText(title, fontSize = 18.sp, color = LudoPalette.GoldText)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(8.dp))
        RoyalGreenPillButton(text = buttonLabel, onClick = onClick)
    }
}

/**
 * Interactive Physics-Animated 8-Slice Royal Spin Wheel Modal!
 */
@Composable
fun SpinWheelModal(
    freeSpinsLeft: Int,
    sound: SoundEngine,
    onConsumeSpin: () -> Boolean,
    onRewardWon: (coins: Int, diamonds: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var winLabel by remember { mutableStateOf("Tap SPIN for free Coins & Diamonds!") }
    val slices = GameCatalog.spinSlices

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "🎡 LUCKY SPIN WHEEL",
            ribbonRed = true,
            onClose = if (!spinning) onDismiss else null,
            modifier = Modifier.padding(18.dp)
        ) {
            // Pointer Triangle at Top
            Text("🔻", fontSize = 26.sp)
            Box(contentAlignment = Alignment.Center) {
                Canvas(
                    modifier = Modifier
                        .size(236.dp)
                        .rotate(rotation.value)
                ) {
                    val sweep = 360f / slices.size
                    val colors = listOf(
                        Color(0xFF1D4ED8), Color(0xFFF59E0B),
                        Color(0xFFDC2626), Color(0xFF16A34A),
                        Color(0xFF7E22CE), Color(0xFF0284C7),
                        Color(0xFFD97706), Color(0xFFBE123C)
                    )
                    val paint = android.graphics.Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 28f
                        isFakeBoldText = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                    }
                    slices.forEachIndexed { idx, (label, _) ->
                        val start = idx * sweep - 90f
                        drawArc(
                            color = colors[idx % colors.size],
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = true,
                            size = Size(size.width, size.height)
                        )
                        val midAngle = Math.toRadians((start + sweep / 2.0))
                        val tx = size.width / 2f + (size.width * 0.32f * cos(midAngle)).toFloat()
                        val ty = size.height / 2f + (size.height * 0.32f * sin(midAngle)).toFloat() + 10f
                        drawContext.canvas.nativeCanvas.drawText(label, tx, ty, paint)
                    }
                    drawCircle(LudoPalette.GoldBorder, size.width / 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8.dp.toPx()))
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom)))
                        .border(3.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("SPIN", color = Color(0xFF451A03), fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(winLabel, color = LudoPalette.GoldText, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))

            RoyalGreenPillButton(
                text = if (spinning) "SPINNING..." else "🎰 SPIN FREE ($freeSpinsLeft left)",
                enabled = !spinning && freeSpinsLeft > 0,
                onClick = {
                    if (spinning || !onConsumeSpin()) return@RoyalGreenPillButton
                    spinning = true
                    scope.launch {
                        sound.playSpinTick()
                        val chosenIdx = Random.nextInt(slices.size)
                        val sweep = 360f / slices.size
                        // Land chosen slice cleanly under top pointer
                        val targetMod = (360f - (chosenIdx * sweep + sweep / 2f)) % 360f
                        val targetAngle = rotation.value + 1440f + ((targetMod - rotation.value % 360f + 360f) % 360f)
                        rotation.animateTo(
                            targetValue = targetAngle,
                            animationSpec = tween(durationMillis = 3200, easing = FastOutSlowInEasing)
                        )
                        val (label, rawVal) = slices[chosenIdx]
                        sound.playCoinReward()
                        if (rawVal > 0) {
                            onRewardWon(rawVal, 0)
                            winLabel = "🎉 YOU WON $label!"
                        } else {
                            onRewardWon(0, -rawVal)
                            winLabel = "💎 JACKPOT! YOU WON $label!"
                        }
                        spinning = false
                    }
                },
                modifier = Modifier.fillMaxWidth(0.8f)
            )
        }
    }
}
