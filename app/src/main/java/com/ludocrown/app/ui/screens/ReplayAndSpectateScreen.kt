package com.ludocrown.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.engine.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

/**
 * 100% REAL Live Match Spectate Arena + REAL Side-Betting + Past Match Replay!
 * - ZERO fake/bot simulated spectate matches!
 * - Streams ONLY genuine live matches actively being played on connected phones via MQTT + MongoDB!
 * - Honest empty state if 0 live matches are currently running.
 */
@Composable
fun ReplayAndSpectateScreen(
    isLiveSpectate: Boolean,
    replayRecord: MatchRecord?,
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    cloudManager: CloudMultiplayerManager,
    dbApi: CloudDatabaseApi,
    sound: SoundEngine,
    onPlaceSideBet: (stakeInr: Double) -> CashSplitResult,
    onSettleSideBetWin: (payoutInr: Double, rakeInr: Double, stakeInr: Double, colorName: String, odds: Double) -> Unit,
    onSettleSideBetLoss: (stakeInr: Double, colorName: String) -> Unit,
    onOpenWallet: () -> Unit,
    onStartRealMatch: () -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val cloudState by cloudManager.state.collectAsState()
    var dbLiveRooms by remember { mutableStateOf<List<ActiveRoomInfo>>(emptyList()) }
    var selectedRoomKey by remember { mutableStateOf("") }
    var cheerBurst by remember { mutableStateOf<String?>(null) }

    // Poll MongoDB for real currently PLAYING & recently FINISHED rooms every 3s when in Live Spectate mode
    // (including FINISHED rooms kept for 60s on server so spectators catch MATCH_OVER and settle side-bets!)
    LaunchedEffect(isLiveSpectate) {
        if (!isLiveSpectate) return@LaunchedEffect
        cloudManager.ensureConnected()
        while (true) {
            dbApi.fetchActiveRooms(status = null) { rooms, _ ->
                dbLiveRooms = rooms.filter {
                    (it.status == "PLAYING" || it.status == "FINISHED") && it.liveSnapshot != null
                }
            }
            delay(3000)
        }
    }

    // Live Side-Betting State (preserved across room switches so unsettled tickets are never dropped!)
    var selectedBetColor by remember { mutableStateOf(LudoColor.BLUE) }
    var selectedBetStake by remember { mutableIntStateOf(50) }
    val activeTickets = remember { mutableStateListOf<SideBetTicket>() }

    // Merge real live snapshots from MQTT (instant) + MongoDB (persisted)
    val realLiveMatches: Map<String, LiveMatchSnapshot> = remember(cloudState.liveSpectateMatches, dbLiveRooms, activeTickets.size) {
        val merged = LinkedHashMap<String, LiveMatchSnapshot>()
        val ticketRooms = activeTickets.filter { !it.settled }.map { it.roomCode }.toSet()
        dbLiveRooms.forEach { r ->
            r.liveSnapshot?.let { snap ->
                if (snap.active || snap.phase == "MATCH_OVER" || r.roomCode in ticketRooms) {
                    merged[r.roomCode] = snap
                }
            }
        }
        cloudState.liveSpectateMatches.forEach { (k, snap) ->
            if (snap.active || snap.phase == "MATCH_OVER" || k in ticketRooms) {
                merged[k] = snap
            }
        }
        merged
    }

    val activeSnap: LiveMatchSnapshot? = remember(realLiveMatches, selectedRoomKey) {
        realLiveMatches[selectedRoomKey]
            ?: realLiveMatches.values.firstOrNull { it.active && it.phase != "MATCH_OVER" }
            ?: realLiveMatches.values.firstOrNull()
    }

    // Auto-sync selectedBetColor so it always matches a player present in the currently viewed match!
    LaunchedEffect(activeSnap?.roomCode, activeSnap?.players) {
        val players = activeSnap?.players ?: return@LaunchedEffect
        if (players.isNotEmpty() && players.none { it.colorName == selectedBetColor.name }) {
            val firstCol = LudoColor.entries.firstOrNull { it.name == players.first().colorName }
            if (firstCol != null) selectedBetColor = firstCol
        }
    }

    // Dynamic Real-Time Odds computed from REAL players' live token progress
    val colorOdds: Map<LudoColor, Double> = remember(activeSnap) {
        val players = activeSnap?.players ?: emptyList()
        if (players.isEmpty()) return@remember emptyMap()
        val rawScores = players.associate { p ->
            val col = LudoColor.entries.firstOrNull { it.name == p.colorName } ?: LudoColor.BLUE
            val progressSum = p.tokenProgress.sumOf { if (it < 0) 0 else it + 10 }
            col to (progressSum + 45.0)
        }
        val total = rawScores.values.sum().coerceAtLeast(1.0)
        val houseMargin = 1.0 - (adminConfig.platformRakePercent.coerceIn(0, 25) / 100.0)
        rawScores.mapValues { (_, sc) ->
            val prob = (sc / total).coerceIn(0.12, 0.72)
            val odd = ((1.0 / prob) * houseMargin).coerceIn(1.30, 6.00)
            round(odd * 100.0) / 100.0
        }
    }

    // Auto-settle real side-bet tickets for ANY tracked match that reaches MATCH_OVER!
    LaunchedEffect(realLiveMatches) {
        if (activeTickets.none { !it.settled }) return@LaunchedEffect
        realLiveMatches.forEach { (rc, snap) ->
            if (snap.phase == "MATCH_OVER") {
                val unsettledForRoom = activeTickets.withIndex().filter { !it.value.settled && it.value.roomCode == rc }
                if (unsettledForRoom.isNotEmpty()) {
                    val winColName = snap.players.firstOrNull { it.finishedRank == 1 }?.colorName
                    var totalWon = 0.0
                    unsettledForRoom.forEach { (idx, tk) ->
                        val won = winColName != null && tk.color.name.equals(winColName, ignoreCase = true)
                        activeTickets[idx] = tk.copy(settled = true, won = won)
                        if (won) {
                            val rake = round(tk.potentialPayout * (adminConfig.platformRakePercent / 100.0) * 100.0) / 100.0
                            totalWon += tk.potentialPayout
                            onSettleSideBetWin(tk.potentialPayout, rake, tk.stakeInr, tk.color.displayName, tk.odds)
                        } else {
                            onSettleSideBetLoss(tk.stakeInr, tk.color.displayName)
                        }
                    }
                    if (totalWon > 0) {
                        sound.playVictory()
                        cheerBurst = "💰 WON ${RmgWalletMath.formatInr(totalWon)}!"
                        onShowToast("🎉 LIVE SIDE-BET WON! +${RmgWalletMath.formatInr(totalWon)} credited to Winnings!")
                    } else {
                        sound.playCapture()
                        onShowToast("Winner was ${winColName ?: "opponent"} — Better luck on the next live match!")
                    }
                }
            }
        }
    }

    LaunchedEffect(cheerBurst) {
        if (cheerBurst != null) {
            delay(1800)
            cheerBurst = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GoldBackButton(onClick = onBack)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedArcadeText(
                        if (isLiveSpectate) "📺 REAL LIVE SPECTATE" else "⏪ MATCH RECORD",
                        fontSize = 15.sp,
                        color = LudoPalette.GoldText
                    )
                    Text(
                        if (isLiveSpectate) "🔴 ${realLiveMatches.size} REAL LIVE MATCHES • Cash ${RmgWalletMath.formatInr(profile.totalCashInr)}"
                        else (replayRecord?.modeLabel ?: "Past Match Summary"),
                        color = if (realLiveMatches.isNotEmpty()) Color(0xFF4ADE80) else Color(0xFF93C5FD),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF15803D))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            dbApi.fetchActiveRooms(status = null) { rooms, _ ->
                                dbLiveRooms = rooms.filter {
                                    (it.status == "PLAYING" || it.status == "FINISHED") && it.liveSnapshot != null
                                }
                                onShowToast("🔄 Synced ${dbLiveRooms.size} real matches")
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("🔄 Sync", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
            }

            if (!isLiveSpectate) {
                // 100% REAL Recorded Turn-by-Turn Replay + Provably Fair Audit Proof!
                var replayIdx by remember(replayRecord) { mutableIntStateOf(0) }
                var autoPlay by remember(replayRecord) { mutableStateOf(false) }
                val moves = replayRecord?.recordedMoves.orEmpty()

                LaunchedEffect(autoPlay, replayIdx, moves.size) {
                    if (autoPlay && moves.isNotEmpty()) {
                        if (replayIdx < moves.lastIndex) {
                            delay(900)
                            replayIdx++
                        } else {
                            autoPlay = false
                        }
                    }
                }

                RoyalModalPanel(title = "🎥 REAL RECORDED MATCH REPLAY", ribbonRed = false) {
                    if (replayRecord == null) {
                        Text("No match selected.", color = Color.White, fontSize = 13.sp)
                    } else {
                        Text(replayRecord.modeLabel, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("Opponent: ${replayRecord.opponentName} • ${if (replayRecord.won) "🏆 VICTORY (#${replayRecord.rank})" else "Rank #${replayRecord.rank}"}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        if (replayRecord.fairnessSeedHash.isNotBlank()) {
                            Text("🧾 Provably Fair Hash: ${replayRecord.fairnessSeedHash}", color = Color(0xFF4ADE80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                        if (moves.isEmpty()) {
                            Text("No move log recorded for this older match — play any new match to record full turn-by-turn audit replay!", color = Color(0xFFBFDBFE), fontSize = 11.sp, textAlign = TextAlign.Center)
                        } else {
                            val curStep = moves[replayIdx.coerceIn(0, moves.lastIndex)]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF071333))
                                    .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Move #${curStep.step} / ${moves.size}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    Text("${curStep.playerName} (${curStep.colorName}) rolled 🎲 ${curStep.dice}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                                    Text(
                                        "Goti #${curStep.tokenId + 1}: Step ${curStep.fromProg} → ${curStep.toProg}" +
                                            (if (curStep.captured) " 💥 CAPTURE!" else "") +
                                            (if (curStep.reachedHome) " 🏠 HOME!" else "") +
                                            " • Score: ${curStep.scoreAfter}",
                                        color = Color(0xFFA7F3D0),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                RoyalBluePillButton("⏮ Prev", { autoPlay = false; if (replayIdx > 0) replayIdx-- }, modifier = Modifier.weight(1f))
                                RoyalGreenPillButton(if (autoPlay) "⏸ Pause" else "▶ Play", {
                                    if (replayIdx >= moves.lastIndex) replayIdx = 0
                                    autoPlay = !autoPlay
                                }, modifier = Modifier.weight(1f))
                                RoyalBluePillButton("Next ⏭", { autoPlay = false; if (replayIdx < moves.lastIndex) replayIdx++ }, modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("📜 MOVE AUDIT LOG (${moves.size} REAL TURNS):", color = Color(0xFF93C5FD), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            moves.take(25).forEachIndexed { idx, mv ->
                                Text(
                                    "#${mv.step} ${mv.playerName}: 🎲${mv.dice} G${mv.tokenId + 1} (${mv.fromProg}→${mv.toProg})${if (mv.captured) " 💥" else ""}",
                                    color = if (idx == replayIdx) LudoPalette.GoldText else Color(0xFFCBD5E1),
                                    fontSize = 10.sp,
                                    fontWeight = if (idx == replayIdx) FontWeight.Black else FontWeight.Normal,
                                    modifier = Modifier.clickable { autoPlay = false; replayIdx = idx }
                                )
                            }
                        }
                    }
                }
                return@Column
            }

            if (activeSnap == null) {
                // HONEST EMPTY STATE — ZERO FAKE BOT MATCHES!
                Spacer(Modifier.height(24.dp))
                RoyalModalPanel(title = "📡 0 LIVE MATCHES RIGHT NOW", ribbonRed = true) {
                    Text("📺🎲", fontSize = 46.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "100% Real Spectate — Zero Fake Bot Matches!",
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Abhi kisi bhi device par koi real match live nahi chal raha hai. Jaise hi koi player Online, Friends, ya Cash Ludo match start karega, uska real-time 15×15 live board aur live side-betting odds yahan automatically aa jayenge!",
                        color = Color(0xFFBFDBFE),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    RoyalGreenPillButton("🎲 START A REAL MATCH", onStartRealMatch, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    RoyalBluePillButton("🔄 REFRESH LIVE FEED", {
                        dbApi.fetchActiveRooms(status = null) { rooms, _ ->
                            dbLiveRooms = rooms.filter {
                                (it.status == "PLAYING" || it.status == "FINISHED") && it.liveSnapshot != null
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth())
                }
                return@Column
            }

            // Live Match Selector Chips (if multiple real matches are running simultaneously)
            if (realLiveMatches.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    realLiveMatches.entries.forEach { (key, snap) ->
                        val sel = key == activeSnap.roomCode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF0B1C45))
                                .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                .clickable { selectedRoomKey = key }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "${if (snap.isCashMatch) "💵 ₹${snap.cashEntryInr.toInt()} " else "🎲 "}${key}",
                                color = if (sel) Color(0xFF111827) else Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Live Turn Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF06163B))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "🔴 LIVE ${activeSnap.roomCode} • ${activeSnap.bannerText.ifBlank { "Dice: ${activeSnap.diceValue}" }}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            // Real-Time Mirrored 15x15 Live Board
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .border(3.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                RealSnapshotBoardCanvas(snap = activeSnap)

                if (cheerBurst != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0F172A).copy(alpha = 0.9f))
                            .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(20.dp))
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) { Text(cheerBurst!!, fontSize = 20.sp, color = LudoPalette.GoldText, fontWeight = FontWeight.Black) }
                }
            }

            // LIVE REAL-MONEY SIDE-BETTING PANEL (Only on REAL active matches!)
            if (adminConfig.rmgEnabled && activeSnap.players.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0B1C45))
                        .border(2.dp, Color(0xFF22C55E), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🔥 REAL MATCH LIVE ODDS", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        Text(
                            "Wallet: ${RmgWalletMath.formatInr(profile.totalCashInr)} +",
                            color = Color(0xFF4ADE80),
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable(onClick = onOpenWallet)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        activeSnap.players.forEach { p ->
                            val col = LudoColor.entries.firstOrNull { it.name == p.colorName } ?: LudoColor.BLUE
                            val sel = selectedBetColor == col
                            val odd = colorOdds[col] ?: 2.0
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) col.primary else col.dark.copy(alpha = 0.7f))
                                    .border(2.dp, if (sel) Color.White else LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .clickable { sound.playButtonClick(); selectedBetColor = col }
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(p.name.take(7), color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp, maxLines = 1)
                                Text("${odd}X", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(10, 25, 50, 100, 500).forEach { amt ->
                            val sel = selectedBetStake == amt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF071333))
                                    .clickable { selectedBetStake = amt }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("₹$amt", color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                    }

                    val activeOdds = colorOdds[selectedBetColor] ?: 2.0
                    val potWin = round(selectedBetStake * activeOdds * 100.0) / 100.0
                    RoyalGreenPillButton(
                        text = "🎯 BET ₹$selectedBetStake ON ${selectedBetColor.displayName.uppercase()} → WIN ${RmgWalletMath.formatInr(potWin)}",
                        enabled = activeSnap.phase != "MATCH_OVER",
                        onClick = {
                            val split = onPlaceSideBet(selectedBetStake.toDouble())
                            if (!split.ok) {
                                onShowToast(split.error)
                                onOpenWallet()
                            } else {
                                val pName = activeSnap.players.firstOrNull { it.colorName == selectedBetColor.name }?.name ?: selectedBetColor.displayName
                                activeTickets.add(
                                    SideBetTicket(
                                        id = "SB${System.currentTimeMillis()}",
                                        color = selectedBetColor,
                                        playerName = pName,
                                        stakeInr = selectedBetStake.toDouble(),
                                        odds = activeOdds,
                                        potentialPayout = potWin,
                                        roomCode = activeSnap.roomCode
                                    )
                                )
                                sound.playCoinReward()
                                cheerBurst = "🎯 BET ₹$selectedBetStake ON ${selectedBetColor.displayName}!"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    val visibleTickets = activeTickets.filter { it.roomCode == activeSnap.roomCode || !it.settled }
                    if (visibleTickets.isNotEmpty()) {
                        visibleTickets.forEach { tk ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF071333)).padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("🎫 ${tk.playerName} (${tk.odds}X) • ₹${tk.stakeInr.toInt()}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    when {
                                        !tk.settled -> "Win ${RmgWalletMath.formatInr(tk.potentialPayout)}"
                                        tk.won -> "✅ WON ${RmgWalletMath.formatInr(tk.potentialPayout)}"
                                        else -> "❌ LOST"
                                    },
                                    color = if (!tk.settled) LudoPalette.GoldText else if (tk.won) Color(0xFF4ADE80) else Color(0xFFF87171),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RealSnapshotBoardCanvas(snap: LiveMatchSnapshot) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val arms = snap.arms.coerceIn(4, 6)
        if (arms > 4) {
            // 5P / 6P Radial Polygon Live Board Renderer
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = size.minDimension * 0.45f
            val outerLen = arms * 13
            val fin = snap.finishProgress.coerceAtLeast(outerLen + 4)
            drawRect(Color(0xFF0B1C45))

            // Draw outer ring track cells
            for (g in 0 until outerLen) {
                val angle = (2.0 * PI * g / outerLen) - PI / 2.0
                val pt = Offset(cx + (radius * 0.80f * cos(angle)).toFloat(), cy + (radius * 0.80f * sin(angle)).toFloat())
                val isStart = g % 13 == 0
                val isStar = g % 13 == 8
                val col = if (isStart) LudoColor.entries[g / 13 % LudoColor.entries.size].primary else Color.White
                drawCircle(col, radius = size.minDimension * 0.025f, center = pt)
                if (isStar) drawStarPath(pt, size.minDimension * 0.018f, Color(0xFF334155), strokeOnly = true)
            }
            // Draw home stretches + home yards per arm
            for (arm in 0 until arms) {
                val aCol = LudoColor.entries[arm % LudoColor.entries.size]
                val armAngle = (2.0 * PI * (arm * 13) / outerLen) - PI / 2.0
                val yardPt = Offset(cx + (radius * 0.96f * cos(armAngle + 0.18)).toFloat(), cy + (radius * 0.96f * sin(armAngle + 0.18)).toFloat())
                drawCircle(aCol.primary, radius = size.minDimension * 0.065f, center = yardPt)
                for (s in 1..5) {
                    val frac = 0.72f - s * 0.105f
                    val hp = Offset(cx + (radius * frac * cos(armAngle)).toFloat(), cy + (radius * frac * sin(armAngle)).toFloat())
                    drawCircle(aCol.primary, radius = size.minDimension * 0.022f, center = hp)
                }
            }
            drawCircle(LudoPalette.GoldGlow, radius = size.minDimension * 0.10f, center = Offset(cx, cy))

            snap.players.forEach { p ->
                val col = LudoColor.entries.firstOrNull { it.name == p.colorName } ?: LudoColor.BLUE
                val armAngle = (2.0 * PI * (p.armIndex * 13) / outerLen) - PI / 2.0
                p.tokenProgress.forEachIndexed { tId, prog ->
                    val pos = when {
                        prog < 0 -> {
                            val dx = if (tId % 2 == 0) -0.025f else 0.025f
                            val dy = if (tId < 2) -0.025f else 0.025f
                            Offset(
                                cx + (radius * 0.96f * cos(armAngle + 0.18)).toFloat() + size.minDimension * dx,
                                cy + (radius * 0.96f * sin(armAngle + 0.18)).toFloat() + size.minDimension * dy
                            )
                        }
                        prog >= fin -> Offset(cx + (radius * 0.04f * cos(armAngle)).toFloat(), cy + (radius * 0.04f * sin(armAngle)).toFloat())
                        prog > outerLen - 2 -> {
                            val step = (prog - (outerLen - 2)).coerceIn(1, 5)
                            val frac = 0.72f - step * 0.105f
                            Offset(cx + (radius * frac * cos(armAngle)).toFloat(), cy + (radius * frac * sin(armAngle)).toFloat())
                        }
                        else -> {
                            val gIdx = (p.armIndex * 13 + prog) % outerLen
                            val angle = (2.0 * PI * gIdx / outerLen) - PI / 2.0
                            Offset(cx + (radius * 0.80f * cos(angle)).toFloat(), cy + (radius * 0.80f * sin(angle)).toFloat())
                        }
                    }
                    drawLudoTokenShape(pos, size.minDimension * 0.032f, col, "pin")
                }
            }
            return@Canvas
        }

        val cell = size.width / 15f
        val gridCol = Color(0xFF1F2937)
        drawRect(Color.White)
        for (r in 0 until 15) {
            for (c in 0 until 15) {
                drawRect(gridCol.copy(alpha = 0.5f), Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(1.dp.toPx()))
            }
        }
        val armColors = listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
        armColors.forEachIndexed { armIdx, lCol ->
            val st = LudoEngine.classicOuterCoords[armIdx * 13]
            drawRect(lCol.primary, Offset(st.first * cell, st.second * cell), Size(cell, cell))
            LudoEngine.classicHomeStretchCoords[armIdx]?.forEach { (cx, cy) ->
                drawRect(lCol.primary, Offset(cx * cell, cy * cell), Size(cell, cell))
            }
        }
        listOf(8, 21, 34, 47).forEach { idx ->
            val (cx, cy) = LudoEngine.classicOuterCoords[idx]
            drawStarPath(Offset((cx + 0.5f) * cell, (cy + 0.5f) * cell), cell * 0.36f, Color(0xFF334155), strokeOnly = true)
        }
        listOf(
            Triple(0, 0, LudoColor.RED),
            Triple(9, 0, LudoColor.GREEN),
            Triple(0, 9, LudoColor.BLUE),
            Triple(9, 9, LudoColor.YELLOW)
        ).forEach { (cs, rs, col) ->
            drawRect(col.primary, Offset(cs * cell, rs * cell), Size(6 * cell, 6 * cell))
            drawRect(Color.White, Offset((cs + 0.9f) * cell, (rs + 0.9f) * cell), Size(4.2f * cell, 4.2f * cell))
        }
        val cMid = Offset(7.5f * cell, 7.5f * cell)
        fun tri(p1: Offset, p2: Offset, col: Color) {
            val p = Path().apply { moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(cMid.x, cMid.y); close() }
            drawPath(p, col)
        }
        tri(Offset(6 * cell, 6 * cell), Offset(9 * cell, 6 * cell), LudoColor.GREEN.primary)
        tri(Offset(6 * cell, 6 * cell), Offset(6 * cell, 9 * cell), LudoColor.RED.primary)
        tri(Offset(6 * cell, 9 * cell), Offset(9 * cell, 9 * cell), LudoColor.BLUE.primary)
        tri(Offset(9 * cell, 6 * cell), Offset(9 * cell, 9 * cell), LudoColor.YELLOW.primary)

        val fin = snap.finishProgress.coerceAtLeast(56)
        snap.players.forEach { p ->
            val col = LudoColor.entries.firstOrNull { it.name == p.colorName } ?: LudoColor.BLUE
            p.tokenProgress.forEachIndexed { tId, prog ->
                val pos = when {
                    prog == -1 -> {
                        val s = LudoEngine.classicYardTokenSlots[p.armIndex]?.get(tId) ?: (2f to 11f)
                        Offset(s.first * cell, s.second * cell)
                    }
                    prog >= fin -> {
                        val f = LudoEngine.classicHomeFinishCoords[p.armIndex] ?: (7.5f to 7.5f)
                        Offset(f.first * cell, f.second * cell)
                    }
                    prog > 50 -> {
                        val h = LudoEngine.classicHomeStretchCoords[p.armIndex]?.get((prog - 51).coerceIn(0, 4)) ?: (7 to 7)
                        Offset((h.first + 0.5f) * cell, (h.second + 0.5f) * cell)
                    }
                    else -> {
                        val gIdx = (p.armIndex * 13 + prog) % 52
                        val g = LudoEngine.classicOuterCoords[gIdx]
                        Offset((g.first + 0.5f) * cell, (g.second + 0.5f) * cell)
                    }
                }
                drawLudoTokenShape(pos, cell * 0.40f, col, "pin")
            }
        }
    }
}
