package com.ludocrown.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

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

private fun launchApkInstaller(context: Context, apkFile: File): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        try {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
        } catch (_: Exception) {}
        return "⚠️ Allow 'Install unknown apps' for Ludo Crown, then tap INSTALL APK!"
    }
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        "✅ Installer opened! Tap Install to update Ludo Crown."
    } catch (e: Exception) {
        "❌ Installer error: ${e.message ?: "Unable to launch installer"}"
    }
}

/**
 * 🚀 100% Free Self-Hosted In-App APK Auto-Updater Modal (v8.1.0):
 * - Streams APK directly inside the app with live 0%–100% progress bar & MB counter
 * - Validates APK ZIP header (auto-falls back to browser if URL is a webpage instead of .apk)
 * - Auto-requests Unknown Sources permission on Android 8+ & launches FileProvider Package Installer!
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
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }
    var progressText by remember { mutableStateOf("") }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var statusMsg by remember { mutableStateOf("") }

    val cleanUrl = downloadUrl.ifBlank { "https://github.com/bavjihokam/ludo-crown-android/releases/latest" }.trim()

    fun openInBrowser() {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    fun startInAppDownload() {
        if (downloading) return
        val existing = downloadedApk
        if (existing != null && existing.exists() && existing.length() > 100_000L) {
            statusMsg = launchApkInstaller(context, existing)
            return
        }
        downloading = true
        progressPct = 0
        progressText = "Connecting..."
        statusMsg = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val client = OkHttpClient.Builder()
                        .followRedirects(true)
                        .followSslRedirects(true)
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(60, TimeUnit.SECONDS)
                        .build()
                    val req = Request.Builder().url(cleanUrl).get().build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@withContext Pair<File?, String>(null, "HTTP ${resp.code}")
                        }
                        val ctype = (resp.header("Content-Type") ?: "").lowercase()
                        if (ctype.contains("text/html")) {
                            return@withContext Pair<File?, String>(null, "HTML_PAGE")
                        }
                        val body = resp.body ?: return@withContext Pair<File?, String>(null, "Empty response")
                        val total = body.contentLength()
                        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                        dir.listFiles()?.forEach { it.delete() }
                        val target = File(dir, "LudoCrown-v${latestVersion.replace(Regex("[^0-9A-Za-z._-]"), "")}.apk")
                        val buf = ByteArray(16 * 1024)
                        var copied = 0L
                        var headerChecked = false
                        body.byteStream().use { input ->
                            FileOutputStream(target).use { output ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    if (!headerChecked) {
                                        headerChecked = true
                                        // Valid APK is a ZIP archive starting with 'P' 'K' (0x50 0x4B)
                                        if (n < 2 || buf[0] != 0x50.toByte() || buf[1] != 0x4B.toByte()) {
                                            target.delete()
                                            return@withContext Pair<File?, String>(null, "HTML_PAGE")
                                        }
                                    }
                                    output.write(buf, 0, n)
                                    copied += n
                                    val mbDone = String.format("%.1f", copied / (1024.0 * 1024.0))
                                    if (total > 0) {
                                        val pct = ((copied * 100L) / total).toInt().coerceIn(0, 100)
                                        val mbTot = String.format("%.1f", total / (1024.0 * 1024.0))
                                        withContext(Dispatchers.Main) {
                                            progressPct = pct
                                            progressText = "$mbDone MB / $mbTot MB ($pct%)"
                                        }
                                    } else {
                                        withContext(Dispatchers.Main) {
                                            progressText = "Downloaded $mbDone MB..."
                                        }
                                    }
                                }
                            }
                        }
                        Pair<File?, String>(target, "OK")
                    }
                } catch (e: Exception) {
                    Pair<File?, String>(null, e.message ?: "Download failed")
                }
            }
            downloading = false
            val file = result.first
            val err = result.second
            if (file != null && file.exists()) {
                downloadedApk = file
                progressPct = 100
                statusMsg = launchApkInstaller(context, file)
            } else if (err == "HTML_PAGE") {
                statusMsg = "🌐 Opening release download page in browser..."
                openInBrowser()
            } else {
                statusMsg = "❌ Download failed ($err). Tap 'Open in Browser' below."
            }
        }
    }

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
            onClose = if (forced || downloading) null else onDismiss,
            modifier = Modifier.padding(20.dp)
        ) {
            Text("👑 v$currentVersion → v$latestVersion", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 17.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                releaseNotes.ifBlank { "A newer version of Ludo Crown is available with performance & security upgrades!" },
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )

            if (downloading || progressPct > 0) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF06112E))
                        .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(6.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((progressPct / 100f).coerceIn(0.04f, 1f))
                            .clip(RoundedCornerShape(6.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF22C55E), Color(0xFFFACC15))))
                    )
                }
                if (progressText.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(progressText, color = Color(0xFFBAE6FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (statusMsg.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    statusMsg,
                    color = if (statusMsg.startsWith("❌")) Color(0xFFFCA5A5) else Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(14.dp))
            RoyalGreenPillButton(
                text = when {
                    downloading -> "⏳ DOWNLOADING ($progressPct%)..."
                    downloadedApk != null -> "📦 INSTALL APK NOW"
                    else -> "⬇️ DOWNLOAD & UPDATE NOW"
                },
                enabled = !downloading,
                onClick = { startInAppDownload() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "🌐 Open Download Link in Browser",
                color = Color(0xFF93C5FD),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !downloading) { openInBrowser() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )

            if (!forced && !downloading) {
                Spacer(Modifier.height(6.dp))
                RoyalBluePillButton("Later", onDismiss, modifier = Modifier.fillMaxWidth())
            } else if (forced) {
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
