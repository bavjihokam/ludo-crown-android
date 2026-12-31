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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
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
 * Deals & Offers Royal Luxury Store (v7.6.0 — Hero Deal + Category Filter + 2-Col Uniform Cards + Styled Promo Bar)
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
    var selectedTab by remember { mutableIntStateOf(0) } // 0=ALL, 1=COINS, 2=GEMS, 3=VIP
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

    val heroPack = remember(dynamicPacks) {
        dynamicPacks.firstOrNull { it.skuId == "sku_mega_50off" } ?: dynamicPacks.firstOrNull()
    }

    val filteredPacks = remember(dynamicPacks, selectedTab, heroPack) {
        when (selectedTab) {
            1 -> dynamicPacks.filter { it.coinsGrant > 0 }
            2 -> dynamicPacks.filter { it.diamondsGrant > 0 || it.grantSpins > 0 }
            3 -> dynamicPacks.filter { it.grantKingPass || it.grantNoAds }
            4 -> emptyList()
            else -> dynamicPacks.filter { it.skuId != heroPack?.skuId }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF060E28), Color(0xFF0B1F4E), Color(0xFF050B1E))
                )
            )
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Royal Store Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF071336).copy(alpha = 0.94f))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.35f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoldBackButton(onClick = onDismiss)
                    Column {
                        OutlinedArcadeText("DEALS & OFFERS", fontSize = 18.sp, color = LudoPalette.GoldText)
                        Text(
                            if (profile.kingPassActive) "👑 Crown VIP Active" else if (profile.noAds) "🚫 Ad-Free Member" else "Official Royal Store",
                            color = Color(0xFF93C5FD),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF102A63))
                            .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("🪙 ${formatCoins(profile.coins)}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1E1B4B))
                            .border(1.dp, Color(0xFF60A5FA), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("💎 ${profile.diamonds}", color = Color(0xFFBAE6FD), fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }

            // Category Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("🔥 ALL", "🪙 COINS", "💎 GEMS", "👑 VIP", "🎟️ CODE").forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (active) Brush.horizontalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom))
                                else Brush.horizontalGradient(listOf(Color(0xFF102454), Color(0xFF0A183D)))
                            )
                            .border(
                                1.5.dp,
                                if (active) Color.White.copy(alpha = 0.9f) else Color(0xFF334155),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            color = if (active) Color(0xFF451A03) else Color(0xFFCBD5E1),
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Smooth Unified Scroll Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Featured Hero Deal Banner (on ALL tab)
                if (selectedTab == 0 && heroPack != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF7C2D12), Color(0xFF991B1B), Color(0xFF4C1D95))
                                )
                            )
                            .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(20.dp))
                            .clickable { selectedPack = heroPack }
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFD97706))))
                                        .border(2.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(heroPack.emoji, fontSize = 32.sp)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFFACC15))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            "⭐ FEATURED • ${heroPack.badge.ifBlank { "HOT DEAL" }}",
                                            color = Color(0xFF451A03),
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp
                                        )
                                    }
                                    OutlinedArcadeText(heroPack.title, fontSize = 16.sp, color = Color.White)
                                    Text(
                                        heroPack.subtitle,
                                        color = Color(0xFFFDE68A),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(heroPack.priceInr, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                            }
                        }
                    }
                }

                // Spacious 2-Column Uniform Luxury Store Cards
                filteredPacks.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            val cardBg = when {
                                item.grantKingPass -> listOf(Color(0xFF581C87), Color(0xFF1E1B4B))
                                item.diamondsGrant > 0 -> listOf(Color(0xFF0E7490), Color(0xFF0C2D48))
                                item.grantNoAds -> listOf(Color(0xFF065F46), Color(0xFF062C24))
                                else -> listOf(Color(0xFF1D4ED8), Color(0xFF0A1D4D))
                            }
                            val badgeColor = when (item.badge) {
                                "VIP" -> Color(0xFF9333EA)
                                "BEST VALUE" -> Color(0xFFD97706)
                                "LIFETIME" -> Color(0xFF059669)
                                else -> Color(0xFFDC2626)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(178.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.verticalGradient(cardBg))
                                    .border(
                                        1.8.dp,
                                        if (item.badge.isNotEmpty()) LudoPalette.GoldBorder else Color(0xFF3B82F6).copy(alpha = 0.6f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .clickable { selectedPack = item }
                                    .padding(10.dp)
                            ) {
                                if (item.badge.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(badgeColor)
                                            .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(item.badge, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .border(1.5.dp, LudoPalette.GoldGlow.copy(alpha = 0.65f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(item.emoji, fontSize = 28.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            item.title,
                                            color = LudoPalette.GoldText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            item.subtitle,
                                            color = Color(0xFFE2E8F0),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 13.sp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                                            .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(item.priceInr, color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // Royal Gift Voucher & Promo Code Redeem Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF172554), Color(0xFF0A1940))))
                        .border(1.8.dp, LudoPalette.GoldBorder, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFD97706))))
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("🎟️", fontSize = 22.sp) }
                        Column {
                            OutlinedArcadeText("REDEEM PROMO CODE", fontSize = 15.sp, color = LudoPalette.GoldText)
                            Text("Enter official voucher code for instant Coins & Diamonds", color = Color(0xFF93C5FD), fontSize = 11.sp)
                        }
                    }

                    fun submitPromoCode(rawCode: String) {
                        val code = rawCode.trim().uppercase()
                        if (code.isBlank() || promoBusy) return
                        promoBusy = true
                        promoDraft = code
                        promoStatus = "⏳ Verifying $code..."
                        onRedeemPromoCodeAsync(code) { res ->
                            promoBusy = false
                            promoStatus = if (res.contains("authentication required", true)) {
                                "❌ Session expired! Please sign in again in Cloud Account to redeem codes."
                            } else res
                            if (res.startsWith("🎉")) promoDraft = ""
                        }
                    }

                    OutlinedTextField(
                        value = promoDraft,
                        onValueChange = { promoDraft = it.filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.uppercase().take(24) },
                        placeholder = { Text("Enter Code (e.g. KING5000)", color = Color(0xFF94A3B8), fontSize = 13.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = LudoPalette.GoldGlow,
                            unfocusedBorderColor = Color(0xFF3B82F6),
                            focusedContainerColor = Color(0xFF06102A),
                            unfocusedContainerColor = Color(0xFF06102A),
                            cursorColor = LudoPalette.GoldGlow
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    RoyalGreenPillButton(
                        text = if (promoBusy) "⏳ REDEEMING..." else "🎁 REDEEM CODE NOW",
                        enabled = !promoBusy && promoDraft.isNotBlank(),
                        onClick = { submitPromoCode(promoDraft) },
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    )

                    if (promoStatus.isNotEmpty()) {
                        val isError = promoStatus.startsWith("❌")
                        val isWait = promoStatus.startsWith("⏳")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isError -> Color(0xFF7F1D1D).copy(alpha = 0.65f)
                                        isWait -> Color(0xFF1E3A8A).copy(alpha = 0.65f)
                                        else -> Color(0xFF14532D).copy(alpha = 0.75f)
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isError -> Color(0xFFF87171)
                                        isWait -> Color(0xFF60A5FA)
                                        else -> Color(0xFF4ADE80)
                                    },
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                promoStatus,
                                color = if (isError) Color(0xFFFECACA) else if (isWait) Color(0xFFBAE6FD) else Color(0xFFBBF7D0),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Active Live Promo Codes — Direct 1-Tap CLAIM!
                    val activePromos = adminConfig.promoCodes.filter { it.active }
                    if (activePromos.isNotEmpty()) {
                        Text("🎁 ACTIVE OFFICIAL CODES (1-TAP CLAIM):", color = Color(0xFFFDE68A), fontSize = 10.sp, fontWeight = FontWeight.Black)
                        activePromos.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (p.redeemedByMe) Color(0xFF062C24) else Color(0xFF071333))
                                    .border(
                                        1.2.dp,
                                        if (p.redeemedByMe) Color(0xFF4ADE80) else LudoPalette.GoldBorder.copy(alpha = 0.75f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !promoBusy) { submitPromoCode(p.code) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(p.code.uppercase(), color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                    Text(
                                        "+${formatCoins(p.rewardCoins)} 🪙  •  +${p.rewardDiamonds} 💎",
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (p.redeemedByMe) Color(0xFF14532D) else Color(0xFF16A34A))
                                        .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        if (p.redeemedByMe) "✅ CLAIMED" else "CLAIM",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Free Coins Ad Banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0F766E))))
                        .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onWatchRewardedAdForCoins()
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Text(if (adminConfig.rewardedAdsEnabled) "🎬" else "🎁", fontSize = 26.sp)
                        Column {
                            Text(
                                if (adminConfig.rewardedAdsEnabled) "WATCH FREE AD" else "CLAIM FREE BONUS",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp
                            )
                            Text(
                                "Instant +${formatCoins(adminConfig.rewardedAdCoinPayout)} Free Coins",
                                color = Color(0xFFFDE68A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFACC15))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("CLAIM", color = Color(0xFF451A03), fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }

                Spacer(Modifier.height(14.dp))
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
