package com.ludocrown.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.data.WeeklyLeaderboardEntry
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.LiveLeaderboardEntry
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

data class StoreSkuItem(
    val skuId: String,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val priceInr: String,
    val coinsGrant: Int = 0,
    val diamondsGrant: Int = 0,
    val grantNoAds: Boolean = false,
    val grantKingPass: Boolean = false,
    val grantSpins: Int = 0,
    val badge: String = ""
)

object StoreCatalog {
    val starterPack = StoreSkuItem(
        skuId = "sku_starter_25",
        title = "₹25 STARTER PACK",
        subtitle = "10,000 🪙 + 100 💎 + 3 Free Spins",
        emoji = "🎁",
        priceInr = "₹25",
        coinsGrant = 10000,
        diamondsGrant = 100,
        grantSpins = 3,
        badge = "80% OFF"
    )

    val kingPass = StoreSkuItem(
        skuId = "sku_crown_pass_199",
        title = "CROWN PASS VIP",
        subtitle = "No Ads + 15% Discount + +15,000 🪙 + 200 💎 + Crown Badge",
        emoji = "👑",
        priceInr = "₹199",
        coinsGrant = 15000,
        diamondsGrant = 200,
        grantNoAds = true,
        grantKingPass = true,
        grantSpins = 5,
        badge = "VIP"
    )

    val allPacks = listOf(
        starterPack,
        StoreSkuItem("sku_coins_99", "50,000 COINS", "Mega Coin Bag", "💰", "₹99", coinsGrant = 50000, badge = "POPULAR"),
        StoreSkuItem("sku_coins_299", "2,00,000 COINS", "Royal Treasury", "🪙", "₹299", coinsGrant = 200000, badge = "BEST VALUE"),
        StoreSkuItem("sku_diamonds_49", "250 DIAMONDS", "For Re-Rolls & Shields", "💎", "₹49", diamondsGrant = 250),
        StoreSkuItem("sku_diamonds_249", "1,500 DIAMONDS", "Diamond Chalice", "💠", "₹249", diamondsGrant = 1500, badge = "HOT"),
        StoreSkuItem("sku_no_ads_99", "NO ADS FOREVER", "Remove Banner & Interstitial Ads", "🚫", "₹99", grantNoAds = true, badge = "LIFETIME"),
        kingPass,
        StoreSkuItem("sku_spin_79", "10 LUCKY SPINS", "10x Instant Fortune Wheel", "🎡", "₹79", grantSpins = 10),
        StoreSkuItem("sku_mega_50off", "50% OFF FLASH", "1,00,000 🪙 + 500 💎 + No Ads", "🔥", "₹149", coinsGrant = 100000, diamondsGrant = 500, grantNoAds = true, badge = "50% OFF")
    )
}

/**
 * Exact Ludo King "Deals & Offers" 3x3 Store Shelf (`15_online.png`) + Play Billing Sandbox Checkout Sheet!
 * NOTE: Uses Google Play Billing Sandbox Simulation (₹0 real money charged during testing;
 * ready to wire `BillingClient` SKU IDs on Play Console release).
 */
@Composable
fun DealsAndStoreModal(
    profile: PlayerProfile,
    initialFocusSku: StoreSkuItem? = null,
    onPurchaseCompleted: (StoreSkuItem) -> Unit,
    onRedeemPromoCode: (String) -> String,
    onWatchRewardedAdForCoins: () -> Unit,
    onDismiss: () -> Unit
) {
    var pendingCheckout by remember { mutableStateOf(initialFocusSku) }
    var promoDraft by remember { mutableStateOf("") }
    var promoStatus by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RoyalModalPanel(
                title = "Deals & Offers",
                ribbonRed = true,
                onClose = onDismiss,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🪙 ${formatCoins(profile.coins)}   💎 ${profile.diamonds}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    if (profile.kingPassActive) {
                        Text("👑 VIP ACTIVE", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                    } else if (profile.noAds) {
                        Text("🚫 NO ADS", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))

                // 3x3 Shelf Grid matching Ludo King's Deals & Offers (`15_online.png`)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(StoreCatalog.allPacks) { item ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF0A1D4D))))
                                .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(12.dp))
                                .clickable { pendingCheckout = item }
                                .padding(6.dp)
                        ) {
                            if (item.badge.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xFFDC2626))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(item.badge, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            } else {
                                Spacer(Modifier.height(14.dp))
                            }
                            Text(item.emoji, fontSize = 30.sp, modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                item.title,
                                color = LudoPalette.GoldText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(item.priceInr, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = promoDraft,
                        onValueChange = { promoDraft = it.uppercase().take(14) },
                        placeholder = { Text("Promo Code (e.g. KING5000)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    RoyalGreenPillButton("APPLY", {
                        if (promoDraft.isNotBlank()) {
                            promoStatus = onRedeemPromoCode(promoDraft)
                            promoDraft = ""
                        }
                    })
                }
                if (promoStatus.isNotEmpty()) {
                    Text(promoStatus, color = LudoPalette.GoldText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(6.dp))
                RoyalBluePillButton(
                    text = "🎬 WATCH FREE AD (+1,000 🪙)",
                    onClick = {
                        onDismiss()
                        onWatchRewardedAdForCoins()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Google Play Billing Sandbox Checkout Confirmation Sheet (₹0 Real Money Charged!)
        if (pendingCheckout != null) {
            val item = pendingCheckout!!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .background(Color(0xFF0F172A))
                        .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Google Play • Billing Test Card", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("${item.emoji} ${item.title}", color = LudoPalette.GoldText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(item.subtitle, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E293B))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("SKU: ${item.skuId}", color = Color(0xFF93C5FD), fontSize = 11.sp)
                        Text("${item.priceInr} (Sandbox ₹0)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        RoyalBluePillButton("Cancel", { pendingCheckout = null }, modifier = Modifier.weight(1f))
                        RoyalGreenPillButton("1-TAP TEST BUY", {
                            onPurchaseCompleted(item)
                            pendingCheckout = null
                        }, modifier = Modifier.weight(1.3f))
                    }
                }
            }
        }
    }
}

/**
 * Global / Country (India 🇮🇳) / Weekly Leaderboard Modal!
 */
@Composable
fun LeaderboardModal(
    profile: PlayerProfile,
    liveCloudEntries: List<LiveLeaderboardEntry> = emptyList(),
    dbApi: CloudDatabaseApi,
    onDismiss: () -> Unit
) {
    val myPlayerId = profile.linkedEmail.ifBlank { profile.name }
    var scopeTab by remember { mutableIntStateOf(2) } // Default to Weekly Cash Prizes!
    var weeklyEntries by remember { mutableStateOf<List<WeeklyLeaderboardEntry>>(emptyList()) }
    var myVipTier by remember { mutableStateOf(profile.vipTier) }
    var myCashbackPct by remember { mutableIntStateOf(profile.vipCashbackPct) }

    LaunchedEffect(myPlayerId) {
        dbApi.fetchWeeklyLeaderboardMongo(myPlayerId) { list, tier, pct, _ ->
            weeklyEntries = list
            myVipTier = tier
            myCashbackPct = pct
        }
    }

    data class RankRow(val name: String, val flag: String, val avatar: String, val wins: Int, val coins: Int, val isMe: Boolean = false)

    val rows = remember(scopeTab, profile.gamesWon, profile.coins, profile.name, liveCloudEntries) {
        val base = when (scopeTab) {
            0 -> listOf(
                RankRow("Emperor_Raj", "🇮🇳", "🤴", 412, 985000),
                RankRow("Queen_Sofia", "🇺🇸", "👸", 389, 870000),
                RankRow("Sultan_Ali", "🇦🇪", "🦁", 345, 760000),
                RankRow("Aarav_Pro99", "🇮🇳", "😎", 290, 610000),
                RankRow("Sakura_Ace", "🇯🇵", "🥷", 244, 520000),
                RankRow("Vikram_King", "🇮🇳", "🐯", 198, 415000)
            )
            1 -> listOf(
                RankRow("Emperor_Raj", "🇮🇳", "🤴", 412, 985000),
                RankRow("Aarav_Pro99", "🇮🇳", "😎", 290, 610000),
                RankRow("Vikram_King", "🇮🇳", "🐯", 198, 415000),
                RankRow("Priya_Royal", "🇮🇳", "👸", 164, 340000),
                RankRow("Kabir_Boss", "🇮🇳", "🐉", 132, 265000),
                RankRow("Neha_Star", "🇮🇳", "🦁", 95, 180000)
            )
            else -> listOf(
                RankRow("Priya_Royal", "🇮🇳", "👸", 34, 92000),
                RankRow("Kabir_Boss", "🇮🇳", "🐉", 29, 78500),
                RankRow("Rohan_X", "🇮🇳", "😎", 24, 61000),
                RankRow("Meera_Queen", "🇮🇳", "👸", 19, 44000)
            )
        }
        val liveRows = liveCloudEntries.map { RankRow(it.name, "🌐", it.avatar, it.wins, it.coins, isMe = it.name == profile.name) }
        val combined = (base + liveRows + RankRow(profile.name, "🇮🇳", "👑", profile.gamesWon, profile.coins, isMe = true))
            .distinctBy { it.name }
        combined.sortedByDescending { it.wins * 1000 + it.coins / 100 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "🏆 LEADERBOARD",
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier
                .padding(14.dp)
                .fillMaxHeight(0.82f)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("🌍 GLOBAL", "🇮🇳 INDIA", "🏆 WEEKLY ₹").forEachIndexed { idx, label ->
                    val sel = scopeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable { scopeTab = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF3B0764))
                    .border(1.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("👑 VIP TIER: $myVipTier", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                Text("Cashback: $myCashbackPct% on Rake", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
            }
            if (scopeTab == 2) {
                Spacer(Modifier.height(6.dp))
                Text("💰 Weekly Pool ₹850: 🥇 ₹500 • 🥈 ₹250 • 🥉 ₹100", color = Color(0xFFA7F3D0), fontWeight = FontWeight.Black, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (scopeTab == 2 && weeklyEntries.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(weeklyEntries) { _, w ->
                        val isMe = w.playerId.equals(myPlayerId, true) || w.name.equals(profile.name, true)
                        val medal = when (w.rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "#${w.rank}" }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMe) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                                .border(1.5.dp, if (w.rank <= 3) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(medal, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.width(34.dp))
                                Column {
                                    Text("${w.name}${if (isMe) " (YOU)" else ""}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                    Text("W:${w.weeklyWins} • ${w.vipTier} • 🪙${formatCoins(w.coins)}", color = Color(0xFFBFDBFE), fontSize = 10.sp)
                                }
                            }
                            if (w.prizeInr > 0) {
                                Text("💵 ₹${w.prizeInr}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 13.sp)
                            } else {
                                Text("🪙 ${formatCoins(w.coins)}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(rows) { idx, r ->
                        val rank = idx + 1
                        val medal = when (rank) {
                            1 -> "🥇"
                            2 -> "🥈"
                            3 -> "🥉"
                            else -> "#$rank"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (r.isMe) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                                .border(1.5.dp, if (r.isMe) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(medal, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.width(34.dp))
                                Text(r.avatar, fontSize = 22.sp)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        if (r.isMe) "${r.name} (YOU)" else r.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text("${r.flag}  Wins: ${r.wins}", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                                }
                            }
                            Text("🪙 ${formatCoins(r.coins)}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Cloud Account Login + Sync Code Backup/Restore Modal (Never lose Coins/Level/Inventory!).
 */
@Composable
fun CloudAccountModal(
    profile: PlayerProfile,
    deviceId: String,
    dbApi: CloudDatabaseApi,
    exportSyncCode: () -> String,
    onImportSyncCode: (String) -> Boolean,
    onAuthSuccess: (org.json.JSONObject, String, String) -> Unit,
    onTokenRotated: (String) -> Unit,
    onLogoutSwitchAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isRegister by remember { mutableStateOf(profile.linkedEmail.isBlank()) }
    var identifier by remember { mutableStateOf(profile.linkedEmail) }
    var password by remember { mutableStateOf("") }
    var securityAnswer by remember { mutableStateOf("") }
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf(profile.name) }
    var importCode by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = "🔐 REAL CLOUD ACCOUNT",
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier.padding(16.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (profile.linkedEmail.isNotBlank())
                        "✅ Logged In: ${profile.linkedEmail} • ID: ${profile.userCode.ifBlank { "Synced" }} • VIP: ${profile.vipTier}"
                    else
                        "Guest Mode — Register/Login with Phone or Email + Password so you NEVER lose Coins, ₹ Cash, or Skins!",
                    color = if (profile.linkedEmail.isNotBlank()) Color(0xFF4ADE80) else LudoPalette.GoldText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(false to "🔑 LOGIN", true to "✨ REGISTER / LINK").forEach { (reg, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isRegister == reg) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                                .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                .clickable { isRegister = reg; msg = "" }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(lbl, color = if (isRegister == reg) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (isRegister) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display Name (e.g. Suresh)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = securityAnswer,
                        onValueChange = { securityAnswer = it },
                        label = { Text("Recovery Word (for Forgot Password)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = { Text("Mobile Number or Email ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password / 4+ Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                RoyalGreenPillButton(
                    text = if (busy) "⏳ CONNECTING..." else if (isRegister) "✨ CREATE & LINK ACCOUNT" else "🔑 LOGIN & RESTORE WALLET",
                    onClick = {
                        if (busy) return@RoyalGreenPillButton
                        busy = true
                        msg = ""
                        dbApi.authAccount(
                            action = if (isRegister) "REGISTER" else "LOGIN",
                            identifier = identifier.trim(),
                            password = password.trim(),
                            name = displayName.trim(),
                            deviceId = deviceId,
                            oldPlayerId = profile.linkedEmail.ifBlank { profile.name },
                            profile = profile,
                            securityAnswer = securityAnswer.trim()
                        ) { ok, respMsg, tok, plObj ->
                            busy = false
                            msg = respMsg
                            if (ok && plObj != null) {
                                onAuthSuccess(plObj, tok, respMsg)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (profile.linkedEmail.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text("🔐 CHANGE PASSWORD", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = oldPass,
                            onValueChange = { oldPass = it },
                            label = { Text("Old Pass") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = newPass,
                            onValueChange = { newPass = it },
                            label = { Text("New Pass") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    RoyalBluePillButton("🔑 UPDATE PASSWORD", {
                        dbApi.changePasswordMongo(profile.linkedEmail, oldPass.trim(), newPass.trim()) { ok, rMsg, newTok ->
                            msg = rMsg
                            if (ok) {
                                oldPass = ""
                                newPass = ""
                                if (newTok.isNotBlank()) onTokenRotated(newTok)
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth())
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(Color(0xFFB91C1C))
                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(21.dp))
                        .clickable(onClick = onLogoutSwitchAccount),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🚪 LOGOUT / SWITCH ACCOUNT", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }

                if (msg.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(msg, color = LudoPalette.GoldText, fontSize = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                }

                Spacer(Modifier.height(12.dp))
                RoyalBluePillButton(
                    text = "📋 COPY BACKUP SYNC CODE",
                    onClick = {
                        val code = exportSyncCode()
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("LudoCrownSync", code))
                        msg = "✅ Sync Code copied!"
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = importCode,
                    onValueChange = { importCode = it },
                    label = { Text("Or Paste Sync Code to Restore") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                RoyalBluePillButton(
                    text = "🔄 RESTORE FROM CODE",
                    onClick = {
                        val ok = onImportSyncCode(importCode.trim())
                        msg = if (ok) "✅ Progress Restored!" else "❌ Invalid Sync Code"
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
