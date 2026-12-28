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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Cross-Network 4G/5G Live Voice Chat Engine (Works across Jio 5G <-> Airtel 4G <-> Wi-Fi globally!):
 * - Synchronized single AudioTrack on serial playback dispatcher (no track leaks or concurrent writes)
 * - Strict channel topic filtering + clean unsubscribe on stopAll()
 */
data class CloudVoiceState(
    val channelId: String = "",
    val micLive: Boolean = false,
    val speakerOn: Boolean = true,
    val micLevel: Float = 0f,
    val activeSpeakerName: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class CloudVoiceManager(private val cloud: CloudMultiplayerManager) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playbackDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val _state = MutableStateFlow(CloudVoiceState())
    val state: StateFlow<CloudVoiceState> = _state.asStateFlow()

    private val trackLock = Any()
    private var recordJob: Job? = null
    private var audioTrack: AudioTrack? = null
    @Volatile private var stopped = false
    private val sampleRate = 8000

    fun joinVoiceChannel(channelId: String) {
        val clean = channelId.trim()
        if (clean.isEmpty()) return
        val prev = _state.value.channelId
        if (prev.isNotBlank() && prev != clean) {
            cloud.unsubscribeTopic("ludocrown/v3/voice/$prev")
        }
        stopped = false
        _state.value = _state.value.copy(channelId = clean)
        cloud.ensureConnected()
        cloud.subscribeTopic("ludocrown/v3/voice/$clean")
        scope.launch(playbackDispatcher) {
            synchronized(trackLock) {
                if (!stopped) initAudioTrackLocked()
            }
        }
    }

    fun handleIncomingVoicePayload(topic: String, payload: String) {
        if (stopped || !_state.value.speakerOn) return
        val activeChannel = _state.value.channelId
        if (activeChannel.isBlank() || !topic.endsWith("/$activeChannel")) return
        if (!payload.startsWith("VOICE|")) return
        val body = payload.removePrefix("VOICE|")
        val sep = body.indexOf(':')
        if (sep <= 0) return
        val speakerName = body.substring(0, sep)
        val b64 = body.substring(sep + 1)
        _state.value = _state.value.copy(activeSpeakerName = speakerName)
        scope.launch(playbackDispatcher) {
            if (stopped || !_state.value.speakerOn) return@launch
            try {
                val muLaw = Base64.decode(b64, Base64.NO_WRAP)
                val pcm = decodeMuLawToPcm16(muLaw)
                synchronized(trackLock) {
                    if (stopped || !_state.value.speakerOn) return@synchronized
                    initAudioTrackLocked()
                    audioTrack?.write(pcm, 0, pcm.size)
                }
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
        stopped = false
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
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _state.value = _state.value.copy(micLive = false, micLevel = 0f)
                    return@launch
                }
                val pcmBuf = ShortArray(frameSamples)
                recorder.startRecording()
                while (isActive && _state.value.micLive && !stopped) {
                    val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                    if (read > 0) {
                        var sum = 0L
                        for (i in 0 until read) sum += abs(pcmBuf[i].toInt())
                        val avg = sum.toFloat() / read
                        val level = (avg / 9000f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(micLevel = level)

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
                try { recorder?.stop() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
            }
        }
    }

    fun setSpeakerOn(enabled: Boolean) {
        _state.value = _state.value.copy(speakerOn = enabled)
    }

    private fun initAudioTrackLocked() {
        if (audioTrack != null) return
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4800)
            val created = AudioTrack.Builder()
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
            if (created.state == AudioTrack.STATE_INITIALIZED) {
                created.play()
                audioTrack = created
            } else {
                try { created.release() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }
    }

    fun stopAll() {
        stopped = true
        recordJob?.cancel()
        val prevCh = _state.value.channelId
        if (prevCh.isNotBlank()) {
            cloud.unsubscribeTopic("ludocrown/v3/voice/$prevCh")
        }
        _state.value = _state.value.copy(channelId = "", micLive = false, micLevel = 0f, activeSpeakerName = null)
        synchronized(trackLock) {
            try { audioTrack?.stop() } catch (_: Exception) {}
            try { audioTrack?.release() } catch (_: Exception) {}
            audioTrack = null
        }
    }

    fun release() {
        stopAll()
        scope.cancel()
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
