package com.ludocrown.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Snakes & Ladders (Saanp Seedhi) — 2P–6P (VS AI & Local Pass-N-Play) + 4 Visual Board Themes!
 * Re-charges Real Cash entry on Play Again, cancels active roll on exit, and honestly labels AI mode!
 */
@Composable
fun SnakesLaddersScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    startInCashMode: Boolean = false,
    sound: SoundEngine,
    @Suppress("UNUSED_PARAMETER") cloudManager: CloudMultiplayerManager,
    onWinReward: (Int) -> Unit,
    onCashEntry: (Double) -> CashSplitResult,
    onCashWinReward: (prizeInr: Double, rakeInr: Double, stakeInr: Double) -> Unit,
    onCashLossLog: (stakeInr: Double) -> Unit,
    onOpenWallet: () -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val ladders = remember { mapOf(4 to 25, 13 to 46, 33 to 49, 42 to 63, 50 to 69, 62 to 81, 74 to 92) }
    val snakes = remember { mapOf(27 to 5, 40 to 3, 43 to 18, 54 to 31, 66 to 45, 76 to 58, 89 to 53, 99 to 41) }

    var inSetup by remember { mutableStateOf(true) }
    var isCashTable by remember(startInCashMode) { mutableStateOf(startInCashMode && adminConfig.rmgEnabled) }
    var cashStake by remember { mutableIntStateOf(25) }
    var playerCount by remember { mutableIntStateOf(2) }
    var playMode by remember { mutableIntStateOf(0) } // 0=VS AI, 1=LOCAL PASS-N-PLAY
    val vsAi = playMode == 0
    var themeIdx by remember { mutableIntStateOf(0) } // 0=Jungle, 1=Royal Gold, 2=Ocean, 3=Neon

    val positions = remember { mutableStateListOf(1, 1, 1, 1, 1, 1) }
    var turnIdx by remember { mutableIntStateOf(0) }
    var dice by remember { mutableIntStateOf(6) }
    var rolling by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("${profile.name}'s Turn — Tap Dice!") }
    var winner by remember { mutableStateOf<String?>(null) }
    var winnerIsMe by remember { mutableStateOf(false) }
    var activeRollJob by remember { mutableStateOf<Job?>(null) }
    var showExitConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = !inSetup && winner == null) {
        sound.playButtonClick()
        showExitConfirm = !showExitConfirm
    }

    val diceSkin = remember(profile.equippedDiceId) {
        GameCatalog.diceSkins.firstOrNull { it.id == profile.equippedDiceId } ?: GameCatalog.diceSkins.first()
    }

    fun seatName(idx: Int): String = when {
        idx == 0 -> profile.name
        playMode == 0 -> "Bot $idx"
        else -> "Player ${idx + 1}"
    }

    fun resetGame() {
        activeRollJob?.cancel()
        activeRollJob = null
        for (i in 0..5) positions[i] = 1
        turnIdx = 0; dice = 6; winner = null; winnerIsMe = false; rolling = false
        status = "${seatName(0)}'s Turn — Tap Dice!"
    }

    fun rollNow() {
        if (rolling || winner != null || inSetup) return
        rolling = true
        activeRollJob = scope.launch {
            try {
                sound.playDiceRoll()
                repeat(5) {
                    dice = Random.nextInt(1, 7)
                    delay(55)
                }
                val rolled = Random.nextInt(1, 7)
                dice = rolled
                if (rolled == 6) sound.playSixBonus()

                val cur = positions[turnIdx]
                val pName = seatName(turnIdx)
                if (cur + rolled <= 100) {
                    var pos = cur
                    repeat(rolled) {
                        pos++
                        positions[turnIdx] = pos
                        sound.playTokenStep()
                        delay(90)
                    }
                    if (pos in ladders) {
                        val top = ladders[pos]!!
                        sound.playLadderClimb()
                        status = "🪜 $pName climbed $pos → $top!"
                        delay(240)
                        pos = top
                        positions[turnIdx] = pos
                    } else if (pos in snakes) {
                        val tail = snakes[pos]!!
                        sound.playSnakeBite()
                        status = "🐍 $pName slid $pos → $tail!"
                        delay(240)
                        pos = tail
                        positions[turnIdx] = pos
                    } else {
                        status = "$pName rolled $rolled → Tile $pos"
                    }

                    if (pos == 100) {
                        winner = pName
                        winnerIsMe = (turnIdx == 0)
                        if (isCashTable) {
                            val (netPrize, rake) = RmgWalletMath.computePrizeAndRake(cashStake.toDouble(), playerCount, adminConfig.platformRakePercent)
                            if (turnIdx == 0) {
                                sound.playCashWin()
                                sound.playVictory()
                                onCashWinReward(netPrize, rake, cashStake.toDouble())
                            } else {
                                sound.playDefeat()
                                onCashLossLog(cashStake.toDouble())
                            }
                        } else {
                            if (turnIdx == 0) {
                                sound.playVictory()
                                onWinReward(350 * playerCount / 2)
                            } else {
                                sound.playDefeat()
                            }
                        }
                        return@launch
                    }
                } else {
                    status = "$pName needs exact ${100 - cur} to win!"
                }

                if (rolled != 6) {
                    turnIdx = (turnIdx + 1) % playerCount
                } else {
                    status = "🎲 $pName rolled 6! Extra turn!"
                }
            } finally {
                rolling = false
            }
        }
    }

    LaunchedEffect(turnIdx, rolling, vsAi, winner, inSetup) {
        if (!inSetup && vsAi && turnIdx != 0 && !rolling && winner == null) {
            delay(650)
            rollNow()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()

        if (inSetup) {
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RoyalModalPanel(title = "🐍 SNAKES & LADDERS 🪜", ribbonRed = true) {
                    Text("SELECT PLAYERS (2P – 6P)", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(2, 3, 4, 5, 6).forEach { cnt ->
                            val sel = playerCount == cnt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                                    .clickable { playerCount = cnt }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${cnt}P", color = if (sel) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(0 to "🤖 VS COMPUTER AI", 1 to "👥 PASS N PLAY").forEach { (m, label) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (playMode == m) Color(0xFF15803D) else Color(0xFF0A1D4D))
                                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(12.dp))
                                    .clickable {
                                        playMode = m
                                        if (m == 1) isCashTable = false // Real Cash tables play VS AI only
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp) }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("BOARD THEME", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("🌴 Jungle", "👑 Royal", "🌊 Ocean", "⚡ Neon").forEachIndexed { idx, label ->
                            val sel = themeIdx == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                                    .border(1.5.dp, if (sel) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(10.dp))
                                    .clickable { themeIdx = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    if (adminConfig.rmgEnabled && playMode == 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(false to "🪙 FREE COINS", true to "💵 REAL ₹ CASH (VS AI)").forEach { (cash, lbl) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCashTable == cash) (if (cash) Color(0xFF15803D) else Color(0xFF1D4ED8)) else Color(0xFF0A1D4D))
                                        .border(1.5.dp, if (isCashTable == cash) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(10.dp))
                                        .clickable { isCashTable = cash }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                            }
                        }
                        if (isCashTable) {
                            Spacer(Modifier.height(8.dp))
                            val (netPrize, _) = RmgWalletMath.computePrizeAndRake(cashStake.toDouble(), playerCount, adminConfig.platformRakePercent)
                            Text("CASH ENTRY (WIN ${RmgWalletMath.formatInr(netPrize)})", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(10, 25, 50, 100, 500, 1000).forEach { amt ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (cashStake == amt) LudoPalette.CardGoldMid else Color(0xFF0A1D4D))
                                            .clickable { cashStake = amt }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("₹$amt", color = if (cashStake == amt) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    RoyalGreenPillButton(
                        text = if (isCashTable) "💵 PLAY CASH TABLE (₹$cashStake)" else "▶ START GAME",
                        onClick = {
                            if (isCashTable) {
                                val split = onCashEntry(cashStake.toDouble())
                                if (!split.ok) {
                                    onShowToast(split.error)
                                    onOpenWallet()
                                    return@RoyalGreenPillButton
                                }
                            }
                            resetGame()
                            inSetup = false
                        },
                        modifier = Modifier.fillMaxWidth(0.85f)
                    )
                }
            }
            GoldBackButton(onClick = onBack, modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(16.dp))
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                GoldBackButton(onClick = {
                    if (winner != null) {
                        activeRollJob?.cancel()
                        rolling = false
                        inSetup = true
                    } else {
                        sound.playButtonClick()
                        showExitConfirm = true
                    }
                })
                OutlinedArcadeText(
                    if (isCashTable) {
                        val (netP, _) = RmgWalletMath.computePrizeAndRake(cashStake.toDouble(), playerCount, adminConfig.platformRakePercent)
                        "💵 CASH SNAKES • WIN ${RmgWalletMath.formatInr(netP)}"
                    } else "SNAKES & LADDERS (${playerCount}P)",
                    fontSize = 15.sp,
                    color = LudoPalette.GoldText
                )
                Text("🐍🪜", fontSize = 22.sp)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF06163B))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) { Text(status, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }

            val paletteSets = listOf(
                listOf(Color(0xFFFEF3C7), Color(0xFFDCFCE7), Color(0xFFDBEAFE), Color(0xFFFCE7F3)),
                listOf(Color(0xFFFEF9C3), Color(0xFFFDE68A), Color(0xFFFFEDD5), Color(0xFFFEF3C7)),
                listOf(Color(0xFFE0F2FE), Color(0xFFCFFAFE), Color(0xFFDBEAFE), Color(0xFFE0E7FF)),
                listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF1E293B), Color(0xFF0F172A))
            )
            val tileColors = paletteSets[themeIdx]
            val numColor = if (themeIdx == 3) android.graphics.Color.parseColor("#E0E7FF") else android.graphics.Color.parseColor("#1E293B")

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .border(3.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cell = size.width / 10f
                    fun tileCenter(n: Int): Offset {
                        val idx = (n - 1).coerceIn(0, 99)
                        val rBot = idx / 10
                        val cRow = idx % 10
                        val col = if (rBot % 2 == 0) cRow else 9 - cRow
                        val row = 9 - rBot
                        return Offset((col + 0.5f) * cell, (row + 0.5f) * cell)
                    }

                    val textPaint = android.graphics.Paint().apply {
                        color = numColor
                        textSize = cell * 0.27f
                        isFakeBoldText = true
                        isAntiAlias = true
                    }

                    for (n in 1..100) {
                        val c = tileCenter(n)
                        val left = c.x - cell / 2f
                        val top = c.y - cell / 2f
                        drawRect(tileColors[n % tileColors.size], Offset(left, top), Size(cell, cell))
                        drawRect(Color(0xFF475569).copy(alpha = 0.6f), Offset(left, top), Size(cell, cell), style = Stroke(1.dp.toPx()))
                        drawContext.canvas.nativeCanvas.drawText("$n", left + cell * 0.09f, top + cell * 0.34f, textPaint)
                    }

                    ladders.forEach { (start, end) ->
                        val p1 = tileCenter(start)
                        val p2 = tileCenter(end)
                        val dx = p2.x - p1.x
                        val dy = p2.y - p1.y
                        val len = hypot(dx, dy).coerceAtLeast(1f)
                        val nx = -dy / len * cell * 0.16f
                        val ny = dx / len * cell * 0.16f
                        drawLine(Color(0xFF78350F), Offset(p1.x + nx, p1.y + ny), Offset(p2.x + nx, p2.y + ny), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color(0xFF78350F), Offset(p1.x - nx, p1.y - ny), Offset(p2.x - nx, p2.y - ny), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        for (i in 1 until 6) {
                            val t = i / 6f
                            val rx = p1.x + dx * t; val ry = p1.y + dy * t
                            drawLine(Color(0xFFF59E0B), Offset(rx + nx, ry + ny), Offset(rx - nx, ry - ny), strokeWidth = 3.dp.toPx())
                        }
                    }

                    snakes.forEach { (head, tail) ->
                        val p1 = tileCenter(head)
                        val p2 = tileCenter(tail)
                        val mid = Offset((p1.x + p2.x) / 2f + cell * 0.55f, (p1.y + p2.y) / 2f)
                        val path = Path().apply {
                            moveTo(p1.x, p1.y)
                            quadraticTo(mid.x, mid.y, p2.x, p2.y)
                        }
                        drawPath(path, Color(0xFF15803D), style = Stroke(width = 7.5.dp.toPx(), cap = StrokeCap.Round))
                        drawPath(path, Color(0xFFFACC15), style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                        drawCircle(Color(0xFFDC2626), cell * 0.24f, p1)
                        drawCircle(Color.White, cell * 0.06f, Offset(p1.x - cell * 0.07f, p1.y - cell * 0.06f))
                        drawCircle(Color.White, cell * 0.06f, Offset(p1.x + cell * 0.07f, p1.y - cell * 0.06f))
                    }

                    for (i in 0 until playerCount) {
                        val c = tileCenter(positions[i])
                        val shiftX = ((i % 3) - 1) * cell * 0.16f
                        val shiftY = ((i / 3) - 0.5f) * cell * 0.14f
                        drawLudoTokenShape(Offset(c.x + shiftX, c.y + shiftY), cell * 0.32f, LudoColor.entries[i], "pin", highlighted = turnIdx == i)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0 until playerCount).chunked(3).forEach { rowIds ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            rowIds.forEach { i ->
                                val active = turnIdx == i
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) LudoColor.entries[i].primary else Color(0xFF0A1D4D))
                                        .border(1.5.dp, if (active) LudoPalette.GoldGlow else LudoColor.entries[i].primary, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${seatName(i).take(6)}: ${positions[i]}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom)))
                        .border(3.dp, Color.White, RoundedCornerShape(16.dp))
                        .clickable(enabled = !rolling && winner == null && (!vsAi || turnIdx == 0)) { rollNow() },
                    contentAlignment = Alignment.Center
                ) {
                    DiceFaceCanvas(value = dice, skin = diceSkin, sizeDp = 50.dp)
                }
            }
        }

        if (winner != null) {
            val (netPrize, _) = RmgWalletMath.computePrizeAndRake(cashStake.toDouble(), playerCount, adminConfig.platformRakePercent)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                contentAlignment = Alignment.Center
            ) {
                RoyalModalPanel(title = "🏆 $winner WINS!", ribbonRed = !winnerIsMe, modifier = Modifier.padding(24.dp)) {
                    Text(
                        when {
                            isCashTable && winnerIsMe -> "💵 Won ${RmgWalletMath.formatInr(netPrize)} Withdrawable Cash!"
                            isCashTable -> "Entry ₹$cashStake — Better luck next match!"
                            winnerIsMe -> "Earned Free Coins! 🪙"
                            else -> "Great match! Try again!"
                        },
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        RoyalGreenPillButton(
                            text = if (isCashTable) "PLAY AGAIN (₹$cashStake)" else "PLAY AGAIN",
                            onClick = {
                                if (isCashTable) {
                                    val split = onCashEntry(cashStake.toDouble())
                                    if (!split.ok) {
                                        onShowToast(split.error)
                                        inSetup = true
                                        onOpenWallet()
                                        return@RoyalGreenPillButton
                                    }
                                }
                                resetGame()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        RoyalBluePillButton("HOME", {
                            activeRollJob?.cancel()
                            onBack()
                        }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (showExitConfirm && !inSetup && winner == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                contentAlignment = Alignment.Center
            ) {
                RoyalModalPanel(
                    title = "⚠️ EXIT GAME?",
                    ribbonRed = true,
                    onClose = { showExitConfirm = false },
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = if (isCashTable) {
                            "Aap ₹$cashStake Real Cash Snakes & Ladders khel rahe hain! Agar abhi bahar nikle toh entry fee forfeit ho jayegi."
                        } else {
                            "Snakes & Ladders match abhi chal raha hai! Kya aap sach mein bahar nikalna chahte hain?"
                        },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        RoyalGreenPillButton("▶ STAY", {
                            sound.playButtonClick()
                            showExitConfirm = false
                        }, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C))))
                                .border(2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(23.dp))
                                .clickable {
                                    sound.playButtonClick()
                                    showExitConfirm = false
                                    activeRollJob?.cancel()
                                    rolling = false
                                    inSetup = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedArcadeText("🚪 YES, EXIT", fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}
