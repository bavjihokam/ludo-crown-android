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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Royal Luxury Events Arena (v7.6.0):
 * - Season 29 Hero Banner with live XP progress bar & Tier tracker
 * - 2-Column Interactive Feature Cards (Daily Goals + 7-Day Streak Bonus)
 * - Lucky Royal Spin Banner + LED-rimmed Arcade Spin Wheel
 * - Treasure Calendar Grid for 7-Day Bonus + Visual Progress Bars for Missions & Season Tiers
 */
@Composable
fun EventsTabScreen(
    profile: PlayerProfile,
    dailyGoals: List<DailyGoal>,
    seasonTiers: List<SeasonTier>,
    canClaimDailyBonus: Boolean,
    sound: SoundEngine,
    initialSubView: String = "hub",
    onClaimGoal: (DailyGoal) -> Unit,
    onClaimSeasonTier: (SeasonTier) -> Unit,
    onClaimDailyBonus: () -> Unit,
    onOpenSpinWheel: () -> Unit
) {
    var activeSubView by remember(initialSubView) { mutableStateOf(initialSubView) } // hub | season | goals | bonus

    val unlockedTiers = seasonTiers.count { profile.seasonXp >= it.xpRequired }
    val nextTier = seasonTiers.firstOrNull { profile.seasonXp < it.xpRequired }
    val seasonProgress = if (nextTier != null && nextTier.xpRequired > 0) {
        (profile.seasonXp.toFloat() / nextTier.xpRequired.toFloat()).coerceIn(0f, 1f)
    } else 1f
    val readyGoals = dailyGoals.count { !it.claimed && it.progress >= it.target }
    val doneGoals = dailyGoals.count { it.claimed || it.progress >= it.target }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Exact Ludo King Festive EVENT Ribbon Crest (only on Hub view — no duplicate header in sub-views!)
        if (activeSubView == "hub") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🎺🎲💎🪙🎺", fontSize = 20.sp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                        .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 42.dp, vertical = 5.dp)
                ) {
                    OutlinedArcadeText("EVENT", fontSize = 20.sp, color = Color.White)
                }
            }
        }

        when (activeSubView) {
            "hub" -> {
                // HERO CARD 1: SEASON 29 ROYAL PASS
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1E3A8A), Color(0xFF312E81), Color(0xFF581C87))
                            )
                        )
                        .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(20.dp))
                        .clickable {
                            sound.playButtonClick()
                            activeSubView = "season"
                        }
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFD97706))))
                                        .border(2.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🛡️", fontSize = 26.sp)
                                }
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFFACC15))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text("LIVE SEASON PASS", color = Color(0xFF451A03), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    OutlinedArcadeText("SEASON 29", fontSize = 20.sp, color = Color.White)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text("OPEN", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }

                        // Visual XP Progress Bar
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "Tier $unlockedTiers / ${seasonTiers.size} Unlocked",
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (nextTier != null) "${profile.seasonXp} / ${nextTier.xpRequired} XP" else "MAX TIER 👑",
                                    color = LudoPalette.GoldText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF0A1433))
                                    .border(1.dp, Color(0xFF475569), RoundedCornerShape(5.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(seasonProgress.coerceAtLeast(0.06f))
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFFDE047))))
                                )
                            }
                        }
                    }
                }

                // 2-COLUMN FEATURE TILES: DAILY GOALS & 7-DAY BONUS
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Daily Goals Tile
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(176.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0A1D4D))))
                            .border(1.8.dp, if (readyGoals > 0) Color(0xFF4ADE80) else LudoPalette.GoldBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                sound.playButtonClick()
                                activeSubView = "goals"
                            }
                            .padding(12.dp)
                    ) {
                        if (readyGoals > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFF16A34A))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("$readyGoals READY", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.5.dp, Color(0xFF60A5FA), CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Text("🎯", fontSize = 26.sp) }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                OutlinedArcadeText("DAILY GOALS", fontSize = 14.sp, color = LudoPalette.GoldText)
                                Text(
                                    "$doneGoals / ${dailyGoals.size} Missions",
                                    color = Color(0xFFBAE6FD),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)))
                                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (readyGoals > 0) "CLAIM NOW" else "OPEN", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }

                    // 7-Day Daily Bonus Tile
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(176.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFB45309), Color(0xFF581C87))))
                            .border(1.8.dp, if (canClaimDailyBonus) LudoPalette.GoldGlow else LudoPalette.GoldBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                sound.playButtonClick()
                                activeSubView = "bonus"
                            }
                            .padding(12.dp)
                    ) {
                        if (canClaimDailyBonus) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFDC2626))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("GIFT!", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.5.dp, LudoPalette.GoldGlow, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Text("📅", fontSize = 26.sp) }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                OutlinedArcadeText("DAILY BONUS", fontSize = 14.sp, color = LudoPalette.GoldText)
                                Text(
                                    "Day ${profile.dailyBonusDay}/7 • 5K 🪙",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (canClaimDailyBonus) Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom))
                                        else Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom))
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (canClaimDailyBonus) "CLAIM" else "CALENDAR", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // ROYAL LUCKY SPIN WHEEL BANNER
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF065F46), Color(0xFF0F766E), Color(0xFF1E3A8A))))
                        .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(20.dp))
                        .clickable {
                            sound.playButtonClick()
                            onOpenSpinWheel()
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.28f))
                                .border(2.dp, LudoPalette.GoldGlow, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🎡", fontSize = 30.sp)
                        }
                        Column {
                            OutlinedArcadeText("ROYAL SPIN WHEEL", fontSize = 16.sp, color = LudoPalette.GoldText)
                            Text(
                                "${profile.freeSpinsLeft} free spins ready • Win Coins & 💎",
                                color = Color(0xFFD1FAE5),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom)))
                            .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("SPIN", color = Color(0xFF451A03), fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }

            "season" -> {
                val claimableTiers = seasonTiers.filter { !it.claimed && profile.seasonXp >= it.xpRequired }
                // Clean Single Season 29 Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GoldBackButton(onClick = { activeSubView = "hub" })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("🛡️", fontSize = 20.sp)
                        OutlinedArcadeText("SEASON 29 PASS", fontSize = 18.sp, color = LudoPalette.GoldText)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E3A8A))
                            .border(1.2.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("⚡ ${profile.seasonXp} XP", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }

                // Compact Sleek Season Progress Banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF312E81), Color(0xFF581C87), Color(0xFF78350F))))
                        .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "TIER $unlockedTiers OF ${seasonTiers.size} UNLOCKED",
                                color = Color(0xFFFEF08A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                if (nextTier != null) "Next Reward: ${nextTier.rewardLabel} (${nextTier.xpRequired} XP)" else "👑 All 15 Tiers Completed!",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (profile.kingPassActive) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF16A34A))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) { Text("👑 VIP", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF06112E))
                            .border(1.dp, Color(0xFF475569), RoundedCornerShape(5.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(seasonProgress.coerceAtLeast(0.05f))
                                .clip(RoundedCornerShape(5.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFFDE047))))
                        )
                    }

                    if (claimableTiers.isNotEmpty()) {
                        RoyalGreenPillButton(
                            text = "🎁 CLAIM ALL READY (${claimableTiers.size})",
                            onClick = { claimableTiers.forEach { onClaimSeasonTier(it) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Dual-Track Battle Pass Column Header: FREE | TIER | ROYAL VIP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A1D4D))
                        .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(vertical = 6.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🎁 FREE TRACK",
                        color = Color(0xFF93C5FD),
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "TIER",
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(48.dp)
                    )
                    Text(
                        "👑 ROYAL VIP",
                        color = Color(0xFFFDE047),
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 15 Connected Dual-Track Battle Pass Milestone Rows
                seasonTiers.forEach { tier ->
                    val unlocked = profile.seasonXp >= tier.xpRequired
                    val vipBonusLabel = when {
                        tier.tier % 5 == 0 -> "+${tier.tier * 10} 💎 VIP"
                        tier.tier % 2 == 0 -> "+${tier.tier * 250} 🪙"
                        else -> "2x XP Boost"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Left: FREE TRACK CARD
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        tier.claimed -> Color(0xFF064E3B)
                                        unlocked -> Color(0xFF1D4ED8)
                                        else -> Color(0xFF0B1C45)
                                    }
                                )
                                .border(
                                    if (unlocked && !tier.claimed) 1.8.dp else 1.dp,
                                    when {
                                        tier.claimed -> Color(0xFF4ADE80)
                                        unlocked -> LudoPalette.GoldGlow
                                        else -> Color(0xFF334155)
                                    },
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = unlocked && !tier.claimed) { onClaimSeasonTier(tier) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                tier.rewardLabel,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            when {
                                tier.claimed -> Text("✅ CLAIMED", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 10.sp)
                                unlocked -> Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                                        .padding(horizontal = 12.dp, vertical = 3.dp)
                                ) { Text("CLAIM", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                                else -> Text("🔒 ${tier.xpRequired} XP", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                            }
                        }

                        // Center: Connected Tier Milestone Pillar
                        Box(
                            modifier = Modifier.width(44.dp).fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(if (unlocked) LudoPalette.GoldGlow else Color(0xFF334155))
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            tier.claimed -> Color(0xFF16A34A)
                                            unlocked -> LudoPalette.CardGoldTop
                                            else -> Color(0xFF1E293B)
                                        }
                                    )
                                    .border(2.dp, if (unlocked || tier.claimed) Color.White else Color(0xFF475569), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${tier.tier}",
                                    color = if (unlocked && !tier.claimed) Color(0xFF451A03) else Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        // Right: ROYAL VIP BONUS CARD
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (profile.kingPassActive && unlocked) Color(0xFF581C87)
                                    else Color(0xFF1F1235)
                                )
                                .border(
                                    1.2.dp,
                                    if (profile.kingPassActive && unlocked) LudoPalette.GoldGlow else Color(0xFF6B21A8).copy(alpha = 0.7f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                vipBonusLabel,
                                color = Color(0xFFFEF08A),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (profile.kingPassActive && tier.claimed) "✅ VIP" else if (profile.kingPassActive && unlocked) "👑 ACTIVE" else "👑 VIP PASS",
                                color = if (profile.kingPassActive) Color(0xFF4ADE80) else Color(0xFFC084FC),
                                fontWeight = FontWeight.Black,
                                fontSize = 9.5.sp
                            )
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
                dailyGoals.forEach { g ->
                    val ready = !g.claimed && g.progress >= g.target
                    val pct = (g.progress.toFloat() / g.target.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (g.claimed) Color(0xFF0A2B22) else Color(0xFF0E255C))
                            .border(
                                1.5.dp,
                                if (ready) Color(0xFF4ADE80) else if (g.claimed) Color(0xFF15803D) else Color(0xFF3B82F6),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(g.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Text("Reward: +${formatCoins(g.rewardCoins)} 🪙", color = LudoPalette.GoldText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            when {
                                g.claimed -> Text("✅ DONE", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                                ready -> RoyalGreenPillButton("CLAIM", { onClaimGoal(g) })
                                else -> Text("${g.progress}/${g.target}", color = Color(0xFF93C5FD), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF06112E))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(pct.coerceAtLeast(0.04f))
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (ready || g.claimed) Brush.horizontalGradient(listOf(Color(0xFF22C55E), Color(0xFF4ADE80)))
                                        else Brush.horizontalGradient(listOf(Color(0xFF3B82F6), Color(0xFF38BDF8)))
                                    )
                            )
                        }
                    }
                }
            }

            "bonus" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = { activeSubView = "hub" })
                    OutlinedArcadeText("7-DAY TREASURE", fontSize = 18.sp, color = LudoPalette.GoldText)
                    Spacer(Modifier.width(40.dp))
                }

                // 3x2 Treasure Calendar Grid for Days 1..6
                val firstSix = GameCatalog.dailyBonusRewards.take(6)
                firstSix.chunked(3).forEachIndexed { rowIdx, chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chunk.forEachIndexed { colIdx, reward ->
                            val day = rowIdx * 3 + colIdx + 1
                            val isCurrent = day == profile.dailyBonusDay
                            val passed = day < profile.dailyBonusDay
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        when {
                                            isCurrent -> Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF1E3A8A)))
                                            passed -> Brush.verticalGradient(listOf(Color(0xFF14532D), Color(0xFF064E3B)))
                                            else -> Brush.verticalGradient(listOf(Color(0xFF0E204D), Color(0xFF071330)))
                                        }
                                    )
                                    .border(
                                        if (isCurrent) 2.2.dp else 1.2.dp,
                                        if (isCurrent) LudoPalette.GoldGlow else if (passed) Color(0xFF4ADE80) else Color(0xFF334155),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("DAY $day", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                Text(if (passed) "✅" else if (isCurrent) "🎁" else "🪙", fontSize = 26.sp)
                                Text(
                                    "+${formatCoins(reward)}",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Grand Day 7 Mega Jackpot Banner Card
                val day7Reward = GameCatalog.dailyBonusRewards.getOrNull(6) ?: 5000
                val isDay7 = profile.dailyBonusDay == 7
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFB45309), Color(0xFFD97706), Color(0xFF92400E))))
                        .border(2.2.dp, if (isDay7) Color.White else LudoPalette.GoldGlow, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("👑", fontSize = 34.sp)
                        Column {
                            Text("DAY 7 MEGA JACKPOT", color = Color(0xFFFEF08A), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            OutlinedArcadeText("+${formatCoins(day7Reward)} 🪙", fontSize = 20.sp, color = Color.White)
                        }
                    }
                    Text(
                        if (isDay7 && canClaimDailyBonus) "🎁 READY!" else if (isDay7) "✅ DONE" else "🔒",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                }

                RoyalGreenPillButton(
                    text = if (canClaimDailyBonus) "🎁 CLAIM DAY ${profile.dailyBonusDay} BONUS" else "✅ ALREADY CLAIMED TODAY",
                    enabled = canClaimDailyBonus,
                    onClick = onClaimDailyBonus,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Interactive Physics-Animated 8-Slice Royal Spin Wheel Modal with LED Rim Bulbs!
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

    // Physics-synced wooden peg click on EVERY slice boundary crossed while spinning!
    val currentSliceIndex by remember {
        derivedStateOf { (rotation.value / (360f / slices.size)).toInt() }
    }
    LaunchedEffect(currentSliceIndex, spinning) {
        if (spinning) {
            sound.playSpinTick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "🎡 LUCKY SPIN WHEEL",
            ribbonRed = true,
            onClose = if (!spinning) onDismiss else null,
            modifier = Modifier.padding(18.dp)
        ) {
            Text("🔻", fontSize = 26.sp)
            Box(contentAlignment = Alignment.Center) {
                Canvas(
                    modifier = Modifier
                        .size(248.dp)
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
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = size.width / 2f - 10.dp.toPx()

                    slices.forEachIndexed { idx, (label, _) ->
                        val start = idx * sweep - 90f
                        drawArc(
                            color = colors[idx % colors.size],
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(cx - radius, cy - radius),
                            size = Size(radius * 2f, radius * 2f)
                        )
                        val midAngle = Math.toRadians((start + sweep / 2.0))
                        val tx = cx + (radius * 0.64f * cos(midAngle)).toFloat()
                        val ty = cy + (radius * 0.64f * sin(midAngle)).toFloat() + 10f
                        drawContext.canvas.nativeCanvas.drawText(label, tx, ty, paint)
                    }

                    // Thick Royal Gold Rim
                    drawCircle(LudoPalette.GoldBorder, radius + 4.dp.toPx(), style = Stroke(width = 10.dp.toPx()))

                    // 16 Glowing Arcade LED Bulbs around the Rim
                    for (b in 0 until 16) {
                        val a = Math.toRadians(b * 22.5)
                        val bx = cx + ((radius + 4.dp.toPx()) * cos(a)).toFloat()
                        val by = cy + ((radius + 4.dp.toPx()) * sin(a)).toFloat()
                        val bulbColor = if (b % 2 == 0) Color(0xFFFEF08A) else Color.White
                        drawCircle(bulbColor, 3.2.dp.toPx(), center = Offset(bx, by))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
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
                modifier = Modifier.fillMaxWidth(0.84f)
            )
        }
    }
}
