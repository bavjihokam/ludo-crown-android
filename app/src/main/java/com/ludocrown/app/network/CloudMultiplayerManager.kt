package com.ludocrown.app.network

import com.google.gson.Gson
import com.ludocrown.app.data.LiveMatchSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * 100% Free Real-Time Internet Multiplayer Manager (Works across ANY two 4G/5G/Wi-Fi devices globally!)
 * Uses lightweight MQTT 3.1.1 over TLS WebSocket (wss://broker.emqx.io:8084/mqtt) via OkHttp:
 * - Zero paid servers, zero credit card, zero API keys required!
 * - Real remote Private Friends Room join/sync (Room Code -> Roll / Move / Emoji / Chat)
 * - Real Global Online Matchmaking Queue
 * - Real Live Adda Voice/Text Room Chat across devices
 */
data class LiveLeaderboardEntry(
    val name: String,
    val country: String,
    val avatar: String,
    val wins: Int,
    val coins: Int
)

data class CloudNetState(
    val connected: Boolean = false,
    val clientId: String = "lc_${(100000..999999).random()}",
    val activeRoomTopic: String? = null,
    val remotePeers: List<String> = emptyList(),
    val liveLeaderboard: List<LiveLeaderboardEntry> = emptyList(),
    val liveSpectateMatches: Map<String, LiveMatchSnapshot> = emptyMap(),
    val statusText: String = "Connecting to Cloud..."
)

class CloudMultiplayerManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(CloudNetState())
    val state: StateFlow<CloudNetState> = _state.asStateFlow()

    private var ws: WebSocket? = null
    private var packetId = 1
    private val pendingTopics = mutableSetOf<String>()
    @Volatile private var lastLiveMatchSnapshotJson: String? = null

    var onRoomEvent: ((topic: String, payload: String) -> Unit)? = null
    var onVoiceEvent: ((payload: String) -> Unit)? = null
    var onCloudProfileReceived: ((b64Profile: String) -> Unit)? = null
    var onRemoteAdminConfigReceived: ((configJson: String) -> Unit)? = null
    var onRemoteAdminGrantReceived: ((targetPlayerId: String, coins: Int, diamonds: Int, note: String, grantId: String) -> Unit)? = null
    var onRemoteMatchDirectorCmd: ((cmd: String, args: String) -> Unit)? = null
    var onRemoteCashSyncReceived: ((playerId: String, message: String) -> Unit)? = null

    fun ensureConnected() {
        if (_state.value.connected && ws != null) return
        val req = Request.Builder()
            .url("wss://broker.emqx.io:8084/mqtt")
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()

        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val connectPkt = buildMqttConnect(_state.value.clientId)
                webSocket.send(connectPkt.toByteString())
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                if (arr.isEmpty()) return
                val pktType = (arr[0].toInt() and 0xF0) shr 4
                when (pktType) {
                    2 -> { // CONNACK
                        _state.value = _state.value.copy(
                            connected = true,
                            statusText = "🌐 Global Cloud Online"
                        )
                        pendingTopics.add("ludocrown/v3/leaderboard/live")
                        pendingTopics.add("ludocrown/v4/admin/config")
                        pendingTopics.add("ludocrown/v4/admin/grant")
                        pendingTopics.add("ludocrown/v4/match/admin_cmd")
                        pendingTopics.add("ludocrown/v5/rmg/update")
                        pendingTopics.add("ludocrown/v5/spectate/matches")
                        pendingTopics.toList().forEach { t ->
                            webSocket.send(buildMqttSubscribe(packetId++, t).toByteString())
                        }
                        // Immediately flush any cached active match snapshot so Web Admin loads board instantly!
                        lastLiveMatchSnapshotJson?.let { cached ->
                            publishToTopic("ludocrown/v4/match/live_state", "MATCH_STATE", cached, retain = true)
                        }
                    }
                    3 -> { // PUBLISH
                        parseMqttPublish(arr)?.let { (topic, msg) ->
                            handleIncoming(topic, msg)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _state.value = _state.value.copy(
                    connected = false,
                    statusText = "Offline / LAN Mode Ready"
                )
                ws = null
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _state.value = _state.value.copy(connected = false)
                ws = null
            }
        })
    }

    private fun handleIncoming(topic: String, payload: String) {
        // Ignore own echoed messages using clientId prefix
        if (payload.startsWith("${_state.value.clientId}|")) return
        val parts = payload.split("|", limit = 3)
        if (parts.size < 3) return
        val cmd = parts[1]
        val data = parts[2]
        if (cmd == "JOIN") {
            _state.value = _state.value.copy(
                remotePeers = (_state.value.remotePeers + data).distinct()
            )
        } else if (cmd == "VOICE") {
            onVoiceEvent?.invoke("VOICE|$data")
            return
        } else if (cmd == "LB") {
            val cols = data.split(",")
            if (cols.size >= 5) {
                val entry = LiveLeaderboardEntry(
                    name = cols[0],
                    country = cols[1],
                    avatar = cols[2],
                    wins = cols[3].toIntOrNull() ?: 0,
                    coins = cols[4].toIntOrNull() ?: 0
                )
                val merged = (_state.value.liveLeaderboard.filter { it.name != entry.name } + entry)
                    .sortedByDescending { it.wins * 1000 + it.coins / 100 }
                    .take(25)
                _state.value = _state.value.copy(liveLeaderboard = merged)
            }
            return
        } else if (cmd == "SYNC_PROFILE") {
            onCloudProfileReceived?.invoke(data)
            return
        } else if (cmd == "ADMIN_CFG") {
            onRemoteAdminConfigReceived?.invoke(data)
            return
        } else if (cmd == "ADMIN_GRANT") {
            val cols = data.split("|", limit = 5)
            if (cols.size >= 4 && cols[1].toIntOrNull() != null) {
                // New v5.2.2 targeted format: targetPlayerId|coins|diamonds|note|grantId
                onRemoteAdminGrantReceived?.invoke(
                    cols[0],
                    cols[1].toIntOrNull() ?: 0,
                    cols[2].toIntOrNull() ?: 0,
                    cols[3],
                    cols.getOrNull(4).orEmpty()
                )
            } else if (cols.size >= 3) {
                // Legacy 3-part format: coins|diamonds|note
                onRemoteAdminGrantReceived?.invoke(
                    "ALL",
                    cols[0].toIntOrNull() ?: 0,
                    cols[1].toIntOrNull() ?: 0,
                    cols[2],
                    ""
                )
            }
            return
        } else if (cmd == "MATCH_CMD") {
            val sep = data.indexOf(':')
            if (sep > 0) {
                onRemoteMatchDirectorCmd?.invoke(data.substring(0, sep), data.substring(sep + 1))
            }
            return
        } else if (cmd == "CASH_SYNC") {
            val cols = data.split("|", limit = 2)
            if (cols.size >= 2) {
                onRemoteCashSyncReceived?.invoke(cols[0], cols[1])
            }
            return
        } else if (cmd == "SPECTATE_STATE") {
            try {
                val snap = gson.fromJson(data, LiveMatchSnapshot::class.java)
                if (snap != null) {
                    val key = snap.roomCode.ifBlank { "LIVE_ROOM" }
                    val cur = _state.value.liveSpectateMatches
                    val next = if (snap.active) cur + (key to snap) else cur - key
                    _state.value = _state.value.copy(liveSpectateMatches = next)
                }
            } catch (_: Exception) {
            }
            return
        }
        onRoomEvent?.invoke(topic, "$cmd|$data")
    }

    fun publishLiveMatchSnapshot(snapshotJson: String) {
        lastLiveMatchSnapshotJson = snapshotJson
        ensureConnected()
        if (!_state.value.connected) return
        // RETAIN = true ensures Web Admin gets the latest gameboard in <100ms the instant it connects!
        publishToTopic("ludocrown/v4/match/live_state", "MATCH_STATE", snapshotJson, retain = true)
        publishToTopic("ludocrown/v5/spectate/matches", "SPECTATE_STATE", snapshotJson, retain = false)
    }

    fun publishAdminConfig(configJson: String) {
        ensureConnected()
        // RETAIN = true so connecting phones & Web Admin immediately receive latest maintenanceMode / flags!
        publishToTopic("ludocrown/v4/admin/config", "ADMIN_CFG", configJson, retain = true)
    }

    fun publishRemoteGrant(targetPlayerId: String, coins: Int, diamonds: Int, note: String, grantId: String = "") {
        ensureConnected()
        val safeTarget = targetPlayerId.replace("|", "").ifBlank { "ALL" }
        val safeNote = note.replace("|", " ")
        publishToTopic("ludocrown/v4/admin/grant", "ADMIN_GRANT", "$safeTarget|$coins|$diamonds|$safeNote|$grantId")
    }

    fun publishCashSyncPush(playerId: String, message: String) {
        ensureConnected()
        publishToTopic("ludocrown/v5/rmg/update", "CASH_SYNC", "$playerId|$message")
    }

    fun publishAdminTelemetry(playerName: String, coins: Int, diamonds: Int, wins: Int, level: Int, version: String) {
        ensureConnected()
        val safeName = playerName.replace("|", " ")
        publishToTopic("ludocrown/v4/admin/telemetry", "TELEMETRY", "$safeName|$coins|$diamonds|$wins|$level|$version")
    }

    fun publishLeaderboardScore(name: String, country: String, avatar: String, wins: Int, coins: Int) {
        ensureConnected()
        val cleanName = name.replace(",", " ").replace("|", "")
        publishToTopic("ludocrown/v3/leaderboard/live", "LB", "$cleanName,$country,$avatar,$wins,$coins")
    }

    fun syncCloudAccount(emailKey: String, base64Profile: String) {
        ensureConnected()
        val key = emailKey.lowercase().filter { it.isLetterOrDigit() }.take(24)
        if (key.isEmpty()) return
        val topic = "ludocrown/v3/account/$key"
        subscribeTopic(topic)
        publishToTopic(topic, "SYNC_PROFILE", base64Profile)
    }

    fun joinRoomChannel(roomCode: String, playerName: String) {
        ensureConnected()
        val topic = "ludocrown/v2/room/$roomCode"
        _state.value = _state.value.copy(
            activeRoomTopic = topic,
            remotePeers = listOf(playerName)
        )
        subscribeTopic(topic)
        publishToTopic(topic, "JOIN", playerName)
    }

    fun joinAddaChannel(roomId: String, playerName: String) {
        ensureConnected()
        val topic = "ludocrown/v2/adda/$roomId"
        subscribeTopic(topic)
        publishToTopic(topic, "ADDA_JOIN", playerName)
    }

    fun sendRoomAction(roomCode: String, cmd: String, data: String) {
        publishToTopic("ludocrown/v2/room/$roomCode", cmd, data)
    }

    fun sendAddaChat(roomId: String, senderName: String, message: String) {
        publishToTopic("ludocrown/v2/adda/$roomId", "ADDA_MSG", "$senderName: $message")
    }

    fun subscribeTopic(topic: String) {
        pendingTopics.add(topic)
        if (_state.value.connected) {
            scope.launch {
                try {
                    ws?.send(buildMqttSubscribe(packetId++, topic).toByteString())
                } catch (_: Exception) {
                }
            }
        }
    }

    fun publishToTopic(topic: String, cmd: String, data: String, retain: Boolean = false) {
        val fullPayload = "${_state.value.clientId}|$cmd|$data"
        scope.launch {
            try {
                ws?.send(buildMqttPublish(topic, fullPayload, retain).toByteString())
            } catch (_: Exception) {
            }
        }
    }

    fun disconnect() {
        try { ws?.close(1000, "Done") } catch (_: Exception) {}
        ws = null
        _state.value = _state.value.copy(connected = false)
    }

    // --- Minimal Zero-Dependency MQTT 3.1.1 Packet Encoders ---

    private fun writeUtf8(out: ByteArrayOutputStream, str: String) {
        val b = str.toByteArray(Charsets.UTF_8)
        out.write((b.size shr 8) and 0xFF)
        out.write(b.size and 0xFF)
        out.write(b)
    }

    private fun writeVarLen(out: ByteArrayOutputStream, len: Int) {
        var x = len
        do {
            var digit = x % 128
            x /= 128
            if (x > 0) digit = digit or 0x80
            out.write(digit)
        } while (x > 0)
    }

    private fun buildMqttConnect(clientId: String): ByteArray {
        val body = ByteArrayOutputStream()
        writeUtf8(body, "MQTT")
        body.write(4)    // Protocol Level 4 (3.1.1)
        body.write(0x02) // Clean Session
        body.write(0)
        body.write(60)   // Keep Alive 60s
        writeUtf8(body, clientId)
        val payload = body.toByteArray()

        val pkt = ByteArrayOutputStream()
        pkt.write(0x10) // CONNECT
        writeVarLen(pkt, payload.size)
        pkt.write(payload)
        return pkt.toByteArray()
    }

    private fun buildMqttSubscribe(pid: Int, topic: String): ByteArray {
        val body = ByteArrayOutputStream()
        body.write((pid shr 8) and 0xFF)
        body.write(pid and 0xFF)
        writeUtf8(body, topic)
        body.write(0) // QoS 0
        val payload = body.toByteArray()

        val pkt = ByteArrayOutputStream()
        pkt.write(0x82) // SUBSCRIBE
        writeVarLen(pkt, payload.size)
        pkt.write(payload)
        return pkt.toByteArray()
    }

    private fun buildMqttPublish(topic: String, message: String, retain: Boolean = false): ByteArray {
        val body = ByteArrayOutputStream()
        writeUtf8(body, topic)
        body.write(message.toByteArray(Charsets.UTF_8))
        val payload = body.toByteArray()

        val pkt = ByteArrayOutputStream()
        pkt.write(if (retain) 0x31 else 0x30) // PUBLISH QoS 0 (+ RETAIN bit if requested!)
        writeVarLen(pkt, payload.size)
        pkt.write(payload)
        return pkt.toByteArray()
    }

    private fun parseMqttPublish(arr: ByteArray): Pair<String, String>? {
        return try {
            var idx = 1
            var multiplier = 1
            var remLen = 0
            var encodedByte: Int
            do {
                if (idx >= arr.size) return null
                encodedByte = arr[idx++].toInt() and 0xFF
                remLen += (encodedByte and 127) * multiplier
                multiplier *= 128
            } while ((encodedByte and 128) != 0)

            val qos = (arr[0].toInt() and 0x06) shr 1
            if (idx + 2 > arr.size) return null
            val topicLen = ((arr[idx].toInt() and 0xFF) shl 8) or (arr[idx + 1].toInt() and 0xFF)
            idx += 2
            if (idx + topicLen > arr.size) return null
            val topic = String(arr, idx, topicLen, Charsets.UTF_8)
            idx += topicLen
            if (qos > 0) idx += 2
            if (idx > arr.size) return null
            val msg = String(arr, idx, arr.size - idx, Charsets.UTF_8)
            topic to msg
        } catch (_: Exception) {
            null
        }
    }
}
