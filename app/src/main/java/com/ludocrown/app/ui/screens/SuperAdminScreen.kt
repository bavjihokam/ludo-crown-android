package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.CloudNetState
import com.ludocrown.app.network.RegisteredPlayerSummary
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import java.util.Locale
import kotlin.math.abs

private enum class AdminSection(val icon: String, val label: String) {
    OVERVIEW("📊", "Overview"),
    RMG_CASH("💵", "Cash/RMG"),
    LIVE_CONTROL("🎮", "Live Control"),
    LIVE_OPS("📢", "Live Ops"),
    ECONOMY("💰", "Economy"),
    STORE_PROMOS("🛒", "Store/Promo"),
    ADS("🎬", "Ads"),
    GAME_QA("🎲", "Rules/QA"),
    USERS("👥", "Users"),
    INVENTORY("📦", "Cosmetics"),
    AUDIT("🔐", "Security")
}

private fun formatDecimalDraft(v: Double): String {
    val s = String.format(Locale.US, "%.2f", v)
    return if (s.endsWith(".00")) s.dropLast(3) else s.trimEnd('0').trimEnd('.')
}

/**
 * Full 11-Module Deep-Level Super Admin Console (Server-Verified PIN Token, Cloud & MongoDB Synced!)
 */
@Composable
fun SuperAdminConsoleScreen(
    adminConfig: AdminLiveConfig,
    auditLogs: List<AdminAuditEntry>,
    profile: PlayerProfile,
    friends: List<FriendEntry>,
    cloudState: CloudNetState,
    dbApi: CloudDatabaseApi,
    allDeposits: List<DepositReqItem>,
    allWithdrawals: List<WithdrawReqItem>,
    allKycs: List<KycReqItem>,
    rmgKpis: RmgKpis,
    dbPlayers: List<RegisteredPlayerSummary>,
    onRefreshDbPlayers: () -> Unit,
    onAdminGrantUser: (targetPlayerId: String, targetName: String, coinsDelta: Int, diamondsDelta: Int) -> Unit,
    onAdminEditUserWallet: (
        targetPlayerId: String,
        targetName: String,
        mode: String,
        coins: Int?,
        diamonds: Int?,
        cashDeposit: Double?,
        cashWinnings: Double?,
        cashBonus: Double?,
        kycStatus: String?,
        noAds: Boolean?,
        kingPassActive: Boolean?,
        reason: String
    ) -> Unit,
    onAdminToggleBanUser: (targetPlayerId: String, targetName: String, banNow: Boolean) -> Unit,
    onRefreshAdminRmg: () -> Unit,
    onAdminDepositAction: (reqId: String, playerId: String, amount: Double, action: String) -> Unit,
    onAdminWithdrawAction: (reqId: String, playerId: String, amount: Double, action: String) -> Unit,
    onAdminKycAction: (playerId: String, action: String) -> Unit,
    onAdjustPlayerCash: (depositDelta: Double, winningsDelta: Double, bonusDelta: Double) -> Unit,
    onUpdateConfig: (action: String, details: String, transform: (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onAdjustPlayerWallet: (coinsDelta: Int, diamondsDelta: Int, xpDelta: Int) -> Unit,
    onUnlockAllCosmetics: () -> Unit,
    onTogglePlayerVipNoAds: (noAds: Boolean, kingPass: Boolean) -> Unit,
    onResetDailyLimits: () -> Unit,
    onOpenLiveSpectate: () -> Unit,
    onSendTestPush: (String) -> Unit,
    onBack: () -> Unit
) {
    var unlocked by remember { mutableStateOf(dbApi.hasAdminToken()) }
    var pinInput by remember { mutableStateOf("") }
    var pinErrorMsg by remember { mutableStateOf("") }
    var pinVerifying by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf(AdminSection.OVERVIEW) }
    var editingWalletPlayer by remember { mutableStateOf<RegisteredPlayerSummary?>(null) }

    fun submitPinVerify() {
        if (pinVerifying || pinInput.length < 4) {
            if (pinInput.length < 4) pinErrorMsg = "Enter at least 4 digits"
            return
        }
        pinVerifying = true
        pinErrorMsg = ""
        dbApi.verifyAdminPinInMongo(pinInput) { ok, _, err ->
            pinVerifying = false
            if (ok) {
                unlocked = true
                pinInput = ""
                pinErrorMsg = ""
                onRefreshDbPlayers()
                onRefreshAdminRmg()
            } else {
                pinErrorMsg = err.ifBlank { "Incorrect Admin PIN" }
                pinInput = ""
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF061029), Color(0xFF030712))))
    ) {
        if (!unlocked) {
            // Server-Authenticated PIN Gate (4–8 Digits, Zero Hardcoded PIN!)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                RoyalModalPanel(title = "🛡️ SUPER ADMIN ACCESS", ribbonRed = true, onClose = onBack) {
                    Text(
                        "Enter Server-Verified Super Admin PIN (4–8 digits)",
                        color = Color(0xFF93C5FD),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))

                    val slotCount = maxOf(4, pinInput.length).coerceAtMost(8)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 0 until slotCount) {
                            Box(
                                modifier = Modifier
                                    .size(if (slotCount > 5) 34.dp else 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0A1D4D))
                                    .border(
                                        2.dp,
                                        if (pinErrorMsg.isNotBlank()) Color(0xFFEF4444) else if (i < pinInput.length) LudoPalette.GoldGlow else Color(0xFF334155),
                                        RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (i < pinInput.length) "●" else "",
                                    color = LudoPalette.GoldText,
                                    fontSize = 18.sp
                                )
                            }
                        }
                    }

                    if (pinErrorMsg.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(pinErrorMsg, color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    if (pinVerifying) {
                        Spacer(Modifier.height(6.dp))
                        Text("⏳ Verifying PIN with MongoDB...", color = LudoPalette.GoldText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(14.dp))

                    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("CLR", "0", "OK"))
                    rows.forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                            r.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 78.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (key == "OK") Color(0xFF15803D) else if (key == "CLR") Color(0xFF991B1B) else Color(0xFF1E3A8A))
                                        .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                        .clickable(enabled = !pinVerifying) {
                                            pinErrorMsg = ""
                                            when (key) {
                                                "CLR" -> pinInput = ""
                                                "OK" -> submitPinVerify()
                                                else -> if (pinInput.length < 8) {
                                                    pinInput += key
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(key, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
            }
            return@Box
        }

        // UNLOCKED SUPER ADMIN COMMAND CENTER
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1C45))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = onBack)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        OutlinedArcadeText("🛡️ SUPER ADMIN v7.3", fontSize = 16.sp, color = LudoPalette.GoldText)
                        Text(
                            if (cloudState.connected) "🌐 Synced Live with Web Dashboard" else "⚡ Local Admin Mode",
                            color = if (cloudState.connected) Color(0xFF4ADE80) else Color(0xFFFACC15),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E3A8A))
                            .clickable {
                                dbApi.clearAdminToken()
                                unlocked = false
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) { Text("🔒", color = Color.White, fontSize = 11.sp) }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (adminConfig.maintenanceMode) Color(0xFFDC2626) else Color(0xFF15803D))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (adminConfig.maintenanceMode) "MAINT ON" else "LIVE",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF071333))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AdminSection.entries.forEach { sec ->
                    val active = sec == section
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) LudoPalette.CardGoldMid else Color(0xFF13295C))
                            .border(1.5.dp, if (active) Color.White else Color(0xFF334155), RoundedCornerShape(12.dp))
                            .clickable { section = sec }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(sec.icon, fontSize = 14.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            sec.label,
                            color = if (active) Color(0xFF111827) else Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (section) {
                    AdminSection.OVERVIEW -> OverviewAdminTab(adminConfig, profile, cloudState, onUpdateConfig, onOpenLiveSpectate, onSendTestPush)
                    AdminSection.RMG_CASH -> RmgCashAdminTab(
                        cfg = adminConfig,
                        profile = profile,
                        kpis = rmgKpis,
                        deposits = allDeposits,
                        withdrawals = allWithdrawals,
                        kycs = allKycs,
                        dbPlayers = dbPlayers,
                        onRefresh = {
                            onRefreshAdminRmg()
                            onRefreshDbPlayers()
                        },
                        onUpdateConfig = onUpdateConfig,
                        onDepositAction = onAdminDepositAction,
                        onWithdrawAction = onAdminWithdrawAction,
                        onKycAction = onAdminKycAction,
                        onAdjustPlayerCash = onAdjustPlayerCash,
                        onOpenUserWalletEditor = { editingWalletPlayer = it }
                    )
                    AdminSection.LIVE_CONTROL -> LiveControlAdminTab(dbApi, onOpenLiveSpectate)
                    AdminSection.LIVE_OPS -> LiveOpsAdminTab(adminConfig, onUpdateConfig)
                    AdminSection.ECONOMY -> EconomyAdminTab(adminConfig, profile, onUpdateConfig, onAdjustPlayerWallet, onResetDailyLimits)
                    AdminSection.STORE_PROMOS -> StoreAndPromosAdminTab(adminConfig, profile, onUpdateConfig, onTogglePlayerVipNoAds)
                    AdminSection.ADS -> AdsAdminTab(adminConfig, onUpdateConfig)
                    AdminSection.GAME_QA -> GameRulesQaAdminTab(adminConfig, onUpdateConfig)
                    AdminSection.USERS -> UsersModerationAdminTab(
                        cfg = adminConfig,
                        profile = profile,
                        friends = friends,
                        cloudState = cloudState,
                        dbPlayers = dbPlayers,
                        onRefreshDbPlayers = onRefreshDbPlayers,
                        onAdminGrantUser = onAdminGrantUser,
                        onOpenUserWalletEditor = { editingWalletPlayer = it },
                        onAdminToggleBanUser = onAdminToggleBanUser,
                        onUpdateConfig = onUpdateConfig,
                        onAdjustPlayerWallet = onAdjustPlayerWallet
                    )
                    AdminSection.INVENTORY -> CosmeticsAdminTab(adminConfig, profile, onUpdateConfig, onUnlockAllCosmetics)
                    AdminSection.AUDIT -> SecurityAuditAdminTab(auditLogs, onUpdateConfig)
                }
            }
        }

        editingWalletPlayer?.let { targetPl ->
            UserWalletEditDialog(
                player = targetPl,
                onDismiss = { editingWalletPlayer = null },
                onSubmit = { mode, coinsVal, diamondsVal, depVal, winVal, bonVal, kycVal, noAdsVal, kingPassVal, reasonText ->
                    onAdminEditUserWallet(
                        targetPl.playerId,
                        targetPl.name,
                        mode,
                        coinsVal,
                        diamondsVal,
                        depVal,
                        winVal,
                        bonVal,
                        kycVal,
                        noAdsVal,
                        kingPassVal,
                        reasonText
                    )
                    editingWalletPlayer = null
                }
            )
        }
    }
}

@Composable
private fun AdminCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0B1C45))
            .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
        content()
    }
}

@Composable
private fun AdminSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = LudoPalette.GoldText, checkedTrackColor = Color(0xFF15803D))
        )
    }
}

@Composable
private fun LiveControlAdminTab(dbApi: CloudDatabaseApi, onOpenLiveSpectate: () -> Unit) {
    val activeMatch by LiveMatchBridge.liveMatch.collectAsState()
    val isPaused by LiveMatchBridge.paused.collectAsState()
    val queuedDiceBySeat by LiveMatchBridge.queuedDiceBySeat.collectAsState()
    val repeatLockSeats by LiveMatchBridge.repeatLockSeats.collectAsState()

    if (activeMatch == null) {
        AdminCard("🎮 LIVE GAME DIRECTOR (ONLINE & OFFLINE)") {
            Text(
                "No active match running right now. Start ANY Online, Cash, Computer, Pass N Play, Friends, or Tournament match — then tap Menu (☰) → 🛡️ ADMIN LIVE CONTROL inside the game, OR control it live from the Web Admin Dashboard!",
                color = Color(0xFFBFDBFE),
                fontSize = 12.sp
            )
            RoyalBluePillButton("📺 Open Live Spectate Arena", onOpenLiveSpectate, modifier = Modifier.fillMaxWidth())
        }
    } else {
        val rc = LiveMatchBridge.currentRoomCode()
        LiveMatchDirectorPanel(
            match = activeMatch!!,
            isPaused = isPaused,
            queuedDiceBySeat = queuedDiceBySeat,
            repeatLockSeats = repeatLockSeats,
            onCommand = { cmd ->
                LiveMatchBridge.dispatchCommand(cmd)
                when (cmd) {
                    is AdminMatchCommand.SetPlayerDice -> dbApi.setAdminDiceInMongo(cmd.seatIndex, cmd.value, cmd.repeatLock, rc)
                    is AdminMatchCommand.ClearAllDice -> dbApi.clearAllAdminDiceInMongo(rc)
                    else -> {}
                }
            }
        )
    }
}

@Composable
private fun OverviewAdminTab(
    cfg: AdminLiveConfig,
    profile: PlayerProfile,
    cloudState: CloudNetState,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onOpenLiveSpectate: () -> Unit,
    onSendTestPush: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        KpiTile("Wallet Coins", formatCoins(profile.coins), "🪙", Modifier.weight(1f))
        KpiTile("Diamonds", "${profile.diamonds}", "💎", Modifier.weight(1f))
        KpiTile("Win Rate", "${if (profile.gamesPlayed > 0) profile.gamesWon * 100 / profile.gamesPlayed else 0}%", "🏆", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        KpiTile("Cloud Status", if (cloudState.connected) "ONLINE" else "LOCAL", "🌐", Modifier.weight(1f))
        KpiTile("Reward Mult", "${cfg.winRewardMultiplier}x", "⚡", Modifier.weight(1f))
        KpiTile("QA Test Dice", if (cfg.qaTestModeEnabled) "ACTIVE" else "FAIR", "🎲", Modifier.weight(1f))
    }

    AdminCard("⚡ QUICK EMERGENCY CONTROLS") {
        AdminSwitchRow("🚧 Emergency Maintenance Mode", cfg.maintenanceMode) { on ->
            onUpdateConfig("TOGGLE_MAINTENANCE", "Maintenance = $on") { it.copy(maintenanceMode = on) }
        }
        AdminSwitchRow("🎬 Global Banner & Interstitial Ads", cfg.bannerAdsEnabled) { on ->
            onUpdateConfig("TOGGLE_ADS", "Global Ads = $on") { it.copy(bannerAdsEnabled = on, interstitialAdsEnabled = on) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RoyalBluePillButton("📺 Live Spectate", onOpenLiveSpectate, modifier = Modifier.weight(1f))
            RoyalGreenPillButton("🔔 Test Push", { onSendTestPush("📢 Admin Test Alert: Ludo Crown v7.3 Live Ops Connected!") }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun KpiTile(label: String, value: String, emoji: String, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0E2558))
            .border(1.dp, Color(0xFF3B82F6), RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Text(emoji, fontSize = 20.sp)
        Text(value, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1)
        Text(label, color = Color(0xFFBFDBFE), fontSize = 10.sp)
    }
}

@Composable
private fun LiveOpsAdminTab(
    cfg: AdminLiveConfig,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit
) {
    var tickerDraft by remember(cfg.globalAnnouncement) { mutableStateOf(cfg.globalAnnouncement) }
    var maintDraft by remember(cfg.maintenanceMessage) { mutableStateOf(cfg.maintenanceMessage) }

    AdminCard("📢 GLOBAL ANNOUNCEMENT TICKER (PUSHES TO ALL PHONES)") {
        OutlinedTextField(
            value = tickerDraft,
            onValueChange = { tickerDraft = it },
            label = { Text("Announcement Banner Text (blank to hide)") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RoyalGreenPillButton("📡 BROADCAST LIVE", {
                onUpdateConfig("BROADCAST_TICKER", tickerDraft.ifBlank { "Cleared ticker" }) { it.copy(globalAnnouncement = tickerDraft.trim()) }
            }, modifier = Modifier.weight(1.3f))
            RoyalBluePillButton("Clear", {
                tickerDraft = ""
                onUpdateConfig("CLEAR_TICKER", "Cleared announcement") { it.copy(globalAnnouncement = "") }
            }, modifier = Modifier.weight(0.7f))
        }
    }

    AdminCard("🚧 MAINTENANCE MODE & MESSAGE") {
        AdminSwitchRow("Enable Maintenance Lock", cfg.maintenanceMode) { on ->
            onUpdateConfig("MAINTENANCE_MODE", "Set maintenance=$on") { it.copy(maintenanceMode = on, maintenanceMessage = maintDraft.trim()) }
        }
        OutlinedTextField(
            value = maintDraft,
            onValueChange = { maintDraft = it },
            label = { Text("Maintenance Screen Message") },
            modifier = Modifier.fillMaxWidth()
        )
        RoyalBluePillButton("💾 SAVE MAINTENANCE MESSAGE", {
            onUpdateConfig("SAVE_MAINT_MSG", maintDraft.trim()) { it.copy(maintenanceMessage = maintDraft.trim()) }
        }, modifier = Modifier.fillMaxWidth())
    }

    AdminCard("🎛️ FEATURE FLAG KILL-SWITCHES (INSTANT CLOUD SYNC)") {
        AdminSwitchRow("🌍 Online Multiplayer Mode", cfg.featureOnline) { v -> onUpdateConfig("FLAG_ONLINE", "$v") { it.copy(featureOnline = v) } }
        AdminSwitchRow("🎙️ Friends & Adda 4G/5G Voice", cfg.featureFriendsVoice) { v -> onUpdateConfig("FLAG_VOICE", "$v") { it.copy(featureFriendsVoice = v) } }
        AdminSwitchRow("⬠⬡ 5P & 6P Star-Arm Boards", cfg.feature5p6pBoards) { v -> onUpdateConfig("FLAG_5P6P", "$v") { it.copy(feature5p6pBoards = v) } }
        AdminSwitchRow("🏆 Knockout Tournaments", cfg.featureTournament) { v -> onUpdateConfig("FLAG_TOURNAMENT", "$v") { it.copy(featureTournament = v) } }
        AdminSwitchRow("🐍 Snakes & Ladders Mini-Game", cfg.featureSnakesLadders) { v -> onUpdateConfig("FLAG_SNAKES", "$v") { it.copy(featureSnakesLadders = v) } }
        AdminSwitchRow("7️⃣ 7 Up Down Mini-Game", cfg.featureSevenUpDown) { v -> onUpdateConfig("FLAG_7UP", "$v") { it.copy(featureSevenUpDown = v) } }
        AdminSwitchRow("🎡 Daily Spin Wheel", cfg.featureSpinWheel) { v -> onUpdateConfig("FLAG_SPIN", "$v") { it.copy(featureSpinWheel = v) } }
        AdminSwitchRow("🎙️ Adda Social Voice Hub", cfg.featureAdda) { v -> onUpdateConfig("FLAG_ADDA", "$v") { it.copy(featureAdda = v) } }
    }
}

@Composable
private fun EconomyAdminTab(
    cfg: AdminLiveConfig,
    profile: PlayerProfile,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onAdjustPlayerWallet: (Int, Int, Int) -> Unit,
    onResetDailyLimits: () -> Unit
) {
    AdminCard("💰 DIRECT WALLET & XP CONTROLLER") {
        Text("Current: 🪙 ${formatCoins(profile.coins)} • 💎 ${profile.diamonds} • Lv.${profile.level} (XP ${profile.xp})", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            RoyalGreenPillButton("+10K 🪙", { onAdjustPlayerWallet(10000, 0, 0) }, modifier = Modifier.weight(1f))
            RoyalGreenPillButton("+1L 🪙", { onAdjustPlayerWallet(100000, 0, 0) }, modifier = Modifier.weight(1f))
            RoyalBluePillButton("+500 💎", { onAdjustPlayerWallet(0, 500, 0) }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            RoyalBluePillButton("+500 XP", { onAdjustPlayerWallet(0, 0, 500) }, modifier = Modifier.weight(1f))
            RoyalGreenPillButton("🔄 Reset Daily & Spins", onResetDailyLimits, modifier = Modifier.weight(1.4f))
        }
    }

    AdminCard("⚡ GLOBAL WIN MULTIPLIER & HOUSE RAKE") {
        Text("Win Reward Multiplier: ${cfg.winRewardMultiplier}x", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(1.0f, 2.0f, 3.0f, 5.0f).forEach { m ->
                val sel = cfg.winRewardMultiplier == m
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF13295C))
                        .clickable { onUpdateConfig("SET_MULTIPLIER", "${m}x") { it.copy(winRewardMultiplier = m) } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text("${m.toInt()}X", color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black) }
            }
        }
        Text("Online Table Rake / Commission: ${cfg.houseRakePercent}%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(0, 5, 10, 15, 20).forEach { r ->
                val sel = cfg.houseRakePercent == r
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) Color(0xFF15803D) else Color(0xFF13295C))
                        .clickable { onUpdateConfig("SET_RAKE", "$r%") { it.copy(houseRakePercent = r) } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text("$r%", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun StoreAndPromosAdminTab(
    cfg: AdminLiveConfig,
    profile: PlayerProfile,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onTogglePlayerVipNoAds: (Boolean, Boolean) -> Unit
) {
    var newPromoCode by remember { mutableStateOf("") }
    var newPromoCoins by remember { mutableStateOf("5000") }
    var newPromoDiamonds by remember { mutableStateOf("50") }

    AdminCard("👑 VIP & NO-ADS OVERRIDE") {
        AdminSwitchRow("🚫 Grant NO ADS to Current Account", profile.noAds) { onTogglePlayerVipNoAds(it, profile.kingPassActive) }
        AdminSwitchRow("👑 Grant CROWN PASS VIP to Current Account", profile.kingPassActive) { onTogglePlayerVipNoAds(profile.noAds || it, it) }
        AdminSwitchRow("🔥 Enable 50% OFF Flash Deal Banner", cfg.flashSale50Active) { on ->
            onUpdateConfig("FLASH_SALE", "$on") { it.copy(flashSale50Active = on) }
        }
    }

    AdminCard("🎟️ PROMO CODE MANAGER (LIVE SYNCED)") {
        OutlinedTextField(value = newPromoCode, onValueChange = { newPromoCode = it.uppercase().take(14) }, label = { Text("New Code (e.g. BONUS2026)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newPromoCoins, onValueChange = { newPromoCoins = it.filter(Char::isDigit) }, label = { Text("Coins") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = newPromoDiamonds, onValueChange = { newPromoDiamonds = it.filter(Char::isDigit) }, label = { Text("Diamonds") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        RoyalGreenPillButton("+ CREATE PROMO CODE", {
            if (newPromoCode.isNotBlank()) {
                val item = PromoCodeItem(newPromoCode.trim(), newPromoCoins.toIntOrNull() ?: 0, newPromoDiamonds.toIntOrNull() ?: 0, true)
                onUpdateConfig("ADD_PROMO", item.code) { it.copy(promoCodes = listOf(item) + it.promoCodes.filter { p -> p.code != item.code }) }
                newPromoCode = ""
            }
        }, modifier = Modifier.fillMaxWidth())

        cfg.promoCodes.forEach { p ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF071333))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(p.code, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Text("+${formatCoins(p.rewardCoins)} 🪙  +${p.rewardDiamonds} 💎", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                }
                Text(
                    if (p.active) "ACTIVE ✓" else "OFF",
                    color = if (p.active) Color(0xFF4ADE80) else Color(0xFFF87171),
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable {
                        onUpdateConfig("TOGGLE_PROMO", p.code) { cur ->
                            cur.copy(promoCodes = cur.promoCodes.map { if (it.code == p.code) it.copy(active = !it.active) else it })
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AdsAdminTab(
    cfg: AdminLiveConfig,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit
) {
    var bannerId by remember(cfg.admobBannerId) { mutableStateOf(cfg.admobBannerId) }
    var rewardedId by remember(cfg.admobRewardedId) { mutableStateOf(cfg.admobRewardedId) }

    AdminCard("🎬 ADMOB & AD PLACEMENT CONTROLS") {
        AdminSwitchRow("Banner Ads (Setup & Board Top)", cfg.bannerAdsEnabled) { v -> onUpdateConfig("AD_BANNER", "$v") { it.copy(bannerAdsEnabled = v) } }
        AdminSwitchRow("Interstitial Ads (Post-Match)", cfg.interstitialAdsEnabled) { v -> onUpdateConfig("AD_INTERSTITIAL", "$v") { it.copy(interstitialAdsEnabled = v) } }
        AdminSwitchRow("Rewarded Video Ads (+Coins/Boost)", cfg.rewardedAdsEnabled) { v -> onUpdateConfig("AD_REWARDED", "$v") { it.copy(rewardedAdsEnabled = v) } }

        Text("Rewarded Video Payout: ${formatCoins(cfg.rewardedAdCoinPayout)} 🪙", color = LudoPalette.GoldText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(500, 1000, 2000, 5000).forEach { amt ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.rewardedAdCoinPayout == amt) Color(0xFF15803D) else Color(0xFF13295C))
                        .clickable { onUpdateConfig("AD_PAYOUT", "$amt") { it.copy(rewardedAdCoinPayout = amt) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("$amt", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
            }
        }

        OutlinedTextField(value = bannerId, onValueChange = { bannerId = it }, label = { Text("AdMob Banner Unit ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = rewardedId, onValueChange = { rewardedId = it }, label = { Text("AdMob Rewarded Unit ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        RoyalBluePillButton("💾 Save AdMob IDs", {
            onUpdateConfig("SAVE_ADMOB_IDS", "Updated Ad Unit IDs") { it.copy(admobBannerId = bannerId.trim(), admobRewardedId = rewardedId.trim()) }
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun GameRulesQaAdminTab(
    cfg: AdminLiveConfig,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit
) {
    AdminCard("⏱️ TURN TIMERS & AI DIFFICULTY") {
        Text("Classic Turn Timer: ${cfg.classicTurnSeconds}s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(10, 15, 20, 30).forEach { s ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.classicTurnSeconds == s) LudoPalette.CardGoldMid else Color(0xFF13295C))
                        .clickable { onUpdateConfig("SET_TIMER", "${s}s") { it.copy(classicTurnSeconds = s) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("${s}s", color = if (cfg.classicTurnSeconds == s) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black) }
            }
        }
        Text("Bot AI Intelligence: ${cfg.aiDifficulty}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("EASY", "MEDIUM", "PRO", "RUTHLESS").forEach { lvl ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.aiDifficulty == lvl) Color(0xFF7E22CE) else Color(0xFF13295C))
                        .clickable { onUpdateConfig("SET_AI_LEVEL", lvl) { it.copy(aiDifficulty = lvl) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text(lvl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
            }
        }
    }

    AdminCard("🧪 DESIGNATED QA TEST DICE CONTROLLER") {
        Text(
            "For QA testing captures, safe stars & home finishes. Shows a visible [QA TEST MODE] banner on the board when active!",
            color = Color(0xFFFDE047),
            fontSize = 11.sp
        )
        AdminSwitchRow("Enable QA Test Dice Mode", cfg.qaTestModeEnabled) { on ->
            onUpdateConfig("QA_TEST_MODE", "$on") { it.copy(qaTestModeEnabled = on, qaForcedDice = if (!on) 0 else it.qaForcedDice) }
        }
        if (cfg.qaTestModeEnabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0, 1, 2, 3, 4, 5, 6).forEach { d ->
                    val sel = cfg.qaForcedDice == d
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) Color(0xFFDC2626) else Color(0xFF13295C))
                            .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                            .clickable { onUpdateConfig("QA_FORCE_DICE", if (d == 0) "RNG" else "Force $d") { it.copy(qaForcedDice = d) } }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(if (d == 0) "RNG" else "$d", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun UsersModerationAdminTab(
    cfg: AdminLiveConfig,
    profile: PlayerProfile,
    friends: List<FriendEntry>,
    cloudState: CloudNetState,
    dbPlayers: List<RegisteredPlayerSummary>,
    onRefreshDbPlayers: () -> Unit,
    onAdminGrantUser: (targetPlayerId: String, targetName: String, coinsDelta: Int, diamondsDelta: Int) -> Unit,
    onOpenUserWalletEditor: (RegisteredPlayerSummary) -> Unit,
    onAdminToggleBanUser: (targetPlayerId: String, targetName: String, banNow: Boolean) -> Unit,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onAdjustPlayerWallet: (Int, Int, Int) -> Unit
) {
    var targetUser by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { onRefreshDbPlayers() }

    val filteredPlayers = remember(dbPlayers, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) dbPlayers
        else dbPlayers.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.playerId.contains(q, ignoreCase = true) ||
                it.userCode.contains(q, ignoreCase = true)
        }
    }

    AdminCard("🍃 MONGODB REGISTERED PLAYERS (${dbPlayers.size}) — USER-WISE WALLET EDITOR") {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("🔍 Search by Name, ID or LC-Code") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        RoyalBluePillButton("🔄 Refresh Registered Players", onRefreshDbPlayers, modifier = Modifier.fillMaxWidth())
        if (filteredPlayers.isEmpty()) {
            Text(
                if (dbPlayers.isEmpty()) "No players loaded yet. Tap Refresh to pull from MongoDB Atlas." else "No matching player found.",
                color = Color(0xFF93C5FD),
                fontSize = 11.sp
            )
        } else {
            filteredPlayers.forEach { pl ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pl.banned) Color(0xFF450A0A) else Color(0xFF071333))
                        .border(1.dp, if (pl.banned) Color(0xFFEF4444) else Color(0xFF1E3A8A), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${pl.name}${if (pl.userCode.isNotBlank()) " [${pl.userCode}]" else ""}${if (pl.banned) " 🚫" else ""}",
                                color = LudoPalette.GoldText,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp
                            )
                            Text(
                                "${pl.playerId} • Lv.${pl.level} • W:${pl.gamesWon}/${pl.gamesPlayed} • KYC:${pl.kycStatus}",
                                color = Color(0xFF93C5FD),
                                fontSize = 10.sp
                            )
                        }
                    }
                    Text(
                        "🪙 ${formatCoins(pl.coins)}  •  💎 ${pl.diamonds}  •  💵 Total ${RmgWalletMath.formatInr(pl.totalCashInr)}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        "Dep: ${RmgWalletMath.formatInr(pl.cashDeposit)}  |  Cash: ${RmgWalletMath.formatInr(pl.cashWinnings)}  |  Bon: ${RmgWalletMath.formatInr(pl.cashBonus)}",
                        color = Color(0xFF4ADE80),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(LudoPalette.CardGoldMid)
                                .clickable { onOpenUserWalletEditor(pl) },
                            contentAlignment = Alignment.Center
                        ) { Text("✏️ EDIT WALLET", color = Color(0xFF111827), fontWeight = FontWeight.Black, fontSize = 11.sp) }
                        Box(
                            modifier = Modifier
                                .weight(0.9f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF15803D))
                                .clickable { onAdminGrantUser(pl.playerId, pl.name, 5000, 0) },
                            contentAlignment = Alignment.Center
                        ) { Text("+5K 🪙", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                        Box(
                            modifier = Modifier
                                .weight(0.8f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (pl.banned) Color(0xFF047857) else Color(0xFFDC2626))
                                .clickable { onAdminToggleBanUser(pl.playerId, pl.name, !pl.banned) },
                            contentAlignment = Alignment.Center
                        ) { Text(if (pl.banned) "UNBAN" else "BAN", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                    }
                }
            }
        }
    }

    AdminCard("👥 BAN / MUTE USER MODERATION") {
        OutlinedTextField(value = targetUser, onValueChange = { targetUser = it }, label = { Text("Username to Ban / Mute") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(Color(0xFFDC2626))
                    .clickable {
                        if (targetUser.isNotBlank()) {
                            onUpdateConfig("BAN_USER", targetUser.trim()) { it.copy(bannedUsernames = it.bannedUsernames + targetUser.trim()) }
                            targetUser = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) { Text("🚫 BAN USER", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
            RoyalBluePillButton("🔊 MUTE", {
                if (targetUser.isNotBlank()) {
                    onUpdateConfig("MUTE_USER", targetUser.trim()) { it.copy(mutedUsernames = it.mutedUsernames + targetUser.trim()) }
                    targetUser = ""
                }
            }, modifier = Modifier.weight(1f))
        }

        if (cfg.bannedUsernames.isNotEmpty()) {
            Text("Banned Users (tap to unban):", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            cfg.bannedUsernames.forEach { u ->
                Text(
                    "🚫 $u  [UNBAN]",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF7F1D1D))
                        .clickable { onUpdateConfig("UNBAN_USER", u) { it.copy(bannedUsernames = it.bannedUsernames - u) } }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }

    AdminCard("👤 ACTIVE DIRECTORY (${friends.size + 1 + cloudState.liveLeaderboard.size} PROFILES)") {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF13295C)).padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("${profile.name} (YOU • SUPER_ADMIN)", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                Text("Lv.${profile.level} • W:${profile.gamesWon}/${profile.gamesPlayed} • 🪙${formatCoins(profile.coins)}", color = Color.White, fontSize = 11.sp)
            }
            RoyalGreenPillButton("+5K", { onAdjustPlayerWallet(5000, 0, 0) })
        }
        friends.forEach { f ->
            val banned = cfg.bannedUsernames.any { it.equals(f.name, true) }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF071333)).padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${f.avatarEmoji} ${f.name} (Lv.${f.level})", color = if (banned) Color(0xFFF87171) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (banned) "UNBAN" else "BAN",
                    color = if (banned) Color(0xFF4ADE80) else Color(0xFFF87171),
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable {
                        onUpdateConfig(if (banned) "UNBAN_USER" else "BAN_USER", f.name) {
                            it.copy(bannedUsernames = if (banned) it.bannedUsernames.filterNot { n -> n.equals(f.name, true) }.toSet() else it.bannedUsernames + f.name)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CosmeticsAdminTab(
    cfg: AdminLiveConfig,
    profile: PlayerProfile,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onUnlockAllCosmetics: () -> Unit
) {
    AdminCard("📦 INVENTORY & COSMETIC CONTROL") {
        Text("Owned Items: ${profile.ownedItems.size} unlocked", color = Color(0xFFBFDBFE), fontSize = 12.sp)
        RoyalGreenPillButton("🔓 UNLOCK ALL 50+ COSMETICS (DICE/TOKENS/THEMES)", onUnlockAllCosmetics, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Text("Global Inventory Coin Discount: ${cfg.globalStoreDiscountPercent}%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(0, 20, 50, 80).forEach { d ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.globalStoreDiscountPercent == d) LudoPalette.CardGoldMid else Color(0xFF13295C))
                        .clickable { onUpdateConfig("STORE_DISCOUNT", "$d%") { it.copy(globalStoreDiscountPercent = d) } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text("$d%", color = if (cfg.globalStoreDiscountPercent == d) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black) }
            }
        }
    }
}

@Composable
private fun SecurityAuditAdminTab(
    auditLogs: List<AdminAuditEntry>,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit
) {
    var newPin by remember { mutableStateOf("") }

    AdminCard("🔐 ADMIN PIN & SECURITY") {
        Text("Role: SUPER_ADMIN • Server-Verified Token Session Active", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Manage PIN securely via Web Admin Security tab or enter a new 4–8 digit PIN below:", color = Color(0xFFBFDBFE), fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newPin,
                onValueChange = { newPin = it.filter(Char::isDigit).take(8) },
                label = { Text("New 4–8 Digit PIN") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            RoyalGreenPillButton("UPDATE", {
                if (newPin.length in 4..8) {
                    val cleanPin = newPin
                    onUpdateConfig("CHANGE_PIN", "Updated Super Admin PIN") { it.copy(adminPin = cleanPin) }
                    newPin = ""
                }
            })
        }
    }

    AdminCard("📜 IMMUTABLE ADMIN AUDIT LOG (${auditLogs.size})") {
        auditLogs.take(25).forEach { log ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF071333))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("[${log.source}] ${log.action}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Text(log.details, color = Color.White, fontSize = 11.sp)
                }
                Text(log.time, color = Color(0xFF94A3B8), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun RmgCashAdminTab(
    cfg: AdminLiveConfig,
    profile: PlayerProfile,
    kpis: RmgKpis,
    deposits: List<DepositReqItem>,
    withdrawals: List<WithdrawReqItem>,
    kycs: List<KycReqItem>,
    dbPlayers: List<RegisteredPlayerSummary>,
    onRefresh: () -> Unit,
    onUpdateConfig: (String, String, (AdminLiveConfig) -> AdminLiveConfig) -> Unit,
    onDepositAction: (reqId: String, playerId: String, amount: Double, action: String) -> Unit,
    onWithdrawAction: (reqId: String, playerId: String, amount: Double, action: String) -> Unit,
    onKycAction: (playerId: String, action: String) -> Unit,
    onAdjustPlayerCash: (depositDelta: Double, winningsDelta: Double, bonusDelta: Double) -> Unit,
    onOpenUserWalletEditor: (RegisteredPlayerSummary) -> Unit
) {
    var upiDraft by remember(cfg.adminUpiId) { mutableStateOf(cfg.adminUpiId) }
    var nameDraft by remember(cfg.adminUpiName) { mutableStateOf(cfg.adminUpiName) }
    LaunchedEffect(Unit) { onRefresh() }

    AdminCard("💵 REAL MONEY (RMG) FINANCIAL OVERVIEW") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RmgMiniStat("📥 Deposits", "₹${kpis.totalDepositsInr}", Modifier.weight(1f))
            RmgMiniStat("💸 Paid Out", "₹${kpis.totalWithdrawalsInr}", Modifier.weight(1f))
            RmgMiniStat("🏦 Rake", "₹${kpis.totalRakeInr.toInt()}", Modifier.weight(1f))
        }
        RoyalBluePillButton("🔄 Refresh MongoDB Cash Queues", onRefresh, modifier = Modifier.fillMaxWidth())
    }

    AdminCard("🎛️ RMG MASTER SWITCHES & UPI SETTINGS") {
        AdminSwitchRow("💵 Real Money Betting Mode ON", cfg.rmgEnabled) { v ->
            onUpdateConfig("RMG_ENABLED", "$v") { it.copy(rmgEnabled = v) }
        }
        AdminSwitchRow("🪪 Require KYC Before Withdraw", cfg.kycRequiredForWithdraw) { v ->
            onUpdateConfig("RMG_KYC_REQ", "$v") { it.copy(kycRequiredForWithdraw = v) }
        }
        AdminSwitchRow("🤖 Allow Bot Fill if No Real Opponent (Default: OFF)", cfg.allowOnlineBotFill) { v ->
            onUpdateConfig("ALLOW_BOT_FILL", "allowOnlineBotFill=$v") { it.copy(allowOnlineBotFill = v) }
        }
        OutlinedTextField(
            value = upiDraft,
            onValueChange = { upiDraft = it },
            label = { Text("Merchant UPI ID (QR & Pay Now)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = nameDraft,
            onValueChange = { nameDraft = it },
            label = { Text("Merchant Display Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        RoyalGreenPillButton("💾 SAVE & PUSH UPI ID LIVE", {
            onUpdateConfig("UPDATE_UPI", upiDraft) { it.copy(adminUpiId = upiDraft.trim(), adminUpiName = nameDraft.trim()) }
        }, modifier = Modifier.fillMaxWidth())

        Text("Platform Rake % (${cfg.platformRakePercent}%):", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(0, 5, 10, 15, 20).forEach { r ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.platformRakePercent == r) Color(0xFF15803D) else Color(0xFF071333))
                        .clickable { onUpdateConfig("SET_RAKE", "$r%") { it.copy(platformRakePercent = r) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("$r%", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
            }
        }

        Text("Bonus Usable % per Match (${cfg.bonusUsablePercent}%):", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(0, 10, 20, 30, 50).forEach { b ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.bonusUsablePercent == b) LudoPalette.CardGoldMid else Color(0xFF071333))
                        .clickable { onUpdateConfig("SET_BONUS_PCT", "$b%") { it.copy(bonusUsablePercent = b) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("$b%", color = if (cfg.bonusUsablePercent == b) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
            }
        }

        Text("House Edge / Bot Boost on Cash Tables (${cfg.cashHouseEdgePercent}%):", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(0, 5, 10, 15, 25).forEach { h ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cfg.cashHouseEdgePercent == h) Color(0xFFDC2626) else Color(0xFF071333))
                        .clickable { onUpdateConfig("SET_HOUSE_EDGE", "$h%") { it.copy(cashHouseEdgePercent = h) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text(if (h == 0) "Fair" else "+$h%", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
            }
        }
    }

    AdminCard("💼 USER-WISE DIAMONDS, REAL MONEY & REAL CASH EDITOR (${dbPlayers.size} USERS)") {
        if (dbPlayers.isEmpty()) {
            Text("Tap Refresh above to load MongoDB users and edit anyone's Diamonds, Real Money (Deposit), or Real Cash (Winnings).", color = Color(0xFF93C5FD), fontSize = 11.sp)
        } else {
            dbPlayers.take(8).forEach { pl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF071333))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        Text(
                            "💎${pl.diamonds} • Dep ${RmgWalletMath.formatInr(pl.cashDeposit)} • Cash ${RmgWalletMath.formatInr(pl.cashWinnings)} • Bon ${RmgWalletMath.formatInr(pl.cashBonus)}",
                            color = Color(0xFF4ADE80),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(LudoPalette.CardGoldMid)
                            .clickable { onOpenUserWalletEditor(pl) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) { Text("✏️ EDIT", color = Color(0xFF111827), fontWeight = FontWeight.Black, fontSize = 11.sp) }
                }
            }
        }
    }

    AdminCard("💰 INSTANT INR WALLET ADJUST (THIS DEVICE)") {
        Text(
            "Dep ${RmgWalletMath.formatInr(profile.cashDeposit)} • Win ${RmgWalletMath.formatInr(profile.cashWinnings)} • Bon ${RmgWalletMath.formatInr(profile.cashBonus)}",
            color = Color(0xFF4ADE80),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            RoyalGreenPillButton("+₹500 Dep", { onAdjustPlayerCash(500.0, 0.0, 0.0) }, modifier = Modifier.weight(1f))
            RoyalBluePillButton("+₹500 Win", { onAdjustPlayerCash(0.0, 500.0, 0.0) }, modifier = Modifier.weight(1f))
            RoyalBluePillButton("+₹100 Bon", { onAdjustPlayerCash(0.0, 0.0, 100.0) }, modifier = Modifier.weight(1f))
        }
    }

    val pendingDeps = deposits.filter { it.status == "PENDING" }
    AdminCard("📥 PENDING DEPOSIT UTR QUEUE (${pendingDeps.size})") {
        if (pendingDeps.isEmpty()) {
            Text("No pending UPI deposit requests.", color = Color(0xFF93C5FD), fontSize = 11.sp)
        } else {
            pendingDeps.take(10).forEach { d ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF071333)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${d.playerName} • ₹${d.amountInr.toInt()} • UTR: ${d.utrNumber}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoyalGreenPillButton("✅ Approve", { onDepositAction(d.reqId, d.playerId, d.amountInr, "APPROVE") }, modifier = Modifier.weight(1f))
                        RoyalBluePillButton("❌ Reject", { onDepositAction(d.reqId, d.playerId, d.amountInr, "REJECT") }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    val pendingWdrs = withdrawals.filter { it.status == "PENDING" }
    AdminCard("💸 PENDING WITHDRAWAL QUEUE (${pendingWdrs.size})") {
        if (pendingWdrs.isEmpty()) {
            Text("No pending withdrawal requests.", color = Color(0xFF93C5FD), fontSize = 11.sp)
        } else {
            pendingWdrs.take(10).forEach { w ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF071333)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${w.playerName} • ₹${w.amountInr.toInt()} → ${if (w.method == "UPI") w.upiId else w.bankAccount}", color = Color(0xFFFDE047), fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoyalGreenPillButton("✅ Mark Paid", { onWithdrawAction(w.reqId, w.playerId, w.amountInr, "APPROVE") }, modifier = Modifier.weight(1f))
                        RoyalBluePillButton("↩️ Refund", { onWithdrawAction(w.reqId, w.playerId, w.amountInr, "REJECT") }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    val pendingKycs = kycs.filter { it.status == "PENDING" }
    AdminCard("🪪 PENDING KYC QUEUE (${pendingKycs.size})") {
        if (pendingKycs.isEmpty()) {
            Text("No pending KYC verifications.", color = Color(0xFF93C5FD), fontSize = 11.sp)
        } else {
            pendingKycs.take(10).forEach { k ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF071333)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${k.fullName} • PAN: ${k.panNumber} • Aadhar: ••••${k.aadhaarLast4}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoyalGreenPillButton("✅ Verify", { onKycAction(k.playerId, "VERIFY") }, modifier = Modifier.weight(1f))
                        RoyalBluePillButton("❌ Reject", { onKycAction(k.playerId, "REJECT") }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RmgMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF071333))
            .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Text(value, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 14.sp)
        Text(label, color = Color(0xFFBFDBFE), fontSize = 10.sp)
    }
}

@Composable
private fun UserWalletEditDialog(
    player: RegisteredPlayerSummary,
    onDismiss: () -> Unit,
    onSubmit: (
        mode: String,
        coins: Int?,
        diamonds: Int?,
        cashDeposit: Double?,
        cashWinnings: Double?,
        cashBonus: Double?,
        kycStatus: String?,
        noAds: Boolean?,
        kingPassActive: Boolean?,
        reason: String
    ) -> Unit
) {
    val initDep = remember(player.playerId) { formatDecimalDraft(player.cashDeposit) }
    val initWin = remember(player.playerId) { formatDecimalDraft(player.cashWinnings) }
    val initBon = remember(player.playerId) { formatDecimalDraft(player.cashBonus) }

    var editMode by remember(player.playerId) { mutableStateOf("SET") }
    var diamondsDraft by remember(player.playerId) { mutableStateOf(player.diamonds.toString()) }
    var coinsDraft by remember(player.playerId) { mutableStateOf(player.coins.toString()) }
    var depositDraft by remember(player.playerId) { mutableStateOf(initDep) }
    var winningsDraft by remember(player.playerId) { mutableStateOf(initWin) }
    var bonusDraft by remember(player.playerId) { mutableStateOf(initBon) }
    var kycDraft by remember(player.playerId) { mutableStateOf(player.kycStatus.ifBlank { "UNVERIFIED" }) }
    var noAdsDraft by remember(player.playerId) { mutableStateOf(player.noAds) }
    var kingPassDraft by remember(player.playerId) { mutableStateOf(player.kingPassActive) }
    var reasonDraft by remember(player.playerId) { mutableStateOf("Admin User-Wise Wallet Update") }
    var formError by remember(player.playerId) { mutableStateOf("") }

    fun switchMode(next: String) {
        editMode = next
        formError = ""
        if (next == "SET") {
            diamondsDraft = player.diamonds.toString()
            coinsDraft = player.coins.toString()
            depositDraft = initDep
            winningsDraft = initWin
            bonusDraft = initBon
        } else {
            diamondsDraft = "0"
            coinsDraft = "0"
            depositDraft = "0"
            winningsDraft = "0"
            bonusDraft = "0"
        }
    }

    fun filterNum(raw: String, allowDecimal: Boolean): String {
        val sb = StringBuilder()
        var dotSeen = false
        for (c in raw) {
            if (c.isDigit()) sb.append(c)
            else if (allowDecimal && c == '.' && !dotSeen) {
                dotSeen = true
                sb.append(c)
            }
        }
        return sb.toString()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .clickable(onClick = onDismiss)
            .imePadding()
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0A1B44))
                .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(18.dp))
                // Real pointer consumer so tapping inside the dialog NEVER dismisses it!
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("💼 EDIT USER WALLET", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
                    Text(
                        "${player.name} (${player.playerId})${if (player.userCode.isNotBlank()) " • ${player.userCode}" else ""}",
                        color = Color(0xFF93C5FD),
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) { Text("✕", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp) }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF071333))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "Current: 🪙 ${formatCoins(player.coins)}  •  💎 ${player.diamonds}",
                    color = LudoPalette.GoldText,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp
                )
                Text(
                    "💵 Real Money (Dep): ${RmgWalletMath.formatInr(player.cashDeposit)}  •  🏆 Real Cash (Win): ${RmgWalletMath.formatInr(player.cashWinnings)}  •  🎁 Bon: ${RmgWalletMath.formatInr(player.cashBonus)}",
                    color = Color(0xFF4ADE80),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val isSet = editMode == "SET"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSet) LudoPalette.CardGoldMid else Color(0xFF13295C))
                        .border(1.5.dp, if (isSet) Color.White else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .clickable { switchMode("SET") },
                    contentAlignment = Alignment.Center
                ) { Text("✏️ SET EXACT", color = if (isSet) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (!isSet) Color(0xFF15803D) else Color(0xFF13295C))
                        .border(1.5.dp, if (!isSet) Color.White else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .clickable { switchMode("DELTA") },
                    contentAlignment = Alignment.Center
                ) { Text("➕ / ➖ ADD/DEDUCT", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "+100 💎" to { diamondsDraft = ((diamondsDraft.toIntOrNull() ?: 0) + 100).toString() },
                    "+500 💎" to { diamondsDraft = ((diamondsDraft.toIntOrNull() ?: 0) + 500).toString() },
                    "+₹100 Dep" to { depositDraft = formatDecimalDraft((depositDraft.toDoubleOrNull() ?: 0.0) + 100.0) },
                    "+₹500 Dep" to { depositDraft = formatDecimalDraft((depositDraft.toDoubleOrNull() ?: 0.0) + 500.0) },
                    "+₹500 Cash" to { winningsDraft = formatDecimalDraft((winningsDraft.toDoubleOrNull() ?: 0.0) + 500.0) },
                    "+₹100 Bon" to { bonusDraft = formatDecimalDraft((bonusDraft.toDoubleOrNull() ?: 0.0) + 100.0) }
                ).forEach { (lbl, act) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E3A8A))
                            .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable(onClick = act)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text(lbl, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = diamondsDraft,
                    onValueChange = { diamondsDraft = filterNum(it, false); formError = "" },
                    label = { Text(if (editMode == "SET") "💎 Diamonds" else "💎 +/- Amt") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = coinsDraft,
                    onValueChange = { coinsDraft = filterNum(it, false); formError = "" },
                    label = { Text(if (editMode == "SET") "🪙 Coins" else "🪙 +/- Amt") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = depositDraft,
                    onValueChange = { depositDraft = filterNum(it, true); formError = "" },
                    label = { Text(if (editMode == "SET") "💵 Real Money (Dep ₹)" else "💵 Dep ₹ +/-") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = winningsDraft,
                    onValueChange = { winningsDraft = filterNum(it, true); formError = "" },
                    label = { Text(if (editMode == "SET") "🏆 Real Cash (Win ₹)" else "🏆 Cash ₹ +/-") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = bonusDraft,
                onValueChange = { bonusDraft = filterNum(it, true); formError = "" },
                label = { Text(if (editMode == "SET") "🎁 Bonus Cash (₹)" else "🎁 Bonus ₹ +/-") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("🪪 KYC Status:", color = Color(0xFFBFDBFE), fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("UNVERIFIED", "PENDING", "VERIFIED", "REJECTED").forEach { st ->
                    val sel = kycDraft.equals(st, true)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) Color(0xFF15803D) else Color(0xFF071333))
                            .border(1.dp, if (sel) Color.White else Color(0xFF334155), RoundedCornerShape(8.dp))
                            .clickable { kycDraft = st }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(st.take(6), color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp) }
                }
            }
            AdminSwitchRow("🚫 No Ads Active", noAdsDraft) { noAdsDraft = it }
            AdminSwitchRow("👑 Crown Pass VIP", kingPassDraft) { kingPassDraft = it }

            OutlinedTextField(
                value = reasonDraft,
                onValueChange = { reasonDraft = it },
                label = { Text("📝 Audit / Passbook Reason") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (formError.isNotBlank()) {
                Text(formError, color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            if (editMode == "SET") {
                RoyalGreenPillButton(
                    text = "💾 SAVE EXACT BALANCES LIVE",
                    onClick = {
                        if (coinsDraft.isBlank() || diamondsDraft.isBlank() || depositDraft.isBlank() || winningsDraft.isBlank() || bonusDraft.isBlank()) {
                            formError = "All balance fields must have a valid number (type 0 to zero out)."
                            return@RoyalGreenPillButton
                        }
                        val cVal = coinsDraft.toIntOrNull()
                        val dVal = diamondsDraft.toIntOrNull()
                        val depVal = depositDraft.toDoubleOrNull()
                        val winVal = winningsDraft.toDoubleOrNull()
                        val bonVal = bonusDraft.toDoubleOrNull()
                        if (cVal == null || dVal == null || depVal == null || winVal == null || bonVal == null) {
                            formError = "Invalid number format."
                            return@RoyalGreenPillButton
                        }
                        // Send ONLY fields that actually changed so live earnings aren't overwritten!
                        onSubmit(
                            "SET",
                            if (cVal != player.coins) cVal else null,
                            if (dVal != player.diamonds) dVal else null,
                            if (abs(depVal - player.cashDeposit) > 0.005) depVal else null,
                            if (abs(winVal - player.cashWinnings) > 0.005) winVal else null,
                            if (abs(bonVal - player.cashBonus) > 0.005) bonVal else null,
                            if (!kycDraft.equals(player.kycStatus, true)) kycDraft else null,
                            if (noAdsDraft != player.noAds) noAdsDraft else null,
                            if (kingPassDraft != player.kingPassActive) kingPassDraft else null,
                            reasonDraft.trim().ifBlank { "Admin User-Wise Wallet Edit" }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RoyalGreenPillButton(
                        text = "➕ CREDIT (+)",
                        onClick = {
                            onSubmit(
                                "DELTA",
                                abs(coinsDraft.toIntOrNull() ?: 0),
                                abs(diamondsDraft.toIntOrNull() ?: 0),
                                abs(depositDraft.toDoubleOrNull() ?: 0.0),
                                abs(winningsDraft.toDoubleOrNull() ?: 0.0),
                                abs(bonusDraft.toDoubleOrNull() ?: 0.0),
                                if (!kycDraft.equals(player.kycStatus, true)) kycDraft else null,
                                if (noAdsDraft != player.noAds) noAdsDraft else null,
                                if (kingPassDraft != player.kingPassActive) kingPassDraft else null,
                                reasonDraft.trim().ifBlank { "Admin Credit" }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFFDC2626))
                            .border(1.5.dp, Color(0xFFFCA5A5), RoundedCornerShape(24.dp))
                            .clickable {
                                onSubmit(
                                    "DELTA",
                                    -abs(coinsDraft.toIntOrNull() ?: 0),
                                    -abs(diamondsDraft.toIntOrNull() ?: 0),
                                    -abs(depositDraft.toDoubleOrNull() ?: 0.0),
                                    -abs(winningsDraft.toDoubleOrNull() ?: 0.0),
                                    -abs(bonusDraft.toDoubleOrNull() ?: 0.0),
                                    if (!kycDraft.equals(player.kycStatus, true)) kycDraft else null,
                                    if (noAdsDraft != player.noAds) noAdsDraft else null,
                                    if (kingPassDraft != player.kingPassActive) kingPassDraft else null,
                                    reasonDraft.trim().ifBlank { "Admin Deduction" }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) { Text("➖ DEDUCT (-)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp) }
                }
            }
        }
    }
}
