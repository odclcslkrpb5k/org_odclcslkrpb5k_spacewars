package org.odclcslkrpb5k.spacewars.core

/** What she is doing now. */
sealed interface Mode {
    /** Looking at the star map, choosing where to go. */
    data object Map : Mode

    /** Jumping to a sector. */
    data class Jumping(val warp: Warp) : Mode

    /** Fighting the fleet [fleetId] in open space. */
    data class Fighting(val fleetId: Int, val battle: Battle) : Mode

    /** Flying low over the planet at [cell]. */
    data class Landing(val cell: Cell, val surface: Surface) : Mode

    /** A fight won: the battle held still a moment, with a cheer, for [CHEER_TICKS]. */
    data class Cheering(val since: Long, val battle: Battle) : Mode

    /** Docked: fuel flowing in from [from] to full over [REFUEL_TICKS]. */
    data class Refuelling(val since: Long, val from: Float, val surface: Surface) : Mode

    /**
     * Leaving a planet: the ground slows and stops, and her ship climbs away into the sky, for
     * [BLAST_TICKS]; with [alarm] (she shot the fuel depot) the sky pulses red, fiercer and
     * fiercer.
     */
    data class BlastOff(val since: Long, val surface: Surface, val alarm: Boolean) : Mode {
        /** How long it lasts: longer with the alarm, so the red sky is felt. */
        val ticks: Long
            get() = if (alarm) Session.ALARM_TICKS else Session.BLAST_TICKS
    }

    /**
     * Out of energy or fuel ([cause]): first that moment, for [DOWN_TICKS] (out of fuel, her ship
     * grinding to a halt, engines sputtering out; out of energy, bursting with fire and sparks),
     * then adrift for [WRECK_TICKS] (sparking, smoking), then a tow truck comes and hauls her home,
     * [TOW_TICKS] in all.
     */
    data class Towed(val since: Long, val cause: Down = Down.ENERGY) : Mode

    /** The beacon lit: the journey done; a celebration, then the map to fly on freely. */
    data class Lit(val since: Long) : Mode
}

/** Why her ship is towed home. */
enum class Down {
    /** Her last point of energy gone: hit once too often. */
    ENERGY,

    /** Her tank empty. */
    FUEL,
}

/** What the screen should play a sound or show a moment for. */
enum class Happened {
    JUMPED,
    ARRIVED,
    POPPED,
    HURT,
    PICKED,
    DOCKED,
    ALARM,
    WON,
    TOWED,
    LIT,
    FIRED,
    REFUELLED,
    DEPOT_HIT,
    DEPOT_OUT,
    BLASTED,

    /** A jump began: the engines roar. */
    WARPING,

    /** The carrier sent out a minion. */
    LAUNCHED,

    /** Her bolt hit a craft without popping it. */
    CLANK,

    /** The carrier blew up. */
    BOOM,

    /** The carrier's minions went wild. */
    WILD,

    /** A raider or a craft fired at her. */
    ENEMY_FIRED,

    /** Out of energy: her ship is wrecked (the tow truck comes after, with [TOWED]). */
    WRECKED,

    /** Out of fuel: her engines sputter out (the tow truck comes after, with [TOWED]). */
    STALLED,

    /** Through a gate into the next system. */
    GATE,

    /** Roaming fleets took their step. */
    ROAMED,

    /** New bug swarms appeared while she was away. */
    INFESTED,

    /** Fuel flowing in. */
    GLUG,
}

/** A system as it is now: its fleets left, the planets whose friends she has rescued, an attack. */
data class SystemState(
    val fleets: List<Fleet>,
    val rescued: Set<Cell> = emptySet(),
    /** Raiders at her planet: the size of the fleet that reached it, or 0. */
    val attackers: Int = 0,
)

/**
 * One game, as the screen runs it: the star systems (made from [seed]), the system she is in and
 * where, fuel, the ship's energy, her score, and what she is doing ([mode]). Everything lives here
 * and nowhere else (Crossing's looping-goal bug: a screen's own copy was written back over this).
 *
 * On the map a roaming fleet takes a step towards her planet each time a countdown she can see runs
 * out ([countdown]); one that reaches it attacks it. A tap on a sector she can reach jumps there;
 * what is there decides what follows: a fleet to fight, a planet to land on (defend, rescue or
 * dock), a gate to the next system, the beacon. Running out of energy or fuel tows her home: no
 * game over.
 */
class Session(val seed: Long) {
    val systems: List<StarSystem> = Galaxy.make(seed)
    private val states = systems.map { SystemState(it.fleets) }.toMutableList()

    var system: Int = 0
        private set

    var at: Cell = systems[0].entry
        private set

    var mode: Mode = Mode.Map
        private set

    var fuel: Float = FULL
        private set

    var score: Int = 0
        private set

    /** The score as it stands this moment: with the points of the fight or mission under way. */
    val liveScore: Int
        get() =
            score +
                when (val m = mode) {
                    is Mode.Fighting -> m.battle.score
                    is Mode.Landing -> m.surface.score
                    else -> 0
                }

    /** The fleet or swarm she is fighting, if she is. */
    val opponent: Fleet?
        get() =
            (mode as? Mode.Fighting)?.let { m -> state.fleets.firstOrNull { it.id == m.fleetId } }

    /** What she has learned, and which hint (if any) to show her now. */
    val hints: Hints = Hints()

    /** Ticks until roaming fleets step, counted only on the map. */
    var countdown: Long = ROAM_TICKS
        private set

    var tick: Long = 0
        private set

    private var arrivals = 0L

    /** Her planet's fuel depot is out of order (she shot it) until she next wins a fight. */
    var depotOut: Boolean = false
        private set

    /** The beacon has been lit: the journey is done, and she flies on freely. */
    var lit: Boolean = false
        private set

    val here: StarSystem
        get() = systems[system]

    val state: SystemState
        get() = states[system]

    /**
     * The sectors she can jump to: any she can reach from where she is through sectors free of
     * clouds and fleets, and a fleet's sector itself (to fight it).
     */
    fun reachable(): Set<Cell> {
        val fleets = state.fleets.map { it.at }.toSet()
        val reached = mutableSetOf(at)
        val queue = ArrayDeque(listOf(at))
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            for (n in Galaxy.neighbours(c)) {
                if (!here.inside(n) || n in here.clouds || !reached.add(n)) continue
                if (n !in fleets) queue.addLast(n)
            }
        }
        return reached - at
    }

    /** A tap on the map at [c]: a jump there, if she is on the map and can reach it. */
    fun tap(c: Cell) {
        if (mode == Mode.Map && c in reachable()) mode = Mode.Jumping(Warp(c))
    }

    /** One tick; [heard] is told what happened, for sounds and moments. */
    fun step(input: FlightInput, heard: (Happened) -> Unit = {}) {
        tick++
        val before = mode
        when (val m = mode) {
            Mode.Map -> mapTick(heard)
            is Mode.Jumping -> jumpTick(m, input, heard)
            is Mode.Fighting -> fightTick(m, input, heard)
            is Mode.Landing -> landTick(m, input, heard)
            is Mode.Cheering -> if (tick - m.since >= CHEER_TICKS) mode = Mode.Map
            is Mode.Refuelling -> refuel(m, heard)
            is Mode.BlastOff -> if (tick - m.since >= m.ticks) mode = Mode.Map
            is Mode.Towed ->
                when (tick - m.since) {
                    DOWN_TICKS + WRECK_TICKS -> heard(Happened.TOWED)
                    // Towed home: at her planet, the tank full, on the map.
                    in TOW_TICKS..Long.MAX_VALUE -> {
                        at = here.home
                        fuel = FULL
                        mode = Mode.Map
                    }
                    else -> Unit
                }
            is Mode.Lit -> if (tick - m.since >= LIT_TICKS) mode = Mode.Map
        }
        hints.step(before, mode, input)
    }

    private fun mapTick(heard: (Happened) -> Unit) {
        if (--countdown > 0) return
        countdown = ROAM_TICKS
        val next = Roaming.step(here, state, at)
        val began = next.attackers > 0 && state.attackers == 0
        if (next.fleets != state.fleets) heard(Happened.ROAMED)
        states[system] = next
        if (began) heard(Happened.ALARM)
    }

    private fun jumpTick(m: Mode.Jumping, input: FlightInput, heard: (Happened) -> Unit) {
        if (m.warp.tick == 0L) heard(Happened.WARPING)
        val w = m.warp.step(input)
        if (!w.done) {
            mode = Mode.Jumping(w)
            return
        }
        heard(Happened.JUMPED)
        fuel = (fuel - w.fuel).coerceAtLeast(0f)
        at = w.to
        if (fuel <= 0f) return tow(heard, Down.FUEL)
        arrive(heard)
    }

    /** What is where she arrived decides what follows. */
    private fun arrive(heard: (Happened) -> Unit) {
        val fleet = state.fleets.firstOrNull { it.at == at }
        val place = here.places[at]
        // Each arrival its own layout; counted, not timed, so the same taps play the same way.
        arrivals++
        val seed = seed + system * SYSTEM_MIX + arrivals * ARRIVAL_MIX
        mode =
            when {
                fleet != null ->
                    Mode.Fighting(
                        fleet.id,
                        Battle(fleet.size, seed, swarm = fleet.swarm, level = system),
                    )
                place == Place.HOME && state.attackers > 0 ->
                    Mode.Landing(at, Surface.make(Mission.DEFEND, state.attackers, 0, seed, system))
                place == Place.HOME && depotOut -> Mode.Map.also { heard(Happened.DEPOT_OUT) }
                place == Place.HOME -> Mode.Landing(at, Surface.make(Mission.DOCK, 0, 0, seed))
                place == Place.RESCUE && at !in state.rescued ->
                    Mode.Landing(
                        at,
                        Surface.make(
                            Mission.RESCUE,
                            RESCUE_RAIDERS + system,
                            FRIENDS + system / 2,
                            seed,
                            system,
                        ),
                    )
                place == Place.GATE && system < systems.size - 1 -> {
                    heard(Happened.GATE)
                    system++
                    at = here.entry
                    countdown = ROAM_TICKS
                    Mode.Map
                }
                place == Place.BEACON -> {
                    lit = true
                    heard(Happened.LIT)
                    Mode.Lit(tick)
                }
                else -> Mode.Map
            }
        if (mode == Mode.Map) heard(Happened.ARRIVED)
    }

    private fun fightTick(m: Mode.Fighting, input: FlightInput, heard: (Happened) -> Unit) {
        val before = m.battle
        val b = before.step(input)
        Heard.fight(before, b, heard)
        // A swarm is a long fight: it burns no fuel, so an empty tank never cuts it short.
        if (!b.swarm) fuel = (fuel - FLIGHT_FUEL).coerceAtLeast(0f)
        when {
            b.won -> {
                score += b.score
                states[system] = state.copy(fleets = state.fleets.filter { it.id != m.fleetId })
                depotOut = false
                heard(Happened.WON)
                mode = Mode.Cheering(tick, b)
            }
            b.lost || fuel <= 0f -> {
                score += b.score
                tow(heard, if (b.lost) Down.ENERGY else Down.FUEL)
            }
            else -> mode = Mode.Fighting(m.fleetId, b)
        }
    }

    private fun landTick(m: Mode.Landing, input: FlightInput, heard: (Happened) -> Unit) {
        val before = m.surface
        val s = before.step(input)
        if (s.popped > before.popped) heard(Happened.POPPED)
        if (s.picked > before.picked) heard(Happened.PICKED)
        if (s.energy < before.energy) heard(Happened.HURT)
        if (s.fired > before.fired) heard(Happened.FIRED)
        if (s.enemyFired > before.enemyFired) heard(Happened.ENEMY_FIRED)
        if (s.mission != Mission.DOCK) fuel = (fuel - FLIGHT_FUEL).coerceAtLeast(0f)
        when {
            s.depotHit -> {
                score += s.score
                depotOut = true
                heard(Happened.DEPOT_HIT)
                mode = Mode.BlastOff(tick, s, alarm = true)
            }
            s.done -> {
                score += s.score
                landed(m.cell, s.mission, heard)
                mode =
                    if (s.mission == Mission.DOCK) Mode.Refuelling(tick, fuel, s)
                    else Mode.BlastOff(tick, s, alarm = false).also { heard(Happened.BLASTED) }
            }
            s.lost || fuel <= 0f -> {
                score += s.score
                tow(heard, if (s.lost) Down.ENERGY else Down.FUEL)
            }
            else -> mode = Mode.Landing(m.cell, s)
        }
    }

    private fun landed(cell: Cell, mission: Mission, heard: (Happened) -> Unit) {
        when (mission) {
            Mission.DEFEND -> {
                states[system] = state.copy(attackers = 0)
                heard(Happened.WON)
            }
            Mission.RESCUE -> {
                states[system] = state.copy(rescued = state.rescued + cell)
                heard(Happened.WON)
            }
            Mission.DOCK -> heard(Happened.DOCKED)
        }
    }

    /** Out of energy or fuel ([Down]): wrecked or stalled, then towed home. */
    private val tow: ((Happened) -> Unit, Down) -> Unit = { heard, cause ->
        heard(if (cause == Down.FUEL) Happened.STALLED else Happened.WRECKED)
        mode = Mode.Towed(tick, cause)
    }

    /**
     * She was away [minutes] (the game paused): after a few minutes, a bug swarm or two more in
     * this system, so there is always something to do when she comes back.
     */
    fun infest(minutes: Long, heard: (Happened) -> Unit = {}) {
        val next = Infestation.spread(here, state, at, minutes, seed + tick)
        if (next == state) return
        states[system] = next
        heard(Happened.INFESTED)
    }

    /** Fuel flows in, evenly, until full; then she blasts off. */
    private fun refuel(m: Mode.Refuelling, heard: (Happened) -> Unit) {
        if ((tick - m.since) % GLUG_TICKS == 0L) heard(Happened.GLUG)
        val k = ((tick - m.since).toFloat() / REFUEL_TICKS).coerceAtMost(1f)
        fuel = m.from + (FULL - m.from) * k
        if (k < 1f) return
        heard(Happened.REFUELLED)
        heard(Happened.BLASTED)
        mode = Mode.BlastOff(tick, m.surface, alarm = false)
    }

    companion object {
        const val FULL: Float = 100f

        /** Fuel a tick of flight takes: a full tank lasts several minutes of flying. */
        const val FLIGHT_FUEL: Float = FULL / (4 * 60 * Battle.RATE)
        const val ROAM_TICKS: Long = 40L * Battle.RATE
        const val TOW_TICKS: Long = 11L * Battle.RATE
        const val DOWN_TICKS: Long = 3L * Battle.RATE
        const val WRECK_TICKS: Long = 5L * Battle.RATE / 2
        private const val GLUG_TICKS = Battle.RATE / 2L
        private const val ARRIVAL_MIX = 7919L
        const val CHEER_TICKS: Long = 2L * Battle.RATE
        const val REFUEL_TICKS: Long = 7L * Battle.RATE / 2
        const val BLAST_TICKS: Long = 2L * Battle.RATE
        const val ALARM_TICKS: Long = 3L * Battle.RATE
        const val LIT_TICKS: Long = 6L * Battle.RATE
        private const val SYSTEM_MIX = 1_000_003L
        private const val RESCUE_RAIDERS = 2
        private const val FRIENDS = 3
    }
}
