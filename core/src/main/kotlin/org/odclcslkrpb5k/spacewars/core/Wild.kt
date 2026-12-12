package org.odclcslkrpb5k.spacewars.core

/**
 * The carrier's minions once it is gone: they go wild, steering their lanes at her ship (and firing
 * fast, see [Battle]).
 */
internal object Wild {
    /** Wild minions steer their lanes at her ship. */
    fun hunt(b: Battle): Battle {
        if (b.crafts.none { it.wild && it.flying }) return b
        return b.copy(
            crafts =
                b.crafts.map { c -> if (c.wild && c.flying) c.towards(b.x, b.y, HUNT_STEP) else c }
        )
    }

    /** Once the carrier is gone, its minions still flying go wild. */
    fun unleash(b: Battle): Battle {
        val down = b.crafts.any { it.kind == CraftKind.CARRIER && !it.flying }
        val tame = b.crafts.any { it.kind == CraftKind.MINION && it.flying && !it.wild }
        if (!down || !tame) return b
        return b.copy(
            crafts = b.crafts.map { if (it.kind == CraftKind.MINION) it.copy(wild = true) else it }
        )
    }

    private const val HUNT_STEP = 0.012f
}
