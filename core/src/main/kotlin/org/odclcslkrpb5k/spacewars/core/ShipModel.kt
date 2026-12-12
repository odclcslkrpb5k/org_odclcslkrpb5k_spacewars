package org.odclcslkrpb5k.spacewars.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * A cube of her ship: [x] across (right +), [y] up, [z] forward (the nose +), and its color key.
 */
data class Voxel(val x: Float, val y: Float, val z: Float, val color: Char)

/** A cube on the screen: across and up from the ship's middle (in cubes), how near, its color. */
data class Placed(val x: Float, val y: Float, val near: Float, val color: Char)

/**
 * Which way the camera sees her ship: rolled by [roll] (radians, + dips the right wing), turned by
 * [yaw] (+ swings the nose right), and seen from [pitch] above (+) or below (-).
 */
data class View(val roll: Float = 0f, val yaw: Float = 0f, val pitch: Float = 0f)

/**
 * Her ship as a little model of cubes, so it can be drawn from any side: built from the top-down
 * picture [Sprites.SHIP] (its rows from the nose back, two cubes thick: the picture's colors on
 * top, a darker belly below, the cockpit raised). Seen from where it is on the screen, as if the
 * camera sat at the point everything flies towards: below that point she is seen from above, above
 * it from below (her belly), to one side a little from that side.
 */
object ShipModel {
    // Before the cubes: an object's properties are set up in order.
    /** The belly under each top color: blue hull deep blue, white trim grey. */
    private val BELLY_OF = mapOf('B' to 'b', 'W' to 's', 'C' to 'b')

    /** Her ship's cubes (flames apart). */
    val VOXELS: List<Voxel> = build()

    /** Her engines: the picture's last row of orange cubes, where the flames come out. */
    val ENGINES: List<Voxel> =
        Sprites.SHIP.rows
            .last()
            .withIndex()
            .filter { it.value == 'O' }
            .map { (c, _) ->
                Voxel(across(c), 0f, along(Sprites.SHIP.rows.size - 1), 'O')
            }

    /** Flames behind each engine [lengths] cubes long (a yellow core, orange beyond). */
    fun flames(lengths: List<Int>): List<Voxel> =
        ENGINES.zip(lengths).flatMap { (e, n) ->
            (1..n).map { k -> Voxel(e.x, e.y, e.z - k, if (k <= (n + 1) / 2) 'Y' else 'O') }
        }

    /** How the camera sees her ship at ([dx], [dy]) from the point everything flies towards. */
    fun viewFrom(dx: Float, dy: Float, roll: Float): View =
        View(roll = roll, yaw = -atan2(dx, YAW_FOCAL), pitch = atan2(dy + ABOVE, FOCAL))

    /** [voxels] turned to [view] and laid on the screen, farthest first (so nearer ones cover). */
    fun place(voxels: List<Voxel>, view: View): List<Placed> {
        val cr = cos(view.roll)
        val sr = sin(view.roll)
        val cy = cos(view.yaw)
        val sy = sin(view.yaw)
        val cp = cos(view.pitch)
        val sp = sin(view.pitch)
        return voxels
            .map { v ->
                val x1 = v.x * cr + v.y * sr
                val y1 = v.y * cr - v.x * sr
                val x2 = x1 * cy + v.z * sy
                val z2 = v.z * cy - x1 * sy
                Placed(x2, y1 * cp + z2 * sp, y1 * sp - z2 * cp, v.color)
            }
            .sortedBy { it.near }
    }

    private fun build(): List<Voxel> {
        val rows = Sprites.SHIP.rows
        return rows.indices.flatMap { r ->
            rows[r]
                .withIndex()
                .filter { it.value != '.' }
                .flatMap { (c, color) ->
                    val top = Voxel(across(c), TOP, along(r), color)
                    val belly = Voxel(across(c), BELLY, along(r), BELLY_OF[color] ?: color)
                    if (color == 'C') listOf(top, belly, top.copy(y = CANOPY))
                    else listOf(top, belly)
                }
        }
    }

    private fun across(c: Int) = c - (Sprites.SHIP.width - 1) / 2f

    private fun along(r: Int) = (Sprites.SHIP.height - 1) / 2f - r

    private const val TOP = 0.5f
    private const val BELLY = -0.5f
    private const val CANOPY = 1.5f

    /**
     * How far the camera sits behind the screen, in half-screens: smaller turns her ship more as it
     * moves up or down (at the bottom edge seen about 57 degrees from above, at the top about 40
     * from below). Steeper looked like a ship flying down the screen.
     */
    private const val FOCAL = 0.7f

    /** The same across: kept long, as a big sideways turn looked like a tumble. */
    private const val YAW_FOCAL = 2f

    /** The camera a little above her line, so the middle of the screen still shows some top. */
    private const val ABOVE = 0.25f
}
