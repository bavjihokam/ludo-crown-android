package com.ludocrown.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ludocrown.app.ads.LudoAdBannerStrip
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.engine.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.network.CloudVoiceManager
import com.ludocrown.app.network.LanMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun LudoGameScreen(
    config: GameLaunchConfig,
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    sound: SoundEngine,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    cloudVoice: CloudVoiceManager,
    dbApi: CloudDatabaseApi,
    restoredState: MatchState? = null,
    onSaveRecovery: (roomCode: String, state: MatchState) -> Unit = { _, _ -> },
    onClearRecovery: (roomCode: String) -> Unit = {},
    onSpendDiamonds: (Int) -> Boolean,
    onRemoveAdsClick: () -> Unit,
    onMatchFinished: (won: Boolean, rank: Int, coinsDelta: Int, captures: Int, sixes: Int, opponentName: String, moves: List<RecordedMoveStep>) -> Unit,
    onExitToHome: () -> Unit,
    onRematch: () -> Unit,
    onDoubleRematch: () -> Unit = onRematch
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val netState by lanManager.state.collectAsState()
    val voiceState by cloudVoice.state.collectAsState()

    LaunchedEffect(config.roomCode) {
        val vCh = config.roomCode ?: "ludo_match_${config.matchType.name}"
        cloudVoice.joinVoiceChannel(vCh)
    }

    val liveRoomKey = remember(config) { config.roomCode ?: "LOCAL_${config.matchType.name}" }
    var match by remember(config, restoredState) {
        mutableStateOf(
            restoredState ?: LudoEngine.createMatch(config).let { init ->
                if (config.variant == LudoRuleVariant.SUPREME) init.copy(rushSecondsLeft = adminConfig.supremeMatchSeconds.coerceIn(60, 600))
                else if (config.variant == LudoRuleVariant.RUSH) init.copy(rushSecondsLeft = adminConfig.rushMatchSeconds.coerceIn(60, 600))
                else init
            }
        )
    }
    var showGameStartBanner by remember(config, restoredState) { mutableStateOf(restoredState == null) }
    var diceAnimValue by remember { mutableIntStateOf(6) }
    var diceRotation by remember { mutableFloatStateOf(0f) }
    val baseTurnSecs = if (config.variant == LudoRuleVariant.RUSH) adminConfig.rushTurnSeconds else adminConfig.classicTurnSeconds
    var turnTimeLeft by remember { mutableIntStateOf(baseTurnSecs) }
    var showInGameMenu by remember { mutableStateOf(false) }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var showAdminDirector by remember { mutableStateOf(false) }
    var adminPinUnlockedInMatch by remember { mutableStateOf(false) }
    var directorPinDraft by remember { mutableStateOf("") }
    var isMatchPaused by remember { mutableStateOf(false) }
    val queuedDiceBySeat by LiveMatchBridge.queuedDiceBySeat.collectAsState()
    val repeatLockSeats by LiveMatchBridge.repeatLockSeats.collectAsState()
    var floatingReaction by remember { mutableStateOf<Pair<String, String>?>(null) }
    var captureFlashText by remember { mutableStateOf<String?>(null) }
    var resultRecorded by remember(config) { mutableStateOf(false) }
    val recordedMoves = remember(config) { mutableStateListOf<RecordedMoveStep>() }

    fun logRealMove(before: MatchState, tokenId: Int, after: MatchState, effect: MoveEffect) {
        val seat = before.controllingSeatForMove
        val bp = before.players.getOrNull(seat) ?: return
        val ap = after.players.getOrNull(seat) ?: return
        val fromP = bp.tokens.firstOrNull { it.id == tokenId }?.progress ?: -1
        val toP = ap.tokens.firstOrNull { it.id == tokenId }?.progress ?: fromP
        recordedMoves.add(
            RecordedMoveStep(
                step = recordedMoves.size + 1,
                seatIndex = seat,
                colorName = bp.color.name,
                playerName = bp.name,
                dice = before.diceValue,
                tokenId = tokenId,
                fromProg = fromP,
                toProg = toP,
                captured = effect.capturedColor != null,
                reachedHome = effect.reachedHome,
                scoreAfter = ap.score
            )
        )
    }

    val diceSkin = remember(profile.equippedDiceId) {
        GameCatalog.diceSkins.firstOrNull { it.id == profile.equippedDiceId } ?: GameCatalog.diceSkins.first()
    }
    val tokenSkin = remember(profile.equippedTokenId) {
        GameCatalog.tokenSkins.firstOrNull { it.id == profile.equippedTokenId } ?: GameCatalog.tokenSkins.first()
    }
    val boardTheme = remember(profile.equippedThemeId) {
        GameCatalog.boardThemes.firstOrNull { it.id == profile.equippedThemeId } ?: GameCatalog.boardThemes.first()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) lanManager.setMicEnabled(true)
    }

    // Dismiss "GAME START" banner after 1.6s
    LaunchedEffect(config) {
        sound.playTokenExit()
        delay(1600)
        showGameStartBanner = false
    }

    // Instantly Publish Live Match State to LiveMatchBridge + Auto-Reconnect Recovery Backup!
    LaunchedEffect(match, isMatchPaused, queuedDiceBySeat, repeatLockSeats) {
        LiveMatchBridge.publishState(match, isMatchPaused, queuedDiceBySeat, repeatLockSeats)
        if (match.phase != TurnPhase.MATCH_OVER) {
            onSaveRecovery(liveRoomKey, match)
        } else {
            onClearRecovery(liveRoomKey)
        }
    }

    // Durable Room-Scoped MongoDB Admin Command Poller (supports 10+ simultaneous live matches!)
    val handledServerCmdIds = remember(config) { mutableSetOf<String>() }
    LaunchedEffect(config) {
        while (true) {
            val srv = withContext(Dispatchers.IO) { dbApi.fetchLiveAdminControlsSync(liveRoomKey) }
            if (srv != null) {
                LiveMatchBridge.syncFromServerDice(srv.adminDiceBySeat, srv.adminRepeatSeats)
                val freshCmds = srv.pendingCommands.filter { it.first !in handledServerCmdIds }
                if (freshCmds.isNotEmpty()) {
                    val ackIds = mutableListOf<String>()
                    freshCmds.forEach { (id, cmd, args) ->
                        handledServerCmdIds.add(id)
                        ackIds.add(id)
                        when (cmd) {
                            "TELEPORT" -> {
                                val p = args.split(",")
                                if (p.size == 3) {
                                    LiveMatchBridge.dispatchCommand(
                                        AdminMatchCommand.TeleportToken(
                                            p[0].toIntOrNull() ?: 0,
                                            p[1].toIntOrNull() ?: 0,
                                            p[2].toIntOrNull() ?: 0
                                        )
                                    )
                                }
                            }
                            "FORCE_TURN" -> args.toIntOrNull()?.let { LiveMatchBridge.dispatchCommand(AdminMatchCommand.ForceTurnSeat(it)) }
                            "PAUSE" -> LiveMatchBridge.dispatchCommand(AdminMatchCommand.SetPaused(args == "true"))
                            "DECLARE_WINNER" -> args.toIntOrNull()?.let { LiveMatchBridge.dispatchCommand(AdminMatchCommand.DeclareWinner(it)) }
                        }
                    }
                    dbApi.ackAdminCommandsInMongo(ackIds, liveRoomKey)
                }
            }
            delay(1200)
        }
    }

    // Listen for Live Admin Director Commands (both In-App Offline & Remote Web Admin!)
    DisposableEffect(config) {
        LiveMatchBridge.onExecuteCommand = { cmd ->
            when (cmd) {
                is AdminMatchCommand.SetPlayerDice -> { /* Handled silently in LiveMatchBridge — NO auto-roll! */ }
                is AdminMatchCommand.ClearAllDice -> { /* Handled silently in LiveMatchBridge */ }
                is AdminMatchCommand.TeleportToken -> {
                    match = LudoEngine.adminTeleportToken(match, cmd.seatIndex, cmd.tokenId, cmd.newProgress)
                    sound.playTokenExit()
                }
                is AdminMatchCommand.ForceTurnSeat -> {
                    match = LudoEngine.adminForceTurnSeat(match, cmd.seatIndex)
                    sound.playButtonClick()
                }
                is AdminMatchCommand.SetPaused -> {
                    isMatchPaused = cmd.paused
                    match = match.copy(bannerText = if (cmd.paused) "⏸️ Match Paused by Admin" else "▶ Match Resumed")
                }
                is AdminMatchCommand.DeclareWinner -> {
                    match = LudoEngine.adminDeclareWinner(match, cmd.seatIndex)
                    sound.playVictory()
                }
            }
        }
        onDispose {
            LiveMatchBridge.onExecuteCommand = null
            LiveMatchBridge.publishState(null)
        }
    }

    // Real Multi-Device Seat Ownership Check:
    // Offline (Computer/Pass-N-Play): local phone controls all non-bot seats.
    // Remote Multiplayer (Online/Cash/Friends/TeamUp): local phone ONLY controls `config.mySeatIndex`!
    fun isLocalControlFor(seatIndex: Int): Boolean {
        val p = match.players.getOrNull(seatIndex) ?: return false
        if (p.isBot) return false
        return if (!config.isRemoteMultiplayer) true else seatIndex == config.mySeatIndex
    }

    // Execute a Dice Roll + smooth tumble animation (broadcasts to all real remote phones!)
    fun triggerRoll(forcedRoll: Int? = null, fromRemote: Boolean = false) {
        if (match.phase != TurnPhase.WAITING_FOR_ROLL || showGameStartBanner || isMatchPaused) return
        val actingSeat = match.currentTurnSeat
        val actingPlayer = match.players.getOrNull(actingSeat) ?: return
        if (!fromRemote && !actingPlayer.isBot && !isLocalControlFor(actingSeat)) return

        scope.launch {
            match = match.copy(phase = TurnPhase.ROLLING)
            sound.playDiceRoll()
            // Fetch latest authoritative Room-Scoped MongoDB Admin rigged dice IN PARALLEL with the 330ms dice tumble animation!
            val serverSyncJob = async(Dispatchers.IO) { dbApi.fetchLiveAdminControlsSync(liveRoomKey) }
            repeat(6) { step ->
                diceAnimValue = Random.nextInt(1, 7)
                diceRotation = (step + 1) * 60f
                delay(55)
            }
            diceRotation = 0f
            val latestServer = withTimeoutOrNull(900L) { serverSyncJob.await() }
            if (latestServer != null) {
                LiveMatchBridge.syncFromServerDice(latestServer.adminDiceBySeat, latestServer.adminRepeatSeats)
            }
            val queuedAdminRoll = LiveMatchBridge.consumeQueuedDiceForSeat(actingSeat)
            if (queuedAdminRoll != null) {
                dbApi.consumeAdminDiceInMongo(actingSeat, liveRoomKey)
            }
            val qaOverride = if (adminConfig.qaTestModeEnabled && adminConfig.qaForcedDice in 1..6 && actingSeat == config.mySeatIndex) adminConfig.qaForcedDice else null
            val houseBotRoll = if (
                forcedRoll == null && queuedAdminRoll == null && qaOverride == null &&
                config.isCashMatch && adminConfig.cashHouseEdgePercent > 0 &&
                actingPlayer.isBot &&
                Random.nextInt(100) < adminConfig.cashHouseEdgePercent
            ) {
                if (actingPlayer.tokens.all { it.progress == -1 }) 6 else listOf(4, 5, 6).random()
            } else null

            val rolledState = LudoEngine.applyDiceRoll(match, forcedRoll ?: queuedAdminRoll ?: qaOverride ?: houseBotRoll)
            diceAnimValue = rolledState.diceValue
            match = rolledState

            // Broadcast real dice roll to all connected phones in this Room!
            if (!fromRemote && config.isRemoteMultiplayer && config.roomCode != null) {
                cloudManager.sendRoomAction(config.roomCode, "ROLL", "$actingSeat:${rolledState.diceValue}")
            }

            if (rolledState.diceValue == 6) {
                sound.speakCallout(if (profile.language == "हिन्दी") "छक्का! फिर से चलें" else "Six! Bonus roll!", profile.language)
            }
            turnTimeLeft = baseTurnSecs

            // Auto-move ONLY for the locally controlled seat when exactly 1 token is movable
            val activePlayer = rolledState.players[rolledState.currentTurnSeat]
            val localCanAutoMove = !fromRemote && isLocalControlFor(rolledState.controllingSeatForMove)
            if (localCanAutoMove && rolledState.phase == TurnPhase.WAITING_FOR_MOVE && !activePlayer.isBot && rolledState.movableTokenIds.size == 1) {
                delay(240)
                val singleId = rolledState.movableTokenIds.first()
                if (config.isRemoteMultiplayer && config.roomCode != null) {
                    cloudManager.sendRoomAction(config.roomCode, "MOVE", "${rolledState.controllingSeatForMove}:$singleId")
                }
                val beforeSnap = match
                performTokenMove(
                    current = beforeSnap,
                    tokenId = singleId,
                    sound = sound,
                    onStep = { match = it },
                    onDone = { next, effect ->
                        logRealMove(beforeSnap, singleId, next, effect)
                        match = next
                        if (effect.capturedColor != null) {
                            captureFlashText = "💥 CAPTURED!"
                            sound.speakCallout(if (profile.language == "हिन्दी") "गोटी कट गई!" else "Captured!", profile.language)
                        } else if (effect.reachedHome) {
                            sound.speakCallout(if (profile.language == "हिन्दी") "गोटी घर पहुँच गई!" else "Token Home!", profile.language)
                        }
                    }
                )
            }
        }
    }

    fun triggerMove(tokenId: Int, fromRemote: Boolean = false) {
        if (match.phase != TurnPhase.WAITING_FOR_MOVE) return
        if (tokenId !in match.movableTokenIds) return
        val actingSeat = match.controllingSeatForMove
        val actingPlayer = match.players.getOrNull(actingSeat) ?: return
        if (!fromRemote && !actingPlayer.isBot && !isLocalControlFor(actingSeat)) return

        if (!fromRemote && config.isRemoteMultiplayer && config.roomCode != null) {
            cloudManager.sendRoomAction(config.roomCode, "MOVE", "$actingSeat:$tokenId")
        }
        scope.launch {
            val beforeSnap = match
            performTokenMove(
                current = beforeSnap,
                tokenId = tokenId,
                sound = sound,
                onStep = { match = it },
                onDone = { next, effect ->
                    logRealMove(beforeSnap, tokenId, next, effect)
                    match = next
                    if (effect.capturedColor != null) {
                        captureFlashText = "💥 CAPTURED!"
                    }
                }
            )
        }
    }

    // Clear capture flash toast
    LaunchedEffect(captureFlashText) {
        if (captureFlashText != null) {
            delay(1300)
            captureFlashText = null
        }
    }

    // Clear floating emoji reaction
    LaunchedEffect(floatingReaction) {
        if (floatingReaction != null) {
            delay(2200)
            floatingReaction = null
        }
    }

    // Bot AI Loop
    LaunchedEffect(match.currentTurnSeat, match.phase, showGameStartBanner, isMatchPaused) {
        if (showGameStartBanner || isMatchPaused || match.phase == TurnPhase.MATCH_OVER) return@LaunchedEffect
        val curPlayer = match.players[match.currentTurnSeat]
        if (!curPlayer.isBot) return@LaunchedEffect

        if (match.phase == TurnPhase.WAITING_FOR_ROLL) {
            delay(650)
            triggerRoll()
        } else if (match.phase == TurnPhase.WAITING_FOR_MOVE) {
            delay(500)
            val bestId = LudoEngine.chooseBestAIMove(match)
            triggerMove(bestId)
        }
    }

    // Turn Countdown Timer + Auto-Play on Timeout
    LaunchedEffect(match.currentTurnSeat, match.phase, showGameStartBanner, isMatchPaused) {
        if (showGameStartBanner || isMatchPaused || match.phase == TurnPhase.MATCH_OVER) return@LaunchedEffect
        val maxSecs = if (config.variant == LudoRuleVariant.RUSH) 10 else 15
        turnTimeLeft = maxSecs
        while (turnTimeLeft > 0 && (match.phase == TurnPhase.WAITING_FOR_ROLL || match.phase == TurnPhase.WAITING_FOR_MOVE)) {
            delay(1000)
            turnTimeLeft--
        }
        if (turnTimeLeft <= 0) {
            // In remote multiplayer, ONLY the active player's phone runs auto-play on timeout!
            val shouldAct = !config.isRemoteMultiplayer || isLocalControlFor(match.currentTurnSeat)
            if (shouldAct) {
                if (match.phase == TurnPhase.WAITING_FOR_ROLL) {
                    triggerRoll()
                } else if (match.phase == TurnPhase.WAITING_FOR_MOVE && match.movableTokenIds.isNotEmpty()) {
                    triggerMove(LudoEngine.chooseBestAIMove(match))
                }
            }
        }
    }

    // Rush & Supreme Score Mode Global Countdown Timer
    LaunchedEffect(config.variant, match.phase) {
        val isTimed = config.variant == LudoRuleVariant.RUSH || config.variant == LudoRuleVariant.SUPREME
        if (!isTimed || match.phase == TurnPhase.MATCH_OVER) return@LaunchedEffect
        while (match.rushSecondsLeft > 0 && match.phase != TurnPhase.MATCH_OVER) {
            delay(1000)
            if (!isMatchPaused) {
                match = match.copy(rushSecondsLeft = match.rushSecondsLeft - 1)
            }
        }
        if (match.rushSecondsLeft <= 0 && match.phase != TurnPhase.MATCH_OVER) {
            match = LudoEngine.finishRushByTimer(match)
        }
    }

    // Record Match Stats & Coins once Match Ends (supports 4P 2-Winners 65%/35% Split!)
    LaunchedEffect(match.phase) {
        if (match.phase == TurnPhase.MATCH_OVER && !resultRecorded) {
            resultRecorded = true
            sound.playVictory()
            val mySeat = if (config.mySeatIndex >= 0) config.mySeatIndex else 0
            val human = match.players.getOrNull(mySeat) ?: match.players.first()
            val won = if (config.isTeamUp) match.winningTeamId == human.teamId
            else if (config.twoWinnersSplit) human.finishedRank in 1..2
            else human.finishedRank == 1
            val coinsDelta = when {
                config.twoWinnersSplit && human.finishedRank == 1 -> (config.prizePool * 65 / 100) - config.entryFee
                config.twoWinnersSplit && human.finishedRank == 2 -> (config.prizePool * 35 / 100) - config.entryFee
                won -> (if (config.prizePool > 0) config.prizePool - config.entryFee else 250).coerceAtLeast(150)
                else -> -config.entryFee
            }
            val oppName = match.players.firstOrNull { it.seatIndex != mySeat }?.name ?: "Opponent"
            onMatchFinished(
                won,
                human.finishedRank.coerceAtLeast(1),
                coinsDelta,
                human.captures,
                human.sixes,
                oppName,
                recordedMoves.toList()
            )
        }
    }

    // Cloud Room Live Sync Listener (Real 4G/5G Turn-by-Turn Sync across 2-6 Phones!)
    LaunchedEffect(config.roomCode) {
        val code = config.roomCode ?: return@LaunchedEffect
        cloudManager.joinRoomChannel(code, profile.name)
        cloudManager.onRoomEvent = { _, payload ->
            val parts = payload.split("|", limit = 2)
            if (parts.size == 2) {
                when (parts[0]) {
                    "EMOJI" -> floatingReaction = "Player" to parts[1]
                    "ROLL" -> {
                        val sub = parts[1].split(":")
                        if (sub.size == 2) {
                            val seat = sub[0].toIntOrNull()
                            val diceVal = sub[1].toIntOrNull()
                            if (seat != null && diceVal != null && seat == match.currentTurnSeat && seat != config.mySeatIndex) {
                                triggerRoll(forcedRoll = diceVal, fromRemote = true)
                            }
                        } else {
                            parts[1].toIntOrNull()?.let { r -> triggerRoll(forcedRoll = r, fromRemote = true) }
                        }
                    }
                    "MOVE" -> {
                        val sub = parts[1].split(":")
                        if (sub.size == 2) {
                            val seat = sub[0].toIntOrNull()
                            val tid = sub[1].toIntOrNull()
                            if (seat != null && tid != null && seat == match.controllingSeatForMove && seat != config.mySeatIndex) {
                                triggerMove(tid, fromRemote = true)
                            }
                        } else {
                            parts[1].toIntOrNull()?.let { tid -> triggerMove(tid, fromRemote = true) }
                        }
                    }
                }
            }
        }
    }

    // Pulsing highlight + animated board theme shimmer phase
    val pulseInf = rememberInfiniteTransition(label = "tokPulse")
    val highlightPulse by pulseInf.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "pulse"
    )
    val themeAnimPhase by pulseInf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
        label = "themePhase"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()

        // Live Animated Board Theme Ambient Backdrop (Egypt Gold / Nature / Disco / Candy / Cricket!)
        AnimatedThemeBackdrop(themeId = boardTheme.id, phase = themeAnimPhase)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Ad Banner (Hidden if No Ads / Crown Pass / Admin disabled Banner Ads!)
            LudoAdBannerStrip(
                adsDisabled = profile.noAds || profile.kingPassActive || !adminConfig.bannerAdsEnabled,
                onRemoveAdsClick = onRemoveAdsClick,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            if (adminConfig.qaTestModeEnabled) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFDC2626))
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        "🧪 QA TEST MODE • Forced Dice: ${if (adminConfig.qaForcedDice == 0) "RNG" else adminConfig.qaForcedDice}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
            if (config.variant == LudoRuleVariant.SUPREME || config.variant == LudoRuleVariant.RUSH || config.variant == LudoRuleVariant.TURBO) {
                val mins = match.rushSecondsLeft / 60
                val secs = match.rushSecondsLeft % 60
                val isTurbo = config.variant == LudoRuleVariant.TURBO
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A1D4D).copy(alpha = 0.92f))
                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isTurbo) "⚡ TURBO MOVES" else "⏱️ ${String.format("%02d:%02d", mins, secs)}",
                        color = if (!isTurbo && match.rushSecondsLeft <= 30) Color(0xFFF87171) else LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        match.players.forEach { p ->
                            Text(
                                if (isTurbo) "${p.color.displayName.take(1)}:${p.score}(${p.movesLeft}m)" else "${p.color.displayName.take(1)}:${p.score}",
                                color = p.color.light,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            // Top Match Header Strip (Mode Badge + Rush Timer + Room Code + Voice Toggle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF06163B).copy(alpha = 0.85f))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = buildString {
                            if (config.isCashMatch) {
                                append("💵 CASH ₹${config.cashEntryInr.toInt()} → WIN ${RmgWalletMath.formatInr(config.cashPrizePoolInr)}")
                            } else {
                                append(config.variant.label.uppercase())
                                if (config.isTeamUp) append(" • 2v2")
                                if (config.boardShape != BoardShape.FOUR_PLAYER) append(" • ${config.boardShape.label}")
                                if (config.prizePool > 0) append(" • 🪙${formatCoins(config.prizePool)}")
                            }
                        },
                        color = if (config.isCashMatch) Color(0xFF4ADE80) else LudoPalette.GoldText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                if (config.variant == LudoRuleVariant.RUSH) {
                    val m = match.rushSecondsLeft / 60
                    val s = match.rushSecondsLeft % 60
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFDC2626))
                            .border(1.5.dp, Color.White, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("⏱ %02d:%02d".format(m, s), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }

                // Cross-Network 4G/5G + LAN Voice Mic & Speaker Pill
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (voiceState.activeSpeakerName != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF15803D))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("🔊 ${voiceState.activeSpeakerName}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    val micActive = voiceState.micLive || netState.micEnabled
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (micActive) Color(0xFF16A34A) else Color(0xFF1E3A8A))
                            .border(1.5.dp, LudoPalette.GoldBorder, CircleShape)
                            .clickable {
                                if (micActive) {
                                    lanManager.setMicEnabled(false)
                                    cloudVoice.setMicLive(false, profile.name)
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        lanManager.setMicEnabled(true)
                                        cloudVoice.setMicLive(true, profile.name)
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (micActive) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "4G/5G Mic",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (voiceState.speakerOn) Color(0xFF1D4ED8) else Color(0xFF475569))
                            .border(1.5.dp, LudoPalette.GoldBorder, CircleShape)
                            .clickable {
                                val next = !voiceState.speakerOn
                                lanManager.setSpeakerEnabled(next)
                                cloudVoice.setSpeakerOn(next)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (voiceState.speakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Speaker",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Top Player HUD Row (Seats 1 & 2 for 4P, or top players for 5P/6P)
            val topPlayers = match.players.filter { it.armIndex == 1 || it.armIndex == 2 || it.armIndex == 4 }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                topPlayers.forEach { p ->
                    PlayerHudPod(
                        player = p,
                        isActive = match.currentTurnSeat == p.seatIndex,
                        canRoll = match.currentTurnSeat == p.seatIndex && match.phase == TurnPhase.WAITING_FOR_ROLL && isLocalControlFor(p.seatIndex),
                        diceValue = if (match.currentTurnSeat == p.seatIndex) diceAnimValue else 6,
                        diceRotation = if (match.currentTurnSeat == p.seatIndex) diceRotation else 0f,
                        diceSkin = diceSkin,
                        turnTimeFraction = if (match.currentTurnSeat == p.seatIndex) turnTimeLeft / 15f else 0f,
                        onRollClick = { triggerRoll() },
                        modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                    )
                }
            }

            // Status Banner Pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF06163B).copy(alpha = 0.9f))
                    .border(1.2.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Text(match.bannerText, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            // CENTER BOARD CANVAS (15x15 Classic OR 5P Pentagon OR 6P Hexagon!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .shadow(10.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .border(3.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (match.arms == 4) {
                    Classic15x15BoardCanvas(
                        match = match,
                        boardTheme = boardTheme,
                        tokenShapeKey = tokenSkin.shapeKey,
                        highlightPulse = highlightPulse,
                        onTokenTap = { tokenId -> triggerMove(tokenId) }
                    )
                } else {
                    RadialPolygonBoardCanvas(
                        match = match,
                        boardTheme = boardTheme,
                        tokenShapeKey = tokenSkin.shapeKey,
                        highlightPulse = highlightPulse,
                        onTokenTap = { tokenId -> triggerMove(tokenId) }
                    )
                }

                // Exact Ludo King "GAME START" Banner Overlay!
                if (showGameStartBanner) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.74f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF040D24), Color(0xFF0F2963), Color(0xFF040D24))))
                            .border(2.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedArcadeText("GAME START", fontSize = 26.sp, color = LudoPalette.GoldText)
                    }
                }

                // Capture Burst Overlay
                if (captureFlashText != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFDC2626).copy(alpha = 0.92f))
                            .border(2.dp, Color.White, RoundedCornerShape(16.dp))
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        OutlinedArcadeText(captureFlashText!!, fontSize = 22.sp, color = LudoPalette.GoldText)
                    }
                }

                // Animated Multi-Particle Flying Emoji Burst
                if (floatingReaction != null) {
                    val burstOffsetY by animateFloatAsState(
                        targetValue = -32f,
                        animationSpec = tween(1400),
                        label = "emojiFly"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = burstOffsetY.dp)
                    ) {
                        Text(floatingReaction!!.second, fontSize = 44.sp)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0F172A).copy(alpha = 0.90f))
                                .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(floatingReaction!!.first, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Popular Mode Power-Up Bar (Dice Re-Roll + Shield using Diamonds!)
            if (config.variant == LudoRuleVariant.POPULAR && match.currentTurnSeat == 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                ) {
                    val canReroll = match.phase == TurnPhase.WAITING_FOR_MOVE && !match.rerollUsedThisTurn
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canReroll) Color(0xFF7E22CE) else Color(0xFF1E293B))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable(enabled = canReroll) {
                                if (onSpendDiamonds(5)) {
                                    match = match.copy(phase = TurnPhase.WAITING_FOR_ROLL, rerollUsedThisTurn = true)
                                    triggerRoll()
                                }
                            }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(AppStrings.tr(profile.language, "reroll_dice"), color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                    val shielded = 0 in match.shieldedSeats
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (shielded) Color(0xFF15803D) else Color(0xFF0284C7))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable(enabled = !shielded) {
                                if (onSpendDiamonds(5)) {
                                    match = match.copy(shieldedSeats = match.shieldedSeats + 0, bannerText = "🛡️ Shield Active for 1 Round!")
                                    sound.playCoinReward()
                                }
                            }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (shielded) "🛡️ SHIELD ACTIVE" else AppStrings.tr(profile.language, "shield_btn"), color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }

            // Bottom Player HUD Row (Seats 0 & 3 for 4P, or bottom players for 5P/6P)
            val bottomPlayers = match.players.filter { it.armIndex == 0 || it.armIndex == 3 || it.armIndex == 5 }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                bottomPlayers.forEach { p ->
                    PlayerHudPod(
                        player = p,
                        isActive = match.currentTurnSeat == p.seatIndex,
                        canRoll = match.currentTurnSeat == p.seatIndex && match.phase == TurnPhase.WAITING_FOR_ROLL && isLocalControlFor(p.seatIndex),
                        diceValue = if (match.currentTurnSeat == p.seatIndex) diceAnimValue else 6,
                        diceRotation = if (match.currentTurnSeat == p.seatIndex) diceRotation else 0f,
                        diceSkin = diceSkin,
                        turnTimeFraction = if (match.currentTurnSeat == p.seatIndex) turnTimeLeft / 15f else 0f,
                        onRollClick = { triggerRoll() },
                        modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                    )
                }
            }

            // Bottom Utility Bar (Exact Ludo King Bottom-Left Menu Button + Emoji & Quick Chat Triggers)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Bottom-Left Gold Menu Button (seen in 09_spin_wheel.png!)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)))
                        .border(2.dp, LudoPalette.GoldBorder, CircleShape)
                        .clickable {
                            sound.playButtonClick()
                            showInGameMenu = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = LudoPalette.GoldText)
                }

                // Quick Emoji Bar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF06163B).copy(alpha = 0.85f))
                        .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    listOf("😂", "🔥", "👏", "😡", "👑").forEach { em ->
                        Text(
                            text = em,
                            fontSize = 22.sp,
                            modifier = Modifier.clickable {
                                sound.playButtonClick()
                                floatingReaction = profile.name to em
                                config.roomCode?.let { cloudManager.sendRoomAction(it, "EMOJI", em) }
                            }
                        )
                    }
                    Icon(
                        Icons.Default.Chat,
                        contentDescription = "Quick Chat",
                        tint = LudoPalette.GoldText,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { showEmojiDrawer = !showEmojiDrawer }
                    )
                }
            }
        }

        // Quick Chat Picker Overlay
        if (showEmojiDrawer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showEmojiDrawer = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                RoyalModalPanel(
                    title = "QUICK CHAT & EMOJIS",
                    onClose = { showEmojiDrawer = false },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    GameCatalog.quickChats.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            row.forEach { qc ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1D4ED8))
                                        .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            floatingReaction = profile.name to qc.text
                                            showEmojiDrawer = false
                                        }
                                        .padding(vertical = 8.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(qc.text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // In-Game Pause / Settings / Exit Menu Drawer
        if (showInGameMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable { showInGameMenu = false },
                contentAlignment = Alignment.Center
            ) {
                RoyalModalPanel(
                    title = "GAME MENU",
                    ribbonRed = true,
                    onClose = { showInGameMenu = false },
                    modifier = Modifier.padding(24.dp)
                ) {
                    RoyalBluePillButton("▶ Resume Match", { showInGameMenu = false }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF7E22CE), Color(0xFF991B1B))))
                            .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(22.dp))
                            .clickable {
                                showInGameMenu = false
                                showAdminDirector = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedArcadeText("🛡️ ADMIN LIVE CONTROL", fontSize = 14.sp, color = LudoPalette.GoldText)
                    }
                    Spacer(Modifier.height(10.dp))
                    RoyalBluePillButton(
                        text = if (sound.sfxEnabled) "🔊 Sound FX: ON" else "🔇 Sound FX: OFF",
                        onClick = { sound.sfxEnabled = !sound.sfxEnabled },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    RoyalGreenPillButton(
                        text = "🔄 Restart Match",
                        onClick = {
                            showInGameMenu = false
                            onRematch()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFFDC2626))
                            .border(2.dp, Color.White, RoundedCornerShape(22.dp))
                            .clickable {
                                showInGameMenu = false
                                lanManager.stopAll()
                                onExitToHome()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedArcadeText("🚪 Quit to Home", fontSize = 15.sp)
                    }
                }
            }
        }

        // In-Game Super Admin Live Match Director Overlay (Works 100% OFFLINE & ONLINE!)
        if (showAdminDirector) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                if (!adminPinUnlockedInMatch) {
                    RoyalModalPanel(
                        title = "🛡️ ADMIN DIRECTOR PIN",
                        ribbonRed = true,
                        onClose = { showAdminDirector = false },
                        modifier = Modifier.padding(22.dp)
                    ) {
                        OutlinedTextField(
                            value = directorPinDraft,
                            onValueChange = { directorPinDraft = it.filter(Char::isDigit).take(4) },
                            label = { Text("Enter Admin PIN (default ${adminConfig.adminPin})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        RoyalGreenPillButton("🔓 UNLOCK LIVE CONTROL", {
                            if (directorPinDraft == adminConfig.adminPin) {
                                adminPinUnlockedInMatch = true
                                directorPinDraft = ""
                            }
                        }, modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    Box(modifier = Modifier.padding(14.dp)) {
                        LiveMatchDirectorPanel(
                            match = match,
                            isPaused = isMatchPaused,
                            queuedDiceBySeat = queuedDiceBySeat,
                            repeatLockSeats = repeatLockSeats,
                            onCommand = { cmd ->
                                LiveMatchBridge.dispatchCommand(cmd)
                                when (cmd) {
                                    is AdminMatchCommand.SetPlayerDice -> dbApi.setAdminDiceInMongo(cmd.seatIndex, cmd.value, cmd.repeatLock)
                                    is AdminMatchCommand.ClearAllDice -> dbApi.clearAllAdminDiceInMongo()
                                    else -> {}
                                }
                            },
                            onClose = { showAdminDirector = false }
                        )
                    }
                }
            }
        }

        // Victory Podium Modal
        if (match.phase == TurnPhase.MATCH_OVER) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                val mySeat = if (config.mySeatIndex >= 0) config.mySeatIndex else 0
                val human = match.players.getOrNull(mySeat) ?: match.players.first()
                val won = if (config.isTeamUp) match.winningTeamId == human.teamId
                else if (config.twoWinnersSplit) human.finishedRank in 1..2
                else human.finishedRank == 1
                val cashWonInr = when {
                    !config.isCashMatch -> 0.0
                    config.twoWinnersSplit && human.finishedRank == 1 -> config.cashPrizePoolInr * 0.65
                    config.twoWinnersSplit && human.finishedRank == 2 -> config.cashPrizePoolInr * 0.35
                    won -> config.cashPrizePoolInr
                    else -> 0.0
                }
                RoyalModalPanel(
                    title = if (won) (if (config.isCashMatch) "💵 CASH VICTORY! 👑" else "👑 VICTORY! 👑") else "MATCH FINISHED",
                    ribbonRed = !config.isCashMatch || !won,
                    modifier = Modifier.padding(20.dp)
                ) {
                    if (config.isCashMatch) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (won) Color(0xFF065F46) else Color(0xFF7F1D1D))
                                .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (won) "🎉 +${RmgWalletMath.formatInr(cashWonInr)} CREDITED TO WINNINGS!"
                                    else "Entry ${RmgWalletMath.formatInr(config.cashEntryInr)} • Better luck next match!",
                                    color = LudoPalette.GoldText,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    "Pool: ${RmgWalletMath.formatInr(config.cashPrizePoolInr)} • Platform Rake: ${RmgWalletMath.formatInr(config.cashRakeInr)}",
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    } else {
                        Text(
                            if (won) "Congratulations! You ruled the board!" else "Great game! Try a rematch!",
                            color = LudoPalette.GoldText,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    match.players.sortedBy { if (it.finishedRank == 0) 99 else it.finishedRank }.forEach { p ->
                        val medal = when (p.finishedRank) {
                            1 -> "🥇"
                            2 -> "🥈"
                            3 -> "🥉"
                            else -> "4️⃣"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.color.dark.copy(alpha = 0.65f))
                                .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("$medal  ${p.name}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("⚔ ${p.captures}  •  Score ${p.score}", color = LudoPalette.GoldText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (config.isCashMatch && config.cashEntryInr > 0) {
                        RoyalGreenPillButton(
                            text = "🔥 2X DOUBLE STAKES REMATCH (₹${(config.cashEntryInr * 2).toInt()})",
                            onClick = onDoubleRematch,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (won) {
                        RoyalBluePillButton(
                            text = "📸 SHARE VICTORY POSTER (WHATSAPP/IG)",
                            onClick = {
                                val rewardLbl = if (config.isCashMatch) RmgWalletMath.formatInr(cashWonInr) else "${(config.prizePool.takeIf { it > 0 } ?: 250)} COINS"
                                com.ludocrown.app.utils.VictoryPosterShare.shareVictoryPoster(
                                    context = context,
                                    playerName = profile.name,
                                    rewardLabel = rewardLbl,
                                    modeLabel = config.variant.label,
                                    captures = human.captures,
                                    score = human.score,
                                    referralCode = profile.referralCode
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        RoyalGreenPillButton("🔄 REMATCH", onRematch, modifier = Modifier.weight(1f))
                        RoyalBluePillButton("🏠 HOME", {
                            lanManager.stopAll()
                            onExitToHome()
                        }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private suspend fun performTokenMove(
    current: MatchState,
    tokenId: Int,
    sound: SoundEngine,
    onStep: (MatchState) -> Unit,
    onDone: (MatchState, MoveEffect) -> Unit
) {
    val seat = current.controllingSeatForMove
    val player = current.players[seat]
    val token = player.tokens.firstOrNull { it.id == tokenId } ?: return
    val steps = if (token.progress == -1) 1 else current.diceValue

    onStep(current.copy(phase = TurnPhase.ANIMATING_MOVE))
    var temp = current
    if (token.progress == -1) {
        sound.playTokenExit()
        delay(170)
    } else {
        for (s in 1 until steps) {
            val midProg = (token.progress + s).coerceAtMost(current.finishProgress)
            temp = temp.copy(
                players = temp.players.map { p ->
                    if (p.seatIndex == seat) {
                        p.copy(tokens = p.tokens.map { t -> if (t.id == tokenId) t.copy(progress = midProg) else t })
                    } else p
                }
            )
            onStep(temp)
            sound.playTokenStep()
            delay(115)
        }
    }

    val (finalState, effect) = LudoEngine.applyTokenMove(current, tokenId)
    when {
        effect.capturedColor != null -> sound.playCapture()
        effect.reachedHome -> sound.playHomeReach()
        !effect.exitedYard -> sound.playTokenStep()
    }
    onDone(finalState, effect)
}

@Composable
private fun PlayerHudPod(
    player: PlayerInMatch,
    isActive: Boolean,
    canRoll: Boolean,
    diceValue: Int,
    diceRotation: Float,
    diceSkin: DiceSkin,
    turnTimeFraction: Float,
    onRollClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatar = GameCatalog.avatars[player.avatarIndex % GameCatalog.avatars.size]
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isActive) Brush.horizontalGradient(listOf(player.color.primary, player.color.dark))
                else Brush.horizontalGradient(listOf(Color(0xFF0A1D4D), Color(0xFF061336)))
            )
            .border(
                width = if (isActive) 2.5.dp else 1.5.dp,
                color = if (isActive) LudoPalette.GoldGlow else player.color.primary.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = canRoll, onClick = onRollClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(avatar.bgHex))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(avatar.emoji, fontSize = 18.sp)
            }
            Spacer(Modifier.width(6.dp))
            Column {
                Text(
                    text = player.name,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(turnTimeFraction.coerceIn(0f, 1f))
                                .background(LudoPalette.GoldText)
                        )
                    }
                    if (canRoll) {
                        Text("TAP DICE!", color = LudoPalette.GoldText, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                } else if (player.teamId >= 0) {
                    Text(if (player.teamId == 0) "TEAM A" else "TEAM B", color = Color(0xFFBFDBFE), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Interactive 3D Dice Box!
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isActive) Color(0xFF06163B) else Color(0xFF0A1D4D).copy(alpha = 0.5f))
                .border(2.dp, if (canRoll) LudoPalette.GoldGlow else Color.White.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                .clickable(enabled = canRoll, onClick = onRollClick),
            contentAlignment = Alignment.Center
        ) {
            DiceFaceCanvas(
                value = diceValue,
                skin = diceSkin,
                sizeDp = 38.dp,
                rotationDeg = diceRotation
            )
        }
    }
}

/**
 * Pixel-faithful 15x15 Classic Ludo King Board rendered natively at 60fps on Jetpack Compose Canvas!
 */
@Composable
private fun Classic15x15BoardCanvas(
    match: MatchState,
    boardTheme: BoardThemeItem,
    tokenShapeKey: String,
    highlightPulse: Float,
    onTokenTap: (Int) -> Unit
) {
    // Track drawn positions for accurate touch hit-testing
    val clickableTargets = remember { mutableStateListOf<Pair<Int, Offset>>() }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(match.phase, match.movableTokenIds, match.controllingSeatForMove) {
                detectTapGestures { tap ->
                    if (match.phase != TurnPhase.WAITING_FOR_MOVE) return@detectTapGestures
                    val hitRadius = size.width / 15f * 1.15f
                    val best = clickableTargets
                        .map { (id, pos) -> id to hypot(tap.x - pos.x, tap.y - pos.y) }
                        .filter { it.second <= hitRadius }
                        .minByOrNull { it.second }
                    if (best != null) {
                        onTokenTap(best.first)
                    }
                }
            }
    ) {
        val cell = size.width / 15f
        val lineStroke = 1.dp.toPx()
        val gridCol = Color(0xFF1F2937)
        val cellBg = Color(boardTheme.cellLight)

        // Base board background
        drawRect(color = Color(boardTheme.boardBg))

        // 1. Draw all 15x15 white track cells first
        for (r in 0 until 15) {
            for (c in 0 until 15) {
                drawRect(
                    color = cellBg,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
                drawRect(
                    color = gridCol.copy(alpha = 0.6f),
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell),
                    style = Stroke(width = lineStroke)
                )
            }
        }

        // 2. Colored Home Stretches & Start Squares
        val armColors = listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
        armColors.forEachIndexed { armIdx, lCol ->
            // Start cell on outer track
            val startCoord = LudoEngine.classicOuterCoords[armIdx * 13]
            drawRect(lCol.primary, Offset(startCoord.first * cell, startCoord.second * cell), Size(cell, cell))
            drawRect(gridCol, Offset(startCoord.first * cell, startCoord.second * cell), Size(cell, cell), style = Stroke(lineStroke))

            // 5 Home stretch cells
            LudoEngine.classicHomeStretchCoords[armIdx]?.forEach { (cx, cy) ->
                drawRect(lCol.primary, Offset(cx * cell, cy * cell), Size(cell, cell))
                drawRect(gridCol, Offset(cx * cell, cy * cell), Size(cell, cell), style = Stroke(lineStroke))
            }
        }

        // 3. Draw 4 Star Safe Squares (indices 8, 21, 34, 47)
        listOf(8, 21, 34, 47).forEach { idx ->
            val (cx, cy) = LudoEngine.classicOuterCoords[idx]
            val center = Offset((cx + 0.5f) * cell, (cy + 0.5f) * cell)
            drawStarPath(center, cell * 0.38f, Color(0xFF334155), strokeOnly = true)
        }

        // 4. Draw 4 Corner 6x6 Home Yards (Red TL, Green TR, Blue BL, Yellow BR — exact Ludo King!)
        drawClassicYard(0, 0, cell, LudoColor.RED)
        drawClassicYard(9, 0, cell, LudoColor.GREEN)
        drawClassicYard(0, 9, cell, LudoColor.BLUE)
        drawClassicYard(9, 9, cell, LudoColor.YELLOW)

        // 5. Center 3x3 Finish Triangles (6..8, 6..8)
        val cLeft = 6f * cell
        val cRight = 9f * cell
        val cTop = 6f * cell
        val cBottom = 9f * cell
        val cMid = Offset(7.5f * cell, 7.5f * cell)

        // Top = Green, Left = Red, Bottom = Blue, Right = Yellow
        drawTriangle(Offset(cLeft, cTop), Offset(cRight, cTop), cMid, LudoColor.GREEN.primary)
        drawTriangle(Offset(cLeft, cTop), Offset(cLeft, cBottom), cMid, LudoColor.RED.primary)
        drawTriangle(Offset(cLeft, cBottom), Offset(cRight, cBottom), cMid, LudoColor.BLUE.primary)
        drawTriangle(Offset(cRight, cTop), Offset(cRight, cBottom), cMid, LudoColor.YELLOW.primary)
        drawRect(gridCol, Offset(cLeft, cTop), Size(3 * cell, 3 * cell), style = Stroke(width = 1.6.dp.toPx()))

        // 6. Group tokens by board position so overlapping tokens fan out cleanly!
        clickableTargets.clear()
        data class RenderToken(val token: TokenState, val player: PlayerInMatch, val baseCenter: Offset)

        val allRender = mutableListOf<RenderToken>()
        match.players.forEach { p ->
            p.tokens.forEach { t ->
                val center = computeClassicTokenOffset(match, p, t, cell)
                allRender.add(RenderToken(t, p, center))
            }
        }

        val grouped = allRender.groupBy { "${(it.baseCenter.x / 4f).toInt()}_${(it.baseCenter.y / 4f).toInt()}" }
        grouped.values.forEach { stack ->
            val count = stack.size
            val scale = if (count > 1) 0.72f else 1f
            stack.forEachIndexed { idx, rt ->
                val offsetShift = if (count > 1) {
                    val angle = (2.0 * PI * idx / count)
                    Offset((cos(angle) * cell * 0.22f).toFloat(), (sin(angle) * cell * 0.22f).toFloat())
                } else Offset.Zero
                val pos = rt.baseCenter + offsetShift
                val isMovable = match.phase == TurnPhase.WAITING_FOR_MOVE &&
                    rt.player.seatIndex == match.controllingSeatForMove &&
                    rt.token.id in match.movableTokenIds
                if (isMovable) {
                    clickableTargets.add(rt.token.id to pos)
                }
                val r = cell * 0.42f * scale * (if (isMovable) highlightPulse else 1f)
                drawLudoTokenShape(
                    center = pos,
                    radius = r,
                    color = rt.token.color,
                    shapeKey = tokenShapeKey,
                    highlighted = isMovable
                )
            }
        }
    }
}

private fun computeClassicTokenOffset(match: MatchState, p: PlayerInMatch, t: TokenState, cell: Float): Offset {
    return when {
        t.progress == -1 -> {
            val slot = LudoEngine.classicYardTokenSlots[p.armIndex]?.get(t.id) ?: (2f to 11f)
            Offset(slot.first * cell, slot.second * cell)
        }
        t.progress >= match.finishProgress -> {
            val fin = LudoEngine.classicHomeFinishCoords[p.armIndex] ?: (7.5f to 7.5f)
            Offset(fin.first * cell, fin.second * cell)
        }
        t.progress > match.maxOuterProgress -> {
            val homeIdx = (t.progress - match.maxOuterProgress - 1).coerceIn(0, 4)
            val coord = LudoEngine.classicHomeStretchCoords[p.armIndex]?.get(homeIdx) ?: (7 to 7)
            Offset((coord.first + 0.5f) * cell, (coord.second + 0.5f) * cell)
        }
        else -> {
            val gIdx = match.globalTrackIndex(p.armIndex, t.progress) ?: 0
            val coord = LudoEngine.classicOuterCoords[gIdx]
            Offset((coord.first + 0.5f) * cell, (coord.second + 0.5f) * cell)
        }
    }
}

private fun DrawScope.drawClassicYard(colStart: Int, rowStart: Int, cell: Float, color: LudoColor) {
    val x = colStart * cell
    val y = rowStart * cell
    val yardSize = 6 * cell
    drawRect(color.primary, Offset(x, y), Size(yardSize, yardSize))
    drawRect(Color(0xFF1F2937), Offset(x, y), Size(yardSize, yardSize), style = Stroke(1.5.dp.toPx()))
    // Crisp White Inner Square
    val pad = cell * 0.9f
    drawRect(Color.White, Offset(x + pad, y + pad), Size(yardSize - pad * 2, yardSize - pad * 2))
    drawRect(Color(0xFF1F2937), Offset(x + pad, y + pad), Size(yardSize - pad * 2, yardSize - pad * 2), style = Stroke(1.dp.toPx()))
    // 4 Token Circles
    val slots = listOf(2f to 2f, 4f to 2f, 2f to 4f, 4f to 4f)
    slots.forEach { (sx, sy) ->
        val c = Offset(x + sx * cell, y + sy * cell)
        drawCircle(color.primary, radius = cell * 0.52f, center = c)
        drawCircle(Color(0xFF1F2937), radius = cell * 0.52f, center = c, style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.drawTriangle(p1: Offset, p2: Offset, p3: Offset, color: Color) {
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path, color)
    drawPath(path, Color(0xFF1F2937), style = Stroke(1.2.dp.toPx()))
}

/**
 * Rich HD Illustrated Animated Theme Backdrop (Egypt Pyramids / Nature Butterflies / Disco Neon / Candy / Cricket Pitch)
 */
@Composable
private fun AnimatedThemeBackdrop(themeId: String, phase: Float) {
    if (themeId == "classic") return
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (themeId == "egypt") {
            // Golden desert pyramid silhouettes along bottom
            val pyr = Path().apply {
                moveTo(0f, size.height)
                lineTo(size.width * 0.25f, size.height * 0.72f)
                lineTo(size.width * 0.55f, size.height)
                lineTo(size.width * 0.78f, size.height * 0.76f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(pyr, Color(0xFFF59E0B).copy(alpha = 0.16f))
        } else if (themeId == "disco") {
            // Pulsing Neon Equalizer Concentric Rings
            drawCircle(
                color = Color(0xFFE879F9).copy(alpha = 0.16f),
                radius = size.width * (0.35f + phase * 0.45f),
                style = Stroke(width = 4.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                radius = size.width * (0.20f + ((phase + 0.5f) % 1f) * 0.45f),
                style = Stroke(width = 3.dp.toPx())
            )
        }
        val count = 18
        for (i in 0 until count) {
            val seedX = ((i * 73) % 100) / 100f
            val baseY = ((i * 37) % 100) / 100f
            val y = ((baseY + phase) % 1f) * size.height
            val x = seedX * size.width + (sin(phase * 2 * PI + i) * 20.dp.toPx()).toFloat()
            when (themeId) {
                "egypt" -> drawStarPath(Offset(x, y), 6.dp.toPx(), Color(0xFFFDE047).copy(alpha = 0.28f))
                "nature" -> drawCircle(Color(0xFF4ADE80).copy(alpha = 0.26f), 6.dp.toPx(), Offset(x, y))
                "disco" -> drawCircle(if (i % 2 == 0) Color(0xFFE879F9).copy(alpha = 0.30f) else Color(0xFF38BDF8).copy(alpha = 0.30f), 8.dp.toPx(), Offset(x, y))
                "candy" -> drawStarPath(Offset(x, y), 7.dp.toPx(), if (i % 2 == 0) Color(0xFFF472B6).copy(alpha = 0.28f) else Color(0xFFFDE047).copy(alpha = 0.28f))
                "cricket" -> drawLine(Color(0xFF86EFAC).copy(alpha = 0.14f), Offset(0f, y), Offset(size.width, y), strokeWidth = 10.dp.toPx())
            }
        }
    }
}

/**
 * Upgraded 5-Player Pentagon & 6-Player Hexagon Star-Arm Geometric Board Renderer (Exact Ludo King Style!):
 * Renders 5 or 6 crisp radiating rectangular grid arms around a colored center polygon finish hub!
 */
@Composable
private fun RadialPolygonBoardCanvas(
    match: MatchState,
    boardTheme: BoardThemeItem,
    tokenShapeKey: String,
    highlightPulse: Float,
    onTokenTap: (Int) -> Unit
) {
    val clickableTargets = remember { mutableStateListOf<Pair<Int, Offset>>() }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(match.phase, match.movableTokenIds, match.controllingSeatForMove) {
                detectTapGestures { tap ->
                    if (match.phase != TurnPhase.WAITING_FOR_MOVE) return@detectTapGestures
                    val best = clickableTargets
                        .map { (id, pos) -> id to hypot(tap.x - pos.x, tap.y - pos.y) }
                        .filter { it.second <= 42.dp.toPx() }
                        .minByOrNull { it.second }
                    if (best != null) onTokenTap(best.first)
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension * 0.47f
        val n = match.arms
        val totalOuter = match.outerTrackLen

        drawRect(Color(boardTheme.boardBg))

        // Helper for exact Star-Arm grid coordinates!
        // Each arm i has angle theta = -PI/2 + 2*PI*i/n
        // Along each arm, local cells 0..5 go OUTWARD along right lane, 6 is tip center, 7..12 go INWARD along left lane!
        fun armCellCenter(armIdx: Int, laneOffset: Float, stepOut: Int): Offset {
            val theta = -PI / 2.0 + 2.0 * PI * armIdx / n
            val dirX = cos(theta).toFloat()
            val dirY = sin(theta).toFloat()
            val perpX = -dirY
            val perpY = dirX
            val baseDist = maxR * 0.24f
            val stepLen = maxR * 0.105f
            val laneW = maxR * 0.088f
            val dist = baseDist + stepOut * stepLen
            return Offset(
                cx + dirX * dist + perpX * laneOffset * laneW,
                cy + dirY * dist + perpY * laneOffset * laneW
            )
        }

        fun outerCellPos(globalIdx: Int): Offset {
            val arm = (globalIdx / match.cellsPerArm) % n
            val local = globalIdx % match.cellsPerArm
            return when {
                local <= 5 -> armCellCenter(arm, -1f, 5 - local) // incoming start side toward center -> wait: outward/inward visual flow
                local == 6 -> armCellCenter(arm, 0f, 6)
                else -> armCellCenter(arm, 1f, local - 7)
            }
        }

        fun homeCellPos(armIdx: Int, stepIdx: Int): Offset {
            // stepIdx 0..4 goes inward from tip (5) toward center (1)
            return armCellCenter(armIdx, 0f, 5 - stepIdx)
        }

        fun yardCenter(armIdx: Int): Offset {
            val theta = -PI / 2.0 + 2.0 * PI * (armIdx + 0.5) / n
            val r = maxR * 0.72f
            return Offset(cx + (r * cos(theta)).toFloat(), cy + (r * sin(theta)).toFloat())
        }

        // 1. Draw colored Star-Arm background wedges & Corner Home Yards
        val tileSize = maxR * 0.085f
        for (arm in 0 until n) {
            val lCol = LudoColor.entries[arm]
            val yc = yardCenter(arm)
            val yardR = maxR * 0.165f
            drawCircle(lCol.primary, yardR, yc)
            drawCircle(Color.White, yardR * 0.76f, yc)
            drawCircle(Color(0xFF1E293B), yardR, yc, style = Stroke(1.8.dp.toPx()))

            // 4 Token pads inside yard
            for (t in 0..3) {
                val ox = if (t % 2 == 0) -yardR * 0.34f else yardR * 0.34f
                val oy = if (t < 2) -yardR * 0.34f else yardR * 0.34f
                drawCircle(lCol.primary, yardR * 0.2f, Offset(yc.x + ox, yc.y + oy))
            }
        }

        // 2. Draw all 3-lane Star-Arm Grid Tiles (Outer Track + Colored Home Stretches)
        for (g in 0 until totalOuter) {
            val pos = outerCellPos(g)
            val arm = g / match.cellsPerArm
            val local = g % match.cellsPerArm
            val fill = if (local == 0) LudoColor.entries[arm].primary else Color(boardTheme.cellLight)
            drawRect(fill, Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize))
            drawRect(Color(0xFF1E293B), Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize), style = Stroke(1.dp.toPx()))
            if (local == 8) {
                drawStarPath(pos, tileSize * 0.38f, Color(0xFF1E293B), strokeOnly = true)
            }
        }
        for (arm in 0 until n) {
            val lCol = LudoColor.entries[arm]
            for (s in 0 until 5) {
                val pos = homeCellPos(arm, s)
                drawRect(lCol.primary, Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize))
                drawRect(Color(0xFF1E293B), Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize), style = Stroke(1.dp.toPx()))
            }
        }

        // 3. Draw Multi-Colored Center Finish Polygon (5 slices for 5P, 6 slices for 6P!)
        val hubR = maxR * 0.19f
        for (arm in 0 until n) {
            val a1 = -PI / 2.0 + 2.0 * PI * (arm - 0.5) / n
            val a2 = -PI / 2.0 + 2.0 * PI * (arm + 0.5) / n
            val slice = Path().apply {
                moveTo(cx, cy)
                lineTo(cx + (hubR * cos(a1)).toFloat(), cy + (hubR * sin(a1)).toFloat())
                lineTo(cx + (hubR * cos(a2)).toFloat(), cy + (hubR * sin(a2)).toFloat())
                close()
            }
            drawPath(slice, LudoColor.entries[arm].primary)
            drawPath(slice, Color(0xFF0F172A), style = Stroke(1.5.dp.toPx()))
        }

        // 4. Render All 5P / 6P Tokens
        clickableTargets.clear()
        match.players.forEach { p ->
            p.tokens.forEach { t ->
                val pos = when {
                    t.progress == -1 -> {
                        val yc = yardCenter(p.armIndex)
                        val yardR = maxR * 0.165f
                        val ox = if (t.id % 2 == 0) -yardR * 0.34f else yardR * 0.34f
                        val oy = if (t.id < 2) -yardR * 0.34f else yardR * 0.34f
                        Offset(yc.x + ox, yc.y + oy)
                    }
                    t.progress >= match.finishProgress -> Offset(cx, cy)
                    t.progress > match.maxOuterProgress -> homeCellPos(p.armIndex, (t.progress - match.maxOuterProgress - 1).coerceIn(0, 4))
                    else -> outerCellPos(match.globalTrackIndex(p.armIndex, t.progress) ?: 0)
                }
                val isMovable = match.phase == TurnPhase.WAITING_FOR_MOVE &&
                    p.seatIndex == match.controllingSeatForMove &&
                    t.id in match.movableTokenIds
                if (isMovable) clickableTargets.add(t.id to pos)
                drawLudoTokenShape(
                    center = pos,
                    radius = tileSize * 0.52f * (if (isMovable) highlightPulse else 1f),
                    color = t.color,
                    shapeKey = tokenShapeKey,
                    highlighted = isMovable
                )
            }
        }
    }
}
