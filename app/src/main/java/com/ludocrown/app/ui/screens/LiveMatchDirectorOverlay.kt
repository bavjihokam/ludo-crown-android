package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.AdminMatchCommand
import com.ludocrown.app.data.LiveMatchBridge
import com.ludocrown.app.engine.MatchState
import com.ludocrown.app.ui.components.OutlinedArcadeText
import com.ludocrown.app.ui.components.RoyalBluePillButton
import com.ludocrown.app.ui.components.RoyalGreenPillButton
import com.ludocrown.app.ui.components.RoyalModalPanel
import com.ludocrown.app.ui.theme.LudoPalette
import kotlin.math.roundToInt

/**
 * Deep-Level Live Match Director Panel (Works 100% OFFLINE & ONLINE!):
 * - View every player's live goti positions & dice state
 * - Override Current Dice Result (1..6) OR Queue Next Roll (1..6)
 * - Select ANY Player + ANY Goti (T1..T4) and move/teleport to Yard, Start, Safe Stars, Home Stretch, Finish, or Exact Step Slider (-1..finishProgress)!
 * - Switch Turn to any player, Pause/Resume, or Declare Instant Winner!
 */
@Composable
fun LiveMatchDirectorPanel(
    match: MatchState,
    isPaused: Boolean,
    queuedNextDice: Int,
    onCommand: (AdminMatchCommand) -> Unit,
    onClose: (() -> Unit)? = null
) {
    var selectedSeat by remember { mutableIntStateOf(0) }
    var selectedTokenId by remember { mutableIntStateOf(0) }
    val safeSeat = selectedSeat.coerceIn(0, match.players.lastIndex.coerceAtLeast(0))
    val currentPlayer = match.players[safeSeat]
    val currentToken = currentPlayer.tokens.firstOrNull { it.id == selectedTokenId } ?: currentPlayer.tokens.first()
    var sliderVal by remember(safeSeat, selectedTokenId, currentToken.progress) {
        mutableFloatStateOf(currentToken.progress.toFloat())
    }

    RoyalModalPanel(
        title = "🛡️ LIVE MATCH DIRECTOR",
        ribbonRed = true,
        onClose = onClose
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Match Status + Pause / Resume
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF071333))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "${match.config.matchType.name} • ${match.config.variant.label}",
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                    Text(
                        "Turn: ${match.players[match.currentTurnSeat].name} • Dice: ${match.diceValue}",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPaused) Color(0xFF15803D) else Color(0xFFD97706))
                        .clickable { onCommand(AdminMatchCommand.SetPaused(!isPaused)) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(if (isPaused) "▶ RESUME" else "⏸ PAUSE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }

            if (match.config.isCashMatch) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF065F46))
                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("💵 REAL CASH TABLE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Text(
                        "Entry ₹${match.config.cashEntryInr.toInt()} • Pool ₹${match.config.cashPrizePoolInr.toInt()} • Rake ₹${match.config.cashRakeInr.toInt()}",
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp
                    )
                }
            }

            // 1. LIVE DICE RESULT OVERRIDE (CURRENT DICE)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B1C45))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🎲 CHANGE CURRENT DICE RESULT (IMMEDIATE)", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    (1..6).forEach { d ->
                        val active = match.diceValue == d
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) LudoPalette.CardGoldMid else Color(0xFF1D4ED8))
                                .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .clickable { onCommand(AdminMatchCommand.SetCurrentDice(d)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$d", color = if (active) Color(0xFF111827) else Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                    }
                }

                Text(
                    "🔒 LOCK NEXT ROLL: ${if (queuedNextDice == 0) "FAIR RNG" else "FORCED $queuedNextDice"}",
                    color = Color(0xFF93C5FD),
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(0, 1, 2, 3, 4, 5, 6).forEach { d ->
                        val sel = queuedNextDice == d
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (sel) Color(0xFFDC2626) else Color(0xFF13295C))
                                .clickable { onCommand(AdminMatchCommand.QueueNextDice(d)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (d == 0) "RNG" else "$d", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }
                    }
                }
            }

            // 2. GOTI (TOKEN) POSITION TELEPORT CONTROLLER
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B1C45))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("📍 MOVE / TELEPORT ANY GOTI (TOKEN)", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)

                // Select Player Seat
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    match.players.forEach { p ->
                        val sel = p.seatIndex == safeSeat
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) p.color.primary else Color(0xFF13295C))
                                .border(2.dp, if (sel) Color.White else p.color.primary, RoundedCornerShape(8.dp))
                                .clickable { selectedSeat = p.seatIndex }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p.color.displayName.take(4), color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                        }
                    }
                }

                // Select Token # (T1..T4) with current position shown!
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    currentPlayer.tokens.forEach { t ->
                        val sel = t.id == selectedTokenId
                        val posLabel = when {
                            t.progress == -1 -> "Yard"
                            t.progress >= match.finishProgress -> "HOME"
                            else -> "S${t.progress}"
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) Color(0xFF1D4ED8) else Color(0xFF071333))
                                .border(1.5.dp, if (sel) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(8.dp))
                                .clickable { selectedTokenId = t.id }
                                .padding(vertical = 6.dp)
                        ) {
                            Text("Goti #${t.id + 1}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                            Text(posLabel, color = LudoPalette.GoldText, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                }

                // Quick Teleport Preset Buttons
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    val presets = listOf(
                        "🏠 Yard" to -1,
                        "🚩 Start" to 0,
                        "⭐ Star" to 8,
                        "🛤️ Home" to (match.maxOuterProgress + 1),
                        "🏆 Win" to match.finishProgress
                    )
                    presets.forEach { (lbl, prog) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF15803D))
                                .clickable {
                                    sliderVal = prog.toFloat()
                                    onCommand(AdminMatchCommand.TeleportToken(safeSeat, selectedTokenId, prog))
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp, maxLines = 1)
                        }
                    }
                }

                // Exact Step Slider (-1 .. finishProgress)
                Text(
                    "Exact Step: ${sliderVal.roundToInt()} / ${match.finishProgress}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    onValueChangeFinished = {
                        onCommand(AdminMatchCommand.TeleportToken(safeSeat, selectedTokenId, sliderVal.roundToInt()))
                    },
                    valueRange = -1f..match.finishProgress.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = LudoPalette.GoldText, activeTrackColor = LudoPalette.GoldBorder)
                )

                // Turn & Instant Winner Controls for Selected Player
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RoyalBluePillButton(
                        text = "⏭️ Give Turn",
                        onClick = { onCommand(AdminMatchCommand.ForceTurnSeat(safeSeat)) },
                        modifier = Modifier.weight(1f)
                    )
                    RoyalGreenPillButton(
                        text = "🏆 Make Winner",
                        onClick = { onCommand(AdminMatchCommand.DeclareWinner(safeSeat)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
