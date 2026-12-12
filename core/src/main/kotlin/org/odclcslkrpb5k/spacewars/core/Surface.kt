package org.odclcslkrpb5k.spacewars.core

import kotlin.math.abs
import kotlin.math.sin

/** Why she flies low over a planet. */
enum class Mission {
    /** Her planet is under attack: pop every raider. */
    DEFEND,

    /** Friends are stranded: fly over each to pick it up. Raiders get in the way. */
    RESCUE,

    /** Her planet, safe: fly into the dock for fuel and repairs. */
    DOCK,
}

/** What is on the ground ahead. Append only. */
enum class GroundKind {
    /** A robot raider: weaves about, fires now and then; pop it. */
    RAIDER,

    /** A stranded friend, waving: fly over it to pick it up. */
    FRIEND,

    /** Her planet's dock: fly into it. */
    DOCK,
}

/**
 * A thing on the ground: its kind, the line it keeps to ([lx], across, -1..1), when it came into
 * view ([born]), and when it was popped or picked up (null while still there). Its distance ahead
 * follows from its age ([at]): it comes towards her, and one she passes comes round again (a raider
 * that gets past, a friend missed, the dock missed): nothing starts over.
 */
data class GroundThing(
    val kind: GroundKind,
    val lx: Float,
    val born: Long,
    val doneAt: Long? = null,
) {
    val here: Boolean
        get() = doneAt == null

    /** Across (x) and ahead (d: 1 at the horizon, 0 at her ship) at [tick]. */
    fun at(tick: Long): Space {
        val age = (tick - born) * Battle.DT
        val d = 1f - (age * Surface.SPEED) % 1f
        val x = if (kind == GroundKind.RAIDER) lx + sin(age * WEAVE + lx * PHASE) * SWING else lx
        return Space(x.coerceIn(-EDGE, EDGE), 0f, d)
    }

    private companion object {
        const val WEAVE = 1.7f
        const val PHASE = 4f
        const val SWING = 0.3f
        const val EDGE = 0.9f
    }
}

/**
 * Flying low over a planet, as a value: the ground scrolls at a steady speed ([SPEED]); she steers
 * left and right with tilt; either cannon fires straight ahead. Raiders pop when her bolt reaches
 * them within [HIT]; friends are picked up and the dock entered when they reach her within [REACH];
 * raiders' bolts cost her a point of energy if they reach her within [SHIP]. Done when the mission
 * is: every raider popped (defend), every friend picked up (rescue), the dock entered (dock).
 */
data class Surface(
    val mission: Mission,
    val things: List<GroundThing>,
    val tick: Long = 0,
    val x: Float = 0f,
    val bolts: List<Bolt> = emptyList(),
    val energy: Int = Battle.ENERGY,
    val guardUntil: Long = 0,
    /** How far her ship is rolled into a turn, -1 (left) to 1 (right), following her steering. */
    val bank: Float = 0f,
    val readyAt: Long = 0,
    val score: Int = 0,
    val fired: Int = 0,
    val picked: Int = 0,
    val docked: Boolean = false,
    /** She shot the fuel depot (the dock): a very bad idea. */
    val depotHit: Boolean = false,
    /** The planet's look (its craters and mountains), the same every visit to it. */
    val seed: Long = 0,
    /** How many shots the raiders have fired at her. */
    val enemyFired: Int = 0,
    /** How far into the journey (the star system): later raiders are worth more. */
    val level: Int = 0,
) {
    val done: Boolean
        get() =
            when (mission) {
                Mission.DEFEND -> things.none { it.kind == GroundKind.RAIDER && it.here }
                Mission.RESCUE -> things.none { it.kind == GroundKind.FRIEND && it.here }
                Mission.DOCK -> docked
            }

    val lost: Boolean
        get() = energy <= 0

    val popped: Int
        get() = things.count { it.kind == GroundKind.RAIDER && !it.here }

    fun step(input: FlightInput): Surface {
        if (done || lost || depotHit) return copy(tick = tick + 1)
        val steered =
            copy(
                x = (x + input.steerX.coerceIn(-1f, 1f) * SHIP_STEP).coerceIn(-EDGE, EDGE),
                bank = bank + (input.steerX.coerceIn(-1f, 1f) - bank) * Battle.BANK_EASE,
            )
        return steered.fire(input).raidersFire().reach().fly().copy(tick = tick + 1)
    }

    private fun fire(input: FlightInput): Surface {
        if (tick < readyAt || !(input.fireLeft || input.fireRight)) return this
        val side = if (input.fireLeft) -CANNON else CANNON
        return copy(
            bolts = bolts + Bolt(x + side, 0f, 0f, 0f, 0f, MY_BOLT_STEP, mine = true),
            readyAt = tick + Battle.RELOAD_TICKS,
            fired = fired + 1,
        )
    }

    /** Raiders fire on their own beat once well in view, at where she is. */
    private fun raidersFire(): Surface {
        val shots =
            things.withIndex().mapNotNull { (i, t) ->
                val p = t.at(tick)
                val beat = RAIDER_BEAT + i * BEAT_SHIFT
                val firing =
                    t.kind == GroundKind.RAIDER &&
                        t.here &&
                        p.z in NEAR..FAR &&
                        (tick - t.born) % beat == 0L
                if (!firing) return@mapNotNull null
                val ticks = (p.z / ENEMY_BOLT_STEP).coerceAtLeast(1f)
                Bolt(p.x, 0f, p.z, (x - p.x) / ticks, 0f, -ENEMY_BOLT_STEP, mine = false)
            }
        return if (shots.isEmpty()) this
        else copy(bolts = bolts + shots, enemyFired = enemyFired + shots.size)
    }

    /** Friends and the dock that reach her ship, within reach, are hers. */
    private fun reach(): Surface {
        var got = 0
        var dock = docked
        val now = things.map { t ->
            val was = t.at(tick).z
            val then = t.at(tick + 1)
            val arriving =
                t.here && t.kind != GroundKind.RAIDER && then.z > was && abs(then.x - x) < REACH
            when {
                !arriving -> t
                t.kind == GroundKind.DOCK -> t.also { dock = true }
                else -> t.copy(doneAt = tick).also { got++ }
            }
        }
        return copy(
            things = now,
            picked = picked + got,
            docked = dock,
            score = score + got * FRIEND_POINTS,
        )
    }

    private fun fly(): Surface {
        var thingsNow = things
        var points = 0
        var hurt = false
        var depot = depotHit
        val dock = things.firstOrNull { it.kind == GroundKind.DOCK }
        val flying = bolts.mapNotNull { b ->
            val next = b.copy(x = b.x + b.dx, z = b.z + b.dz)
            if (!b.mine) {
                if (next.z > 0f) return@mapNotNull next
                if (tick >= guardUntil && abs(next.x - x) < SHIP) hurt = true
                return@mapNotNull null
            }
            val hit =
                thingsNow.indices.firstOrNull { i ->
                    val t = thingsNow[i]
                    t.here && t.kind == GroundKind.RAIDER && crosses(b, next, t, HIT)
                }
            when {
                dock != null && crosses(b, next, dock, DEPOT) -> null.also { depot = true }
                hit != null -> {
                    thingsNow =
                        thingsNow.toMutableList().also { it[hit] = it[hit].copy(doneAt = tick) }
                    points += RAIDER_POINTS * (AWARD_BASE + level) / AWARD_BASE
                    null
                }
                next.z > 1f -> null
                else -> next
            }
        }
        return copy(
            bolts = flying,
            things = thingsNow,
            depotHit = depot,
            score = score + points,
            energy = if (hurt) energy - 1 else energy,
            guardUntil = if (hurt) tick + Battle.GUARD_TICKS else guardUntil,
        )
    }

    /** Whether her bolt [b], moving to [next], reaches [t] this tick within [width] across. */
    private fun crosses(b: Bolt, next: Bolt, t: GroundThing, width: Float): Boolean {
        val from = t.at(tick)
        val to = t.at(tick + 1)
        return b.z <= from.z && next.z >= to.z && abs(to.x - b.x) < width
    }

    companion object {
        /** How fast the ground comes towards her: the whole view in this many... per second. */
        const val SPEED: Float = 0.3f
        const val HIT: Float = 0.14f

        /** The depot is wide: a bolt anywhere across it hits it. */
        const val DEPOT: Float = 0.22f
        const val REACH: Float = 0.18f
        const val SHIP: Float = 0.1f
        const val RAIDER_POINTS: Int = 200
        const val FRIEND_POINTS: Int = 300
        private const val SHIP_STEP = 1.2f * Battle.DT
        private const val EDGE = 0.9f
        private const val CANNON = 0.05f
        private const val MY_BOLT_STEP = 1.4f * Battle.DT
        private const val ENEMY_BOLT_STEP = 0.6f * Battle.DT
        private const val RAIDER_BEAT = 3L * Battle.RATE / 2
        private const val BEAT_SHIFT = 17L
        private const val NEAR = 0.15f
        private const val FAR = 0.95f
        private const val AWARD_BASE = 2
        private const val SPACING = 50L

        /**
         * A mission's ground: [raiders] raiders and [friends] friends, or the dock, each on its own
         * line, coming into view one after another.
         */
        fun make(
            mission: Mission,
            raiders: Int,
            friends: Int,
            seed: Long,
            level: Int = 0,
        ): Surface {
            val lines = listOf(-0.6f, 0.4f, -0.1f, 0.7f, -0.8f, 0.1f, 0.55f, -0.35f)
            fun line(i: Int) = lines[Math.floorMod((seed + i * LINE_STEP).toInt(), lines.size)]
            val things = mutableListOf<GroundThing>()
            if (mission == Mission.DOCK) things += GroundThing(GroundKind.DOCK, line(0) * HALF, 0)
            repeat(friends) {
                things += GroundThing(GroundKind.FRIEND, line(it + 1), it * SPACING * 2)
            }
            repeat(raiders) {
                things += GroundThing(GroundKind.RAIDER, line(it + friends + 2), it * SPACING)
            }
            return Surface(mission, things, seed = seed, level = level)
        }

        private const val LINE_STEP = 3L
        private const val HALF = 0.5f
    }
}
