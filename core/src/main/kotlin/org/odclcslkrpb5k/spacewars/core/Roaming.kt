package org.odclcslkrpb5k.spacewars.core

/**
 * How roaming fleets move: each time the map's countdown runs out, each roaming fleet steps one
 * sector along the shortest way to her planet (around clouds, the gate, the beacon and other
 * fleets, over stranded planets, never onto her own sector). One that reaches it attacks it: it
 * leaves the map and waits there as raiders, and the others wait until the attack is over.
 */
object Roaming {
    /** The system's state after one step, with her at [at]. */
    fun step(system: StarSystem, state: SystemState, at: Cell): SystemState {
        if (state.attackers > 0) return state
        var attackers = 0
        val fleets =
            state.fleets.mapNotNull { f ->
                if (!f.roams || attackers > 0) return@mapNotNull f
                val others = state.fleets.filter { it != f }.map { it.at }.toSet()
                when (val next = towards(system, f.at, others + at)) {
                    null -> f
                    system.home -> null.also { attackers = f.size }
                    else -> f.copy(at = next)
                }
            }
        return state.copy(fleets = fleets, attackers = attackers)
    }

    /**
     * The first step from [from] towards her planet, avoiding [blocked]; null when there is none.
     */
    private fun towards(system: StarSystem, from: Cell, blocked: Set<Cell>): Cell? {
        val home = system.home
        val back = mutableMapOf<Cell, Cell>()
        val queue = ArrayDeque(listOf(from))
        val seen = mutableSetOf(from)
        while (queue.isNotEmpty() && home !in back) {
            val c = queue.removeFirst()
            for (n in Galaxy.neighbours(c)) {
                val open = system.inside(n) && n !in system.clouds && n !in blocked
                if (open && Galaxy.crossable(system, n) && seen.add(n)) {
                    back[n] = c
                    queue.addLast(n)
                }
            }
        }
        if (home !in back) return null
        var step = home
        while (back[step] != from) step = back.getValue(step)
        return step
    }
}
