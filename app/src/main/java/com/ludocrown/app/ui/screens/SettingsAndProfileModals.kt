package com.ludocrown.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.AppStrings
import com.ludocrown.app.data.GameCatalog
import com.ludocrown.app.data.MatchRecord
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

/**
 * Exact Ludo King SETTINGS Modal (`10_gameplay_board.png`)!
 */
@Composable
fun SettingsModal(
    profile: PlayerProfile,
    voiceAnnouncerOn: Boolean,
    onToggleSfx: () -> Unit,
    onToggleMusic: () -> Unit,
    onToggleVibration: () -> Unit,
    onToggleVoiceAnnouncer: () -> Unit,
    onCycleLanguage: () -> Unit,
    onCyclePrivacy: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenStore: () -> Unit,
    onOpenAccountSync: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenTutorial: () -> Unit,
    onOpenSpectate: () -> Unit,
    onOpenEnterpriseHub: () -> Unit,
    onOpenSupport: () -> Unit,
    onLogoutSwitchAccount: () -> Unit,
    onOpenSuperAdmin: () -> Unit,
    onOpenRules: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = profile.language
    val t = { k: String -> AppStrings.tr(lang, k) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RoyalModalPanel(title = t("settings"), onClose = onDismiss) {
                SettingsRow(t("audio_fx"), if (profile.soundFx) "🔊 ON" else "🔇 OFF", onToggleSfx)
                SettingsRow(t("bg_music"), if (profile.bgMusic) "🎵 ON" else "🔇 OFF", onToggleMusic)
                SettingsRow(t("vibration"), if (profile.vibration) "📳 ON" else "OFF", onToggleVibration)
                SettingsRow(t("voice_announcer"), if (voiceAnnouncerOn) "🗣️ ON" else "OFF", onToggleVoiceAnnouncer)
                SettingsRow(t("interactive_tutorial"), "▶ Play", onOpenTutorial)
                SettingsRow(t("language"), "${profile.language} ▾", onCycleLanguage)
                SettingsRow(t("search_privacy"), "✎ ${profile.searchPrivacy}", onCyclePrivacy)
                SettingsRow(t("themes"), "Select", onOpenThemes)
                SettingsRow(t("deals_store"), "Open", onOpenStore)
                SettingsRow(t("cloud_account"), if (profile.linkedEmail.isBlank()) "Login" else "Synced ✓", onOpenAccountSync)
                SettingsRow(t("leaderboard"), "Ranks 🏆", onOpenLeaderboard)
                SettingsRow(t("spectate_live"), "Watch 📺", onOpenSpectate)
                SettingsRow("Pro Hub (Scratch/Clubs/Partner)", "Open 👑", onOpenEnterpriseHub)
                SettingsRow("Help & Support", "Ticket 🎧", onOpenSupport)
                SettingsRow("Switch Account / Logout", "Logout 🚪", onLogoutSwitchAccount)
                SettingsRow(t("game_rules"), "Rules", onOpenRules)
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFDC2626), Color(0xFF991B1B))))
                        .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenSuperAdmin),
                    contentAlignment = Alignment.Center
                ) {
                    OutlinedArcadeText("🛡️ SUPER ADMIN PANEL", fontSize = 14.sp, color = LudoPalette.GoldText)
                }

                Spacer(Modifier.height(10.dp))
                RoyalGreenPillButton(
                    text = "📲 SHARE APP & REFERRAL CODE",
                    onClick = {
                        val ref = profile.referralCode.ifBlank { "CROWN2026" }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Play Ludo Crown with me! 🎲👑\nUse my Referral Code: $ref in ₹ Wallet → Refer & Earn for Instant Bonus Cash!\nClassic, Rush, Supreme, Turbo 24M, 5P/6P, Snakes & Ladders!"
                            )
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Ludo Crown"))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        GoldBackButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(16.dp)
        )
    }
}

@Composable
private fun SettingsRow(label: String, actionText: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFFBFDBFE), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)))
                .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(actionText, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
        }
    }
}

/**
 * Full Player Profile & Lifetime Statistics Modal.
 */
@Composable
fun ProfileModal(
    profile: PlayerProfile,
    onUpdateName: (String) -> Unit,
    onOpenAvatars: () -> Unit,
    onDismiss: () -> Unit
) {
    var editingName by remember { mutableStateOf(profile.name) }
    val avatar = GameCatalog.avatars.firstOrNull { it.id == profile.equippedAvatarId } ?: GameCatalog.avatars.first()
    val winRate = if (profile.gamesPlayed > 0) (profile.gamesWon * 100 / profile.gamesPlayed) else 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "PLAYER PROFILE",
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier.padding(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(avatar.bgHex))
                    .border(3.dp, LudoPalette.GoldGlow, CircleShape)
                    .clickable(onClick = onOpenAvatars),
                contentAlignment = Alignment.Center
            ) {
                Text(avatar.emoji, fontSize = 38.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text("Level ${profile.level} • ${profile.country}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
            Text(
                "ID: ${profile.userCode.ifBlank { profile.name }} • 👑 VIP ${profile.vipTier} (${profile.vipCashbackPct}% Cashback)",
                color = Color(0xFF4ADE80),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = editingName,
                    onValueChange = { editingName = it.take(16) },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                RoyalGreenPillButton("SAVE", {
                    if (editingName.isNotBlank()) onUpdateName(editingName.trim())
                })
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("Played", "${profile.gamesPlayed}", Modifier.weight(1f))
                StatTile("Won", "${profile.gamesWon}", Modifier.weight(1f))
                StatTile("Win Rate", "$winRate%", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("2P Wins", "${profile.twoPlayerWins}", Modifier.weight(1f))
                StatTile("4P+ Wins", "${profile.fourPlayerWins}", Modifier.weight(1f))
                StatTile("Captures", "${profile.captures}", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0A1D4D))
            .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp)
    ) {
        Text(value, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Text(label, color = Color(0xFFBFDBFE), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Interactive Rules & Guide Modal.
 */
@Composable
fun RulesGuideModal(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "LUDO CROWN RULES",
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier.padding(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RuleBullet("🎲 Classic Mode", "Roll 6 to bring a token out. Get all 4 tokens to the center triangle to win. 3 consecutive sixes forfeit your turn!")
                RuleBullet("⭐ Safe Squares", "Colored start tiles and Star (☆) squares protect your tokens from capture.")
                RuleBullet("💥 Captures & Bonus Rolls", "Landing on an opponent token (on a non-safe cell) sends it back to yard and grants you a bonus dice roll!")
                RuleBullet("⚡ Rush Mode", "10-second fast turns, 1 token starts out, 3-minute global clock — first to 2 tokens home or highest score wins!")
                RuleBullet("🤝 Team Up (2v2)", "Blue + Green vs Red + Yellow. Teammates protect each other, and once you finish you help move your partner's tokens!")
                RuleBullet("⬠ 5P & ⬡ 6P Boards", "Play up to 5 or 6 players on custom radial Pentagon and Hexagon boards in Friends & Pass N Play!")
                RuleBullet("🐍 Snakes & Ladders + 7 Up Down", "Built-in classic mini-games earn extra free coins for unlocking all Dice, Tokens & Board Themes!")
            }
            Spacer(Modifier.height(12.dp))
            RoyalBluePillButton("Got It!", onDismiss, modifier = Modifier.fillMaxWidth(0.6f))
        }
    }
}

@Composable
private fun RuleBullet(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0A1D4D))
            .padding(10.dp)
    ) {
        Text(title, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
        Text(body, color = Color.White, fontSize = 12.sp)
    }
}

/**
 * Deals & Free Rewards Showcase Shelf (Matches `15_online.png`, 100% Free In-Game Rewards — Zero Real Money!)
 */
@Composable
fun FreeRewardsShowcaseModal(
    onClaimFreeCoins: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenSpin: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "🎁 FREE REWARDS & ITEMS",
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier.padding(18.dp)
        ) {
            Text(
                "100% Free! Unlock all Dice, Tokens & Board Themes with free in-game Coins & Diamonds.",
                color = Color(0xFFBFDBFE),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            RoyalGreenPillButton("🪙 CLAIM +500 FREE COINS", onClaimFreeCoins, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            RoyalBluePillButton("🎲 BROWSE 12 DICE & 6 THEMES", onOpenInventory, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            RoyalBluePillButton("🎡 OPEN LUCKY SPIN WHEEL", onOpenSpin, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun MatchHistoryModal(
    history: List<MatchRecord>,
    onWatchReplay: (MatchRecord) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "GAME HISTORY & REPLAYS",
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier.padding(18.dp)
        ) {
            if (history.isEmpty()) {
                Text("No matches played yet. Jump into a match!", color = Color(0xFFBFDBFE), textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    history.take(15).forEach { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A1D4D))
                                .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.modeLabel} vs ${rec.opponentName}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(
                                    "Rank #${rec.rank} • ${if (rec.won) "🏆 +${rec.coinsDelta}" else "${rec.coinsDelta}"} 🪙",
                                    color = if (rec.won) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1D4ED8))
                                    .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                    .clickable { onWatchReplay(rec) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("⏪ REPLAY", color = LudoPalette.GoldText, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
