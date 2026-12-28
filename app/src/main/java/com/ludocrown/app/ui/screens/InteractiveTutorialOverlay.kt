package com.ludocrown.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ludocrown.app.data.AppStrings
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

/**
 * Step-by-Step Interactive Guided Ludo Tutorial with animated bouncing hand pointer!
 */
@Composable
fun InteractiveTutorialOverlay(
    language: String,
    onFinishAndPlayDemo: () -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val inf = rememberInfiniteTransition(label = "tutHand")
    val bounceY by inf.animateFloat(
        initialValue = 0f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "bounce"
    )

    val steps = remember(language) {
        if (language == "हिन्दी") listOf(
            Triple("🎲", "स्टेप 1: पासा फेंकें", "अपनी बारी पर चमकते हुए 3D पासे को दबाएँ। घर से गोटी निकालने के लिए 6 लाएँ (या Quick/Rush में 1 गोटी पहले से बाहर होती है)!"),
            Triple("📍", "स्टेप 2: गोटी आगे बढ़ाएँ", "चमकती हुई गोटी पर टैप करें। अगर सिर्फ 1 चाल संभव है, तो गोटी अपने-आप आगे बढ़ जाएगी!"),
            Triple("⭐", "स्टेप 3: सेफ़ स्टार (☆)", "रंगीन स्टार्ट और स्टार (☆) खानों पर कोई भी खिलाड़ी आपकी गोटी नहीं काट सकता।"),
            Triple("💥", "स्टेप 4: कट और बोनस रोल", "विरोधी की गोटी काटने या अपनी गोटी घर (Home) पहुँचाने पर आपको तुरंत 1 एक्स्ट्रा बोनस रोल मिलता है!"),
            Triple("🏆", "स्टेप 5: जीत और पावर-अप्स", "Classic में 4 गोटियाँ और Quick/Rush में 2 गोटियाँ केंद्र में पहुँचाकर जीतें। Popular Mode में Re-Roll और Shield भी मिलते हैं!")
        ) else listOf(
            Triple("🎲", "Step 1: Tap the 3D Dice", "On your turn, tap the glowing 3D Dice box! Roll a 6 to release a token from your home yard (or start 1 token out in Quick/Rush/Boost)."),
            Triple("📍", "Step 2: Move Glowing Tokens", "Tap any pulsing highlighted token to hop forward. When only 1 legal move exists, smart auto-move moves it smoothly for you!"),
            Triple("⭐", "Step 3: Safe Star Squares (☆)", "Colored Start squares and Star (☆) squares are 100% safe zones — opponents cannot capture you there."),
            Triple("💥", "Step 4: Captures & Bonus Rolls", "Land on an opponent's pawn on a normal tile to send it back to yard and earn a FREE bonus dice roll! Watch out: three 6s in a row forfeit the turn."),
            Triple("👑", "Step 5: Reach Center & Power-Ups", "Race tokens into your colored home column & center triangle to win! Try Popular Mode for Re-Roll & Shield power-ups, plus 5P & 6P Star Boards!")
        )
    }

    val (icon, title, body) = steps[step]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        RoyalModalPanel(
            title = AppStrings.tr(language, "tutorial_title"),
            ribbonRed = true,
            onClose = onDismiss,
            modifier = Modifier.padding(18.dp)
        ) {
            // Step Dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .size(if (i == step) 12.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (i == step) LudoPalette.GoldText else Color(0xFF475569))
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            // Animated Visual Stage + Bouncing Hand Pointer
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0A1D4D))))
                    .border(2.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, fontSize = 52.sp)
                Text(
                    "👆",
                    fontSize = 30.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = (-6).dp, y = bounceY.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            OutlinedArcadeText(title, fontSize = 17.sp, color = LudoPalette.GoldText, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            Text(
                body,
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (step > 0) {
                    RoyalBluePillButton("← Back", { step-- }, modifier = Modifier.weight(1f))
                }
                if (step < steps.lastIndex) {
                    RoyalGreenPillButton("Next →", { step++ }, modifier = Modifier.weight(1.2f))
                } else {
                    RoyalGreenPillButton("🎮 PLAY NOW!", onFinishAndPlayDemo, modifier = Modifier.weight(1.4f))
                }
            }
        }
    }
}
