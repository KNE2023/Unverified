package com.unverified.app.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticCue {
    TAP_LIGHT,
    TAP_PRECISION,
    TAP_ORBITAL,
    CHARGED_PRESS,
    CYCLE_SURGE,
    ECHO_STRIKE,
    AMPLIFY_CLICK,
    BRASS_SWITCH,
    PUZZLE_TICK,
    PUZZLE_SOLVE,
    PUZZLE_FAIL
}

/**
 * Custom Android haptic motor curves using VibrationEffect waveforms.
 */
class HapticEngine(context: Context) {
    @Volatile
    var enabled: Boolean = true

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun trigger(cue: HapticCue) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            val effect = when (cue) {
                HapticCue.TAP_LIGHT -> VibrationEffect.createWaveform(
                    longArrayOf(0, 12),
                    intArrayOf(0, 68),
                    -1
                )
                HapticCue.TAP_PRECISION -> VibrationEffect.createWaveform(
                    longArrayOf(0, 10, 14, 10),
                    intArrayOf(0, 95, 0, 140),
                    -1
                )
                HapticCue.TAP_ORBITAL -> VibrationEffect.createWaveform(
                    longArrayOf(0, 12, 16, 18),
                    intArrayOf(0, 120, 0, 190),
                    -1
                )
                HapticCue.CHARGED_PRESS -> VibrationEffect.createWaveform(
                    longArrayOf(0, 28, 18, 22),
                    intArrayOf(0, 220, 90, 180),
                    -1
                )
                HapticCue.CYCLE_SURGE -> VibrationEffect.createWaveform(
                    longArrayOf(0, 20, 16, 36, 16, 18),
                    intArrayOf(0, 160, 0, 255, 0, 140),
                    -1
                )
                HapticCue.ECHO_STRIKE -> VibrationEffect.createWaveform(
                    longArrayOf(0, 16, 20, 24),
                    intArrayOf(0, 180, 0, 235),
                    -1
                )
                HapticCue.AMPLIFY_CLICK -> VibrationEffect.createWaveform(
                    longArrayOf(0, 16, 22, 14),
                    intArrayOf(0, 130, 0, 185),
                    -1
                )
                HapticCue.BRASS_SWITCH -> VibrationEffect.createWaveform(
                    longArrayOf(0, 14, 18, 24),
                    intArrayOf(0, 170, 0, 220),
                    -1
                )
                HapticCue.PUZZLE_TICK -> VibrationEffect.createWaveform(
                    longArrayOf(0, 10),
                    intArrayOf(0, 60),
                    -1
                )
                HapticCue.PUZZLE_SOLVE -> VibrationEffect.createWaveform(
                    longArrayOf(0, 20, 40, 26, 40, 42),
                    intArrayOf(0, 110, 0, 165, 0, 245),
                    -1
                )
                HapticCue.PUZZLE_FAIL -> VibrationEffect.createWaveform(
                    longArrayOf(0, 45, 30, 55),
                    intArrayOf(0, 210, 0, 170),
                    -1
                )
            }
            vib.vibrate(effect)
        } catch (_: Throwable) {
            // Safe fallback if vibration service unavailable
        }
    }
}
