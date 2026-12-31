package com.ludocrown.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Exact Ludo King 7-Tab Inventory Screen (v8.0.0 — Matches Reference Screenshots #3-#19):
 * - 4-column grid for Dice, Token, Emoji, Avatar, Frame, Voice Note
 * - 3-column tall mini-board preview cards for Themes
 * - Lucky Color Dice bundle banner + Male/Female Voice Note radio selector
 * - User's own Gallery Photo / Avatar shown in the Avatar tab icon!
 */
@Composable
fun InventoryTabScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig = AdminLiveConfig(),
    initialCategory: InventoryCategory = InventoryCategory.DICE,
    sound: SoundEngine,
    onBuyOrEquip: (InventoryCategory, String, Int) -> Boolean,
    onToggleVoiceGender: (String) -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedCat by remember(initialCategory) { mutableStateOf(initialCategory) }
    var previewDiceId by remember { mutableStateOf<String?>(null) }
    var previewDiceVal by remember { mutableIntStateOf(6) }
    var previewDiceRot by remember { mutableFloatStateOf(0f) }

    val vipDisc = if (profile.kingPassActive) 15 else 0
    val totalDisc = (vipDisc + adminConfig.globalStoreDiscountPercent).coerceAtMost(85)
    fun discountedPrice(basePrice: Int): Int = basePrice * (100 - totalDisc) / 100

    val userAvatar = GameCatalog.avatars.firstOrNull { it.id == profile.equippedAvatarId } ?: GameCatalog.avatars.first()

    Column(modifier = Modifier.fillMaxSize()) {
        // 7 Category Icon Tabs (Matching Ludo King exact icon strip!)
        val catTabs = listOf(
            InventoryCategory.DICE to "🎲",
            InventoryCategory.TOKENS to "📍",
            InventoryCategory.EMOJIS to "😎",
            InventoryCategory.THEMES to "📱",
            InventoryCategory.AVATARS to "USER",
            InventoryCategory.FRAMES to "⬜",
            InventoryCategory.CHAT to "🔊"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E2C6C))
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            catTabs.forEach { (cat, icon) ->
                val active = cat == selectedCat
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                        .background(
                            if (active) Brush.verticalGradient(listOf(Color(0xFF60A5FA), Color(0xFF93C5FD)))
                            else Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF13337A)))
                        )
                        .border(
                            1.5.dp,
                            if (active) Color.White else Color(0xFF3B82F6),
                            RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                        )
                        .clickable {
                            sound.playButtonClick()
                            selectedCat = cat
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (icon == "USER") {
                        ProfileAvatarImage(
                            avatarImagePath = profile.avatarImagePath,
                            fallbackEmoji = userAvatar.emoji,
                            bgHex = userAvatar.bgHex,
                            emojiSize = 18.sp,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, LudoPalette.GoldGlow, RoundedCornerShape(6.dp))
                        )
                    } else {
                        Text(icon, fontSize = 20.sp)
                    }
                }
            }
        }

        // Light Blue Strip + Crimson Ribbon Category Title (Exact Ludo King!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF60A5FA).copy(alpha = 0.72f))
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                    .border(1.5.dp, Color(0xFFFCA5A5), RoundedCornerShape(6.dp))
                    .padding(horizontal = 32.dp, vertical = 3.dp)
            ) {
                val ribbonLabel = when (selectedCat) {
                    InventoryCategory.DICE -> "Dice"
                    InventoryCategory.TOKENS -> "Token"
                    InventoryCategory.EMOJIS -> "Emoji"
                    InventoryCategory.THEMES -> "Themes"
                    InventoryCategory.AVATARS -> "Avatar"
                    InventoryCategory.FRAMES -> "Frame"
                    InventoryCategory.CHAT -> "Voice Note"
                }
                OutlinedArcadeText(ribbonLabel, fontSize = 15.sp, color = Color.White)
            }
        }

        // Dark Subtitle Strip (or Male/Female Radio Bar for Voice Note!)
        if (selectedCat == InventoryCategory.CHAT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F242D))
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Male", "Female").forEach { gender ->
                    val sel = profile.voiceGender.equals(gender, true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(horizontal = 18.dp)
                            .clickable {
                                sound.playButtonClick()
                                onToggleVoiceGender(gender)
                                onShowMessage("🔊 Voice Note set to $gender")
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (sel) Color(0xFFFACC15) else Color(0xFF1E3A8A))
                                .border(2.dp, LudoPalette.GoldBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (sel) Text("✓", color = Color(0xFF451A03), fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(gender, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                }
            }
        } else {
            val subText = when (selectedCat) {
                InventoryCategory.DICE -> "Dice is available with default theme"
                InventoryCategory.TOKENS -> "Token is available with default theme"
                InventoryCategory.AVATARS -> "Check claimed Avatars in profile section"
                InventoryCategory.FRAMES -> "Frame is available with default theme"
                InventoryCategory.THEMES -> "Tap TRY to equip any Royal Board Theme"
                else -> "Unlock cosmetics with Free Coins earned in matches"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F242D))
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(subText, color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Category Content Grid
        when (selectedCat) {
            InventoryCategory.DICE -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Lucky Color Dice Hero Bundle Banner (Exact Screenshot #3!)
                    item(span = { GridItemSpan(4) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF6B21A8), Color(0xFF9333EA), Color(0xFF4C1D95))))
                                .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                OutlinedArcadeText("LUCKY COLOR DICE", fontSize = 14.sp, color = LudoPalette.GoldText)
                                Text("BUNDLE OF 7 • Unlock with Free Coins!", color = Color(0xFFFDE68A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text("🎲 🟥 🟩 🟦 🟨 🟪", fontSize = 16.sp)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF581C87))
                                    .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("👑 KING PASS", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 9.sp)
                                Text("15% OFF", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }

                    items(GameCatalog.diceSkins) { skin ->
                        val owned = skin.id in profile.ownedItems || skin.priceCoins == 0
                        val equipped = profile.equippedDiceId == skin.id
                        val isPreviewing = previewDiceId == skin.id
                        val effPrice = discountedPrice(skin.priceCoins)
                        LudoKingGridCard(
                            name = skin.name,
                            owned = owned,
                            equipped = equipped,
                            priceLabel = if (owned) null else "🪙${formatCoins(effPrice)}",
                            showPlayPreview = true,
                            onPlayPreview = {
                                sound.playDiceRoll()
                                scope.launch {
                                    previewDiceId = skin.id
                                    repeat(6) {
                                        previewDiceVal = Random.nextInt(1, 7)
                                        previewDiceRot += 60f
                                        delay(50)
                                    }
                                    previewDiceRot = 0f
                                    delay(500)
                                    if (previewDiceId == skin.id) previewDiceId = null
                                }
                            },
                            onClick = {
                                val ok = onBuyOrEquip(InventoryCategory.DICE, skin.id, skin.priceCoins)
                                if (ok) {
                                    sound.playCoinReward()
                                    onShowMessage(if (owned) "Equipped ${skin.name} Dice!" else "Unlocked & Equipped ${skin.name}!")
                                } else {
                                    onShowMessage("Need ${formatCoins(effPrice)} coins! Play matches or Spin Wheel.")
                                }
                            }
                        ) {
                            DiceFaceCanvas(
                                value = if (isPreviewing) previewDiceVal else 6,
                                skin = skin,
                                sizeDp = 46.dp,
                                rotationDeg = if (isPreviewing) previewDiceRot else 0f
                            )
                        }
                    }
                }
            }

            InventoryCategory.TOKENS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.tokenSkins) { skin ->
                        val owned = skin.id in profile.ownedItems || skin.priceCoins == 0
                        val equipped = profile.equippedTokenId == skin.id
                        val effPrice = discountedPrice(skin.priceCoins)
                        LudoKingGridCard(
                            name = skin.name.uppercase(),
                            owned = owned,
                            equipped = equipped,
                            priceLabel = if (owned) null else "🪙${formatCoins(effPrice)}",
                            onClick = {
                                val ok = onBuyOrEquip(InventoryCategory.TOKENS, skin.id, skin.priceCoins)
                                if (ok) {
                                    sound.playCoinReward()
                                    onShowMessage(if (owned) "Equipped ${skin.name}!" else "Unlocked ${skin.name}!")
                                } else onShowMessage("Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Canvas(modifier = Modifier.size(46.dp)) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                drawCircle(Color(0xFF0EA5E9), radius = size.minDimension * 0.38f, center = c)
                                drawCircle(Color.White, radius = size.minDimension * 0.24f, center = c)
                                drawCircle(Color(0xFF1D4ED8), radius = size.minDimension * 0.14f, center = c)
                            }
                        }
                    }
                }
            }

            InventoryCategory.EMOJIS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.emojis) { em ->
                        val owned = em.id in profile.ownedItems || em.priceCoins == 0
                        val effPrice = discountedPrice(em.priceCoins)
                        LudoKingGridCard(
                            name = em.name.uppercase(),
                            owned = owned,
                            equipped = owned,
                            priceLabel = if (owned) null else "🪙${formatCoins(effPrice)}",
                            showPlayPreview = true,
                            onPlayPreview = {
                                sound.playEmojiPop()
                                onShowMessage("${em.emoji} ${em.name}")
                            },
                            onClick = {
                                if (owned) {
                                    sound.playEmojiPop()
                                    onShowMessage("${em.emoji} Ready in match chat!")
                                } else {
                                    val ok = onBuyOrEquip(InventoryCategory.EMOJIS, em.id, em.priceCoins)
                                    if (ok) {
                                        sound.playCoinReward()
                                        onShowMessage("Unlocked ${em.emoji} ${em.name}!")
                                    } else onShowMessage("Need ${formatCoins(effPrice)} coins!")
                                }
                            }
                        ) {
                            Text(em.emoji, fontSize = 36.sp)
                        }
                    }
                }
            }

            InventoryCategory.THEMES -> {
                // Exact Ludo King 3-Column Tall Vertical Board Theme Cards (Screenshot #7!)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.boardThemes) { theme ->
                        val owned = theme.id in profile.ownedItems || theme.priceCoins == 0
                        val equipped = profile.equippedThemeId == theme.id
                        val effPrice = discountedPrice(theme.priceCoins)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                val ok = onBuyOrEquip(InventoryCategory.THEMES, theme.id, theme.priceCoins)
                                if (ok) {
                                    sound.playCoinReward()
                                    onShowMessage(if (owned) "Applied ${theme.name} Theme!" else "Unlocked ${theme.name} Theme!")
                                } else onShowMessage("Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Text(
                                theme.name.uppercase(),
                                color = LudoPalette.GoldText,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(theme.boardBg))
                                    .border(
                                        if (equipped) 2.5.dp else 1.5.dp,
                                        if (equipped) Color(0xFF4ADE80) else LudoPalette.GoldBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(6.dp)
                            ) {
                                // Mini 4-Quadrant Ludo Board Preview
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val qW = w * 0.40f
                                    val qH = h * 0.40f
                                    drawRect(Color(0xFFDC2626), Offset(0f, 0f), Size(qW, qH))
                                    drawRect(Color(0xFF16A34A), Offset(w - qW, 0f), Size(qW, qH))
                                    drawRect(Color(0xFF2563EB), Offset(0f, h - qH), Size(qW, qH))
                                    drawRect(Color(0xFFEAB308), Offset(w - qW, h - qH), Size(qW, qH))
                                    drawRect(Color(theme.cellTint), Offset(qW, qH), Size(w - 2 * qW, h - 2 * qH))
                                    drawRect(Color(theme.accentGold), Offset(0f, 0f), Size(w, h), style = Stroke(width = 3f))
                                }
                                if (!owned) {
                                    Text("🔒", fontSize = 14.sp, modifier = Modifier.align(Alignment.TopEnd))
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            if (equipped) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF16A34A))
                                        .border(1.5.dp, Color.White, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) { Text("✓", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp) }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.9f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                                        .border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (owned) "TRY" else "🪙${formatCoins(effPrice)}",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            InventoryCategory.AVATARS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.avatars) { av ->
                        val owned = av.id in profile.ownedItems || av.priceCoins == 0
                        val equipped = profile.equippedAvatarId == av.id && profile.avatarImagePath.isBlank()
                        val effPrice = discountedPrice(av.priceCoins)
                        LudoKingGridCard(
                            name = av.name,
                            owned = owned,
                            equipped = equipped,
                            priceLabel = if (owned) null else "🪙${formatCoins(effPrice)}",
                            onClick = {
                                val ok = onBuyOrEquip(InventoryCategory.AVATARS, av.id, av.priceCoins)
                                if (ok) {
                                    sound.playCoinReward()
                                    onShowMessage(if (owned) "Equipped ${av.name}!" else "Unlocked ${av.name}!")
                                } else onShowMessage("Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brush.verticalGradient(listOf(Color(av.bgHex), Color(av.bgHex).copy(alpha = 0.6f))))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) { Text(av.emoji, fontSize = 30.sp) }
                        }
                    }
                }
            }

            InventoryCategory.FRAMES -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.frames) { fr ->
                        val owned = fr.id in profile.ownedItems || fr.priceCoins == 0
                        val equipped = profile.equippedFrameId == fr.id
                        val effPrice = discountedPrice(fr.priceCoins)
                        LudoKingGridCard(
                            name = fr.name,
                            owned = owned,
                            equipped = equipped,
                            priceLabel = if (owned) null else "🪙${formatCoins(effPrice)}",
                            onClick = {
                                val ok = onBuyOrEquip(InventoryCategory.FRAMES, fr.id, fr.priceCoins)
                                if (ok) {
                                    sound.playCoinReward()
                                    onShowMessage(if (owned) "Equipped ${fr.name} Frame!" else "Unlocked ${fr.name} Frame!")
                                } else onShowMessage("Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1E3A8A))
                                    .border(4.dp, Brush.linearGradient(listOf(Color(fr.borderHex), Color(fr.glowHex))), RoundedCornerShape(6.dp))
                            )
                        }
                    }
                }
            }

            InventoryCategory.CHAT -> {
                val voicePacks = listOf(
                    Triple("c_gl", "DEFAULT", "🔊"),
                    Triple("c_rematch", "BOLLYWOOD", "🎬"),
                    Triple("c_king", "HINDI", "हिन्दी"),
                    Triple("c_gg", "HOLIDAY", "🔔")
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(voicePacks) { (id, title, icon) ->
                        val item = GameCatalog.quickChats.firstOrNull { it.id == id }
                        val price = item?.priceCoins ?: 0
                        val owned = id in profile.ownedItems || price == 0
                        val effPrice = discountedPrice(price)
                        LudoKingGridCard(
                            name = title,
                            owned = owned,
                            equipped = owned,
                            priceLabel = if (owned) null else "🪙${formatCoins(effPrice)}",
                            onClick = {
                                if (owned) {
                                    sound.playButtonClick()
                                    onShowMessage("🔊 $title (${profile.voiceGender}) Voice Pack active!")
                                } else {
                                    val ok = onBuyOrEquip(InventoryCategory.CHAT, id, price)
                                    if (ok) {
                                        sound.playCoinReward()
                                        onShowMessage("Unlocked $title Voice Pack!")
                                    } else onShowMessage("Need ${formatCoins(effPrice)} coins!")
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2563EB))
                                    .border(1.5.dp, Color(0xFF93C5FD), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(icon, color = Color.White, fontWeight = FontWeight.Black, fontSize = if (icon == "हिन्दी") 13.sp else 24.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LudoKingGridCard(
    name: String,
    owned: Boolean,
    equipped: Boolean,
    priceLabel: String?,
    showPlayPreview: Boolean = false,
    onPlayPreview: () -> Unit = {},
    onClick: () -> Unit,
    previewContent: @Composable BoxScope.() -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF102A6B))))
                .border(
                    if (equipped) 2.2.dp else 1.5.dp,
                    if (equipped) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                    RoundedCornerShape(10.dp)
                )
                .padding(4.dp)
        ) {
            Text(
                text = name,
                color = LudoPalette.GoldText,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 2.dp)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 12.dp),
                contentAlignment = Alignment.Center,
                content = previewContent
            )

            if (showPlayPreview) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 12.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A1D4D))
                        .border(1.dp, Color.White, CircleShape)
                        .clickable(onClick = onPlayPreview),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Preview", tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }

            if (!owned) {
                Text("🔒", fontSize = 12.sp, modifier = Modifier.align(Alignment.TopEnd))
            }
        }

        Spacer(Modifier.height(4.dp))

        when {
            equipped -> Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF16A34A))
                    .border(1.5.dp, Color.White, RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center
            ) { Text("✓", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }

            priceLabel != null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)))
                    .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(priceLabel, color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.5.sp, maxLines = 1)
            }

            else -> Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF0A1D4D))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(5.dp))
            )
        }
    }
}
