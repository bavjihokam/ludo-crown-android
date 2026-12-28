package com.ludocrown.app.network

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Real LAN Wi-Fi/Hotspot Multiplayer & Live Voice Chat Engine:
 * - Host opens TCP room port (47821) + UDP voice port (47822).
 * - Proper socket/AudioTrack cleanup & Main-thread callback dispatch.
 */
data class RoomNetworkState(
    val isHost: Boolean = false,
    val isConnected: Boolean = false,
    val localIp: String = "127.0.0.1",
    val roomCode: String = "",
    val connectedPeers: List<String> = emptyList(),
    val statusMessage: String = "Ready",
    val micEnabled: Boolean = false,
    val speakerEnabled: Boolean = true,
    val voiceAmplitude: Float = 0f
)

class LanMultiplayerManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(RoomNetworkState(localIp = detectLocalIp()))
    val state: StateFlow<RoomNetworkState> = _state.asStateFlow()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var voiceUdpSocket: DatagramSocket? = null
    private val clientSockets = CopyOnWriteArrayList<Socket>()
    private var voiceJob: Job? = null
    private var voiceRxJob: Job? = null
    @Volatile private var remotePeerHost: String? = null

    var onRemoteCommand: ((String) -> Unit)? = null

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    fun detectLocalIp(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
            "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    fun generateRoomCode(): String {
        val code = (10000000..99999999).random().toString()
        _state.value = _state.value.copy(roomCode = code, localIp = detectLocalIp())
        return code
    }

    fun hostRoom(roomCode: String, hostName: String) {
        stopAll()
        val ip = detectLocalIp()
        _state.value = _state.value.copy(
            isHost = true,
            isConnected = true,
            localIp = ip,
            roomCode = roomCode,
            connectedPeers = listOf(hostName),
            statusMessage = "Hosting Room $roomCode on $ip:47821"
        )
        startVoiceReceiver()
        scope.launch {
            try {
                val srv = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(47821))
                }
                serverSocket = srv
                while (isActive && !srv.isClosed) {
                    val sock = srv.accept()
                    remotePeerHost = sock.inetAddress.hostAddress
                    clientSockets.add(sock)
                    listenSocket(sock)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun joinRoom(hostIp: String, playerName: String, onResult: (Boolean, String) -> Unit) {
        stopAll()
        val cleanIp = hostIp.trim()
        scope.launch {
            try {
                val sock = Socket()
                sock.connect(InetSocketAddress(cleanIp, 47821), 5000)
                remotePeerHost = cleanIp
                clientSockets.add(sock)
                sendRaw(sock, "JOIN:$playerName")
                _state.value = _state.value.copy(
                    isHost = false,
                    isConnected = true,
                    statusMessage = "Connected to $cleanIp"
                )
                startVoiceReceiver()
                listenSocket(sock)
                onMain { onResult(true, "Joined room at $cleanIp!") }
            } catch (e: Exception) {
                onMain { onResult(false, "Could not reach $cleanIp (${e.message ?: "offline"})") }
            }
        }
    }

    fun broadcastCommand(cmd: String) {
        scope.launch {
            for (s in clientSockets) {
                if (s.isClosed) {
                    clientSockets.remove(s)
                    continue
                }
                sendRaw(s, cmd)
            }
        }
    }

    private fun sendRaw(socket: Socket, msg: String) {
        try {
            val out = PrintWriter(socket.getOutputStream(), true)
            out.println(msg)
        } catch (_: Exception) {
        }
    }

    private fun listenSocket(socket: Socket) {
        scope.launch {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("JOIN:")) {
                        val name = line.removePrefix("JOIN:")
                        _state.value = _state.value.copy(
                            connectedPeers = (_state.value.connectedPeers + name).distinct()
                        )
                    } else {
                        onMain { onRemoteCommand?.invoke(line) }
                    }
                }
            } catch (_: Exception) {
            } finally {
                clientSockets.remove(socket)
                try { socket.close() } catch (_: Exception) {}
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun setMicEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(micEnabled = enabled)
        voiceJob?.cancel()
        if (!enabled) {
            _state.value = _state.value.copy(voiceAmplitude = 0f)
            return
        }
        startVoiceReceiver()
        voiceJob = scope.launch {
            val rate = 8000
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(1024)
            var recorder: AudioRecord? = null
            var udp: DatagramSocket? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _state.value = _state.value.copy(micEnabled = false, voiceAmplitude = 0f)
                    return@launch
                }
                udp = DatagramSocket()
                val buf = ByteArray(640)
                recorder.startRecording()
                while (isActive && _state.value.micEnabled) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var sum = 0L
                        val evenRead = read - (read % 2)
                        for (i in 0 until evenRead step 2) {
                            val sample = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort()
                            sum += kotlin.math.abs(sample.toInt())
                        }
                        val amp = if (evenRead > 0) (sum.toFloat() / (evenRead / 2) / 14000f).coerceIn(0f, 1f) else 0f
                        _state.value = _state.value.copy(voiceAmplitude = amp)

                        val host = remotePeerHost
                        if (host != null) {
                            val packet = DatagramPacket(buf, read, InetAddress.getByName(host), 47822)
                            udp.send(packet)
                        }
                    }
                }
            } catch (_: Exception) {
                _state.value = _state.value.copy(micEnabled = false, voiceAmplitude = 0f)
            } finally {
                try { recorder?.stop() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                try { udp?.close() } catch (_: Exception) {}
            }
        }
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(speakerEnabled = enabled)
    }

    private fun startVoiceReceiver() {
        if (voiceRxJob?.isActive == true) return
        voiceRxJob = scope.launch {
            val rate = 8000
            var udp: DatagramSocket? = null
            var track: AudioTrack? = null
            try {
                udp = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(47822))
                }
                voiceUdpSocket = udp
                val minBuf = AudioTrack.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(1024)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) return@launch
                track.play()
                val buf = ByteArray(1024)
                while (isActive && !udp.isClosed) {
                    val pkt = DatagramPacket(buf, buf.size)
                    udp.receive(pkt)
                    if (_state.value.speakerEnabled && pkt.length > 0) {
                        track.write(pkt.data, 0, pkt.length)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (voiceUdpSocket === udp) voiceUdpSocket = null
                try { track?.stop() } catch (_: Exception) {}
                try { track?.release() } catch (_: Exception) {}
                try { udp?.close() } catch (_: Exception) {}
            }
        }
    }

    fun stopAll() {
        voiceJob?.cancel()
        voiceRxJob?.cancel()
        // Close UDP socket first to unblock udp.receive() cleanly and release port 47822 + AudioTrack
        try { voiceUdpSocket?.close() } catch (_: Exception) {}
        voiceUdpSocket = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        for (s in clientSockets) {
            try { s.close() } catch (_: Exception) {}
        }
        clientSockets.clear()
        remotePeerHost = null
        _state.value = _state.value.copy(isConnected = false, micEnabled = false, voiceAmplitude = 0f)
    }

    fun release() {
        stopAll()
        scope.cancel()
    }
}
