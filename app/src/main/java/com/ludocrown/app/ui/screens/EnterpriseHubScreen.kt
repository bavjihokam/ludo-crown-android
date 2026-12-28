package com.ludocrown.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import org.json.JSONObject

private enum class EnterpriseHubTab(val icon: String, val label: String) {
    SCRATCH_LIFAFA("🎟️", "Scratch & Lifafa"),
    CLUBS("🏟️", "Clubs & Wars"),
    AFFILIATE("🤝", "Partner Earn"),
    LIMITS("🛡️", "Safe Play")
}

/**
 * 👑 Ludo Crown v7.0 Enterprise Pro Hub:
 * 1) Interactive Finger-Scratch Cards & Lucky Lifafa Red-Packet Drops
 * 2) Royal Clubs / Guilds, Club Chat & Weekly Clan Wars
 * 3) Lifetime Affiliate / Agent Partner Commission Dashboard
 * 4) Responsible Gaming Daily Deposit Limit & Compliance Controls
 */
@Composable
fun EnterpriseHubScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    dbApi: CloudDatabaseApi,
    onCreditBonusCash: (Double) -> Unit,
    onCreditWinningsCash: (Double) -> Unit,
    onCreditCoins: (Int) -> Unit,
    onCreditDiamonds: (Int) -> Unit,
    onRecordGrantId: (String) -> Unit = {},
    onUpdateDailyDepositLimit: (Int) -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val playerId = profile.linkedEmail.ifBlank { profile.name }
    var tab by remember { mutableStateOf(EnterpriseHubTab.SCRATCH_LIFAFA) }
    var welcomeScratchBusy by remember { mutableStateOf(false) }
    var lifafaBusy by remember { mutableStateOf(false) }
    var affiliateClaimBusy by remember { mutableStateOf(false) }

    var scratchCards by remember { mutableStateOf<List<ScratchCardItem>>(emptyList()) }
    var lifafas by remember { mutableStateOf<List<LifafaItem>>(emptyList()) }
    var activeScratchCard by remember { mutableStateOf<ScratchCardItem?>(null) }

    var clubs by remember { mutableStateOf<List<ClubItem>>(emptyList()) }
    var myClub by remember { mutableStateOf<ClubItem?>(null) }
    var clubMsgs by remember { mutableStateOf<List<ClubChatMsg>>(emptyList()) }

    var affiliate by remember { mutableStateOf(AffiliateStats(referralCode = profile.referralCode, commissionRatePct = adminConfig.defaultAffiliatePercent)) }

    // Forms
    var lifafaCodeInput by remember { mutableStateOf("") }
    var newLifafaAmt by remember { mutableStateOf("50") }
    var newLifafaClaims by remember { mutableStateOf("5") }
    var newClubName by remember { mutableStateOf("") }
    var newClubTag by remember { mutableStateOf("") }
    var clubChatDraft by remember { mutableStateOf("") }
    var dailyLimitDraft by remember(profile.dailyDepositLimitInr) { mutableStateOf(if (profile.dailyDepositLimitInr > 0) "${profile.dailyDepositLimitInr}" else "") }

    fun refreshAll() {
        dbApi.fetchRewardsMongo(playerId) { c, l -> scratchCards = c; lifafas = l }
        dbApi.fetchClubsMongo(playerId) { all, mine, msgs -> clubs = all; myClub = mine; clubMsgs = msgs }
        dbApi.fetchAffiliateMongo(playerId) { affiliate = it }
    }

    LaunchedEffect(playerId, tab) { refreshAll() }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF0B1C45)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = onBack)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        OutlinedArcadeText("👑 ROYAL PRO HUB", fontSize = 16.sp, color = LudoPalette.GoldText)
                        Text("Scratch Cards • Lifafa • Clubs • Partner Cash", color = Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                RoyalBluePillButton("🔄", { refreshAll() })
            }

            // 4 Sub-Tabs
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF071333)).padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                EnterpriseHubTab.entries.forEach { t ->
                    val sel = tab == t
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF13295C))
                            .border(1.5.dp, if (sel) Color.White else Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { tab = t }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${t.icon} ${t.label}", color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp, maxLines = 1)
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tab) {
                    EnterpriseHubTab.SCRATCH_LIFAFA -> {
                        // Scratch Cards Section
                        ProCard("🎟️ MY SCRATCH CARDS (${scratchCards.count { !it.scratched }} UNSCRATCHED)") {
                            if (scratchCards.isEmpty()) {
                                Text("Win Cash/Online matches or get VIP drops from Admin to earn Finger-Scratch Cards!", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                                RoyalGreenPillButton(
                                    text = if (welcomeScratchBusy) "⏳ ISSUING CARD..." else "🎁 CLAIM FREE WELCOME SCRATCH CARD",
                                    enabled = !welcomeScratchBusy,
                                    onClick = {
                                        welcomeScratchBusy = true
                                        dbApi.issueScratchCardMongo(playerId, profile.name, "Daily Royal Bonus Card") { ok, msg ->
                                            welcomeScratchBusy = false
                                            onShowToast(msg.ifBlank { if (ok) "🎟️ Scratch Card Issued!" else "⚠️ Daily card limit reached" })
                                            if (ok) refreshAll()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                scratchCards.take(8).forEach { card ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (card.scratched) Color(0xFF071333) else Color(0xFF78350F))
                                            .border(1.5.dp, if (card.scratched) Color(0xFF334155) else LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                            .clickable(enabled = !card.scratched) { activeScratchCard = card }
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                if (card.scratched) {
                                                    val lbl = when (card.rewardType) {
                                                        "CASH_BONUS" -> "₹${card.amount} Bonus Cash"
                                                        "DIAMONDS" -> "${card.amount} 💎"
                                                        else -> "${card.amount} 🪙"
                                                    }
                                                    "✅ Won $lbl"
                                                } else "✨ TAP TO FINGER-SCRATCH!",
                                                color = LudoPalette.GoldText,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.sp
                                            )
                                            Text(card.reason, color = Color(0xFFBFDBFE), fontSize = 10.sp)
                                        }
                                        Text(if (card.scratched) "CLAIMED" else "👆 SCRATCH", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        // Lucky Lifafa Section
                        ProCard("🧧 LUCKY LIFAFA (RED PACKET CASH DROPS)") {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = lifafaCodeInput,
                                    onValueChange = { lifafaCodeInput = it.uppercase() },
                                    label = { Text("Enter Lifafa Code") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                RoyalGreenPillButton(
                                    text = if (lifafaBusy) "..." else "CLAIM",
                                    enabled = !lifafaBusy,
                                    onClick = {
                                        if (lifafaCodeInput.isNotBlank()) {
                                            lifafaBusy = true
                                            dbApi.claimLifafaMongo(lifafaCodeInput.trim(), playerId, profile.name) { ok, msg, rType, amt, grantId ->
                                                lifafaBusy = false
                                                onShowToast(msg)
                                                if (ok) {
                                                    if (grantId.isNotBlank()) onRecordGrantId(grantId)
                                                    if (rType == "CASH_BONUS") onCreditBonusCash(amt.toDouble())
                                                    else onCreditCoins(amt)
                                                    lifafaCodeInput = ""
                                                    refreshAll()
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            if (lifafas.isNotEmpty()) {
                                Text("🔥 ACTIVE LIVE LIFAFAS (TAP TO CLAIM FAST!):", color = Color(0xFFF9A8D4), fontWeight = FontWeight.Black, fontSize = 11.sp)
                                lifafas.forEach { lf ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF500724)).border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp)).padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("🧧 ${lf.code} • ${if (lf.rewardType == "CASH_BONUS") "₹${lf.perClaim}" else "${lf.perClaim} 🪙"}/user", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            Text("${lf.note} (${lf.claimedCount}/${lf.maxClaims} claimed)", color = Color.White, fontSize = 10.sp)
                                        }
                                        if (!lf.claimedByMe) {
                                            RoyalGreenPillButton(
                                                text = if (lifafaBusy) "..." else "GRAB!",
                                                enabled = !lifafaBusy,
                                                onClick = {
                                                    lifafaBusy = true
                                                    dbApi.claimLifafaMongo(lf.code, playerId, profile.name) { ok, msg, rType, amt, grantId ->
                                                        lifafaBusy = false
                                                        onShowToast(msg)
                                                        if (ok) {
                                                            if (grantId.isNotBlank()) onRecordGrantId(grantId)
                                                            if (rType == "CASH_BONUS") onCreditBonusCash(amt.toDouble()) else onCreditCoins(amt)
                                                            refreshAll()
                                                        }
                                                    }
                                                }
                                            )
                                        } else {
                                            Text("✅ CLAIMED", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Drop Your Own Coin Lifafa for Players:", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = newLifafaAmt, onValueChange = { newLifafaAmt = it.filter(Char::isDigit) }, label = { Text("Coins") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = newLifafaClaims, onValueChange = { newLifafaClaims = it.filter(Char::isDigit) }, label = { Text("Users") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            RoyalBluePillButton(
                                text = if (lifafaBusy) "⏳ CREATING..." else "🧧 DROP COIN LIFAFA",
                                enabled = !lifafaBusy,
                                onClick = {
                                    val tot = (newLifafaAmt.toIntOrNull() ?: 500).coerceAtLeast(50)
                                    val mx = (newLifafaClaims.toIntOrNull() ?: 5).coerceIn(1, 50)
                                    if (tot < mx) {
                                        onShowToast("Total Coins must be at least $mx (1 coin/user)")
                                        return@RoyalBluePillButton
                                    }
                                    if (profile.coins < tot) {
                                        onShowToast("Need ${formatCoins(tot)} 🪙 to drop this Lifafa!")
                                        return@RoyalBluePillButton
                                    }
                                    lifafaBusy = true
                                    dbApi.createLifafaMongo(playerId, profile.name, "COINS", tot, mx, "🧧 Gift from ${profile.name}!") { ok, msg ->
                                        lifafaBusy = false
                                        onShowToast(msg)
                                        if (ok) { onCreditCoins(-tot); refreshAll() }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    EnterpriseHubTab.CLUBS -> {
                        if (myClub != null) {
                            val club = myClub!!
                            ProCard("🏟️ MY CLUB: ${club.emblem} ${club.name} [${club.tag}]") {
                                Text("Weekly Clan War Points: ${club.warPoints} pts • Members: ${club.members.size}/${club.maxMembers}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                                Text("Win any match to earn +50 Clan War Points for your club! Top-3 Clubs split ₹850 Weekly Chest!", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                                club.members.take(8).forEach { m ->
                                    Text("• ${m.playerName} (${m.role}) — ${m.contribution} pts", color = Color.White, fontSize = 11.sp)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("💬 CLUB CHAT:", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                clubMsgs.takeLast(6).forEach { cm ->
                                    Text("${cm.playerName}: ${cm.text}", color = Color(0xFFE2E8F0), fontSize = 11.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(value = clubChatDraft, onValueChange = { clubChatDraft = it }, placeholder = { Text("Club message...") }, singleLine = true, modifier = Modifier.weight(1f))
                                    RoyalGreenPillButton("Send", {
                                        if (clubChatDraft.isNotBlank()) {
                                            val payload = JSONObject().apply {
                                                put("action", "CHAT"); put("clubId", club.clubId); put("playerId", playerId); put("playerName", profile.name); put("text", clubChatDraft.trim())
                                            }
                                            clubChatDraft = ""
                                            dbApi.clubActionMongo(payload) { _, _ -> refreshAll() }
                                        }
                                    })
                                }
                                Text(
                                    "Leave Club",
                                    color = Color(0xFFFCA5A5),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    modifier = Modifier.clickable {
                                        val payload = JSONObject().apply { put("action", "LEAVE"); put("clubId", club.clubId); put("playerId", playerId) }
                                        dbApi.clubActionMongo(payload) { _, msg -> onShowToast(msg); refreshAll() }
                                    }
                                )
                            }
                        } else {
                            ProCard("✨ CREATE YOUR ROYAL CLUB") {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(value = newClubName, onValueChange = { newClubName = it }, label = { Text("Club Name") }, singleLine = true, modifier = Modifier.weight(1.4f))
                                    OutlinedTextField(value = newClubTag, onValueChange = { newClubTag = it.uppercase().take(4) }, label = { Text("TAG") }, singleLine = true, modifier = Modifier.weight(0.6f))
                                }
                                RoyalGreenPillButton("🏟️ CREATE CLUB (FREE)", {
                                    if (newClubName.trim().length < 3) { onShowToast("Enter club name (3+ chars)"); return@RoyalGreenPillButton }
                                    val payload = JSONObject().apply {
                                        put("action", "CREATE"); put("playerId", playerId); put("playerName", profile.name); put("name", newClubName.trim()); put("tag", newClubTag.ifBlank { newClubName.take(4) }); put("emblem", "👑")
                                    }
                                    dbApi.clubActionMongo(payload) { ok, msg -> onShowToast(msg); if (ok) { newClubName = ""; newClubTag = ""; refreshAll() } }
                                }, modifier = Modifier.fillMaxWidth())
                            }
                        }

                        ProCard("🏆 CLAN WAR LEADERBOARD (${clubs.size} CLUBS)") {
                            if (clubs.isEmpty()) {
                                Text("No clubs yet — create the first Royal Club above!", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                            } else {
                                clubs.forEachIndexed { idx, c ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF071333)).padding(9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("#${idx + 1} ${c.emblem} ${c.name} [${c.tag}]", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            Text("${c.warPoints} War Pts • 👥 ${c.members.size}/${c.maxMembers}", color = Color(0xFFBFDBFE), fontSize = 10.sp)
                                        }
                                        if (myClub?.clubId != c.clubId) {
                                            RoyalBluePillButton("JOIN", {
                                                val payload = JSONObject().apply { put("action", "JOIN"); put("clubId", c.clubId); put("playerId", playerId); put("playerName", profile.name) }
                                                dbApi.clubActionMongo(payload) { _, msg -> onShowToast(msg); refreshAll() }
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    EnterpriseHubTab.AFFILIATE -> {
                        ProCard("🤝 LIFETIME PARTNER / AGENT COMMISSION") {
                            Text(
                                "Earn ${affiliate.commissionRatePct}% LIFETIME Commission from house rake EVERY TIME your referred friends play Cash Ludo!",
                                color = Color(0xFFA7F3D0),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StatMini("Commission", "${affiliate.commissionRatePct}%", Modifier.weight(1f))
                                StatMini("Friends", "${affiliate.referredCount}", Modifier.weight(1f))
                                StatMini("Total Earned", RmgWalletMath.formatInr(affiliate.totalEarnedInr), Modifier.weight(1f))
                            }
                            Text("Claimable Commission: ${RmgWalletMath.formatInr(affiliate.claimableInr)}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
                            Text("Your Agent Code: ${affiliate.referralCode.ifBlank { profile.referralCode }}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            RoyalGreenPillButton(
                                text = if (affiliateClaimBusy) "⏳ TRANSFERRING..." else "💸 TRANSFER TO WITHDRAWABLE WINNINGS",
                                enabled = !affiliateClaimBusy && affiliate.claimableInr >= 1.0,
                                onClick = {
                                    affiliateClaimBusy = true
                                    dbApi.claimAffiliateCommissionMongo(playerId) { ok, msg, amt ->
                                        affiliateClaimBusy = false
                                        onShowToast(msg)
                                        if (ok && amt > 0) {
                                            onCreditWinningsCash(amt)
                                            refreshAll()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (affiliate.recentLogs.isNotEmpty()) {
                                Text("Recent Commission Credits:", color = Color(0xFF93C5FD), fontWeight = FontWeight.Black, fontSize = 11.sp)
                                affiliate.recentLogs.take(6).forEach { log ->
                                    Text("• $log", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    EnterpriseHubTab.LIMITS -> {
                        ProCard("🛡️ RESPONSIBLE GAMING & COMPLIANCE") {
                            Text(
                                "Set a voluntary Daily Deposit Cap to stay in full control of your spending. Leave 0 for no cap.",
                                color = Color(0xFFBFDBFE),
                                fontSize = 12.sp
                            )
                            Text(
                                "Current Daily Cap: ${if (profile.dailyDepositLimitInr > 0) "₹${profile.dailyDepositLimitInr}/day" else "No Cap"}",
                                color = LudoPalette.GoldText,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = dailyLimitDraft,
                                onValueChange = { dailyLimitDraft = it.filter(Char::isDigit).take(6) },
                                label = { Text("Daily Deposit Cap in ₹ (0 = Disable)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            RoyalGreenPillButton("💾 SAVE DAILY DEPOSIT CAP", {
                                val cap = dailyLimitDraft.toIntOrNull() ?: 0
                                onUpdateDailyDepositLimit(cap)
                                onShowToast(if (cap > 0) "🛡️ Daily Deposit Cap set to ₹$cap" else "🛡️ Daily Deposit Cap removed")
                            }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "🧾 Tax / TDS Policy: ${if (adminConfig.tdsEnabled) "Auto ${adminConfig.tdsPercent}% TDS receipt enabled on Withdrawals." else "0% TDS currently configured by Admin."}",
                                color = Color(0xFFA7F3D0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Interactive Finger-Scratch Card Canvas Modal!
        val cardToScratch = activeScratchCard
        if (cardToScratch != null) {
            var scratchPoints by remember(cardToScratch.cardId) { mutableStateOf<List<Offset>>(emptyList()) }
            var revealed by remember(cardToScratch.cardId) { mutableStateOf(false) }
            var claiming by remember(cardToScratch.cardId) { mutableStateOf(false) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                contentAlignment = Alignment.Center
            ) {
                RoyalModalPanel(
                    title = "🎟️ FINGER-SCRATCH CARD",
                    ribbonRed = false,
                    onClose = if (!claiming) ({ activeScratchCard = null }) else null,
                    modifier = Modifier.padding(20.dp)
                ) {
                    Text(
                        when {
                            revealed -> "🎉 PRIZE UNLOCKED!"
                            claiming -> "⏳ Verifying prize with server..."
                            else -> "Rub your finger over the gold foil to reveal!"
                        },
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    val rewardLabel = when (cardToScratch.rewardType) {
                        "CASH_BONUS" -> "💵 ₹${cardToScratch.amount} BONUS CASH!"
                        "DIAMONDS" -> "💎 ${cardToScratch.amount} DIAMONDS!"
                        else -> "🪙 ${cardToScratch.amount} COINS!"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF065F46), Color(0xFF064E3B))))
                            .border(3.dp, LudoPalette.GoldGlow, RoundedCornerShape(18.dp))
                            .pointerInput(cardToScratch.cardId) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    if (!revealed && !claiming) {
                                        scratchPoints = scratchPoints + change.position
                                        if (scratchPoints.size >= 18) {
                                            claiming = true
                                            dbApi.claimScratchCardMongo(cardToScratch.cardId, playerId) { ok, rType, amt, grantId ->
                                                claiming = false
                                                if (ok) {
                                                    revealed = true
                                                    if (grantId.isNotBlank()) onRecordGrantId(grantId)
                                                    when (rType) {
                                                        "CASH_BONUS" -> onCreditBonusCash(amt.toDouble())
                                                        "DIAMONDS" -> onCreditDiamonds(amt)
                                                        else -> onCreditCoins(amt)
                                                    }
                                                    onShowToast("🎉 Scratch Reward Credited: $rewardLabel")
                                                    refreshAll()
                                                } else {
                                                    scratchPoints = emptyList()
                                                    onShowToast("⚠️ Claim failed — check internet & scratch again!")
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // Underlying Prize
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🏆", fontSize = 42.sp)
                            Text(rewardLabel, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 20.sp)
                            Text(cardToScratch.reason, color = Color(0xFFA7F3D0), fontSize = 11.sp)
                        }
                        // Scratchable Gold Foil Overlay until server confirms claim!
                        if (!revealed) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFFFACC15), Color(0xFFB45309))))
                                for (i in 1 until scratchPoints.size) {
                                    drawLine(
                                        color = Color(0xFF065F46),
                                        start = scratchPoints[i - 1],
                                        end = scratchPoints[i],
                                        strokeWidth = 42f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                            Text(
                                if (claiming) "⏳ UNLOCKING PRIZE..." else "✨ RUB HERE TO SCRATCH ✨",
                                color = Color(0xFF111827),
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (revealed) {
                        RoyalGreenPillButton("🎉 AWESOME! CLOSE", { activeScratchCard = null }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun ProCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0B1C45))
            .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
        content()
    }
}

@Composable
private fun StatMini(label: String, value: String, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF071333)).padding(vertical = 8.dp)
    ) {
        Text(value, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 14.sp)
        Text(label, color = Color(0xFFBFDBFE), fontSize = 10.sp)
    }
}
