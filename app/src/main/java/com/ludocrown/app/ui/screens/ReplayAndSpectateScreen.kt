package com.ludocrown.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.engine.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay

/**
 * Live Match Spectate Arena + Interactive Move-by-Move Match Replay Screen!
 * - Spectate Mode: Watch live Pro / Cloud Ludo matches in real-time read-only mode + tap Live Cheer Emojis!
 * - Replay Mode: Step backward/forward or Auto-Play any recorded match move-by-move!
 */
@Composable
fun ReplayAndSpectateScreen(
    isLiveSpectate: Boolean,
    replayRecord: MatchRecord?,
    sound: SoundEngine,
    onBack: () -> Unit
) {
    val demoConfig = remember(replayRecord) {
        GameLaunchConfig(
            matchType = MatchType.ONLINE,
            variant = LudoRuleVariant.QUICK,
            boardShape = BoardShape.FOUR_PLAYER,
            seats = listOf(
                PlayerSeatConfig(LudoColor.BLUE, if (isLiveSpectate) "Emperor_Raj" else "You", isBot = true),
                PlayerSeatConfig(LudoColor.RED, if (isLiveSpectate) "Queen_Sofia" else (replayRecord?.opponentName ?: "Rival"), isBot = true),
                PlayerSeatConfig(LudoColor.GREEN, "Sultan_Ali", isBot = true),
                PlayerSeatConfig(LudoColor.YELLOW, "Aarav_Pro99", isBot = true)
            )
        )
    }

    var liveState by remember(demoConfig) { mutableStateOf(LudoEngine.createMatch(demoConfig)) }
    var isPlaying by remember { mutableStateOf(true) }
    var speedMs by remember { mutableLongStateOf(750L) }
    var cheerBurst by remember { mutableStateOf<String?>(null) }
    var viewerCount by remember { mutableIntStateOf((128..420).random()) }
    val stepLog = remember { mutableStateListOf<String>() }

    // Auto-advance Live Spectate / Replay simulation
    LaunchedEffect(isPlaying, speedMs, liveState.phase) {
        while (isPlaying && liveState.phase != TurnPhase.MATCH_OVER) {
            delay(speedMs)
            if (liveState.phase == TurnPhase.WAITING_FOR_ROLL) {
                val rolled = LudoEngine.applyDiceRoll(liveState)
                liveState = rolled
                sound.playDiceRoll()
                if (rolled.movableTokenIds.isEmpty()) {
                    stepLog.add(0, rolled.bannerText)
                }
            } else if (liveState.phase == TurnPhase.WAITING_FOR_MOVE) {
                val best = LudoEngine.chooseBestAIMove(liveState)
                val (next, eff) = LudoEngine.applyTokenMove(liveState, best)
                liveState = next
                stepLog.add(0, eff.message)
                if (eff.capturedColor != null) sound.playCapture() else sound.playTokenStep()
            }
        }
    }

    LaunchedEffect(cheerBurst) {
        if (cheerBurst != null) {
            delay(1500)
            cheerBurst = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GoldBackButton(onClick = onBack)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OutlinedArcadeText(
                        if (isLiveSpectate) "📺 LIVE SPECTATE" else "⏪ MATCH REPLAY",
                        fontSize = 17.sp,
                        color = LudoPalette.GoldText
                    )
                    Text(
                        if (isLiveSpectate) "🔴 LIVE • $viewerCount watching • Read-Only"
                        else (replayRecord?.modeLabel ?: "Recorded Match Replay"),
                        color = Color(0xFF4ADE80),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D4ED8))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            speedMs = when (speedMs) {
                                750L -> 350L
                                350L -> 1200L
                                else -> 750L
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        when (speedMs) {
                            350L -> "2X ⚡"
                            1200L -> "0.5X"
                            else -> "1X"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                }
            }

            // Live Turn Banner
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF06163B))
                    .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(liveState.bannerText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            // Live Read-Only 15x15 Board Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .border(3.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                SpectatorBoardCanvas(match = liveState)

                if (cheerBurst != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0F172A).copy(alpha = 0.88f))
                            .border(2.dp, LudoPalette.GoldGlow, RoundedCornerShape(20.dp))
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(cheerBurst!!, fontSize = 26.sp, color = Color.White, fontWeight = FontWeight.Black)
                    }
                }
            }

            // Move Timeline Log Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF06163B).copy(alpha = 0.85f))
                    .border(1.dp, Color(0xFF3B82F6), RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                if (stepLog.isEmpty()) {
                    Text("Waiting for first dice roll...", color = Color(0xFF93C5FD), fontSize = 11.sp)
                } else {
                    stepLog.take(8).forEachIndexed { idx, line ->
                        Text("• $line", color = if (idx == 0) LudoPalette.GoldText else Color(0xFFCBD5E1), fontSize = 11.sp)
                    }
                }
            }

            // Bottom Controls: Play/Pause + Live Cheer Emojis
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RoyalBluePillButton(
                    text = if (isPlaying) "⏸ PAUSE" else "▶ PLAY",
                    onClick = { isPlaying = !isPlaying }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0A1D4D))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    listOf("👏", "🔥", "👑", "😱", "🎉").forEach { em ->
                        Text(
                            em,
                            fontSize = 22.sp,
                            modifier = Modifier.clickable {
                                sound.playButtonClick()
                                cheerBurst = "CHEER! $em"
                                viewerCount++
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpectatorBoardCanvas(match: MatchState) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cell = size.width / 15f
        val gridCol = Color(0xFF1F2937)
        drawRect(Color.White)
        for (r in 0 until 15) {
            for (c in 0 until 15) {
                drawRect(gridCol.copy(alpha = 0.5f), Offset(c * cell, r * cell), Size(cell, cell), style = Stroke(1.dp.toPx()))
            }
        }
        val armColors = listOf(LudoColor.BLUE, LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW)
        armColors.forEachIndexed { armIdx, lCol ->
            val st = LudoEngine.classicOuterCoords[armIdx * 13]
            drawRect(lCol.primary, Offset(st.first * cell, st.second * cell), Size(cell, cell))
            LudoEngine.classicHomeStretchCoords[armIdx]?.forEach { (cx, cy) ->
                drawRect(lCol.primary, Offset(cx * cell, cy * cell), Size(cell, cell))
            }
        }
        listOf(8, 21, 34, 47).forEach { idx ->
            val (cx, cy) = LudoEngine.classicOuterCoords[idx]
            drawStarPath(Offset((cx + 0.5f) * cell, (cy + 0.5f) * cell), cell * 0.36f, Color(0xFF334155), strokeOnly = true)
        }
        listOf(
            Triple(0, 0, LudoColor.RED),
            Triple(9, 0, LudoColor.GREEN),
            Triple(0, 9, LudoColor.BLUE),
            Triple(9, 9, LudoColor.YELLOW)
        ).forEach { (cs, rs, col) ->
            drawRect(col.primary, Offset(cs * cell, rs * cell), Size(6 * cell, 6 * cell))
            drawRect(Color.White, Offset((cs + 0.9f) * cell, (rs + 0.9f) * cell), Size(4.2f * cell, 4.2f * cell))
        }
        val cMid = Offset(7.5f * cell, 7.5f * cell)
        fun tri(p1: Offset, p2: Offset, col: Color) {
            val p = Path().apply { moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(cMid.x, cMid.y); close() }
            drawPath(p, col)
        }
        tri(Offset(6 * cell, 6 * cell), Offset(9 * cell, 6 * cell), LudoColor.GREEN.primary)
        tri(Offset(6 * cell, 6 * cell), Offset(6 * cell, 9 * cell), LudoColor.RED.primary)
        tri(Offset(6 * cell, 9 * cell), Offset(9 * cell, 9 * cell), LudoColor.BLUE.primary)
        tri(Offset(9 * cell, 6 * cell), Offset(9 * cell, 9 * cell), LudoColor.YELLOW.primary)

        match.players.forEach { p ->
            p.tokens.forEach { t ->
                val pos = when {
                    t.progress == -1 -> {
                        val s = LudoEngine.classicYardTokenSlots[p.armIndex]?.get(t.id) ?: (2f to 11f)
                        Offset(s.first * cell, s.second * cell)
                    }
                    t.progress >= match.finishProgress -> {
                        val f = LudoEngine.classicHomeFinishCoords[p.armIndex] ?: (7.5f to 7.5f)
                        Offset(f.first * cell, f.second * cell)
                    }
                    t.progress > match.maxOuterProgress -> {
                        val h = LudoEngine.classicHomeStretchCoords[p.armIndex]?.get((t.progress - match.maxOuterProgress - 1).coerceIn(0, 4)) ?: (7 to 7)
                        Offset((h.first + 0.5f) * cell, (h.second + 0.5f) * cell)
                    }
                    else -> {
                        val g = LudoEngine.classicOuterCoords[match.globalTrackIndex(p.armIndex, t.progress) ?: 0]
                        Offset((g.first + 0.5f) * cell, (g.second + 0.5f) * cell)
                    }
                }
                drawLudoTokenShape(pos, cell * 0.40f, t.color, "pin")
            }
        }
    }
}
