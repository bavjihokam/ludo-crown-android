package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.GameCatalog
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * 7 UP DOWN Dual-Dice Mini-Game (Exact Ludo King Home Left-Mini-Game):
 * Free Demo Coins only: Bet on 2-6 DOWN (2x), LUCKY 7 (5x), or 8-12 UP (2x)!
 */
@Composable
fun SevenUpDownScreen(
    profile: PlayerProfile,
    sound: SoundEngine,
    onCoinsDelta: (Int) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var die1 by remember { mutableIntStateOf(3) }
    var die2 by remember { mutableIntStateOf(4) }
    var rot by remember { mutableFloatStateOf(0f) }
    var betAmount by remember { mutableIntStateOf(100) }
    var selectedZone by remember { mutableIntStateOf(2) } // 0=DOWN, 1=SEVEN, 2=UP
    var rolling by remember { mutableStateOf(false) }
    var resultMsg by remember { mutableStateOf("Pick Down / Lucky 7 / Up & Roll!") }

    val diceSkin = remember(profile.equippedDiceId) {
        GameCatalog.diceSkins.firstOrNull { it.id == profile.equippedDiceId } ?: GameCatalog.diceSkins.first()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GoldBackButton(onClick = onBack)
                OutlinedArcadeText("7 UP DOWN", fontSize = 22.sp, color = LudoPalette.GoldText)
                Text("🪙 ${formatCoins(profile.coins)}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }

            RoyalModalPanel(title = "LUCKY DICE ARENA", ribbonRed = true) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 14.dp)
                ) {
                    DiceFaceCanvas(value = die1, skin = diceSkin, sizeDp = 76.dp, rotationDeg = rot)
                    DiceFaceCanvas(value = die2, skin = diceSkin, sizeDp = 76.dp, rotationDeg = -rot)
                }
                OutlinedArcadeText("TOTAL: ${die1 + die2}", fontSize = 24.sp, color = LudoPalette.GoldText)
                Spacer(Modifier.height(6.dp))
                Text(resultMsg, color = Color(0xFFBFDBFE), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            // 3 Prediction Zones
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                val zones = listOf(
                    Triple(0, "2–6 DOWN", "2X WIN"),
                    Triple(1, "LUCKY 7", "5X WIN"),
                    Triple(2, "8–12 UP", "2X WIN")
                )
                zones.forEach { (idx, title, mult) ->
                    val sel = selectedZone == idx
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (sel) listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom)
                                    else listOf(Color(0xFF1E3A8A), Color(0xFF0A1D4D))
                                )
                            )
                            .border(2.5.dp, if (sel) Color.White else LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                sound.playButtonClick()
                                selectedZone = idx
                            }
                            .padding(vertical = 14.dp)
                    ) {
                        OutlinedArcadeText(title, fontSize = 14.sp, color = Color.White)
                        Spacer(Modifier.height(4.dp))
                        Text(mult, color = if (sel) Color(0xFF451A03) else LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }

            // Free Coin Stake Chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(50, 100, 250, 500, 1000).forEach { amt ->
                    val sel = betAmount == amt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Color(0xFF16A34A) else Color(0xFF0A1D4D))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                sound.playButtonClick()
                                betAmount = amt
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$amt", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }

            RoyalGreenPillButton(
                text = if (rolling) "ROLLING..." else "🎲 ROLL DICE ($betAmount 🪙)",
                enabled = !rolling && profile.coins >= betAmount,
                onClick = {
                    scope.launch {
                        rolling = true
                        sound.playDiceRoll()
                        repeat(8) { step ->
                            die1 = Random.nextInt(1, 7)
                            die2 = Random.nextInt(1, 7)
                            rot = (step + 1) * 45f
                            delay(65)
                        }
                        rot = 0f
                        val d1 = Random.nextInt(1, 7)
                        val d2 = Random.nextInt(1, 7)
                        die1 = d1; die2 = d2
                        val sum = d1 + d2
                        val won = (selectedZone == 0 && sum < 7) || (selectedZone == 1 && sum == 7) || (selectedZone == 2 && sum > 7)
                        if (won) {
                            val profit = if (selectedZone == 1) betAmount * 4 else betAmount
                            onCoinsDelta(profit)
                            sound.playCoinReward()
                            resultMsg = "🎉 JACKPOT! Total $sum — Won +${formatCoins(profit)} 🪙!"
                        } else {
                            onCoinsDelta(-betAmount)
                            sound.playCapture()
                            resultMsg = "Total was $sum — Better luck next roll!"
                        }
                        rolling = false
                    }
                },
                modifier = Modifier.fillMaxWidth(0.85f).height(52.dp)
            )
        }
    }
}
