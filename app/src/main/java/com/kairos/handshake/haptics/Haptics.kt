package com.kairos.handshake.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi

enum class Pattern { DEAL, REMIND, DONE }

/**
 * The three app haptics. Haptic compositions on API 30+ when the phone supports every primitive we use;
 * otherwise waveform versions of all three with the same rhythm (never a mix of the two).
 */
class Haptics(context: Context) {
    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    /** True when the composition versions are used. Shown on the Debug screen. */
    val usesPrimitives: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator.areAllPrimitivesSupported(*Primitives.ALL)

    fun play(pattern: Pattern) {
        if (!vibrator.hasVibrator()) return
        // The SDK check repeats what usesPrimitives knows, so lint can see the API 30 guard.
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && usesPrimitives) {
            Primitives.effect(pattern)
        } else {
            Waveforms.effect(pattern, vibrator.hasAmplitudeControl())
        }
        vibrator.vibrate(effect)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private object Primitives {
        val ALL = intArrayOf(
            VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_TICK,
            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
            VibrationEffect.Composition.PRIMITIVE_QUICK_FALL,
        )

        fun effect(pattern: Pattern): VibrationEffect {
            val c = VibrationEffect.startComposition()
            when (pattern) {
                Pattern.DEAL -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK)
                Pattern.REMIND -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 1f, Rhythm.REMIND_GAP_MS)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, Rhythm.REMIND_GAP_MS)
                Pattern.DONE -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_SLOW_RISE)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL)
            }
            return c.compose()
        }
    }

    /** Timings in ms, alternating off and on; amplitudes 0 to 255 for each step. */
    internal object Waveforms {
        fun timings(pattern: Pattern): LongArray = when (pattern) {
            // quick rise (three steps up), short pause, click
            Pattern.DEAL -> longArrayOf(0, 25, 25, 25, 40, 30)
            // tick, gap, tick, gap, click
            Pattern.REMIND -> longArrayOf(0, 20, Rhythm.REMIND_GAP_MS.toLong(), 20, Rhythm.REMIND_GAP_MS.toLong(), 35)
            // slow rise (four steps up), quick fall (two steps down)
            Pattern.DONE -> longArrayOf(0, 70, 70, 70, 70, 30, 30)
        }

        fun amplitudes(pattern: Pattern): IntArray = when (pattern) {
            Pattern.DEAL -> intArrayOf(0, 80, 160, 230, 0, 255)
            Pattern.REMIND -> intArrayOf(0, 140, 0, 140, 0, 255)
            Pattern.DONE -> intArrayOf(0, 50, 100, 170, 255, 140, 50)
        }

        /** Without amplitude control a step is on or off; ramps become one continuous pulse. */
        fun onOff(pattern: Pattern): LongArray = when (pattern) {
            Pattern.DEAL -> longArrayOf(0, 75, 40, 30)
            Pattern.REMIND -> longArrayOf(0, 20, Rhythm.REMIND_GAP_MS.toLong(), 20, Rhythm.REMIND_GAP_MS.toLong(), 35)
            Pattern.DONE -> longArrayOf(0, 280, 20, 40)
        }

        fun effect(pattern: Pattern, amplitude: Boolean): VibrationEffect =
            if (amplitude) {
                VibrationEffect.createWaveform(timings(pattern), amplitudes(pattern), NO_REPEAT)
            } else {
                VibrationEffect.createWaveform(onOff(pattern), NO_REPEAT)
            }

        private const val NO_REPEAT = -1
    }

    private object Rhythm {
        const val REMIND_GAP_MS = 100
    }
}
