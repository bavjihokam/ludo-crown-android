package com.ludocrown.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.ads.LudoAdBannerStrip
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.network.LanMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay

enum class ActiveSetupModal {
    NONE, ONLINE, TEAM_UP, FRIENDS, COMPUTER, PASS_N_PLAY
}

@Composable
fun ModeSetupOverlay(
    activeModal: ActiveSetupModal,
    profile: PlayerProfile,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    onDismiss: () -> Unit,
    onSelectThemeClick: () -> Unit,
    onShowHistoryClick: () -> Unit,
    onRemoveAdsClick: () -> Unit,
    onRequestRewardedAdBoost: (onEarned: () -> Unit) -> Unit,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    if (activeModal == ActiveSetupModal.NONE) return
    val adsDisabled = profile.noAds || profile.kingPassActive

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Ad Banner (hidden when No Ads / Crown Pass active)
            LudoAdBannerStrip(
                adsDisabled = adsDisabled,
                onRemoveAdsClick = onRemoveAdsClick,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when (activeModal) {
                    ActiveSetupModal.ONLINE -> OnlineSetupFlow(profile, cloudManager, onStartMatch)
                    ActiveSetupModal.TEAM_UP -> TeamUpSetupFlow(profile, onStartMatch)
                    ActiveSetupModal.FRIENDS -> FriendsSetupFlow(profile, lanManager, cloudManager, onShowHistoryClick, onStartMatch)
                    ActiveSetupModal.COMPUTER -> ComputerSetupFlow(profile, onSelectThemeClick, onRequestRewardedAdBoost, onStartMatch)
                    ActiveSetupModal.PASS_N_PLAY -> PassNPlaySetupFlow(profile, onSelectThemeClick, onStartMatch)
                    ActiveSetupModal.NONE -> {}
                }
            }
        }

        GoldBackButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(16.dp)
        )
    }
}

@Composable
private fun SelectThemeStrip(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF7E22CE), Color(0xFFD97706))))
            .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🎨", fontSize = 18.sp)
        Spacer(Modifier.width(8.dp))
        OutlinedArcadeText(label, fontSize = 14.sp, color = Color.White)
    }
}

/**
 * ONLINE MULTIPLAYER SETUP:
 * - ALL 5 Ludo King Online Variants: Classic | Popular (Re-Roll & Shield) | Rush | Quick | Mask Mode!
 * - 2 Players vs 4 Players + 4P 2-Winners Split (65% / 35%)!
 * - Real Cloud Queue Connection + Auto-Fill Smart Opponents!
 */
@Composable
private fun OnlineSetupFlow(
    profile: PlayerProfile,
    cloudManager: CloudMultiplayerManager,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    val cloudState by cloudManager.state.collectAsState()
    var variant by remember { mutableStateOf(LudoRuleVariant.CLASSIC) }
    var playerCount by remember { mutableIntStateOf(4) }
    var twoWinnersSplit by remember { mutableStateOf(false) }
    var selectedColor by remember { mutableStateOf(LudoColor.BLUE) }
    val stakes = listOf(100, 500, 2000, 5000, 10000, 50000)
    var stakeIdx by remember { mutableIntStateOf(0) }
    var matchmaking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { cloudManager.ensureConnected() }

    if (matchmaking) {
        LaunchedEffect(Unit) {
            val queueCode = "Q_${variant.name}_${playerCount}_${stakes[stakeIdx]}"
            cloudManager.joinRoomChannel(queueCode, profile.name)
            delay(2200)
            val isMask = variant == LudoRuleVariant.MASK
            val botNames = if (isMask) listOf("🎭 Masked King 1", "🎭 Masked King 2", "🎭 Masked King 3")
            else listOf("Rohan_Pro", "Priya_King", "Vikram99", "Kabir_X", "Neha_Star").shuffled()
            val allColors = listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
            val ordered = listOf(selectedColor) + allColors.filter { it != selectedColor }
            val seats = (0 until playerCount).map { idx ->
                PlayerSeatConfig(
                    color = ordered[idx],
                    name = if (idx == 0) profile.name else botNames[(idx - 1) % botNames.size],
                    isBot = idx != 0,
                    avatarIndex = (idx + 1) % GameCatalog.avatars.size
                )
            }
            val entry = stakes[stakeIdx].coerceAtMost(profile.coins)
            onStartMatch(
                GameLaunchConfig(
                    matchType = MatchType.ONLINE,
                    variant = variant,
                    boardShape = BoardShape.FOUR_PLAYER,
                    seats = seats,
                    entryFee = entry,
                    prizePool = entry * playerCount,
                    twoWinnersSplit = playerCount == 4 && twoWinnersSplit
                )
            )
        }
        RoyalModalPanel(title = "GLOBAL MATCHMAKING...", ribbonRed = true) {
            CircularProgressIndicator(color = LudoPalette.GoldText, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(cloudState.statusText, color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text("Matching $playerCount-Player ${variant.label} table...", color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Prize Pool: ${formatCoins(stakes[stakeIdx] * playerCount)} 🪙", color = LudoPalette.GoldText, fontWeight = FontWeight.ExtraBold)
        }
        return
    }

    RoyalModalPanel(title = "PLAY ONLINE") {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(cloudState.statusText, color = if (cloudState.connected) Color(0xFF4ADE80) else Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(6.dp))

            // 5 Ludo King Online Modes Scroll Strip
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                LudoRuleVariant.entries.forEach { v ->
                    val sel = v == variant
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                            .border(1.5.dp, if (sel) Color.White else LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable { variant = v }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(v.label, color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(variant.desc, color = Color(0xFFBFDBFE), fontSize = 11.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))

            // Players 2P / 4P
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(2, 4).forEach { cnt ->
                    RadioPillOption("$cnt PLAYERS", playerCount == cnt, { playerCount = cnt }, Modifier.weight(1f))
                }
            }

            // 4P 1-Winner vs 2-Winners Split Toggle!
            if (playerCount == 4) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (!twoWinnersSplit) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable { twoWinnersSplit = false }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🥇 1 Winner (100%)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (twoWinnersSplit) Color(0xFF15803D) else Color(0xFF0A1D4D))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable { twoWinnersSplit = true }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🥇🥈 2 Winners (65/35)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            ColorChoiceRow(selected = selectedColor, onSelect = { selectedColor = it })
            Spacer(Modifier.height(10.dp))

            EntryFeeStepper(
                stake = stakes[stakeIdx],
                prize = stakes[stakeIdx] * playerCount,
                canMinus = stakeIdx > 0,
                canPlus = stakeIdx < stakes.lastIndex,
                onMinus = { if (stakeIdx > 0) stakeIdx-- },
                onPlus = { if (stakeIdx < stakes.lastIndex) stakeIdx++ }
            )

            Spacer(Modifier.height(14.dp))
            RoyalBluePillButton("Play Now", { matchmaking = true }, modifier = Modifier.fillMaxWidth(0.75f))
        }
    }
}

@Composable
private fun TeamUpSetupFlow(
    profile: PlayerProfile,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    val stakes = listOf(200, 500, 2000, 5000)
    var stakeIdx by remember { mutableIntStateOf(0) }
    var variant by remember { mutableStateOf(LudoRuleVariant.CLASSIC) }

    RoyalModalPanel(title = "TEAM UP (2 vs 2)") {
        Text(
            "Team A (Blue + Green) vs Team B (Red + Yellow).\nTeammates protect each other & win together!",
            color = Color(0xFFBFDBFE),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            RadioPillOption("Classic", variant == LudoRuleVariant.CLASSIC, { variant = LudoRuleVariant.CLASSIC }, Modifier.weight(1f))
            RadioPillOption("Quick", variant == LudoRuleVariant.QUICK, { variant = LudoRuleVariant.QUICK }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        EntryFeeStepper(
            stake = stakes[stakeIdx],
            prize = stakes[stakeIdx] * 4,
            canMinus = stakeIdx > 0,
            canPlus = stakeIdx < stakes.lastIndex,
            onMinus = { if (stakeIdx > 0) stakeIdx-- },
            onPlus = { if (stakeIdx < stakes.lastIndex) stakeIdx++ }
        )
        Spacer(Modifier.height(16.dp))
        RoyalBluePillButton(
            text = "Start 2v2 Match",
            onClick = {
                val entry = stakes[stakeIdx].coerceAtMost(profile.coins)
                val seats = listOf(
                    PlayerSeatConfig(LudoColor.BLUE, profile.name, isBot = false, teamId = 0),
                    PlayerSeatConfig(LudoColor.RED, "Rival_Dev", isBot = true, teamId = 1),
                    PlayerSeatConfig(LudoColor.GREEN, "Partner_Aarav", isBot = true, teamId = 0),
                    PlayerSeatConfig(LudoColor.YELLOW, "Rival_Simran", isBot = true, teamId = 1)
                )
                onStartMatch(
                    GameLaunchConfig(
                        matchType = MatchType.TEAM_UP,
                        variant = variant,
                        boardShape = BoardShape.FOUR_PLAYER,
                        seats = seats,
                        isTeamUp = true,
                        entryFee = entry,
                        prizePool = entry * 4
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(0.78f)
        )
    }
}

/**
 * PLAY WITH FRIENDS — Real Global 4G/5G Cloud Sync + LAN Wi-Fi Sync + 2P/3P/4P/TeamUp/5P/6P!
 */
@Composable
private fun FriendsSetupFlow(
    profile: PlayerProfile,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    onShowHistoryClick: () -> Unit,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    val context = LocalContext.current
    val netState by lanManager.state.collectAsState()
    val cloudState by cloudManager.state.collectAsState()

    var modeIdx by remember { mutableIntStateOf(0) } // 0=2P/3P/4P, 1=TeamUp, 2=5P, 3=6P
    var isCreateTab by remember { mutableStateOf(true) }
    var voiceChat by remember { mutableStateOf(true) }
    val stakes = listOf(0, 100, 500, 1000, 2500)
    var stakeIdx by remember { mutableIntStateOf(1) }
    var step by remember { mutableIntStateOf(1) }
    var roomCode by remember { mutableStateOf(lanManager.generateRoomCode()) }
    var joinCodeInput by remember { mutableStateOf("") }
    var joinFeedback by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { cloudManager.ensureConnected() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🪙 ${formatCoins(profile.coins)}   💎 ${profile.diamonds}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                    .clickable(onClick = onShowHistoryClick)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text("GAME HISTORY", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(8.dp))

        if (step == 1) {
            RoyalModalPanel(title = "SELECT PLAYERS") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(0, "2P/3P/4P", "⊞"),
                        Triple(1, "Team Up", "⚔️"),
                        Triple(2, "5P", "⬠"),
                        Triple(3, "6P", "⬡")
                    ).forEach { (idx, label, icon) ->
                        val sel = modeIdx == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                                .border(2.dp, if (sel) LudoPalette.GoldBorder else Color(0xFF334155), RoundedCornerShape(10.dp))
                                .clickable { modeIdx = idx }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Text(icon, fontSize = 24.sp, color = if (sel) LudoPalette.GoldText else Color(0xFF93C5FD))
                            if (sel) Text("✓", color = LudoPalette.GoldText, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(0.86f)) {
                listOf(true to "Create", false to "Join").forEach { (isCreate, label) ->
                    val sel = isCreateTab == isCreate
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .background(if (sel) LudoPalette.ModalBgTop else Color(0xFF0A1F4D))
                            .border(2.dp, if (sel) LudoPalette.GoldBorder else Color(0xFF334155), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .clickable { isCreateTab = isCreate }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) LudoPalette.GoldText else Color(0xFF94A3B8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                }
            }

            RoyalModalPanel(title = if (isCreateTab) "SELECT LOBBY" else "JOIN CLOUD ROOM") {
                Text(cloudState.statusText, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (isCreateTab) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (voiceChat) Color(0xFF1D4ED8) else Color(0xFF09183D))
                            .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(24.dp))
                            .clickable { voiceChat = !voiceChat }
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (voiceChat) Color(0xFF22C55E) else Color(0xFF475569))
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (voiceChat) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("Voice Chat", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color(0xFF93C5FD), modifier = Modifier.size(18.dp))
                    }

                    Spacer(Modifier.height(10.dp))
                    EntryFeeStepper(
                        stake = stakes[stakeIdx],
                        prize = stakes[stakeIdx] * (if (modeIdx == 2) 5 else if (modeIdx == 3) 6 else 4),
                        canMinus = stakeIdx > 0,
                        canPlus = stakeIdx < stakes.lastIndex,
                        onMinus = { if (stakeIdx > 0) stakeIdx-- },
                        onPlus = { if (stakeIdx < stakes.lastIndex) stakeIdx++ }
                    )

                    Spacer(Modifier.height(12.dp))
                    RoyalBluePillButton(
                        text = "Next",
                        onClick = {
                            roomCode = lanManager.generateRoomCode()
                            lanManager.hostRoom(roomCode, profile.name)
                            cloudManager.joinRoomChannel(roomCode, profile.name)
                            step = 2
                        },
                        modifier = Modifier.fillMaxWidth(0.65f)
                    )
                } else {
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text("Enter 8-Digit Global Room Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (joinFeedback.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(joinFeedback, color = LudoPalette.GoldText, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    RoyalGreenPillButton(
                        text = "🌐 JOIN GLOBAL ROOM",
                        onClick = {
                            if (joinCodeInput.length >= 4) {
                                cloudManager.joinRoomChannel(joinCodeInput, profile.name)
                                launchFriendsMatch(modeIdx, profile, stakes[stakeIdx], voiceChat, joinCodeInput, cloudState.remotePeers, onStartMatch)
                            } else {
                                joinFeedback = "Enter a valid 4–8 digit Room Code"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(0.8f)
                    )
                }
            }
        } else {
            val allPeers = (cloudState.remotePeers + netState.connectedPeers + profile.name).distinct()
            RoyalModalPanel(title = "ROOM CODE: $roomCode", ribbonRed = true) {
                Text(
                    "🌐 Works over 4G/5G Internet AND Wi-Fi (${netState.localIp})!\nShare Room Code with friends to join live:",
                    color = Color(0xFFBFDBFE),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Players in Room (${allPeers.size}): ${allPeers.joinToString(", ")}",
                    color = Color(0xFF4ADE80),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                RoyalGreenPillButton(
                    text = "📲 SHARE ON WHATSAPP",
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Join my Ludo Crown Global Private Room! 🎲👑\nRoom Code: $roomCode\nOpen Ludo Crown → Friends → Join → Enter $roomCode"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Room Code"))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                RoyalBluePillButton(
                    text = "Start Match Now",
                    onClick = {
                        cloudManager.sendRoomAction(roomCode, "START", "$modeIdx")
                        launchFriendsMatch(modeIdx, profile, stakes[stakeIdx], voiceChat, roomCode, allPeers, onStartMatch)
                    },
                    modifier = Modifier.fillMaxWidth(0.8f)
                )
            }
        }
    }
}

private fun launchFriendsMatch(
    modeIdx: Int,
    profile: PlayerProfile,
    stake: Int,
    voice: Boolean,
    code: String,
    joinedPeers: List<String>,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    val (shape, count, isTeamUp) = when (modeIdx) {
        1 -> Triple(BoardShape.FOUR_PLAYER, 4, true)
        2 -> Triple(BoardShape.FIVE_PLAYER, 5, false)
        3 -> Triple(BoardShape.SIX_PLAYER, 6, false)
        else -> Triple(BoardShape.FOUR_PLAYER, 4, false)
    }
    val colors = LudoColor.entries.take(count)
    val fallbackNames = listOf("Aarav", "Priya", "Vikram", "Kabir", "Meera")
    val remoteOthers = joinedPeers.filter { it != profile.name }
    val seats = (0 until count).map { i ->
        val name = when {
            i == 0 -> profile.name
            i - 1 < remoteOthers.size -> remoteOthers[i - 1]
            else -> fallbackNames[(i - 1) % fallbackNames.size]
        }
        PlayerSeatConfig(
            color = colors[i],
            name = name,
            isBot = i != 0 && (i - 1) >= remoteOthers.size,
            teamId = if (isTeamUp) i % 2 else -1,
            avatarIndex = i % GameCatalog.avatars.size
        )
    }
    onStartMatch(
        GameLaunchConfig(
            matchType = MatchType.FRIENDS,
            variant = LudoRuleVariant.CLASSIC,
            boardShape = shape,
            seats = seats,
            isTeamUp = isTeamUp,
            entryFee = stake.coerceAtMost(profile.coins),
            prizePool = stake * count,
            voiceChatEnabled = voice,
            roomCode = code
        )
    )
}

@Composable
private fun ComputerSetupFlow(
    profile: PlayerProfile,
    onSelectThemeClick: () -> Unit,
    onRequestRewardedAdBoost: (onEarned: () -> Unit) -> Unit,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    var variant by remember { mutableStateOf(LudoRuleVariant.CLASSIC) }
    var selectedColor by remember { mutableStateOf(LudoColor.BLUE) }
    var playerCount by remember { mutableIntStateOf(2) }
    var selectedTokenId by remember { mutableStateOf(profile.equippedTokenId) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (step <= 2) {
            SelectThemeStrip(AppStrings.tr(profile.language, "select_theme"), onClick = onSelectThemeClick)
            Spacer(Modifier.height(10.dp))
        }

        when (step) {
            1 -> {
                RoyalModalPanel(title = AppStrings.tr(profile.language, "select_game")) {
                    RadioPillOption("Classic  🎲", variant == LudoRuleVariant.CLASSIC, { variant = LudoRuleVariant.CLASSIC }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    RadioPillOption("Popular (Power-Ups)  🛡️", variant == LudoRuleVariant.POPULAR, { variant = LudoRuleVariant.POPULAR }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    RadioPillOption("Rush Mode  ⚡", variant == LudoRuleVariant.RUSH, { variant = LudoRuleVariant.RUSH }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(variant.desc, color = Color(0xFFBFDBFE), fontSize = 11.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    RoyalBluePillButton(AppStrings.tr(profile.language, "next"), onClick = { step = 2 }, modifier = Modifier.fillMaxWidth(0.6f))
                }
            }
            2 -> {
                RoyalModalPanel(title = AppStrings.tr(profile.language, "select_token_color")) {
                    TokenCarouselRow(selectedTokenId, profile.ownedItems, selectedColor) { selectedTokenId = it }
                    Spacer(Modifier.height(10.dp))
                    ColorChoiceRow(selectedColor) { selectedColor = it }
                }
                Spacer(Modifier.height(10.dp))
                RoyalModalPanel(title = AppStrings.tr(profile.language, "select_players")) {
                    RadioPillOption("2 PLAYERS", playerCount == 2, { playerCount = 2 }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    RadioPillOption("4 PLAYERS", playerCount == 4, { playerCount = 4 }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    RoyalBluePillButton(AppStrings.tr(profile.language, "play"), onClick = { step = 3 }, modifier = Modifier.fillMaxWidth(0.6f))
                }
            }
            3 -> {
                val vipInstant = profile.noAds || profile.kingPassActive
                RoyalModalPanel(
                    onClose = { launchComputerMatch(profile, variant, selectedColor, playerCount, false, onStartMatch) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(selectedColor.primary)
                            .border(3.dp, Color.White, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📍 📍", fontSize = 24.sp)
                            Text("📍  →  ⭐", fontSize = 24.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedArcadeText("Keep one token out!", fontSize = 21.sp, color = Color(0xFF4ADE80))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (vipInstant) "VIP No-Ads Perk: Instant Free Boost!"
                        else "Watch a short Ad to start with 1 token already out on the board!",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    RoyalBluePillButton(
                        text = if (vipInstant) "OKAY (VIP FREE)" else "🎬 OKAY (WATCH AD)",
                        onClick = {
                            if (vipInstant) {
                                launchComputerMatch(profile, variant, selectedColor, playerCount, true, onStartMatch)
                            } else {
                                onRequestRewardedAdBoost {
                                    launchComputerMatch(profile, variant, selectedColor, playerCount, true, onStartMatch)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(0.85f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Skip & start normal",
                        color = Color(0xFF93C5FD),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            launchComputerMatch(profile, variant, selectedColor, playerCount, false, onStartMatch)
                        }
                    )
                }
            }
        }
    }
}

private fun launchComputerMatch(
    profile: PlayerProfile,
    variant: LudoRuleVariant,
    selectedColor: LudoColor,
    playerCount: Int,
    keepOneOut: Boolean,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    val allColors = listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
    val ordered = listOf(selectedColor) + allColors.filter { it != selectedColor }
    val seats = (0 until playerCount).map { idx ->
        PlayerSeatConfig(
            color = ordered[idx],
            name = if (idx == 0) profile.name else "Computer $idx",
            isBot = idx != 0,
            avatarIndex = idx % GameCatalog.avatars.size
        )
    }
    onStartMatch(
        GameLaunchConfig(
            matchType = MatchType.COMPUTER,
            variant = variant,
            boardShape = BoardShape.FOUR_PLAYER,
            seats = seats,
            keepOneTokenOut = keepOneOut
        )
    )
}

@Composable
private fun PassNPlaySetupFlow(
    profile: PlayerProfile,
    onSelectThemeClick: () -> Unit,
    onStartMatch: (GameLaunchConfig) -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    var selectedTokenId by remember { mutableStateOf(profile.equippedTokenId) }
    var modeChoice by remember { mutableIntStateOf(0) } // 0=Classic, 1=TeamUp, 2=Quick
    var playerCount by remember { mutableIntStateOf(4) }
    val names = remember { mutableStateListOf(profile.name, "Player 2", "Player 3", "Player 4", "Player 5", "Player 6") }
    val isBotFlags = remember { mutableStateListOf(false, false, false, false, false, false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
    ) {
        SelectThemeStrip(AppStrings.tr(profile.language, "select_theme"), onClick = onSelectThemeClick)
        Spacer(Modifier.height(10.dp))

        if (step == 1) {
            RoyalModalPanel(title = "SELECT TOKEN") {
                TokenCarouselRow(selectedTokenId, profile.ownedItems, LudoColor.BLUE) { selectedTokenId = it }
            }
            Spacer(Modifier.height(10.dp))
            RoyalModalPanel(title = AppStrings.tr(profile.language, "select_game")) {
                RadioPillOption("Classic", modeChoice == 0, { modeChoice = 0 }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                RadioPillOption("Classic Team Up (2v2)", modeChoice == 1, { modeChoice = 1; playerCount = 4 }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                RadioPillOption("QUICK (Fast 2-Token Win)", modeChoice == 2, { modeChoice = 2 }, Modifier.fillMaxWidth(), greenAccent = true)
                Spacer(Modifier.height(12.dp))
                RoyalBluePillButton(AppStrings.tr(profile.language, "next"), onClick = { step = 2 }, modifier = Modifier.fillMaxWidth(0.6f))
            }
        } else {
            RoyalModalPanel(title = "PASS N PLAY PLAYERS") {
                if (modeChoice != 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(2, 3, 4, 5, 6).forEach { cnt ->
                            val sel = playerCount == cnt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(8.dp))
                                    .clickable { playerCount = cnt }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${cnt}P", color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val colors = LudoColor.entries.take(playerCount)
                for (i in 0 until playerCount) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(colors[i].primary).border(2.dp, Color.White, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = names[i],
                            onValueChange = { names[i] = it.take(14) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, color = Color.White)
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isBotFlags[i]) Color(0xFF7E22CE) else Color(0xFF15803D))
                                .clickable { if (i > 0) isBotFlags[i] = !isBotFlags[i] }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(if (isBotFlags[i]) "BOT" else "YOU", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                RoyalBluePillButton(
                    text = AppStrings.tr(profile.language, "play"),
                    onClick = {
                        val shape = when (playerCount) {
                            5 -> BoardShape.FIVE_PLAYER
                            6 -> BoardShape.SIX_PLAYER
                            else -> BoardShape.FOUR_PLAYER
                        }
                        val variant = if (modeChoice == 2) LudoRuleVariant.QUICK else LudoRuleVariant.CLASSIC
                        val seats = (0 until playerCount).map { i ->
                            PlayerSeatConfig(
                                color = colors[i],
                                name = names[i].ifBlank { "Player ${i + 1}" },
                                isBot = isBotFlags[i],
                                teamId = if (modeChoice == 1) i % 2 else -1,
                                avatarIndex = i % GameCatalog.avatars.size
                            )
                        }
                        onStartMatch(
                            GameLaunchConfig(
                                matchType = MatchType.PASS_N_PLAY,
                                variant = variant,
                                boardShape = shape,
                                seats = seats,
                                isTeamUp = modeChoice == 1
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(0.65f)
                )
            }
        }
    }
}

@Composable
private fun RadioPillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    greenAccent: Boolean = false
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    if (greenAccent) listOf(LudoPalette.PillGreenTop, LudoPalette.PillGreenBottom)
                    else listOf(LudoPalette.PillBlueTop, LudoPalette.PillBlueBottom)
                )
            )
            .border(2.dp, if (selected) LudoPalette.GoldGlow else LudoPalette.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) LudoPalette.GoldText else Color(0xFF06163B))
                .border(2.dp, LudoPalette.GoldBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Text("✓", color = Color(0xFF111827), fontWeight = FontWeight.Black, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
}

@Composable
private fun ColorChoiceRow(selected: LudoColor, onSelect: (LudoColor) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW).forEach { col ->
            val sel = col == selected
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(col.primary)
                    .border(if (sel) 3.5.dp else 2.dp, if (sel) Color.White else LudoPalette.GoldBorder, CircleShape)
                    .clickable { onSelect(col) },
                contentAlignment = Alignment.Center
            ) {
                if (sel) Text("✓", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun TokenCarouselRow(
    selectedId: String,
    ownedIds: Set<String>,
    previewColor: LudoColor,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GameCatalog.tokenSkins.forEach { skin ->
            val owned = skin.id in ownedIds || skin.priceCoins == 0
            val sel = skin.id == selectedId
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                    .border(2.dp, if (sel) LudoPalette.GoldBorder else Color(0xFF334155), RoundedCornerShape(10.dp))
                    .clickable { if (owned) onSelect(skin.id) }
                    .padding(7.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(36.dp)) {
                        drawLudoTokenShape(
                            center = Offset(size.width / 2f, size.height * 0.58f),
                            radius = size.minDimension * 0.36f,
                            color = previewColor,
                            shapeKey = skin.shapeKey
                        )
                    }
                    if (!owned) Text("🔒", fontSize = 13.sp, modifier = Modifier.align(Alignment.TopEnd))
                    else if (sel) Text("✅", fontSize = 11.sp, modifier = Modifier.align(Alignment.TopEnd))
                }
                Text(skin.name, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EntryFeeStepper(
    stake: Int,
    prize: Int,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (canMinus) Color(0xFF1D4ED8) else Color(0xFF1E293B))
                .border(2.dp, Color.White.copy(alpha = if (canMinus) 0.9f else 0.3f), RoundedCornerShape(10.dp))
                .clickable(enabled = canMinus, onClick = onMinus),
            contentAlignment = Alignment.Center
        ) { Text("−", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black) }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(120.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom)))
                .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                .padding(vertical = 6.dp)
        ) {
            Text("🪙", fontSize = 18.sp)
            Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF1F2937)).padding(horizontal = 14.dp, vertical = 2.dp)) {
                Text(if (stake == 0) "FREE" else formatCoins(stake), color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
            OutlinedArcadeText("ENTRY", fontSize = 10.sp, color = Color.White)
            if (prize > 0) Text("Win ${formatCoins(prize)}", color = Color(0xFF451A03), fontSize = 9.sp, fontWeight = FontWeight.Black)
        }

        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (canPlus) Color(0xFF1D4ED8) else Color(0xFF1E293B))
                .border(2.dp, Color.White.copy(alpha = if (canPlus) 0.9f else 0.3f), RoundedCornerShape(10.dp))
                .clickable(enabled = canPlus, onClick = onPlus),
            contentAlignment = Alignment.Center
        ) { Text("+", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black) }
    }
}
