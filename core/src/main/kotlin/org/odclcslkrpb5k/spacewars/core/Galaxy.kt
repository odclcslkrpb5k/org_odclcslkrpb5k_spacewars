package org.odclcslkrpb5k.spacewars.core

import kotlin.random.Random

/** A sector on a star system's map: column [x], row [y]. */
data class Cell(val x: Int, val y: Int)

/** What stays put in a sector. */
enum class Place {
    /** Her planet: dock there for fuel and repairs; defend it when it is attacked. */
    HOME,

    /** A planet with friends stranded on it, to fly low over and rescue. */
    RESCUE,

    /** The way on to the next system. */
    GATE,

    /** The last system's beacon: reach it to light it, and the journey is done. */
    BEACON,
}

/** A fleet of robot craft: where it waits, whether it roams towards her planet, how many craft. */
data class Fleet(
    val id: Int,
    val at: Cell,
    val roams: Boolean,
    val size: Int,
    /** A bug swarm (never roams): [size] is how many bugs she must pop to clear it. */
    val swarm: Boolean = false,
)

/**
 * One star system: a [Galaxy.COLS] by [Galaxy.ROWS] map of sectors. Clouds block the way; places
 * stay put; fleets wait (or roam). She comes in at [entry], on the left edge; the gate (or, in the
 * last system, the beacon) is on the right edge.
 */
data class StarSystem(
    val number: Int,
    val clouds: Set<Cell>,
    val places: Map<Cell, Place>,
    val fleets: List<Fleet>,
    val entry: Cell,
) {
    val home: Cell
        get() = places.entries.first { it.value == Place.HOME }.key

    /** The sector she leaves the system by: its gate, or the beacon. */
    val exit: Cell
        get() = places.entries.first { it.value == Place.GATE || it.value == Place.BEACON }.key

    fun inside(c: Cell): Boolean = c.x in 0 until Galaxy.COLS && c.y in 0 until Galaxy.ROWS
}

/**
 * The journey: [SYSTEMS] star systems in a chain, each harder than the last (more fleets, bigger
 * ones, roaming ones from the second). Made from a seed alone, so a game's systems are the same
 * every time they are made. In every system, every sector that is not a cloud can be reached from
 * every other (fleets in the way can be fought), so she is never shut in.
 */
object Galaxy {
    const val COLS: Int = 6
    const val ROWS: Int = 4
    const val SYSTEMS: Int = 6

    /** Craft in the first system's fleets; each system's fleets have two more. */
    const val SMALLEST_FLEET: Int = 6
    const val LARGEST_FLEET: Int = SMALLEST_FLEET + (SYSTEMS - 1) * 2

    private const val SWARM_STEP = 4

    /**
     * Bugs she must pop to clear the first system's swarm; each system's needs four more. (25 and
     * 8: the first felt right to an adult, the second already too long; a fifth less for children,
     * and a gentler climb.)
     */
    const val SMALLEST_SWARM: Int = 20
    const val LARGEST_SWARM: Int = SMALLEST_SWARM + (SYSTEMS - 1) * SWARM_STEP

    private const val ATTEMPTS = 1_000
    private const val MIX = 3_000_017L

    /** Bugs to pop to clear a swarm in system [n]. */
    fun swarmSize(n: Int): Int = SMALLEST_SWARM + n * SWARM_STEP

    fun make(seed: Long): List<StarSystem> = (0 until SYSTEMS).map { system(seed, it) }

    /** System [n] (from 0): the first layout made for it that keeps every rule. */
    fun system(seed: Long, n: Int): StarSystem {
        for (attempt in 0 until ATTEMPTS) {
            val s = lay(Random(seed * MIX + n * SYSTEM_MIX + attempt), n)
            if (open(s)) return s
        }
        error("no layout for system $n of seed $seed")
    }

    private val all: List<Cell> =
        (0 until ROWS).flatMap { y -> (0 until COLS).map { x -> Cell(x, y) } }

    private fun lay(random: Random, n: Int): StarSystem {
        val entry = Cell(0, random.nextInt(1, ROWS - 1))
        val exit = Cell(COLS - 1, random.nextInt(0, ROWS))
        val home = Cell(random.nextInt(1, HOME_LAST_COL + 1), random.nextInt(0, ROWS))
        val taken = mutableSetOf(entry, exit, home)
        fun free(cols: IntRange = 1 until COLS - 1): Cell? =
            all.filter { it.x in cols && it !in taken }
                .shuffled(random)
                .firstOrNull()
                ?.also { taken += it }
        val places =
            mutableMapOf(
                home to Place.HOME,
                exit to if (n == SYSTEMS - 1) Place.BEACON else Place.GATE,
            )
        repeat(1 + n / RESCUES_EVERY) { free()?.let { c -> places[c] = Place.RESCUE } }
        val clouds = mutableSetOf<Cell>()
        repeat(CLOUDS_FIRST + n / 2) { free()?.let { c -> clouds += c } }
        val fleets = mutableListOf<Fleet>()
        val count = STILL_FIRST + n / 2 + (if (n >= 1) 1 else 0)
        repeat(count) { i ->
            free(FLEET_COLS)?.let {
                val roams = n >= 1 && i == 0 || n >= ROAM_TWO_FROM && i == 1
                fleets += Fleet(i, it, roams, SMALLEST_FLEET + n * FLEET_STEP)
            }
        }
        // One bug swarm in every system, a bigger infestation each time.
        free(FLEET_COLS)?.let {
            fleets += Fleet(count, it, false, swarmSize(n), swarm = true)
        }
        return StarSystem(n, clouds, places, fleets, entry)
    }

    /**
     * The rules: every sector that is not a cloud is reachable from the entry through sectors that
     * are not clouds (fleets can be fought, planets flown past), and no fleet sits next to the
     * entry (she never warps in beside one) nor on her planet's doorstep.
     */
    internal fun open(s: StarSystem): Boolean {
        val reached = mutableSetOf(s.entry)
        val queue = ArrayDeque(listOf(s.entry))
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            for (n in neighbours(c)) {
                if (s.inside(n) && n !in s.clouds && reached.add(n)) queue.addLast(n)
            }
        }
        val allReached = all.filter { it !in s.clouds }.all { it in reached }
        val clearEntry = s.fleets.none { f -> f.at == s.entry || f.at in neighbours(s.entry) }
        val roamersCanReach = s.fleets.filter { it.roams }.all { route(s, it) }
        return allReached && clearEntry && roamersCanReach
    }

    /**
     * Whether [fleet] has a way to her planet around clouds, the gate, the beacon, the other fleets
     * and the way in: a roaming fleet that could never arrive would never matter.
     */
    private fun route(s: StarSystem, fleet: Fleet): Boolean {
        val blocked = s.clouds + s.fleets.filter { it != fleet }.map { it.at } + s.entry
        val reached = mutableSetOf(fleet.at)
        val queue = ArrayDeque(listOf(fleet.at))
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            if (c == s.home) return true
            for (n in neighbours(c)) {
                val open = s.inside(n) && n !in blocked && crossable(s, n)
                if (open && reached.add(n)) queue.addLast(n)
            }
        }
        return false
    }

    /** Whether a roaming fleet may cross [c]: not the gate, not the beacon. */
    fun crossable(s: StarSystem, c: Cell): Boolean =
        s.places[c] != Place.GATE && s.places[c] != Place.BEACON

    fun neighbours(c: Cell): List<Cell> =
        listOf(Cell(c.x + 1, c.y), Cell(c.x - 1, c.y), Cell(c.x, c.y + 1), Cell(c.x, c.y - 1))

    private const val SYSTEM_MIX = 7_919L
    private const val HOME_LAST_COL = 2
    private const val RESCUES_EVERY = 2
    private const val CLOUDS_FIRST = 3
    private const val STILL_FIRST = 2
    private const val ROAM_TWO_FROM = 3
    private const val FLEET_STEP = 2
    private val FLEET_COLS = 2 until COLS
}
