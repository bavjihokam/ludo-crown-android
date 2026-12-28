package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

/**
 * 8-Player Royal Knockout Tournament Bracket — Supports BOTH Coin Crown Cup AND Real ₹ Cash Cup!
 */
@Composable
fun TournamentScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    dbApi: CloudDatabaseApi,
    currentRound: Int, // 0 = QF, 1 = SF, 2 = Final, 3 = Champion!
    isCashCup: Boolean,
    cashCupEntryInr: Int,
    onToggleCashCup: (Boolean) -> Unit,
    onSelectCashEntry: (Int) -> Unit,
    onRefreshWallet: () -> Unit = {},
    onPlayRound: (GameLaunchConfig) -> Unit,
    onEnterScheduledRoom: (roomCode: String) -> Unit,
    onResetTournament: () -> Unit,
    onOpenWallet: () -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val myPlayerId = profile.linkedEmail.ifBlank { profile.name }
    var showLiveScheduled by remember { mutableStateOf(true) }
    var liveCups by remember { mutableStateOf<List<ScheduledTournamentItem>>(emptyList()) }
    var joinBusyId by remember { mutableStateOf<String?>(null) }
    fun reloadCups() {
        dbApi.fetchScheduledTournamentsMongo(myPlayerId) { liveCups = it }
    }
    LaunchedEffect(myPlayerId, showLiveScheduled) {
        if (showLiveScheduled) reloadCups()
    }
    val roundTitles = listOf("Quarterfinal", "Semifinal", "Grand Final", "👑 TOURNAMENT CHAMPION!")
    val rivals = listOf("🤖 AI Champion QF", "🤖 AI Master SF", "🤖 AI Grandmaster Final")
    val (cashCupPrize, cashCupRake) = RmgWalletMath.computePrizeAndRake(cashCupEntryInr.toDouble(), 8, adminConfig.platformRakePercent)

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GoldBackButton(onClick = onBack)
                OutlinedArcadeText("ROYAL TOURNAMENT", fontSize = 18.sp, color = LudoPalette.GoldText)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF065F46))
                        .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenWallet)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(RmgWalletMath.formatInr(profile.totalCashInr), color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Top Switcher: Live Multi-Human Scheduled Cups vs Solo AI Bracket
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(true to "🌐 LIVE HUMAN CUPS", false to "⚔️ SOLO BRACKET").forEach { (isLive, lbl) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (showLiveScheduled == isLive) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                            .border(2.dp, if (showLiveScheduled == isLive) Color.White else LudoPalette.GoldBorder, RoundedCornerShape(12.dp))
                            .clickable { showLiveScheduled = isLive }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(lbl, color = if (showLiveScheduled == isLive) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (showLiveScheduled) {
                RoyalModalPanel(title = "🏆 LIVE SCHEDULED TOURNAMENTS", ribbonRed = false) {
                    Text(
                        "Real Multi-Human MongoDB Tournaments • Top-3 Prize Split (50% / 30% / 20%) • Supreme Score & Quick Modes!",
                        color = Color(0xFFA7F3D0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    if (liveCups.isEmpty()) {
                        RoyalBluePillButton("🔄 Load Scheduled Cups", { reloadCups() }, modifier = Modifier.fillMaxWidth())
                    } else {
                        liveCups.forEach { cup ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0A1D4D))
                                    .border(1.5.dp, if (cup.isCash) LudoPalette.GoldGlow else Color(0xFF3B82F6), RoundedCornerShape(12.dp))
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(cup.title, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (cup.status == "LIVE") Color(0xFF16A34A) else if (cup.status == "COMPLETED") Color(0xFF475569) else Color(0xFF2563EB))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) { Text(cup.status, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black) }
                                }
                                Text(
                                    "${cup.variant} • ${if (cup.isCash) "Entry ₹${cup.entryInr} → Pool ₹${cup.prizePoolInr}" else "FREE → ${formatCoins(cup.prizePoolCoins)} 🪙"} • 👥 ${cup.participantsCount}/${cup.maxPlayers}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (cup.participantNames.isNotEmpty()) {
                                    Text("Joined: ${cup.participantNames.joinToString(", ")}", color = Color(0xFF93C5FD), fontSize = 10.sp)
                                }
                                if (cup.status != "COMPLETED") {
                                    if (cup.isRegisteredByMe) {
                                        RoyalGreenPillButton("🚀 ENTER TOURNAMENT TABLE (${cup.roomCode})", {
                                            onEnterScheduledRoom(cup.roomCode)
                                        }, modifier = Modifier.fillMaxWidth())
                                    } else {
                                        val registeringThis = joinBusyId == cup.tournamentId
                                        RoyalGreenPillButton(
                                            text = when {
                                                registeringThis -> "⏳ REGISTERING..."
                                                cup.isCash -> "💵 REGISTER NOW (₹${cup.entryInr})"
                                                else -> "🎟️ REGISTER FREE"
                                            },
                                            enabled = joinBusyId == null,
                                            onClick = {
                                                if (cup.isCash && !adminConfig.rmgEnabled) {
                                                    onShowToast("🚧 Cash Tournaments are currently paused by Admin.")
                                                    return@RoyalGreenPillButton
                                                }
                                                joinBusyId = cup.tournamentId
                                                dbApi.joinScheduledTournamentMongo(cup.tournamentId, myPlayerId, profile.name) { ok, msg, _ ->
                                                    joinBusyId = null
                                                    onShowToast(msg)
                                                    if (ok) {
                                                        onRefreshWallet()
                                                        reloadCups()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
            // Mode Switcher: Coin Cup vs Real Cash Cup (Locked once inside Round 1/2)
            if (adminConfig.rmgEnabled && currentRound == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(false to "🪙 FREE COIN CUP", true to "💵 REAL ₹ CASH CUP").forEach { (cash, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCashCup == cash) (if (cash) Color(0xFF15803D) else Color(0xFF1D4ED8)) else Color(0xFF0A1D4D))
                                .border(2.dp, if (isCashCup == cash) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(12.dp))
                                .clickable { onToggleCashCup(cash) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            RoyalModalPanel(
                title = if (isCashCup) "💵 CASH CUP • 8 PLAYERS" else "CROWN CUP • 8 PLAYERS",
                ribbonRed = !isCashCup
            ) {
                if (isCashCup && currentRound == 0) {
                    Text("SELECT CASH CUP ENTRY TIER:", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        RmgWalletMath.cashTournamentEntries.forEach { entry ->
                            val sel = cashCupEntryInr == entry
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF071333))
                                    .border(1.5.dp, if (sel) Color.White else LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                                    .clickable { onSelectCashEntry(entry) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("₹$entry", color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Text(
                    if (isCashCup)
                        "Pay ₹$cashCupEntryInr once in Round 1 • Win 3 Quick Ludo knockouts to win ${RmgWalletMath.formatInr(cashCupPrize)} Withdrawable Cash! (Rake ₹${cashCupRake.toInt()})"
                    else
                        "Win 3 knockout Quick Ludo rounds to claim the 5,000 🪙 Trophy!",
                    color = if (isCashCup) Color(0xFFA7F3D0) else Color(0xFFBFDBFE),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))

                // 3-Stage Bracket Visual
                listOf(0, 1, 2).forEach { stage ->
                    val done = currentRound > stage
                    val active = currentRound == stage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    done -> Color(0xFF14532D)
                                    active -> Color(0xFF1D4ED8)
                                    else -> Color(0xFF0A1D4D)
                                }
                            )
                            .border(2.dp, if (active) LudoPalette.GoldGlow else LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("ROUND ${stage + 1}: ${roundTitles[stage]}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            Text("${profile.name}  VS  ${rivals[stage]}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Text(
                            text = when {
                                done -> "✅ WON"
                                active -> "⚔️ READY"
                                else -> "🔒 LOCKED"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (currentRound < 3) {
                    RoyalGreenPillButton(
                        text = if (isCashCup && currentRound == 0)
                            "💵 ENTER CASH QF (₹$cashCupEntryInr)"
                        else
                            "⚔️ PLAY ${roundTitles[currentRound].uppercase()}",
                        onClick = {
                            val seats = listOf(
                                PlayerSeatConfig(LudoColor.BLUE, profile.name, isBot = false),
                                PlayerSeatConfig(LudoColor.GREEN, rivals[currentRound], isBot = true)
                            )
                            onPlayRound(
                                GameLaunchConfig(
                                    matchType = MatchType.TOURNAMENT,
                                    variant = LudoRuleVariant.QUICK,
                                    boardShape = BoardShape.FOUR_PLAYER,
                                    seats = seats,
                                    prizePool = if (isCashCup) 0 else (if (currentRound == 2) 5000 else 1000),
                                    tournamentRound = currentRound,
                                    isCashMatch = isCashCup,
                                    cashEntryInr = if (isCashCup && currentRound == 0) cashCupEntryInr.toDouble() else 0.0,
                                    cashPrizePoolInr = if (isCashCup) cashCupPrize else 0.0,
                                    cashRakeInr = if (isCashCup) cashCupRake else 0.0
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(0.92f)
                    )
                } else {
                    OutlinedArcadeText(
                        if (isCashCup) "🏆 CASH CUP CHAMPION! +${RmgWalletMath.formatInr(cashCupPrize)} 🏆"
                        else "🏆 YOU WON THE CROWN CUP! 🏆",
                        fontSize = 15.sp,
                        color = LudoPalette.GoldText
                    )
                    Spacer(Modifier.height(12.dp))
                    RoyalBluePillButton("Start New Cup", onResetTournament, modifier = Modifier.fillMaxWidth(0.75f))
                }
            }
            }
        }
    }
}
