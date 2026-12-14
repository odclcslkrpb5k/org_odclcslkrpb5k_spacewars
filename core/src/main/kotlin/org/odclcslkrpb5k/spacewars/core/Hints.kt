package org.odclcslkrpb5k.spacewars.core

import kotlin.math.abs

/** The things a hint shows her how to do. Saved by position: append only. */
enum class Hint(
    /** How many times she does it before its hint retires. */
    val learnedAfter: Int,
    /** Ticks without doing it, where it would help, before its hint comes back (or 0: never). */
    val stuckTicks: Long,
) {
    /** On the map: tap a sector to jump there (learned by jumping). */
    TAP_MAP(TAP_LEARNED, TAP_STUCK),

    /** In a jump: tilt to keep the two images together (learned by jumps kept close). */
    KEEP_TOGETHER(KEEP_LEARNED, 0L),

    /** In flight: tilt the tablet to steer (learned by seconds of steering). */
    TILT(TILT_LEARNED, TILT_STUCK),

    /** In a fight or over raiders: hold a finger on an edge to fire (learned by shots). */
    FIRE(FIRE_LEARNED, FIRE_STUCK),
}

private const val TAP_LEARNED = 3
private const val TAP_STUCK = 20L * Battle.RATE
private const val KEEP_LEARNED = 3
private const val TILT_LEARNED = 5
private const val TILT_STUCK = 8L * Battle.RATE
private const val FIRE_LEARNED = 10
private const val FIRE_STUCK = 6L * Battle.RATE

/**
 * What she has learned, for a player who cannot read: each [Hint] shows (a ghost hand acting it
 * out) where it helps, after a moment, until she has done it [Hint.learnedAfter] times; and comes
 * back if she goes [Hint.stuckTicks] there without doing it. One hint at a time. Hints never stop
 * the game. What she has learned is kept between games ([learned]); a parent can [reset] it.
 */
class Hints {
    /** How many times she has done each hint's thing, by [Hint] position. */
    val learned: IntArray = IntArray(Hint.entries.size)

    /** Ticks, where each hint would help, since she last did its thing. */
    private val since = LongArray(Hint.entries.size)

    /** Ticks of steering not yet counted as a second. */
    private var steering = 0

    /** The hint to show now, if any. */
    var showing: Hint? = null
        private set

    /** Forgets everything learned (a parent's reset, for a new player). */
    fun reset() {
        learned.fill(0)
        since.fill(0)
        showing = null
    }

    /** Takes in a tick that went from [before] to [after] with [input]. */
    fun step(before: Mode, after: Mode, input: FlightInput) {
        // A tap starts a jump between ticks: its first tick is the sign she tapped.
        if (before is Mode.Jumping && before.warp.tick == 0L) did(Hint.TAP_MAP)
        if (before is Mode.Jumping && after !is Mode.Jumping && abs(before.warp.apart) < CLOSE) {
            did(Hint.KEEP_TOGETHER)
        }
        steered(after, input)
        if (shots(after) > shots(before)) did(Hint.FIRE)
        for (h in Hint.entries) if (helps(h, after)) since[h.ordinal]++ else since[h.ordinal] = 0
        showing = Hint.entries.firstOrNull { h -> helps(h, after) && due(h) }
    }

    /** Each second of steering in flight counts towards [Hint.TILT]. */
    private fun steered(mode: Mode, input: FlightInput) {
        val flying = mode is Mode.Fighting || mode is Mode.Landing
        if (!flying || (abs(input.steerX) <= STEERING && abs(input.steerY) <= STEERING)) return
        if (++steering < Battle.RATE) return
        steering = 0
        did(Hint.TILT)
    }

    private fun did(h: Hint) {
        learned[h.ordinal] = (learned[h.ordinal] + 1).coerceAtMost(MOST)
        since[h.ordinal] = 0
    }

    /** Whether [h] is shown: still being learned, or she seems stuck; after a moment either way. */
    private fun due(h: Hint): Boolean {
        val t = since[h.ordinal]
        val learning = learned[h.ordinal] < h.learnedAfter
        val stuck = h.stuckTicks > 0 && t >= h.stuckTicks
        return t >= DELAY_TICKS && (learning || stuck)
    }

    /** Whether [h] would help in [mode]. */
    private fun helps(h: Hint, mode: Mode): Boolean =
        when (h) {
            Hint.TAP_MAP -> mode == Mode.Map
            Hint.KEEP_TOGETHER -> mode is Mode.Jumping
            Hint.TILT -> mode is Mode.Fighting || mode is Mode.Landing
            Hint.FIRE ->
                mode is Mode.Fighting ||
                    (mode is Mode.Landing && mode.surface.mission != Mission.DOCK)
        }

    private fun shots(mode: Mode): Int =
        when (mode) {
            is Mode.Fighting -> mode.battle.fired
            is Mode.Landing -> mode.surface.fired
            Mode.Map,
            is Mode.Jumping,
            is Mode.Cheering,
            is Mode.Refuelling,
            is Mode.BlastOff,
            is Mode.Towed,
            is Mode.Lit -> 0
        }

    private companion object {
        /** A moment before a hint shows, so it never flashes up as a screen begins. */
        const val DELAY_TICKS = 3L * Battle.RATE / 2
        const val CLOSE = 0.1f
        const val STEERING = 0.5f

        /** Counts stop here: they are kept in a byte. */
        const val MOST = 100
    }
}
