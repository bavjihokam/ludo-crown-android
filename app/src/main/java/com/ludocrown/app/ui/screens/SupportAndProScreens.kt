package com.ludocrown.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

/**
 * 🎧 Customer Support & Dispute Ticket Desk (MongoDB-backed with live Admin Reply & Refund!)
 */
@Composable
fun SupportCenterScreen(
    profile: PlayerProfile,
    dbApi: CloudDatabaseApi,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val playerId = profile.linkedEmail.ifBlank { profile.name }
    var tickets by remember { mutableStateOf<List<SupportTicketItem>>(emptyList()) }
    var category by remember { mutableStateOf("DEPOSIT") }
    var refCode by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var activeReplyTicketId by remember { mutableStateOf<String?>(null) }
    var replyDraft by remember { mutableStateOf("") }
    var submitBusy by remember { mutableStateOf(false) }

    fun reload() {
        dbApi.fetchSupportTicketsMongo(playerId) { tickets = it }
    }

    LaunchedEffect(playerId) { reload() }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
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
                        OutlinedArcadeText("🎧 HELP & SUPPORT", fontSize = 16.sp, color = LudoPalette.GoldText)
                        Text("24x7 Dispute, UPI & Match Resolution", color = Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                RoyalBluePillButton("🔄 Refresh", { reload() })
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Raise Ticket Form
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0B1C45))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("📩 RAISE NEW SUPPORT TICKET", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("DEPOSIT" to "📥 UPI", "WITHDRAWAL" to "💸 Payout", "MATCH_DISPUTE" to "🎲 Match", "OTHER" to "💬 Other").forEach { (cat, lbl) ->
                            val sel = category == cat
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF13295C))
                                    .border(1.dp, if (sel) Color.White else Color(0xFF334155), RoundedCornerShape(10.dp))
                                    .clickable { category = cat }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(lbl, color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                        }
                    }
                    OutlinedTextField(
                        value = refCode,
                        onValueChange = { refCode = it },
                        label = { Text("UTR Number / Room Code (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Describe your issue clearly...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    RoyalGreenPillButton(
                        text = if (submitBusy) "⏳ SUBMITTING..." else "🚀 SUBMIT SUPPORT TICKET",
                        enabled = !submitBusy,
                        onClick = {
                            if (message.trim().length < 3) {
                                onShowToast("Please describe your issue first!")
                            } else {
                                submitBusy = true
                                dbApi.createSupportTicketMongo(
                                    playerId = playerId,
                                    playerName = profile.name,
                                    category = category,
                                    refCode = refCode.trim(),
                                    subject = "$category Support",
                                    message = message.trim()
                                ) { ok, msg ->
                                    submitBusy = false
                                    onShowToast(msg)
                                    if (ok) {
                                        refCode = ""
                                        message = ""
                                        reload()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // My Tickets List
                Text("📋 MY TICKETS (${tickets.size})", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                if (tickets.isEmpty()) {
                    Text("No tickets raised yet. Need help with UPI or a match? Submit above!", color = Color(0xFFBFDBFE), fontSize = 12.sp)
                } else {
                    tickets.forEach { t ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0A1B42))
                                .border(1.dp, if (t.status == "RESOLVED") Color(0xFF22C55E) else LudoPalette.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${t.ticketId} • ${t.category}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (t.status == "RESOLVED") Color(0xFF15803D) else if (t.status == "REPLIED") Color(0xFF2563EB) else Color(0xFFB91C1C))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) { Text(t.status, color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                            }
                            if (t.refCode.isNotBlank()) {
                                Text("Ref: ${t.refCode}", color = Color(0xFFFDE047), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            t.messages.forEach { m ->
                                val isAdmin = m.sender == "ADMIN"
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isAdmin) Color(0xFF064E3B) else Color(0xFF13295C))
                                        .padding(8.dp)
                                ) {
                                    Text(m.senderName, color = if (isAdmin) Color(0xFF4ADE80) else LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                    Text(m.text, color = Color.White, fontSize = 12.sp)
                                }
                            }
                            if (t.status != "RESOLVED") {
                                if (activeReplyTicketId == t.ticketId) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = replyDraft,
                                            onValueChange = { replyDraft = it },
                                            placeholder = { Text("Add follow-up message...") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        RoyalGreenPillButton("Send", {
                                            if (replyDraft.isNotBlank()) {
                                                dbApi.replySupportTicketMongo(t.ticketId, replyDraft.trim(), playerId) { ok ->
                                                    if (ok) {
                                                        replyDraft = ""
                                                        activeReplyTicketId = null
                                                        reload()
                                                    }
                                                }
                                            }
                                        })
                                    }
                                } else {
                                    Text(
                                        "💬 Reply to this ticket",
                                        color = Color(0xFF60A5FA),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp,
                                        modifier = Modifier.clickable { activeReplyTicketId = t.ticketId }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 🚀 Force / Optional App Auto-Update Modal (Controlled live from Web Super Admin!)
 */
@Composable
fun AppUpdateModal(
    currentVersion: String,
    latestVersion: String,
    releaseNotes: String,
    downloadUrl: String,
    forced: Boolean,
    onOpenSuperAdmin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF030A1C).copy(alpha = 0.94f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = if (forced) "🚀 REQUIRED UPDATE" else "✨ NEW UPDATE AVAILABLE",
            ribbonRed = forced,
            onClose = if (forced) null else onDismiss,
            modifier = Modifier.padding(20.dp)
        ) {
            Text("👑 v$currentVersion → v$latestVersion", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                releaseNotes.ifBlank { "A newer version of Ludo Crown is available with performance & security upgrades!" },
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            RoyalGreenPillButton(
                text = "⬇️ DOWNLOAD & UPDATE NOW",
                onClick = {
                    try {
                        val url = downloadUrl.ifBlank { "https://github.com/bavjihokam/ludo-crown-android/releases/latest" }
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: Exception) {
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (!forced) {
                Spacer(Modifier.height(8.dp))
                RoyalBluePillButton("Later", onDismiss, modifier = Modifier.fillMaxWidth())
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    "🛡️ Super Admin Login",
                    color = Color(0xFF93C5FD),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onOpenSuperAdmin)
                )
            }
        }
    }
}

/**
 * ♻️ Auto-Reconnect / Match Resume Dialog (Never lose Cash or Online Match on Call/Drop!)
 */
@Composable
fun MatchReconnectDialog(
    roomCode: String,
    onResume: () -> Unit,
    onDiscard: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(title = "⚡ RESUME ACTIVE MATCH", ribbonRed = false, modifier = Modifier.padding(22.dp)) {
            Text("🎲♻️", fontSize = 42.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Active match ($roomCode) detected! Reconnect right where you left off with all token positions & scores restored.",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            RoyalGreenPillButton("⚡ RESUME MATCH NOW", onResume, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(
                "✖ Discard & Return to Lobby",
                color = Color(0xFFFCA5A5),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable(onClick = onDiscard)
            )
        }
    }
}
