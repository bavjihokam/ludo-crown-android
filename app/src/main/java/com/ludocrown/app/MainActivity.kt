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
    SPLASH, MAIN_SHELL, LUDO_GAME, SNAKES_LADDERS, SEVEN_UP_DOWN, TOURNAMENT, SPECTATE_OR_REPLAY, SUPER_ADMIN
}

class MainActivity : ComponentActivity() {
    private lateinit var repository: GameRepository
    private lateinit var adminRepo: AdminRepository
    private lateinit var soundEngine: SoundEngine
    private lateinit var lanManager: LanMultiplayerManager
    private lateinit var cloudManager: CloudMultiplayerManager
    private lateinit var cloudVoice: CloudVoiceManager
    private lateinit var dbApi: CloudDatabaseApi
    private lateinit var notifHelper: NotificationHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0E2B68"))
        )
        repository = GameRepository(applicationContext)
        adminRepo = AdminRepository(applicationContext)
        soundEngine = SoundEngine(applicationContext)
        lanManager = LanMultiplayerManager()
        cloudManager = CloudMultiplayerManager()
        cloudVoice = CloudVoiceManager(cloudManager)
        dbApi = CloudDatabaseApi(applicationContext)
        notifHelper = NotificationHelper(applicationContext)

        dbApi.checkHealth()
        dbApi.fetchAdminConfigFromMongo { json -> adminRepo.applyRemoteCloudConfig(json) }
        dbApi.syncPlayerToMongo(repository.profile.value)

        adminRepo.onPublishConfigToCloud = { json ->
            cloudManager.publishAdminConfig(json)
            dbApi.saveAdminConfigToMongo(adminRepo.config.value, "ANDROID_SYNC", "Synced config from Android")
        }
        LiveMatchBridge.onSnapshotUpdated = { snap ->
            cloudManager.publishLiveMatchSnapshot(com.google.gson.Gson().toJson(snap))
        }
        cloudManager.onRemoteMatchDirectorCmd = { cmd, args ->
            when (cmd) {
                "SET_DICE" -> args.toIntOrNull()?.let {
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.SetCurrentDice(it))
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_SET_DICE", "Dice = $it")
                }
                "QUEUE_DICE" -> args.toIntOrNull()?.let {
                    LiveMatchBridge.dispatchCommand(AdminMatchCommand.QueueNextDice(it))
                    adminRepo.logAudit("WEB_ADMIN", "LIVE_QUEUE_DICE", "Next = $it")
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
        cloudManager.onRemoteAdminConfigReceived = { json -> adminRepo.applyRemoteCloudConfig(json) }
        cloudManager.onRemoteAdminGrantReceived = { coins, diamonds, note ->
            repository.updateProfile { cur ->
                cur.copy(
                    coins = (cur.coins + coins).coerceAtLeast(0),
                    diamonds = (cur.diamonds + diamonds).coerceAtLeast(0)
                )
            }
            adminRepo.logAudit("WEB_ADMIN", "REMOTE_GRANT", "+$coins coins, +$diamonds diamonds ($note)")
            notifHelper.sendNotification("🎁 Admin Gift Received!", note.ifBlank { "+$coins Coins & +$diamonds Diamonds credited!" })
        }
        cloudManager.ensureConnected()

        setContent {
            LudoCrownTheme {
                LudoCrownApp(repository, adminRepo, soundEngine, lanManager, cloudManager, cloudVoice, dbApi, notifHelper)
            }
        }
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
    sound: SoundEngine,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    cloudVoice: CloudVoiceManager,
    dbApi: CloudDatabaseApi,
    notifHelper: NotificationHelper
) {
    val profile by repo.profile.collectAsState()
    val adminConfig by adminRepo.config.collectAsState()
    val auditLogs by adminRepo.auditLogs.collectAsState()
    val dbStatus by dbApi.status.collectAsState()
    var mongoLeaderboard by remember { mutableStateOf<List<com.ludocrown.app.network.LiveLeaderboardEntry>>(emptyList()) }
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
    var matchNonce by remember { mutableIntStateOf(0) }
    var tournamentRound by remember { mutableIntStateOf(0) }
    var spectateIsLive by remember { mutableStateOf(true) }
    var activeReplayRecord by remember { mutableStateOf<MatchRecord?>(null) }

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

    // Sync Player Profile to real MongoDB Atlas whenever wallet/level/wins change!
    LaunchedEffect(profile.coins, profile.diamonds, profile.gamesWon, profile.level, profile.name) {
        dbApi.syncPlayerToMongo(profile)
        dbApi.fetchLeaderboardFromMongo { list -> mongoLeaderboard = list }
    }

    // Periodically send live telemetry heartbeat to Web Admin Dashboard
    LaunchedEffect(cloudState.connected, profile.coins, profile.gamesWon) {
        if (cloudState.connected) {
            cloudManager.publishAdminTelemetry(
                playerName = profile.name,
                coins = profile.coins,
                diamonds = profile.diamonds,
                wins = profile.gamesWon,
                level = profile.level,
                version = "4.0.0"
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
        destination = AppDestination.MAIN_SHELL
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
                destination == AppDestination.SUPER_ADMIN -> destination = AppDestination.MAIN_SHELL
            destination == AppDestination.LUDO_GAME -> {
                lanManager.stopAll()
                cloudVoice.stopAll()
                destination = AppDestination.MAIN_SHELL
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (destination) {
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

            AppDestination.SUPER_ADMIN -> {
                SuperAdminConsoleScreen(
                    adminConfig = adminConfig,
                    auditLogs = auditLogs,
                    profile = profile,
                    friends = friends,
                    cloudState = cloudState,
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
                            onMatchFinished = { won, rank, rawDelta, captures, sixes, opp ->
                                val finalCoins = if (rawDelta > 0) (rawDelta * adminConfig.winRewardMultiplier).toInt() else rawDelta
                                repo.recordMatchResult(
                                    modeLabel = "${cfg.matchType.name} (${cfg.variant.label})",
                                    won = won,
                                    rank = rank,
                                    playerCount = cfg.seats.size,
                                    coinsDelta = finalCoins,
                                    capturesMade = captures,
                                    sixesRolled = sixes,
                                    opponentName = opp
                                )
                                val av = GameCatalog.avatars.firstOrNull { it.id == profile.equippedAvatarId }?.emoji ?: "👑"
                                dbApi.saveMatchToMongo(
                                    playerId = profile.linkedEmail.ifBlank { profile.name },
                                    playerName = profile.name,
                                    modeLabel = "${cfg.matchType.name} (${cfg.variant.label})",
                                    won = won,
                                    rank = rank,
                                    coinsDelta = finalCoins,
                                    captures = captures,
                                    sixes = sixes,
                                    opponentName = opp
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
                                if (cfg.matchType == MatchType.TOURNAMENT && won) {
                                    tournamentRound = (cfg.tournamentRound + 1).coerceAtMost(3)
                                    if (tournamentRound == 3) {
                                        repo.addCoins(5000)
                                        notifHelper.sendNotification("🏆 Crown Cup Champion!", "You won the 8-Player Tournament & earned +5,000 Coins!")
                                        toastMsg = "🏆 TOURNAMENT CHAMPION! +5,000 🪙!"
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
                            onRematch = { matchNonce++ }
                        )
                    }
                }
            }

            AppDestination.SNAKES_LADDERS -> {
                SnakesLaddersScreen(
                    profile = profile,
                    sound = sound,
                    cloudManager = cloudManager,
                    onWinReward = { coins ->
                        val boosted = (coins * adminConfig.winRewardMultiplier).toInt()
                        repo.addCoins(boosted)
                        toastMsg = "🏆 Snakes & Ladders Win! +$boosted 🪙"
                    },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.SEVEN_UP_DOWN -> {
                SevenUpDownScreen(
                    profile = profile,
                    sound = sound,
                    onCoinsDelta = { delta -> repo.addCoins(delta) },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.TOURNAMENT -> {
                TournamentScreen(
                    profile = profile,
                    currentRound = tournamentRound,
                    onPlayRound = { cfg ->
                        activeMatchConfig = cfg
                        matchNonce++
                        destination = AppDestination.LUDO_GAME
                    },
                    onResetTournament = { tournamentRound = 0 },
                    onBack = { destination = AppDestination.MAIN_SHELL }
                )
            }

            AppDestination.SPECTATE_OR_REPLAY -> {
                ReplayAndSpectateScreen(
                    isLiveSpectate = spectateIsLive,
                    replayRecord = activeReplayRecord,
                    sound = sound,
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
                            notifHelper.sendNotification("👑 Ludo Crown Live Ops", "Super Admin v4.0 + Cloud Sync Active!")
                            toastMsg = "📬 Super Admin v4.0 + Global Cloud Ready!"
                        },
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
                                onOnlineClick = {
                                    if (!adminConfig.featureOnline) { toastMsg = "🚧 Online Mode disabled by Admin"; return@HomeLobbyContent }
                                    sound.playButtonClick(); activeSetupModal = ActiveSetupModal.ONLINE
                                },
                                onTeamUpClick = { sound.playButtonClick(); activeSetupModal = ActiveSetupModal.TEAM_UP },
                                onFriendsClick = { sound.playButtonClick(); activeSetupModal = ActiveSetupModal.FRIENDS },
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
                                onSendMessage = { fid, txt -> repo.sendFriendMessage(fid, txt) },
                                onAddFriend = { name ->
                                    repo.addFriendByName(name)
                                    toastMsg = "🤝 Added $name to Friends!"
                                },
                                onChallengeFriend = { friend ->
                                    val seats = listOf(
                                        PlayerSeatConfig(LudoColor.BLUE, profile.name, isBot = false),
                                        PlayerSeatConfig(LudoColor.GREEN, friend.name, isBot = true)
                                    )
                                    activeMatchConfig = GameLaunchConfig(
                                        matchType = MatchType.FRIENDS,
                                        variant = LudoRuleVariant.CLASSIC,
                                        seats = seats,
                                        prizePool = 500
                                    )
                                    matchNonce++
                                    destination = AppDestination.LUDO_GAME
                                }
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

                // Emergency Maintenance Lock Overlay (ALWAYS leaves Super Admin Unlock reachable!)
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
                            Spacer(Modifier.height(16.dp))
                            RoyalBluePillButton("🛡️ SUPER ADMIN LOGIN", {
                                destination = AppDestination.SUPER_ADMIN
                            }, modifier = Modifier.fillMaxWidth(0.8f))
                        }
                    }
                }

                ModeSetupOverlay(
                    activeModal = activeSetupModal,
                    profile = profile,
                    lanManager = lanManager,
                    cloudManager = cloudManager,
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
                onDismiss = { showLeaderboard = false }
            )
        }

        if (showCloudAccount) {
            CloudAccountModal(
                profile = profile,
                exportSyncCode = { repo.exportSyncCode() },
                onImportSyncCode = { code -> repo.importSyncCode(code) },
                onLoginAccount = { email, provider ->
                    repo.updateProfile { it.copy(linkedEmail = email, loginProvider = provider) }
                    cloudManager.syncCloudAccount(email, repo.exportSyncCode())
                },
                onDismiss = { showCloudAccount = false }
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
