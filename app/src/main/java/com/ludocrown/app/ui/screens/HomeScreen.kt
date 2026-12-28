package com.ludocrown.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.AdminLiveConfig
import com.ludocrown.app.data.AppStrings
import com.ludocrown.app.data.LiveLobbyCounts
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.data.RmgWalletMath
import com.ludocrown.app.ui.components.LudoCrownHeroLogo
import com.ludocrown.app.ui.components.LudoModeCard
import com.ludocrown.app.ui.components.OutlinedArcadeText
import com.ludocrown.app.ui.components.formatCoins
import com.ludocrown.app.ui.theme.LudoPalette

@Composable
fun HomeLobbyContent(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig = AdminLiveConfig(),
    liveCounts: LiveLobbyCounts = LiveLobbyCounts(),
    onOnlineClick: () -> Unit,
    onTeamUpClick: () -> Unit,
    onFriendsClick: () -> Unit,
    onCashArenaClick: () -> Unit,
    onComputerClick: () -> Unit,
    onPassNPlayClick: () -> Unit,
    onSevenUpDownClick: () -> Unit,
    onTournamentClick: () -> Unit,
    onSnakesLaddersClick: () -> Unit,
    onSeasonClaimClick: () -> Unit,
    onFreeCoinsAdClick: () -> Unit,
    onSpinWheelClick: () -> Unit,
    onDailyGoalsClick: () -> Unit,
    onStarterOfferClick: () -> Unit,
    onCrownPassClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onLiveSpectateClick: () -> Unit,
    onRulesHelpClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = profile.language
    val t = { k: String -> AppStrings.tr(lang, k) }

    val infinite = rememberInfiniteTransition(label = "homeAnim")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "spin"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Upper Hero Zone with Left & Right Floating Side Rails (Exact Ludo King Layout!)
        Box(modifier = Modifier.fillMaxWidth()) {
            // Left Rail: ₹25 Only + Crown Pass + Live
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val starterInr = if (adminConfig.flashSale50Active) (adminConfig.starterPackInr / 2).coerceAtLeast(1) else adminConfig.starterPackInr
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .scale(pulse)
                        .clickable(onClick = onStarterOfferClick)
                ) {
                    OutlinedArcadeText("₹$starterInr", fontSize = 15.sp, color = LudoPalette.GoldText)
                    OutlinedArcadeText(if (adminConfig.flashSale50Active) "50% OFF" else "Only", fontSize = 9.sp, color = Color.White)
                }
                RailCircleBadge(
                    emoji = "👑",
                    label = if (profile.kingPassActive) "VIP" else "PASS",
                    bgColors = listOf(Color(0xFF451A03), Color(0xFF1C1917)),
                    borderColor = LudoPalette.GoldBorder,
                    onClick = onCrownPassClick
                )
                RailCircleBadge(
                    emoji = "📺",
                    label = "LIVE",
                    bgColors = listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)),
                    borderColor = Color(0xFFFDE047),
                    onClick = onLiveSpectateClick
                )
            }

            // Center 3D Hero Logo
            LudoCrownHeroLogo(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 42.dp)
            )

            // Right Rail: Rank + Goals + Guide
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RailCircleBadge(
                    emoji = "🏆",
                    label = "RANK",
                    bgColors = listOf(Color(0xFFD97706), Color(0xFF78350F)),
                    borderColor = LudoPalette.GoldGlow,
                    onClick = onLeaderboardClick
                )
                RailCircleBadge(
                    emoji = "🎯",
                    label = "GOALS",
                    bgColors = listOf(Color(0xFFEF4444), Color(0xFF991B1B)),
                    borderColor = Color.White,
                    onClick = onDailyGoalsClick
                )
                RailCircleBadge(
                    emoji = "❓",
                    label = "GUIDE",
                    bgColors = listOf(Color(0xFF1D4ED8), Color(0xFF1E3A8A)),
                    borderColor = LudoPalette.GoldBorder,
                    onClick = onRulesHelpClick
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Row 1: ONLINE | TEAM UP | FRIENDS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LudoModeCard(
                title = t("online"),
                subtitlePlayers = "Live: ${liveCounts.onlineTotal} Real",
                onClick = onOnlineClick,
                modifier = Modifier.weight(1f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📱", fontSize = 18.sp)
                    Text("🌍", fontSize = 27.sp)
                    Text("📱", fontSize = 18.sp)
                }
            }

            LudoModeCard(
                title = t("team_up"),
                subtitlePlayers = "Live: ${liveCounts.teamUpTotal} Real",
                onClick = onTeamUpClick,
                modifier = Modifier.weight(1f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📍", fontSize = 18.sp)
                    Text("⚔️", fontSize = 27.sp)
                    Text("📍", fontSize = 18.sp)
                }
            }

            LudoModeCard(
                title = t("friends"),
                subtitlePlayers = "Live: ${liveCounts.friendsTotal} Real",
                showVoiceBadge = true,
                onClick = onFriendsClick,
                modifier = Modifier.weight(1f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📱", fontSize = 17.sp)
                    Text("❤️", fontSize = 25.sp)
                    Text("📱", fontSize = 17.sp)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Row 2: 💵 CASH BET (REAL MONEY ARENA) | COMPUTER | PASS N PLAY
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LudoModeCard(
                title = "CASH BET",
                onClick = onCashArenaClick,
                modifier = Modifier.weight(1.04f)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF22C55E), Color(0xFF14532D))))
                        .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("💵 WIN ₹", fontWeight = FontWeight.Black, fontSize = 14.sp, color = LudoPalette.GoldText)
                }
            }

            LudoModeCard(
                title = t("computer"),
                onClick = onComputerClick,
                modifier = Modifier.weight(0.96f)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(LudoPalette.CardGoldTop)
                        .border(2.dp, Color(0xFF1E293B), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("VS", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Color(0xFF0F172A))
                }
            }

            LudoModeCard(
                title = t("pass_n_play"),
                onClick = onPassNPlayClick,
                modifier = Modifier.weight(0.96f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("🧑", fontSize = 20.sp)
                    Text("🎲", fontSize = 14.sp)
                    Text("🧑", fontSize = 20.sp)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Row 3: 7 UP DOWN | TOURNAMENT | SNAKES & LADDERS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MiniGameSquareIcon(
                topEmoji = "7️⃣",
                bottomEmoji = "🎲",
                label = t("seven_up"),
                bgColors = listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)),
                onClick = onSevenUpDownClick
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .scale(pulse)
                    .clickable(onClick = onTournamentClick)
                    .padding(horizontal = 8.dp)
            ) {
                Text("👑", fontSize = 24.sp)
                Box(
                    modifier = Modifier
                        .shadow(6.dp, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0F172A))))
                        .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    OutlinedArcadeText(text = t("tournament"), fontSize = 14.sp, color = LudoPalette.GoldText)
                }
            }

            MiniGameSquareIcon(
                topEmoji = "🐍",
                bottomEmoji = "🪜",
                label = t("snakes"),
                bgColors = listOf(Color(0xFF16A34A), Color(0xFF14532D)),
                onClick = onSnakesLaddersClick
            )
        }

        Spacer(Modifier.height(6.dp))

        // Row 4: FREE AD | SEASON 29 CLAIM | SPIN WHEEL (Responsive Row so zero overlap on narrow 360dp phones!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(onClick = onFreeCoinsAdClick)
                    .padding(2.dp)
            ) {
                OutlinedArcadeText(t("free"), fontSize = 10.sp, color = LudoPalette.GoldText)
                Box(
                    modifier = Modifier
                        .size(width = 58.dp, height = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF1E3A8A))))
                        .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🎬 AD", color = Color(0xFFFCA5A5), fontSize = 9.sp, fontWeight = FontWeight.Black)
                        Text("+${formatCoins(adminConfig.rewardedAdCoinPayout)}", color = LudoPalette.GoldText, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .shadow(8.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFFDE047))))
                    .border(2.5.dp, Color(0xFFFEF08A), RoundedCornerShape(14.dp))
                    .clickable(onClick = onSeasonClaimClick)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF7E22CE), Color(0xFF3B0764))))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SEASON", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                        Text("29", color = LudoPalette.GoldText, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = t("claim"),
                    color = Color(0xFF7C2D12),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(onClick = onSpinWheelClick)
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(
                                    Color(0xFFFACC15), Color(0xFF1D4ED8),
                                    Color(0xFFFACC15), Color(0xFF1D4ED8),
                                    Color(0xFFFACC15), Color(0xFF1D4ED8),
                                    Color(0xFFFACC15)
                                )
                            )
                        )
                        .rotate(spinAngle)
                        .border(2.5.dp, LudoPalette.GoldGlow, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .rotate(-spinAngle)
                            .clip(CircleShape)
                            .background(Color(0xFF1E3A8A))
                            .border(1.5.dp, LudoPalette.GoldBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(t("spin"), color = LudoPalette.GoldText, fontSize = 8.sp, fontWeight = FontWeight.Black)
                    }
                }
                Text("🪙🪙", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun RailCircleBadge(
    emoji: String,
    label: String,
    bgColors: List<Color>,
    borderColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .shadow(5.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(bgColors))
                .border(2.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 17.sp)
        }
        OutlinedArcadeText(text = label, fontSize = 8.5.sp, color = LudoPalette.GoldText)
    }
}

@Composable
private fun MiniGameSquareIcon(
    topEmoji: String,
    bottomEmoji: String,
    label: String,
    bgColors: List<Color>,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(6.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(bgColors))
                .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(topEmoji, fontSize = 20.sp)
                Text(bottomEmoji, fontSize = 20.sp)
            }
        }
        Spacer(Modifier.height(2.dp))
        OutlinedArcadeText(text = label, fontSize = 10.sp, color = Color.White)
    }
}
