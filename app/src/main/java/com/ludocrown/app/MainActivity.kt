package com.ludocrown.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ludocrown.app.ads.InterstitialAdOverlay
import com.ludocrown.app.ads.RewardedAdOverlay
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.network.CloudVoiceManager
import com.ludocrown.app.network.LanMultiplayerManager
import com.ludocrown.app.notifications.NotificationHelper
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.screens.*
import com.ludocrown.app.ui.theme.LudoCrownTheme
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay

enum class AppDestination {
    SPLASH, AUTH_GATE, MAIN_SHELL, LUDO_GAME, SNAKES_LADDERS, SEVEN_UP_DOWN, TOURNAMENT, SPECTATE_OR_REPLAY, SUPER_ADMIN, CASH_ARENA, CASH_WALLET, SUPPORT_CENTER, ENTERPRISE_HUB
}

class MainActivity : ComponentActivity() {
    private lateinit var repository: GameRepository
    private lateinit var adminRepo: AdminRepository
    private lateinit var rmgRepo: RmgRepository
    private lateinit var soundEngine: SoundEngine
    private lateinit var lanManager: LanMultiplayerManager
    private lateinit var cloudManager: CloudMultiplayerManager
    private lateinit var cloudVoice: CloudVoiceManager
    private lateinit var dbApi: CloudDatabaseApi
    private lateinit var notifHelper: NotificationHelper
    private val serverBannedFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val deepLinkRoomFlow = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    private fun extractDeepLinkRoom(intent: android.content.Intent?) {
        val uri = intent?.data ?: return
        val segments = uri.pathSegments ?: emptyList()
        val room = when {
            uri.scheme.equals("ludocrown", true) && uri.host.equals("join", true) -> segments.firstOrNull()
            segments.size >= 2 && segments[0].equals("join", true) -> segments[1]
            else -> null
        }?.trim()?.uppercase()
        if (!room.isNullOrBlank()) {
            deepLinkRoomFlow.value = room
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkRoom(intent)
    }

    private fun applyAuthoritativeSync(sync: com.ludocrown.app.network.ServerWalletSync) {
        serverBannedFlow.value = sync.banned
        repository.applyServerWallet(
            cashDeposit = sync.cashDeposit,
            cashWinnings = sync.cashWinnings,
            cashBonus = sync.cashBonus,
            kycStatus = sync.kycStatus,
            referralCode = sync.referralCode,
            noAds = sync.noAds,
            kingPass = sync.kingPass,
            userCode = sync.userCode,
            vipTier = sync.vipTier,
            vipCashbackPct = sync.vipCashbackPct
        )
        var addedCoins = 0
        var addedDiamonds = 0
        var appliedSetEdit = false
        val notes = mutableListOf<String>()
        sync.claimedGrants.forEach { g ->
            if (repository.applyDeduplicatedWalletEdit(
                    grantId = g.grantId,
                    mode = g.mode,
                    coinsDelta = g.coinsDelta,
                    diamondsDelta = g.diamondsDelta,
                    setCoins = g.setCoins,
                    setDiamonds = g.setDiamonds
                )
            ) {
                if (g.mode.equals("SET", ignoreCase = true)) {
                    appliedSetEdit = true
                } else {
                    addedCoins += g.coinsDelta
                    addedDiamonds += g.diamondsDelta
                }
                if (g.note.isNotBlank()) notes.add(g.note)
            }
        }
        if (appliedSetEdit || addedCoins != 0 || addedDiamonds != 0) {
            adminRepo.logAudit(
                "WEB_ADMIN",
                if (appliedSetEdit) "ADMIN_WALLET_EDIT_APPLIED" else "DURABLE_GRANT_CLAIMED",
                "coins=${sync.coins}, diamonds=${sync.diamonds}, dep=₹${sync.cashDeposit}, cash=₹${sync.cashWinnings}"
            )
            val msg = if (appliedSetEdit) {
                "🪙${sync.coins} • 💎${sync.diamonds} • 💵₹${(sync.cashDeposit + sync.cashWinnings + sync.cashBonus).toInt()}" +
                    (if (notes.isNotEmpty()) " (${notes.last()})" else "")
            } else {
                buildString {
                    if (addedCoins != 0) append("${if (addedCoins > 0) "+" else ""}$addedCoins Coins ")
                    if (addedDiamonds != 0) append("${if (addedDiamonds > 0) "+" else ""}$addedDiamonds Diamonds ")
                    if (notes.isNotEmpty()) append("(${notes.last()})")
                }.trim()
            }
            notifHelper.sendNotification(
                if (appliedSetEdit) "💼 Admin Updated Your Wallet!" else "🎁 Admin Gift Received!",
                msg.ifBlank { "Wallet updated by Admin!" }
            )
        }
    }

    private fun refreshFromCloudNow(forceConfigFromMongo: Boolean = false) {
        dbApi.fetchAdminConfigFromMongo { json ->
            adminRepo.applyRemoteCloudConfig(json, forceFromMongo = forceConfigFromMongo)
        }
        dbApi.syncPlayerToMongo(repository.profile.value, repository.getAppliedGrantIds(), repository.deviceId) { sync ->
            applyAuthoritativeSync(sync)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0E2B68"))
        )
        repository = GameRepository(applicationContext)
        adminRepo = AdminRepository(applicationContext)
        rmgRepo = RmgRepository(applicationContext)
        soundEngine = SoundEngine(applicationContext)
        lanManager = LanMultiplayerManager()
        cloudManager = CloudMultiplayerManager()
        cloudVoice = CloudVoiceManager(cloudManager)
        dbApi = CloudDatabaseApi(applicationContext)
        dbApi.setAuthToken(repository.getAuthToken())
        notifHelper = NotificationHelper(applicationContext)

        dbApi.checkHealth()
        refreshFromCloudNow(forceConfigFromMongo = true)

        adminRepo.onPublishConfigToCloud = { cfg, json, action, details ->
            cloudManager.publishAdminConfig(json)
            dbApi.saveAdminConfigToMongo(cfg, action, details) { confirmedJson ->
                adminRepo.applyRemoteCloudConfig(confirmedJson, forceFromMongo = false)
                cloudManager.publishAdminConfig(confirmedJson)
            }
        }
        LiveMatchBridge.onSnapshotUpdated = { snap ->
            val snapJson = com.google.gson.Gson().toJson(snap)
            cloudManager.publishLiveMatchSnapshot(snapJson)
            // Fast Room-Scoped MongoDB mirror for ALL simultaneous matches so Web Admin Multi-Match Switcher loads instantly!
            dbApi.publishLiveMatchToMongo(snapJson, snap.roomCode)
            if (snap.roomCode.isNotBlank() && !snap.roomCode.startsWith("LOCAL_")) {
                dbApi.publishRoomHeartbeat(snap.roomCode, if (snap.active) snapJson else null, finished = !snap.active)
            }
        }
        cloudManager.onRemoteMatchDirectorCmd = { cmd, args ->
            when (cmd) {
                "REQ_STATE" -> {
                    LiveMatchBridge.republishCurrentState()
                }
                "SET_PLAYER_DICE" -> {
                    val p = args.split(",")
                    if (p.size >= 2) {
                        val seat = p[0].toIntOrNull() ?: 0
                        val value = p[1].toIntOrNull() ?: 0
                        val repeat = p.getOrNull(2) == "1"
                        LiveMatchBridge.dispatchCommand(AdminMatchCommand.SetPlayerDice(seat, value, repeat))
                        adminRepo.logAudit("WEB_ADMIN", "LIVE_PLAYER_DICE", "Seat $seat -> ${if (value == 0) "RNG" else value} (repeat=$repeat)")
                    }
                }
                "QUEUE_DICE" -> args.toIntOrNull()?.let { v ->
                    val seat = LiveMatchBridge.liveMatch.value?.currentTurnSeat ?: 0
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.SetPlayerDice(seat, v, false))
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_QUEUE_DICE", "Seat $seat -> $v")
                }
                "CLEAR_ALL_DICE" -> {
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.ClearAllDice)
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_CLEAR_DICE", "Reset all seats to Fair RNG")
                }
                "TELEPORT" -> {
                    val p = args.split(",")
                    if (p.size == 3) {
                        val seat = p[0].toIntOrNull() ?: 0
                        val tid = p[1].toIntOrNull() ?: 0
                        val prog = p[2].toIntOrNull() ?: 0
                        LiveMatchBridge.dispatchCommand(AdminMatchCommand.TeleportToken(seat, tid, prog))
                        adminRepo.logAudit("WEB_ADMIN", "LIVE_TELEPORT", "Seat $seat Goti #${tid + 1} -> $prog")
                    }
                }
                "FORCE_TURN" -> args.toIntOrNull()?.let {
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.ForceTurnSeat(it))
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_FORCE_TURN", "Turn -> Seat $it")
                }
                "PAUSE" -> {
                    val paused = args == "true"
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.SetPaused(paused))
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_PAUSE", "paused=$paused")
                }
                "DECLARE_WINNER" -> args.toIntOrNull()?.let {
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.DeclareWinner(it))
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_WINNER", "Winner Seat $it")
                }
            }
        }
        cloudManager.onVoiceEvent = { payload -> cloudVoice.handleIncomingVoicePayload(payload) }
        cloudManager.onCloudProfileReceived = { b64 -> repository.importSyncCode(b64) }
        cloudManager.onRemoteAdminConfigReceived = { json -> adminRepo.applyRemoteCloudConfig(json, forceFromMongo = false) }
        cloudManager.onRemoteAdminGrantReceived = { targetPid, coins, diamonds, note, grantId ->
            val curProf = repository.profile.value
            val myId = curProf.linkedEmail.ifBlank { curProf.name }
            val isForMe = targetPid.equals("ALL", ignoreCase = true) ||
                targetPid.equals(myId, ignoreCase = true) ||
                targetPid.equals(curProf.name, ignoreCase = true)
            if (isForMe && repository.applyDeduplicatedGrant(grantId, coins, diamonds)) {
                adminRepo.logAudit("WEB_ADMIN", "REMOTE_GRANT", "Target=$targetPid: +$coins coins, +$diamonds diamonds ($note)")
                notifHelper.sendNotification("🎁 Admin Gift Received!", note.ifBlank { "+$coins Coins & +$diamonds Diamonds credited!" })
            }
        }
        cloudManager.onRemoteCashSyncReceived = { pid, message ->
            val myId = repository.profile.value.linkedEmail.ifBlank { repository.profile.value.name }
            if (pid.equals(myId, ignoreCase = true) || pid.equals(repository.profile.value.name, ignoreCase = true) || pid == "ALL") {
                dbApi.refreshPlayerRmgData(myId) { deps, wdrs, txns, wallet ->
                    rmgRepo.updateMyDeposits(deps)
                    rmgRepo.updateMyWithdrawals(wdrs)
                    rmgRepo.replacePassbookFromMongo(txns)
                    wallet?.let {
                        repository.applyServerWallet(it.cashDeposit, it.cashWinnings, it.cashBonus, it.kycStatus, it.referralCode)
                    }
                }
                // Also immediately claim any pending Admin Coins/Diamonds/Cash edit from MongoDB!
                refreshFromCloudNow(forceConfigFromMongo = false)
                notifHelper.sendNotification("💼 Wallet Updated by Admin!", message)
            }
        }
        cloudManager.ensureConnected()
        extractDeepLinkRoom(intent)

        setContent {
            LudoCrownTheme {
                LudoCrownApp(
                    repository, adminRepo, rmgRepo, soundEngine, lanManager, cloudManager, cloudVoice, dbApi, notifHelper,
                    serverBannedFlow = serverBannedFlow,
                    deepLinkRoomFlow = deepLinkRoomFlow,
                    onConsumeDeepLink = { deepLinkRoomFlow.value = null },
                    onApplyServerSync = { applyAuthoritativeSync(it) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        cloudManager.ensureConnected()
        LiveMatchBridge.republishCurrentState()
        refreshFromCloudNow(forceConfigFromMongo = true)
    }

    override fun onDestroy() {
        super.onDestroy()
        soundEngine.release()
        lanManager.stopAll()
        cloudVoice.stopAll()
        cloudManager.disconnect()
    }
}

@Composable
private fun LudoCrownApp(
    repo: GameRepository,
    adminRepo: AdminRepository,
    rmgRepo: RmgRepository,
    sound: SoundEngine,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    cloudVoice: CloudVoiceManager,
    dbApi: CloudDatabaseApi,
    notifHelper: NotificationHelper,
    serverBannedFlow: kotlinx.coroutines.flow.StateFlow<Boolean>,
    deepLinkRoomFlow: kotlinx.coroutines.flow.StateFlow<String?>,
    onConsumeDeepLink: () -> Unit,
    onApplyServerSync: (com.ludocrown.app.network.ServerWalletSync) -> Unit
) {
    val profile by repo.profile.collectAsState()
    val adminConfig by adminRepo.config.collectAsState()
    val serverBanned by serverBannedFlow.collectAsState()
    val deepLinkRoom by deepLinkRoomFlow.collectAsState()
    val auditLogs by adminRepo.auditLogs.collectAsState()
    val dbStatus by dbApi.status.collectAsState()
    val passbook by rmgRepo.passbook.collectAsState()
    val myDeposits by rmgRepo.myDeposits.collectAsState()
    val myWithdrawals by rmgRepo.myWithdrawals.collectAsState()
    val allAdminDeposits by rmgRepo.allDeposits.collectAsState()
    val allAdminWithdrawals by rmgRepo.allWithdrawals.collectAsState()
    val allAdminKycs by rmgRepo.allKycs.collectAsState()
    val rmgKpis by rmgRepo.kpis.collectAsState()
    var mongoLeaderboard by remember { mutableStateOf<List<com.ludocrown.app.network.LiveLeaderboardEntry>>(emptyList()) }
    var dbPlayers by remember { mutableStateOf<List<com.ludocrown.app.network.RegisteredPlayerSummary>>(emptyList()) }
    var liveCounts by remember { mutableStateOf(LiveLobbyCounts()) }
    val history by repo.history.collectAsState()
    val friends by repo.friends.collectAsState()
    val chatMessages by repo.chatMessages.collectAsState()
    val addaRooms by repo.addaRooms.collectAsState()
    val cloudState by cloudManager.state.collectAsState()

    var destination by remember { mutableStateOf(AppDestination.SPLASH) }
    var selectedTab by remember { mutableStateOf(BottomTab.HOME) }
    var inventoryInitialCat by remember { mutableStateOf(InventoryCategory.DICE) }
    var activeSetupModal by remember { mutableStateOf(ActiveSetupModal.NONE) }
    var activeMatchConfig by remember { mutableStateOf<GameLaunchConfig?>(null) }
    var restoredMatchState by remember { mutableStateOf<com.ludocrown.app.engine.MatchState?>(null) }
    var pendingRecovery by remember { mutableStateOf<MatchRecoveryPayload?>(null) }
    var dismissedOptionalUpdate by remember { mutableStateOf(false) }
    val gson = remember { com.google.gson.Gson() }
    var matchNonce by remember { mutableIntStateOf(0) }
    var tournamentRound by remember { mutableIntStateOf(0) }
    var tournamentIsCashCup by remember { mutableStateOf(false) }
    var tournamentCashEntry by remember { mutableIntStateOf(100) }
    var sevenUpStartCash by remember { mutableStateOf(false) }
    var snakesStartCash by remember { mutableStateOf(false) }
    var spectateIsLive by remember { mutableStateOf(true) }
    var activeReplayRecord by remember { mutableStateOf<MatchRecord?>(null) }

    val playerId = profile.linkedEmail.ifBlank { profile.name }

    fun refreshMyRmg() {
        dbApi.refreshPlayerRmgData(playerId) { deps, wdrs, txns, wallet ->
            rmgRepo.updateMyDeposits(deps)
            rmgRepo.updateMyWithdrawals(wdrs)
            rmgRepo.replacePassbookFromMongo(txns)
            wallet?.let {
                repo.applyServerWallet(it.cashDeposit, it.cashWinnings, it.cashBonus, it.kycStatus, it.referralCode)
            }
        }
    }

    fun refreshAdminRmgQueues() {
        dbApi.fetchAdminRmgQueues { deps, wdrs, kycs, kpis ->
            rmgRepo.updateAdminQueues(deps, wdrs, kycs, kpis)
        }
    }

    fun chargeCashStake(amountInr: Double, type: String, note: String): CashSplitResult {
        val split = repo.debitCashEntry(amountInr, adminConfig.bonusUsablePercent)
        if (!split.ok) return split
        rmgRepo.appendLocalTxn(type = type, amountInr = -amountInr, bucket = "MIXED", note = note)
        dbApi.logCashTransactionToMongo(
            playerId = playerId,
            playerName = profile.name,
            type = type,
            amountInr = -amountInr,
            depositDelta = -split.usedDeposit,
            winningsDelta = -split.usedWinnings,
            bonusDelta = -split.usedBonus,
            rakeInr = 0.0,
            bucket = "MIXED",
            note = note
        )
        return split
    }

    fun creditCashWin(
        payoutInr: Double,
        rakeInr: Double,
        stakeInr: Double,
        type: String,
        gameType: String,
        pickLabel: String,
        odds: Double,
        note: String
    ) {
        repo.creditCashWinnings(payoutInr)
        rmgRepo.appendLocalTxn(type = type, amountInr = payoutInr, bucket = "WINNINGS", rakeInr = rakeInr, note = note)
        dbApi.logCashTransactionToMongo(
            playerId = playerId,
            playerName = profile.name,
            type = type,
            amountInr = payoutInr,
            depositDelta = 0.0,
            winningsDelta = payoutInr,
            bonusDelta = 0.0,
            rakeInr = rakeInr,
            bucket = "WINNINGS",
            note = note,
            gameType = gameType,
            stakeInr = stakeInr,
            pickLabel = pickLabel,
            odds = odds,
            payoutInr = payoutInr,
            won = true
        )
    }

    fun logCashLoss(stakeInr: Double, gameType: String, pickLabel: String) {
        dbApi.logCashTransactionToMongo(
            playerId = playerId,
            playerName = profile.name,
            type = "BET_SETTLED",
            amountInr = 0.0,
            depositDelta = 0.0,
            winningsDelta = 0.0,
            bonusDelta = 0.0,
            rakeInr = 0.0,
            bucket = "MIXED",
            note = "Cash Bet Lost ($gameType • $pickLabel)",
            gameType = gameType,
            stakeInr = stakeInr,
            pickLabel = pickLabel,
            odds = 0.0,
            payoutInr = 0.0,
            won = false
        )
    }

    var showSettings by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(false) }
    var showSpinWheel by remember { mutableStateOf(false) }
    var showStoreDeals by remember { mutableStateOf(false) }
    var focusStoreSku by remember { mutableStateOf<StoreSkuItem?>(null) }
    var showLeaderboard by remember { mutableStateOf(false) }
    var showCloudAccount by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var voiceAnnouncerOn by remember { mutableStateOf(true) }

    var rewardedAdTask by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var showInterstitial by remember { mutableStateOf(false) }
    var toastMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profile.soundFx, profile.bgMusic, profile.vibration, voiceAnnouncerOn) {
        sound.sfxEnabled = profile.soundFx
        sound.vibrationEnabled = profile.vibration
        sound.voiceAnnouncerEnabled = voiceAnnouncerOn
        sound.updateMusic(profile.bgMusic)
    }

    // Sync Player Profile to real MongoDB Atlas whenever wallet/level/wins change (preserving durable grants!)
    LaunchedEffect(profile.coins, profile.diamonds, profile.gamesWon, profile.level, profile.name) {
        dbApi.syncPlayerToMongo(profile, repo.getAppliedGrantIds(), repo.deviceId) { sync ->
            onApplyServerSync(sync)
        }
        dbApi.fetchLeaderboardFromMongo { list -> mongoLeaderboard = list }
    }

    // Auto-Reconnect Check on App Launch: check local & MongoDB for unfinished active match!
    LaunchedEffect(playerId) {
        val localRec = repo.loadLocalMatchRecovery()
        if (localRec != null) {
            pendingRecovery = localRec
        } else {
            dbApi.checkMatchRecoveryFromMongo(playerId) { rec ->
                if (rec != null) pendingRecovery = rec
            }
        }
    }

    // Periodically pull live Admin Config (Maintenance Mode / Flags) + Pending Player Grants from MongoDB Atlas!
    LaunchedEffect(playerId, adminConfig.maintenanceMode) {
        while (true) {
            delay(if (adminConfig.maintenanceMode) 4_000L else 7_000L)
            dbApi.fetchAdminConfigFromMongo { json ->
                adminRepo.applyRemoteCloudConfig(json, forceFromMongo = false)
            }
            dbApi.syncPlayerToMongo(repo.profile.value, repo.getAppliedGrantIds(), repo.deviceId) { sync ->
                onApplyServerSync(sync)
                if (sync.claimedGrants.isNotEmpty()) {
                    val hasSet = sync.claimedGrants.any { it.mode.equals("SET", true) }
                    if (hasSet) {
                        toastMsg = "💼 Admin Updated Wallet: 🪙${sync.coins} • 💎${sync.diamonds} • 💵₹${(sync.cashDeposit + sync.cashWinnings + sync.cashBonus).toInt()}"
                    } else {
                        val totC = sync.claimedGrants.sumOf { it.coinsDelta }
                        val totD = sync.claimedGrants.sumOf { it.diamondsDelta }
                        if (totC != 0 || totD != 0) {
                            toastMsg = "🎁 Admin Credit: ${if (totC >= 0) "+" else ""}$totC 🪙${if (totD != 0) " ${if (totD >= 0) "+" else ""}$totD 💎" else ""}!"
                        }
                    }
                }
            }
        }
    }

    // Periodically pull REAL active room & live player counts (ZERO fake numbers!)
    LaunchedEffect(Unit) {
        while (true) {
            dbApi.fetchActiveRooms { _, counts -> liveCounts = counts }
            delay(10_000)
        }
    }

    // Deep-Link Auto-Join Room (`ludocrown://join/ROOMCODE` or `https://ludo-crown-admin.vercel.app/join/ROOMCODE`)
    LaunchedEffect(deepLinkRoom, destination) {
        val rc = deepLinkRoom ?: return@LaunchedEffect
        if (destination == AppDestination.SPLASH) return@LaunchedEffect
        onConsumeDeepLink()
        toastMsg = "🔗 Deep-Link: Joining Room $rc..."
        dbApi.joinPrivateRoom(rc, playerId, profile.name) { ok, room, seatIdx, err ->
            if (ok && room != null) {
                restoredMatchState = null
                activeMatchConfig = room.toGameLaunchConfig(playerId, seatIdx)
                matchNonce++
                destination = AppDestination.LUDO_GAME
            } else {
                toastMsg = err.ifBlank { "Room $rc not found or already closed" }
            }
        }
    }

    // Periodically send live telemetry heartbeat to Web Admin Dashboard
    LaunchedEffect(cloudState.connected, profile.coins, profile.diamonds, profile.gamesWon) {
        if (cloudState.connected) {
            cloudManager.publishAdminTelemetry(
                playerName = profile.name,
                coins = profile.coins,
                diamonds = profile.diamonds,
                wins = profile.gamesWon,
                level = profile.level,
                version = "7.2.0"
            )
        }
    }

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2400)
            toastMsg = null
        }
    }

    LaunchedEffect(Unit) {
        delay(950)
        destination = if (repo.hasPassedAuthGate()) AppDestination.MAIN_SHELL else AppDestination.AUTH_GATE
    }

    BackHandler(
        enabled = destination != AppDestination.MAIN_SHELL ||
            activeSetupModal != ActiveSetupModal.NONE ||
            showSettings || showProfile || showRules || showTutorial || showSpinWheel ||
            showStoreDeals || showLeaderboard || showCloudAccount || showHistory
    ) {
        when {
            showSettings -> showSettings = false
            showProfile -> showProfile = false
            showRules -> showRules = false
            showTutorial -> showTutorial = false
            showSpinWheel -> showSpinWheel = false
            showStoreDeals -> { showStoreDeals = false; focusStoreSku = null }
            showLeaderboard -> showLeaderboard = false
            showCloudAccount -> showCloudAccount = false
            showHistory -> showHistory = false
            activeSetupModal != ActiveSetupModal.NONE -> activeSetupModal = ActiveSetupModal.NONE
            destination == AppDestination.SNAKES_LADDERS ||
                destination == AppDestination.SEVEN_UP_DOWN ||
                destination == AppDestination.TOURNAMENT ||
                destination == AppDestination.SPECTATE_OR_REPLAY ||
                destination == AppDestination.SUPER_ADMIN ||
                destination == AppDestination.CASH_ARENA ||
                destination == AppDestination.CASH_WALLET ||
                destination == AppDestination.SUPPORT_CENTER ||
                destination == AppDestination.ENTERPRISE_HUB -> destination = AppDestination.MAIN_SHELL
            destination == AppDestination.LUDO_GAME -> {
                lanManager.stopAll()
                cloudVoice.stopAll()
                destination = AppDestination.MAIN_SHELL
            }
        }
    }

    fun applyLoggedInAccount(plObj: org.json.JSONObject, authToken: String, respMsg: String) {
        if (authToken.isNotBlank()) {
            repo.saveAuthToken(authToken)
            dbApi.setAuthToken(authToken)
        }
        repo.markAuthGatePassed(true)
        val ownedSet = mutableSetOf<String>()
        plObj.optJSONArray("ownedItems")?.let { arr ->
            for (i in 0 until arr.length()) ownedSet.add(arr.optString(i))
        }
        repo.applyFullCloudAccount(
            playerId = plObj.optString("playerId", profile.linkedEmail),
            name = plObj.optString("name", profile.name),
            userCode = plObj.optString("userCode", ""),
            loginProvider = plObj.optString("loginProvider", "Account"),
            coins = plObj.optInt("coins", profile.coins),
            diamonds = plObj.optInt("diamonds", profile.diamonds),
            level = plObj.optInt("level", profile.level),
            xp = plObj.optInt("xp", profile.xp),
            gamesPlayed = plObj.optInt("gamesPlayed", profile.gamesPlayed),
            gamesWon = plObj.optInt("gamesWon", profile.gamesWon),
            captures = plObj.optInt("captures", profile.captures),
            noAds = plObj.optBoolean("noAds", profile.noAds),
            kingPass = plObj.optBoolean("kingPassActive", profile.kingPassActive),
            cashDeposit = plObj.optDouble("cashDeposit", profile.cashDeposit),
            cashWinnings = plObj.optDouble("cashWinnings", profile.cashWinnings),
            cashBonus = plObj.optDouble("cashBonus", profile.cashBonus),
            kycStatus = plObj.optString("kycStatus", profile.kycStatus),
            referralCode = plObj.optString("referralCode", profile.referralCode),
            vipTier = plObj.optString("vipTier", "BRONZE"),
            vipCashbackPct = plObj.optInt("vipCashbackPct", 0),
            ownedItems = ownedSet
        )
        refreshMyRmg()
        toastMsg = "🔐 $respMsg"
        showCloudAccount = false
        destination = AppDestination.MAIN_SHELL
    }

    fun performLogoutSwitchAccount() {
        showSettings = false
        showCloudAccount = false
        dbApi.setAuthToken("")
        repo.logoutAndResetForSwitch()
        toastMsg = "🚪 Logged out — Login or Register another account!"
        destination = AppDestination.AUTH_GATE
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (destination) {
            AppDestination.AUTH_GATE -> {
                AuthGateScreen(
                    profile = profile,
                    deviceId = repo.deviceId,
                    dbApi = dbApi,
                    onAuthSuccess = { plObj, tok, msg -> applyLoggedInAccount(plObj, tok, msg) },
                    onContinueAsGuest = {
                        repo.markAuthGatePassed(true)
                        destination = AppDestination.MAIN_SHELL
                    }
                )
            }

            AppDestination.SPLASH -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(LudoPalette.BgRadialCenter, LudoPalette.BgRadialEdge))),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LudoCrownHeroLogo()
                        Spacer(Modifier.height(10.dp))
                        OutlinedArcadeText("ROYAL BOARD ARENA", fontSize = 15.sp, color = LudoPalette.GoldText)
                    }
                }
            }

            AppDestination.ENTERPRISE_HUB -> {
                EnterpriseHubScreen(
                    profile = profile,
                    adminConfig = adminConfig,
                    dbApi = dbApi,
                    onCreditBonusCash = { repo.creditCashBonus(it) },
                    onCreditWinningsCash = { repo.creditCashWinnings(it) },
                    onCreditCoins = { repo.addCoins(it) },
                    onCreditDiamonds = { repo.addDiamonds(it) },
                    onUpdateDailyDepositLimit = { cap ->
                        repo.updateProfile { it.copy(dailyDepositLimitInr = cap) }
                        dbApi.syncPlayerToMongo(repo.profile.value, repo.getAppliedGrantIds(), repo.deviceId)
                    },
                    onShowToast = { toastMsg = it },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.SUPPORT_CENTER -> {
                SupportCenterScreen(
                    profile = profile,
                    dbApi = dbApi,
                    onShowToast = { toastMsg = it },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.CASH_ARENA -> {
                CashArenaScreen(
                    profile = profile,
                    adminConfig = adminConfig,
                    cloudManager = cloudManager,
                    dbApi = dbApi,
                    onOpenWallet = { destination = AppDestination.CASH_WALLET },
                    onStartCashLudoMatch = { cfg ->
                        val split = chargeCashStake(cfg.cashEntryInr, "MATCH_ENTRY", "Cash Ludo ${cfg.seats.size}P (${cfg.variant.label})")
                        if (!split.ok) {
                            toastMsg = split.error
                            destination = AppDestination.CASH_WALLET
                        } else {
                            val rc = cfg.roomCode ?: "CASH_${System.currentTimeMillis()}"
                            if (cfg.roomCode != null) cloudManager.joinRoomChannel(cfg.roomCode, profile.name)
                            // Server-Side Cash Escrow Lock (Anti-Cheat + VIP Cashback eligibility!)
                            dbApi.lockCashEscrowInMongo(
                                playerId = playerId,
                                playerName = profile.name,
                                roomCode = rc,
                                entryInr = cfg.cashEntryInr,
                                prizePoolInr = cfg.cashPrizePoolInr,
                                rakeInr = cfg.cashRakeInr,
                                gameType = "LUDO_${cfg.variant.name}"
                            ) { ok, escId, _ ->
                                if (ok && escId.isNotBlank()) {
                                    activeMatchConfig = activeMatchConfig?.copy(activeEscrowId = escId)
                                }
                            }
                            restoredMatchState = null
                            activeMatchConfig = cfg
                            matchNonce++
                            destination = AppDestination.LUDO_GAME
                        }
                    },
                    onOpenLiveSideBetting = {
                        spectateIsLive = true
                        activeReplayRecord = null
                        destination = AppDestination.SPECTATE_OR_REPLAY
                    },
                    onOpenCashSevenUpDown = {
                        sevenUpStartCash = true
                        destination = AppDestination.SEVEN_UP_DOWN
                    },
                    onOpenCashSnakes = {
                        snakesStartCash = true
                        destination = AppDestination.SNAKES_LADDERS
                    },
                    onOpenCashTournament = {
                        tournamentIsCashCup = true
                        destination = AppDestination.TOURNAMENT
                    },
                    onShowToast = { toastMsg = it },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.CASH_WALLET -> {
                CashWalletScreen(
                    profile = profile,
                    adminConfig = adminConfig,
                    passbook = passbook,
                    myDeposits = myDeposits,
                    myWithdrawals = myWithdrawals,
                    onRefreshWallet = { refreshMyRmg() },
                    onSubmitDeposit = { amt, utr, upiApp, isTest ->
                        dbApi.submitDeposit(playerId, profile.name, amt, utr, upiApp, isTest) { ok, msg, autoApproved, reqItem ->
                            if (ok) {
                                if (autoApproved) {
                                    repo.creditCashDeposit(amt.toDouble())
                                    rmgRepo.appendLocalTxn("DEPOSIT", amt.toDouble(), "DEPOSIT", "⚡ Instant Test Deposit ₹$amt")
                                    sound.playCoinReward()
                                } else {
                                    rmgRepo.appendLocalTxn("DEPOSIT", amt.toDouble(), "DEPOSIT", "UPI UTR $utr (Pending Approval)", status = "PENDING")
                                }
                                reqItem?.let { rmgRepo.updateMyDeposits(listOf(it) + myDeposits) }
                                refreshMyRmg()
                            }
                            toastMsg = msg
                        }
                    },
                    onSubmitWithdrawal = { amt, method, upi, bankAcc, ifsc, holder ->
                        if (profile.cashWinnings < amt) {
                            toastMsg = "Insufficient Withdrawable Winnings!"
                            return@CashWalletScreen
                        }
                        dbApi.submitWithdrawal(playerId, profile.name, amt, method, upi, bankAcc, ifsc, holder) { ok, msg, item ->
                            if (ok) {
                                repo.updateProfile { it.copy(cashWinnings = (it.cashWinnings - amt).coerceAtLeast(0.0)) }
                                rmgRepo.appendLocalTxn("WITHDRAW", -amt.toDouble(), "WINNINGS", "Withdraw ₹$amt via $method (Pending)", status = "PENDING")
                                item?.let { rmgRepo.updateMyWithdrawals(listOf(it) + myWithdrawals) }
                                refreshMyRmg()
                            }
                            toastMsg = msg
                        }
                    },
                    onSubmitKyc = { fullName, pan, aadhaar4, upi, bank, ifsc ->
                        dbApi.submitKyc(playerId, profile.name, fullName, pan, aadhaar4, upi, bank, ifsc) { ok, msg ->
                            if (ok) {
                                repo.updateProfile {
                                    it.copy(
                                        kycStatus = "PENDING",
                                        kycFullName = fullName,
                                        kycPan = pan,
                                        kycAadhaarLast4 = aadhaar4,
                                        kycUpiId = upi
                                    )
                                }
                            }
                            toastMsg = msg
                        }
                    },
                    onApplyReferral = { code ->
                        dbApi.applyReferralCode(playerId, code, adminConfig.referralBonusInr, repo.deviceId) { ok, msg, bonus ->
                            if (ok) {
                                repo.updateProfile { it.copy(referredBy = code, cashBonus = it.cashBonus + bonus) }
                                rmgRepo.appendLocalTxn("REFERRAL_BONUS", bonus, "BONUS", "🎁 Referral Bonus ($code)")
                                sound.playCoinReward()
                            }
                            toastMsg = msg
                        }
                    },
                    onShowToast = { toastMsg = it },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.SUPER_ADMIN -> {
                SuperAdminConsoleScreen(
                    adminConfig = adminConfig,
                    auditLogs = auditLogs,
                    profile = profile,
                    friends = friends,
                    cloudState = cloudState,
                    allDeposits = allAdminDeposits,
                    allWithdrawals = allAdminWithdrawals,
                    allKycs = allAdminKycs,
                    rmgKpis = rmgKpis,
                    dbPlayers = dbPlayers,
                    onRefreshDbPlayers = {
                        dbApi.fetchAllPlayersFromMongo { list -> dbPlayers = list }
                    },
                    onAdminGrantUser = { targetPid, targetName, coinsD, diamondsD ->
                        dbApi.adminPatchPlayerInMongo(
                            targetPlayerId = targetPid,
                            coinsDelta = coinsD,
                            diamondsDelta = diamondsD,
                            reason = "In-App Super Admin Gift"
                        ) { ok, grantId ->
                            if (ok) {
                                cloudManager.publishRemoteGrant(targetPid, coinsD, diamondsD, "Admin Gift +$coinsD Coins!", grantId)
                                if (targetPid.equals(playerId, true) || targetPid.equals(profile.name, true)) {
                                    repo.applyDeduplicatedGrant(grantId, coinsD, diamondsD)
                                }
                                dbApi.fetchAllPlayersFromMongo { list -> dbPlayers = list }
                                toastMsg = "🪙 Credited +$coinsD Coins to $targetName!"
                            } else {
                                toastMsg = "⚠️ Failed to update $targetName in MongoDB"
                            }
                        }
                    },
                    onAdminEditUserWallet = { targetPid, targetName, mode, coinsVal, diamondsVal, depVal, winVal, bonVal, kycVal, noAdsVal, kingPassVal, reasonText ->
                        dbApi.adminEditUserWalletInMongo(
                            targetPlayerId = targetPid,
                            mode = mode,
                            coins = coinsVal,
                            diamonds = diamondsVal,
                            cashDeposit = depVal,
                            cashWinnings = winVal,
                            cashBonus = bonVal,
                            kycStatus = kycVal,
                            noAds = noAdsVal,
                            kingPassActive = kingPassVal,
                            reason = reasonText
                        ) { ok, grantId, updated, errMsg ->
                            if (ok) {
                                val u = updated
                                val summary = if (u != null) {
                                    "🪙${u.coins} • 💎${u.diamonds} • Dep ₹${u.cashDeposit.toInt()} • Cash ₹${u.cashWinnings.toInt()} • Bon ₹${u.cashBonus.toInt()}"
                                } else "Wallet updated!"
                                cloudManager.publishCashSyncPush(targetPid, "💼 Admin Updated Wallet: $summary")
                                if (!mode.equals("SET", true) && grantId.isNotBlank() && ((coinsVal ?: 0) != 0 || (diamondsVal ?: 0) != 0)) {
                                    cloudManager.publishRemoteGrant(targetPid, coinsVal ?: 0, diamondsVal ?: 0, reasonText, grantId)
                                }
                                if (targetPid.equals(playerId, true) || targetPid.equals(profile.name, true)) {
                                    if (grantId.isNotBlank()) {
                                        repo.applyDeduplicatedWalletEdit(
                                            grantId = grantId,
                                            mode = mode,
                                            coinsDelta = if (mode.equals("SET", true)) 0 else (coinsVal ?: 0),
                                            diamondsDelta = if (mode.equals("SET", true)) 0 else (diamondsVal ?: 0),
                                            setCoins = if (mode.equals("SET", true)) coinsVal else null,
                                            setDiamonds = if (mode.equals("SET", true)) diamondsVal else null
                                        )
                                    }
                                    if (u != null) {
                                        repo.updateProfile { cur ->
                                            cur.copy(
                                                cashDeposit = u.cashDeposit.coerceAtLeast(0.0),
                                                cashWinnings = u.cashWinnings.coerceAtLeast(0.0),
                                                cashBonus = u.cashBonus.coerceAtLeast(0.0),
                                                kycStatus = u.kycStatus.ifBlank { cur.kycStatus },
                                                noAds = u.noAds,
                                                kingPassActive = u.kingPassActive
                                            )
                                        }
                                    }
                                    refreshMyRmg()
                                }
                                adminRepo.logAudit("ANDROID_ADMIN", "USER_WALLET_EDIT", "$targetName ($targetPid): $summary")
                                dbApi.fetchAllPlayersFromMongo { list -> dbPlayers = list }
                                toastMsg = "✅ Updated $targetName: $summary"
                            } else {
                                toastMsg = "⚠️ ${errMsg.ifBlank { "Failed to update $targetName" }}"
                            }
                        }
                    },
                    onAdminToggleBanUser = { targetPid, targetName, banNow ->
                        dbApi.adminPatchPlayerInMongo(
                            targetPlayerId = targetPid,
                            banned = banNow,
                            reason = if (banNow) "Banned by Android Admin" else "Unbanned by Android Admin"
                        ) { ok, _ ->
                            if (ok) {
                                dbApi.fetchAllPlayersFromMongo { list -> dbPlayers = list }
                                toastMsg = if (banNow) "🚫 Banned $targetName" else "✅ Unbanned $targetName"
                            }
                        }
                    },
                    onRefreshAdminRmg = { refreshAdminRmgQueues() },
                    onAdminDepositAction = { reqId, targetPid, amt, action ->
                        dbApi.processDepositAdmin(reqId, action) { ok ->
                            if (ok) {
                                cloudManager.publishCashSyncPush(targetPid, if (action == "APPROVE") "✅ Deposit ₹${amt.toInt()} Approved!" else "❌ Deposit Rejected")
                                if (targetPid.equals(playerId, true) && action == "APPROVE") repo.creditCashDeposit(amt)
                                refreshAdminRmgQueues()
                                toastMsg = "📥 Deposit $action!"
                            }
                        }
                    },
                    onAdminWithdrawAction = { reqId, targetPid, amt, action ->
                        val utr = "UPI${System.currentTimeMillis().toString().takeLast(8)}"
                        dbApi.processWithdrawalAdmin(reqId, action, if (action == "APPROVE") utr else "") { ok ->
                            if (ok) {
                                cloudManager.publishCashSyncPush(targetPid, if (action == "APPROVE") "💸 Withdrawal ₹${amt.toInt()} Paid!" else "↩️ Withdrawal Refunded")
                                if (targetPid.equals(playerId, true) && action == "REJECT") repo.creditCashWinnings(amt)
                                refreshAdminRmgQueues()
                                toastMsg = "💸 Withdrawal $action!"
                            }
                        }
                    },
                    onAdminKycAction = { targetPid, action ->
                        dbApi.processKycAdmin(targetPid, action) { ok ->
                            if (ok) {
                                cloudManager.publishCashSyncPush(targetPid, if (action == "VERIFY") "🪪 KYC Verified!" else "❌ KYC Rejected")
                                if (targetPid.equals(playerId, true)) repo.updateProfile { it.copy(kycStatus = if (action == "VERIFY") "VERIFIED" else "REJECTED") }
                                refreshAdminRmgQueues()
                                toastMsg = "🪪 KYC $action!"
                            }
                        }
                    },
                    onAdjustPlayerCash = { depD, winD, bonD ->
                        if (depD != 0.0) repo.creditCashDeposit(depD)
                        if (winD != 0.0) repo.creditCashWinnings(winD)
                        if (bonD != 0.0) repo.creditCashBonus(bonD)
                        val tot = depD + winD + bonD
                        val bkt = when { winD != 0.0 -> "WINNINGS"; bonD != 0.0 -> "BONUS"; else -> "DEPOSIT" }
                        rmgRepo.appendLocalTxn("ADMIN_ADJUST", tot, bkt, "🛡️ Super Admin INR Credit")
                        dbApi.logCashTransactionToMongo(playerId, profile.name, "ADMIN_ADJUST", tot, depD, winD, bonD, 0.0, bkt, "In-App Super Admin Credit")
                        adminRepo.logAudit("ANDROID", "CASH_ADJUST", "Dep +₹$depD, Win +₹$winD, Bon +₹$bonD")
                        toastMsg = "💵 Credited ${RmgWalletMath.formatInr(tot)} to $bkt!"
                    },
                    onUpdateConfig = { action, details, transform ->
                        adminRepo.updateConfig(action, details, source = "ANDROID", broadcastToCloud = true, transform = transform)
                        toastMsg = "🛡️ Applied & Synced: $action"
                    },
                    onAdjustPlayerWallet = { coinsD, diamondsD, xpD ->
                        repo.updateProfile { cur ->
                            cur.copy(
                                coins = (cur.coins + coinsD).coerceAtLeast(0),
                                diamonds = (cur.diamonds + diamondsD).coerceAtLeast(0),
                                xp = cur.xp + xpD,
                                seasonXp = cur.seasonXp + xpD
                            )
                        }
                        adminRepo.logAudit("ANDROID", "WALLET_ADJUST", "+$coinsD coins, +$diamondsD diamonds, +$xpD XP")
                        toastMsg = "💰 Wallet updated!"
                    },
                    onUnlockAllCosmetics = {
                        val allIds = GameCatalog.diceSkins.map { it.id } +
                            GameCatalog.tokenSkins.map { it.id } +
                            GameCatalog.boardThemes.map { it.id } +
                            GameCatalog.avatars.map { it.id } +
                            GameCatalog.frames.map { it.id } +
                            GameCatalog.emojis.map { it.id } +
                            GameCatalog.quickChats.map { it.id }
                        repo.updateProfile { cur -> cur.copy(ownedItems = cur.ownedItems + allIds) }
                        adminRepo.logAudit("ANDROID", "UNLOCK_ALL_COSMETICS", "Unlocked ${allIds.size} items")
                        toastMsg = "🔓 All 50+ Cosmetics Unlocked!"
                    },
                    onTogglePlayerVipNoAds = { noAds, kingPass ->
                        repo.updateProfile { cur -> cur.copy(noAds = noAds, kingPassActive = kingPass) }
                        adminRepo.logAudit("ANDROID", "VIP_OVERRIDE", "noAds=$noAds, kingPass=$kingPass")
                    },
                    onResetDailyLimits = {
                        repo.updateProfile { cur -> cur.copy(lastDailyBonusEpochDay = 0L, freeSpinsLeft = 5, claimedGoalIds = emptySet()) }
                        adminRepo.logAudit("ANDROID", "RESET_DAILY", "Refilled 5 spins & reset daily bonus")
                        toastMsg = "🔄 Daily Bonus & 5 Spins refilled!"
                    },
                    onOpenLiveSpectate = {
                        spectateIsLive = true
                        activeReplayRecord = null
                        destination = AppDestination.SPECTATE_OR_REPLAY
                    },
                    onSendTestPush = { msg ->
                        notifHelper.sendNotification("🛡️ Super Admin Broadcast", msg)
                        toastMsg = "🔔 Push notification sent!"
                    },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.LUDO_GAME -> {
                val cfg = activeMatchConfig
                if (cfg != null) {
                    key(matchNonce) {
                        LudoGameScreen(
                            config = cfg,
                            profile = profile,
                            adminConfig = adminConfig,
                            sound = sound,
                            lanManager = lanManager,
                            cloudManager = cloudManager,
                            cloudVoice = cloudVoice,
                            dbApi = dbApi,
                            restoredState = restoredMatchState,
                            onSaveRecovery = { rc, st ->
                                val lj = gson.toJson(cfg)
                                val sj = gson.toJson(st)
                                repo.saveMatchRecovery(rc, lj, sj)
                                dbApi.saveMatchRecoveryToMongo(rc, playerId, cfg.mySeatIndex.coerceAtLeast(0), lj, sj, active = true)
                            },
                            onClearRecovery = { rc ->
                                repo.clearLocalMatchRecovery()
                                dbApi.saveMatchRecoveryToMongo(rc, playerId, cfg.mySeatIndex.coerceAtLeast(0), "", "", active = false)
                                restoredMatchState = null
                            },
                            onSpendDiamonds = { cost ->
                                if (profile.diamonds >= cost) {
                                    repo.addDiamonds(-cost)
                                    true
                                } else {
                                    toastMsg = "Need $cost 💎! Visit Store or Spin Wheel."
                                    false
                                }
                            },
                            onRemoveAdsClick = {
                                focusStoreSku = StoreCatalog.allPacks.firstOrNull { it.grantNoAds }
                                showStoreDeals = true
                            },
                            onMatchFinished = { won, rank, rawDelta, captures, sixes, opp, recordedMoves ->
                                val finalCoins = if (cfg.isCashMatch) 0 else if (rawDelta > 0) (rawDelta * adminConfig.winRewardMultiplier).toInt() else rawDelta
                                repo.recordMatchResult(
                                    modeLabel = (if (cfg.isCashMatch) "💵 CASH " else "") + "${cfg.matchType.name} (${cfg.variant.label})",
                                    won = won,
                                    rank = rank,
                                    playerCount = cfg.seats.size,
                                    coinsDelta = finalCoins,
                                    capturesMade = captures,
                                    sixesRolled = sixes,
                                    opponentName = opp,
                                    recordedMoves = recordedMoves
                                )
                                // Real Money Cash Match Settlement + Auto Victory Scratch Card!
                                if (cfg.isCashMatch && cfg.matchType != MatchType.TOURNAMENT) {
                                    val cashWon = when {
                                        cfg.twoWinnersSplit && rank == 1 -> cfg.cashPrizePoolInr * 0.65
                                        cfg.twoWinnersSplit && rank == 2 -> cfg.cashPrizePoolInr * 0.35
                                        won -> cfg.cashPrizePoolInr
                                        else -> 0.0
                                    }
                                    if (cashWon > 0.0) {
                                        if (cfg.activeEscrowId.isNotBlank()) {
                                            dbApi.settleCashEscrowInMongo(cfg.activeEscrowId, cfg.roomCode ?: "", playerId, true, cashWon)
                                        }
                                        dbApi.issueScratchCardMongo(playerId, profile.name, "🏆 Cash Ludo Victory Scratch Card!")
                                        creditCashWin(
                                            payoutInr = cashWon,
                                            rakeInr = cfg.cashRakeInr,
                                            stakeInr = cfg.cashEntryInr,
                                            type = "MATCH_WIN",
                                            gameType = "LUDO_CASH",
                                            pickLabel = "${cfg.seats.size}P ${cfg.variant.label}",
                                            odds = if (cfg.cashEntryInr > 0) cashWon / cfg.cashEntryInr else 1.8,
                                            note = "🏆 Cash Ludo Win vs $opp (+${RmgWalletMath.formatInr(cashWon)})"
                                        )
                                        notifHelper.sendNotification("💵 Cash Ludo Victory!", "+${RmgWalletMath.formatInr(cashWon)} + 🎟️ Free Scratch Card unlocked!")
                                        toastMsg = "💵 WON ${RmgWalletMath.formatInr(cashWon)} + 🎟️ SCRATCH CARD!"
                                    } else {
                                        if (cfg.activeEscrowId.isNotBlank()) {
                                            dbApi.settleCashEscrowInMongo(cfg.activeEscrowId, cfg.roomCode ?: "", playerId, false, 0.0)
                                        }
                                        logCashLoss(cfg.cashEntryInr, "LUDO_CASH", "${cfg.seats.size}P ${cfg.variant.label}")
                                    }
                                }
                                val av = GameCatalog.avatars.firstOrNull { it.id == profile.equippedAvatarId }?.emoji ?: "👑"
                                dbApi.saveMatchToMongo(
                                    playerId = playerId,
                                    playerName = profile.name,
                                    modeLabel = (if (cfg.isCashMatch) "CASH " else "") + "${cfg.matchType.name} (${cfg.variant.label})",
                                    won = won,
                                    rank = rank,
                                    coinsDelta = finalCoins,
                                    captures = captures,
                                    sixes = sixes,
                                    opponentName = opp,
                                    roomCode = cfg.roomCode ?: "",
                                    moveLog = recordedMoves
                                )
                                cloudManager.publishLeaderboardScore(
                                    name = profile.name,
                                    country = "IN",
                                    avatar = av,
                                    wins = profile.gamesWon + if (won) 1 else 0,
                                    coins = (profile.coins + finalCoins).coerceAtLeast(0)
                                )
                                if (won) {
                                    sound.speakCallout(if (profile.language == "हिन्दी") "बधाई हो! आप जीत गए!" else "Victory! You ruled the board!", profile.language)
                                }
                                if (cfg.matchType == MatchType.TOURNAMENT) {
                                    if (won) {
                                        tournamentRound = (cfg.tournamentRound + 1).coerceAtMost(3)
                                        if (tournamentRound == 3) {
                                            if (cfg.isCashMatch) {
                                                creditCashWin(
                                                    payoutInr = cfg.cashPrizePoolInr,
                                                    rakeInr = cfg.cashRakeInr,
                                                    stakeInr = tournamentCashEntry.toDouble(),
                                                    type = "TOURNAMENT_WIN",
                                                    gameType = "TOURNAMENT_CASH",
                                                    pickLabel = "8P Cash Cup Champion",
                                                    odds = 7.2,
                                                    note = "🏆 Cash Cup Champion! +${RmgWalletMath.formatInr(cfg.cashPrizePoolInr)}"
                                                )
                                                notifHelper.sendNotification("💵 CASH CUP CHAMPION!", "Won ${RmgWalletMath.formatInr(cfg.cashPrizePoolInr)} Withdrawable Cash!")
                                                toastMsg = "🏆 CASH CUP CHAMPION! +${RmgWalletMath.formatInr(cfg.cashPrizePoolInr)}!"
                                            } else {
                                                repo.addCoins(5000)
                                                notifHelper.sendNotification("🏆 Crown Cup Champion!", "You won the 8-Player Tournament & earned +5,000 Coins!")
                                                toastMsg = "🏆 TOURNAMENT CHAMPION! +5,000 🪙!"
                                            }
                                        }
                                    } else if (cfg.isCashMatch) {
                                        logCashLoss(tournamentCashEntry.toDouble(), "TOURNAMENT_CASH", "Knocked out R${cfg.tournamentRound + 1}")
                                        tournamentRound = 0
                                    }
                                }
                            },
                            onExitToHome = {
                                cloudVoice.stopAll()
                                destination = if (cfg.matchType == MatchType.TOURNAMENT) AppDestination.TOURNAMENT else AppDestination.MAIN_SHELL
                                if (!profile.noAds && !profile.kingPassActive && adminConfig.interstitialAdsEnabled) {
                                    showInterstitial = true
                                }
                            },
                            onRematch = {
                                if (cfg.isCashMatch && cfg.cashEntryInr > 0) {
                                    val split = chargeCashStake(cfg.cashEntryInr, "MATCH_ENTRY", "Cash Rematch ₹${cfg.cashEntryInr.toInt()}")
                                    if (!split.ok) {
                                        toastMsg = split.error
                                        destination = AppDestination.CASH_WALLET
                                        return@LudoGameScreen
                                    }
                                }
                                restoredMatchState = null
                                matchNonce++
                            },
                            onDoubleRematch = {
                                val doubleEntry = (cfg.cashEntryInr * 2.0).coerceAtLeast(20.0)
                                val split = chargeCashStake(doubleEntry, "MATCH_ENTRY", "🔥 2X Double Stakes Rematch ₹${doubleEntry.toInt()}")
                                if (!split.ok) {
                                    toastMsg = split.error
                                    destination = AppDestination.CASH_WALLET
                                } else {
                                    val (newPrize, newRake) = RmgWalletMath.computePrizeAndRake(doubleEntry, cfg.seats.size, adminConfig.platformRakePercent)
                                    restoredMatchState = null
                                    activeMatchConfig = cfg.copy(
                                        cashEntryInr = doubleEntry,
                                        cashPrizePoolInr = newPrize,
                                        cashRakeInr = newRake
                                    )
                                    toastMsg = "🔥 2X DOUBLE STAKES ACTIVE: Entry ₹${doubleEntry.toInt()} → Win ${RmgWalletMath.formatInr(newPrize)}!"
                                    matchNonce++
                                }
                            }
                        )
                    }
                }
            }

            AppDestination.SNAKES_LADDERS -> {
                SnakesLaddersScreen(
                    profile = profile,
                    adminConfig = adminConfig,
                    startInCashMode = snakesStartCash,
                    sound = sound,
                    cloudManager = cloudManager,
                    onWinReward = { coins ->
                        val boosted = (coins * adminConfig.winRewardMultiplier).toInt()
                        repo.addCoins(boosted)
                        toastMsg = "🏆 Snakes & Ladders Win! +$boosted 🪙"
                    },
                    onCashEntry = { stake -> chargeCashStake(stake, "MATCH_ENTRY", "Cash Snakes & Ladders (₹${stake.toInt()})") },
                    onCashWinReward = { prize, rake, stake ->
                        creditCashWin(prize, rake, stake, "MATCH_WIN", "SNAKES_CASH", "Snakes & Ladders", prize / stake.coerceAtLeast(1.0), "🐍 Snakes Cash Win (+${RmgWalletMath.formatInr(prize)})")
                        toastMsg = "🐍 CASH SNAKES WIN! +${RmgWalletMath.formatInr(prize)}!"
                    },
                    onCashLossLog = { stake -> logCashLoss(stake, "SNAKES_CASH", "Snakes Table") },
                    onOpenWallet = { destination = AppDestination.CASH_WALLET },
                    onShowToast = { toastMsg = it },
                    onBack = { snakesStartCash = false; destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.SEVEN_UP_DOWN -> {
                SevenUpDownScreen(
                    profile = profile,
                    adminConfig = adminConfig,
                    startInCashMode = sevenUpStartCash,
                    sound = sound,
                    onCoinsDelta = { delta -> repo.addCoins(delta) },
                    onCashBetEntry = { stake -> chargeCashStake(stake, "SIDE_BET_ENTRY", "7 Up Down Cash Bet ₹${stake.toInt()}") },
                    onCashBetWin = { payout, rake, stake, pick, odds ->
                        creditCashWin(payout, rake, stake, "SIDE_BET_WIN", "SEVEN_UP_CASH", pick, odds, "🎲 7 Up Down Win ($pick @ ${odds}X)")
                    },
                    onCashBetLoss = { stake, pick -> logCashLoss(stake, "SEVEN_UP_CASH", pick) },
                    onOpenWallet = { destination = AppDestination.CASH_WALLET },
                    onShowToast = { toastMsg = it },
                    onBack = { sevenUpStartCash = false; destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.TOURNAMENT -> {
                TournamentScreen(
                    profile = profile,
                    adminConfig = adminConfig,
                    dbApi = dbApi,
                    currentRound = tournamentRound,
                    isCashCup = tournamentIsCashCup,
                    cashCupEntryInr = tournamentCashEntry,
                    onToggleCashCup = { tournamentIsCashCup = it },
                    onSelectCashEntry = { tournamentCashEntry = it },
                    onPlayRound = { cfg ->
                        if (cfg.isCashMatch && cfg.cashEntryInr > 0) {
                            val split = chargeCashStake(cfg.cashEntryInr, "TOURNAMENT_ENTRY", "Cash Cup 8P Entry (₹${cfg.cashEntryInr.toInt()})")
                            if (!split.ok) {
                                toastMsg = split.error
                                destination = AppDestination.CASH_WALLET
                                return@TournamentScreen
                            }
                        }
                        restoredMatchState = null
                        activeMatchConfig = cfg
                        matchNonce++
                        destination = AppDestination.LUDO_GAME
                    },
                    onEnterScheduledRoom = { rc ->
                        dbApi.pollRoomByCode(rc) { room ->
                            if (room != null && room.players.size >= 2) {
                                val seat = room.players.firstOrNull { it.playerId.equals(playerId, true) }?.seatIndex ?: 0
                                restoredMatchState = null
                                activeMatchConfig = room.toGameLaunchConfig(playerId, seat)
                                matchNonce++
                                destination = AppDestination.LUDO_GAME
                            } else {
                                toastMsg = "⏳ Waiting for at least 2 real players to register in $rc!"
                            }
                        }
                    },
                    onResetTournament = { tournamentRound = 0 },
                    onOpenWallet = { destination = AppDestination.CASH_WALLET },
                    onShowToast = { toastMsg = it },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.SPECTATE_OR_REPLAY -> {
                ReplayAndSpectateScreen(
                    isLiveSpectate = spectateIsLive,
                    replayRecord = activeReplayRecord,
                    profile = profile,
                    adminConfig = adminConfig,
                    cloudManager = cloudManager,
                    dbApi = dbApi,
                    sound = sound,
                    onPlaceSideBet = { stake -> chargeCashStake(stake, "SIDE_BET_ENTRY", "Live Match Side-Bet ₹${stake.toInt()}") },
                    onSettleSideBetWin = { payout, rake, stake, colorName, odds ->
                        creditCashWin(payout, rake, stake, "SIDE_BET_WIN", "SIDE_BET", colorName, odds, "🔥 Live Side-Bet Win on $colorName @ ${odds}X")
                    },
                    onSettleSideBetLoss = { stake, colorName -> logCashLoss(stake, "SIDE_BET", colorName) },
                    onOpenWallet = { destination = AppDestination.CASH_WALLET },
                    onStartRealMatch = {
                        destination = AppDestination.MAIN_SHELL
                        activeSetupModal = ActiveSetupModal.ONLINE
                    },
                    onShowToast = { toastMsg = it },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.MAIN_SHELL -> {
                LudoBackgroundCanvas()
                Column(modifier = Modifier.fillMaxSize()) {
                    RoyalTopBar(
                        profile = profile,
                        onProfileClick = { sound.playButtonClick(); showProfile = true },
                        onSettingsClick = { sound.playButtonClick(); showSettings = true },
                        onMailClick = {
                            sound.playButtonClick()
                            repo.updateProfile { it.copy(unreadMailCount = 0) }
                            notifHelper.sendNotification("👑 Ludo Crown v5.0 RMG", "Real Money Cash Arena + 3-Bucket UPI Wallet Active!")
                            toastMsg = "📬 Ludo Crown v5.0 Real Money Suite Active!"
                        },
                        onCashWalletClick = { sound.playButtonClick(); destination = AppDestination.CASH_WALLET },
                        onDiamondsClick = { sound.playButtonClick(); focusStoreSku = null; showStoreDeals = true },
                        onCoinsClick = { sound.playButtonClick(); focusStoreSku = null; showStoreDeals = true },
                        onCartClick = { sound.playButtonClick(); focusStoreSku = null; showStoreDeals = true }
                    )

                    // Live Admin Global Announcement Ticker Strip (if set from Android or Web Admin!)
                    if (adminConfig.globalAnnouncement.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.horizontalGradient(listOf(Color(0xFF991B1B), Color(0xFFD97706), Color(0xFF991B1B))))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "📢 ${adminConfig.globalAnnouncement}",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            BottomTab.HOME -> HomeLobbyContent(
                                profile = profile,
                                liveCounts = liveCounts,
                                onOnlineClick = {
                                    if (!adminConfig.featureOnline) { toastMsg = "🚧 Online Mode disabled by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); activeSetupModal = ActiveSetupModal.ONLINE
                                },
                                onTeamUpClick = { sound.playButtonClick(); activeSetupModal = ActiveSetupModal.TEAM_UP },
                                onFriendsClick = { sound.playButtonClick(); activeSetupModal = ActiveSetupModal.FRIENDS },
                                onCashArenaClick = {
                                    if (!adminConfig.rmgEnabled) { toastMsg = "🚧 Cash Betting paused by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); destination = AppDestination.CASH_ARENA
                                },
                                onComputerClick = { sound.playButtonClick(); activeSetupModal = ActiveSetupModal.COMPUTER },
                                onPassNPlayClick = { sound.playButtonClick(); activeSetupModal = ActiveSetupModal.PASS_N_PLAY },
                                onSevenUpDownClick = {
                                    if (!adminConfig.featureSevenUpDown) { toastMsg = "🚧 7 Up Down disabled by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); destination = AppDestination.SEVEN_UP_DOWN
                                },
                                onTournamentClick = {
                                    if (!adminConfig.featureTournament) { toastMsg = "🚧 Tournaments disabled by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); destination = AppDestination.TOURNAMENT
                                },
                                onSnakesLaddersClick = {
                                    if (!adminConfig.featureSnakesLadders) { toastMsg = "🚧 Snakes & Ladders disabled by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); destination = AppDestination.SNAKES_LADDERS
                                },
                                onSeasonClaimClick = { sound.playButtonClick(); selectedTab = BottomTab.EVENT },
                                onFreeCoinsAdClick = {
                                    sound.playButtonClick()
                                    val payout = adminConfig.rewardedAdCoinPayout
                                    if (!adminConfig.rewardedAdsEnabled) {
                                        repo.addCoins(payout)
                                        toastMsg = "🎁 +${formatCoins(payout)} Free Coins added!"
                                    } else {
                                        rewardedAdTask = "+${formatCoins(payout)} Free Coins 🪙" to {
                                            sound.playCoinReward()
                                            repo.addCoins(payout)
                                            toastMsg = "🎬 Ad Reward: +${formatCoins(payout)} Coins credited!"
                                        }
                                    }
                                },
                                onSpinWheelClick = {
                                    if (!adminConfig.featureSpinWheel) { toastMsg = "🚧 Spin Wheel disabled by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); showSpinWheel = true
                                },
                                onDailyGoalsClick = { sound.playButtonClick(); selectedTab = BottomTab.EVENT },
                                onStarterOfferClick = {
                                    sound.playButtonClick()
                                    focusStoreSku = StoreCatalog.starterPack
                                    showStoreDeals = true
                                },
                                onCrownPassClick = {
                                    sound.playButtonClick()
                                    focusStoreSku = StoreCatalog.kingPass
                                    showStoreDeals = true
                                },
                                onLeaderboardClick = { sound.playButtonClick(); showLeaderboard = true },
                                onLiveSpectateClick = {
                                    sound.playButtonClick()
                                    spectateIsLive = true
                                    activeReplayRecord = null
                                    destination = AppDestination.SPECTATE_OR_REPLAY
                                },
                                onRulesHelpClick = { sound.playButtonClick(); showTutorial = true }
                            )

                            BottomTab.EVENT -> EventsTabScreen(
                                profile = profile,
                                dailyGoals = repo.getDailyGoals(),
                                seasonTiers = repo.getSeasonTiers(),
                                canClaimDailyBonus = repo.canClaimDailyBonus(),
                                sound = sound,
                                onClaimGoal = { g ->
                                    if (repo.claimDailyGoal(g)) {
                                        sound.playCoinReward()
                                        toastMsg = "🎯 Claimed +${g.rewardCoins} 🪙 & +${g.rewardXp} XP!"
                                    }
                                },
                                onClaimSeasonTier = { t ->
                                    if (repo.claimSeasonTier(t)) {
                                        sound.playCoinReward()
                                        toastMsg = "👑 Season Tier ${t.tier} claimed: ${t.rewardLabel}!"
                                    }
                                },
                                onClaimDailyBonus = {
                                    val reward = repo.claimDailyBonus()
                                    if (reward > 0) {
                                        sound.playCoinReward()
                                        notifHelper.sendNotification("🎁 Daily Bonus Claimed!", "+${formatCoins(reward)} Coins added!")
                                        toastMsg = "📅 Daily Bonus claimed: +${formatCoins(reward)} 🪙!"
                                    }
                                },
                                onOpenSpinWheel = { showSpinWheel = true }
                            )

                            BottomTab.ADDA -> AddaTabScreen(
                                profile = profile,
                                rooms = addaRooms,
                                lanManager = lanManager,
                                cloudManager = cloudManager,
                                cloudVoice = cloudVoice,
                                onCreateRoom = { title, topic ->
                                    repo.createAddaRoom(title, topic)
                                    toastMsg = "🎙️ 4G/5G Voice Adda Room created!"
                                },
                                onQuickPlayFromAdda = { activeSetupModal = ActiveSetupModal.FRIENDS }
                            )

                            BottomTab.INVENTORY -> InventoryTabScreen(
                                profile = profile,
                                initialCategory = inventoryInitialCat,
                                sound = sound,
                                onBuyOrEquip = { cat, id, price ->
                                    val vipDisc = if (profile.kingPassActive) 15 else 0
                                    val totalDisc = (vipDisc + adminConfig.globalStoreDiscountPercent).coerceAtMost(85)
                                    val finalPrice = price * (100 - totalDisc) / 100
                                    repo.buyOrEquipItem(cat, id, finalPrice)
                                },
                                onShowMessage = { toastMsg = it }
                            )

                            BottomTab.SOCIAL -> SocialTabScreen(
                                profile = profile,
                                friends = friends,
                                history = history,
                                chatMessages = chatMessages,
                                dbApi = dbApi,
                                onSendMessage = { fid, txt -> repo.sendFriendMessage(fid, txt) },
                                onAddFriend = { name ->
                                    repo.addFriendByName(name)
                                    toastMsg = "🤝 Added $name to Friends!"
                                },
                                onChallengeFriend = { friend ->
                                    activeSetupModal = ActiveSetupModal.FRIENDS
                                    toastMsg = "🤝 Create a Real Room & share code with ${friend.name}!"
                                },
                                onJoinInvitedRoom = { code ->
                                    dbApi.joinPrivateRoom(code, playerId, profile.name) { ok, room, seatIdx, err ->
                                        if (ok && room != null) {
                                            if (room.players.size >= 2) {
                                                restoredMatchState = null
                                                activeMatchConfig = room.toGameLaunchConfig(playerId, seatIdx)
                                                matchNonce++
                                                destination = AppDestination.LUDO_GAME
                                            } else {
                                                toastMsg = "🎲 Room $code created! Waiting for friend to tap Join in chat!"
                                            }
                                        } else {
                                            toastMsg = err.ifBlank { "Room $code not active" }
                                        }
                                    }
                                },
                                onShowToast = { toastMsg = it }
                            )
                        }
                    }

                    RoyalBottomNavBar(
                        selectedTab = selectedTab,
                        language = profile.language,
                        onSelect = { tab ->
                            sound.playButtonClick()
                            selectedTab = tab
                        }
                    )
                }

                // Emergency Maintenance Lock Overlay (ALWAYS leaves Refresh + Super Admin Unlock reachable!)
                val isUserBanned = serverBanned ||
                    profile.name in adminConfig.bannedUsernames ||
                    playerId in adminConfig.bannedUsernames
                if (adminConfig.maintenanceMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF040B1E).copy(alpha = 0.94f))
                            .clickable(enabled = false) {},
                        contentAlignment = Alignment.Center
                    ) {
                        RoyalModalPanel(title = "🚧 MAINTENANCE MODE", ribbonRed = true, modifier = Modifier.padding(22.dp)) {
                            Text("🛠️👑", fontSize = 48.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                adminConfig.maintenanceMessage,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            RoyalGreenPillButton("🔄 CHECK STATUS NOW", {
                                dbApi.fetchAdminConfigFromMongo { json ->
                                    adminRepo.applyRemoteCloudConfig(json, forceFromMongo = true)
                                    toastMsg = if (adminRepo.config.value.maintenanceMode) {
                                        "🚧 Maintenance is still ON"
                                    } else {
                                        "✅ Maintenance ended! Welcome back!"
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth(0.85f))
                            Spacer(Modifier.height(8.dp))
                            RoyalBluePillButton("🛡️ SUPER ADMIN LOGIN", {
                                destination = AppDestination.SUPER_ADMIN
                            }, modifier = Modifier.fillMaxWidth(0.85f))
                        }
                    }
                } else if (isUserBanned) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1A0408).copy(alpha = 0.95f))
                            .clickable(enabled = false) {},
                        contentAlignment = Alignment.Center
                    ) {
                        RoyalModalPanel(title = "🚫 ACCOUNT SUSPENDED", ribbonRed = true, modifier = Modifier.padding(22.dp)) {
                            Text("⛔", fontSize = 46.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Account '${profile.name}' has been suspended by Super Admin.",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            RoyalGreenPillButton("🔄 CHECK STATUS NOW", {
                                dbApi.fetchAdminConfigFromMongo { json -> adminRepo.applyRemoteCloudConfig(json, forceFromMongo = true) }
                                dbApi.syncPlayerToMongo(repo.profile.value, repo.getAppliedGrantIds()) { onApplyServerSync(it) }
                                toastMsg = "🔄 Checked account status from MongoDB"
                            }, modifier = Modifier.fillMaxWidth(0.85f))
                            Spacer(Modifier.height(8.dp))
                            RoyalBluePillButton("🛡️ SUPER ADMIN LOGIN", {
                                destination = AppDestination.SUPER_ADMIN
                            }, modifier = Modifier.fillMaxWidth(0.85f))
                        }
                    }
                }

                ModeSetupOverlay(
                    activeModal = activeSetupModal,
                    profile = profile,
                    adminConfig = adminConfig,
                    lanManager = lanManager,
                    cloudManager = cloudManager,
                    dbApi = dbApi,
                    onDismiss = { activeSetupModal = ActiveSetupModal.NONE },
                    onSelectThemeClick = {
                        activeSetupModal = ActiveSetupModal.NONE
                        inventoryInitialCat = InventoryCategory.THEMES
                        selectedTab = BottomTab.INVENTORY
                    },
                    onShowHistoryClick = { showHistory = true },
                    onRemoveAdsClick = {
                        activeSetupModal = ActiveSetupModal.NONE
                        focusStoreSku = StoreCatalog.allPacks.firstOrNull { it.grantNoAds }
                        showStoreDeals = true
                    },
                    onRequestRewardedAdBoost = { onEarned ->
                        if (!adminConfig.rewardedAdsEnabled) onEarned()
                        else rewardedAdTask = "Keep One Token Out! 📍" to onEarned
                    },
                    onStartMatch = { cfg ->
                        activeSetupModal = ActiveSetupModal.NONE
                        if (cfg.entryFee > 0) repo.addCoins(-cfg.entryFee)
                        activeMatchConfig = cfg
                        matchNonce++
                        destination = AppDestination.LUDO_GAME
                    }
                )
            }
        }

        // Global Modals
        if (showSettings) {
            SettingsModal(
                profile = profile,
                voiceAnnouncerOn = voiceAnnouncerOn,
                onToggleSfx = { repo.updateProfile { it.copy(soundFx = !it.soundFx) } },
                onToggleMusic = { repo.updateProfile { it.copy(bgMusic = !it.bgMusic) } },
                onToggleVibration = { repo.updateProfile { it.copy(vibration = !it.vibration) } },
                onToggleVoiceAnnouncer = { voiceAnnouncerOn = !voiceAnnouncerOn },
                onCycleLanguage = {
                    val langs = listOf("English", "हिन्दी", "Hinglish")
                    repo.updateProfile { cur ->
                        val next = langs[(langs.indexOf(cur.language) + 1) % langs.size]
                        cur.copy(language = next)
                    }
                },
                onCyclePrivacy = {
                    repo.updateProfile { cur ->
                        cur.copy(searchPrivacy = if (cur.searchPrivacy == "Public") "Friends Only" else "Public")
                    }
                },
                onOpenThemes = {
                    showSettings = false
                    inventoryInitialCat = InventoryCategory.THEMES
                    selectedTab = BottomTab.INVENTORY
                },
                onOpenStore = {
                    showSettings = false
                    focusStoreSku = null
                    showStoreDeals = true
                },
                onOpenAccountSync = {
                    showSettings = false
                    showCloudAccount = true
                },
                onOpenLeaderboard = {
                    showSettings = false
                    showLeaderboard = true
                },
                onOpenTutorial = {
                    showSettings = false
                    showTutorial = true
                },
                onOpenSpectate = {
                    showSettings = false
                    spectateIsLive = true
                    activeReplayRecord = null
                    destination = AppDestination.SPECTATE_OR_REPLAY
                },
                onOpenEnterpriseHub = {
                    showSettings = false
                    destination = AppDestination.ENTERPRISE_HUB
                },
                onOpenSupport = {
                    showSettings = false
                    destination = AppDestination.SUPPORT_CENTER
                },
                onLogoutSwitchAccount = { performLogoutSwitchAccount() },
                onOpenSuperAdmin = {
                    showSettings = false
                    destination = AppDestination.SUPER_ADMIN
                },
                onOpenRules = {
                    showSettings = false
                    showRules = true
                },
                onDismiss = { showSettings = false }
            )
        }

        if (showProfile) {
            ProfileModal(
                profile = profile,
                onUpdateName = { newName ->
                    repo.updateProfile { it.copy(name = newName) }
                    toastMsg = "Profile name updated!"
                },
                onOpenAvatars = {
                    showProfile = false
                    inventoryInitialCat = InventoryCategory.AVATARS
                    selectedTab = BottomTab.INVENTORY
                },
                onDismiss = { showProfile = false }
            )
        }

        if (showRules) RulesGuideModal(onDismiss = { showRules = false })

        if (showTutorial) {
            InteractiveTutorialOverlay(
                language = profile.language,
                onFinishAndPlayDemo = {
                    showTutorial = false
                    activeMatchConfig = GameLaunchConfig(
                        matchType = MatchType.COMPUTER,
                        variant = LudoRuleVariant.QUICK,
                        seats = listOf(
                            PlayerSeatConfig(LudoColor.BLUE, profile.name, isBot = false),
                            PlayerSeatConfig(LudoColor.GREEN, "Coach Bot", isBot = true)
                        ),
                        keepOneTokenOut = true
                    )
                    matchNonce++
                    destination = AppDestination.LUDO_GAME
                },
                onDismiss = { showTutorial = false }
            )
        }

        if (showSpinWheel) {
            SpinWheelModal(
                freeSpinsLeft = profile.freeSpinsLeft,
                sound = sound,
                onRewardWon = { coins, diamonds ->
                    repo.updateProfile { cur ->
                        cur.copy(
                            coins = cur.coins + coins,
                            diamonds = cur.diamonds + diamonds,
                            freeSpinsLeft = (cur.freeSpinsLeft - 1).coerceAtLeast(0)
                        )
                    }
                },
                onDismiss = { showSpinWheel = false }
            )
        }

        if (showStoreDeals) {
            DealsAndStoreModal(
                profile = profile,
                initialFocusSku = focusStoreSku,
                onPurchaseCompleted = { item ->
                    sound.playCoinReward()
                    repo.updateProfile { cur ->
                        cur.copy(
                            coins = cur.coins + item.coinsGrant,
                            diamonds = cur.diamonds + item.diamondsGrant,
                            noAds = cur.noAds || item.grantNoAds,
                            kingPassActive = cur.kingPassActive || item.grantKingPass,
                            freeSpinsLeft = cur.freeSpinsLeft + item.grantSpins
                        )
                    }
                    dbApi.saveStoreOrderToMongo(
                        playerId = profile.linkedEmail.ifBlank { profile.name },
                        playerName = profile.name,
                        skuId = item.skuId,
                        title = item.title,
                        priceInr = item.priceInr,
                        coinsGrant = item.coinsGrant,
                        diamondsGrant = item.diamondsGrant,
                        grantNoAds = item.grantNoAds,
                        grantKingPass = item.grantKingPass
                    )
                    toastMsg = "✅ ${item.title} Saved to MongoDB!"
                },
                onRedeemPromoCode = { code ->
                    val reward = adminRepo.redeemPromoCode(code)
                    if (reward != null) {
                        sound.playCoinReward()
                        repo.updateProfile { cur ->
                            cur.copy(
                                coins = cur.coins + reward.rewardCoins,
                                diamonds = cur.diamonds + reward.rewardDiamonds
                            )
                        }
                        "🎉 Redeemed ${reward.code}! +${formatCoins(reward.rewardCoins)} 🪙 +${reward.rewardDiamonds} 💎"
                    } else {
                        "❌ Invalid, disabled, or already redeemed code"
                    }
                },
                onWatchRewardedAdForCoins = {
                    val payout = adminConfig.rewardedAdCoinPayout
                    rewardedAdTask = "+${formatCoins(payout)} Free Coins 🪙" to {
                        sound.playCoinReward()
                        repo.addCoins(payout)
                        toastMsg = "🎬 Ad Reward: +${formatCoins(payout)} Coins credited!"
                    }
                },
                onDismiss = {
                    showStoreDeals = false
                    focusStoreSku = null
                }
            )
        }

        if (showLeaderboard) {
            LeaderboardModal(
                profile = profile,
                liveCloudEntries = (mongoLeaderboard + cloudState.liveLeaderboard).distinctBy { it.name },
                dbApi = dbApi,
                onDismiss = { showLeaderboard = false }
            )
        }

        if (showCloudAccount) {
            CloudAccountModal(
                profile = profile,
                deviceId = repo.deviceId,
                dbApi = dbApi,
                exportSyncCode = { repo.exportSyncCode() },
                onImportSyncCode = { code -> repo.importSyncCode(code) },
                onAuthSuccess = { plObj, tok, respMsg -> applyLoggedInAccount(plObj, tok, respMsg) },
                onTokenRotated = { tok -> repo.saveAuthToken(tok); dbApi.setAuthToken(tok) },
                onLogoutSwitchAccount = { performLogoutSwitchAccount() },
                onDismiss = { showCloudAccount = false }
            )
        }

        // Auto-Reconnect / Resume Active Match Popup (when on Main Shell!)
        val rec = pendingRecovery
        if (rec != null && destination == AppDestination.MAIN_SHELL && !adminConfig.maintenanceMode) {
            MatchReconnectDialog(
                roomCode = rec.roomCode,
                onResume = {
                    try {
                        val parsedCfg = gson.fromJson(rec.launchConfigJson, GameLaunchConfig::class.java)
                        val parsedState = gson.fromJson(rec.matchStateJson, com.ludocrown.app.engine.MatchState::class.java)
                        if (parsedCfg != null && parsedState != null) {
                            activeMatchConfig = parsedCfg
                            restoredMatchState = parsedState
                            pendingRecovery = null
                            matchNonce++
                            destination = AppDestination.LUDO_GAME
                        } else {
                            repo.clearLocalMatchRecovery()
                            pendingRecovery = null
                        }
                    } catch (_: Exception) {
                        repo.clearLocalMatchRecovery()
                        pendingRecovery = null
                    }
                },
                onDiscard = {
                    repo.clearLocalMatchRecovery()
                    dbApi.saveMatchRecoveryToMongo(rec.roomCode, playerId, 0, "", "", active = false)
                    pendingRecovery = null
                }
            )
        }

        // Force / Optional App Auto-Update Popup (Live Controlled from Web Super Admin!)
        val currentVer = BuildConfig.VERSION_NAME
        val needsForceUpdate = adminConfig.forceUpdateEnabled &&
            VersionChecker.compareSemVer(currentVer, adminConfig.minRequiredVersion) < 0
        val hasOptionalUpdate = !dismissedOptionalUpdate &&
            VersionChecker.compareSemVer(currentVer, adminConfig.latestAppVersion) < 0
        if ((needsForceUpdate || hasOptionalUpdate) && destination == AppDestination.MAIN_SHELL) {
            AppUpdateModal(
                currentVersion = currentVer,
                latestVersion = adminConfig.latestAppVersion,
                releaseNotes = adminConfig.updateReleaseNotes,
                downloadUrl = adminConfig.apkDownloadUrl,
                forced = needsForceUpdate,
                onOpenSuperAdmin = { destination = AppDestination.SUPER_ADMIN },
                onDismiss = { dismissedOptionalUpdate = true }
            )
        }

        if (showHistory) {
            MatchHistoryModal(
                history = history,
                onWatchReplay = { rec ->
                    showHistory = false
                    activeSetupModal = ActiveSetupModal.NONE
                    spectateIsLive = false
                    activeReplayRecord = rec
                    destination = AppDestination.SPECTATE_OR_REPLAY
                },
                onDismiss = { showHistory = false }
            )
        }

        if (rewardedAdTask != null) {
            val (title, callback) = rewardedAdTask!!
            RewardedAdOverlay(
                rewardTitle = title,
                onRewardEarned = callback,
                onDismiss = { rewardedAdTask = null }
            )
        }

        if (showInterstitial) {
            InterstitialAdOverlay(
                onRemoveAdsClick = {
                    focusStoreSku = StoreCatalog.allPacks.firstOrNull { it.grantNoAds }
                    showStoreDeals = true
                },
                onClose = { showInterstitial = false }
            )
        }

        if (toastMsg != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF06163B).copy(alpha = 0.95f))
                    .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(toastMsg!!, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
        }
    }
}
