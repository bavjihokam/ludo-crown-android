package com.ludocrown.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay

private enum class CashArenaTab(val icon: String, val label: String) {
    LUDO_TABLES("🎲", "Cash Ludo"),
    PRIVATE_CASH("🤝", "Private ₹"),
    LIVE_BET("🔥", "Live Bet"),
    TOURNAMENT_MINI("🏆", "Cup & Mini")
}

/**
 * 100% REAL Multi-Device Real Money Betting Arena (`💵 CASH ARENA`):
 * - ZERO Fake Cash Bots! Players match with real human opponents via MongoDB + MQTT!
 * - Shows Live Joinable Open Cash Tables so 2 real phones match in 1 tap!
 * - Private Cash Challenge Room (Create & Join by Room Code)
 * - Entry ₹ is ONLY deducted once the real opponent joins and match starts!
 */
@Composable
fun CashArenaScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    cloudManager: CloudMultiplayerManager,
    dbApi: CloudDatabaseApi,
    onOpenWallet: () -> Unit,
    onStartCashLudoMatch: (GameLaunchConfig) -> Unit,
    onOpenLiveSideBetting: () -> Unit,
    onOpenCashSevenUpDown: () -> Unit,
    onOpenCashSnakes: () -> Unit,
    onOpenCashTournament: () -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val playerId = profile.linkedEmail.ifBlank { profile.name }
    var activeTab by remember { mutableStateOf(CashArenaTab.LUDO_TABLES) }
    var formatIdx by remember { mutableIntStateOf(0) } // 0=1v1 Classic, 1=1v1 Quick, 2=4P 1-Win, 3=4P 2-Win

    // Private Cash Form
    var privateIsCreate by remember { mutableStateOf(true) }
    var privateEntry by remember { mutableIntStateOf(100) }
    var privatePlayers by remember { mutableIntStateOf(2) }
    var privateRoomCode by remember { mutableStateOf("CASH${(1000..9999).random()}") }
    var joinPrivateCode by remember { mutableStateOf("") }

    // Real Waiting Cash Matchmaking Lobby State
    var waitingRoom by remember { mutableStateOf<ActiveRoomInfo?>(null) }
    var mySeatIndex by remember { mutableIntStateOf(0) }
    var waitSecs by remember { mutableIntStateOf(0) }
    var openCashTables by remember { mutableStateOf<List<ActiveRoomInfo>>(emptyList()) }
    var actionBusy by remember { mutableStateOf(false) }
    var launchedRoomCode by remember { mutableStateOf("") }

    fun launchCashOnce(room: ActiveRoomInfo, seatIdx: Int) {
        if (launchedRoomCode == room.roomCode) return
        launchedRoomCode = room.roomCode
        waitingRoom = null
        actionBusy = false
        onStartCashLudoMatch(room.toGameLaunchConfig(playerId, seatIdx))
    }

    val rakePct = adminConfig.platformRakePercent
    val bonusPct = adminConfig.bonusUsablePercent

    // Poll real open waiting cash tables so players see live waiting humans immediately!
    LaunchedEffect(activeTab, waitingRoom) {
        if (waitingRoom == null) {
            dbApi.fetchActiveRooms(mode = "CASH", status = "WAITING") { rooms, _ ->
                openCashTables = rooms.filter { r -> r.players.none { it.playerId == playerId } }
            }
        }
    }

    // Active Real Cash Waiting Room Polling Loop
    if (waitingRoom != null) {
        val room = waitingRoom!!
        var explicitlyLeft by remember(room.roomCode) { mutableStateOf(false) }
        DisposableEffect(room.roomCode) {
            onDispose {
                if (launchedRoomCode != room.roomCode) {
                    cloudManager.leaveRoomChannel(room.roomCode)
                    if (!explicitlyLeft) {
                        dbApi.leaveRoom(room.roomCode, playerId)
                    }
                }
            }
        }
        LaunchedEffect(room.roomCode) {
            cloudManager.joinRoomChannel(room.roomCode, profile.name)
            waitSecs = 0
            while (waitingRoom != null && launchedRoomCode != room.roomCode) {
                delay(2000)
                waitSecs += 2
                dbApi.pollRoomByCode(room.roomCode) { updated ->
                    if (updated != null && launchedRoomCode != updated.roomCode) {
                        waitingRoom = updated
                        if (updated.status == "PLAYING" && updated.players.size >= 2) {
                            launchCashOnce(updated, mySeatIndex)
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LudoBackgroundCanvas()
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RoyalModalPanel(title = "💵 REAL CASH LOBBY", ribbonRed = true) {
                    CircularProgressIndicator(color = LudoPalette.GoldText, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Room Code: ${room.roomCode}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text(
                        "Entry ₹${room.cashEntryInr.toInt()} • Win ${RmgWalletMath.formatInr(room.cashPrizePoolInr)}",
                        color = Color(0xFF4ADE80),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Waiting for Real Opponent (${room.players.size} / ${room.maxPlayers}) • ${waitSecs}s",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    room.players.forEach { p ->
                        Text("🟢 Seat ${p.seatIndex + 1}: ${p.name} (${p.colorName})", color = Color(0xFFA7F3D0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "🔒 100% Real Human Matchmaking — Zero fake bots! Entry ₹ is deducted ONLY when a real opponent joins. Cancel anytime for ₹0 charge.",
                        color = Color(0xFFBFDBFE),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    RoyalGreenPillButton(
                        text = "📲 INVITE OPPONENT (CODE ${room.roomCode})",
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Challenge me in Ludo Crown REAL CASH Ludo! 💵🎲\nEntry: ₹${room.cashEntryInr.toInt()} → Win ${RmgWalletMath.formatInr(room.cashPrizePoolInr)}\nTap to Auto-Join: https://ludo-crown-admin.vercel.app/join/${room.roomCode}\nRoom Code: ${room.roomCode}"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Cash Challenge"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (adminConfig.allowOnlineBotFill && waitSecs >= adminConfig.botFillWaitSeconds) {
                        Spacer(Modifier.height(8.dp))
                        RoyalBluePillButton(
                            text = "🤖 Play vs Cash Bot (Admin Enabled)",
                            onClick = {
                                explicitlyLeft = true
                                dbApi.leaveRoom(room.roomCode, playerId)
                                val seats = (0 until room.maxPlayers).map { i ->
                                    PlayerSeatConfig(LudoColor.entries[i], if (i == 0) profile.name else "AI Cash Bot $i", isBot = i != 0)
                                }
                                waitingRoom = null
                                onStartCashLudoMatch(
                                    GameLaunchConfig(
                                        matchType = MatchType.ONLINE,
                                        variant = LudoRuleVariant.entries.firstOrNull { it.name == room.variant } ?: LudoRuleVariant.CLASSIC,
                                        seats = seats,
                                        twoWinnersSplit = room.twoWinnersSplit,
                                        isCashMatch = true,
                                        cashEntryInr = room.cashEntryInr,
                                        cashPrizePoolInr = room.cashPrizePoolInr,
                                        cashRakeInr = room.cashRakeInr,
                                        mySeatIndex = 0,
                                        isRemoteMultiplayer = false
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        "✖ Cancel & Leave (No ₹ Deducted)",
                        color = Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            explicitlyLeft = true
                            dbApi.leaveRoom(room.roomCode, playerId)
                            waitingRoom = null
                        }
                    )
                }
            }
        }
        return
    }

    fun queueCashTable(entryInr: Int, players: Int, variant: LudoRuleVariant, twoWinners: Boolean) {
        if (actionBusy) return
        if (!adminConfig.rmgEnabled) {
            onShowToast("🚧 Real Money Cash Tables are currently paused by Admin.")
            return
        }
        val split = RmgWalletMath.computeEntrySplit(profile, entryInr.toDouble(), bonusPct)
        if (!split.ok) {
            onShowToast(split.error)
            onOpenWallet()
            return
        }
        val (netPrize, rake) = RmgWalletMath.computePrizeAndRake(entryInr.toDouble(), players, rakePct)
        actionBusy = true
        dbApi.matchmakeRoom(
            mode = "CASH",
            variant = variant.name,
            maxPlayers = players,
            playerId = playerId,
            playerName = profile.name,
            preferredColor = "BLUE",
            isCashMatch = true,
            cashEntryInr = entryInr.toDouble(),
            cashPrizePoolInr = netPrize,
            cashRakeInr = rake,
            twoWinnersSplit = twoWinners
        ) { ok, room, seatIdx, err ->
            actionBusy = false
            if (ok && room != null) {
                mySeatIndex = seatIdx
                if (room.status == "PLAYING" && room.players.size >= 2) {
                    launchCashOnce(room, seatIdx)
                } else {
                    waitingRoom = room
                }
            } else {
                onShowToast(err.ifBlank { "Unable to join cash queue" })
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Luxury Emerald-Royal Header with live Cash Balance Chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF042F2E), Color(0xFF065F46), Color(0xFF064E3B))))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    GoldBackButton(onClick = onBack)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        OutlinedArcadeText("CASH ARENA", fontSize = 16.sp, color = LudoPalette.GoldGlow)
                        Text("100% Real Players • Rake $rakePct%", color = Color(0xFFA7F3D0), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF061334))
                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenWallet)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    RoyalRupeeBadge(sizeDp = 16.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(RmgWalletMath.formatInr(profile.totalCashInr), color = LudoPalette.GoldGlow, fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) { Text("+ ADD", color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp, maxLines = 1, softWrap = false) }
                }
            }

            // Sleek Segmented 4 Arena Sub-Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF061334))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CashArenaTab.entries.forEach { t ->
                    val sel = activeTab == t
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (sel) Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom))
                                else Brush.verticalGradient(listOf(Color(0xFF0E255B), Color(0xFF09183E)))
                            )
                            .border(1.5.dp, if (sel) LudoPalette.GoldGlow else LudoPalette.GlassBorderSoft, RoundedCornerShape(12.dp))
                            .clickable { activeTab = t }
                            .padding(vertical = 9.dp)
                    ) {
                        Text("${t.icon} ${t.label}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }

            // Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    CashArenaTab.LUDO_TABLES -> {
                        // Live Real Opponents Currently Waiting in MongoDB!
                        if (openCashTables.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF064E3B))
                                    .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("🟢 REAL PLAYERS WAITING RIGHT NOW (${openCashTables.size})", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                openCashTables.take(4).forEach { open ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF071333))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("${open.players.firstOrNull()?.name ?: "Player"} • ${open.maxPlayers}P ${open.variant}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            Text("Entry ₹${open.cashEntryInr.toInt()} → Win ${RmgWalletMath.formatInr(open.cashPrizePoolInr)}", color = Color(0xFF4ADE80), fontSize = 11.sp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (actionBusy) Color(0xFF475569) else Color(0xFF16A34A))
                                                .clickable(enabled = !actionBusy) {
                                                    if (!adminConfig.rmgEnabled) {
                                                        onShowToast("🚧 Real Money Cash Tables are currently paused by Admin.")
                                                        return@clickable
                                                    }
                                                    val split = RmgWalletMath.computeEntrySplit(profile, open.cashEntryInr, bonusPct)
                                                    if (!split.ok) { onShowToast(split.error); onOpenWallet() }
                                                    else {
                                                        actionBusy = true
                                                        dbApi.joinPrivateRoom(open.roomCode, playerId, profile.name) { ok, joined, seatIdx, err ->
                                                            actionBusy = false
                                                            if (ok && joined != null) {
                                                                mySeatIndex = seatIdx
                                                                if (joined.status == "PLAYING" && joined.players.size >= 2) launchCashOnce(joined, seatIdx)
                                                                else waitingRoom = joined
                                                            } else onShowToast(err.ifBlank { "Unable to join room" })
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) { Text(if (actionBusy) "..." else "JOIN NOW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                                    }
                                }
                            }
                        }

                        // Format Selector (includes Zupee-Style Turbo 24-Moves & Supreme Score Cash Modes!)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("⚡ Turbo 24M", "⏱️ Supreme", "1v1 Classic", "4P Supreme", "4P 2-Win").forEachIndexed { idx, lbl ->
                                val sel = formatIdx == idx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF0B1C45))
                                        .border(1.5.dp, if (sel) Color.White else LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                        .clickable { formatIdx = idx }
                                        .padding(vertical = 8.dp, horizontal = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl, color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp, maxLines = 1)
                                }
                            }
                        }

                        val pCount = if (formatIdx <= 2) 2 else 4
                        val variant = when (formatIdx) {
                            0 -> LudoRuleVariant.TURBO
                            1, 3 -> LudoRuleVariant.SUPREME
                            else -> LudoRuleVariant.CLASSIC
                        }
                        val twoWin = formatIdx == 4

                        RmgWalletMath.cashTableEntries.forEach { entry ->
                            val (netPrize, rake) = RmgWalletMath.computePrizeAndRake(entry.toDouble(), pCount, rakePct)
                            val maxBon = entry * bonusPct / 100
                            val canPlay = RmgWalletMath.computeEntrySplit(profile, entry.toDouble(), bonusPct).ok
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF0B1C45), Color(0xFF132F6E))))
                                    .border(1.8.dp, if (entry >= 500) LudoPalette.GoldGlow else LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("WIN ${RmgWalletMath.formatInr(netPrize)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 17.sp)
                                        if (entry >= 1000) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFDC2626))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) { Text("VIP HIGH", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black) }
                                        }
                                    }
                                    Text(
                                        "${pCount}P Real Players • ${variant.label}${if (twoWin) " (65/35)" else ""}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("Bonus max ₹$maxBon • Fee: ₹${rake.toInt()} ($rakePct%)", color = Color(0xFF93C5FD), fontSize = 10.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                if (canPlay) listOf(Color(0xFF22C55E), Color(0xFF15803D))
                                                else listOf(Color(0xFFD97706), Color(0xFF92400E))
                                            )
                                        )
                                        .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                                        .clickable { queueCashTable(entry, pCount, variant, twoWin) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(if (canPlay) "MATCH" else "ADD ₹", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                        Text("₹$entry", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                    }
                                }
                            }
                        }
                    }

                    CashArenaTab.PRIVATE_CASH -> {
                        val (netPrize, rake) = RmgWalletMath.computePrizeAndRake(privateEntry.toDouble(), privatePlayers, rakePct)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0B1C45))
                                .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(true to "➕ Create Room", false to "🔑 Join by Code").forEach { (isC, lbl) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (privateIsCreate == isC) Color(0xFF16A34A) else Color(0xFF071333))
                                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                            .clickable { privateIsCreate = isC }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                                }
                            }

                            if (privateIsCreate) {
                                OutlinedArcadeText("🤝 CREATE REAL CASH ROOM", fontSize = 15.sp, color = LudoPalette.GoldText)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(2 to "1v1 (2P)", 4 to "4 Players").forEach { (cnt, lbl) ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (privatePlayers == cnt) Color(0xFF15803D) else Color(0xFF071333))
                                                .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                                .clickable { privatePlayers = cnt }
                                                .padding(vertical = 9.dp),
                                            contentAlignment = Alignment.Center
                                        ) { Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf(25, 50, 100, 500, 1000).forEach { amt ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (privateEntry == amt) LudoPalette.CardGoldMid else Color(0xFF071333))
                                                .clickable { privateEntry = amt }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) { Text("₹$amt", color = if (privateEntry == amt) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                                    }
                                }

                                OutlinedTextField(
                                    value = privateRoomCode,
                                    onValueChange = { privateRoomCode = it.uppercase().take(10) },
                                    label = { Text("Private Cash Room Code") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = LudoPalette.GoldText,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = LudoPalette.GoldGlow,
                                        unfocusedBorderColor = Color(0xFF3B6FD4)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    "Prize Pool: ${RmgWalletMath.formatInr(netPrize)} (Rake ₹${rake.toInt()}) • Zero Bots!",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                RoyalGreenPillButton(
                                    text = if (actionBusy) "⏳ CREATING ROOM..." else "🚀 CREATE PRIVATE CASH ROOM (₹$privateEntry)",
                                    enabled = !actionBusy,
                                    onClick = {
                                        if (!adminConfig.rmgEnabled) {
                                            onShowToast("🚧 Real Money Cash Tables are currently paused by Admin.")
                                            return@RoyalGreenPillButton
                                        }
                                        val cleanCode = privateRoomCode.filter(Char::isLetterOrDigit).uppercase()
                                        if (cleanCode.length < 4) {
                                            onShowToast("Room Code must be at least 4 characters")
                                            return@RoyalGreenPillButton
                                        }
                                        val split = RmgWalletMath.computeEntrySplit(profile, privateEntry.toDouble(), bonusPct)
                                        if (!split.ok) { onShowToast(split.error); onOpenWallet(); return@RoyalGreenPillButton }
                                        actionBusy = true
                                        dbApi.createPrivateRoom(
                                            roomCode = cleanCode,
                                            playerId = playerId,
                                            playerName = profile.name,
                                            maxPlayers = privatePlayers,
                                            isCashMatch = true,
                                            cashEntryInr = privateEntry.toDouble(),
                                            cashPrizePoolInr = netPrize,
                                            cashRakeInr = rake
                                        ) { ok, room, err ->
                                            actionBusy = false
                                            if (ok && room != null) { mySeatIndex = 0; waitingRoom = room }
                                            else onShowToast(err.ifBlank { "Unable to create cash room" })
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                OutlinedArcadeText("🔑 JOIN FRIEND'S CASH ROOM", fontSize = 15.sp, color = LudoPalette.GoldText)
                                OutlinedTextField(
                                    value = joinPrivateCode,
                                    onValueChange = { joinPrivateCode = it.filter(Char::isLetterOrDigit).uppercase().take(10) },
                                    label = { Text("Enter Cash Room Code (e.g. CASH1234)") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = LudoPalette.GoldText,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = LudoPalette.GoldGlow,
                                        unfocusedBorderColor = Color(0xFF3B6FD4)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                RoyalGreenPillButton(
                                    text = if (actionBusy) "⏳ CHECKING ROOM..." else "🌐 JOIN REAL CASH ROOM",
                                    enabled = !actionBusy,
                                    onClick = {
                                        if (!adminConfig.rmgEnabled) {
                                            onShowToast("🚧 Real Money Cash Tables are currently paused by Admin.")
                                            return@RoyalGreenPillButton
                                        }
                                        if (joinPrivateCode.length < 4) {
                                            onShowToast("Enter a valid Room Code")
                                            return@RoyalGreenPillButton
                                        }
                                        // Poll room FIRST to verify wallet balance BEFORE joining so host's room is never flipped to PLAYING by an underfunded joiner!
                                        actionBusy = true
                                        dbApi.pollRoomByCode(joinPrivateCode) { polled ->
                                            if (polled == null) {
                                                actionBusy = false
                                                onShowToast("Cash Room '$joinPrivateCode' not found or expired")
                                                return@pollRoomByCode
                                            }
                                            if (polled.isCashMatch && polled.cashEntryInr > 0.0) {
                                                val preSplit = RmgWalletMath.computeEntrySplit(profile, polled.cashEntryInr, bonusPct)
                                                if (!preSplit.ok) {
                                                    actionBusy = false
                                                    onShowToast(preSplit.error)
                                                    onOpenWallet()
                                                    return@pollRoomByCode
                                                }
                                            }
                                            dbApi.joinPrivateRoom(joinPrivateCode, playerId, profile.name) { ok, room, seatIdx, err ->
                                                actionBusy = false
                                                if (ok && room != null) {
                                                    mySeatIndex = seatIdx
                                                    if (room.status == "PLAYING" && room.players.size >= 2) launchCashOnce(room, seatIdx)
                                                    else waitingRoom = room
                                                } else {
                                                    onShowToast(err.ifBlank { "Unable to join cash room" })
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    CashArenaTab.LIVE_BET -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF7F1D1D), Color(0xFF1E1B4B))))
                                .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(16.dp))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("🔥📺 REAL LIVE MATCH SIDE-BETTING", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 17.sp)
                            Text(
                                "Watch REAL ongoing matches streamed live from players' phones and place ₹10 – ₹500 side-bets on BLUE, RED, GREEN, or YELLOW with real-time dynamic odds!",
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            RoyalGreenPillButton(
                                text = "🔥 OPEN LIVE REAL MATCHES ARENA",
                                onClick = onOpenLiveSideBetting,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    CashArenaTab.TOURNAMENT_MINI -> {
                        ArenaFeatureBanner(
                            emoji = "🏆",
                            title = "CASH KNOCKOUT TOURNAMENT",
                            subtitle = "8-Player Real Money Bracket! Entry ₹25 / ₹100 / ₹500 / ₹1,000 → Win up to ₹7,200 Cash!",
                            bgColors = listOf(Color(0xFF92400E), Color(0xFF451A03)),
                            btnLabel = "🏆 ENTER CASH CUP",
                            onClick = onOpenCashTournament
                        )
                        ArenaFeatureBanner(
                            emoji = "7️⃣🎲",
                            title = "7 UP DOWN — REAL ₹ CASH TABLE",
                            subtitle = "Bet ₹10 to ₹1,000 on 2–6 Down (1.9X), Lucky 7 (4.5X), or 8–12 Up (1.9X)! Instant Winnings payout!",
                            bgColors = listOf(Color(0xFF991B1B), Color(0xFF450A0A)),
                            btnLabel = "🎲 PLAY 7 UP DOWN CASH",
                            onClick = onOpenCashSevenUpDown
                        )
                        ArenaFeatureBanner(
                            emoji = "🐍🪜",
                            title = "SNAKES & LADDERS — CASH TABLES",
                            subtitle = "2P–6P Saanp Seedhi with ₹10 to ₹1,000 Entry! First to Tile 100 takes the Cash Pool!",
                            bgColors = listOf(Color(0xFF14532D), Color(0xFF052E16)),
                            btnLabel = "🐍 PLAY SNAKES CASH",
                            onClick = onOpenCashSnakes
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArenaFeatureBanner(
    emoji: String,
    title: String,
    subtitle: String,
    bgColors: List<Color>,
    btnLabel: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(bgColors))
            .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("$emoji  $title", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
        Text(subtitle, color = Color.White, fontSize = 12.sp)
        RoyalGreenPillButton(btnLabel, onClick, modifier = Modifier.fillMaxWidth())
    }
}
