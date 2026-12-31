package com.ludocrown.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.core.content.ContextCompat
import com.google.gson.Gson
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
    private val sharedGson = Gson()
    private val serverBannedFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val deepLinkRoomFlow = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification delivery proceeds when granted */ }

    private fun extractDeepLinkRoom(intent: android.content.Intent?) {
        val uri = intent?.data ?: return
        val segments = uri.pathSegments?.filter { it.isNotBlank() } ?: emptyList()
        val queryCode = uri.getQueryParameter("code")
            ?: uri.getQueryParameter("room")
            ?: uri.getQueryParameter("roomCode")
        val room = when {
            !queryCode.isNullOrBlank() -> queryCode
            uri.scheme.equals("ludocrown", true) && (uri.host.equals("join", true) || uri.host.equals("room", true)) -> segments.firstOrNull()
            segments.size >= 2 && (segments[0].equals("join", true) || segments[0].equals("room", true)) -> segments[1]
            uri.scheme.equals("ludocrown", true) && segments.isNotEmpty() -> segments.lastOrNull()
            else -> null
        }?.replace(Regex("[^A-Za-z0-9_-]"), "")?.trim()?.uppercase()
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
            vipCashbackPct = sync.vipCashbackPct,
            dailyDepositLimitInr = sync.dailyDepositLimitInr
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

        // Request Android 13+ runtime POST_NOTIFICATIONS permission so local & admin notifications show reliably!
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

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
            val snapJson = sharedGson.toJson(snap)
            cloudManager.publishLiveMatchSnapshot(snapJson)
            dbApi.publishLiveMatchToMongo(snapJson, snap.roomCode)
            if (snap.roomCode.isNotBlank() && !snap.roomCode.startsWith("LOCAL_")) {
                val curProf = repository.profile.value
                val pid = curProf.linkedEmail.ifBlank { curProf.name }
                dbApi.publishRoomHeartbeat(snap.roomCode, if (snap.active) snapJson else null, finished = !snap.active, playerId = pid)
            }
        }
        // Room-Scoped + cmdId-Deduplicated Remote Live Admin Director!
        cloudManager.onRemoteMatchDirectorCmd = director@{ targetRoomCode, cmdId, cmd, args ->
            val activeRc = LiveMatchBridge.currentRoomCode()
            if (targetRoomCode.isNotBlank() && activeRc.isNotBlank() && !targetRoomCode.equals(activeRc, ignoreCase = true)) {
                return@director
            }
            if (cmdId.isNotBlank() && !LiveMatchBridge.tryMarkCommandHandled(cmdId)) {
                return@director
            }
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
        cloudManager.onVoiceEvent = { topic, payload -> cloudVoice.handleIncomingVoicePayload(topic, payload) }
        cloudManager.onCloudProfileReceived = { b64 -> repository.importSyncCode(b64) }
        cloudManager.onRemoteAdminConfigReceived = { json -> adminRepo.applyRemoteCloudConfig(json, forceFromMongo = false) }
        // Match ADMIN_GRANT strictly by playerId (or ALL) — prevents generic guest name collision across devices!
        cloudManager.onRemoteAdminGrantReceived = { targetPid, coins, diamonds, note, grantId ->
            val curProf = repository.profile.value
            val myId = curProf.linkedEmail.ifBlank { curProf.name }
            val isForMe = targetPid.equals("ALL", ignoreCase = true) || targetPid.equals(myId, ignoreCase = true)
            if (isForMe && repository.applyDeduplicatedGrant(grantId, coins, diamonds)) {
                adminRepo.logAudit("WEB_ADMIN", "REMOTE_GRANT", "Target=$targetPid: +$coins coins, +$diamonds diamonds ($note)")
                notifHelper.sendNotification("🎁 Admin Gift Received!", note.ifBlank { "+$coins Coins & +$diamonds Diamonds credited!" })
            }
        }
        cloudManager.onRemoteCashSyncReceived = { pid, message ->
            val curProf = repository.profile.value
            val myId = curProf.linkedEmail.ifBlank { curProf.name }
            if (pid.equals(myId, ignoreCase = true) || pid.equals("ALL", ignoreCase = true)) {
                dbApi.refreshPlayerRmgData(myId) { deps, wdrs, txns, wallet ->
                    rmgRepo.updateMyDeposits(deps)
                    rmgRepo.updateMyWithdrawals(wdrs)
                    rmgRepo.replacePassbookFromMongo(txns)
                    wallet?.let {
                        repository.applyServerWallet(
                            it.cashDeposit, it.cashWinnings, it.cashBonus, it.kycStatus, it.referralCode,
                            it.noAds, it.kingPass, it.userCode, it.vipTier, it.vipCashbackPct, it.dailyDepositLimitInr
                        )
                    }
                }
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
                    sharedGson = sharedGson,
                    serverBannedFlow = serverBannedFlow,
                    deepLinkRoomFlow = deepLinkRoomFlow,
                    onResetServerBanned = { serverBannedFlow.value = it },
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
        lanManager.release()
        cloudVoice.release()
        cloudManager.release()
        dbApi.cancelAll()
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
    sharedGson: Gson,
    serverBannedFlow: kotlinx.coroutines.flow.StateFlow<Boolean>,
    deepLinkRoomFlow: kotlinx.coroutines.flow.StateFlow<String?>,
    onResetServerBanned: (Boolean) -> Unit,
    onConsumeDeepLink: () -> Unit,
    onApplyServerSync: (com.ludocrown.app.network.ServerWalletSync) -> Unit
) {
    val profile by repo.profile.collectAsState()
    val adminConfig by adminRepo.config.collectAsState()
    val serverBanned by serverBannedFlow.collectAsState()
    val deepLinkRoom by deepLinkRoomFlow.collectAsState()
    val auditLogs by adminRepo.auditLogs.collectAsState()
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
    var eventsInitialSubView by remember { mutableStateOf("hub") }
    var inventoryInitialCat by remember { mutableStateOf(InventoryCategory.DICE) }
    var activeSetupModal by remember { mutableStateOf(ActiveSetupModal.NONE) }
    var activeMatchConfig by remember { mutableStateOf<GameLaunchConfig?>(null) }
    var restoredMatchState by remember { mutableStateOf<com.ludocrown.app.engine.MatchState?>(null) }
    var pendingRecovery by remember { mutableStateOf<MatchRecoveryPayload?>(null) }
    var dismissedOptionalUpdate by remember { mutableStateOf(false) }
    var matchNonce by remember { mutableIntStateOf(0) }
    var cashEscrowLockBusy by remember { mutableStateOf(false) }
    var tournamentRound by remember { mutableIntStateOf(0) }
    var tournamentIsCashCup by remember { mutableStateOf(false) }
    var tournamentCashEntry by remember { mutableIntStateOf(100) }
    var sevenUpStartCash by remember { mutableStateOf(false) }
    var snakesStartCash by remember { mutableStateOf(false) }
    var spectateIsLive by remember { mutableStateOf(true) }
    var activeReplayRecord by remember { mutableStateOf<MatchRecord?>(null) }

    val playerId = profile.linkedEmail.ifBlank { profile.name }
    val isUserBanned = serverBanned || adminConfig.bannedUsernames.any {
        it.equals(profile.name, ignoreCase = true) || it.equals(playerId, ignoreCase = true)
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

    fun refreshMyRmg(targetPid: String = playerId) {
        dbApi.refreshPlayerRmgData(targetPid) { deps, wdrs, txns, wallet ->
            // Guard against stale callback from previous account after account switch
            val curPid = repo.profile.value.linkedEmail.ifBlank { repo.profile.value.name }
            if (!targetPid.equals(curPid, ignoreCase = true)) return@refreshPlayerRmgData
            rmgRepo.updateMyDeposits(deps)
            rmgRepo.updateMyWithdrawals(wdrs)
            rmgRepo.replacePassbookFromMongo(txns)
            wallet?.let {
                repo.applyServerWallet(
                    it.cashDeposit, it.cashWinnings, it.cashBonus, it.kycStatus, it.referralCode,
                    it.noAds, it.kingPass, it.userCode, it.vipTier, it.vipCashbackPct, it.dailyDepositLimitInr
                )
            }
        }
    }

    fun refreshAdminRmgQueues() {
        dbApi.fetchAdminRmgQueues { deps, wdrs, kycs, kpis ->
            rmgRepo.updateAdminQueues(deps, wdrs, kycs, kpis)
        }
    }

    /**
     * Single-Source-of-Truth Real Cash Ludo Escrow Launch:
     * Locks entry on `/api/rmg/escrow` FIRST (no duplicate `/api/rmg/ledger` debit!)
     * and enters LUDO_GAME with activeEscrowId already attached (no mid-game reset!).
     */
    fun launchCashLudoWithEscrow(cfg: GameLaunchConfig) {
        if (!adminConfig.rmgEnabled) {
            toastMsg = "🚧 Real Cash Gaming paused by Admin"
            return
        }
        if (cashEscrowLockBusy) return
        val localSplit = RmgWalletMath.computeEntrySplit(repo.profile.value, cfg.cashEntryInr, adminConfig.bonusUsablePercent)
        if (!localSplit.ok) {
            toastMsg = localSplit.error
            destination = AppDestination.CASH_WALLET
            return
        }
        cashEscrowLockBusy = true
        val rc = cfg.roomCode?.takeIf { it.isNotBlank() } ?: "CASH_${System.currentTimeMillis()}"
        dbApi.lockCashEscrowInMongo(
            playerId = playerId,
            playerName = profile.name,
            roomCode = rc,
            entryInr = cfg.cashEntryInr,
            prizePoolInr = cfg.cashPrizePoolInr,
            rakeInr = cfg.cashRakeInr,
            gameType = "LUDO_${cfg.variant.name}",
            maxPlayers = cfg.seats.size.coerceAtLeast(2)
        ) { ok, escId, wallet, err ->
            cashEscrowLockBusy = false
            if (!ok || escId.isBlank()) {
                toastMsg = err.ifBlank { "Unable to lock Real Cash escrow" }
                if (err.contains("Insufficient", ignoreCase = true)) {
                    destination = AppDestination.CASH_WALLET
                }
                return@lockCashEscrowInMongo
            }
            if (wallet != null) {
                repo.applyServerWallet(
                    wallet.cashDeposit, wallet.cashWinnings, wallet.cashBonus, wallet.kycStatus, wallet.referralCode,
                    wallet.noAds, wallet.kingPass, wallet.userCode, wallet.vipTier, wallet.vipCashbackPct, wallet.dailyDepositLimitInr
                )
            } else {
                repo.debitCashEntry(cfg.cashEntryInr, adminConfig.bonusUsablePercent)
            }
            rmgRepo.appendLocalTxn("MATCH_ENTRY", -cfg.cashEntryInr, "MIXED", "Cash Ludo ${cfg.seats.size}P (${cfg.variant.label})")
            if (cfg.roomCode != null) cloudManager.joinRoomChannel(rc, profile.name)
            restoredMatchState = null
            activeMatchConfig = cfg.copy(roomCode = rc, activeEscrowId = escId)
            matchNonce++
            destination = AppDestination.LUDO_GAME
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

    fun launchJoinedRoom(room: ActiveRoomInfo, seatIdx: Int) {
        if (room.status.equals("FINISHED", ignoreCase = true)) {
            toastMsg = "Room ${room.roomCode} has already ended"
            return
        }
        val cfg = room.toGameLaunchConfig(playerId, seatIdx)
        if (cfg.isCashMatch && cfg.cashEntryInr > 0) {
            launchCashLudoWithEscrow(cfg)
            return
        }
        if (cfg.entryFee > 0) {
            if (repo.profile.value.coins < cfg.entryFee) {
                toastMsg = "Need ${formatCoins(cfg.entryFee)} 🪙 to join this table!"
                return
            }
            repo.addCoins(-cfg.entryFee)
        }
        restoredMatchState = null
        activeMatchConfig = cfg
        matchNonce++
        destination = AppDestination.LUDO_GAME
    }

    LaunchedEffect(profile.soundFx, profile.bgMusic, profile.vibration, voiceAnnouncerOn) {
        sound.sfxEnabled = profile.soundFx
        sound.vibrationEnabled = profile.vibration
        sound.voiceAnnouncerEnabled = voiceAnnouncerOn
        sound.updateMusic(profile.bgMusic)
    }

    // Sync Player Profile to real MongoDB Atlas whenever wallet/level/wins change
    LaunchedEffect(profile.coins, profile.diamonds, profile.gamesWon, profile.level, profile.name) {
        dbApi.syncPlayerToMongo(profile, repo.getAppliedGrantIds(), repo.deviceId) { sync ->
            onApplyServerSync(sync)
        }
        dbApi.fetchLeaderboardFromMongo { list -> mongoLeaderboard = list }
    }

    // Auto-Reconnect Check on App Launch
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

    // Periodically pull live Admin Config + Pending Player Grants from MongoDB Atlas!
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

    // Periodically pull REAL active room & live player counts
    LaunchedEffect(Unit) {
        while (true) {
            dbApi.fetchActiveRooms { _, counts -> liveCounts = counts }
            delay(10_000)
        }
    }

    // Deep-Link Auto-Join Room (dismisses open modals, respects Auth Gate, Maintenance, Ban & charges Entry/Escrow!)
    LaunchedEffect(deepLinkRoom, destination, adminConfig.maintenanceMode, isUserBanned) {
        val rc = deepLinkRoom ?: return@LaunchedEffect
        if (destination == AppDestination.SPLASH || destination == AppDestination.AUTH_GATE || !repo.hasPassedAuthGate()) return@LaunchedEffect
        if (adminConfig.maintenanceMode || isUserBanned) return@LaunchedEffect
        onConsumeDeepLink()
        activeSetupModal = ActiveSetupModal.NONE
        showProfile = false
        showStoreDeals = false
        showSettings = false
        toastMsg = "🔗 Deep-Link: Joining Room $rc..."
        dbApi.joinPrivateRoom(rc, playerId, profile.name) { ok, room, seatIdx, err ->
            if (ok && room != null) {
                launchJoinedRoom(room, seatIdx)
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
                version = BuildConfig.VERSION_NAME
            )
        }
    }

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2500)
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
            activeSetupModal != ActiveSetupModal.NONE -> {
                lanManager.stopAll()
                activeSetupModal = ActiveSetupModal.NONE
            }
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
                activeMatchConfig?.roomCode?.let { rc ->
                    if (!rc.startsWith("LOCAL_")) dbApi.leaveRoom(rc, playerId)
                    dbApi.saveMatchRecoveryToMongo(rc, playerId, activeMatchConfig?.mySeatIndex?.coerceAtLeast(0) ?: 0, "", "", active = false)
                }
                repo.clearLocalMatchRecovery()
                restoredMatchState = null
                lanManager.stopAll()
                cloudVoice.stopAll()
                destination = AppDestination.MAIN_SHELL
            }
        }
    }

    fun applyLoggedInAccount(
        plObj: org.json.JSONObject,
        authToken: String,
        respMsg: String,
        appliedGrantIds: List<String> = emptyList()
    ) {
        if (authToken.isNotBlank()) {
            repo.saveAuthToken(authToken)
            dbApi.setAuthToken(authToken)
        }
        repo.markAuthGatePassed(true)
        rmgRepo.clearForAccountSwitch()
        adminRepo.clearLocalPromoRedemptions()
        pendingRecovery = null
        tournamentRound = 0
        onResetServerBanned(plObj.optBoolean("banned", false))

        val ownedSet = mutableSetOf<String>()
        plObj.optJSONArray("ownedItems")?.let { arr ->
            for (i in 0 until arr.length()) ownedSet.add(arr.optString(i))
        }
        val newPlayerId = plObj.optString("playerId", profile.linkedEmail).ifBlank { plObj.optString("name", "Player") }
        repo.applyFullCloudAccount(
            playerId = newPlayerId,
            name = plObj.optString("name", "Player"),
            userCode = plObj.optString("userCode", ""),
            loginProvider = plObj.optString("loginProvider", "Account"),
            coins = plObj.optInt("coins", 2850),
            diamonds = plObj.optInt("diamonds", 150),
            level = plObj.optInt("level", 1),
            xp = plObj.optInt("xp", 0),
            gamesPlayed = plObj.optInt("gamesPlayed", 0),
            gamesWon = plObj.optInt("gamesWon", 0),
            captures = plObj.optInt("captures", 0),
            noAds = plObj.optBoolean("noAds", false),
            kingPass = plObj.optBoolean("kingPassActive", false),
            cashDeposit = plObj.optDouble("cashDeposit", 0.0),
            cashWinnings = plObj.optDouble("cashWinnings", 0.0),
            cashBonus = plObj.optDouble("cashBonus", 50.0),
            kycStatus = plObj.optString("kycStatus", "UNVERIFIED"),
            referralCode = plObj.optString("referralCode", "CROWN2026"),
            vipTier = plObj.optString("vipTier", "BRONZE"),
            vipCashbackPct = plObj.optInt("vipCashbackPct", 0),
            ownedItems = ownedSet,
            dailyDepositLimitInr = plObj.optInt("dailyDepositLimitInr", 0)
        )
        if (appliedGrantIds.isNotEmpty()) {
            repo.recordAlreadyAppliedGrantIds(appliedGrantIds)
        }
        // Pass NEW playerId explicitly so old user's wallet is NEVER fetched!
        refreshMyRmg(newPlayerId)
        toastMsg = "🔐 $respMsg"
        showCloudAccount = false
        destination = AppDestination.MAIN_SHELL
    }

    fun performLogoutSwitchAccount() {
        showSettings = false
        showCloudAccount = false
        dbApi.setAuthToken("")
        dbApi.clearAdminToken()
        rmgRepo.clearForAccountSwitch()
        adminRepo.clearLocalPromoRedemptions()
        onResetServerBanned(false)
        pendingRecovery = null
        activeMatchConfig = null
        restoredMatchState = null
        tournamentRound = 0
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
                    onAuthSuccess = { plObj, tok, msg, gids -> applyLoggedInAccount(plObj, tok, msg, gids) },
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
                    onRecordGrantId = { gid -> if (gid.isNotBlank()) repo.recordAlreadyAppliedGrantIds(listOf(gid)) },
                    onUpdateDailyDepositLimit = { cap ->
                        repo.updateProfile { it.copy(dailyDepositLimitInr = cap) }
                        dbApi.syncPlayerToMongo(
                            repo.profile.value,
                            repo.getAppliedGrantIds(),
                            repo.deviceId,
                            explicitDepositLimit = true
                        )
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
                    onStartCashLudoMatch = { cfg -> launchCashLudoWithEscrow(cfg) },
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
                    onSubmitDeposit = { amt, utr, upiApp, onComplete ->
                        dbApi.submitDeposit(playerId, profile.name, amt, utr, upiApp) { ok, msg, autoApproved, reqItem ->
                            if (ok) {
                                if (autoApproved) {
                                    repo.creditCashDeposit(amt.toDouble())
                                    rmgRepo.appendLocalTxn("DEPOSIT", amt.toDouble(), "DEPOSIT", "⚡ UPI Deposit ₹$amt")
                                    sound.playCoinReward()
                                } else {
                                    rmgRepo.appendLocalTxn("DEPOSIT", amt.toDouble(), "DEPOSIT", "UPI UTR $utr (Pending Approval)", status = "PENDING")
                                }
                                reqItem?.let { rmgRepo.updateMyDeposits(listOf(it) + myDeposits) }
                                refreshMyRmg()
                            }
                            toastMsg = msg
                            onComplete(ok)
                        }
                    },
                    onSubmitWithdrawal = { amt, method, upi, bankAcc, ifsc, holder, onComplete ->
                        if (profile.cashWinnings < amt) {
                            toastMsg = "Insufficient Withdrawable Winnings!"
                            onComplete(false)
                            return@CashWalletScreen
                        }
                        dbApi.submitWithdrawal(playerId, profile.name, amt, method, upi, bankAcc, ifsc, holder) { ok, msg, item, wallet ->
                            if (ok) {
                                if (wallet != null) {
                                    repo.applyServerWallet(
                                        wallet.cashDeposit, wallet.cashWinnings, wallet.cashBonus, wallet.kycStatus, wallet.referralCode,
                                        wallet.noAds, wallet.kingPass, wallet.userCode, wallet.vipTier, wallet.vipCashbackPct, wallet.dailyDepositLimitInr
                                    )
                                } else {
                                    repo.updateProfile { it.copy(cashWinnings = (it.cashWinnings - amt).coerceAtLeast(0.0)) }
                                }
                                rmgRepo.appendLocalTxn("WITHDRAW", -amt.toDouble(), "WINNINGS", "Withdraw ₹$amt via $method (Pending)", status = "PENDING")
                                item?.let { rmgRepo.updateMyWithdrawals(listOf(it) + myWithdrawals) }
                                refreshMyRmg()
                            }
                            toastMsg = msg
                            onComplete(ok)
                        }
                    },
                    onSubmitKyc = { fullName, pan, aadhaar4, upi, bank, ifsc, onComplete ->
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
                            onComplete(ok)
                        }
                    },
                    onApplyReferral = { code, onComplete ->
                        dbApi.applyReferralCode(playerId, code, adminConfig.referralBonusInr, repo.deviceId) { ok, msg, bonus ->
                            if (ok) {
                                repo.updateProfile { it.copy(referredBy = code, cashBonus = it.cashBonus + bonus) }
                                rmgRepo.appendLocalTxn("REFERRAL_BONUS", bonus, "BONUS", "🎁 Referral Bonus ($code)")
                                sound.playCoinReward()
                            }
                            toastMsg = msg
                            onComplete(ok)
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
                    dbApi = dbApi,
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
                                if (targetPid.equals(playerId, true)) {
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
                                    "🪙${u.coins} • 💎${u.diamonds} • Dep ₹${String.format("%.2f", u.cashDeposit)} • Cash ₹${String.format("%.2f", u.cashWinnings)} • Bon ₹${String.format("%.2f", u.cashBonus)}"
                                } else "Wallet updated!"
                                cloudManager.publishCashSyncPush(targetPid, "💼 Admin Updated Wallet: $summary")
                                if (!mode.equals("SET", true) && grantId.isNotBlank() && ((coinsVal ?: 0) != 0 || (diamondsVal ?: 0) != 0)) {
                                    cloudManager.publishRemoteGrant(targetPid, coinsVal ?: 0, diamondsVal ?: 0, reasonText, grantId)
                                }
                                if (targetPid.equals(playerId, true)) {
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
                        dbApi.adminEditUserWalletInMongo(
                            targetPlayerId = playerId,
                            mode = "DELTA",
                            cashDeposit = depD,
                            cashWinnings = winD,
                            cashBonus = bonD,
                            reason = "In-App Super Admin Self Credit"
                        ) { ok, _, updated, err ->
                            if (ok && updated != null) {
                                repo.updateProfile { cur ->
                                    cur.copy(
                                        cashDeposit = updated.cashDeposit,
                                        cashWinnings = updated.cashWinnings,
                                        cashBonus = updated.cashBonus
                                    )
                                }
                                refreshMyRmg()
                                toastMsg = "💵 Credited ${RmgWalletMath.formatInr(depD + winD + bonD)}!"
                            } else {
                                toastMsg = "⚠️ ${err.ifBlank { "Admin adjustment failed" }}"
                            }
                        }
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
                                val lj = sharedGson.toJson(cfg)
                                val sj = sharedGson.toJson(st)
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
                                // Tournament coin prize is awarded ONCE on Final win (no double payout!)
                                val finalCoins = when {
                                    cfg.isCashMatch -> 0
                                    cfg.matchType == MatchType.TOURNAMENT -> 0
                                    rawDelta > 0 -> (rawDelta * adminConfig.winRewardMultiplier).toInt()
                                    else -> 0
                                }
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
                                // Award +50 Club War Points on win!
                                if (won) {
                                    dbApi.addClubWarPointsInMongo(playerId, 50)
                                }
                                // Real Money Cash Match Settlement via Escrow ONLY (ZERO double-payout!)
                                if (cfg.isCashMatch && cfg.matchType != MatchType.TOURNAMENT) {
                                    val cashWon = when {
                                        cfg.twoWinnersSplit && rank == 1 -> cfg.cashPrizePoolInr * 0.65
                                        cfg.twoWinnersSplit && rank == 2 -> cfg.cashPrizePoolInr * 0.35
                                        won -> cfg.cashPrizePoolInr
                                        else -> 0.0
                                    }
                                    if (cfg.activeEscrowId.isNotBlank()) {
                                        dbApi.settleCashEscrowInMongo(cfg.activeEscrowId, cfg.roomCode ?: "", playerId, cashWon > 0.0, cashWon) { ok, wallet ->
                                            if (ok && wallet != null) {
                                                repo.applyServerWallet(
                                                    wallet.cashDeposit, wallet.cashWinnings, wallet.cashBonus, wallet.kycStatus, wallet.referralCode,
                                                    wallet.noAds, wallet.kingPass, wallet.userCode, wallet.vipTier, wallet.vipCashbackPct, wallet.dailyDepositLimitInr
                                                )
                                            } else if (cashWon > 0.0) {
                                                repo.creditCashWinnings(cashWon)
                                            }
                                            refreshMyRmg()
                                        }
                                    } else if (cashWon > 0.0) {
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
                                    }
                                    if (cashWon > 0.0) {
                                        dbApi.issueScratchCardMongo(playerId, profile.name, "🏆 Cash Ludo Victory Scratch Card!")
                                        notifHelper.sendNotification("💵 Cash Ludo Victory!", "+${RmgWalletMath.formatInr(cashWon)} + 🎟️ Free Scratch Card unlocked!")
                                        toastMsg = "💵 WON ${RmgWalletMath.formatInr(cashWon)} + 🎟️ SCRATCH CARD!"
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
                                    } else {
                                        if (cfg.isCashMatch) {
                                            logCashLoss(tournamentCashEntry.toDouble(), "TOURNAMENT_CASH", "Knocked out R${cfg.tournamentRound + 1}")
                                        }
                                        tournamentRound = 0
                                    }
                                }
                            },
                            onExitToHome = {
                                cfg.roomCode?.let { rc ->
                                    if (!rc.startsWith("LOCAL_")) dbApi.leaveRoom(rc, playerId)
                                }
                                repo.clearLocalMatchRecovery()
                                restoredMatchState = null
                                cloudVoice.stopAll()
                                destination = if (cfg.matchType == MatchType.TOURNAMENT) AppDestination.TOURNAMENT else AppDestination.MAIN_SHELL
                                if (!profile.noAds && !profile.kingPassActive && adminConfig.interstitialAdsEnabled) {
                                    showInterstitial = true
                                }
                            },
                            onRematch = {
                                if (cfg.matchType == MatchType.TOURNAMENT) {
                                    destination = AppDestination.TOURNAMENT
                                    return@LudoGameScreen
                                }
                                if (cfg.isCashMatch && cfg.cashEntryInr > 0) {
                                    launchCashLudoWithEscrow(cfg.copy(roomCode = "CASH_${System.currentTimeMillis()}", activeEscrowId = ""))
                                    return@LudoGameScreen
                                }
                                if (cfg.entryFee > 0) {
                                    if (repo.profile.value.coins < cfg.entryFee) {
                                        toastMsg = "Need ${formatCoins(cfg.entryFee)} 🪙 for rematch!"
                                        destination = AppDestination.MAIN_SHELL
                                        return@LudoGameScreen
                                    }
                                    repo.addCoins(-cfg.entryFee)
                                }
                                restoredMatchState = null
                                matchNonce++
                            },
                            onDoubleRematch = {
                                if (cfg.matchType == MatchType.TOURNAMENT) {
                                    destination = AppDestination.TOURNAMENT
                                    return@LudoGameScreen
                                }
                                val doubleEntry = (cfg.cashEntryInr * 2.0).coerceAtLeast(20.0)
                                val (newPrize, newRake) = RmgWalletMath.computePrizeAndRake(doubleEntry, cfg.seats.size, adminConfig.platformRakePercent)
                                toastMsg = "🔥 Locking 2X Double Stakes: ₹${doubleEntry.toInt()} → Win ${RmgWalletMath.formatInr(newPrize)}!"
                                launchCashLudoWithEscrow(
                                    cfg.copy(
                                        roomCode = "CASH2X_${System.currentTimeMillis()}",
                                        activeEscrowId = "",
                                        cashEntryInr = doubleEntry,
                                        cashPrizePoolInr = newPrize,
                                        cashRakeInr = newRake
                                    )
                                )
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
                    onRefreshWallet = { refreshMyRmg() },
                    onPlayRound = { cfg ->
                        if (cfg.isCashMatch && cfg.cashEntryInr > 0) {
                            val split = chargeCashStake(cfg.cashEntryInr, "TOURNAMENT_ENTRY", "Cash Cup 8P Entry (₹${cfg.cashEntryInr.toInt()})")
                            if (!split.ok) {
                                toastMsg = split.error
                                destination = AppDestination.CASH_WALLET
                                return@TournamentScreen
                            }
                        } else if (!cfg.isCashMatch && cfg.entryFee > 0 && cfg.tournamentRound == 0) {
                            if (repo.profile.value.coins < cfg.entryFee) {
                                toastMsg = "Need ${formatCoins(cfg.entryFee)} 🪙 to enter Coin Cup!"
                                return@TournamentScreen
                            }
                            repo.addCoins(-cfg.entryFee)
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
                                // Scheduled tournament entry was already paid on JOIN — launch without double-charging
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
                            notifHelper.sendNotification("👑 Ludo Crown v7.3 Pro", "Real Money Cash Arena + 3-Bucket UPI Wallet Active!")
                            toastMsg = "📬 Ludo Crown v7.3 Real Money Suite Active!"
                        },
                        onCashWalletClick = { sound.playButtonClick(); destination = AppDestination.CASH_WALLET },
                        onDiamondsClick = { sound.playButtonClick(); focusStoreSku = null; showStoreDeals = true },
                        onCoinsClick = { sound.playButtonClick(); focusStoreSku = null; showStoreDeals = true },
                        onCartClick = { sound.playButtonClick(); focusStoreSku = null; showStoreDeals = true }
                    )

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
                                adminConfig = adminConfig,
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
                                onSeasonClaimClick = {
                                    sound.playButtonClick()
                                    eventsInitialSubView = "season"
                                    selectedTab = BottomTab.EVENT
                                },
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
                                onDailyGoalsClick = {
                                    sound.playButtonClick()
                                    eventsInitialSubView = "goals"
                                    selectedTab = BottomTab.EVENT
                                },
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
                                initialSubView = eventsInitialSubView,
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
                                adminConfig = adminConfig,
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
                                adminConfig = adminConfig,
                                initialCategory = inventoryInitialCat,
                                sound = sound,
                                onBuyOrEquip = { cat, id, price ->
                                    val vipDisc = if (profile.kingPassActive) 15 else 0
                                    val totalDisc = (vipDisc + adminConfig.globalStoreDiscountPercent).coerceAtMost(85)
                                    val finalPrice = price * (100 - totalDisc) / 100
                                    repo.buyOrEquipItem(cat, id, finalPrice)
                                },
                                onToggleVoiceGender = { gender ->
                                    repo.updateProfile { it.copy(voiceGender = gender) }
                                },
                                onShowMessage = { toastMsg = it }
                            )

                            BottomTab.SOCIAL -> SocialTabScreen(
                                profile = profile,
                                adminConfig = adminConfig,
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
                                                launchJoinedRoom(room, seatIdx)
                                            } else {
                                                toastMsg = "🎲 Room $code created! Waiting for friend to tap Join in chat!"
                                            }
                                        } else {
                                            toastMsg = err.ifBlank { "Room $code not active" }
                                        }
                                    }
                                },
                                onLaunchRoomDirectly = { room, seatIdx -> launchJoinedRoom(room, seatIdx) },
                                onShowToast = { toastMsg = it }
                            )
                        }
                    }

                    RoyalBottomNavBar(
                        selectedTab = selectedTab,
                        language = profile.language,
                        onSelect = { tab ->
                            if (tab == BottomTab.ADDA && !adminConfig.featureAdda) {
                                toastMsg = "🚧 Voice Adda disabled by Admin"
                                return@RoyalBottomNavBar
                            }
                            sound.playButtonClick()
                            if (tab == BottomTab.EVENT) eventsInitialSubView = "hub"
                            selectedTab = tab
                        }
                    )
                }

                ModeSetupOverlay(
                    activeModal = activeSetupModal,
                    profile = profile,
                    adminConfig = adminConfig,
                    lanManager = lanManager,
                    cloudManager = cloudManager,
                    dbApi = dbApi,
                    onDismiss = {
                        lanManager.stopAll()
                        activeSetupModal = ActiveSetupModal.NONE
                    },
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
                    onEquipToken = { tokenId ->
                        repo.updateProfile { it.copy(equippedTokenId = tokenId) }
                    },
                    onStartMatch = { cfg ->
                        activeSetupModal = ActiveSetupModal.NONE
                        if (cfg.entryFee > 0) {
                            if (repo.profile.value.coins < cfg.entryFee) {
                                toastMsg = "Need ${formatCoins(cfg.entryFee)} 🪙 to start this table!"
                                return@ModeSetupOverlay
                            }
                            repo.addCoins(-cfg.entryFee)
                        }
                        restoredMatchState = null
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
                onUpdateStatusBio = { bio ->
                    repo.updateProfile { it.copy(statusBio = bio) }
                },
                onUpdateAvatarImage = { path ->
                    repo.updateProfile { it.copy(avatarImagePath = path) }
                    toastMsg = if (path.isBlank()) "Switched to Royal Avatar!" else "✅ Gallery profile photo saved!"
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
                    restoredMatchState = null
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
                onConsumeSpin = { repo.consumeFreeSpin() },
                onRewardWon = { coins, diamonds ->
                    repo.updateProfile { cur ->
                        cur.copy(
                            coins = cur.coins + coins,
                            diamonds = cur.diamonds + diamonds
                        )
                    }
                },
                onDismiss = { showSpinWheel = false }
            )
        }

        if (showStoreDeals) {
            DealsAndStoreModal(
                profile = profile,
                adminConfig = adminConfig,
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
                onRedeemPromoCodeAsync = { code, onResult ->
                    dbApi.redeemPromoInMongo(playerId, code) { ok, coins, diamonds, grantId, msg ->
                        if (ok) {
                            sound.playCoinReward()
                            if (grantId.isNotBlank()) repo.recordAlreadyAppliedGrantIds(listOf(grantId))
                            repo.updateProfile { cur ->
                                cur.copy(
                                    coins = cur.coins + coins,
                                    diamonds = cur.diamonds + diamonds
                                )
                            }
                            adminRepo.markPromoRedeemedLocally(code)
                            toastMsg = "🎉 $msg"
                            onResult("🎉 $msg")
                        } else {
                            toastMsg = "❌ $msg"
                            onResult("❌ $msg")
                        }
                    }
                },
                onWatchRewardedAdForCoins = {
                    val payout = adminConfig.rewardedAdCoinPayout
                    if (!adminConfig.rewardedAdsEnabled) {
                        sound.playCoinReward()
                        repo.addCoins(payout)
                        toastMsg = "🎁 +${formatCoins(payout)} Coins credited!"
                    } else {
                        rewardedAdTask = "+${formatCoins(payout)} Free Coins 🪙" to {
                            sound.playCoinReward()
                            repo.addCoins(payout)
                            toastMsg = "🎬 Ad Reward: +${formatCoins(payout)} Coins credited!"
                        }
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
                onAuthSuccess = { plObj, tok, respMsg, gids -> applyLoggedInAccount(plObj, tok, respMsg, gids) },
                onTokenRotated = { tok -> repo.saveAuthToken(tok); dbApi.setAuthToken(tok) },
                onLogoutSwitchAccount = { performLogoutSwitchAccount() },
                onDismiss = { showCloudAccount = false }
            )
        }

        // Auto-Reconnect / Resume Active Match Popup
        val rec = pendingRecovery
        if (rec != null && destination == AppDestination.MAIN_SHELL && !adminConfig.maintenanceMode && !isUserBanned) {
            MatchReconnectDialog(
                roomCode = rec.roomCode,
                onResume = {
                    try {
                        val parsedCfg = sharedGson.fromJson(rec.launchConfigJson, GameLaunchConfig::class.java)
                        val parsedState = sharedGson.fromJson(rec.matchStateJson, com.ludocrown.app.engine.MatchState::class.java)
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

        // TOP-LEVEL Emergency Maintenance Lock & Account Suspension Overlays
        // Covers EVERY destination (except SUPER_ADMIN so Admin can disable Maintenance, and AUTH_GATE for account switch)
        // Uses real pointer-consuming clickable (ZERO touch-through bypass!)
        val showBlockingLock = destination != AppDestination.SPLASH && destination != AppDestination.SUPER_ADMIN
        if (showBlockingLock && adminConfig.maintenanceMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF040B1E).copy(alpha = 0.96f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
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
        } else if (showBlockingLock && destination != AppDestination.AUTH_GATE && isUserBanned) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1A0408).copy(alpha = 0.96f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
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
                        dbApi.syncPlayerToMongo(repo.profile.value, repo.getAppliedGrantIds(), repo.deviceId) { onApplyServerSync(it) }
                        toastMsg = "🔄 Checked account status from MongoDB"
                    }, modifier = Modifier.fillMaxWidth(0.85f))
                    Spacer(Modifier.height(8.dp))
                    RoyalBluePillButton("🚪 SWITCH ACCOUNT", {
                        performLogoutSwitchAccount()
                    }, modifier = Modifier.fillMaxWidth(0.85f))
                    Spacer(Modifier.height(8.dp))
                    RoyalBluePillButton("🛡️ SUPER ADMIN LOGIN", {
                        destination = AppDestination.SUPER_ADMIN
                    }, modifier = Modifier.fillMaxWidth(0.85f))
                }
            }
        }

        // Force / Optional App Auto-Update Popup (Force Update blocks ALL screens except SUPER_ADMIN!)
        val currentVer = BuildConfig.VERSION_NAME
        val needsForceUpdate = adminConfig.forceUpdateEnabled &&
            VersionChecker.compareSemVer(currentVer, adminConfig.minRequiredVersion) < 0
        val hasOptionalUpdate = !dismissedOptionalUpdate &&
            VersionChecker.compareSemVer(currentVer, adminConfig.latestAppVersion) < 0
        val showUpdateOverlay = (needsForceUpdate && destination != AppDestination.SPLASH && destination != AppDestination.SUPER_ADMIN) ||
            (hasOptionalUpdate && destination == AppDestination.MAIN_SHELL)
        if (showUpdateOverlay && !adminConfig.maintenanceMode) {
            AppUpdateModal(
                currentVersion = currentVer,
                latestVersion = adminConfig.latestAppVersion,
                releaseNotes = adminConfig.updateReleaseNotes,
                downloadUrl = adminConfig.apkDownloadUrl,
                forced = needsForceUpdate,
                onOpenSuperAdmin = { destination = AppDestination.SUPER_ADMIN },
                onDismiss = { if (!needsForceUpdate) dismissedOptionalUpdate = true }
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
