package org.odclcslkrpb5k.spacewars.core

import kotlin.math.abs

/**
 * A bug swarm's part of a battle: bugs keep coming, many at a time, spread over the view, and one
 * in ten dives at her ship; they never fire, but one that passes her depth close to her ship costs
 * her a point of energy (unless she is in her safe moment after a hit). Bugs that fly past are
 * gone.
 */
internal object Swarm {
    fun step(b: Battle): Battle = pass(dive(send(b)))

    /** Diving bugs, once they are well on their way in, steer at her ship. */
    private fun dive(b: Battle): Battle {
        if (b.crafts.none { it.dives && it.flying }) return b
        return b.copy(
            crafts =
                b.crafts.map { c ->
                    if (c.dives && c.flying && c.at(b.tick).z < DIVE_FROM)
                        c.towards(b.x, b.y, DIVE_STEP)
                    else c
                }
        )
    }

    private fun send(b: Battle): Battle {
        val flying = b.crafts.count { it.flying && it.kind == CraftKind.BUG }
        if (flying >= AT_ONCE || b.tick < b.sent * SPACING_TICKS) return b
        // Spread over the whole view, a cloud rather than a line; one in ten dives at her.
        val lx = spread(b.seed, b.sent, 1).coerceIn(-EDGE, EDGE)
        val ly = (b.y * NEAR_HER + spread(b.seed, b.sent, 2)).coerceIn(-EDGE, EDGE)
        val dives = (spread(b.seed, b.sent, DIVE_SALT) + SPREAD) / (2 * SPREAD) < DIVERS
        val bug = Craft(CraftKind.BUG, lx, ly, b.tick, dives = dives)
        return b.copy(crafts = b.crafts + bug, sent = b.sent + 1)
    }

    private fun pass(b: Battle): Battle {
        var hurt = false
        val kept =
            b.crafts.filter { c ->
                if (c.kind != CraftKind.BUG || !c.flying) return@filter true
                val now = c.at(b.tick)
                val next = c.at(b.tick + 1)
                val close = abs(next.x - b.x) < Battle.BUG_HIT && abs(next.y - b.y) < Battle.BUG_HIT
                val crossing = now.z >= 0f && next.z < 0f
                if (crossing && close && b.tick >= b.guardUntil) hurt = true
                next.z > GONE
            }
        if (!hurt) return b.copy(crafts = kept)
        return b.copy(
            crafts = kept,
            energy = b.energy - 1,
            guardUntil = b.tick + Battle.GUARD_TICKS,
            hitsTaken = b.hitsTaken + 1,
        )
    }

    /** An offset in -[SPREAD]..[SPREAD] for bug [n] of the swarm of [seed], the same every time. */
    private fun spread(seed: Long, n: Int, salt: Int): Float {
        var h = seed xor (n * MIX_A + salt * MIX_B)
        h = (h xor (h ushr SHIFT)) * MIX_C
        h = h xor (h ushr SHIFT)
        return ((h and MASK).toFloat() / MASK * 2 - 1) * SPREAD
    }

    /** Bugs flying at once, and the time between one setting off and the next. */
    const val AT_ONCE: Int = 18
    const val SPACING_TICKS: Long = Battle.RATE / 8L

    /** The share of bugs that dive at her. */
    const val DIVERS: Float = 0.1f

    private const val SPREAD = 0.8f
    private const val NEAR_HER = 0.3f
    private const val DIVE_SALT = 3
    private const val DIVE_FROM = 0.7f

    /** How fast a diving bug turns at her: dodgeable, if she moves. */
    private const val DIVE_STEP = 0.006f
    private const val EDGE = 0.85f

    /** How far behind her a bug is gone. */
    private const val GONE = -0.3f
    private const val MIX_A = -0x61C8864680B583EBL
    private const val MIX_B = 0x2545F4914F6CDD1DL
    private const val MIX_C = -0x40A7B892E31B1A47L
    private const val SHIFT = 31
    private const val MASK = 0xFFFFL
}
