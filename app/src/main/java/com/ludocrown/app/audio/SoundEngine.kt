package com.ludocrown.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.Semaphore
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class SoundEngine(private val context: Context) {
    private val audioDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val scope = CoroutineScope(SupervisorJob() + audioDispatcher)
    private val audioPermits = Semaphore(2, true)
    private var musicJob: Job? = null

    @Volatile var sfxEnabled: Boolean = true
    @Volatile var musicEnabled: Boolean = false
    @Volatile var vibrationEnabled: Boolean = true
    @Volatile var voiceAnnouncerEnabled: Boolean = true

    private val sampleRate = 22050
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(context) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
            }
        } catch (_: Exception) {
        }
    }

    fun speakCallout(text: String, language: String = "English") {
        if (!voiceAnnouncerEnabled || !sfxEnabled || !ttsReady) return
        try {
            val loc = if (language == "हिन्दी") Locale("hi", "IN") else Locale.US
            tts?.language = loc
            tts?.setSpeechRate(1.12f)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lc_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun vibrate(ms: Long = 25L, amplitude: Int = 90) {
        if (!vibrationEnabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(ms)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun playButtonClick() {
        vibrate(14L, 55)
        if (!sfxEnabled) return
        scope.launch {
            playSamples(generateTone(680.0, 45, 0.25, decay = 28.0))
        }
    }

    fun playDiceRoll() {
        vibrate(32L, 110)
        if (!sfxEnabled) return
        scope.launch {
            val totalSamples = (sampleRate * 0.28).toInt()
            val pcm = ShortArray(totalSamples)
            val hits = listOf(0.0, 0.055, 0.11, 0.165, 0.22)
            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                var v = 0.0
                for ((idx, hit) in hits.withIndex()) {
                    val dt = t - hit
                    if (dt >= 0 && dt < 0.045) {
                        val env = exp(-dt * 90.0)
                        val freq = 340.0 + idx * 65.0
                        val noise = (Random.nextDouble() * 2.0 - 1.0) * 0.35
                        v += (sin(2 * PI * freq * dt) * 0.65 + noise) * env
                    }
                }
                pcm[i] = (v * 0.38 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
            }
            playSamples(pcm)
        }
    }

    fun playTokenStep() {
        vibrate(12L, 50)
        if (!sfxEnabled) return
        scope.launch {
            playSamples(generateTone(520.0, 55, 0.30, decay = 26.0, pitchSlide = 140.0))
        }
    }

    fun playTokenExit() {
        vibrate(25L, 95)
        if (!sfxEnabled) return
        scope.launch {
            playChordSequence(listOf(523.25 to 75, 659.25 to 75, 783.99 to 120), 0.32)
        }
    }

    fun playCapture() {
        vibrate(65L, 180)
        if (!sfxEnabled) return
        scope.launch {
            playChordSequence(listOf(620.0 to 70, 440.0 to 70, 290.0 to 160), 0.42)
        }
    }

    fun playHomeReach() {
        vibrate(50L, 150)
        if (!sfxEnabled) return
        scope.launch {
            playChordSequence(listOf(523.25 to 80, 659.25 to 80, 783.99 to 80, 1046.5 to 200), 0.38)
        }
    }

    fun playVictory() {
        vibrate(120L, 210)
        if (!sfxEnabled) return
        scope.launch {
            playChordSequence(
                listOf(
                    523.25 to 110,
                    659.25 to 110,
                    783.99 to 110,
                    1046.5 to 150,
                    783.99 to 100,
                    1046.5 to 320
                ),
                0.42
            )
        }
    }

    fun playSpinTick() {
        vibrate(8L, 40)
        if (!sfxEnabled) return
        scope.launch {
            playSamples(generateTone(920.0, 22, 0.22, decay = 50.0))
        }
    }

    fun playCoinReward() {
        vibrate(35L, 110)
        if (!sfxEnabled) return
        scope.launch {
            playChordSequence(listOf(880.0 to 70, 1174.66 to 140), 0.34)
        }
    }

    fun updateMusic(enabled: Boolean) {
        musicEnabled = enabled
        if (enabled) {
            if (musicJob?.isActive == true) return
            musicJob = scope.launch {
                val melody = listOf(
                    261.63, 329.63, 392.00, 523.25,
                    392.00, 329.63, 293.66, 349.23,
                    440.00, 392.00, 329.63, 293.66
                )
                var idx = 0
                while (isActive && musicEnabled) {
                    val freq = melody[idx % melody.size]
                    playSamples(generateTone(freq, 260, 0.11, decay = 6.0))
                    idx++
                    delay(140)
                }
            }
        } else {
            musicJob?.cancel()
            musicJob = null
        }
    }

    private fun generateTone(
        freq: Double,
        durationMs: Int,
        volume: Double,
        decay: Double = 14.0,
        pitchSlide: Double = 0.0
    ): ShortArray {
        val count = (sampleRate * durationMs / 1000.0).toInt().coerceAtLeast(1)
        val buffer = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val f = freq + pitchSlide * (i.toDouble() / count)
            val env = exp(-t * decay)
            val wave = sin(2.0 * PI * f * t) * 0.8 + sin(4.0 * PI * f * t) * 0.2
            buffer[i] = (wave * env * volume * Short.MAX_VALUE)
                .toInt().coerceIn(-32767, 32767).toShort()
        }
        return buffer
    }

    private suspend fun playChordSequence(notes: List<Pair<Double, Int>>, volume: Double) {
        val total = notes.sumOf { (sampleRate * it.second / 1000.0).toInt() }
        val full = ShortArray(total)
        var offset = 0
        for ((freq, dur) in notes) {
            val chunk = generateTone(freq, dur, volume, decay = 12.0)
            chunk.copyInto(full, offset)
            offset += chunk.size
        }
        playSamples(full)
    }

    private suspend fun playSamples(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        // Non-blocking cap to prevent native AudioTrack exhaustion during rapid ticks/steps
        if (!audioPermits.tryAcquire()) return
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return
            val bufBytes = maxOf(minBuf, pcm.size * 2)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) return
            track.write(pcm, 0, pcm.size)
            track.play()
            val waitMs = (pcm.size * 1000L / sampleRate) + 40L
            delay(waitMs)
        } catch (_: Exception) {
        } finally {
            try { track?.stop() } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
            audioPermits.release()
        }
    }

    fun release() {
        musicEnabled = false
        musicJob?.cancel()
        scope.cancel()
        try { tts?.stop() } catch (_: Exception) {}
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        ttsReady = false
    }
}
