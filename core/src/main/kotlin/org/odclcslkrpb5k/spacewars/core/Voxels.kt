package org.odclcslkrpb5k.spacewars.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** A cube of a model: [x] across (right +), [y] up, [z] forward (the nose +), and its color key. */
data class Voxel(val x: Float, val y: Float, val z: Float, val color: Char)

/** A cube on the screen: across and up from the model's middle (in cubes), how near, its color. */
data class Placed(val x: Float, val y: Float, val near: Float, val color: Char)

/**
 * Which way the camera sees a model: rolled by [roll] (radians, + dips the right side), turned by
 * [yaw] (+ swings the nose right), and seen from [pitch] above (+) or below (-).
 */
data class View(val roll: Float = 0f, val yaw: Float = 0f, val pitch: Float = 0f)

/**
 * Models made of cubes, and how they look from the camera: it sits at the point everything flies
 * towards, so a model below that point is seen from above, above it from below, and off to a side a
 * little from that side.
 */
object Voxels {
    /**
     * How the camera sees a model at ([dx], [dy]) (half-screens) from that point, rolled [roll].
     */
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

    /**
     * A model from a top-down picture [rows] (the first row the nose), [layers] cubes thick: the
     * picture's colors on top, [under] below (a color for each of the picture's, else the same).
     * [towards] turns its nose to the camera (craft coming at her) instead of away (her ship).
     */
    fun fromTop(
        rows: List<String>,
        under: Map<Char, Char>,
        layers: Int,
        towards: Boolean,
    ): List<Voxel> {
        val width = rows.maxOf { it.length }
        val facing = if (towards) -1f else 1f
        return rows.indices.flatMap { r ->
            rows[r]
                .withIndex()
                .filter { it.value != '.' }
                .flatMap { (c, color) ->
                    (0 until layers).map { k ->
                        Voxel(
                            c - (width - 1) / 2f,
                            (layers - 1) / 2f - k,
                            facing * ((rows.size - 1) / 2f - r),
                            if (k == 0) color else under[color] ?: color,
                        )
                    }
                }
        }
    }

    /** How wide [voxels] are, side to side, in cubes. */
    fun width(voxels: List<Voxel>): Float = voxels.maxOf { it.x } - voxels.minOf { it.x } + 1

    /**
     * How far the camera sits behind the screen, in half-screens: smaller turns a model more as it
     * moves up or down (at the bottom edge seen about 57 degrees from above, at the top about 40
     * from below). Steeper looked like a ship flying down the screen.
     */
    private const val FOCAL = 0.7f

    /** The same across: kept long, as a big sideways turn looked like a tumble. */
    private const val YAW_FOCAL = 2f

    /** The camera a little above the line, so the middle of the screen still shows some top. */
    private const val ABOVE = 0.25f
}
