package org.odclcslkrpb5k.spacewars.core

import kotlin.math.abs
import kotlin.math.sin

/**
 * The jump between sectors, as a value: two images of her ship drift apart ([apart], -1..1) on a
 * wobble of their own, and she steers to keep them together. It lasts [TICKS] and never fails; how
 * well she kept them together ([focus], 0 perfect to 1 poor) decides the fuel it takes ([fuel]).
 */
data class Warp(val to: Cell, val tick: Long = 0, val apart: Float = 0f, val drift: Float = 0f) {
    val done: Boolean
        get() = tick >= TICKS

    /** How far apart the images were on average, 0 to 1. */
    val focus: Float
        get() = if (tick == 0L) 0f else (drift / tick).coerceIn(0f, 1f)

    /** Fuel the jump takes: more the further apart the images were kept. */
    val fuel: Float
        get() = FUEL * (1f + focus)

    fun step(input: FlightInput): Warp {
        if (done) return this
        val t = tick * Battle.DT
        val wobble = sin(t * WOBBLE_A) * PUSH_A + sin(t * WOBBLE_B) * PUSH_B
        val next =
            (apart + (wobble - input.steerX.coerceIn(-1f, 1f) * CORRECT) * Battle.DT).coerceIn(
                -1f,
                1f,
            )
        return copy(tick = tick + 1, apart = next, drift = drift + abs(next))
    }

    companion object {
        const val TICKS: Long = 3L * Battle.RATE
        const val FUEL: Float = 5f
        private const val WOBBLE_A = 1.4f
        private const val WOBBLE_B = 3.1f
        private const val PUSH_A = 0.9f
        private const val PUSH_B = 0.5f
        private const val CORRECT = 1.6f
    }
}

/**
 * Tilt, turned into steering. Gravity comes from the sensor in the device's own axes; [screen]
 * turns it into the screen's axes for the way the screen is turned ([rotation], quarter turns as
 * Android's Surface.ROTATION_0..270 count them; the game is landscape either way up). [steer] is
 * then how far from level, as -1..1 each way: tilting the right edge down steers right, the top
 * edge away (down) steers up. Level is however she held it when the flight began.
 */
object Tilt {
    /** Gravity in the screen's axes: x towards the screen's right edge, y towards its top. */
    fun screen(gx: Float, gy: Float, rotation: Int): Pair<Float, Float> =
        when (Math.floorMod(rotation, QUARTERS)) {
            0 -> gx to gy
            1 -> -gy to gx
            2 -> -gx to -gy
            else -> gy to -gx
        }

    /**
     * Steering from the screen-axis gravity [now] against [level], each way: no steer within
     * [DEAD], full steer at the [sensitivity]'s tilt, in metres a second squared from level.
     */
    fun steer(
        now: Pair<Float, Float>,
        level: Pair<Float, Float>,
        sensitivity: Sensitivity = Sensitivity.NORMAL,
    ): Pair<Float, Float> {
        val full = sensitivity.full
        fun axis(d: Float): Float {
            val past = abs(d) - DEAD
            if (past <= 0f) return 0f
            return (past / (full - DEAD)).coerceAtMost(1f) * if (d > 0) 1f else -1f
        }
        // The sensor reads "up": the right edge down tips up towards the left (-x), so steer is the
        // opposite of the change.
        return axis(level.first - now.first) to axis(level.second - now.second)
    }

    private const val QUARTERS = 4
    const val DEAD: Float = 0.6f
}

/**
 * How much tilt steers fully, which she (or a parent) can change on the map: a gentle setting needs
 * a bigger tilt, a quick one a smaller. Saved with the best score; saved by position, so append.
 */
enum class Sensitivity(
    /** Tilt for full steer, in metres a second squared from level (about 30, 20 and 14 degrees). */
    val full: Float
) {
    GENTLE(GENTLE_TILT),
    NORMAL(NORMAL_TILT),
    QUICK(QUICK_TILT);

    /** The next setting round: gentle, normal, quick, gentle. */
    fun next(): Sensitivity = entries[(ordinal + 1) % entries.size]
}

private const val GENTLE_TILT = 5f
private const val NORMAL_TILT = 3.5f
private const val QUICK_TILT = 2.4f
