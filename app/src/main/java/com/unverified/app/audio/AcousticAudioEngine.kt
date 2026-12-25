package com.unverified.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SoundCue {
    TAP_BASE,
    TAP_PRECISION,
    TAP_ORBITAL,
    CHARGED_IMPACT,
    CYCLE_SURGE,
    ECHO_STRIKE,
    AMPLIFY_BUY,
    BRASS_SWITCH,
    PUZZLE_TAP,
    PUZZLE_SLIDE,
    PUZZLE_SOLVE,
    PUZZLE_FAIL,
    FINALE_CHIME,
    ERROR_BUZZ
}

/**
 * Pure real-time procedural PCM acoustic sound synthesizer.
 * Zero external asset dependencies; tap acoustics evolve gracefully across Amplify milestones.
 */
class AcousticAudioEngine {
    private val sampleRate = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var audioUnlocked: Boolean = false

    @Volatile
    private var acousticEra: Int = 0

    private val cache = HashMap<Pair<SoundCue, Int>, ShortArray>()

    fun updateEraForLevel(amplifyLevel: Int) {
        acousticEra = when {
            amplifyLevel >= 160 -> 4
            amplifyLevel >= 110 -> 3
            amplifyLevel >= 55 -> 2
            amplifyLevel >= 15 -> 1
            else -> 0
        }
    }

    fun play(cue: SoundCue, ignoreUnlockGate: Boolean = false) {
        if (!enabled) return
        if (!audioUnlocked && !ignoreUnlockGate) return
        val era = if (cue == SoundCue.TAP_BASE || cue == SoundCue.TAP_PRECISION) acousticEra else 0
        val pcm = synchronized(cache) {
            cache.getOrPut(cue to era) { synthesize(cue, era) }
        }
        scope.launch {
            playPcm(pcm)
        }
    }

    private fun playPcm(pcm: ShortArray) {
        try {
            val byteLen = pcm.size * 2
            val track = AudioTrack.Builder()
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
                .setBufferSizeInBytes(byteLen.coerceAtLeast(2048))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val durationMs = (pcm.size * 1000L / sampleRate) + 40L
            Thread.sleep(durationMs)
            track.stop()
            track.release()
        } catch (_: Throwable) {
            // Safe fallback on headless or audio-restricted environments
        }
    }

    private fun synthesize(cue: SoundCue, era: Int): ShortArray {
        val rng = Random(cue.ordinal * 31 + era * 7)
        return when (cue) {
            SoundCue.TAP_BASE -> {
                // Crisp, short mechanical switch click (zero hollow sine ringing!)
                // Primary sharp high-frequency transient + tiny 2.4ms tactile detent click
                val dur = 0.018 + era * 0.0025
                val clickPitch = 2650.0 + era * 180.0
                val detentPitch = 3900.0 + era * 220.0
                generateSamples(dur) { t ->
                    // Ultra-fast attack/decay snap transient (~1.2ms)
                    val snapNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 1450.0) * 0.72
                    val primaryClick = sin(2.0 * PI * clickPitch * t) * exp(-t * 920.0) * 0.55
                    // Micro-switch mechanical detent ~2.4ms after initial contact
                    val t2 = t - 0.0024
                    val detent = if (t2 > 0.0) {
                        val n2 = (rng.nextDouble() * 2.0 - 1.0) * exp(-t2 * 1650.0) * 0.36
                        val p2 = sin(2.0 * PI * detentPitch * t2) * exp(-t2 * 1100.0) * 0.34
                        n2 + p2
                    } else 0.0
                    // Subtle crisp metallic sheen on higher milestones (no low-mid hollow boom)
                    val eraTick = if (era >= 2) {
                        sin(2.0 * PI * (4800.0 + era * 240.0) * t) * exp(-t * 520.0) * (0.06 * era)
                    } else 0.0
                    (snapNoise + primaryClick + detent + eraTick) * 0.88
                }
            }

            SoundCue.TAP_PRECISION -> generateSamples(0.032) { t ->
                // Crisp mechanical click topped with a tight high watch-tick harmonic
                val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 1500.0) * 0.62
                val click = sin(2.0 * PI * 3100.0 * t) * exp(-t * 850.0) * 0.45
                val ping = sin(2.0 * PI * (1760.0 + era * 60.0) * t) * exp(-t * 165.0) * 0.32
                (snap + click + ping) * 0.85
            }

            SoundCue.TAP_ORBITAL -> generateSamples(0.095) { t ->
                val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 1400.0) * 0.50
                val n1 = sin(2.0 * PI * 1174.66 * t) * exp(-t * 36.0) * 0.38
                val n2 = sin(2.0 * PI * 1760.0 * t) * exp(-t * 44.0) * 0.28
                (snap + n1 + n2) * 0.82
            }

            SoundCue.CHARGED_IMPACT -> generateSamples(0.18) { t ->
                val sweepFreq = 190.0 - 95.0 * (t / 0.18)
                val sub = sin(2.0 * PI * sweepFreq * t) * exp(-t * 18.0) * 0.62
                val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 800.0) * 0.55
                val brass = sin(2.0 * PI * 980.0 * t) * exp(-t * 48.0) * 0.28
                (sub + snap + brass) * 0.85
            }

            SoundCue.CYCLE_SURGE -> generateSamples(0.24) { t ->
                val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 950.0) * 0.42
                val chord = sin(2.0 * PI * 440.0 * t) * 0.30 +
                    sin(2.0 * PI * 659.25 * t) * 0.28 +
                    sin(2.0 * PI * 880.0 * t) * 0.26 +
                    sin(2.0 * PI * 1318.5 * t) * 0.18
                (snap + chord * exp(-t * 14.0)) * 0.84
            }

            SoundCue.ECHO_STRIKE -> generateSamples(0.20) { t ->
                val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 1100.0) * 0.42
                val chord = sin(2.0 * PI * 659.25 * t) * 0.32 +
                    sin(2.0 * PI * 987.77 * t) * 0.28 +
                    sin(2.0 * PI * 1318.5 * t) * 0.24
                (snap + chord * exp(-t * 16.0)) * 0.82
            }

            SoundCue.AMPLIFY_BUY -> generateSamples(0.12) { t ->
                val stage = if (t < 0.042) 880.0 else 1318.5
                val localT = if (t < 0.042) t else t - 0.042
                val latch = (rng.nextDouble() * 2.0 - 1.0) * exp(-localT * 1200.0) * 0.52
                val tone = sin(2.0 * PI * stage * t) * exp(-localT * 46.0) * 0.42
                (latch + tone) * 0.80
            }

            SoundCue.BRASS_SWITCH -> generateSamples(0.14) { t ->
                val clack = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 1100.0) * 0.62
                val ring = sin(2.0 * PI * 1567.98 * t) * exp(-t * 28.0) * 0.36 +
                    sin(2.0 * PI * 2349.32 * t) * exp(-t * 36.0) * 0.20
                (clack + ring) * 0.82
            }

            SoundCue.PUZZLE_TAP -> generateSamples(0.018) { t ->
                // Crisp mechanical tile click
                val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 1550.0) * 0.64
                val tick = sin(2.0 * PI * 2900.0 * t) * exp(-t * 960.0) * 0.44
                (snap + tick) * 0.80
            }

            SoundCue.PUZZLE_SLIDE -> generateSamples(0.075) { t ->
                val wood = sin(2.0 * PI * (320.0 + t * 900.0) * t) * exp(-t * 42.0) * 0.42
                val rub = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 85.0) * 0.20
                (wood + rub) * 0.68
            }

            SoundCue.PUZZLE_SOLVE -> generateSamples(0.55) { t ->
                val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
                var sum = 0.0
                for (i in notes.indices) {
                    val start = i * 0.085
                    if (t >= start) {
                        val lt = t - start
                        sum += sin(2.0 * PI * notes[i] * lt) * exp(-lt * 6.5) * 0.30
                    }
                }
                sum * 0.85
            }

            SoundCue.PUZZLE_FAIL -> generateSamples(0.24) { t ->
                val thud = sin(2.0 * PI * (135.0 - 45.0 * t) * t) * exp(-t * 14.0) * 0.60
                val grit = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 65.0) * 0.28
                (thud + grit) * 0.78
            }

            SoundCue.FINALE_CHIME -> generateSamples(0.90) { t ->
                val chord = doubleArrayOf(261.63, 329.63, 392.0, 523.25, 659.25, 783.99)
                var sum = 0.0
                for (i in chord.indices) {
                    val start = i * 0.07
                    if (t >= start) {
                        val lt = t - start
                        sum += sin(2.0 * PI * chord[i] * lt) * exp(-lt * 3.8) * 0.22
                    }
                }
                sum * 0.88
            }

            SoundCue.ERROR_BUZZ -> generateSamples(0.28) { t ->
                val buzz = sin(2.0 * PI * 146.83 * t) * 0.45 + sin(2.0 * PI * 155.56 * t) * 0.45
                buzz * exp(-t * 7.0) * 0.72
            }
        }
    }

    private inline fun generateSamples(durationSec: Double, sampleAt: (Double) -> Double): ShortArray {
        val activeCount = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        val totalCount = activeCount.coerceAtLeast(1024)
        val out = ShortArray(totalCount)
        for (i in 0 until activeCount) {
            val t = i.toDouble() / sampleRate.toDouble()
            val v = sampleAt(t).coerceIn(-1.0, 1.0)
            out[i] = (v * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
