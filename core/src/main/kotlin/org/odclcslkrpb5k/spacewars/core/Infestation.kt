package org.odclcslkrpb5k.spacewars.core

/**
 * Bugs spread while she is away: after [AFTER_MINUTES] or more, one new swarm, and one more for
 * each further [EVERY_MINUTES], at most [MOST_AT_ONCE] at a time and [MOST_SWARMS] in a system. New
 * swarms go on open sectors (no cloud, planet, gate, fleet, nor her own) and are this system's
 * size.
 */
internal object Infestation {
    fun spread(
        system: StarSystem,
        state: SystemState,
        at: Cell,
        minutes: Long,
        seed: Long,
    ): SystemState {
        if (minutes < AFTER_MINUTES) return state
        val wanted =
            (1 + (minutes - AFTER_MINUTES) / EVERY_MINUTES).toInt().coerceAtMost(MOST_AT_ONCE)
        val room = MOST_SWARMS - state.fleets.count { it.swarm }
        val taken = state.fleets.map { it.at }.toSet() + at + system.entry
        val open =
            (0 until Galaxy.ROWS)
                .flatMap { y -> (0 until Galaxy.COLS).map { x -> Cell(x, y) } }
                .filter {
                    it !in system.clouds && it !in system.places && it !in taken
                }
        var fleets = state.fleets
        var id = (fleets.maxOfOrNull { it.id } ?: -1) + 1
        val choices = open.toMutableList()
        repeat(minOf(wanted, room, choices.size)) { n ->
            val pick = choices.removeAt(Math.floorMod((seed + n * PICK_STEP).toInt(), choices.size))
            fleets =
                fleets + Fleet(id++, pick, false, Galaxy.swarmSize(system.number), swarm = true)
        }
        return state.copy(fleets = fleets)
    }

    /** Away at least this long (minutes) before bugs spread; one more swarm each further span. */
    const val AFTER_MINUTES: Long = 3
    const val EVERY_MINUTES: Long = 10
    const val MOST_AT_ONCE: Int = 2
    const val MOST_SWARMS: Int = 4
    private const val PICK_STEP = 7919L
}
