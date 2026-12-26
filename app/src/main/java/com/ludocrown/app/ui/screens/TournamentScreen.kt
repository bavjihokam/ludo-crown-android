package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

/**
 * 8-Player Royal Knockout Tournament Bracket (Quarterfinal -> Semifinal -> Grand Final!)
 */
@Composable
fun TournamentScreen(
    profile: PlayerProfile,
    currentRound: Int, // 0 = QF, 1 = SF, 2 = Final, 3 = Champion!
    onPlayRound: (GameLaunchConfig) -> Unit,
    onResetTournament: () -> Unit,
    onBack: () -> Unit
) {
    val roundTitles = listOf("Quarterfinal", "Semifinal", "Grand Final", "👑 TOURNAMENT CHAMPION!")
    val rivals = listOf("Rohan_King", "Priya_Ace", "Grandmaster_Vikram")

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GoldBackButton(onClick = onBack)
                OutlinedArcadeText("ROYAL TOURNAMENT", fontSize = 19.sp, color = LudoPalette.GoldText)
                Text("🏆", fontSize = 26.sp)
            }

            Spacer(Modifier.height(14.dp))

            RoyalModalPanel(title = "CROWN CUP • 8 PLAYERS", ribbonRed = true) {
                Text(
                    "Win 3 knockout Quick Ludo rounds to claim the 5,000 🪙 Trophy!",
                    color = Color(0xFFBFDBFE),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))

                // 3-Stage Bracket Visual
                listOf(0, 1, 2).forEach { stage ->
                    val done = currentRound > stage
                    val active = currentRound == stage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    done -> Color(0xFF14532D)
                                    active -> Color(0xFF1D4ED8)
                                    else -> Color(0xFF0A1D4D)
                                }
                            )
                            .border(2.dp, if (active) LudoPalette.GoldGlow else LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("ROUND ${stage + 1}: ${roundTitles[stage]}", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            Text("${profile.name}  VS  ${rivals[stage]}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Text(
                            text = when {
                                done -> "✅ WON"
                                active -> "⚔️ READY"
                                else -> "🔒 LOCKED"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (currentRound < 3) {
                    RoyalGreenPillButton(
                        text = "⚔️ PLAY ${roundTitles[currentRound].uppercase()}",
                        onClick = {
                            val seats = listOf(
                                PlayerSeatConfig(LudoColor.BLUE, profile.name, isBot = false),
                                PlayerSeatConfig(LudoColor.GREEN, rivals[currentRound], isBot = true)
                            )
                            onPlayRound(
                                GameLaunchConfig(
                                    matchType = MatchType.TOURNAMENT,
                                    variant = LudoRuleVariant.QUICK,
                                    boardShape = BoardShape.FOUR_PLAYER,
                                    seats = seats,
                                    prizePool = if (currentRound == 2) 5000 else 1000,
                                    tournamentRound = currentRound
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(0.88f)
                    )
                } else {
                    OutlinedArcadeText("🏆 YOU WON THE CROWN CUP! 🏆", fontSize = 16.sp, color = LudoPalette.GoldText)
                    Spacer(Modifier.height(12.dp))
                    RoyalBluePillButton("Start New Cup", onResetTournament, modifier = Modifier.fillMaxWidth(0.75f))
                }
            }
        }
    }
}
