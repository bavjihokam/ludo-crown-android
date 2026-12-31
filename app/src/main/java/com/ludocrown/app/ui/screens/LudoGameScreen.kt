package com.ludocrown.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

    val liveRoomKey = remember(config.roomCode, config.matchType, config.variant) {
        config.roomCode ?: "LOCAL_${config.matchType.name}"
    }

    LaunchedEffect(liveRoomKey) {
        val vCh = config.roomCode ?: "ludo_match_${config.matchType.name}"
        cloudVoice.joinVoiceChannel(vCh)
    }

    // Sanitize restoredState if it was captured mid-roll or mid-animation so resumed games never freeze
    var match by remember(liveRoomKey, restoredState) {
        mutableStateOf(
            if (restoredState != null) {
                when (restoredState.phase) {
                    TurnPhase.ROLLING, TurnPhase.ANIMATING_MOVE -> {
                        if (restoredState.movableTokenIds.isNotEmpty()) restoredState.copy(phase = TurnPhase.WAITING_FOR_MOVE)
                        else restoredState.copy(phase = TurnPhase.WAITING_FOR_ROLL, movableTokenIds = emptyList())
                    }
                    else -> restoredState
                }
            } else {
                LudoEngine.createMatch(config, adminConfig.turboMovesPerPlayer).let { init ->
                    when (config.variant) {
                        LudoRuleVariant.SUPREME -> init.copy(rushSecondsLeft = adminConfig.supremeMatchSeconds.coerceIn(60, 600))
                        LudoRuleVariant.RUSH -> init.copy(rushSecondsLeft = adminConfig.rushMatchSeconds.coerceIn(60, 600))
                        else -> init
                    }
                }
            }
        )
    }
    var showGameStartBanner by remember(liveRoomKey, restoredState) { mutableStateOf(restoredState == null) }
    var diceAnimValue by remember { mutableIntStateOf(6) }
    var diceRotation by remember { mutableFloatStateOf(0f) }
    val baseTurnSecs = (if (config.variant == LudoRuleVariant.RUSH) adminConfig.rushTurnSeconds else adminConfig.classicTurnSeconds).coerceAtLeast(5)
    var turnTimeLeft by remember { mutableIntStateOf(baseTurnSecs) }
    var showInGameMenu by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var showAdminDirector by remember { mutableStateOf(false) }

    BackHandler(enabled = match.phase != TurnPhase.MATCH_OVER) {
        when {
            showAdminDirector -> showAdminDirector = false
            showEmojiDrawer -> showEmojiDrawer = false
            showInGameMenu -> showInGameMenu = false
            showExitConfirm -> showExitConfirm = false
            else -> {
                sound.playButtonClick()
                showExitConfirm = true
            }
        }
    }
    var adminPinUnlockedInMatch by remember { mutableStateOf(dbApi.hasAdminToken()) }
    var directorPinDraft by remember { mutableStateOf("") }
    var directorPinError by remember { mutableStateOf("") }
    var directorPinBusy by remember { mutableStateOf(false) }
    var isMatchPaused by remember { mutableStateOf(false) }
    val queuedDiceBySeat by LiveMatchBridge.queuedDiceBySeat.collectAsState()
    val repeatLockSeats by LiveMatchBridge.repeatLockSeats.collectAsState()
    var floatingReaction by remember { mutableStateOf<Pair<String, String>?>(null) }
    var captureFlashText by remember { mutableStateOf<String?>(null) }
    var resultRecorded by remember(liveRoomKey) { mutableStateOf(false) }
    val recordedMoves = remember(liveRoomKey) { mutableStateListOf<RecordedMoveStep>() }

    // Synchronous in-flight locks + remote event queues + authoritative turn sequence (zero online hangs!)
    var rollInFlight by remember(liveRoomKey) { mutableStateOf(false) }
    var moveInFlight by remember(liveRoomKey) { mutableStateOf(false) }
    var syncSeq by remember(liveRoomKey) { mutableIntStateOf(0) }
    val syncGson = remember { com.google.gson.Gson() }
    val pendingRemoteMoves = remember(liveRoomKey) { ArrayDeque<Pair<Int, Int>>() }
    val pendingRemoteRolls = remember(liveRoomKey) { ArrayDeque<Pair<Int, Int>>() }

    val isMutedUser = remember(profile.name, adminConfig.mutedUsernames) {
        adminConfig.mutedUsernames.any { it.equals(profile.name, ignoreCase = true) }
    }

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
        if (granted) {
            if (!config.isRemoteMultiplayer && netState.isConnected) {
                lanManager.setMicEnabled(true)
            } else {
                cloudVoice.setMicLive(true, profile.name)
            }
        }
    }

    // Dismiss "GAME START" banner after 1.1s and immediately drain any remote roll that arrived early!
    LaunchedEffect(liveRoomKey) {
        sound.playGameStart()
        delay(1100)
        showGameStartBanner = false
    }

    // Publish Live Match State & Recovery ONLY when actual board/turn changes (NEVER on every 1s Rush timer tick!)
    LaunchedEffect(match.currentTurnSeat, match.phase, match.diceValue, match.players, isMatchPaused, queuedDiceBySeat, repeatLockSeats) {
        if (match.phase == TurnPhase.ROLLING || match.phase == TurnPhase.ANIMATING_MOVE) return@LaunchedEffect
        LiveMatchBridge.publishState(match, isMatchPaused, queuedDiceBySeat, repeatLockSeats)
        if (match.phase != TurnPhase.MATCH_OVER) {
            onSaveRecovery(liveRoomKey, match)
        } else {
            onClearRecovery(liveRoomKey)
        }
    }

    // Durable Room-Scoped MongoDB Admin Command Poller (stops cleanly on MATCH_OVER)
    LaunchedEffect(liveRoomKey, match.phase == TurnPhase.MATCH_OVER) {
        if (match.phase == TurnPhase.MATCH_OVER) return@LaunchedEffect
        while (match.phase != TurnPhase.MATCH_OVER) {
            val srv = withContext(Dispatchers.IO) { dbApi.fetchLiveAdminControlsSync(liveRoomKey) }
            if (srv != null) {
                LiveMatchBridge.syncFromServerDice(srv.adminDiceBySeat, srv.adminRepeatSeats)
                val ackIds = mutableListOf<String>()
                srv.pendingCommands.forEach { (id, cmd, args) ->
                    ackIds.add(id)
                    if (LiveMatchBridge.tryMarkCommandHandled(id)) {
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
                }
                if (ackIds.isNotEmpty()) {
                    dbApi.ackAdminCommandsInMongo(ackIds, liveRoomKey)
                }
            }
            delay(1500)
        }
    }

    // Listen for Live Admin Director Commands (both In-App Offline & Remote Web Admin!)
    DisposableEffect(liveRoomKey) {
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
            cloudManager.onRoomEvent = null
            config.roomCode?.let { cloudManager.leaveRoomChannel(it) }
            cloudVoice.stopAll()
        }
    }

    // Real Multi-Device Seat Ownership Check
    fun isLocalControlFor(seatIndex: Int): Boolean {
        val p = match.players.getOrNull(seatIndex) ?: return false
        if (p.isBot) return false
        return if (!config.isRemoteMultiplayer) true else seatIndex == config.mySeatIndex
    }

    lateinit var triggerMove: (Int, Boolean) -> Unit
    lateinit var triggerRoll: (Int?, Boolean) -> Unit

    triggerMove = { tokenId, fromRemote ->
        if (match.phase == TurnPhase.WAITING_FOR_MOVE && !moveInFlight && !isMatchPaused) {
            if (tokenId in match.movableTokenIds) {
                val actingSeat = match.controllingSeatForMove
                val actingPlayer = match.players.getOrNull(actingSeat)
                if (actingPlayer != null && (fromRemote || actingPlayer.isBot || isLocalControlFor(actingSeat))) {
                    moveInFlight = true
                    if (!fromRemote && config.isRemoteMultiplayer && config.roomCode != null) {
                        cloudManager.sendRoomAction(config.roomCode, "MOVE", "$actingSeat:$tokenId")
                    }
                    scope.launch {
                        try {
                            val beforeSnap = match
                            performTokenMove(
                                initial = beforeSnap,
                                getLatest = { match },
                                tokenId = tokenId,
                                sound = sound,
                                onStep = { match = it },
                                onDone = { next, effect ->
                                    logRealMove(beforeSnap, tokenId, next, effect)
                                    match = next
                                    syncSeq++
                                    if (!fromRemote && config.isRemoteMultiplayer && config.roomCode != null) {
                                        try {
                                            cloudManager.sendRoomAction(config.roomCode, "STATE", "$syncSeq:${syncGson.toJson(next)}")
                                        } catch (_: Exception) {}
                                    }
                                    if (effect.capturedColor != null) {
                                        captureFlashText = "💥 CAPTURED!"
                                    }
                                }
                            )
                        } finally {
                            moveInFlight = false
                            // Drain any remote ROLL that arrived during animation
                            val queuedRoll = pendingRemoteRolls.removeFirstOrNull()
                            if (queuedRoll != null && match.phase == TurnPhase.WAITING_FOR_ROLL && queuedRoll.first == match.currentTurnSeat) {
                                triggerRoll(queuedRoll.second, true)
                            }
                        }
                    }
                }
            }
        }
    }

    triggerRoll = { forcedRoll, fromRemote ->
        if (match.phase == TurnPhase.WAITING_FOR_ROLL && !rollInFlight && !moveInFlight && !showGameStartBanner && !isMatchPaused) {
            val actingSeat = match.currentTurnSeat
            val actingPlayer = match.players.getOrNull(actingSeat)
            if (actingPlayer != null && (fromRemote || actingPlayer.isBot || isLocalControlFor(actingSeat))) {
                rollInFlight = true
                match = match.copy(phase = TurnPhase.ROLLING)
                scope.launch {
                    try {
                        sound.playDiceRoll()
                        // Instant 0ms dice roll! Background 1.5s poller already keeps LiveMatchBridge synced (zero 850ms network freeze!)
                        val animSteps = if (fromRemote) 4 else 6
                        repeat(animSteps) { step ->
                            diceAnimValue = Random.nextInt(1, 7)
                            diceRotation = (step + 1) * 60f
                            delay(if (fromRemote) 35 else 48)
                        }
                        diceRotation = 0f

                        var queuedAdminRoll: Int? = null
                        if (!fromRemote) {
                            queuedAdminRoll = LiveMatchBridge.consumeQueuedDiceForSeat(actingSeat)
                            if (queuedAdminRoll != null) {
                                scope.launch(Dispatchers.IO) { dbApi.consumeAdminDiceSync(actingSeat, liveRoomKey) }
                            }
                        }

                        // If timer ended match while rolling, abort cleanly
                        if (match.phase == TurnPhase.MATCH_OVER) return@launch

                        val qaEligible = !config.isRemoteMultiplayer || actingSeat == config.mySeatIndex
                        val qaOverride = if (!fromRemote && adminConfig.qaTestModeEnabled && adminConfig.qaForcedDice in 1..6 && qaEligible) {
                            adminConfig.qaForcedDice
                        } else null

                        val houseBotRoll = if (
                            !fromRemote && forcedRoll == null && queuedAdminRoll == null && qaOverride == null &&
                            config.isCashMatch && adminConfig.cashHouseEdgePercent > 0 &&
                            actingPlayer.isBot &&
                            Random.nextInt(100) < adminConfig.cashHouseEdgePercent
                        ) {
                            if (actingPlayer.tokens.all { it.progress == -1 }) 6 else listOf(4, 5, 6).random()
                        } else null

                        val rolledState = LudoEngine.applyDiceRoll(match, forcedRoll ?: queuedAdminRoll ?: qaOverride ?: houseBotRoll)
                        diceAnimValue = rolledState.diceValue
                        match = rolledState
                        syncSeq++

                        if (!fromRemote && config.isRemoteMultiplayer && config.roomCode != null) {
                            cloudManager.sendRoomAction(config.roomCode, "ROLL", "$actingSeat:${rolledState.diceValue}")
                            // If roll had no movable tokens (turn immediately passed), broadcast authoritative STATE so opponent never stalls!
                            if (rolledState.phase == TurnPhase.WAITING_FOR_ROLL) {
                                try {
                                    cloudManager.sendRoomAction(config.roomCode, "STATE", "$syncSeq:${syncGson.toJson(rolledState)}")
                                } catch (_: Exception) {}
                            }
                        }

                        if (rolledState.diceValue == 6) {
                            sound.playSixBonus()
                            sound.speakCallout(if (profile.language == "हिन्दी") "छक्का! फिर से चलें" else "Six! Bonus roll!", profile.language)
                        }
                        turnTimeLeft = baseTurnSecs

                        // Drain any queued remote MOVE that arrived while this phone was animating the roll!
                        if (fromRemote && rolledState.phase == TurnPhase.WAITING_FOR_MOVE) {
                            val queuedMove = pendingRemoteMoves.removeFirstOrNull()
                            if (queuedMove != null && queuedMove.first == rolledState.controllingSeatForMove && queuedMove.second in rolledState.movableTokenIds) {
                                rollInFlight = false
                                triggerMove(queuedMove.second, true)
                                return@launch
                            }
                        }

                        // Auto-move ONLY for the locally controlled seat when exactly 1 token is movable
                        val activePlayer = rolledState.players.getOrNull(rolledState.currentTurnSeat)
                        val localCanAutoMove = !fromRemote && isLocalControlFor(rolledState.controllingSeatForMove)
                        if (localCanAutoMove && rolledState.phase == TurnPhase.WAITING_FOR_MOVE && activePlayer != null && !activePlayer.isBot && rolledState.movableTokenIds.size == 1) {
                            val singleId = rolledState.movableTokenIds.first()
                            delay(240)
                            // Re-verify live state after delay (user might have paused, re-rolled, or tapped manually)
                            if (
                                match.phase == TurnPhase.WAITING_FOR_MOVE &&
                                !isMatchPaused &&
                                !moveInFlight &&
                                match.controllingSeatForMove == rolledState.controllingSeatForMove &&
                                singleId in match.movableTokenIds
                            ) {
                                rollInFlight = false
                                triggerMove(singleId, false)
                                return@launch
                            }
                        }
                    } finally {
                        rollInFlight = false
                    }
                }
            }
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
        val curPlayer = match.players.getOrNull(match.currentTurnSeat) ?: return@LaunchedEffect
        if (!curPlayer.isBot) return@LaunchedEffect

        if (match.phase == TurnPhase.WAITING_FOR_ROLL) {
            delay(650)
            triggerRoll(null, false)
        } else if (match.phase == TurnPhase.WAITING_FOR_MOVE) {
            delay(500)
            val bestId = LudoEngine.chooseBestAIMove(match)
            triggerMove(bestId, false)
        }
    }

    // Turn Countdown Timer + Auto-Play on Timeout (uses Admin configured classic/rush seconds!)
    LaunchedEffect(match.currentTurnSeat, match.phase, showGameStartBanner, isMatchPaused, baseTurnSecs) {
        if (showGameStartBanner || isMatchPaused || match.phase == TurnPhase.MATCH_OVER) return@LaunchedEffect
        if (match.phase != TurnPhase.WAITING_FOR_ROLL && match.phase != TurnPhase.WAITING_FOR_MOVE) return@LaunchedEffect
        turnTimeLeft = baseTurnSecs
        while (turnTimeLeft > 0 && (match.phase == TurnPhase.WAITING_FOR_ROLL || match.phase == TurnPhase.WAITING_FOR_MOVE)) {
            delay(1000)
            if (!isMatchPaused) {
                turnTimeLeft--
                if (turnTimeLeft in 1..4 && isLocalControlFor(match.currentTurnSeat)) {
                    sound.playTimerTick()
                }
            }
        }
        if (turnTimeLeft <= 0 && !isMatchPaused) {
            val shouldAct = !config.isRemoteMultiplayer || isLocalControlFor(match.currentTurnSeat)
            if (shouldAct) {
                if (match.phase == TurnPhase.WAITING_FOR_ROLL) {
                    triggerRoll(null, false)
                } else if (match.phase == TurnPhase.WAITING_FOR_MOVE && match.movableTokenIds.isNotEmpty()) {
                    triggerMove(LudoEngine.chooseBestAIMove(match), false)
                }
            } else if (config.isRemoteMultiplayer && config.roomCode != null) {
                // Remote opponent timed out or MQTT packet was lost! Request authoritative STATE sync first...
                cloudManager.sendRoomAction(config.roomCode, "REQ_SYNC", "${config.mySeatIndex}:$syncSeq")
                delay(4000)
                // If STILL stuck at 0s on same remote seat after 4s grace, auto-play their timed-out turn so match NEVER hangs forever!
                if (!isMatchPaused && turnTimeLeft <= 0 && !rollInFlight && !moveInFlight && match.phase != TurnPhase.MATCH_OVER) {
                    if (match.phase == TurnPhase.WAITING_FOR_ROLL) {
                        triggerRoll(null, true)
                    } else if (match.phase == TurnPhase.WAITING_FOR_MOVE && match.movableTokenIds.isNotEmpty()) {
                        triggerMove(LudoEngine.chooseBestAIMove(match), true)
                    }
                }
            }
        }
    }

    // Drain any queued remote ROLL/MOVE once GAME START banner clears!
    LaunchedEffect(showGameStartBanner) {
        if (!showGameStartBanner) {
            val qr = pendingRemoteRolls.removeFirstOrNull()
            if (qr != null && match.phase == TurnPhase.WAITING_FOR_ROLL && qr.first == match.currentTurnSeat) {
                triggerRoll(qr.second, true)
            } else {
                val qm = pendingRemoteMoves.removeFirstOrNull()
                if (qm != null && match.phase == TurnPhase.WAITING_FOR_MOVE && qm.first == match.controllingSeatForMove) {
                    triggerMove(qm.second, true)
                }
            }
        }
    }

    // Rush & Supreme Score Mode Global Countdown Timer (NEVER resets on sub-second turn transitions!)
    val isMatchEnded = match.phase == TurnPhase.MATCH_OVER
    LaunchedEffect(config.variant, isMatchPaused, isMatchEnded) {
        val isTimed = config.variant == LudoRuleVariant.RUSH || config.variant == LudoRuleVariant.SUPREME
        if (!isTimed || isMatchEnded || isMatchPaused) return@LaunchedEffect
        while (match.rushSecondsLeft > 0 && match.phase != TurnPhase.MATCH_OVER) {
            delay(1000)
            if (!isMatchPaused && match.phase != TurnPhase.MATCH_OVER) {
                val nextSec = (match.rushSecondsLeft - 1).coerceAtLeast(0)
                match = if (nextSec <= 0) {
                    LudoEngine.finishRushByTimer(match.copy(rushSecondsLeft = 0))
                } else {
                    match.copy(rushSecondsLeft = nextSec)
                }
            }
        }
    }

    // Record Match Stats & Coins once Match Ends (entry fee was ALREADY deducted at start — ZERO double-deduction!)
    LaunchedEffect(match.phase) {
        if (match.phase == TurnPhase.MATCH_OVER && !resultRecorded) {
            resultRecorded = true
            val mySeat = if (config.mySeatIndex >= 0) config.mySeatIndex else 0
            val human = match.players.getOrNull(mySeat) ?: match.players.first()
            val won = if (config.isTeamUp) match.winningTeamId == human.teamId
            else if (config.twoWinnersSplit) human.finishedRank in 1..2
            else human.finishedRank == 1
            when {
                won && config.isCashMatch -> { sound.playCashWin(); sound.playVictory() }
                won -> sound.playVictory()
                else -> sound.playDefeat()
            }
            val coinsDelta = when {
                config.isCashMatch -> 0
                config.twoWinnersSplit && human.finishedRank == 1 -> (config.prizePool * 65 / 100).coerceAtLeast(150)
                config.twoWinnersSplit && human.finishedRank == 2 -> (config.prizePool * 35 / 100).coerceAtLeast(100)
                won -> if (config.prizePool > 0) config.prizePool else 250
                else -> 0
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

    // Cloud Room Live Sync Listener (Real 4G/5G Turn-by-Turn Sync across 2-6 Phones with Deadlock Queue!)
    LaunchedEffect(config.roomCode) {
        val code = config.roomCode ?: return@LaunchedEffect
        cloudManager.joinRoomChannel(code, profile.name)
        cloudManager.onRoomEvent = { _, payload ->
            val parts = payload.split("|", limit = 2)
            if (parts.size == 2) {
                when (parts[0]) {
                    "EMOJI" -> floatingReaction = "Player" to parts[1]
                    "REROLL" -> {
                        val seat = parts[1].toIntOrNull()
                        if (seat != null && seat == match.currentTurnSeat && seat != config.mySeatIndex) {
                            match = match.copy(phase = TurnPhase.WAITING_FOR_ROLL, rerollUsedThisTurn = true, consecutiveSixes = 0)
                        }
                    }
                    "SHIELD" -> {
                        val seat = parts[1].toIntOrNull()
                        if (seat != null && seat != config.mySeatIndex) {
                            match = match.copy(shieldedSeats = match.shieldedSeats + seat, bannerText = "🛡️ Shield Activated!")
                        }
                    }
                    "ROLL" -> {
                        val sub = parts[1].split(":")
                        if (sub.size == 2) {
                            val seat = sub[0].toIntOrNull()
                            val diceVal = sub[1].toIntOrNull()
                            if (seat != null && diceVal != null && seat != config.mySeatIndex) {
                                if (showGameStartBanner || match.phase != TurnPhase.WAITING_FOR_ROLL || moveInFlight || rollInFlight) {
                                    pendingRemoteRolls.addLast(seat to diceVal)
                                } else if (seat == match.currentTurnSeat) {
                                    triggerRoll(diceVal, true)
                                }
                            }
                        } else {
                            parts[1].toIntOrNull()?.let { r -> triggerRoll(r, true) }
                        }
                    }
                    "MOVE" -> {
                        val sub = parts[1].split(":")
                        if (sub.size == 2) {
                            val seat = sub[0].toIntOrNull()
                            val tid = sub[1].toIntOrNull()
                            if (seat != null && tid != null && seat != config.mySeatIndex) {
                                if (showGameStartBanner || match.phase != TurnPhase.WAITING_FOR_MOVE || rollInFlight || moveInFlight) {
                                    pendingRemoteMoves.addLast(seat to tid)
                                } else if (seat == match.controllingSeatForMove) {
                                    triggerMove(tid, true)
                                }
                            }
                        } else {
                            parts[1].toIntOrNull()?.let { tid -> triggerMove(tid, true) }
                        }
                    }
                    "REQ_SYNC" -> {
                        // Opponent fell behind or missed a packet — send authoritative board state immediately!
                        if (match.phase != TurnPhase.ROLLING && match.phase != TurnPhase.ANIMATING_MOVE) {
                            try {
                                cloudManager.sendRoomAction(code, "STATE", "$syncSeq:${syncGson.toJson(match)}")
                            } catch (_: Exception) {}
                        }
                    }
                    "STATE" -> {
                        val colon = parts[1].indexOf(':')
                        if (colon > 0) {
                            val remoteSeq = parts[1].substring(0, colon).toIntOrNull() ?: 0
                            val jsonStr = parts[1].substring(colon + 1)
                            if (remoteSeq > syncSeq && !rollInFlight && !moveInFlight) {
                                try {
                                    val synced = syncGson.fromJson(jsonStr, MatchState::class.java)
                                    if (synced != null && synced.players.size == match.players.size) {
                                        val safeSynced = when (synced.phase) {
                                            TurnPhase.ROLLING, TurnPhase.ANIMATING_MOVE -> synced.copy(phase = TurnPhase.WAITING_FOR_ROLL, movableTokenIds = emptyList())
                                            else -> synced
                                        }
                                        syncSeq = remoteSeq
                                        match = safeSynced
                                        diceAnimValue = safeSynced.diceValue
                                        turnTimeLeft = baseTurnSecs
                                        pendingRemoteRolls.clear()
                                        pendingRemoteMoves.clear()
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()

        // Live Animated Board Theme Ambient Backdrop (isolates its own infinite animation from root recomposition!)
        AnimatedThemeBackdrop(themeId = boardTheme.id)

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
            // Top Match Header Strip (Mode Badge + Voice Toggle — duplicate Rush pill removed!)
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
                        .weight(1f, fill = false)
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
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(6.dp))

                // Cross-Network 4G/5G OR LAN Voice Mic & Speaker Pill (never both simultaneously!)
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
                                if (isMutedUser) {
                                    floatingReaction = "Muted" to "🔇"
                                    return@clickable
                                }
                                if (micActive) {
                                    lanManager.setMicEnabled(false)
                                    cloudVoice.setMicLive(false, profile.name)
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        if (!config.isRemoteMultiplayer && netState.isConnected) {
                                            lanManager.setMicEnabled(true)
                                        } else {
                                            cloudVoice.setMicLive(true, profile.name)
                                        }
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
                            if (voiceState.speakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Speaker",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Top Player HUD Row (Arms 1 & 2 for 4P, or top arms for 5P/6P)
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
                        turnTimeFraction = if (match.currentTurnSeat == p.seatIndex) turnTimeLeft / baseTurnSecs.toFloat() else 0f,
                        onRollClick = { triggerRoll(null, false) },
                        modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                    )
                }
            }

            // Frosted Glass Status Banner Pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xD9051232), Color(0xEB0E2761), Color(0xD9051232))))
                    .border(1.4.dp, LudoPalette.GoldBorder.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 5.dp)
            ) {
                Text(match.bannerText, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            // SCULPTED ROYAL WALNUT & BRUSHED GOLD 3D BOARD FRAME!
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .shadow(16.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(LudoPalette.BoardFrameOuter, LudoPalette.BoardFrameMid, LudoPalette.BoardFrameOuter)
                        )
                    )
                    .border(
                        2.5.dp,
                        Brush.verticalGradient(listOf(LudoPalette.GoldGlow, LudoPalette.GoldBorder, LudoPalette.GoldDeep)),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.5.dp, LudoPalette.GoldGlow.copy(alpha = 0.85f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (match.arms == 4) {
                        Classic15x15BoardCanvas(
                            match = match,
                            boardTheme = boardTheme,
                            tokenShapeKey = tokenSkin.shapeKey,
                            onTokenTap = { tokenId -> triggerMove(tokenId, false) }
                        )
                    } else {
                        RadialPolygonBoardCanvas(
                            match = match,
                            boardTheme = boardTheme,
                            tokenShapeKey = tokenSkin.shapeKey,
                            onTokenTap = { tokenId -> triggerMove(tokenId, false) }
                        )
                    }

                    // Exact Ludo King "GAME START" Banner Overlay!
                    if (showGameStartBanner) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .shadow(12.dp, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF040D24), Color(0xFF163D8F), Color(0xFF040D24))))
                                .border(2.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedArcadeText("GAME START", fontSize = 26.sp, color = LudoPalette.GoldGlow)
                        }
                    }

                    // Capture Burst Overlay
                    if (captureFlashText != null) {
                        Box(
                            modifier = Modifier
                                .shadow(10.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B))))
                                .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            OutlinedArcadeText(captureFlashText!!, fontSize = 22.sp, color = LudoPalette.GoldGlow)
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
            }

            // Popular Mode Power-Up Bar (Works for ANY locally controlled seat & syncs online!)
            val activeTurnSeat = match.currentTurnSeat
            if (config.variant == LudoRuleVariant.POPULAR && isLocalControlFor(activeTurnSeat)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                ) {
                    val canReroll = match.phase == TurnPhase.WAITING_FOR_MOVE && !match.rerollUsedThisTurn && !moveInFlight && !rollInFlight
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canReroll) Color(0xFF7E22CE) else Color(0xFF1E293B))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable(enabled = canReroll) {
                                if (onSpendDiamonds(5)) {
                                    sound.playPowerUp()
                                    if (config.isRemoteMultiplayer && config.roomCode != null) {
                                        cloudManager.sendRoomAction(config.roomCode, "REROLL", "$activeTurnSeat")
                                    }
                                    match = match.copy(
                                        phase = TurnPhase.WAITING_FOR_ROLL,
                                        rerollUsedThisTurn = true,
                                        consecutiveSixes = 0
                                    )
                                    triggerRoll(null, false)
                                }
                            }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(AppStrings.tr(profile.language, "reroll_dice"), color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                    val shielded = activeTurnSeat in match.shieldedSeats
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (shielded) Color(0xFF15803D) else Color(0xFF0284C7))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable(enabled = !shielded) {
                                if (onSpendDiamonds(5)) {
                                    if (config.isRemoteMultiplayer && config.roomCode != null) {
                                        cloudManager.sendRoomAction(config.roomCode, "SHIELD", "$activeTurnSeat")
                                    }
                                    match = match.copy(
                                        shieldedSeats = match.shieldedSeats + activeTurnSeat,
                                        bannerText = "🛡️ Shield Active for 1 Round!"
                                    )
                                    sound.playPowerUp()
                                }
                            }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (shielded) "🛡️ SHIELD ACTIVE" else AppStrings.tr(profile.language, "shield_btn"), color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }

            // Bottom Player HUD Row (Arms 0 & 3 for 4P, or bottom arms for 5P/6P)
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
                        turnTimeFraction = if (match.currentTurnSeat == p.seatIndex) turnTimeLeft / baseTurnSecs.toFloat() else 0f,
                        onRollClick = { triggerRoll(null, false) },
                        modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                    )
                }
            }

            // Bottom Utility Bar (Bottom-Left Menu Button + Emoji & Quick Chat Triggers)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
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
                                if (isMutedUser) return@clickable
                                sound.playEmojiPop()
                                floatingReaction = profile.name to em
                                config.roomCode?.let { cloudManager.sendRoomAction(it, "EMOJI", em) }
                            }
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "Quick Chat",
                        tint = LudoPalette.GoldText,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { if (!isMutedUser) showEmojiDrawer = !showEmojiDrawer }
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
                                            sound.playEmojiPop()
                                            floatingReaction = profile.name to qc.text
                                            config.roomCode?.let { cloudManager.sendRoomAction(it, "EMOJI", qc.text) }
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
                                directorPinError = ""
                                adminPinUnlockedInMatch = dbApi.hasAdminToken()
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
                    if (!config.isCashMatch && !config.isRemoteMultiplayer && config.matchType != MatchType.TOURNAMENT) {
                        Spacer(Modifier.height(10.dp))
                        RoyalGreenPillButton(
                            text = "🔄 Restart Match",
                            onClick = {
                                showInGameMenu = false
                                onRematch()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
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
                                if (match.phase == TurnPhase.MATCH_OVER) {
                                    onClearRecovery(liveRoomKey)
                                    lanManager.stopAll()
                                    onExitToHome()
                                } else {
                                    sound.playButtonClick()
                                    showExitConfirm = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedArcadeText("🚪 Quit to Home", fontSize = 15.sp)
                    }
                }
            }
        }

        // Exit Match Confirmation Modal (protects both Back button & Quit to Home)
        if (showExitConfirm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                contentAlignment = Alignment.Center
            ) {
                RoyalModalPanel(
                    title = "⚠️ EXIT MATCH?",
                    ribbonRed = true,
                    onClose = { showExitConfirm = false },
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = when {
                            config.isCashMatch -> "Aap ₹${config.cashEntryInr.toInt()} Real Cash match khel rahe hain! Agar abhi bahar nikle toh entry fee forfeit ho jayegi."
                            config.isRemoteMultiplayer -> "Aap Live Online match mein hain. Kya aap sach mein match chhod kar Home jaana chahte hain?"
                            else -> "Match abhi chal raha hai! Kya aap sach mein game se bahar nikalna chahte hain?"
                        },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RoyalGreenPillButton(
                            text = "▶ STAY",
                            onClick = {
                                sound.playButtonClick()
                                showExitConfirm = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C))))
                                .border(2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(23.dp))
                                .clickable {
                                    sound.playButtonClick()
                                    showExitConfirm = false
                                    onClearRecovery(liveRoomKey)
                                    lanManager.stopAll()
                                    onExitToHome()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedArcadeText("🚪 YES, EXIT", fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        // In-Game Super Admin Live Match Director Overlay (Server-Verified PIN — Zero Hardcoded PIN!)
        if (showAdminDirector) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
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
                            onValueChange = { directorPinDraft = it.filter(Char::isDigit).take(8); directorPinError = "" },
                            label = { Text("Enter Server Admin PIN (4-8 digits)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (directorPinError.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(directorPinError, color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                        RoyalGreenPillButton(if (directorPinBusy) "⏳ VERIFYING..." else "🔓 UNLOCK LIVE CONTROL", {
                            if (directorPinBusy || directorPinDraft.length < 4) {
                                if (directorPinDraft.length < 4) directorPinError = "Enter at least 4 digits"
                                return@RoyalGreenPillButton
                            }
                            directorPinBusy = true
                            dbApi.verifyAdminPinInMongo(directorPinDraft) { ok, _, err ->
                                directorPinBusy = false
                                if (ok) {
                                    adminPinUnlockedInMatch = true
                                    directorPinDraft = ""
                                    directorPinError = ""
                                } else {
                                    directorPinError = err.ifBlank { "Invalid Admin PIN" }
                                }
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
                                    is AdminMatchCommand.SetPlayerDice -> dbApi.setAdminDiceInMongo(cmd.seatIndex, cmd.value, cmd.repeatLock, liveRoomKey)
                                    is AdminMatchCommand.ClearAllDice -> dbApi.clearAllAdminDiceInMongo(liveRoomKey)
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
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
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
                    if (config.isCashMatch && config.cashEntryInr > 0 && config.matchType != MatchType.TOURNAMENT && !config.isRemoteMultiplayer) {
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
                        if (config.matchType != MatchType.TOURNAMENT) {
                            RoyalGreenPillButton("🔄 REMATCH", onRematch, modifier = Modifier.weight(1f))
                        }
                        RoyalBluePillButton(
                            text = if (config.matchType == MatchType.TOURNAMENT) "🏆 BRACKET" else "🏠 HOME",
                            onClick = {
                                lanManager.stopAll()
                                onExitToHome()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private suspend fun performTokenMove(
    initial: MatchState,
    getLatest: () -> MatchState,
    tokenId: Int,
    sound: SoundEngine,
    onStep: (MatchState) -> Unit,
    onDone: (MatchState, MoveEffect) -> Unit
) {
    val seat = initial.controllingSeatForMove
    val player = initial.players.getOrNull(seat) ?: return
    val token = player.tokens.firstOrNull { it.id == tokenId } ?: return
    val steps = if (token.progress == -1) 1 else initial.diceValue

    onStep(getLatest().copy(phase = TurnPhase.ANIMATING_MOVE))
    if (token.progress == -1) {
        sound.playTokenExit()
        delay(170)
    } else {
        for (s in 1 until steps) {
            val latest = getLatest()
            if (latest.phase == TurnPhase.MATCH_OVER) return
            val midProg = (token.progress + s).coerceAtMost(initial.finishProgress)
            onStep(
                latest.copy(
                    players = latest.players.map { p ->
                        if (p.seatIndex == seat) {
                            p.copy(tokens = p.tokens.map { t -> if (t.id == tokenId) t.copy(progress = midProg) else t })
                        } else p
                    }
                )
            )
            sound.playTokenStep()
            delay(115)
        }
    }

    val latestBeforeDone = getLatest()
    if (latestBeforeDone.phase == TurnPhase.MATCH_OVER) return
    // Re-sync starting progress onto latest state (preserving rushSecondsLeft & shields!) before authoritative applyTokenMove
    val baseForApply = initial.copy(
        rushSecondsLeft = latestBeforeDone.rushSecondsLeft,
        shieldedSeats = latestBeforeDone.shieldedSeats
    )
    val (finalState, effect) = LudoEngine.applyTokenMove(baseForApply, tokenId)
    val movedTok = finalState.players.getOrNull(seat)?.tokens?.firstOrNull { it.id == tokenId }
    val landedSafe = movedTok != null &&
        movedTok.progress in 0..finalState.maxOuterProgress &&
        finalState.globalTrackIndex(player.armIndex, movedTok.progress)?.let { finalState.isSafeGlobalCell(it) } == true
    when {
        effect.capturedColor != null -> sound.playCapture()
        effect.reachedHome -> sound.playHomeReach()
        landedSafe && !effect.exitedYard -> sound.playSafeStar()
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
    val clampedTimer = turnTimeFraction.coerceIn(0f, 1f)
    val timerColor = when {
        clampedTimer < 0.30f -> Color(0xFFEF4444)
        clampedTimer < 0.55f -> Color(0xFFF59E0B)
        else -> LudoPalette.GoldGlow
    }
    Row(
        modifier = modifier
            .shadow(if (isActive) 10.dp else 3.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isActive) Brush.horizontalGradient(listOf(player.color.primary, player.color.dark))
                else Brush.horizontalGradient(listOf(Color(0xE60B2054), Color(0xE6051130)))
            )
            .border(
                width = if (isActive) 2.2.dp else 1.3.dp,
                brush = if (isActive) Brush.horizontalGradient(listOf(LudoPalette.GoldGlow, Color.White, LudoPalette.GoldGlow))
                else Brush.horizontalGradient(listOf(player.color.primary.copy(alpha = 0.65f), player.color.primary.copy(alpha = 0.25f))),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(enabled = canRoll, onClick = onRollClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(avatar.bgHex))
                    .border(1.8.dp, if (isActive) LudoPalette.GoldGlow else LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(avatar.emoji, fontSize = 18.sp)
            }
            Spacer(Modifier.width(7.dp))
            Column {
                Text(
                    text = player.name,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isActive) {
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.50f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(clampedTimer)
                                .background(timerColor)
                        )
                    }
                    if (canRoll) {
                        Spacer(Modifier.height(1.dp))
                        Text("TAP DICE!", color = LudoPalette.GoldGlow, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                } else if (player.teamId >= 0) {
                    Text(if (player.teamId == 0) "TEAM A" else "TEAM B", color = Color(0xFFBFDBFE), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Raised 3D Interactive Dice Dock
        Box(
            modifier = Modifier
                .size(50.dp)
                .shadow(if (canRoll) 8.dp else 2.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (isActive) Brush.verticalGradient(listOf(Color(0xFF0E2A69), Color(0xFF040F2D)))
                    else Brush.verticalGradient(listOf(Color(0x880A1D4D), Color(0x8805102E)))
                )
                .border(
                    width = if (canRoll) 2.2.dp else 1.2.dp,
                    color = if (canRoll) LudoPalette.GoldGlow else Color.White.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(enabled = canRoll, onClick = onRollClick),
            contentAlignment = Alignment.Center
        ) {
            DiceFaceCanvas(
                value = diceValue,
                skin = diceSkin,
                sizeDp = 39.dp,
                rotationDeg = diceRotation
            )
        }
    }
}

/**
 * Pixel-faithful 15x15 Classic Ludo Board rendered natively at 60fps on Jetpack Compose Canvas!
 * Isolates pulse animation inside Canvas draw phase & uses plain ArrayList (no SnapshotState mutation in onDraw!).
 */
@Composable
private fun Classic15x15BoardCanvas(
    match: MatchState,
    boardTheme: BoardThemeItem,
    tokenShapeKey: String,
    onTokenTap: (Int) -> Unit
) {
    val clickableTargets = remember { ArrayList<Pair<Int, Offset>>() }
    val pulseInf = rememberInfiniteTransition(label = "classicTokPulse")
    val highlightPulseState = pulseInf.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "pulse"
    )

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
        val highlightPulse = highlightPulseState.value
        val cell = size.width / 15f
        val lineStroke = 1.dp.toPx()
        val gridCol = Color(0xFF1F2937)
        val cellBg = Color(boardTheme.cellLight)

        drawRect(color = Color(boardTheme.boardBg))

        // 1. Draw all 15x15 white track cells
        for (r in 0 until 15) {
            for (c in 0 until 15) {
                drawRect(color = cellBg, topLeft = Offset(c * cell, r * cell), size = Size(cell, cell))
                drawRect(color = gridCol.copy(alpha = 0.6f), topLeft = Offset(c * cell, r * cell), size = Size(cell, cell), style = Stroke(width = lineStroke))
            }
        }

        // 2. Colored Home Stretches & Start Squares
        val armColors = listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
        armColors.forEachIndexed { armIdx, lCol ->
            val startCoord = LudoEngine.classicOuterCoords[armIdx * 13]
            drawRect(lCol.primary, Offset(startCoord.first * cell, startCoord.second * cell), Size(cell, cell))
            drawRect(gridCol, Offset(startCoord.first * cell, startCoord.second * cell), Size(cell, cell), style = Stroke(lineStroke))

            LudoEngine.classicHomeStretchCoords[armIdx]?.forEach { (cx, cy) ->
                drawRect(lCol.primary, Offset(cx * cell, cy * cell), Size(cell, cell))
                drawRect(gridCol, Offset(cx * cell, cy * cell), Size(cell, cell), style = Stroke(lineStroke))
            }
        }

        // 3. Draw 4 Sculpted Star Safe Squares (indices 8, 21, 34, 47) + Start Cell Stars
        listOf(0, 13, 26, 39).forEach { idx ->
            val (cx, cy) = LudoEngine.classicOuterCoords[idx]
            val center = Offset((cx + 0.5f) * cell, (cy + 0.5f) * cell)
            drawStarPath(center, cell * 0.34f, Color.White.copy(alpha = 0.85f), strokeOnly = false)
        }
        listOf(8, 21, 34, 47).forEach { idx ->
            val (cx, cy) = LudoEngine.classicOuterCoords[idx]
            val center = Offset((cx + 0.5f) * cell, (cy + 0.5f) * cell)
            drawCircle(Color(0x28F59E0B), radius = cell * 0.42f, center = center)
            drawStarPath(center, cell * 0.36f, Color(0xFFB45309), strokeOnly = false)
            drawStarPath(center, cell * 0.36f, Color(0xFF451A03), strokeOnly = true)
        }

        // 4. Draw 4 Corner 6x6 Luxury Home Yards
        drawClassicYard(0, 0, cell, LudoColor.RED)
        drawClassicYard(9, 0, cell, LudoColor.GREEN)
        drawClassicYard(0, 9, cell, LudoColor.BLUE)
        drawClassicYard(9, 9, cell, LudoColor.YELLOW)

        // 5. Center 3x3 Royal Finish Triangles + Central Gold Medallion
        val cLeft = 6f * cell
        val cRight = 9f * cell
        val cTop = 6f * cell
        val cBottom = 9f * cell
        val cMid = Offset(7.5f * cell, 7.5f * cell)

        drawTriangle(Offset(cLeft, cTop), Offset(cRight, cTop), cMid, LudoColor.GREEN.primary)
        drawTriangle(Offset(cLeft, cTop), Offset(cLeft, cBottom), cMid, LudoColor.RED.primary)
        drawTriangle(Offset(cLeft, cBottom), Offset(cRight, cBottom), cMid, LudoColor.BLUE.primary)
        drawTriangle(Offset(cRight, cTop), Offset(cRight, cBottom), cMid, LudoColor.YELLOW.primary)
        drawRect(Color(0xFFB45309), Offset(cLeft, cTop), Size(3 * cell, 3 * cell), style = Stroke(width = 2.dp.toPx()))
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFFACC15), Color(0xFFB45309)), center = cMid, radius = cell * 0.58f),
            radius = cell * 0.54f,
            center = cMid
        )
        drawCircle(Color(0xFF451A03), radius = cell * 0.54f, center = cMid, style = Stroke(width = 1.4.dp.toPx()))
        drawStarPath(cMid, cell * 0.34f, Color(0xFF451A03))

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
    drawRect(
        brush = Brush.linearGradient(
            listOf(color.light.copy(alpha = 0.92f), color.primary, color.dark),
            start = Offset(x, y),
            end = Offset(x + yardSize, y + yardSize)
        ),
        topLeft = Offset(x, y),
        size = Size(yardSize, yardSize)
    )
    drawRect(Color(0xFF0F172A), Offset(x, y), Size(yardSize, yardSize), style = Stroke(1.5.dp.toPx()))
    val pad = cell * 0.85f
    val innerSize = yardSize - pad * 2
    val cr = CornerRadius(cell * 0.55f, cell * 0.55f)
    // Soft inner shadow behind ivory bay
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = Offset(x + pad + 2f, y + pad + 3f),
        size = Size(innerSize, innerSize),
        cornerRadius = cr
    )
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFF8FAFC))),
        topLeft = Offset(x + pad, y + pad),
        size = Size(innerSize, innerSize),
        cornerRadius = cr
    )
    drawRoundRect(
        color = Color(0xFFD97706).copy(alpha = 0.65f),
        topLeft = Offset(x + pad, y + pad),
        size = Size(innerSize, innerSize),
        cornerRadius = cr,
        style = Stroke(1.4.dp.toPx())
    )
    val slots = listOf(2f to 2f, 4f to 2f, 2f to 4f, 4f to 4f)
    slots.forEach { (sx, sy) ->
        val c = Offset(x + sx * cell, y + sy * cell)
        drawCircle(color.primary.copy(alpha = 0.20f), radius = cell * 0.62f, center = c)
        drawCircle(
            brush = Brush.radialGradient(listOf(color.light, color.primary, color.dark), center = Offset(c.x - cell * 0.14f, c.y - cell * 0.14f), radius = cell * 0.65f),
            radius = cell * 0.50f,
            center = c
        )
        drawCircle(Color.White.copy(alpha = 0.85f), radius = cell * 0.50f, center = c, style = Stroke(1.3.dp.toPx()))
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
 * Rich HD Illustrated Animated Theme Backdrop — isolates its infinite transition to Canvas draw only!
 */
@Composable
private fun AnimatedThemeBackdrop(themeId: String) {
    if (themeId == "classic") return
    val inf = rememberInfiniteTransition(label = "themeBgInf")
    val phaseState = inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
        label = "themePhase"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val phase = phaseState.value
        if (themeId == "egypt") {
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
 * Fixed 5-Player Pentagon & 6-Player Hexagon Star-Arm Geometric Board Renderer:
 * - Continuous clockwise outer track: local 0..5 go OUTWARD along left lane -> local 6 tip -> local 7..12 go INWARD along right lane -> next arm local 0!
 * - Smooth inward home stretch + stacked token fan-out!
 */
@Composable
private fun RadialPolygonBoardCanvas(
    match: MatchState,
    boardTheme: BoardThemeItem,
    tokenShapeKey: String,
    onTokenTap: (Int) -> Unit
) {
    val clickableTargets = remember { ArrayList<Pair<Int, Offset>>() }
    val pulseInf = rememberInfiniteTransition(label = "polyTokPulse")
    val highlightPulseState = pulseInf.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "pulse"
    )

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
        val highlightPulse = highlightPulseState.value
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension * 0.47f
        val n = match.arms
        val totalOuter = match.outerTrackLen

        drawRect(Color(boardTheme.boardBg))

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

        // Continuous clockwise flow: 0..5 outward on left lane, 6 at tip, 7..12 inward on right lane
        fun outerCellPos(globalIdx: Int): Offset {
            val arm = (globalIdx / match.cellsPerArm) % n
            val local = globalIdx % match.cellsPerArm
            return when {
                local <= 5 -> armCellCenter(arm, -1f, local)
                local == 6 -> armCellCenter(arm, 0f, 6)
                else -> armCellCenter(arm, 1f, 12 - local)
            }
        }

        fun homeCellPos(armIdx: Int, stepIdx: Int): Offset {
            return armCellCenter(armIdx, 0f, 5 - stepIdx)
        }

        fun yardCenter(armIdx: Int): Offset {
            val theta = -PI / 2.0 + 2.0 * PI * (armIdx + 0.5) / n
            val r = maxR * 0.72f
            return Offset(cx + (r * cos(theta)).toFloat(), cy + (r * sin(theta)).toFloat())
        }

        val tileSize = maxR * 0.085f
        for (arm in 0 until n) {
            val lCol = LudoColor.entries[arm % LudoColor.entries.size]
            val yc = yardCenter(arm)
            val yardR = maxR * 0.165f
            drawCircle(lCol.primary, yardR, yc)
            drawCircle(Color.White, yardR * 0.76f, yc)
            drawCircle(Color(0xFF1E293B), yardR, yc, style = Stroke(1.8.dp.toPx()))
            for (t in 0..3) {
                val ox = if (t % 2 == 0) -yardR * 0.34f else yardR * 0.34f
                val oy = if (t < 2) -yardR * 0.34f else yardR * 0.34f
                drawCircle(lCol.primary, yardR * 0.2f, Offset(yc.x + ox, yc.y + oy))
            }
        }

        for (g in 0 until totalOuter) {
            val pos = outerCellPos(g)
            val arm = g / match.cellsPerArm
            val local = g % match.cellsPerArm
            val fill = if (local == 0) LudoColor.entries[arm % LudoColor.entries.size].primary else Color(boardTheme.cellLight)
            drawRect(fill, Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize))
            drawRect(Color(0xFF1E293B), Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize), style = Stroke(1.dp.toPx()))
            if (local == 8) {
                drawStarPath(pos, tileSize * 0.38f, Color(0xFF1E293B), strokeOnly = true)
            }
        }
        for (arm in 0 until n) {
            val lCol = LudoColor.entries[arm % LudoColor.entries.size]
            for (s in 0 until 5) {
                val pos = homeCellPos(arm, s)
                drawRect(lCol.primary, Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize))
                drawRect(Color(0xFF1E293B), Offset(pos.x - tileSize / 2f, pos.y - tileSize / 2f), Size(tileSize, tileSize), style = Stroke(1.dp.toPx()))
            }
        }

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
            drawPath(slice, LudoColor.entries[arm % LudoColor.entries.size].primary)
            drawPath(slice, Color(0xFF0F172A), style = Stroke(1.5.dp.toPx()))
        }

        // Render All 5P / 6P Tokens with stack fan-out!
        clickableTargets.clear()
        data class PolyRenderToken(val token: TokenState, val player: PlayerInMatch, val baseCenter: Offset)
        val allRender = mutableListOf<PolyRenderToken>()
        match.players.forEach { p ->
            p.tokens.forEach { t ->
                val basePos = when {
                    t.progress == -1 -> {
                        val yc = yardCenter(p.armIndex)
                        val yardR = maxR * 0.165f
                        val ox = if (t.id % 2 == 0) -yardR * 0.34f else yardR * 0.34f
                        val oy = if (t.id < 2) -yardR * 0.34f else yardR * 0.34f
                        Offset(yc.x + ox, yc.y + oy)
                    }
                    t.progress >= match.finishProgress -> {
                        val theta = -PI / 2.0 + 2.0 * PI * p.armIndex / n
                        Offset(cx + (hubR * 0.45f * cos(theta)).toFloat(), cy + (hubR * 0.45f * sin(theta)).toFloat())
                    }
                    t.progress > match.maxOuterProgress -> homeCellPos(p.armIndex, (t.progress - match.maxOuterProgress - 1).coerceIn(0, 4))
                    else -> outerCellPos(match.globalTrackIndex(p.armIndex, t.progress) ?: 0)
                }
                allRender.add(PolyRenderToken(t, p, basePos))
            }
        }
        val grouped = allRender.groupBy { "${(it.baseCenter.x / 4f).toInt()}_${(it.baseCenter.y / 4f).toInt()}" }
        grouped.values.forEach { stack ->
            val count = stack.size
            val scale = if (count > 1) 0.76f else 1f
            stack.forEachIndexed { idx, rt ->
                val shift = if (count > 1) {
                    val angle = 2.0 * PI * idx / count
                    Offset((cos(angle) * tileSize * 0.28f).toFloat(), (sin(angle) * tileSize * 0.28f).toFloat())
                } else Offset.Zero
                val pos = rt.baseCenter + shift
                val isMovable = match.phase == TurnPhase.WAITING_FOR_MOVE &&
                    rt.player.seatIndex == match.controllingSeatForMove &&
                    rt.token.id in match.movableTokenIds
                if (isMovable) clickableTargets.add(rt.token.id to pos)
                drawLudoTokenShape(
                    center = pos,
                    radius = tileSize * 0.52f * scale * (if (isMovable) highlightPulse else 1f),
                    color = rt.token.color,
                    shapeKey = tokenShapeKey,
                    highlighted = isMovable
                )
            }
        }
    }
}
