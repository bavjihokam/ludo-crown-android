package com.ludocrown.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.ludocrown.app.data.AdminLiveConfig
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
 * Deals & Offers 3x3 Store Shelf (NO 1-Tap Free Test Buy exploit — real Play Billing / UPI / Promo Code flow!)
 */
@Composable
fun DealsAndStoreModal(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig = AdminLiveConfig(),
    initialFocusSku: StoreSkuItem? = null,
    @Suppress("UNUSED_PARAMETER") onPurchaseCompleted: (StoreSkuItem) -> Unit = {},
    onRedeemPromoCodeAsync: (String, (String) -> Unit) -> Unit,
    onWatchRewardedAdForCoins: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedPack by remember { mutableStateOf(initialFocusSku) }
    var promoDraft by remember { mutableStateOf("") }
    var promoStatus by remember { mutableStateOf("") }
    var promoBusy by remember { mutableStateOf(false) }

    val dynamicPacks = remember(adminConfig.starterPackInr, adminConfig.crownPassInr, adminConfig.noAdsInr, adminConfig.flashSale50Active) {
        StoreCatalog.allPacks.mapNotNull { item ->
            when (item.skuId) {
                "sku_starter_25" -> item.copy(
                    title = "₹${adminConfig.starterPackInr} STARTER PACK",
                    priceInr = "₹${adminConfig.starterPackInr}"
                )
                "sku_crown_pass_199" -> item.copy(priceInr = "₹${adminConfig.crownPassInr}")
                "sku_no_ads_99" -> item.copy(priceInr = "₹${adminConfig.noAdsInr}")
                "sku_mega_50off" -> if (adminConfig.flashSale50Active) item else null
                else -> item
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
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

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(dynamicPacks) { item ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFF0A1D4D))))
                                .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(12.dp))
                                .clickable { selectedPack = item }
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
                        onValueChange = { promoDraft = it.filter { c -> c.isLetterOrDigit() }.uppercase().take(16) },
                        placeholder = { Text("Promo Code (e.g. KING5000)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    RoyalGreenPillButton(
                        text = if (promoBusy) "..." else "APPLY",
                        enabled = !promoBusy,
                        onClick = {
                            if (promoDraft.isNotBlank() && !promoBusy) {
                                promoBusy = true
                                promoStatus = "Verifying code..."
                                val code = promoDraft.trim()
                                onRedeemPromoCodeAsync(code) { res ->
                                    promoBusy = false
                                    promoStatus = res
                                    if (res.startsWith("🎉")) promoDraft = ""
                                }
                            }
                        }
                    )
                }
                if (promoStatus.isNotEmpty()) {
                    Text(promoStatus, color = LudoPalette.GoldText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(6.dp))
                RoyalBluePillButton(
                    text = if (adminConfig.rewardedAdsEnabled) "🎬 WATCH FREE AD (+${formatCoins(adminConfig.rewardedAdCoinPayout)} 🪙)" else "🎁 CLAIM FREE COINS (+${formatCoins(adminConfig.rewardedAdCoinPayout)} 🪙)",
                    onClick = {
                        onDismiss()
                        onWatchRewardedAdForCoins()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Verified Pack Purchase Info Sheet (1-TAP TEST BUY completely removed!)
        if (selectedPack != null) {
            val item = selectedPack!!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.74f))
                    .clickable { selectedPack = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .background(Color(0xFF0F172A))
                        .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🛒 VERIFIED PACK CHECKOUT", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("${item.emoji} ${item.title}", color = LudoPalette.GoldText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(item.subtitle, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E293B))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pack Price", color = Color(0xFF93C5FD), fontSize = 12.sp)
                            Text(item.priceInr, color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                        Text(
                            "Pay ${item.priceInr} to Official UPI (${adminConfig.adminUpiId}) and share your User Code (${profile.userCode.ifBlank { profile.name }}) via Support or Admin Panel for verified instant activation.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        RoyalBluePillButton("Close", { selectedPack = null }, modifier = Modifier.weight(1f))
                        RoyalGreenPillButton("📋 COPY UPI ID", {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("UPI ID", adminConfig.adminUpiId))
                            promoStatus = "📋 Copied Official UPI: ${adminConfig.adminUpiId}"
                            selectedPack = null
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
    var scopeTab by remember { mutableIntStateOf(2) }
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
        val meRow = RankRow(profile.name, "🇮🇳", "👑", profile.gamesWon, profile.coins, isMe = true)
        val liveRows = liveCloudEntries.map { RankRow(it.name, "🌐", it.avatar, it.wins, it.coins, isMe = it.name.equals(profile.name, true)) }
        // Place current player FIRST before distinctBy so local live stats are NEVER shadowed by a stale entry
        val combined = (listOf(meRow) + liveRows + base).distinctBy { it.name.lowercase() }
        combined.sortedByDescending { it.wins * 1000 + it.coins / 100 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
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
 * Cloud Account Login + Register + Forgot Password + Change Password + Prefs Sync Modal!
 */
@Composable
fun CloudAccountModal(
    profile: PlayerProfile,
    deviceId: String,
    dbApi: CloudDatabaseApi,
    exportSyncCode: () -> String,
    onImportSyncCode: (String) -> Boolean,
    onAuthSuccess: (org.json.JSONObject, String, String, List<String>) -> Unit,
    onTokenRotated: (String) -> Unit,
    onLogoutSwitchAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var authTab by remember { mutableIntStateOf(if (profile.linkedEmail.isBlank()) 1 else 0) } // 0=LOGIN, 1=REGISTER, 2=FORGOT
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
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(0 to "🔑 LOGIN", 1 to "✨ REGISTER", 2 to "🔓 FORGOT").forEach { (idx, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (authTab == idx) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                                .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                .clickable { authTab = idx; msg = "" }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(lbl, color = if (authTab == idx) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (authTab == 1) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(18) },
                        label = { Text("Display Name (e.g. Suresh)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (authTab == 1 || authTab == 2) {
                    OutlinedTextField(
                        value = securityAnswer,
                        onValueChange = { securityAnswer = it },
                        label = { Text(if (authTab == 1) "Recovery Word (for Forgot Password)" else "Your Recovery Word") },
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
                    label = { Text(if (authTab == 2) "New Password / PIN (4+ chars)" else "Password / 4+ Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                RoyalGreenPillButton(
                    text = when {
                        busy -> "⏳ CONNECTING..."
                        authTab == 1 -> "✨ CREATE & LINK ACCOUNT"
                        authTab == 2 -> "🔓 RESET PASSWORD & LOGIN"
                        else -> "🔑 LOGIN & RESTORE WALLET"
                    },
                    onClick = {
                        if (busy) return@RoyalGreenPillButton
                        busy = true
                        msg = ""
                        if (authTab == 2) {
                            dbApi.forgotPasswordMongo(identifier.trim(), securityAnswer.trim(), password.trim()) { ok, respMsg, tok, plObj, gids ->
                                busy = false
                                msg = respMsg
                                if (ok && plObj != null) onAuthSuccess(plObj, tok, respMsg, gids)
                            }
                        } else {
                            // Only pass oldPlayerId if currently in Guest mode!
                            val guestOldId = if (profile.linkedEmail.isBlank()) profile.name else ""
                            dbApi.authAccount(
                                action = if (authTab == 1) "REGISTER" else "LOGIN",
                                identifier = identifier.trim(),
                                password = password.trim(),
                                name = displayName.trim(),
                                deviceId = deviceId,
                                oldPlayerId = guestOldId,
                                profile = profile,
                                securityAnswer = securityAnswer.trim()
                            ) { ok, respMsg, tok, plObj, gids ->
                                busy = false
                                msg = respMsg
                                if (ok && plObj != null) onAuthSuccess(plObj, tok, respMsg, gids)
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
                        if (oldPass.trim().isEmpty()) {
                            msg = "❌ Enter your current password first"
                            return@RoyalBluePillButton
                        }
                        if (newPass.trim().length < 4) {
                            msg = "❌ New password must be at least 4 characters"
                            return@RoyalBluePillButton
                        }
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
                    text = "📋 COPY PREFS & THEME BACKUP CODE",
                    onClick = {
                        val code = exportSyncCode()
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("LudoCrownSync", code))
                        msg = "✅ Preferences Backup Code copied! (Login restores Wallet & Cash)"
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = importCode,
                    onValueChange = { importCode = it },
                    label = { Text("Paste Preferences Backup Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                RoyalBluePillButton(
                    text = "🔄 RESTORE PREFERENCES",
                    onClick = {
                        val ok = onImportSyncCode(importCode.trim())
                        msg = if (ok) "✅ Preferences & Equipped Theme Restored!" else "❌ Invalid Backup Code"
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
