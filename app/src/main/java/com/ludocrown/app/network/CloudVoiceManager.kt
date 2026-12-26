package com.ludocrown.app.network

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Cross-Network 4G/5G Live Voice Chat Engine (Works across Jio 5G <-> Airtel 4G <-> Wi-Fi globally!):
 * - Captures 8kHz Mono PCM via Android AudioRecord
 * - Compresses 16-bit PCM -> 8-bit mu-law (2x compression, ~3.2 KB per 400ms voice frame)
 * - Streams Base64 voice frames over CloudMultiplayerManager TLS WebSocket topic `ludocrown/v3/voice/{channel}`
 * - Decodes & plays incoming remote voice frames in real time via Android AudioTrack
 * - Zero paid Agora/TURN servers needed!
 */
data class CloudVoiceState(
    val channelId: String = "",
    val micLive: Boolean = false,
    val speakerOn: Boolean = true,
    val micLevel: Float = 0f,
    val activeSpeakerName: String? = null
)

class CloudVoiceManager(private val cloud: CloudMultiplayerManager) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(CloudVoiceState())
    val state: StateFlow<CloudVoiceState> = _state.asStateFlow()

    private var recordJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private val sampleRate = 8000

    fun joinVoiceChannel(channelId: String) {
        _state.value = _state.value.copy(channelId = channelId)
        cloud.ensureConnected()
        cloud.subscribeTopic("ludocrown/v3/voice/$channelId")
        initAudioTrack()
    }

    fun handleIncomingVoicePayload(payload: String) {
        if (!_state.value.speakerOn) return
        if (!payload.startsWith("VOICE|")) return
        val body = payload.removePrefix("VOICE|")
        val sep = body.indexOf(':')
        if (sep <= 0) return
        val speakerName = body.substring(0, sep)
        val b64 = body.substring(sep + 1)
        _state.value = _state.value.copy(activeSpeakerName = speakerName)
        scope.launch {
            try {
                val muLaw = Base64.decode(b64, Base64.NO_WRAP)
                val pcm = decodeMuLawToPcm16(muLaw)
                initAudioTrack()
                audioTrack?.write(pcm, 0, pcm.size)
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun setMicLive(enabled: Boolean, speakerName: String) {
        _state.value = _state.value.copy(micLive = enabled)
        recordJob?.cancel()
        if (!enabled) {
            _state.value = _state.value.copy(micLevel = 0f)
            return
        }
        val ch = _state.value.channelId.ifBlank { "global_adda" }
        cloud.ensureConnected()
        recordJob = scope.launch {
            val frameSamples = 2400 // 300ms voice packet @ 8kHz
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(frameSamples * 2)

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                val pcmBuf = ShortArray(frameSamples)
                recorder.startRecording()
                while (isActive && _state.value.micLive) {
                    val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                    if (read > 0) {
                        var sum = 0L
                        for (i in 0 until read) sum += abs(pcmBuf[i].toInt())
                        val avg = sum.toFloat() / read
                        val level = (avg / 9000f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(micLevel = level)

                        // Simple noise gate: only transmit when speaking above background hum
                        if (avg > 380f) {
                            val muLaw = encodePcm16ToMuLaw(pcmBuf, read)
                            val b64 = Base64.encodeToString(muLaw, Base64.NO_WRAP)
                            cloud.publishToTopic("ludocrown/v3/voice/$ch", "VOICE", "$speakerName:$b64")
                        }
                    }
                }
            } catch (_: Exception) {
                _state.value = _state.value.copy(micLive = false, micLevel = 0f)
            } finally {
                try {
                    recorder?.stop()
                    recorder?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setSpeakerOn(enabled: Boolean) {
        _state.value = _state.value.copy(speakerOn = enabled)
    }

    private fun initAudioTrack() {
        if (audioTrack != null) return
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4800)
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            audioTrack?.play()
        } catch (_: Exception) {
        }
    }

    fun stopAll() {
        recordJob?.cancel()
        _state.value = _state.value.copy(micLive = false, micLevel = 0f, activeSpeakerName = null)
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    // Standard ITU-T G.711 mu-law codec (zero external libs!)
    private fun encodePcm16ToMuLaw(pcm: ShortArray, len: Int): ByteArray {
        val out = ByteArray(len)
        for (i in 0 until len) {
            var sample = pcm[i].toInt()
            val sign = if (sample < 0) {
                sample = -sample
                0x80
            } else 0
            if (sample > 32635) sample = 32635
            sample += 0x84
            var exponent = 7
            var expMask = 0x4000
            while (exponent > 0 && (sample and expMask) == 0) {
                exponent--
                expMask = expMask shr 1
            }
            val mantissa = (sample shr (exponent + 3)) and 0x0F
            out[i] = (sign or (exponent shl 4) or mantissa).inv().toByte()
        }
        return out
    }

    private fun decodeMuLawToPcm16(muLaw: ByteArray): ShortArray {
        val out = ShortArray(muLaw.size)
        for (i in muLaw.indices) {
            val u = muLaw[i].toInt().inv() and 0xFF
            val sign = u and 0x80
            val exponent = (u shr 4) and 0x07
            val mantissa = u and 0x0F
            var sample = ((mantissa shl 3) + 0x84) shl exponent
            sample -= 0x84
            out[i] = (if (sign != 0) -sample else sample).coerceIn(-32767, 32767).toShort()
        }
        return out
    }
}
