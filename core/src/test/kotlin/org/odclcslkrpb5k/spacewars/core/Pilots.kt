package org.odclcslkrpb5k.spacewars.core

import kotlin.math.abs

/** Steering towards [target] from [now], full at [FULL_AT] away: how a careful pilot steers. */
private fun towards(now: Float, target: Float): Float = ((target - now) / FULL_AT).coerceIn(-1f, 1f)

private const val FULL_AT = 0.15f
private const val LINED_UP = 0.1f
private const val DANGER_Z = 0.3f
private const val DANGER = 0.2f
private const val BUG_NEAR = 0.35f
private const val BUG_WIDE = 0.22f

/**
 * A careful pilot in space: it lines up with the nearest craft and fires when lined up, and gets
 * out of the way of a bolt that would reach the ship. It sees only what the screen shows: no
 * peeking at the future.
 */
fun spacePilot(b: Battle): FlightInput {
    val evade = dodgeBolt(b) ?: dodgeBug(b)
    if (evade != null) return evade
    val target =
        b.crafts.filter { it.flying }.minByOrNull { it.at(b.tick).z } ?: return FlightInput()
    val p = target.at(b.tick)
    val sx = towards(b.x, p.x)
    // Steer up is positive and y grows downwards.
    val sy = -towards(b.y, p.y)
    val lined = abs(p.x - b.x) < LINED_UP && abs(p.y - b.y) < LINED_UP
    return FlightInput(sx, sy, fireLeft = lined && p.x < b.x, fireRight = lined && p.x >= b.x)
}

/** A careful pilot over a planet: it lines up with the nearest raider, friend or dock ahead. */
fun groundPilot(s: Surface): FlightInput {
    val threat =
        s.bolts.firstOrNull {
            !it.mine && it.z < DANGER_Z && abs(it.x + it.dx * (it.z / -it.dz) - s.x) < DANGER
        }
    if (threat != null) {
        val away = if (threat.x > s.x) -1f else 1f
        return FlightInput(steerX = if (abs(s.x + away * 0.3f) > 0.85f) -away else away)
    }
    val wanted =
        s.things
            .filter { it.here && it.at(s.tick).z <= 1f }
            .filter { t ->
                when (s.mission) {
                    Mission.DEFEND -> t.kind == GroundKind.RAIDER
                    Mission.RESCUE -> t.kind == GroundKind.FRIEND || t.kind == GroundKind.RAIDER
                    Mission.DOCK -> t.kind == GroundKind.DOCK
                }
            }
    val target = wanted.minByOrNull { it.at(s.tick).z } ?: return FlightInput()
    val p = target.at(s.tick)
    val lined = abs(p.x - s.x) < LINED_UP
    val shoot = target.kind == GroundKind.RAIDER && lined
    return FlightInput(
        towards(s.x, p.x),
        fireLeft = shoot && p.x < s.x,
        fireRight = shoot && p.x >= s.x,
    )
}

/** Out of the way of a bug about to reach her depth close by (bugs fly straight, zigzagging). */
private fun dodgeBug(b: Battle): FlightInput? {
    val bug =
        b.crafts.firstOrNull { c ->
            val p = c.at(b.tick)
            c.kind == CraftKind.BUG &&
                c.flying &&
                p.z in 0f..BUG_NEAR &&
                abs(p.x - b.x) < BUG_WIDE &&
                abs(p.y - b.y) < BUG_WIDE
        } ?: return null
    val p = bug.at(b.tick)
    val away = if (p.x > b.x) -1f else 1f
    val sx = if (abs(b.x + away * 0.3f) > 0.85f) -away else away
    return FlightInput(steerX = sx, steerY = if (p.y > b.y) 1f else -1f)
}

/** Out of the way of an enemy bolt that would reach her ship, if one is coming. */
private fun dodgeBolt(b: Battle): FlightInput? {
    val threat =
        b.bolts
            .filter { !it.mine && it.z < DANGER_Z }
            .firstOrNull { bolt ->
                val ticks = bolt.z / -bolt.dz
                abs(bolt.x + bolt.dx * ticks - b.x) < DANGER &&
                    abs(bolt.y + bolt.dy * ticks - b.y) < DANGER
            } ?: return null
    val ticks = threat.z / -threat.dz
    val landX = threat.x + threat.dx * ticks
    val away = if (landX > b.x) -1f else 1f
    return FlightInput(steerX = if (abs(b.x + away * 0.3f) > 0.85f) -away else away)
}
