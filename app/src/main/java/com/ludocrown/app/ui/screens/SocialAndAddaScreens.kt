package com.ludocrown.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ludocrown.app.data.*
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.network.CloudVoiceManager
import com.ludocrown.app.network.LanMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette

/**
 * Exact Ludo King SOCIAL Tab (`06_tab_social.png`):
 * - CHATS | FRIENDS | LAST PLAYED tabs
 * - Add Friend + Search icons
 * - 1-on-1 Chat Thread + WhatsApp Invite CTA
 */
@Composable
fun SocialTabScreen(
    profile: PlayerProfile,
    friends: List<FriendEntry>,
    history: List<MatchRecord>,
    chatMessages: Map<String, List<ChatMsg>>,
    onSendMessage: (friendId: String, text: String) -> Unit,
    onAddFriend: (String) -> Unit,
    onChallengeFriend: (FriendEntry) -> Unit
) {
    val context = LocalContext.current
    var selectedSubTab by remember { mutableIntStateOf(0) } // 0=CHATS, 1=FRIENDS, 2=LAST PLAYED
    var openChatFriend by remember { mutableStateOf<FriendEntry?>(null) }
    var draftMsg by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var newFriendName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header Row (Exact `06_tab_social.png` style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E2C6C))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedArcadeText("SOCIAL", fontSize = 20.sp, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2563EB))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .clickable { showAddDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Add", tint = LudoPalette.GoldText, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2563EB))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp))
                        .clickable { showSearch = !showSearch },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = LudoPalette.GoldText, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search friends...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // 3 Sub-Tabs: CHATS | FRIENDS | LAST PLAYED
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("CHATS", "FRIENDS", "LAST PLAYED").forEachIndexed { idx, title ->
                val active = selectedSubTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .background(
                            if (active) Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom))
                            else Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF13337A)))
                        )
                        .border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .clickable {
                            selectedSubTab = idx
                            openChatFriend = null
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OutlinedArcadeText(title, fontSize = 13.sp, color = Color.White)
                }
            }
        }

        val filteredFriends = friends.filter { it.name.contains(searchQuery, ignoreCase = true) }

        if (openChatFriend != null) {
            // Active 1-on-1 Chat View
            val friend = openChatFriend!!
            val msgs = chatMessages[friend.id].orEmpty()
            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    GoldBackButton(onClick = { openChatFriend = null })
                    Spacer(Modifier.width(10.dp))
                    Text("${friend.avatarEmoji} ${friend.name}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    RoyalGreenPillButton("⚔ PLAY", { onChallengeFriend(friend) })
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(msgs) { m ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (m.isMe) Alignment.CenterEnd else Alignment.CenterStart) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 260.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (m.isMe) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Text(m.text, color = Color.White, fontSize = 13.sp)
                                Text(m.timeLabel, color = Color(0xFF93C5FD), fontSize = 9.sp)
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    OutlinedTextField(
                        value = draftMsg,
                        onValueChange = { draftMsg = it },
                        placeholder = { Text("Type a message...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            if (draftMsg.isNotBlank()) {
                                onSendMessage(friend.id, draftMsg)
                                draftMsg = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF16A34A))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (selectedSubTab) {
                    0, 1 -> {
                        items(filteredFriends) { f ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0E2C6C))
                                    .border(1.5.dp, Color(0xFF3B82F6), RoundedCornerShape(12.dp))
                                    .clickable { openChatFriend = f }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1D4ED8))
                                                .border(2.dp, LudoPalette.GoldBorder, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(f.avatarEmoji, fontSize = 24.sp)
                                        }
                                        if (f.online) {
                                            Box(
                                                modifier = Modifier
                                                    .size(11.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF22C55E))
                                                    .border(1.5.dp, Color.White, CircleShape)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text("${f.name}  (Lv.${f.level})", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                        Text(f.lastMessage, color = Color(0xFFBFDBFE), fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                                RoyalGreenPillButton(
                                    text = if (selectedSubTab == 0) "CHAT" else "PLAY",
                                    onClick = { if (selectedSubTab == 0) openChatFriend = f else onChallengeFriend(f) }
                                )
                            }
                        }
                        item {
                            Spacer(Modifier.height(10.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text("INVITE & ADD FRIEND TO CHAT, TALK & PLAY", color = Color(0xFFBFDBFE), fontWeight = FontWeight.Black, fontSize = 12.sp, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(8.dp))
                                RoyalGreenPillButton(
                                    text = "📲 INVITE ON WHATSAPP",
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Come play Ludo Crown with me! 🎲👑 Add me: ${profile.name}")
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Invite Friends"))
                                    }
                                )
                            }
                        }
                    }

                    2 -> {
                        if (history.isEmpty()) {
                            item {
                                Text("Play a match to see your Last Played opponents here!", color = Color(0xFFBFDBFE), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
                            }
                        } else {
                            items(history) { h ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0E2C6C))
                                        .border(1.5.dp, LudoPalette.GoldBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("vs ${h.opponentName}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                                        Text("${h.modeLabel} • Rank #${h.rank}", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                                    }
                                    Text(
                                        if (h.won) "🏆 +${h.coinsDelta} 🪙" else "${h.coinsDelta} 🪙",
                                        color = if (h.won) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add New Friend") },
            text = {
                OutlinedTextField(
                    value = newFriendName,
                    onValueChange = { newFriendName = it },
                    label = { Text("Friend Username") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newFriendName.isNotBlank()) {
                        onAddFriend(newFriendName)
                        newFriendName = ""
                        showAddDialog = false
                    }
                }) { Text("ADD") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("CANCEL") } }
        )
    }
}

/**
 * ADDA VOICE ROOMS Tab — Real interactive Voice & Text Lounge Rooms (no artificial lock gate — unlocked from Level 1!)
 */
@Composable
fun AddaTabScreen(
    profile: PlayerProfile,
    rooms: List<AddaRoom>,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    cloudVoice: CloudVoiceManager,
    onCreateRoom: (String, String) -> Unit,
    onQuickPlayFromAdda: () -> Unit
) {
    val netState by lanManager.state.collectAsState()
    val voiceState by cloudVoice.state.collectAsState()
    var activeRoom by remember { mutableStateOf<AddaRoom?>(null) }
    var roomChat by remember { mutableStateOf(listOf("Host: Welcome to Ludo Crown Global 4G/5G Voice Adda! 🎙️🎲", "Priya99: Anyone ready for 4P Classic?")) }
    var msgDraft by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newTopic by remember { mutableStateOf("") }

    LaunchedEffect(activeRoom) {
        val rm = activeRoom ?: return@LaunchedEffect
        cloudManager.joinAddaChannel(rm.id, profile.name)
        cloudVoice.joinVoiceChannel(rm.id)
        cloudManager.onRoomEvent = { topic, payload ->
            if (topic.endsWith(rm.id) && payload.startsWith("ADDA_MSG|")) {
                roomChat = roomChat + payload.removePrefix("ADDA_MSG|")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        if (activeRoom == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedArcadeText("🎙️ LUDO ADDA", fontSize = 20.sp, color = LudoPalette.GoldText)
                RoyalGreenPillButton("+ CREATE", { showCreate = true })
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                items(rooms) { room ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0A1D4D))))
                            .border(2.dp, LudoPalette.GoldBorder, RoundedCornerShape(14.dp))
                            .clickable { activeRoom = room }
                            .padding(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(room.title, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
                            Text("🎧 ${room.listeners}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(room.topic, color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Host: ${room.hostName} • ${room.language}", color = Color(0xFFBFDBFE), fontSize = 11.sp)
                            Text("JOIN ROOM →", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            val room = activeRoom!!
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                GoldBackButton(onClick = {
                    lanManager.setMicEnabled(false)
                    cloudVoice.setMicLive(false, profile.name)
                    activeRoom = null
                })
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(room.title, color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 15.sp)
                    Text("🎧 ${room.listeners + 1} in Voice Lounge", color = Color(0xFF4ADE80), fontSize = 11.sp)
                }
                RoyalGreenPillButton("🎲 PLAY", onQuickPlayFromAdda)
            }
            Spacer(Modifier.height(10.dp))

            // Speaker Stage
            RoyalModalPanel(title = "VOICE STAGE") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    (room.speakers + profile.name).distinct().take(4).forEach { sp ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (sp == profile.name && netState.micEnabled) Color(0xFF16A34A) else Color(0xFF1D4ED8))
                                    .border(2.5.dp, LudoPalette.GoldBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🎙️", fontSize = 22.sp)
                            }
                            Text(sp, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val liveMic = voiceState.micLive || netState.micEnabled
                if (voiceState.activeSpeakerName != null) {
                    Text("🔊 Speaking: ${voiceState.activeSpeakerName}", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(4.dp))
                }
                RoyalBluePillButton(
                    text = if (liveMic) "🎙️ 4G/5G MIC ON (LIVE)" else "🔇 TAP TO SPEAK (4G/5G)",
                    onClick = {
                        val next = !liveMic
                        lanManager.setMicEnabled(next)
                        cloudVoice.setMicLive(next, profile.name)
                    },
                    modifier = Modifier.fillMaxWidth(0.82f)
                )
            }

            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(roomChat) { line ->
                    Text(
                        line,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0A1D4D))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                OutlinedTextField(
                    value = msgDraft,
                    onValueChange = { msgDraft = it },
                    placeholder = { Text("Say something in Adda...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (msgDraft.isNotBlank()) {
                            val clean = msgDraft.trim()
                            roomChat = roomChat + "${profile.name}: $clean"
                            cloudManager.sendAddaChat(room.id, profile.name, clean)
                            msgDraft = ""
                        }
                    },
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF16A34A))
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Voice Adda Room") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Room Name") }, singleLine = true)
                    OutlinedTextField(value = newTopic, onValueChange = { newTopic = it }, label = { Text("Topic") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateRoom(newTitle, newTopic)
                    newTitle = ""; newTopic = ""; showCreate = false
                }) { Text("CREATE") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("CANCEL") } }
        )
    }
}
