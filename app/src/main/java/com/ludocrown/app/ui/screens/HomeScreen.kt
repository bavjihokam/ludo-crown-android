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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.AdminLiveConfig
import com.ludocrown.app.data.AppStrings
import com.ludocrown.app.data.LiveLobbyCounts
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.ui.components.*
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
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "pulse"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Upper Hero Stage with Frosted-Glass Floating Side Medallion Rails
        Box(modifier = Modifier.fillMaxWidth()) {
            // Left Rail: Starter Offer + VIP Pass + Live Spectate
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val starterInr = if (adminConfig.flashSale50Active) (adminConfig.starterPackInr / 2).coerceAtLeast(1) else adminConfig.starterPackInr
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .scale(pulse)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF92400E), Color(0xFF451A03))))
                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                        .clickable(onClick = onStarterOfferClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    OutlinedArcadeText("₹$starterInr", fontSize = 13.sp, color = LudoPalette.GoldGlow)
                    Text(
                        if (adminConfig.flashSale50Active) "50% OFF" else "OFFER",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFFEF08A)
                    )
                }
                RailGlassBadge(
                    icon = Icons.Rounded.WorkspacePremium,
                    label = if (profile.kingPassActive) "VIP" else "PASS",
                    bgColors = listOf(Color(0xFF78350F), Color(0xFF291404)),
                    iconTint = LudoPalette.GoldGlow,
                    borderColor = LudoPalette.GoldBorder,
                    onClick = onCrownPassClick
                )
                RailGlassBadge(
                    icon = Icons.Rounded.LiveTv,
                    label = "LIVE",
                    bgColors = listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)),
                    iconTint = Color.White,
                    borderColor = Color(0xFFFDE047),
                    onClick = onLiveSpectateClick
                )
            }

            // Center 3D Hero Logo
            LudoCrownHeroLogo(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 46.dp)
            )

            // Right Rail: Rank + Goals + Guide
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RailGlassBadge(
                    icon = Icons.Rounded.Leaderboard,
                    label = "RANK",
                    bgColors = listOf(Color(0xFFD97706), Color(0xFF78350F)),
                    iconTint = Color(0xFFFFFBEB),
                    borderColor = LudoPalette.GoldGlow,
                    onClick = onLeaderboardClick
                )
                RailGlassBadge(
                    icon = Icons.Rounded.TrackChanges,
                    label = "GOALS",
                    bgColors = listOf(Color(0xFFE11D48), Color(0xFF881337)),
                    iconTint = Color.White,
                    borderColor = Color(0xFFFDA4AF),
                    onClick = onDailyGoalsClick
                )
                RailGlassBadge(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    label = "GUIDE",
                    bgColors = listOf(Color(0xFF2563EB), Color(0xFF1E3A8A)),
                    iconTint = Color(0xFFE0F2FE),
                    borderColor = Color(0xFF93C5FD),
                    onClick = onRulesHelpClick
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Row 1: ONLINE | TEAM UP | FRIENDS (Luxury 3D Glass-Bevel Cards with Vector Artwork)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LudoModeCard(
                title = t("online"),
                subtitlePlayers = "${liveCounts.onlineTotal} Live",
                onClick = onOnlineClick,
                modifier = Modifier.weight(1f),
                accentTop = LudoPalette.CardBlueTop,
                accentBottom = LudoPalette.CardBlueBottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = Color(0xFFBAE6FD), modifier = Modifier.size(30.dp))
                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = LudoPalette.GoldGlow, modifier = Modifier.size(16.dp))
                }
            }

            LudoModeCard(
                title = t("team_up"),
                subtitlePlayers = "${liveCounts.teamUpTotal} Live",
                onClick = onTeamUpClick,
                modifier = Modifier.weight(1f),
                accentTop = LudoPalette.AccentPurpleTop,
                accentBottom = LudoPalette.AccentPurpleBottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = Color(0xFFE9D5FF), modifier = Modifier.size(30.dp))
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = LudoPalette.GoldGlow, modifier = Modifier.size(17.dp))
                }
            }

            LudoModeCard(
                title = t("friends"),
                subtitlePlayers = "${liveCounts.friendsTotal} Live",
                showVoiceBadge = true,
                onClick = onFriendsClick,
                modifier = Modifier.weight(1f),
                accentTop = LudoPalette.AccentRoseTop,
                accentBottom = LudoPalette.AccentRoseBottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFECDD3), modifier = Modifier.size(26.dp))
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = LudoPalette.GoldGlow, modifier = Modifier.size(20.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Row 2: FLAGSHIP SHIMMERING CASH BET | COMPUTER | PASS N PLAY
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LudoModeCard(
                title = "CASH BET",
                onClick = onCashArenaClick,
                modifier = Modifier.weight(1.06f),
                accentTop = LudoPalette.AccentEmeraldTop,
                accentBottom = LudoPalette.AccentEmeraldBottom,
                shimmer = true
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x66022C22))
                        .border(1.2.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    RoyalRupeeBadge(sizeDp = 18.dp)
                    Text("WIN ₹", fontWeight = FontWeight.Black, fontSize = 13.sp, color = LudoPalette.GoldGlow)
                }
            }

            LudoModeCard(
                title = t("computer"),
                onClick = onComputerClick,
                modifier = Modifier.weight(0.97f),
                accentTop = LudoPalette.AccentCyanTop,
                accentBottom = LudoPalette.AccentCyanBottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = Color(0xFFE0F2FE), modifier = Modifier.size(26.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(LudoPalette.GoldGlow)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("VS", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color(0xFF0F172A))
                    }
                }
            }

            LudoModeCard(
                title = t("pass_n_play"),
                onClick = onPassNPlayClick,
                modifier = Modifier.weight(0.97f),
                accentTop = LudoPalette.AccentAmberTop,
                accentBottom = LudoPalette.AccentAmberBottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.People, contentDescription = null, tint = Color(0xFFFFFBEB), modifier = Modifier.size(26.dp))
                    Icon(Icons.Rounded.Casino, contentDescription = null, tint = LudoPalette.GoldGlow, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Row 3: 7 UP DOWN | FLAGSHIP TOURNAMENT CUP | SNAKES & LADDERS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.horizontalGradient(listOf(Color(0x99081942), Color(0xCC0D2763), Color(0x99081942))))
                .border(1.2.dp, LudoPalette.GoldBorder.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MiniGameGlassTile(
                icon = Icons.Rounded.Casino,
                badge = "7↑↓",
                label = t("seven_up"),
                bgColors = listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)),
                onClick = onSevenUpDownClick
            )

            // Center Flagship Royal Cup Pedestal
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .scale(pulse)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1E40AF), Color(0xFF0B1C45))))
                    .border(2.dp, Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder)), RoundedCornerShape(14.dp))
                    .clickable(onClick = onTournamentClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = LudoPalette.GoldGlow, modifier = Modifier.size(26.dp))
                Spacer(Modifier.height(2.dp))
                OutlinedArcadeText(text = t("tournament"), fontSize = 13.sp, color = LudoPalette.GoldGlow)
                Text("CASH & COIN CUPS", color = Color(0xFF93C5FD), fontSize = 8.5.sp, fontWeight = FontWeight.Black)
            }

            MiniGameGlassTile(
                icon = Icons.Rounded.Stairs,
                badge = "100",
                label = t("snakes"),
                bgColors = listOf(Color(0xFF16A34A), Color(0xFF064E3B)),
                onClick = onSnakesLaddersClick
            )
        }

        Spacer(Modifier.height(10.dp))

        // Row 4: FREE AD | SEASON 29 CLAIM | SPIN WHEEL (Clean Responsive 8dp Grid Row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Free Ad Coins Tile
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .shadow(6.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF172554))))
                    .border(1.8.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                    .clickable(onClick = onFreeCoinsAdClick)
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                    Text("FREE", color = Color(0xFFFEF08A), fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(2.dp))
                Text("+${formatCoins(adminConfig.rewardedAdCoinPayout)}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }

            // Center Season 29 Claim Luxury Gold Pill
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldMid, LudoPalette.CardGoldTop)))
                    .border(2.dp, Color(0xFFFEF9C3), RoundedCornerShape(16.dp))
                    .clickable(onClick = onSeasonClaimClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF7E22CE), Color(0xFF3B0764))))
                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SEASON", color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Black)
                        Text("29", color = LudoPalette.GoldGlow, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = t("claim"),
                        color = Color(0xFF451A03),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                    Text(
                        text = "XP: ${profile.seasonXp}",
                        color = Color(0xFF78350F),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            // Spinning Lucky Wheel Medallion
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(onClick = onSpinWheelClick)
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(
                                    Color(0xFFFACC15), Color(0xFF1D4ED8),
                                    Color(0xFFEF4444), Color(0xFF16A34A),
                                    Color(0xFFFACC15), Color(0xFF7E22CE),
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
                            .size(28.dp)
                            .rotate(-spinAngle)
                            .clip(CircleShape)
                            .background(Color(0xFF0A1D4D))
                            .border(1.5.dp, LudoPalette.GoldGlow, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(t("spin"), color = LudoPalette.GoldGlow, fontSize = 8.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun RailGlassBadge(
    icon: ImageVector,
    label: String,
    bgColors: List<Color>,
    iconTint: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(bgColors))
                .border(1.8.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(2.dp))
        OutlinedArcadeText(text = label, fontSize = 9.sp, color = LudoPalette.GoldGlow)
    }
}

@Composable
private fun MiniGameGlassTile(
    icon: ImageVector,
    badge: String,
    label: String,
    bgColors: List<Color>,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(74.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(8.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(bgColors))
                .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
                Text(badge, color = LudoPalette.GoldGlow, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(3.dp))
        OutlinedArcadeText(text = label, fontSize = 9.5.sp, color = Color.White)
    }
}
