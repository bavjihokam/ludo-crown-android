package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import com.ludocrown.app.engine.MatchState
import com.ludocrown.app.ui.components.RoyalBluePillButton
import com.ludocrown.app.ui.components.RoyalGreenPillButton
import com.ludocrown.app.ui.components.RoyalModalPanel
import com.ludocrown.app.ui.theme.LudoPalette
import kotlin.math.roundToInt

/**
 * Deep-Level Live Match Director Panel (Works 100% OFFLINE & ONLINE!):
 * - Select ANY Player Color in the current match and pre-set their next dice result (1..6 or Fair RNG)
 * - ZERO Automatic Rolling — the player always rolls their own dice!
 * - Move / Teleport ANY Player's Goti (T1..T4) to Yard, Start, Star, Home Stretch, Finish, or Exact Step
 * - Pause/Resume, Give Turn, or Declare Winner!
 */
@Composable
fun LiveMatchDirectorPanel(
    match: MatchState,
    isPaused: Boolean,
    queuedDiceBySeat: Map<Int, Int>,
    repeatLockSeats: Set<Int>,
    onCommand: (AdminMatchCommand) -> Unit,
    onClose: (() -> Unit)? = null
) {
    if (match.players.isEmpty()) return

    var diceSelectedSeat by remember { mutableIntStateOf(0) }
    var repeatLock by remember { mutableStateOf(false) }

    var selectedSeat by remember { mutableIntStateOf(0) }
    var selectedTokenId by remember { mutableIntStateOf(0) }

    val safeDiceSeat = diceSelectedSeat.coerceIn(0, match.players.lastIndex)
    val dicePlayer = match.players[safeDiceSeat]
    val armedDiceForColor = queuedDiceBySeat[safeDiceSeat] ?: 0

    val safeSeat = selectedSeat.coerceIn(0, match.players.lastIndex)
    val currentPlayer = match.players[safeSeat]
    val currentToken = currentPlayer.tokens.firstOrNull { it.id == selectedTokenId }
        ?: currentPlayer.tokens.firstOrNull()
        ?: return
    var sliderVal by remember(safeSeat, selectedTokenId, currentToken.progress) {
        mutableFloatStateOf(currentToken.progress.toFloat())
    }
    val turnPlayer = match.players.getOrNull(match.currentTurnSeat) ?: match.players.first()

    RoyalModalPanel(
        title = "🛡️ LIVE MATCH DIRECTOR",
        ribbonRed = true,
        onClose = onClose
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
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
                        "Turn: ${turnPlayer.color.displayName} (${turnPlayer.name})",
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

            // 1. PER-PLAYER-COLOR DICE RESULT SETTER (NO AUTO-ROLL — PLAYER ROLLS THEMSELVES!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B1C45))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text("🎲 SET PLAYER COLOR DICE RESULT (NO AUTO-ROLL)", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                Text(
                    "Select player color & number. Dice rolls ONLY when the player rolls it!",
                    color = Color(0xFF86EFAC),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )

                // Step 1: Select Player Color in Current Match
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    match.players.forEach { p ->
                        val sel = p.seatIndex == safeDiceSeat
                        val armed = queuedDiceBySeat[p.seatIndex] ?: 0
                        val rep = p.seatIndex in repeatLockSeats
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) p.color.primary else Color(0xFF071333))
                                .border(2.dp, if (sel) Color.White else p.color.primary, RoundedCornerShape(8.dp))
                                .clickable {
                                    diceSelectedSeat = p.seatIndex
                                    repeatLock = rep
                                }
                                .padding(vertical = 5.dp, horizontal = 2.dp)
                        ) {
                            Text(p.color.displayName.take(6), color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp, maxLines = 1)
                            Text(
                                if (armed in 1..6) "🔒$armed${if (rep) "🔁" else ""}" else "RNG",
                                color = if (armed in 1..6) LudoPalette.GoldText else Color(0xFF93C5FD),
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                // Step 2: Pick Next Dice Value (RNG, 1..6) for Selected Color
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${dicePlayer.color.displayName} (${dicePlayer.name}): ${if (armedDiceForColor in 1..6) "Locked $armedDiceForColor" else "Fair RNG"}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = repeatLock,
                            onCheckedChange = { next ->
                                repeatLock = next
                                if (armedDiceForColor in 1..6) {
                                    onCommand(AdminMatchCommand.SetPlayerDice(safeDiceSeat, armedDiceForColor, next))
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = LudoPalette.GoldBorder, checkmarkColor = Color.Black),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("🔁 Repeat", color = LudoPalette.GoldText, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(0, 1, 2, 3, 4, 5, 6).forEach { d ->
                        val active = armedDiceForColor == d
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        active && d == 0 -> Color(0xFF475569)
                                        active -> LudoPalette.CardGoldMid
                                        else -> Color(0xFF1D4ED8)
                                    }
                                )
                                .border(1.5.dp, if (active) Color.White else Color.White.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .clickable { onCommand(AdminMatchCommand.SetPlayerDice(safeDiceSeat, d, repeatLock)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (d == 0) "RNG" else "$d",
                                color = if (active && d != 0) Color(0xFF111827) else Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = if (d == 0) 10.sp else 15.sp
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        "↺ Reset All Colors to Fair RNG",
                        color = Color(0xFFFCA5A5),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.clickable { onCommand(AdminMatchCommand.ClearAllDice) }
                    )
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
