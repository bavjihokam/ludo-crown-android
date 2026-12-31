package com.ludocrown.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import com.ludocrown.app.network.CloudDatabaseApi
import com.ludocrown.app.network.CloudMultiplayerManager
import com.ludocrown.app.network.CloudVoiceManager
import com.ludocrown.app.network.LanMultiplayerManager
import com.ludocrown.app.ui.components.*
import com.ludocrown.app.ui.theme.LudoPalette
import kotlinx.coroutines.delay

/**
 * Exact Ludo King SOCIAL Tab (`06_tab_social.png`):
 * - CHATS | FRIENDS | LAST PLAYED tabs
 * - Add Friend + Search icons
 * - 1-on-1 Chat Thread + WhatsApp Invite CTA
 */
@Composable
fun SocialTabScreen(
    profile: PlayerProfile,
    adminConfig: AdminLiveConfig = AdminLiveConfig(),
    friends: List<FriendEntry>,
    history: List<MatchRecord>,
    chatMessages: Map<String, List<ChatMsg>>,
    dbApi: CloudDatabaseApi,
    onSendMessage: (friendId: String, text: String) -> Unit,
    onAddFriend: (String) -> Unit,
    onChallengeFriend: (FriendEntry) -> Unit,
    onJoinInvitedRoom: (roomCode: String) -> Unit,
    onLaunchRoomDirectly: (ActiveRoomInfo, Int) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val myPlayerId = profile.linkedEmail.ifBlank { profile.name }
    val isChatMuted = adminConfig.mutedUsernames.any { it.equals(profile.name, true) || it.equals(myPlayerId, true) }
    var selectedSubTab by remember { mutableIntStateOf(0) } // 0=CHATS, 1=FRIENDS, 2=LAST PLAYED
    var friendsFilterTab by remember { mutableIntStateOf(0) } // 0=Buddies, 1=Facebook, 2=Requests, 3=Blocked
    var searchGenderFilter by remember { mutableStateOf("ALL") } // ALL | MALE | FEMALE | OTHER
    var openChatFriend by remember { mutableStateOf<FriendEntry?>(null) }
    var draftMsg by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var newFriendName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var pendingInviteRoomCode by remember { mutableStateOf<String?>(null) }
    var pendingInviteFriendName by remember { mutableStateOf("") }
    var launchedInviteCode by remember { mutableStateOf("") }

    // 100% Real Multi-Device MongoDB Friends, Requests & Chat State
    var realFriends by remember { mutableStateOf<List<FriendEntry>>(emptyList()) }
    var incomingReqs by remember { mutableStateOf<List<FriendEntry>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<SocialSearchUser>>(emptyList()) }
    var activeThread by remember { mutableStateOf<List<ChatMsg>>(emptyList()) }

    fun refreshSocial(q: String = "") {
        dbApi.fetchSocialFromMongo(myPlayerId, q) { fList, inc, res ->
            realFriends = fList
            incomingReqs = inc
            searchResults = res
        }
    }

    LaunchedEffect(myPlayerId, selectedSubTab) {
        refreshSocial(if (showSearch) searchQuery else "")
    }

    LaunchedEffect(openChatFriend?.id) {
        val peer = openChatFriend ?: return@LaunchedEffect
        while (openChatFriend?.id == peer.id) {
            dbApi.fetchChatThreadMongo(myPlayerId, peer.id) { activeThread = it }
            delay(3000)
        }
    }

    // Poll pending 1-on-1 DM room invite so the INVITER automatically launches into the match when the friend taps JOIN!
    LaunchedEffect(pendingInviteRoomCode) {
        val code = pendingInviteRoomCode ?: return@LaunchedEffect
        while (pendingInviteRoomCode == code && launchedInviteCode != code) {
            delay(2000)
            dbApi.pollRoomByCode(code) { updated ->
                if (updated != null && updated.players.size >= 2 && launchedInviteCode != code) {
                    launchedInviteCode = code
                    pendingInviteRoomCode = null
                    onLaunchRoomDirectly(updated, 0)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Exact Ludo King SOCIAL Header (Screenshots #20-#22!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E2C6C))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedArcadeText("SOCIAL", fontSize = 20.sp, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("💎 ${profile.diamonds}  🪙 ${formatCoins(profile.coins)}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF2563EB))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(9.dp))
                        .clickable { showAddDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Add", tint = LudoPalette.GoldText, modifier = Modifier.size(19.dp))
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF2563EB))
                        .border(1.5.dp, LudoPalette.GoldBorder, RoundedCornerShape(9.dp))
                        .clickable { showSearch = !showSearch },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = LudoPalette.GoldText, modifier = Modifier.size(19.dp))
                }
            }
        }

        // Exact Ludo King SEARCH PLAYERS Panel with MALE / FEMALE / OTHER Filters (Screenshot #23!)
        if (showSearch) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A1D4D))
                    .border(1.dp, LudoPalette.GoldBorder.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    OutlinedArcadeText("SEARCH PLAYERS", fontSize = 16.sp, color = Color.White)
                    Text(
                        "✖ CLOSE",
                        color = Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { showSearch = false }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it; if (it.length >= 2) refreshSocial(it) },
                        placeholder = { Text("🔍 Search List (Name or LC-ID)", color = Color(0xFF64748B), fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color(0xFFE0F2FE),
                            unfocusedContainerColor = Color(0xFFE0F2FE),
                            focusedBorderColor = LudoPalette.GoldGlow,
                            unfocusedBorderColor = Color(0xFF60A5FA)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    RoyalGreenPillButton("Search", { refreshSocial(searchQuery) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("MALE" to "👤 MALE", "FEMALE" to "👩 FEMALE", "OTHER" to "🌼 OTHER").forEach { (key, lbl) ->
                        val active = searchGenderFilter == key
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color(0xFFFEF08A) else Color(0xFFE0F2FE))
                                .border(1.5.dp, if (active) LudoPalette.GoldBorder else Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                                .clickable { searchGenderFilter = if (active) "ALL" else key }
                                .padding(vertical = 6.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(if (active) "🔘 $lbl" else "⚪ $lbl", color = Color(0xFF0F172A), fontWeight = FontWeight.Black, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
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

        val filteredFriends = realFriends.filter {
            searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) || it.userCode.contains(searchQuery, ignoreCase = true)
        }

        if (openChatFriend != null) {
            val friend = openChatFriend!!
            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    GoldBackButton(onClick = { openChatFriend = null })
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${friend.avatarEmoji} ${friend.name}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
                        Text(if (friend.online) "🟢 Online Now" else "⚪ Offline", color = if (friend.online) Color(0xFF4ADE80) else Color(0xFF94A3B8), fontSize = 10.sp)
                    }
                    RoyalGreenPillButton("🎲 INVITE", {
                        if (isChatMuted) {
                            onShowToast("🔇 You are currently muted by Admin.")
                            return@RoyalGreenPillButton
                        }
                        val code = "FRN${(100000..999999).random()}"
                        dbApi.createPrivateRoom(code, myPlayerId, profile.name, 2, "SUPREME") { ok, _, err ->
                            if (ok) {
                                launchedInviteCode = ""
                                pendingInviteRoomCode = code
                                pendingInviteFriendName = friend.name
                                dbApi.sendChatMsgMongo(
                                    fromId = myPlayerId,
                                    fromName = profile.name,
                                    toId = friend.id,
                                    text = "🎲 Let's play Supreme Score Ludo!",
                                    inviteRoomCode = code,
                                    inviteModeLabel = "Supreme 1v1"
                                ) {
                                    dbApi.fetchChatThreadMongo(myPlayerId, friend.id) { activeThread = it }
                                }
                                onShowToast("🎲 Room $code invite sent! Waiting for ${friend.name} to join...")
                            } else {
                                onShowToast(err.ifBlank { "Unable to create invite room" })
                            }
                        }
                    })
                }
                if (pendingInviteRoomCode != null) {
                    val waitCode = pendingInviteRoomCode!!
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF064E3B))
                            .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "⏳ Waiting for $pendingInviteFriendName to join $waitCode...",
                            color = LudoPalette.GoldText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "✖ Cancel",
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.clickable {
                                dbApi.leaveRoom(waitCode, myPlayerId)
                                pendingInviteRoomCode = null
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(activeThread) { m ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (m.isMe) Alignment.CenterEnd else Alignment.CenterStart) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 265.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (m.isMe) Color(0xFF1D4ED8) else Color(0xFF0A1D4D))
                                    .border(1.dp, if (m.inviteRoomCode.isNotBlank()) LudoPalette.GoldGlow else LudoPalette.GoldBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(m.text, color = Color.White, fontSize = 13.sp, fontWeight = if (m.inviteRoomCode.isNotBlank()) FontWeight.Black else FontWeight.Normal)
                                if (m.inviteRoomCode.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF15803D))
                                            .clickable { onJoinInvitedRoom(m.inviteRoomCode) }
                                            .padding(vertical = 7.dp, horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("🚀 JOIN ROOM ${m.inviteRoomCode}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    }
                                }
                                Text(m.timeLabel, color = Color(0xFF93C5FD), fontSize = 9.sp)
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    OutlinedTextField(
                        value = draftMsg,
                        onValueChange = { draftMsg = it },
                        placeholder = { Text("Type a real message...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            if (isChatMuted) {
                                onShowToast("🔇 Chat muted by Super Admin")
                                return@IconButton
                            }
                            if (draftMsg.isNotBlank()) {
                                val txt = draftMsg.trim()
                                draftMsg = ""
                                dbApi.sendChatMsgMongo(myPlayerId, profile.name, friend.id, txt) {
                                    dbApi.fetchChatThreadMongo(myPlayerId, friend.id) { activeThread = it }
                                }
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
                        // Exact Ludo King FRIENDS Sub-Filter Bar: Buddies | Facebook | Requests | Blocked + Search Players Bar (Screenshot #22!)
                        if (selectedSubTab == 1) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF0A1D4D))
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf("Buddies", "Facebook", "Requests", "Blocked").forEachIndexed { fIdx, fLabel ->
                                            val fSel = friendsFilterTab == fIdx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (fSel) Color(0xFF38BDF8) else Color.Transparent)
                                                    .clickable { friendsFilterTab = fIdx }
                                                    .padding(vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    if (fIdx == 2 && incomingReqs.isNotEmpty()) "$fLabel (${incomingReqs.size})" else fLabel,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFE0F2FE))
                                            .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                                            .clickable { showSearch = true }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text("🔍  Search Players", color = Color(0xFF64748B), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                }
                            }
                        }

                        if (incomingReqs.isNotEmpty() && (selectedSubTab == 0 || friendsFilterTab == 0 || friendsFilterTab == 2)) {
                            item {
                                Text("📩 INCOMING FRIEND REQUESTS (${incomingReqs.size})", color = LudoPalette.GoldText, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                            items(incomingReqs) { req ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF064E3B))
                                        .border(1.5.dp, LudoPalette.GoldGlow, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${req.name} ${if (req.userCode.isNotBlank()) "(${req.userCode})" else ""}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                        Text("Wants to be your Ludo friend!", color = Color(0xFFA7F3D0), fontSize = 10.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF16A34A)).clickable {
                                                dbApi.respondFriendRequestMongo(myPlayerId, req.id, true) { refreshSocial() }
                                                onShowToast("🤝 Accepted ${req.name}!")
                                            }.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("✓ ACCEPT", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                                        Box(
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFDC2626)).clickable {
                                                dbApi.respondFriendRequestMongo(myPlayerId, req.id, false) { refreshSocial() }
                                            }.padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) { Text("✖", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                                    }
                                }
                            }
                        }

                        if (showSearch && searchResults.isNotEmpty()) {
                            item {
                                Text("🔍 REAL PLAYERS FOUND (${searchResults.size})", color = Color(0xFF93C5FD), fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                            items(searchResults) { u ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B1C45)).border(1.dp, LudoPalette.GoldBorder, RoundedCornerShape(10.dp)).padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("${u.name} ${if (u.userCode.isNotBlank()) "(${u.userCode})" else ""}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                        Text("Lv.${u.level} • Wins: ${u.gamesWon} • ${if (u.online) "🟢 Online" else "⚪ Offline"}", color = Color(0xFFBFDBFE), fontSize = 10.sp)
                                    }
                                    RoyalGreenPillButton("+ ADD", {
                                        dbApi.sendFriendRequestMongo(myPlayerId, u.playerId) { _, msg ->
                                            onShowToast(msg)
                                            refreshSocial(searchQuery)
                                        }
                                    })
                                }
                            }
                        }

                        if (filteredFriends.isEmpty() && incomingReqs.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        if (selectedSubTab == 0) "You have no chat messages" else "You have no game friends",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        "INVITE & ADD FRIEND",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        "TO CHAT 💬   TO TALK 📞\n& PLAY",
                                        color = Color(0xFFE2E8F0),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 22.sp
                                    )
                                    Text(
                                        "Your Player ID: ${profile.userCode.ifBlank { profile.name }}",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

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
                        // Exact Ludo King LAST PLAYED Golden GAME HISTORY Header (Screenshot #21!)
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.verticalGradient(listOf(LudoPalette.CardGoldTop, LudoPalette.CardGoldBottom)))
                                    .border(1.5.dp, Color(0xFFFEF08A), RoundedCornerShape(10.dp))
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📝  ", fontSize = 18.sp)
                                OutlinedArcadeText("GAME HISTORY", fontSize = 16.sp, color = Color.White)
                            }
                        }
                        if (history.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        "No online games played. Join a match to find players",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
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
            title = { Text("Add Real Player Friend") },
            text = {
                OutlinedTextField(
                    value = newFriendName,
                    onValueChange = { newFriendName = it },
                    label = { Text("Player Name or LC-ID (e.g. Suresh)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newFriendName.isNotBlank()) {
                        dbApi.sendFriendRequestMongo(myPlayerId, newFriendName.trim()) { _, msg ->
                            onShowToast(msg)
                            refreshSocial()
                        }
                        newFriendName = ""
                        showAddDialog = false
                    }
                }) { Text("SEND REQUEST") }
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
    adminConfig: AdminLiveConfig = AdminLiveConfig(),
    rooms: List<AddaRoom>,
    lanManager: LanMultiplayerManager,
    cloudManager: CloudMultiplayerManager,
    cloudVoice: CloudVoiceManager,
    onCreateRoom: (String, String) -> Unit,
    onQuickPlayFromAdda: () -> Unit
) {
    val context = LocalContext.current
    val myPlayerId = profile.linkedEmail.ifBlank { profile.name }
    val isMuted = adminConfig.mutedUsernames.any { it.equals(profile.name, true) || it.equals(myPlayerId, true) }
    val voiceState by cloudVoice.state.collectAsState()
    var activeRoom by remember { mutableStateOf<AddaRoom?>(null) }
    var roomChat by remember { mutableStateOf(listOf("Host: Welcome to Ludo Crown Global 4G/5G Voice Adda! 🎙️🎲", "Priya99: Anyone ready for 4P Classic?")) }
    var msgDraft by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newTopic by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && !isMuted) {
            cloudVoice.setMicLive(true, profile.name)
        }
    }

    DisposableEffect(activeRoom?.id) {
        val rm = activeRoom
        if (rm != null) {
            cloudManager.joinAddaChannel(rm.id, profile.name)
            cloudVoice.joinVoiceChannel(rm.id)
            cloudManager.onRoomEvent = { topic, payload ->
                if (topic.endsWith(rm.id) && payload.startsWith("ADDA_MSG|")) {
                    roomChat = (roomChat + payload.removePrefix("ADDA_MSG|")).takeLast(120)
                }
            }
        }
        onDispose {
            if (rm != null) {
                cloudVoice.setMicLive(false, profile.name)
                cloudVoice.stopAll()
                cloudManager.leaveAddaChannel(rm.id)
                cloudManager.onRoomEvent = null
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
                    cloudVoice.setMicLive(false, profile.name)
                    cloudVoice.stopAll()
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
                val liveMic = voiceState.micLive
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    (room.speakers + profile.name).distinct().take(4).forEach { sp ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (sp == profile.name && liveMic) Color(0xFF16A34A) else Color(0xFF1D4ED8))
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
                if (voiceState.activeSpeakerName != null) {
                    Text("🔊 Speaking: ${voiceState.activeSpeakerName}", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(4.dp))
                }
                RoyalBluePillButton(
                    text = when {
                        isMuted -> "🔇 MUTED BY ADMIN"
                        liveMic -> "🎙️ 4G/5G MIC ON (LIVE)"
                        else -> "🔇 TAP TO SPEAK (4G/5G)"
                    },
                    enabled = !isMuted,
                    onClick = {
                        val next = !liveMic
                        if (next) {
                            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                cloudVoice.setMicLive(true, profile.name)
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            cloudVoice.setMicLive(false, profile.name)
                        }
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
                        if (!isMuted && msgDraft.isNotBlank()) {
                            val clean = msgDraft.trim()
                            roomChat = (roomChat + "${profile.name}: $clean").takeLast(120)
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
