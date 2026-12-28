package com.ludocrown.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import com.ludocrown.app.utils.QrCodeEncoder

private enum class WalletTab(val icon: String, val label: String) {
    ADD_CASH("➕", "Add Cash"),
    WITHDRAW("💸", "Withdraw"),
    KYC_REFER("🪪", "KYC & Refer"),
    PASSBOOK("📒", "Passbook")
}

private val UPI_REGEX = Regex("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9]{2,32}$")
private val PAN_REGEX = Regex("^[A-Z]{5}[0-9]{4}[A-Z]$")
private val IFSC_REGEX = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")

/**
 * Full 3-Bucket RMG INR Wallet Screen:
 * - Deposit Balance + Withdrawable Winnings + Bonus Cash
 * - Real Scannable ISO/IEC 18004 UPI QR + GPay/PhonePe/Paytm Deep-Link + Verified 12-Digit UTR Submission
 * - Strict Validation + In-Flight Double-Tap Locks + Daily Deposit Limit Guard
 * - UPI & Bank Withdrawal Requests with Admin Approval Status
 * - PAN / Aadhaar / Bank KYC Verification + Refer & Earn ₹ Bonus
 * - Full INR Passbook Transaction Ledger synced with MongoDB Atlas!
 */
@Composable
fun CashWalletScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    passbook: List<CashTxnItem>,
    myDeposits: List<DepositReqItem>,
    myWithdrawals: List<WithdrawReqItem>,
    onRefreshWallet: () -> Unit,
    onSubmitDeposit: (amountInr: Int, utr: String, upiApp: String, onComplete: (Boolean) -> Unit) -> Unit,
    onSubmitWithdrawal: (amountInr: Int, method: String, upiId: String, bankAcc: String, ifsc: String, holder: String, onComplete: (Boolean) -> Unit) -> Unit,
    onSubmitKyc: (fullName: String, pan: String, aadhaar4: String, upiId: String, bankAcc: String, ifsc: String, onComplete: (Boolean) -> Unit) -> Unit,
    onApplyReferral: (code: String, onComplete: (Boolean) -> Unit) -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(WalletTab.ADD_CASH) }

    // Add Cash Form
    var depositAmtText by remember { mutableStateOf("100") }
    var utrText by remember { mutableStateOf("") }
    var selectedUpiApp by remember { mutableStateOf("PhonePe / GPay") }
    var depositBusy by remember { mutableStateOf(false) }

    // Withdraw Form
    var withdrawAmtText by remember { mutableStateOf("100") }
    var withdrawMethod by remember { mutableStateOf("UPI") } // UPI | BANK
    var withdrawUpi by remember(profile.kycUpiId) { mutableStateOf(profile.kycUpiId.ifBlank { "" }) }
    var withdrawBankAcc by remember { mutableStateOf("") }
    var withdrawIfsc by remember { mutableStateOf("") }
    var withdrawHolder by remember(profile.kycFullName, profile.name) { mutableStateOf(profile.kycFullName.ifBlank { profile.name }) }
    var withdrawBusy by remember { mutableStateOf(false) }

    // KYC & Referral Form
    var kycName by remember(profile.kycFullName) { mutableStateOf(profile.kycFullName) }
    var kycPan by remember(profile.kycPan) { mutableStateOf(profile.kycPan) }
    var kycAadhaar by remember(profile.kycAadhaarLast4) { mutableStateOf(profile.kycAadhaarLast4) }
    var kycUpi by remember(profile.kycUpiId) { mutableStateOf(profile.kycUpiId) }
    var kycBank by remember { mutableStateOf("") }
    var kycIfsc by remember { mutableStateOf("") }
    var kycBusy by remember { mutableStateOf(false) }
    var friendRefCode by remember { mutableStateOf("") }
    var refBusy by remember { mutableStateOf(false) }

    var passbookFilter by remember { mutableStateOf("ALL") }

    LaunchedEffect(Unit) { onRefreshWallet() }

    val inputColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = LudoPalette.GoldGlow,
        unfocusedBorderColor = Color(0xFF3B6FD4),
        focusedLabelColor = LudoPalette.GoldText,
        unfocusedLabelColor = Color(0xFF93C5FD),
        focusedContainerColor = Color(0xFF071333),
        unfocusedContainerColor = Color(0xFF071333)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Frosted Luxury Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(LudoPalette.HeaderTop, LudoPalette.HeaderBottom)))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldBackButton(onClick = onBack)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        OutlinedArcadeText("ROYAL CASH VAULT", fontSize = 17.sp, color = LudoPalette.GoldGlow)
                        Text("100% Verified UPI • MongoDB Atlas Synced", color = Color(0xFF4ADE80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                        .border(1.5.dp, Color(0xFFBBF7D0), RoundedCornerShape(12.dp))
                        .clickable { onRefreshWallet(); onShowToast("🔄 Synced ₹ Wallet from MongoDB!") }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text("🔄 Sync", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }

            // Luxury Metallic Emerald-Gold 3-Bucket VIP Vault Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF042F2E), Color(0xFF065F46), Color(0xFF047857), Color(0xFF064E3B))
                        )
                    )
                    .border(
                        2.dp,
                        Brush.horizontalGradient(listOf(LudoPalette.GoldDeep, LudoPalette.GoldGlow, LudoPalette.GoldBorder, LudoPalette.GoldDeep)),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                // Top Glass Specular Reflection Band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent)))
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RoyalRupeeBadge(sizeDp = 18.dp)
                        Text("TOTAL PLAYABLE BALANCE", color = Color(0xFFD1FAE5), fontSize = 10.5.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                    }
                    Spacer(Modifier.height(2.dp))
                    OutlinedArcadeText(RmgWalletMath.formatInr(profile.totalCashInr), fontSize = 30.sp, color = LudoPalette.GoldGlow)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WalletBucketChip("📥 Deposit", RmgWalletMath.formatInr(profile.cashDeposit), Color(0xFF1D4ED8), Modifier.weight(1f))
                        WalletBucketChip("🏆 Winnings", RmgWalletMath.formatInr(profile.cashWinnings), Color(0xFF059669), Modifier.weight(1f))
                        WalletBucketChip("🎁 Bonus", RmgWalletMath.formatInr(profile.cashBonus), Color(0xFFD97706), Modifier.weight(1f))
                    }
                }
            }

            // Sleek Segmented 4-Tab Pill Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF061334))
                    .border(1.dp, LudoPalette.GlassBorderSoft, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WalletTab.entries.forEach { t ->
                    val sel = tab == t
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (sel) Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom))
                                else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            )
                            .border(1.2.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { tab = t }
                            .padding(vertical = 7.dp)
                    ) {
                        Text(t.icon, fontSize = 14.sp)
                        Text(
                            t.label,
                            color = if (sel) Color(0xFF111827) else Color(0xFFBFDBFE),
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Scrollable Tab Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    WalletTab.ADD_CASH -> {
                        val depAmt = depositAmtText.toIntOrNull() ?: 0
                        val qrAmt = depAmt.coerceAtLeast(adminConfig.minDepositInr)
                        val upiUri = "upi://pay?pa=${Uri.encode(adminConfig.adminUpiId)}&pn=${Uri.encode(adminConfig.adminUpiName)}&am=$qrAmt&cu=INR&tn=${Uri.encode("LudoCrown_${profile.name.take(16)}")}"

                        CashCard("➕ ADD REAL MONEY VIA UPI (0% FEE)") {
                            Text(
                                buildString {
                                    append("Min ₹${adminConfig.minDepositInr} • Max ₹${adminConfig.maxDepositInr}")
                                    if (profile.dailyDepositLimitInr > 0) append(" • Safe-Play Cap ₹${profile.dailyDepositLimitInr}/day")
                                },
                                color = Color(0xFFBFDBFE),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(50, 100, 250, 500, 1000).forEach { a ->
                                    val sel = depAmt == a
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) Color(0xFF16A34A) else Color(0xFF071333))
                                            .border(1.5.dp, if (sel) Color.White else LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                                            .clickable { depositAmtText = "$a" }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("₹$a", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                                }
                            }
                            OutlinedTextField(
                                value = depositAmtText,
                                onValueChange = { depositAmtText = it.filter(Char::isDigit).take(6) },
                                label = { Text("Custom Deposit Amount (₹ INR)") },
                                singleLine = true,
                                colors = inputColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // REAL Scannable ISO/IEC 18004 UPI QR + Copy UPI ID + Open UPI App Button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF071333))
                                    .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UpiQrCanvas(payload = upiUri, modifier = Modifier.size(116.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("SCAN WITH ANY UPI APP", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    Text(adminConfig.adminUpiId, color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                    Text(adminConfig.adminUpiName, color = Color(0xFF93C5FD), fontSize = 10.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF1D4ED8))
                                                .clickable {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("UPI ID", adminConfig.adminUpiId))
                                                    onShowToast("📋 Copied UPI ID: ${adminConfig.adminUpiId}")
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                        ) { Text("📋 Copy UPI", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF15803D))
                                                .clickable {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                                    if (intent.resolveActivity(context.packageManager) != null) {
                                                        try {
                                                            context.startActivity(Intent.createChooser(intent, "Pay ₹$qrAmt via UPI"))
                                                        } catch (_: Exception) {
                                                            onShowToast("Copy UPI ID & pay via GPay/PhonePe/Paytm!")
                                                        }
                                                    } else {
                                                        onShowToast("No UPI app detected — Copy UPI ID or scan QR!")
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                        ) { Text("📲 Pay Now", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = utrText,
                                onValueChange = { utrText = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(22) },
                                label = { Text("Enter 12-Digit UPI UTR / Ref No.") },
                                singleLine = true,
                                colors = inputColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            RoyalGreenPillButton(
                                text = if (depositBusy) "⏳ SUBMITTING..." else "✅ SUBMIT ₹$depAmt DEPOSIT (UTR APPROVAL)",
                                enabled = !depositBusy,
                                onClick = {
                                    if (depositBusy) return@RoyalGreenPillButton
                                    val cleanUtr = utrText.trim().uppercase()
                                    when {
                                        depAmt < adminConfig.minDepositInr || depAmt > adminConfig.maxDepositInr ->
                                            onShowToast("Deposit must be ₹${adminConfig.minDepositInr}–₹${adminConfig.maxDepositInr}")
                                        profile.dailyDepositLimitInr > 0 && depAmt > profile.dailyDepositLimitInr ->
                                            onShowToast("🛡️ Blocked by your Safe-Play daily cap of ₹${profile.dailyDepositLimitInr}")
                                        cleanUtr.length !in 12..22 ->
                                            onShowToast("Enter valid 12-digit UTR / Reference number from your UPI app")
                                        else -> {
                                            depositBusy = true
                                            onSubmitDeposit(depAmt, cleanUtr, selectedUpiApp) { ok ->
                                                depositBusy = false
                                                if (ok) utrText = ""
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (myDeposits.isNotEmpty()) {
                            CashCard("📥 MY RECENT DEPOSIT REQUESTS (${myDeposits.size})") {
                                myDeposits.take(8).forEach { d ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF071333))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("₹${d.amountInr.toInt()} • UTR: ${d.utrNumber}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            Text("${d.reqId} • ${d.upiApp}", color = Color(0xFF93C5FD), fontSize = 10.sp)
                                        }
                                        RmgStatusPill(d.status)
                                    }
                                }
                            }
                        }
                    }

                    WalletTab.WITHDRAW -> {
                        val wAmt = withdrawAmtText.toIntOrNull() ?: 0
                        val kycBlocked = adminConfig.kycRequiredForWithdraw && profile.kycStatus != "VERIFIED"

                        CashCard("💸 WITHDRAW WINNINGS TO UPI / BANK") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF064E3B))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Withdrawable Winnings:", color = Color(0xFFA7F3D0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(RmgWalletMath.formatInr(profile.cashWinnings), color = LudoPalette.GoldText, fontSize = 16.sp, fontWeight = FontWeight.Black)
                            }

                            if (kycBlocked) {
                                Text(
                                    "🔒 KYC Verification is required by Admin before withdrawing. Go to KYC tab!",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf("UPI" to "📲 Instant UPI", "BANK" to "🏦 Bank Transfer").forEach { (m, lbl) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (withdrawMethod == m) Color(0xFF1D4ED8) else Color(0xFF071333))
                                            .border(1.5.dp, if (withdrawMethod == m) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(10.dp))
                                            .clickable { withdrawMethod = m }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                                }
                            }

                            OutlinedTextField(
                                value = withdrawAmtText,
                                onValueChange = { withdrawAmtText = it.filter(Char::isDigit).take(6) },
                                label = { Text("Withdraw Amount (₹${adminConfig.minWithdrawInr} – ₹${adminConfig.maxWithdrawInr})") },
                                singleLine = true,
                                colors = inputColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (withdrawMethod == "UPI") {
                                OutlinedTextField(
                                    value = withdrawUpi,
                                    onValueChange = { withdrawUpi = it.trim() },
                                    label = { Text("Your UPI ID (e.g. yourname@ybl / @okaxis)") },
                                    singleLine = true,
                                    colors = inputColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                OutlinedTextField(
                                    value = withdrawHolder,
                                    onValueChange = { withdrawHolder = it },
                                    label = { Text("Account Holder Name") },
                                    singleLine = true,
                                    colors = inputColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = withdrawBankAcc,
                                    onValueChange = { withdrawBankAcc = it.filter(Char::isDigit).take(18) },
                                    label = { Text("Bank Account Number (9–18 digits)") },
                                    singleLine = true,
                                    colors = inputColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = withdrawIfsc,
                                    onValueChange = { withdrawIfsc = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(11) },
                                    label = { Text("IFSC Code (e.g. SBIN0001234)") },
                                    singleLine = true,
                                    colors = inputColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            RoyalGreenPillButton(
                                text = if (withdrawBusy) "⏳ REQUESTING..." else "💸 REQUEST WITHDRAWAL ₹$wAmt",
                                enabled = !kycBlocked && !withdrawBusy,
                                onClick = {
                                    if (withdrawBusy) return@RoyalGreenPillButton
                                    when {
                                        wAmt < adminConfig.minWithdrawInr || wAmt > adminConfig.maxWithdrawInr ->
                                            onShowToast("Amount must be ₹${adminConfig.minWithdrawInr}–₹${adminConfig.maxWithdrawInr}")
                                        profile.cashWinnings < wAmt ->
                                            onShowToast("Insufficient Winnings Balance (Available: ${RmgWalletMath.formatInr(profile.cashWinnings)})")
                                        withdrawMethod == "UPI" && !UPI_REGEX.matches(withdrawUpi.trim()) ->
                                            onShowToast("Enter a valid UPI ID (e.g. name@ybl)")
                                        withdrawMethod == "BANK" && withdrawHolder.trim().length < 3 ->
                                            onShowToast("Enter account holder name")
                                        withdrawMethod == "BANK" && withdrawBankAcc.length !in 9..18 ->
                                            onShowToast("Bank Account must be 9–18 digits")
                                        withdrawMethod == "BANK" && !IFSC_REGEX.matches(withdrawIfsc.trim()) ->
                                            onShowToast("Enter valid 11-char IFSC (e.g. SBIN0001234)")
                                        else -> {
                                            withdrawBusy = true
                                            onSubmitWithdrawal(wAmt, withdrawMethod, withdrawUpi.trim(), withdrawBankAcc, withdrawIfsc.trim(), withdrawHolder.trim()) {
                                                withdrawBusy = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (myWithdrawals.isNotEmpty()) {
                            CashCard("📤 MY WITHDRAWAL REQUESTS (${myWithdrawals.size})") {
                                myWithdrawals.take(8).forEach { w ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF071333))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("₹${w.amountInr.toInt()} → ${if (w.method == "UPI") w.upiId else "Bank ••••${w.bankAccount.takeLast(4)}"}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            Text(if (w.payoutUtr.isNotBlank()) "Paid UTR: ${w.payoutUtr}" else w.reqId, color = Color(0xFF93C5FD), fontSize = 10.sp)
                                        }
                                        RmgStatusPill(w.status)
                                    }
                                }
                            }
                        }
                    }

                    WalletTab.KYC_REFER -> {
                        val kycLocked = profile.kycStatus == "VERIFIED" || profile.kycStatus == "PENDING"
                        CashCard("🪪 KYC VERIFICATION (PAN / AADHAAR / BANK)") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Current KYC Status:", color = Color(0xFFBFDBFE), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                RmgStatusPill(profile.kycStatus)
                            }
                            OutlinedTextField(value = kycName, onValueChange = { kycName = it }, enabled = !kycLocked, label = { Text("Legal Full Name (As on PAN)") }, singleLine = true, colors = inputColors, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = kycPan, onValueChange = { kycPan = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(10) }, enabled = !kycLocked, label = { Text("10-Char PAN Number (e.g. ABCDE1234F)") }, singleLine = true, colors = inputColors, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = kycAadhaar, onValueChange = { kycAadhaar = it.filter(Char::isDigit).take(4) }, enabled = !kycLocked, label = { Text("Aadhaar Last 4 Digits") }, singleLine = true, colors = inputColors, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = kycUpi, onValueChange = { kycUpi = it.trim() }, enabled = !kycLocked, label = { Text("Verified UPI ID") }, singleLine = true, colors = inputColors, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = kycBank, onValueChange = { kycBank = it.filter(Char::isDigit).take(18) }, enabled = !kycLocked, label = { Text("Bank A/C (Optional)") }, singleLine = true, colors = inputColors, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = kycIfsc, onValueChange = { kycIfsc = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(11) }, enabled = !kycLocked, label = { Text("IFSC") }, singleLine = true, colors = inputColors, modifier = Modifier.weight(0.7f))
                            }
                            RoyalGreenPillButton(
                                text = when {
                                    profile.kycStatus == "VERIFIED" -> "✅ KYC VERIFIED"
                                    profile.kycStatus == "PENDING" -> "⏳ KYC UNDER REVIEW"
                                    kycBusy -> "⏳ SUBMITTING..."
                                    else -> "🪪 SUBMIT KYC FOR APPROVAL"
                                },
                                enabled = !kycLocked && !kycBusy,
                                onClick = {
                                    if (kycBusy) return@RoyalGreenPillButton
                                    when {
                                        kycName.trim().length < 3 -> onShowToast("Enter your full legal name")
                                        !PAN_REGEX.matches(kycPan.trim()) -> onShowToast("Invalid PAN format (e.g. ABCDE1234F)")
                                        kycAadhaar.length != 4 -> onShowToast("Enter Aadhaar last 4 digits")
                                        kycUpi.isNotBlank() && !UPI_REGEX.matches(kycUpi.trim()) -> onShowToast("Enter a valid UPI ID (e.g. name@ybl)")
                                        kycIfsc.isNotBlank() && !IFSC_REGEX.matches(kycIfsc.trim()) -> onShowToast("Enter valid 11-char IFSC")
                                        else -> {
                                            kycBusy = true
                                            onSubmitKyc(kycName.trim(), kycPan.trim(), kycAadhaar, kycUpi.trim(), kycBank, kycIfsc.trim()) {
                                                kycBusy = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CashCard("🎁 REFER & EARN ₹${adminConfig.referralBonusInr} CASH BONUS") {
                            Text(
                                "Share your Referral Code with friends! Both you & your friend get ₹${adminConfig.referralBonusInr} Bonus Cash instantly!",
                                color = Color(0xFFBFDBFE),
                                fontSize = 11.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF071333))
                                    .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("YOUR CODE", color = Color(0xFF93C5FD), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    Text(profile.referralCode, color = LudoPalette.GoldText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF15803D))
                                        .clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Referral Code", profile.referralCode))
                                            onShowToast("📋 Copied Referral Code: ${profile.referralCode}")
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) { Text("📋 COPY", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                            }

                            if (profile.referredBy.isBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = friendRefCode,
                                        onValueChange = { friendRefCode = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(14) },
                                        label = { Text("Friend's Code (or CROWNVIP)") },
                                        singleLine = true,
                                        colors = inputColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (refBusy) Color(0xFF475569) else Color(0xFFD97706))
                                            .clickable(enabled = !refBusy) {
                                                if (friendRefCode.length >= 4) {
                                                    refBusy = true
                                                    val code = friendRefCode
                                                    onApplyReferral(code) { ok ->
                                                        refBusy = false
                                                        if (ok) friendRefCode = ""
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 14.dp)
                                    ) { Text(if (refBusy) "..." else "CLAIM", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                                }
                            } else {
                                Text("✅ Referral Applied: ${profile.referredBy}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                    }

                    WalletTab.PASSBOOK -> {
                        CashCard("📒 INR PASSBOOK LEDGER (${passbook.size})") {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf("ALL", "DEPOSIT", "WIN", "WITHDRAW").forEach { f ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (passbookFilter == f) LudoPalette.CardGoldMid else Color(0xFF071333))
                                            .clickable { passbookFilter = f }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(f, color = if (passbookFilter == f) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                    }
                                }
                            }

                            val filtered = passbook.filter { txn ->
                                when (passbookFilter) {
                                    "DEPOSIT" -> txn.type.contains("DEPOSIT") || txn.type.contains("BONUS")
                                    "WIN" -> txn.type.contains("WIN")
                                    "WITHDRAW" -> txn.type.contains("WITHDRAW")
                                    else -> true
                                }
                            }
                            if (filtered.isEmpty()) {
                                Text("No INR transactions in this filter yet.", color = Color(0xFF93C5FD), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp))
                            } else {
                                filtered.take(35).forEach { txn ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF071333))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${txn.type} [${txn.bucket}]", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                            Text(txn.note, color = Color.White, fontSize = 11.sp)
                                            Text(txn.timeLabel, color = Color(0xFF94A3B8), fontSize = 9.sp)
                                        }
                                        val positive = txn.amountInr >= 0
                                        Text(
                                            text = (if (positive) "+" else "-") + RmgWalletMath.formatInr(kotlin.math.abs(txn.amountInr)),
                                            color = if (positive) Color(0xFF4ADE80) else Color(0xFFF87171),
                                            fontWeight = FontWeight.Black,
                                            fontSize = 14.sp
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
}

@Composable
private fun WalletBucketChip(label: String, value: String, bg: Color, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg.copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Text(label, color = Color(0xFFE2E8F0), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun CashCard(title: String, content: @Composable ColumnScope.() -> Unit) {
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
fun RmgStatusPill(status: String) {
    val bg = when (status.uppercase()) {
        "APPROVED", "VERIFIED", "SUCCESS" -> Color(0xFF15803D)
        "REJECTED" -> Color(0xFFDC2626)
        "PENDING" -> Color(0xFFD97706)
        else -> Color(0xFF334155)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(status.uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
    }
}

/**
 * REAL Scannable ISO/IEC 18004 QR Code Canvas (Reed-Solomon ECC-L, scannable by GPay, PhonePe & Paytm!)
 */
@Composable
fun UpiQrCanvas(payload: String, modifier: Modifier = Modifier) {
    val matrix = remember(payload) { QrCodeEncoder.encode(payload) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val n = matrix.size
            if (n <= 0) return@Canvas
            val cell = size.width / n.toFloat()
            for (r in 0 until n) {
                val row = matrix[r]
                for (c in 0 until n) {
                    if (row[c]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}
