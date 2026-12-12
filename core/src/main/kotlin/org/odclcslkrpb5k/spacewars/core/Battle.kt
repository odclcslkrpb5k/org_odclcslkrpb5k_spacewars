package org.odclcslkrpb5k.spacewars.core

import kotlin.math.abs
import kotlin.math.sin

/**
 * What she asks of the ship this tick: steer (-1..1 each way, from tilt: positive is right and up),
 * and which cannon fires.
 */
data class FlightInput(
    val steerX: Float = 0f,
    val steerY: Float = 0f,
    val fireLeft: Boolean = false,
    val fireRight: Boolean = false,
)

private const val DRONE_POINTS = 100
private const val DRONE_SPEED = 0.22f
private const val DRONE_FIRES = 1.2f
private const val DART_HITS = 2
private const val DART_POINTS = 150
private const val DART_SPEED = 0.32f
private const val DART_FIRES = 1.0f
private const val CARRIER_HITS = 10
private const val CARRIER_POINTS = 800
private const val CARRIER_SPEED = 0.18f
private const val CARRIER_FIRES = 2.2f
private const val MINION_POINTS = 50
private const val MINION_SPEED = 0.34f
private const val MINION_FIRES = 1.3f

/** The robot craft of a fleet. Each is hit [hits] times to pop, for [points]. Append only. */
enum class CraftKind(
    val hits: Int,
    val points: Int,
    /** How fast it comes in from the distance, in depth a second. */
    val speed: Float,
    /** Seconds between its shots. */
    val fires: Float,
) {
    /** Small and slow, weaving gently. */
    DRONE(1, DRONE_POINTS, DRONE_SPEED, DRONE_FIRES),

    /** Quicker, weaving wider. */
    DART(DART_HITS, DART_POINTS, DART_SPEED, DART_FIRES),

    /** The fleet's carrier, last to come: big, hovering, six hits; it sends out minions. */
    CARRIER(CARRIER_HITS, CARRIER_POINTS, CARRIER_SPEED, CARRIER_FIRES),

    /** A small craft a carrier sends out: it flies and fires on its own. */
    MINION(1, MINION_POINTS, MINION_SPEED, MINION_FIRES),
}

/**
 * A craft: what it is, the lane it weaves about ([lx], [ly]), when it came ([born]), hits left, and
 * when it popped (null while it flies). Where it is follows from its age alone ([at]), so a battle
 * is the same every time.
 */
data class Craft(
    val kind: CraftKind,
    val lx: Float,
    val ly: Float,
    val born: Long,
    val hits: Int = kind.hits,
    val poppedAt: Long? = null,
    /** The depth it starts from: the far edge, or (a minion) its carrier's. */
    val from: Float = 1f,
) {
    val flying: Boolean
        get() = poppedAt == null

    /**
     * Where it is at [tick]: x and y weaving about its lane, and z (1 far, 0 at her ship) coming
     * in, turning back before it reaches her (no ramming), and coming in again. The carrier hovers.
     */
    fun at(tick: Long): Space {
        val age = (tick - born) * Battle.DT
        val wx = sin(age * WEAVE_X + lx * PHASE) * WEAVE
        val wy = sin(age * WEAVE_Y + ly * PHASE) * WEAVE * HALF
        val z =
            if (kind == CraftKind.CARRIER) {
                CARRIER_Z + sin(age * CARRIER_BOB) * CARRIER_SWING
            } else {
                // From the far edge in to NEAREST and back out, over and over: a triangle wave.
                val span = 1f - NEAREST
                val travel = (age * kind.speed + (1f - from)) % (2 * span)
                if (travel < span) 1f - travel else NEAREST + (travel - span)
            }
        val weave = if (kind == CraftKind.DART) 2f else 1f
        return Space(
            (lx + wx * weave).coerceIn(-EDGE, EDGE),
            (ly + wy * weave).coerceIn(-EDGE, EDGE),
            z,
        )
    }

    private companion object {
        const val WEAVE_X = 1.3f
        const val WEAVE_Y = 0.9f
        const val PHASE = 5f
        const val WEAVE = 0.25f
        const val HALF = 0.5f
        const val CARRIER_Z = 0.6f
        const val CARRIER_SWING = 0.15f
        const val CARRIER_BOB = 0.7f
        const val NEAREST = 0.18f
        const val EDGE = 0.9f
    }
}

/**
 * A point in the battle: x across the view (-1 left to 1 right), y (-1 top to 1 bottom), z its
 * depth (0 her ship, 1 far away).
 */
data class Space(val x: Float, val y: Float, val z: Float)

/** A bolt in flight, moving [dx], [dy], [dz] each tick; [mine] when she fired it. */
data class Bolt(
    val x: Float,
    val y: Float,
    val z: Float,
    val dx: Float,
    val dy: Float,
    val dz: Float,
    val mine: Boolean,
)

/**
 * A space battle with one fleet, as a value: each [step] is one tick, so the same fleet and the
 * same input always play out the same way. Craft come in a few at a time ([MOST_AT_ONCE]); the
 * carrier (which sends out minions) comes last. Her ship moves about the view with tilt; each
 * side's tap fires that side's cannon straight ahead. A craft is hit where her bolt reaches its
 * depth within [HIT] of it, at any size. Craft fire at where her ship is; a bolt that reaches her
 * ship within [SHIP] costs a point of [energy], and she is safe for [GUARD_TICKS] after. The battle
 * is [won] when every craft has popped, and [lost] when her energy is gone (the ship is towed home:
 * no game over).
 */
data class Battle(
    val size: Int,
    val seed: Long,
    val tick: Long = 0,
    val x: Float = 0f,
    val y: Float = SHIP_START_Y,
    val crafts: List<Craft> = emptyList(),
    val bolts: List<Bolt> = emptyList(),
    val sent: Int = 0,
    val energy: Int = ENERGY,
    val guardUntil: Long = 0,
    val readyAt: Long = 0,
    val score: Int = 0,
    val fired: Int = 0,
    val enemyFired: Int = 0,
    val hitsTaken: Int = 0,
    /** How far she is rolled into a turn, -1 (left) to 1 (right), following her steering. */
    val bank: Float = 0f,
    /** How far her nose is tipped up (1) or down (-1), following her steering. */
    val pitch: Float = 0f,
) {
    init {
        require(size >= 1) { "size" }
    }

    val won: Boolean
        get() = sent == size && crafts.none { it.flying }

    val lost: Boolean
        get() = energy <= 0

    val popped: Int
        get() = crafts.count { !it.flying }

    fun step(input: FlightInput): Battle {
        if (won || lost) return copy(tick = tick + 1)
        return steer(input).fire(input).send().release().enemiesFire().fly().copy(tick = tick + 1)
    }

    private fun steer(input: FlightInput): Battle =
        copy(
            x = (x + input.steerX.coerceIn(-1f, 1f) * SHIP_STEP).coerceIn(-SHIP_EDGE, SHIP_EDGE),
            // Steering up (positive) moves her up the view, where y grows downwards.
            y = (y - input.steerY.coerceIn(-1f, 1f) * SHIP_STEP).coerceIn(-SHIP_EDGE, SHIP_EDGE),
            bank = bank + (input.steerX.coerceIn(-1f, 1f) - bank) * BANK_EASE,
            pitch = pitch + (input.steerY.coerceIn(-1f, 1f) - pitch) * BANK_EASE,
        )

    private fun fire(input: FlightInput): Battle {
        if (tick < readyAt || !(input.fireLeft || input.fireRight)) return this
        val side = if (input.fireLeft) -CANNON else CANNON
        val bolt = Bolt(x + side, y, 0f, 0f, 0f, MY_BOLT_STEP, mine = true)
        return copy(bolts = bolts + bolt, readyAt = tick + RELOAD_TICKS, fired = fired + 1)
    }

    /** The next craft comes when there is room and its turn has come; the carrier comes last. */
    private fun send(): Battle {
        val flying = crafts.count { it.flying && it.kind != CraftKind.MINION }
        val due = tick >= sent * SPACING_TICKS
        if (sent == size || flying >= MOST_AT_ONCE || !due) return this
        val last = sent == size - 1
        if (last && flying > 0) return this
        val kind =
            when {
                last -> CraftKind.CARRIER
                hash(sent, 0) % DART_EVERY == 0 -> CraftKind.DART
                else -> CraftKind.DRONE
            }
        val lx = lane(hash(sent, 1))
        val ly = lane(hash(sent, 2)) * LANE_Y
        return copy(crafts = crafts + Craft(kind, lx, ly, tick), sent = sent + 1)
    }

    /**
     * A flying carrier sends out a minion every [RELEASE_TICKS], from where it is, while fewer than
     * [MOST_MINIONS] of its minions fly.
     */
    private fun release(): Battle {
        val carrier =
            crafts.firstOrNull { it.kind == CraftKind.CARRIER && it.flying } ?: return this
        val age = tick - carrier.born
        val minions = crafts.count { it.kind == CraftKind.MINION && it.flying }
        if (age == 0L || age % RELEASE_TICKS != 0L || minions >= MOST_MINIONS) return this
        val p = carrier.at(tick)
        return copy(crafts = crafts + Craft(CraftKind.MINION, p.x, p.y, tick, from = p.z))
    }

    private fun hash(n: Int, salt: Int): Int =
        Math.floorMod((seed * HASH_A + n * HASH_B + salt * HASH_C).toInt(), HASH_RANGE)

    private fun lane(h: Int): Float = (h % LANES) / (LANES - 1f) * 2 * LANE - LANE

    /** Each craft fires on its own beat, once it is close enough to see her. */
    private fun enemiesFire(): Battle {
        val newBolts =
            crafts.withIndex().mapNotNull { (i, c) ->
                val p = c.at(tick)
                val beat = (c.kind.fires * RATE).toLong()
                val age = tick - c.born
                val onBeat = age >= beat && (age + i * BEAT_SHIFT) % beat == 0L
                if (!c.flying || p.z > SEES || !onBeat) return@mapNotNull null
                // Aimed at where her ship is now: moving on dodges it.
                val ticks = (p.z / ENEMY_BOLT_STEP).coerceAtLeast(1f)
                Bolt(
                    p.x,
                    p.y,
                    p.z,
                    (x - p.x) / ticks,
                    (y - p.y) / ticks,
                    -ENEMY_BOLT_STEP,
                    mine = false,
                )
            }
        return if (newBolts.isEmpty()) this
        else copy(bolts = bolts + newBolts, enemyFired = enemyFired + newBolts.size)
    }

    /** The craft her bolt [b], moving to [next], reaches this tick, if any (by index). */
    private fun reaches(b: Bolt, next: Bolt, among: List<Craft>): Int? =
        among.indices.firstOrNull { i ->
            val c = among[i]
            // They move towards each other: compare where each starts and ends.
            val from = c.at(tick)
            val to = c.at(tick + 1)
            val depth = b.z <= from.z && next.z >= to.z
            c.flying && depth && abs(to.x - b.x) < HIT && abs(to.y - b.y) < HIT
        }

    /** Bolts move: hers pop craft they reach; theirs cost her energy if they reach her ship. */
    private fun fly(): Battle {
        var craftsNow = crafts
        var points = 0
        var hurt = false
        val flying = bolts.mapNotNull { b ->
            val next = b.copy(x = b.x + b.dx, y = b.y + b.dy, z = b.z + b.dz)
            val hit = if (b.mine) reaches(b, next, craftsNow) else null
            when {
                hit != null -> {
                    val c = craftsNow[hit]
                    val now =
                        if (c.hits <= 1) c.copy(hits = 0, poppedAt = tick)
                        else c.copy(hits = c.hits - 1)
                    if (!now.flying) points += c.kind.points
                    craftsNow = craftsNow.toMutableList().also { it[hit] = now }
                    null
                }
                b.mine -> next.takeIf { it.z <= 1f }
                next.z > 0f -> next
                else -> {
                    if (tick >= guardUntil && abs(next.x - x) < SHIP && abs(next.y - y) < SHIP)
                        hurt = true
                    null
                }
            }
        }
        return copy(
            bolts = flying,
            crafts = craftsNow,
            score = score + points,
            energy = if (hurt) energy - 1 else energy,
            guardUntil = if (hurt) tick + GUARD_TICKS else guardUntil,
            hitsTaken = hitsTaken + if (hurt) 1 else 0,
        )
    }

    companion object {
        const val RATE: Int = 60
        const val DT: Float = 1f / RATE

        /** Hits her ship takes before it is towed home. */
        const val ENERGY: Int = 5
        const val GUARD_TICKS: Long = RATE.toLong()
        const val MOST_AT_ONCE: Int = 3

        /** A carrier's minions flying at once, and how often it sends one out. */
        const val MOST_MINIONS: Int = 3
        const val RELEASE_TICKS: Long = 3L * RATE

        /** How close, across the view, her bolt must pass a craft to hit it; theirs, her ship. */
        const val HIT: Float = 0.16f
        const val SHIP: Float = 0.12f
        const val RELOAD_TICKS: Long = RATE / 4L
        private const val SHIP_START_Y = 0.5f
        const val BANK_EASE: Float = 0.12f
        private const val SHIP_STEP = 1.1f * DT
        private const val SHIP_EDGE = 0.9f
        private const val CANNON = 0.06f
        private const val MY_BOLT_STEP = 1.6f * DT
        private const val ENEMY_BOLT_STEP = 0.55f * DT
        private const val SEES = 1.0f
        private const val BEAT_SHIFT = 23
        private const val SPACING_TICKS = 7L * RATE / 2
        private const val DART_EVERY = 3
        private const val LANES = 7
        private const val LANE = 0.6f
        private const val LANE_Y = 0.6f
        private const val HASH_A = 2_654_435_761L
        private const val HASH_B = 40_503L
        private const val HASH_C = 97_531L
        private const val HASH_RANGE = 1_000_003
    }
}
