package com.ludocrown.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
 * Exact Ludo King 7-Tab Inventory Screen (`18_inventory.png`):
 * Dice (with live roll preview ▶), Tokens, Emojis, Board Themes, Avatars, Frames, Voice/Chat Packs.
 * 100% Free In-Game Coins — zero paid purchases!
 */
@Composable
fun InventoryTabScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig = AdminLiveConfig(),
    initialCategory: InventoryCategory = InventoryCategory.DICE,
    sound: SoundEngine,
    onBuyOrEquip: (InventoryCategory, String, Int) -> Boolean,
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

    Column(modifier = Modifier.fillMaxSize()) {
        // 7 Category Icon Tabs (Matching `18_inventory.png`!)
        val catIcons = listOf(
            InventoryCategory.DICE to "🎲",
            InventoryCategory.TOKENS to "📍",
            InventoryCategory.EMOJIS to "😎",
            InventoryCategory.THEMES to "🎨",
            InventoryCategory.AVATARS to "🤴",
            InventoryCategory.FRAMES to "🖼️",
            InventoryCategory.CHAT to "🔊"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E2C6C))
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            catIcons.forEach { (cat, icon) ->
                val active = cat == selectedCat
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                        .background(
                            if (active) Brush.verticalGradient(listOf(LudoPalette.NavActiveTop, LudoPalette.NavActiveBottom))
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
                    Text(icon, fontSize = 22.sp)
                }
            }
        }

        // Red Ribbon Category Title Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF60A5FA).copy(alpha = 0.25f))
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(LudoPalette.RibbonRedTop, LudoPalette.RibbonRedBottom)))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 28.dp, vertical = 4.dp)
            ) {
                OutlinedArcadeText(selectedCat.title, fontSize = 15.sp, color = Color.White)
            }
        }

        // Category Content Grid
        when (selectedCat) {
            InventoryCategory.DICE -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.diceSkins) { skin ->
                        val owned = skin.id in profile.ownedItems || skin.priceCoins == 0
                        val equipped = profile.equippedDiceId == skin.id
                        val isPreviewing = previewDiceId == skin.id
                        val effPrice = discountedPrice(skin.priceCoins)
                        InventoryItemCard(
                            name = skin.name,
                            owned = owned,
                            equipped = equipped,
                            priceCoins = effPrice,
                            discountPct = if (!owned && skin.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.DICE, skin.id, skin.priceCoins)
                                if (ok) {
                                    sound.playCoinReward()
                                    onShowMessage(if (owned) "Equipped ${skin.name} Dice!" else "Unlocked & Equipped ${skin.name}!")
                                } else {
                                    onShowMessage("Need ${formatCoins(effPrice)} free coins! Play matches or Spin Wheel.")
                                }
                            },
                            topCornerBadge = {
                                // Animated preview ▶ button just like Ludo King!
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1D4ED8))
                                        .border(1.dp, Color.White, CircleShape)
                                        .clickable {
                                            scope.launch {
                                                previewDiceId = skin.id
                                                sound.playDiceRoll()
                                                repeat(6) { i ->
                                                    previewDiceVal = Random.nextInt(1, 7)
                                                    previewDiceRot = (i + 1) * 60f
                                                    delay(60)
                                                }
                                                previewDiceRot = 0f
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Preview", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        ) {
                            DiceFaceCanvas(
                                value = if (isPreviewing) previewDiceVal else 6,
                                skin = skin,
                                sizeDp = 50.dp,
                                rotationDeg = if (isPreviewing) previewDiceRot else 0f
                            )
                        }
                    }
                }
            }

            InventoryCategory.TOKENS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.tokenSkins) { skin ->
                        val owned = skin.id in profile.ownedItems || skin.priceCoins == 0
                        val equipped = profile.equippedTokenId == skin.id
                        val effPrice = discountedPrice(skin.priceCoins)
                        InventoryItemCard(
                            name = skin.name,
                            owned = owned,
                            equipped = equipped,
                            priceCoins = effPrice,
                            discountPct = if (!owned && skin.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.TOKENS, skin.id, skin.priceCoins)
                                onShowMessage(if (ok) "Equipped ${skin.name}!" else "Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Canvas(modifier = Modifier.size(48.dp)) {
                                drawLudoTokenShape(
                                    center = Offset(size.width / 2f, size.height * 0.6f),
                                    radius = size.minDimension * 0.36f,
                                    color = LudoColor.BLUE,
                                    shapeKey = skin.shapeKey
                                )
                            }
                        }
                    }
                }
            }

            InventoryCategory.THEMES -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.boardThemes) { theme ->
                        val owned = theme.id in profile.ownedItems || theme.priceCoins == 0
                        val equipped = profile.equippedThemeId == theme.id
                        val effPrice = discountedPrice(theme.priceCoins)
                        InventoryItemCard(
                            name = theme.name,
                            owned = owned,
                            equipped = equipped,
                            priceCoins = effPrice,
                            discountPct = if (!owned && theme.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.THEMES, theme.id, theme.priceCoins)
                                onShowMessage(if (ok) "Theme ${theme.name} applied!" else "Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(theme.boardBg))
                                    .border(2.5.dp, Color(theme.accentGold), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("⊞", fontSize = 28.sp, color = Color(theme.accentGold))
                            }
                        }
                    }
                }
            }

            InventoryCategory.AVATARS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.avatars) { av ->
                        val owned = av.id in profile.ownedItems || av.priceCoins == 0
                        val equipped = profile.equippedAvatarId == av.id
                        val effPrice = discountedPrice(av.priceCoins)
                        InventoryItemCard(
                            name = av.name,
                            owned = owned,
                            equipped = equipped,
                            priceCoins = effPrice,
                            discountPct = if (!owned && av.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.AVATARS, av.id, av.priceCoins)
                                onShowMessage(if (ok) "Avatar updated!" else "Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(Color(av.bgHex))
                                    .border(2.dp, LudoPalette.GoldBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(av.emoji, fontSize = 28.sp)
                            }
                        }
                    }
                }
            }

            InventoryCategory.FRAMES -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.frames) { fr ->
                        val owned = fr.id in profile.ownedItems || fr.priceCoins == 0
                        val equipped = profile.equippedFrameId == fr.id
                        val effPrice = discountedPrice(fr.priceCoins)
                        InventoryItemCard(
                            name = fr.name,
                            owned = owned,
                            equipped = equipped,
                            priceCoins = effPrice,
                            discountPct = if (!owned && fr.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.FRAMES, fr.id, fr.priceCoins)
                                onShowMessage(if (ok) "Frame equipped!" else "Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0A1D4D))
                                    .border(4.dp, Color(fr.borderHex), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("👑", fontSize = 20.sp)
                            }
                        }
                    }
                }
            }

            InventoryCategory.EMOJIS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.emojis) { em ->
                        val owned = em.id in profile.ownedItems || em.priceCoins == 0
                        val effPrice = discountedPrice(em.priceCoins)
                        InventoryItemCard(
                            name = em.name,
                            owned = owned,
                            equipped = owned,
                            priceCoins = effPrice,
                            discountPct = if (!owned && em.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.EMOJIS, em.id, em.priceCoins)
                                onShowMessage(if (ok) "${em.emoji} Ready in match!" else "Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Text(em.emoji, fontSize = 36.sp)
                        }
                    }
                }
            }

            InventoryCategory.CHAT -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(GameCatalog.quickChats) { qc ->
                        val owned = qc.id in profile.ownedItems || qc.priceCoins == 0
                        val effPrice = discountedPrice(qc.priceCoins)
                        InventoryItemCard(
                            name = "Quick Chat",
                            owned = owned,
                            equipped = owned,
                            priceCoins = effPrice,
                            discountPct = if (!owned && qc.priceCoins > 0) totalDisc else 0,
                            onAction = {
                                val ok = onBuyOrEquip(InventoryCategory.CHAT, qc.id, qc.priceCoins)
                                onShowMessage(if (ok) "Phrase unlocked!" else "Need ${formatCoins(effPrice)} coins!")
                            }
                        ) {
                            Text(
                                qc.text,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryItemCard(
    name: String,
    owned: Boolean,
    equipped: Boolean,
    priceCoins: Int,
    discountPct: Int = 0,
    onAction: () -> Unit,
    topCornerBadge: (@Composable () -> Unit)? = null,
    preview: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0A1D4D))))
            .border(2.dp, if (equipped) LudoPalette.GoldGlow else Color(0xFF60A5FA), RoundedCornerShape(12.dp))
            .clickable(onClick = onAction)
            .padding(8.dp)
    ) {
        Text(
            name,
            color = LudoPalette.GoldText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp),
            contentAlignment = Alignment.Center
        ) {
            preview()
            if (topCornerBadge != null) {
                Box(modifier = Modifier.align(Alignment.TopStart)) { topCornerBadge() }
            }
            if (!owned) {
                Text("🔒", fontSize = 15.sp, modifier = Modifier.align(Alignment.TopEnd))
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        equipped -> Color(0xFF15803D)
                        owned -> Color(0xFF2563EB)
                        else -> Color(0xFF2E8B18)
                    }
                )
                .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    equipped -> "✓ EQUIPPED"
                    owned -> "EQUIP"
                    discountPct > 0 -> "🪙 ${formatCoins(priceCoins)} (-$discountPct%)"
                    else -> "🪙 ${formatCoins(priceCoins)}"
                },
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
