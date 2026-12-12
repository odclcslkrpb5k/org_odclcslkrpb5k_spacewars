package org.odclcslkrpb5k.spacewars.core

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The robots' craft and the bugs as models of cubes, every one facing her (its nose towards the
 * camera): saucers turned on a lathe from a side profile (drones, the carrier's minions), darts and
 * the carrier from top-down pictures, and the mantis bug built limb by limb with two pairs of wings
 * that flap.
 */
object EnemyModels {
    /**
     * A saucer's side profile, top to bottom: each layer's radius in cubes and its color (the
     * widest layer also carries lights).
     */
    private class Layer(val radius: Float, val color: Char)

    private val DRONE_PROFILE =
        listOf(
            Layer(1.5f, 'C'),
            Layer(3f, 'S'),
            Layer(5.5f, 'S'),
            Layer(4f, 's'),
            Layer(1.5f, 'R'),
        )

    private val MINION_PROFILE =
        listOf(Layer(1f, 'Y'), Layer(2.5f, 'V'), Layer(3.5f, 'V'), Layer(2f, 'v'))

    private val DART_TOP =
        listOf(
            ".....RR.....",
            "....RYYR....",
            "....RYYR....",
            "...RRRRRR...",
            "..RRRRRRRR..",
            ".RRRKRRKRRR.",
            "RRR.KRRK.RRR",
            "RR..RRRR..RR",
            "R...OOOO...R",
        )

    private val CARRIER_TOP =
        listOf(
            "......VVVVVVVV......",
            "....VVKKKKKKKKVV....",
            "...VVVKSSSSSSKVVV...",
            "..VVVVKKKKKKKKVVVV..",
            ".VVYVVVVVVVVVVVVYVV.",
            "VVvVVVVVVVVVVVVVVvVV",
            "VVvVVVVVVVVVVVVVVvVV",
            "VVvVVVVVVVVVVVVVVvVV",
            ".VVvvVVVVVVVVVVvvVV.",
            "..VVvvVVVVVVVVvvVV..",
            "...VVVVVVVVVVVVVV...",
            "....OO..OOOO..OO....",
        )

    private val UNDER = mapOf('R' to 'd', 'Y' to 'd', 'V' to 'v', 'S' to 's', 'K' to 'K')

    /** A diving bug's colors: orange and dark red, eyes still yellow. */
    private val DIVER = mapOf('G' to 'O', 'g' to 'd')

    /** A wild minion, every other flash: red. */
    private val WILD_RED = mapOf('V' to 'R', 'v' to 'd')

    /**
     * The mantis bug's body: abdomen behind (+z, away from her) and thorax, two cubes wide and the
     * thorax two high; a triangular head ahead with yellow eyes at its corners; raptor forelegs
     * down from the thorax, then folded forward and up.
     */
    private val BUG_BODY: List<Voxel> = buildList {
        for (z in 0..6) for (x in listOf(-0.5f, 0.5f)) {
            add(Voxel(x, 0f, z.toFloat(), if (z % 2 == 0) 'G' else 'g'))
            if (z <= 2) add(Voxel(x, 1f, z.toFloat(), 'G'))
        }
        add(Voxel(-1f, 1f, -1f, 'Y'))
        add(Voxel(1f, 1f, -1f, 'Y'))
        add(Voxel(0f, 1f, -1f, 'G'))
        add(Voxel(0f, 1f, -2f, 'g'))
        for (side in listOf(-1f, 1f)) {
            add(Voxel(side, 0f, -1f, 'g'))
            add(Voxel(side, -1f, -2f, 'g'))
            add(Voxel(side, -1f, -3f, 'G'))
            add(Voxel(side, 0f, -3f, 'G'))
        }
    }

    val DRONE: List<Voxel> = lathe(DRONE_PROFILE, 'Y')
    val MINION: List<Voxel> = lathe(MINION_PROFILE, 'Y')
    val DART: List<Voxel> = Voxels.fromTop(DART_TOP, UNDER, 2, towards = true)
    val CARRIER: List<Voxel> = Voxels.fromTop(CARRIER_TOP, UNDER, 2, towards = true)

    /** The model of a craft of [kind]; a bug's wings at [tick]. */
    fun of(kind: CraftKind, tick: Long): List<Voxel> =
        when (kind) {
            CraftKind.DRONE -> DRONE
            CraftKind.DART -> DART
            CraftKind.CARRIER -> CARRIER
            CraftKind.MINION -> MINION
            CraftKind.BUG -> bug(tick)
        }

    /** Craft [c]'s model at [tick]: a diving bug orange, a wild minion flashing red. */
    fun of(c: Craft, tick: Long): List<Voxel> {
        val model = of(c.kind, tick)
        return when {
            c.dives -> model.map { it.copy(color = DIVER[it.color] ?: it.color) }
            c.wild && (tick / WILD_FLASH_TICKS) % 2 == 0L ->
                model.map { it.copy(color = WILD_RED[it.color] ?: it.color) }
            else -> model
        }
    }

    /**
     * The mantis bug, nose towards her: a long abdomen behind, a thorax, a triangular head with
     * yellow eyes, raptor forelegs folded forward, and two pairs of pale wings beating out of step
     * (the [tick] sets where in the beat they are).
     */
    fun bug(tick: Long): List<Voxel> {
        val beat = (tick % WING_BEAT_TICKS).toFloat() / WING_BEAT_TICKS * 2 * PI.toFloat()
        return BUG_BODY + wing(beat, FRONT_WING) + wing(beat + PI.toFloat() / 2, REAR_WING)
    }

    /** A pair of wings at [z] along the body, raised by the beat [phase] (both sides alike). */
    private fun wing(phase: Float, z: Float): List<Voxel> {
        val lift = sin(phase) * WING_SWING
        return listOf(-1f, 1f).flatMap { side ->
            (1..WING_LENGTH).flatMap { r ->
                val x = side * (1f + r * cos(lift))
                val y = 1f + r * sin(lift)
                listOf(Voxel(x, y, z, 'W'), Voxel(x, y, z + 1, if (r == WING_LENGTH) 'W' else 'C'))
            }
        }
    }

    /**
     * A saucer turned on a lathe from [profile] (top layer first): the cubes within each layer's
     * radius that show (on its rim, or not covered by the layers above and below), the widest
     * layer's rim lit with [light] every eighth of a turn.
     */
    private fun lathe(profile: List<Layer>, light: Char): List<Voxel> {
        val widest = profile.maxOf { it.radius }
        val reach = widest.roundToInt()
        val out = mutableListOf<Voxel>()
        profile.forEachIndexed { k, layer ->
            val above = profile.getOrNull(k - 1)?.radius ?: 0f
            val below = profile.getOrNull(k + 1)?.radius ?: 0f
            for (x in -reach..reach) for (z in -reach..reach) {
                val d = sqrt((x * x + z * z).toFloat())
                val shows = d <= layer.radius && (d > layer.radius - 1 || d >= above || d >= below)
                if (!shows) continue
                val lit = layer.radius == widest && d > layer.radius - 1 && lamp(x, z)
                val y = (profile.size - 1) / 2f - k
                out += Voxel(x.toFloat(), y, z.toFloat(), if (lit) light else layer.color)
            }
        }
        return out
    }

    /** Whether the rim cube at ([x], [z]) sits on one of the eight lamps around a saucer. */
    private fun lamp(x: Int, z: Int): Boolean {
        val a = atan2(z.toFloat(), x.toFloat()) / (2 * PI.toFloat()) * LAMPS
        return kotlin.math.abs(a - a.roundToInt()) < LAMP_WIDTH
    }

    private const val FRONT_WING = 0f
    private const val REAR_WING = 2f
    private const val WING_LENGTH = 4
    private const val WING_SWING = 0.9f
    private const val WING_BEAT_TICKS = 8L
    private const val LAMPS = 8
    private const val WILD_FLASH_TICKS = 6L
    private const val LAMP_WIDTH = 0.12f
}
