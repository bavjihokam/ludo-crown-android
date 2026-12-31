package com.ludocrown.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.AppStrings
import com.ludocrown.app.data.GameCatalog
import com.ludocrown.app.data.MatchRecord
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.data.RmgWalletMath
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import java.io.File
import java.io.FileOutputStream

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

private fun saveGalleryAvatarToInternal(context: Context, uri: Uri): String? {
    return try {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > 768 || opts.outHeight / sample > 768) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes, 0, rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val side = minOf(decoded.width, decoded.height)
        val sx = (decoded.width - side) / 2
        val sy = (decoded.height - side) / 2
        val squared = Bitmap.createBitmap(decoded, sx, sy, side, side)
        val scaled = Bitmap.createScaledBitmap(squared, 384, 384, true)
        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(out).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        if (squared != decoded) squared.recycle()
        if (scaled != squared) scaled.recycle()
        decoded.recycle()
        out.absolutePath
    } catch (_: Exception) {
        null
    }
}

/**
 * Exact Ludo King STATISTICS / Player Profile Modal (v8.0.0 — Matches Screenshot #2):
 * - Crimson STATISTICS ribbon + Globe / Copyable ID / Clipboard bar
 * - Square Gold-Bordered Gallery Photo (tap to pick from Gallery!) + Name + Coins + Diamonds + White Status Bio bar
 * - Level + Star XP Bar + 7 Horizontal Real-Data Stat Rows
 * - Gallery / Avatars / VIP Chips + Inline Edit Profile (Name, Status Bio, Remove Photo) + Bottom-left Gold Back Button
 */
@Composable
fun ProfileModal(
    profile: PlayerProfile,
    onUpdateName: (String) -> Unit,
    onUpdateStatusBio: (String) -> Unit = {},
    onUpdateAvatarImage: (String) -> Unit = {},
    onOpenAvatars: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var editingName by remember(profile.name) { mutableStateOf(profile.name) }
    var editingBio by remember(profile.statusBio) { mutableStateOf(profile.statusBio) }
    var showEditPanel by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf("") }
    val avatar = GameCatalog.avatars.firstOrNull { it.id == profile.equippedAvatarId } ?: GameCatalog.avatars.first()
    val frame = GameCatalog.frames.firstOrNull { it.id == profile.equippedFrameId } ?: GameCatalog.frames.first()
    val gamesLost = (profile.gamesPlayed - profile.gamesWon).coerceAtLeast(0)
    val winRate = if (profile.gamesPlayed > 0) (profile.gamesWon * 100 / profile.gamesPlayed) else 0
    val nextLevelXp = (profile.level.coerceAtLeast(1) * 180)
    val xpFraction = (profile.xp.toFloat() / nextLevelXp.toFloat()).coerceIn(0f, 1f)
    val displayId = profile.userCode.ifBlank { profile.name }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val savedPath = saveGalleryAvatarToInternal(context, uri)
            if (savedPath != null) {
                onUpdateAvatarImage(savedPath)
                statusNote = "✅ Gallery profile photo updated!"
            } else {
                statusNote = "❌ Could not load selected image"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Main Ludo King Royal Blue Statistics Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF102A6B), Color(0xFF0A1D4D))))
                        .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(22.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(top = 24.dp, start = 12.dp, end = 12.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top ID Strip: Globe | Player ID | Clipboard Copy
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF60A5FA).copy(alpha = 0.35f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF0A1D4D))
                                .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) { Text("🌐", fontSize = 13.sp) }

                        Text(
                            displayId,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            textAlign = TextAlign.Center
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFD97706))
                                .border(1.dp, Color.White, RoundedCornerShape(6.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Player ID", displayId))
                                    statusNote = "📋 Copied Player ID: $displayId"
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) { Text("📋", fontSize = 13.sp) }
                    }

                    // Blue + White Identity & Status Bio Card (Exact Screenshot #2!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(2.dp, Color(0xFF93C5FD), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.horizontalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF2563EB))))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Square Rounded Gold-Framed Gallery Photo (Tap to Pick!)
                            Box(
                                modifier = Modifier.clickable { galleryLauncher.launch("image/*") }
                            ) {
                                ProfileAvatarImage(
                                    avatarImagePath = profile.avatarImagePath,
                                    fallbackEmoji = avatar.emoji,
                                    bgHex = avatar.bgHex,
                                    emojiSize = 36.sp,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(2.5.dp, Color(frame.borderHex), RoundedCornerShape(12.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .align(Alignment.BottomEnd)
                                        .clip(CircleShape)
                                        .background(LudoPalette.CardGoldTop)
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { Text("📷", fontSize = 10.sp) }
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    profile.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 17.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("🪙 ${formatCoins(profile.coins)}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                    Text("💎 ${profile.diamonds}", color = Color(0xFFBAE6FD), fontWeight = FontWeight.Black, fontSize = 13.sp)
                                }
                            }
                        }

                        // Crisp White Status Bio Strip + Blue Edit Pencil
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .clickable { showEditPanel = !showEditPanel }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = profile.statusBio.ifBlank { "Add your status..." },
                                color = if (profile.statusBio.isBlank()) Color(0xFF94A3B8) else Color(0xFF1E293B),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF2563EB))
                                    .clickable { showEditPanel = !showEditPanel },
                                contentAlignment = Alignment.Center
                            ) { Text("✏️", fontSize = 12.sp) }
                        }
                    }

                    // Star Level & XP Progress Bar (Exact Screenshot #2!)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text("Level ${profile.level}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("⭐", fontSize = 24.sp)
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color(0xFF071333))
                                    .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(xpFraction)
                                        .align(Alignment.CenterStart)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFFFACC15))))
                                )
                                Text(
                                    "${profile.xp}/$nextLevelXp",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    // 7 Horizontal Ludo King Stat Pill Rows (100% Real Data!)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        LudoStatRow("👍", "GAMES WON", "${profile.gamesWon}")
                        LudoStatRow("👎", "GAMES LOST", "$gamesLost")
                        LudoStatRow("🏆", "WIN STREAK", "${profile.winStreak}")
                        LudoStatRow("🎯", "TOKENS CAPTURED", "${profile.captures}")
                        LudoStatRow("⚔️", "2P / 4P+ WINS", "${profile.twoPlayerWins} / ${profile.fourPlayerWins}")
                        LudoStatRow("🏅", "WIN RATE", "$winRate%")
                        LudoStatRow("💵", "REAL CASH WALLET", RmgWalletMath.formatInr(profile.totalCashInr), valueColor = Color(0xFF4ADE80))
                    }

                    // Inline Edit Profile Drawer (Name + Status Bio + Gallery Photo)
                    if (showEditPanel) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF06112E))
                                .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("✏️ EDIT PROFILE & BIO", color = LudoPalette.GoldText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            OutlinedTextField(
                                value = editingName,
                                onValueChange = { editingName = it.take(16) },
                                placeholder = { Text("Display Name", color = Color(0xFF94A3B8), fontSize = 12.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = LudoPalette.GoldGlow,
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedContainerColor = Color(0xFF0A1D4D),
                                    unfocusedContainerColor = Color(0xFF0A1D4D),
                                    cursorColor = LudoPalette.GoldGlow
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editingBio,
                                onValueChange = { editingBio = it.take(48) },
                                placeholder = { Text("Add your status bio...", color = Color(0xFF94A3B8), fontSize = 12.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = LudoPalette.GoldGlow,
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedContainerColor = Color(0xFF0A1D4D),
                                    unfocusedContainerColor = Color(0xFF0A1D4D),
                                    cursorColor = LudoPalette.GoldGlow
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                RoyalGreenPillButton("SAVE CHANGES", {
                                    if (editingName.isNotBlank()) onUpdateName(editingName.trim())
                                    onUpdateStatusBio(editingBio.trim())
                                    showEditPanel = false
                                    statusNote = "✅ Profile updated!"
                                }, modifier = Modifier.weight(1f))
                                if (profile.avatarImagePath.isNotBlank()) {
                                    RoyalBluePillButton("REMOVE PHOTO", {
                                        onUpdateAvatarImage("")
                                        statusNote = "✅ Switched to Royal Avatar"
                                    }, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Bottom Action Card (Gallery | Avatars | VIP + Account Info + Edit Profile Button)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0B2157))
                            .border(1.2.dp, Color(0xFF3B82F6), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            ProfileQuickActionChip("🖼️", "Gallery\nPhoto", { galleryLauncher.launch("image/*") }, Modifier.weight(1f))
                            ProfileQuickActionChip("🎭", "Royal\nAvatars", onOpenAvatars, Modifier.weight(1f))
                            ProfileQuickActionChip("👑", "VIP\n${profile.vipTier}", { statusNote = "👑 VIP ${profile.vipTier} (${profile.vipCashbackPct}% Cashback) • KYC: ${profile.kycStatus}" }, Modifier.weight(1f))
                        }

                        if (profile.linkedEmail.isNotBlank()) {
                            Text(
                                "☁️ Synced (${profile.loginProvider}): ${profile.linkedEmail}",
                                color = Color(0xFF93C5FD),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (statusNote.isNotEmpty()) {
                            Text(
                                statusNote,
                                color = if (statusNote.startsWith("❌")) Color(0xFFFCA5A5) else Color(0xFF4ADE80),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF1E3A8A))))
                                .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(14.dp))
                                .clickable { showEditPanel = !showEditPanel }
                                .padding(horizontal = 24.dp, vertical = 9.dp)
                        ) {
                            OutlinedArcadeText(
                                if (showEditPanel) "✖ Close Editor" else "✏️ Edit Profile",
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                    }
                }

                // Floating Top Crimson "STATISTICS" Ribbon
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                        .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 32.dp, vertical = 6.dp)
                ) {
                    OutlinedArcadeText("STATISTICS", fontSize = 18.sp, color = LudoPalette.GoldText)
                }
            }

            // Bottom-Left Gold Back Button (Exact Screenshot #2!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                GoldBackButton(onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun LudoStatRow(
    icon: String,
    label: String,
    value: String,
    valueColor: Color = Color.White
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A1B47))
            .border(1.2.dp, Color(0xFF3B82F6).copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(icon, fontSize = 16.sp)
            Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
        }
        Box(
            modifier = Modifier
                .widthIn(min = 56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF172554))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(value, color = valueColor, fontWeight = FontWeight.Black, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ProfileQuickActionChip(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF102A6B))
            .border(1.2.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(icon, fontSize = 16.sp)
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 12.sp)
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
