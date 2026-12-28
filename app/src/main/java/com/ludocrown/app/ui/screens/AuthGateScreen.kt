package com.ludocrown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.PlayerProfile
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import org.json.JSONObject

private enum class AuthTabMode(val label: String) {
    LOGIN("🔑 LOGIN"),
    REGISTER("✨ REGISTER"),
    FORGOT("🔓 FORGOT")
}

/**
 * 🔐 Full-Screen First-Launch Royal Auth Gate (Login / Register / Forgot Password / Guest)
 * Supports signed HMAC-SHA256 session tokens & instant multi-account switching on the same phone!
 */
@Composable
fun AuthGateScreen(
    profile: PlayerProfile,
    deviceId: String,
    dbApi: CloudDatabaseApi,
    onAuthSuccess: (playerObj: JSONObject, authToken: String, message: String, appliedGrantIds: List<String>) -> Unit,
    onContinueAsGuest: () -> Unit
) {
    var mode by remember { mutableStateOf(AuthTabMode.LOGIN) }
    var displayName by remember { mutableStateOf(if (profile.name.startsWith("Guest_")) "" else profile.name) }
    var identifier by remember { mutableStateOf(profile.linkedEmail) }
    var password by remember { mutableStateOf("") }
    var securityAnswer by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LudoBackgroundCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LudoCrownHeroLogo()
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x99061334))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    "🔐 SECURE ROYAL ACCOUNT • REAL CASH & CLOUD SYNC",
                    color = LudoPalette.GoldGlow,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(14.dp))

            val fieldColors = royalTextFieldColors()
            RoyalModalPanel(
                title = when (mode) {
                    AuthTabMode.LOGIN -> "SIGN IN TO LUDO CROWN"
                    AuthTabMode.REGISTER -> "CREATE ROYAL ACCOUNT"
                    AuthTabMode.FORGOT -> "RESET PASSWORD"
                },
                ribbonRed = true
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF061334))
                        .border(1.dp, LudoPalette.GlassBorderSoft, RoundedCornerShape(14.dp))
                        .padding(4.dp)
                ) {
                    AuthTabMode.entries.forEach { t ->
                        val sel = mode == t
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (sel) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom))
                                    else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .border(1.2.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                                .clickable { mode = t; statusMsg = ""; isError = false }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(t.label, color = if (sel) Color(0xFF111827) else Color(0xFFBFDBFE), fontWeight = FontWeight.Black, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (mode == AuthTabMode.REGISTER) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(18) },
                        label = { Text("Player Name (e.g. Suresh)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = { Text("Mobile Number or Email ID") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))

                if (mode == AuthTabMode.REGISTER || mode == AuthTabMode.FORGOT) {
                    OutlinedTextField(
                        value = securityAnswer,
                        onValueChange = { securityAnswer = it },
                        label = { Text(if (mode == AuthTabMode.REGISTER) "Recovery Word (e.g. City / Pet Name)" else "Your Recovery Word") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (mode == AuthTabMode.FORGOT) "New Password / PIN (4+ chars)" else "Password / PIN (4+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                RoyalGreenPillButton(
                    text = when {
                        busy -> "⏳ VERIFYING..."
                        mode == AuthTabMode.LOGIN -> "🚀 LOGIN & RESTORE WALLET"
                        mode == AuthTabMode.REGISTER -> "✨ REGISTER & PLAY NOW"
                        else -> "🔓 RESET PASSWORD & LOGIN"
                    },
                    onClick = {
                        if (busy) return@RoyalGreenPillButton
                        busy = true
                        statusMsg = ""
                        isError = false
                        if (mode == AuthTabMode.FORGOT) {
                            dbApi.forgotPasswordMongo(identifier.trim(), securityAnswer.trim(), password.trim()) { ok, msg, tok, plObj, gids ->
                                busy = false
                                statusMsg = msg
                                isError = !ok
                                if (ok && plObj != null) onAuthSuccess(plObj, tok, msg, gids)
                            }
                        } else {
                            // Only pass oldPlayerId when migrating a true Guest account (NEVER a registered account!)
                            val guestId = if (profile.linkedEmail.isBlank()) profile.name else ""
                            dbApi.authAccount(
                                action = if (mode == AuthTabMode.REGISTER) "REGISTER" else "LOGIN",
                                identifier = identifier.trim(),
                                password = password.trim(),
                                name = displayName.trim(),
                                deviceId = deviceId,
                                oldPlayerId = guestId,
                                profile = profile,
                                securityAnswer = securityAnswer.trim()
                            ) { ok, msg, tok, plObj, gids ->
                                busy = false
                                statusMsg = msg
                                isError = !ok
                                if (ok && plObj != null) onAuthSuccess(plObj, tok, msg, gids)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (statusMsg.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        statusMsg,
                        color = if (isError) Color(0xFFFCA5A5) else Color(0xFF4ADE80),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(12.dp))
                RoyalBluePillButton(
                    text = "👤 CONTINUE AS GUEST",
                    onClick = onContinueAsGuest,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
