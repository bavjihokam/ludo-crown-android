package com.ludocrown.app.ads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.ui.components.OutlinedArcadeText
import com.ludocrown.app.ui.components.RoyalGreenPillButton
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay

/**
 * Centralized AdMob Configuration (Official Google AdMob Test Unit IDs).
 * Swap these with your live AdMob Publisher IDs before publishing on Google Play!
 */
object AdConfig {
    const val ADMOB_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
}

/**
 * Top Ad Banner Strip matching Ludo King's Setup & Gameplay screens (`07_profile.png` / `09_spin_wheel.png`).
 * Automatically hidden when user has `noAds` or `kingPassActive`!
 */
@Composable
fun LudoAdBannerStrip(
    adsDisabled: Boolean,
    onRemoveAdsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (adsDisabled) return

    val promos = remember {
        listOf(
            Triple("⚡", "Ludo Crown Pro • 6P Hexagon Arena", "FREE"),
            Triple("👑", "Unlock Crown Pass • Remove All Ads", "NO ADS"),
            Triple("🎡", "Daily Spin Wheel • Win 2,000 Coins!", "PLAY")
        )
    }
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(6500)
            idx = (idx + 1) % promos.size
        }
    }
    val (icon, title, cta) = promos[idx]

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
            .clickable(onClick = onRemoveAdsClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFFACC15))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text("Ad", color = Color(0xFF111827), fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(6.dp))
            Text(icon, fontSize = 20.sp)
            Spacer(Modifier.width(6.dp))
            Column {
                Text(title, color = Color(0xFF0F172A), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, maxLines = 1)
                Text("Test Ad • Tap to Remove Ads", color = Color(0xFF64748B), fontSize = 9.sp, maxLines = 1)
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF2563EB))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(cta, color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
        }
    }
}

/**
 * Full-Screen Rewarded Video Ad Player Overlay (5-second countdown -> guarantees reward callback!).
 * Used for: Home `AD x5 / +1000 Coins`, Pre-Match `Keep one token out! [AD]`, and `+1 Free Spin [AD]`.
 */
@Composable
fun RewardedAdOverlay(
    rewardTitle: String,
    onRewardEarned: () -> Unit,
    onDismiss: () -> Unit
) {
    var secondsLeft by remember { mutableIntStateOf(5) }
    var claimed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050B1C))
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFACC15))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("REWARDED AD (TEST MODE)", color = Color(0xFF111827), fontWeight = FontWeight.Black, fontSize = 11.sp)
                }

                if (secondsLeft > 0) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E293B))
                            .border(2.dp, LudoPalette.GoldBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$secondsLeft", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDC2626))
                            .border(2.dp, Color.White, CircleShape)
                            .clickable {
                                if (!claimed) {
                                    claimed = true
                                    onRewardEarned()
                                }
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0F172A))))
                    .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(20.dp))
                    .padding(24.dp)
            ) {
                Text("🎬👑🎲", fontSize = 52.sp)
                Spacer(Modifier.height(14.dp))
                OutlinedArcadeText("LUDO CROWN ARENA", fontSize = 22.sp, color = LudoPalette.GoldText)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Reward: $rewardTitle",
                    color = Color(0xFF4ADE80),
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { (5 - secondsLeft) / 5f },
                    color = LudoPalette.GoldText,
                    trackColor = Color(0xFF1E293B),
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (secondsLeft > 0) "Reward unlocks in ${secondsLeft}s... (AdMob Test ID: ${AdConfig.REWARDED_UNIT_ID.takeLast(10)})"
                    else "✅ Reward Unlocked! Claim now!",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }

            if (secondsLeft == 0) {
                RoyalGreenPillButton(
                    text = "🎁 CLAIM REWARD & CONTINUE",
                    onClick = {
                        if (!claimed) {
                            claimed = true
                            onRewardEarned()
                        }
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(0.85f).height(50.dp)
                )
            } else {
                Text("Watch complete ad to earn reward", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }
    }
}

/**
 * Interstitial Ad Overlay shown between matches (unless No Ads / Crown Pass is active).
 */
@Composable
fun InterstitialAdOverlay(
    onRemoveAdsClick: () -> Unit,
    onClose: () -> Unit
) {
    var skipSecs by remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) {
        while (skipSecs > 0) {
            delay(1000)
            skipSecs--
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060E24))
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("INTERSTITIAL AD (TEST)", color = Color(0xFFFACC15), fontSize = 11.sp, fontWeight = FontWeight.Black)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (skipSecs == 0) Color(0xFFDC2626) else Color(0xFF1E293B))
                        .border(1.5.dp, Color.White, RoundedCornerShape(14.dp))
                        .clickable(enabled = skipSecs == 0, onClick = onClose)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(if (skipSecs > 0) "Skip in ${skipSecs}s" else "CLOSE ✕", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("👑", fontSize = 64.sp)
                OutlinedArcadeText("TIRED OF ADS?", fontSize = 24.sp, color = LudoPalette.GoldText)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Get NO ADS Pack or Crown Pass in Store for uninterrupted matches!",
                    color = Color(0xFFBFDBFE),
                    textAlign = TextAlign.Center,
                    fontSize = 14.sp
                )
            }

            RoyalGreenPillButton("🚫 GET NO ADS PACK", {
                onClose()
                onRemoveAdsClick()
            }, modifier = Modifier.fillMaxWidth(0.8f))
        }
    }
}
