package com.example.ma_vibfluence.presentation

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class PatternId { P1, P2, P3, P4, P5, P6 }

/**
 * Reihenfolge der Muster pro User (Counterbalancing)
 */
val PATTERN_ORDERS: Map<Int, List<PatternId>> = mapOf(
    1 to listOf(
        PatternId.P1,
        PatternId.P2,
        PatternId.P3,
        PatternId.P4,
        PatternId.P5,
        PatternId.P6
    ),
    2 to listOf(
        PatternId.P1,
        PatternId.P5,
        PatternId.P4,
        PatternId.P3,
        PatternId.P2,
        PatternId.P6
    ),
    3 to listOf(
        PatternId.P1,
        PatternId.P3,
        PatternId.P2,
        PatternId.P4,
        PatternId.P5,
        PatternId.P6
    ),
    4 to listOf(
        PatternId.P1,
        PatternId.P4,
        PatternId.P2,
        PatternId.P3,
        PatternId.P5,
        PatternId.P6
    )
)

fun patternForLap(session: Int, lap: Int): PatternId {
    val order = PATTERN_ORDERS[session] ?: PATTERN_ORDERS.getValue(1)
    return order[(lap - 1).coerceIn(0, 5)]
}

fun vibratePattern(context: Context, patternId: PatternId) {
    val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    if (!vibrator.hasVibrator()) return


    // Ab Android 8 (API 26): Timing + Amplitude pro Segment
    val (timings, amplitudes) = when (patternId) {

        // P1: basline -> keine vibration
        PatternId.P1 -> Pair(
            longArrayOf(0, 1000),
            intArrayOf(0, 0)
        )

        // P2: langes durchgehende vibration
        PatternId.P2 -> Pair(
            longArrayOf(0, 6150),
            intArrayOf(0, 255)
        )

        // P3: kurze regelmäßige  vibration
        PatternId.P3 -> Pair(
            longArrayOf(0, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150), //6150ms
            intArrayOf(0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255)
        )

        // P4: w form
        PatternId.P4 -> Pair(
            longArrayOf(0, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 200, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 0, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 200, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200), //6120ms
            intArrayOf(0, 255, 0, 150, 0, 90, 0, 40, 0, 90, 0, 150, 0, 255, 0, 255, 0, 150, 0, 90, 0, 40, 0, 90, 0, 150, 0, 255, 0, 255, 0, 150, 0, 90, 0, 40, 0, 90, 0, 150, 0, 255, 0, 255, 0, 150, 0, 90, 0, 40, 0, 90, 0, 150, 0, 255)
        )

        // P5: komplex
        PatternId.P5 -> Pair(
            longArrayOf(0, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5, 200, 5), //6150ms
            intArrayOf(0, 40, 0, 90, 0, 150, 0, 255, 0, 40, 0, 90, 0, 150, 0, 255, 0, 40, 0, 90, 0, 150, 0, 255, 0, 150, 0, 90, 0, 40, 0, 255, 0, 150, 0, 90, 0, 40, 0, 255, 0, 150, 0, 90, 0, 40, 0, 40, 0, 90, 0, 150, 0, 255, 0, 150, 0, 90, 0, 40, 0)
        )

        // P6: baseline -> keine vibration
        PatternId.P6 -> Pair(
            longArrayOf(0, 1000),
            intArrayOf(0, 0)
        )
    }

    vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
}

