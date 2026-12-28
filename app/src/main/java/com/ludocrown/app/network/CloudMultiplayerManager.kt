package com.ludocrown.app.network

import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import com.ludocrown.app.data.LiveMatchSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 100% Free Real-Time Internet Multiplayer Manager (Works across ANY two 4G/5G/Wi-Fi devices globally!)
 * Uses lightweight MQTT 3.1.1 over TLS WebSocket (wss://broker.emqx.io:8084/mqtt) via OkHttp:
 * - Zero paid servers, zero credit card, zero API keys required!
 * - MQTT 3.1.1 keep-alive PINGREQ every 25s + auto-reconnect + multi-packet decoder + Main-thread callbacks!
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(CloudNetState())
    val state: StateFlow<CloudNetState> = _state.asStateFlow()

    private val connectLock = Any()
    @Volatile private var ws: WebSocket? = null
    @Volatile private var isConnecting = false
    @Volatile private var manuallyDisconnected = false
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null

    private val packetIdCounter = AtomicInteger(1)
    private val pendingTopics = Collections.synchronizedSet(mutableSetOf<String>())
    private val outboundQueue = ConcurrentLinkedQueue<ByteArray>()
    @Volatile private var lastLiveMatchSnapshotJson: String? = null

    var onRoomEvent: ((topic: String, payload: String) -> Unit)? = null
    var onVoiceEvent: ((topic: String, payload: String) -> Unit)? = null
    var onCloudProfileReceived: ((b64Profile: String) -> Unit)? = null
    var onRemoteAdminConfigReceived: ((configJson: String) -> Unit)? = null
    var onRemoteAdminGrantReceived: ((targetPlayerId: String, coins: Int, diamonds: Int, note: String, grantId: String) -> Unit)? = null
    var onRemoteMatchDirectorCmd: ((roomCode: String, cmdId: String, cmd: String, args: String) -> Unit)? = null
    var onRemoteCashSyncReceived: ((playerId: String, message: String) -> Unit)? = null

    private fun nextPacketId(): Int {
        val next = packetIdCounter.getAndIncrement() and 0xFFFF
        return if (next == 0) 1 else next
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    fun ensureConnected() {
        synchronized(connectLock) {
            if ((_state.value.connected || isConnecting) && ws != null) return
            manuallyDisconnected = false
            isConnecting = true
            reconnectJob?.cancel()
            val req = Request.Builder()
                .url("wss://broker.emqx.io:8084/mqtt")
                .header("Sec-WebSocket-Protocol", "mqtt")
                .build()

            lateinit var createdWs: WebSocket
            createdWs = client.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (webSocket !== ws) return
                    val connectPkt = buildMqttConnect(_state.value.clientId)
                    webSocket.send(connectPkt.toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (webSocket !== ws) return
                    val arr = bytes.toByteArray()
                    if (arr.isEmpty()) return
                    processMqttPackets(webSocket, arr)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    synchronized(connectLock) {
                        if (webSocket !== ws) return
                        isConnecting = false
                        ws = null
                    }
                    pingJob?.cancel()
                    _state.value = _state.value.copy(
                        connected = false,
                        statusText = "Reconnecting to Cloud..."
                    )
                    scheduleReconnect()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    synchronized(connectLock) {
                        if (webSocket !== ws) return
                        isConnecting = false
                        ws = null
                    }
                    pingJob?.cancel()
                    _state.value = _state.value.copy(
                        connected = false,
                        statusText = if (manuallyDisconnected) "Offline / LAN Mode Ready" else "Reconnecting to Cloud..."
                    )
                    if (!manuallyDisconnected) scheduleReconnect()
                }
            })
            ws = createdWs
        }
    }

    private fun scheduleReconnect() {
        if (manuallyDisconnected) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            delay(4000)
            if (!manuallyDisconnected && !_state.value.connected) {
                ensureConnected()
            }
        }
    }

    private fun startMqttKeepAlive(activeWs: WebSocket) {
        pingJob?.cancel()
        pingJob = scope.launch {
            val pingPkt = byteArrayOf(0xC0.toByte(), 0x00).toByteString()
            while (isActive && ws === activeWs && _state.value.connected) {
                delay(25_000)
                if (ws !== activeWs || !_state.value.connected) break
                try {
                    if (!activeWs.send(pingPkt)) break
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    /**
     * Loops over ALL concatenated MQTT 3.1.1 packets in a single WebSocket binary frame
     * using each packet's exact remaining length (fixes batched-packet corruption).
     */
    private fun processMqttPackets(webSocket: WebSocket, arr: ByteArray) {
        var offset = 0
        while (offset < arr.size) {
            val headerByte = arr[offset].toInt() and 0xFF
            val pktType = (headerByte and 0xF0) shr 4
            var idx = offset + 1
            var multiplier = 1
            var remLen = 0
            var encodedByte: Int
            var validVarLen = true
            do {
                if (idx >= arr.size) {
                    validVarLen = false
                    break
                }
                encodedByte = arr[idx++].toInt() and 0xFF
                remLen += (encodedByte and 127) * multiplier
                multiplier *= 128
                if (multiplier > 128 * 128 * 128 * 128) {
                    validVarLen = false
                    break
                }
            } while ((encodedByte and 128) != 0)
            if (!validVarLen) break
            val pktEnd = idx + remLen
            if (pktEnd > arr.size) break

            when (pktType) {
                2 -> { // CONNACK
                    synchronized(connectLock) {
                        if (webSocket !== ws) return
                        isConnecting = false
                    }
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
                    val snapshotTopics = synchronized(pendingTopics) { pendingTopics.toList() }
                    snapshotTopics.forEach { t ->
                        try {
                            webSocket.send(buildMqttSubscribe(nextPacketId(), t).toByteString())
                        } catch (_: Exception) {
                        }
                    }
                    // Flush queued outbound publishes
                    while (true) {
                        val queued = outboundQueue.poll() ?: break
                        try {
                            webSocket.send(queued.toByteString())
                        } catch (_: Exception) {
                        }
                    }
                    // Immediately flush any cached active match snapshot so Web Admin loads board instantly
                    lastLiveMatchSnapshotJson?.let { cached ->
                        publishToTopic("ludocrown/v4/match/live_state", "MATCH_STATE", cached, retain = true)
                    }
                    startMqttKeepAlive(webSocket)
                }
                3 -> { // PUBLISH
                    try {
                        val qos = (headerByte and 0x06) shr 1
                        var p = idx
                        if (p + 2 <= pktEnd) {
                            val topicLen = ((arr[p].toInt() and 0xFF) shl 8) or (arr[p + 1].toInt() and 0xFF)
                            p += 2
                            if (p + topicLen <= pktEnd) {
                                val topic = String(arr, p, topicLen, Charsets.UTF_8)
                                p += topicLen
                                if (qos > 0) p += 2
                                if (p <= pktEnd) {
                                    val msg = String(arr, p, pktEnd - p, Charsets.UTF_8)
                                    handleIncoming(topic, msg)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                // 4/9/11/13 = PUBACK / SUBACK / UNSUBACK / PINGRESP -> skip cleanly
            }
            offset = pktEnd
        }
    }

    private fun handleIncoming(topic: String, payload: String) {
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
            // Audio playback happens on CloudVoiceManager's dedicated audio dispatcher (no Main thread stall)
            onVoiceEvent?.invoke(topic, "VOICE|$data")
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
            onMain { onCloudProfileReceived?.invoke(data) }
            return
        } else if (cmd == "ADMIN_CFG") {
            onMain { onRemoteAdminConfigReceived?.invoke(data) }
            return
        } else if (cmd == "ADMIN_GRANT") {
            val cols = data.split("|", limit = 5)
            if (cols.size >= 4 && cols[1].toIntOrNull() != null) {
                val target = cols[0]
                val c = cols[1].toIntOrNull() ?: 0
                val d = cols[2].toIntOrNull() ?: 0
                val n = cols[3]
                val gid = cols.getOrNull(4).orEmpty()
                onMain { onRemoteAdminGrantReceived?.invoke(target, c, d, n, gid) }
            } else if (cols.size >= 3) {
                val c = cols[0].toIntOrNull() ?: 0
                val d = cols[1].toIntOrNull() ?: 0
                val n = cols[2]
                onMain { onRemoteAdminGrantReceived?.invoke("ALL", c, d, n, "") }
            }
            return
        } else if (cmd == "MATCH_CMD") {
            // Supports v7.3 room-scoped format `ROOM:<roomCode>|<cmdId>|<cmd>:<args>` AND legacy `<cmd>:<args>`
            var roomCode = ""
            var cmdId = ""
            var cmdPart = data
            if (data.startsWith("ROOM:")) {
                val body = data.removePrefix("ROOM:")
                val segs = body.split("|", limit = 3)
                if (segs.size == 3) {
                    roomCode = segs[0]
                    cmdId = segs[1]
                    cmdPart = segs[2]
                } else if (segs.size == 2) {
                    roomCode = segs[0]
                    cmdPart = segs[1]
                }
            }
            val sep = cmdPart.indexOf(':')
            if (sep > 0) {
                val c = cmdPart.substring(0, sep)
                val a = cmdPart.substring(sep + 1)
                onMain { onRemoteMatchDirectorCmd?.invoke(roomCode, cmdId, c, a) }
            }
            return
        } else if (cmd == "CASH_SYNC") {
            val cols = data.split("|", limit = 2)
            if (cols.size >= 2) {
                onMain { onRemoteCashSyncReceived?.invoke(cols[0], cols[1]) }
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
        onMain { onRoomEvent?.invoke(topic, "$cmd|$data") }
    }

    fun publishLiveMatchSnapshot(snapshotJson: String) {
        lastLiveMatchSnapshotJson = snapshotJson
        ensureConnected()
        if (!_state.value.connected) return
        publishToTopic("ludocrown/v4/match/live_state", "MATCH_STATE", snapshotJson, retain = true)
        publishToTopic("ludocrown/v5/spectate/matches", "SPECTATE_STATE", snapshotJson, retain = false)
    }

    fun publishAdminConfig(configJson: String) {
        ensureConnected()
        // Never leak adminPin or per-device redeemedByMe over public MQTT broker
        val safeJson = try {
            val obj = JSONObject(configJson)
            obj.remove("adminPin")
            obj.optJSONArray("promoCodes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.remove("redeemedByMe")
                }
            }
            obj.toString()
        } catch (_: Exception) {
            configJson
        }
        publishToTopic("ludocrown/v4/admin/config", "ADMIN_CFG", safeJson, retain = true)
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
        val prev = _state.value.activeRoomTopic
        if (prev != null && prev != topic) unsubscribeTopic(prev)
        _state.value = _state.value.copy(
            activeRoomTopic = topic,
            remotePeers = listOf(playerName)
        )
        subscribeTopic(topic)
        publishToTopic(topic, "JOIN", playerName)
    }

    fun leaveRoomChannel(roomCode: String) {
        val topic = "ludocrown/v2/room/$roomCode"
        unsubscribeTopic(topic)
        if (_state.value.activeRoomTopic == topic) {
            _state.value = _state.value.copy(activeRoomTopic = null, remotePeers = emptyList())
        }
    }

    fun joinAddaChannel(roomId: String, playerName: String) {
        ensureConnected()
        val topic = "ludocrown/v2/adda/$roomId"
        subscribeTopic(topic)
        publishToTopic(topic, "ADDA_JOIN", playerName)
    }

    fun leaveAddaChannel(roomId: String) {
        unsubscribeTopic("ludocrown/v2/adda/$roomId")
    }

    fun sendRoomAction(roomCode: String, cmd: String, data: String) {
        publishToTopic("ludocrown/v2/room/$roomCode", cmd, data)
    }

    fun sendAddaChat(roomId: String, senderName: String, message: String) {
        publishToTopic("ludocrown/v2/adda/$roomId", "ADDA_MSG", "$senderName: $message")
    }

    fun subscribeTopic(topic: String) {
        pendingTopics.add(topic)
        val socket = ws
        if (_state.value.connected && socket != null) {
            scope.launch {
                try {
                    socket.send(buildMqttSubscribe(nextPacketId(), topic).toByteString())
                } catch (_: Exception) {
                }
            }
        }
    }

    fun unsubscribeTopic(topic: String) {
        pendingTopics.remove(topic)
        val socket = ws
        if (_state.value.connected && socket != null) {
            scope.launch {
                try {
                    socket.send(buildMqttUnsubscribe(nextPacketId(), topic).toByteString())
                } catch (_: Exception) {
                }
            }
        }
    }

    fun publishToTopic(topic: String, cmd: String, data: String, retain: Boolean = false) {
        val fullPayload = "${_state.value.clientId}|$cmd|$data"
        val pkt = buildMqttPublish(topic, fullPayload, retain)
        val socket = ws
        if (_state.value.connected && socket != null) {
            scope.launch {
                try {
                    socket.send(pkt.toByteString())
                } catch (_: Exception) {
                }
            }
        } else {
            if (outboundQueue.size > 40) outboundQueue.poll()
            outboundQueue.offer(pkt)
        }
    }

    fun disconnect() {
        manuallyDisconnected = true
        pingJob?.cancel()
        reconnectJob?.cancel()
        synchronized(connectLock) {
            isConnecting = false
            try { ws?.close(1000, "Done") } catch (_: Exception) {}
            ws = null
        }
        _state.value = _state.value.copy(connected = false)
    }

    fun release() {
        disconnect()
        scope.cancel()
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
        body.write(60)   // Keep Alive 60s (we send PINGREQ every 25s)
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

    private fun buildMqttUnsubscribe(pid: Int, topic: String): ByteArray {
        val body = ByteArrayOutputStream()
        body.write((pid shr 8) and 0xFF)
        body.write(pid and 0xFF)
        writeUtf8(body, topic)
        val payload = body.toByteArray()

        val pkt = ByteArrayOutputStream()
        pkt.write(0xA2) // UNSUBSCRIBE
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
        pkt.write(if (retain) 0x31 else 0x30) // PUBLISH QoS 0 (+ RETAIN bit if requested)
        writeVarLen(pkt, payload.size)
        pkt.write(payload)
        return pkt.toByteArray()
    }
}
