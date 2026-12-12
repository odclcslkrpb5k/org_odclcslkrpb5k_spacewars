package org.odclcslkrpb5k.spacewars.core

/** What a tick of a fight did, told as [Happened]s (for sounds and moments). */
internal object Heard {
    fun fight(before: Battle, after: Battle, heard: (Happened) -> Unit) {
        if (after.popped > before.popped) heard(Happened.POPPED)
        if (after.hitsTaken > before.hitsTaken) heard(Happened.HURT)
        if (after.fired > before.fired) heard(Happened.FIRED)
        if (after.enemyFired > before.enemyFired) heard(Happened.ENEMY_FIRED)
        if (minions(after) > minions(before)) heard(Happened.LAUNCHED)
        if (clanks(after) > clanks(before)) heard(Happened.CLANK)
        if (carrierDown(after) && !carrierDown(before)) heard(Happened.BOOM)
        if (after.crafts.any { it.wild } && before.crafts.none { it.wild }) heard(Happened.WILD)
    }

    private fun minions(b: Battle) = b.crafts.count { it.kind == CraftKind.MINION }

    private fun clanks(b: Battle) = b.crafts.sumOf { it.hitTicks.size }

    private fun carrierDown(b: Battle) = b.crafts.any { it.kind == CraftKind.CARRIER && !it.flying }
}
