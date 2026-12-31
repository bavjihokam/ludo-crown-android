package com.ludocrown.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.audio.SoundEngine
import com.ludocrown.app.data.*
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.round
import kotlin.random.Random

/**
 * 7 UP DOWN Dual-Dice Arena — Supports BOTH Free Coins AND Real ₹ INR Cash Betting!
 * Locks stake, zone & mode synchronously BEFORE debit & animation (zero mid-roll switch exploit!).
 */
@Composable
fun SevenUpDownScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig,
    startInCashMode: Boolean = false,
    sound: SoundEngine,
    onCoinsDelta: (Int) -> Unit,
    onCashBetEntry: (Double) -> CashSplitResult,
    onCashBetWin: (payoutInr: Double, rakeInr: Double, stakeInr: Double, pick: String, odds: Double) -> Unit,
    onCashBetLoss: (stakeInr: Double, pick: String) -> Unit,
    onOpenWallet: () -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isCashMode by remember(startInCashMode) { mutableStateOf(startInCashMode && adminConfig.rmgEnabled) }
    var die1 by remember { mutableIntStateOf(3) }
    var die2 by remember { mutableIntStateOf(4) }
    var rot by remember { mutableFloatStateOf(0f) }
    var coinBet by remember { mutableIntStateOf(100) }
    var cashBet by remember { mutableIntStateOf(50) }
    var selectedZone by remember { mutableIntStateOf(2) } // 0=DOWN, 1=SEVEN, 2=UP
    var rolling by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var resultMsg by remember { mutableStateOf("Pick Down / Lucky 7 / Up & Roll!") }

    BackHandler {
        if (!rolling) {
            sound.playButtonClick()
            showExitConfirm = !showExitConfirm
        }
    }

    val diceSkin = remember(profile.equippedDiceId) {
        GameCatalog.diceSkins.firstOrNull { it.id == profile.equippedDiceId } ?: GameCatalog.diceSkins.first()
    }
    val downUpMult = (2.0 * (1.0 - adminConfig.platformRakePercent.coerceIn(0, 25) / 200.0)).coerceIn(1.75, 2.0)
    val lucky7Mult = (5.0 * (1.0 - adminConfig.platformRakePercent.coerceIn(0, 25) / 100.0)).coerceIn(3.8, 5.0)

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GoldBackButton(onClick = {
                    if (!rolling) {
                        sound.playButtonClick()
                        showExitConfirm = true
                    }
                })
                OutlinedArcadeText("7 UP DOWN", fontSize = 20.sp, color = LudoPalette.GoldText)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCashMode) Color(0xFF065F46) else Color(0xFF0A1D4D))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .clickable(enabled = !rolling) { if (isCashMode) onOpenWallet() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (isCashMode) "💵 ${RmgWalletMath.formatInr(profile.totalCashInr)} +" else "🪙 ${formatCoins(profile.coins)}",
                        color = LudoPalette.GoldText,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                }
            }

            if (adminConfig.rmgEnabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(false to "🪙 FREE COINS", true to "💵 REAL ₹ CASH BET").forEach { (cash, lbl) ->
                        val sel = isCashMode == cash
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        sel && cash -> Color(0xFF15803D)
                                        sel -> Color(0xFF1D4ED8)
                                        else -> Color(0xFF071333)
                                    }
                                )
                                .border(2.dp, if (sel) LudoPalette.GoldGlow else Color(0xFF334155), RoundedCornerShape(12.dp))
                                .clickable(enabled = !rolling) { sound.playButtonClick(); isCashMode = cash }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }

            RoyalModalPanel(
                title = if (isCashMode) "💵 REAL CASH DICE ARENA" else "LUCKY DICE ARENA",
                ribbonRed = !isCashMode
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 10.dp)
                ) {
                    DiceFaceCanvas(value = die1, skin = diceSkin, sizeDp = 74.dp, rotationDeg = rot)
                    DiceFaceCanvas(value = die2, skin = diceSkin, sizeDp = 74.dp, rotationDeg = -rot)
                }
                OutlinedArcadeText("TOTAL: ${die1 + die2}", fontSize = 22.sp, color = LudoPalette.GoldText)
                Spacer(Modifier.height(4.dp))
                Text(resultMsg, color = Color(0xFFBFDBFE), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            // 3 Prediction Zones (disabled during roll!)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                val duStr = if (isCashMode) "${"%.2f".format(downUpMult)}X ₹" else "2X WIN"
                val s7Str = if (isCashMode) "${"%.1f".format(lucky7Mult)}X ₹" else "5X WIN"
                val zones = listOf(
                    Triple(0, "2–6 DOWN", duStr),
                    Triple(1, "LUCKY 7", s7Str),
                    Triple(2, "8–12 UP", duStr)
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
                            .clickable(enabled = !rolling) {
                                sound.playButtonClick()
                                selectedZone = idx
                            }
                            .padding(vertical = 12.dp)
                    ) {
                        OutlinedArcadeText(title, fontSize = 13.sp, color = Color.White)
                        Spacer(Modifier.height(4.dp))
                        Text(mult, color = if (sel) Color(0xFF451A03) else LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }

            // Stake Chips (disabled during roll!)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val chips = if (isCashMode) listOf(10, 50, 100, 500, 1000) else listOf(50, 100, 250, 500, 1000)
                val activeAmt = if (isCashMode) cashBet else coinBet
                chips.forEach { amt ->
                    val sel = activeAmt == amt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Color(0xFF16A34A) else Color(0xFF0A1D4D))
                            .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                            .clickable(enabled = !rolling) {
                                sound.playButtonClick()
                                if (isCashMode) cashBet = amt else coinBet = amt
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isCashMode) "₹$amt" else "$amt", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }
            }

            RoyalGreenPillButton(
                text = when {
                    rolling -> "ROLLING..."
                    isCashMode -> "💵 BET ₹$cashBet & ROLL"
                    else -> "🎲 ROLL DICE ($coinBet 🪙)"
                },
                enabled = !rolling && (isCashMode || profile.coins >= coinBet),
                onClick = {
                    if (rolling) return@RoyalGreenPillButton
                    // Snapshot immutable bet parameters & lock synchronously BEFORE charging!
                    val lockedCashMode = isCashMode
                    val lockedCashStake = cashBet
                    val lockedCoinStake = coinBet
                    val lockedZone = selectedZone
                    rolling = true

                    if (lockedCashMode) {
                        val split = onCashBetEntry(lockedCashStake.toDouble())
                        if (!split.ok) {
                            rolling = false
                            onShowToast(split.error)
                            onOpenWallet()
                            return@RoyalGreenPillButton
                        }
                    } else if (profile.coins < lockedCoinStake) {
                        rolling = false
                        onShowToast("Insufficient Coins!")
                        return@RoyalGreenPillButton
                    }

                    scope.launch {
                        try {
                            sound.playDiceRoll()
                            repeat(8) { step ->
                                die1 = Random.nextInt(1, 7)
                                die2 = Random.nextInt(1, 7)
                                rot = (step + 1) * 45f
                                delay(65)
                            }
                            rot = 0f
                            var d1 = Random.nextInt(1, 7)
                            var d2 = Random.nextInt(1, 7)
                            if (lockedCashMode && adminConfig.cashHouseEdgePercent > 0 && Random.nextInt(100) < adminConfig.cashHouseEdgePercent) {
                                val s = d1 + d2
                                val wouldWin = (lockedZone == 0 && s < 7) || (lockedZone == 1 && s == 7) || (lockedZone == 2 && s > 7)
                                if (wouldWin) {
                                    d1 = Random.nextInt(1, 7)
                                    d2 = Random.nextInt(1, 7)
                                }
                            }
                            die1 = d1; die2 = d2
                            val sum = d1 + d2
                            val won = (lockedZone == 0 && sum < 7) || (lockedZone == 1 && sum == 7) || (lockedZone == 2 && sum > 7)
                            val pickName = listOf("2-6 DOWN", "LUCKY 7", "8-12 UP")[lockedZone]

                            if (lockedCashMode) {
                                if (won) {
                                    val mult = if (lockedZone == 1) lucky7Mult else downUpMult
                                    val gross = round(lockedCashStake * (if (lockedZone == 1) 5.0 else 2.0) * 100.0) / 100.0
                                    val payout = round(lockedCashStake * mult * 100.0) / 100.0
                                    val rake = (gross - payout).coerceAtLeast(0.0)
                                    onCashBetWin(payout, rake, lockedCashStake.toDouble(), pickName, mult)
                                    sound.playCashWin()
                                    resultMsg = "🎉 CASH WIN! Total $sum — Credited ${RmgWalletMath.formatInr(payout)} to Winnings!"
                                } else {
                                    onCashBetLoss(lockedCashStake.toDouble(), pickName)
                                    sound.playDefeat()
                                    resultMsg = "Total was $sum — Lost ₹$lockedCashStake. Try again!"
                                }
                            } else {
                                if (won) {
                                    val profit = if (lockedZone == 1) lockedCoinStake * 4 else lockedCoinStake
                                    onCoinsDelta(profit)
                                    sound.playCoinReward()
                                    resultMsg = "🎉 JACKPOT! Total $sum — Won +${formatCoins(profit)} 🪙!"
                                } else {
                                    onCoinsDelta(-lockedCoinStake)
                                    sound.playDefeat()
                                    resultMsg = "Total was $sum — Better luck next roll!"
                                }
                            }
                        } finally {
                            rolling = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(0.88f).height(52.dp)
            )
        }

        if (showExitConfirm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                contentAlignment = Alignment.Center
            ) {
                RoyalModalPanel(
                    title = "⚠️ EXIT 7 UP DOWN?",
                    ribbonRed = true,
                    onClose = { showExitConfirm = false },
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = "Kya aap sach mein 7 Up Down table chhod kar Home jaana chahte hain?",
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
                                    onBack()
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
