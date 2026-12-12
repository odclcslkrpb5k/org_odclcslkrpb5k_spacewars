package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import kotlin.math.roundToInt
import org.odclcslkrpb5k.spacewars.core.ShipModel
import org.odclcslkrpb5k.spacewars.core.Sprites
import org.odclcslkrpb5k.spacewars.core.Voxels

/**
 * How her ship sits: where it is from the point everything flies towards ([dx], [dy], in
 * half-screens; below that point she is seen from above, above it from below), rolled into a turn
 * ([bank], -1 left to 1 right), how hard its rockets burn ([thrust], 1 cruising), a barrel roll's
 * angle ([turn], radians), and the [tick] that makes the flames flicker.
 */
data class Pose(
    val tick: Long,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val bank: Float = 0f,
    val thrust: Float = 1f,
    val turn: Float = 0f,
)

/**
 * Her ship drawn from its model of cubes ([ShipModel]): turned to how the camera sees it, so high
 * on the screen her belly shows and off to a side that side; rolled into turns; flames of cubes
 * flickering behind each engine.
 */
class ShipPainter(private val cubes: VoxelPainter) {
    /** Her ship [width] across (wing to wing, level), centred on ([cx], [cy]), in [pose]. */
    fun draw(canvas: Canvas, cx: Float, cy: Float, width: Float, pose: Pose) {
        val lengths =
            ShipModel.ENGINES.indices.map { i ->
                val flicker = flicker(pose.tick / FLICKER_TICKS + i * ENGINE_SALT)
                val n = FLAME * pose.thrust * (1f - FLICKER + FLICKER * flicker)
                n.roundToInt().coerceAtLeast(1)
            }
        val view = Voxels.viewFrom(pose.dx, pose.dy, pose.bank * ROLL + pose.turn)
        val placed = Voxels.place(ShipModel.VOXELS + ShipModel.flames(lengths), view)
        cubes.draw(canvas, placed, cx, cy, width / Sprites.SHIP.width)
    }

    private companion object {
        /** A number in 0..1, the same for the same [n], scrambled. */
        fun flicker(n: Long): Float {
            var h = (n * MIX).toInt()
            h = h xor (h ushr SHIFT)
            return (h and MASK) / MASK.toFloat()
        }

        /** A full roll into a turn, in radians (about 26 degrees; more looked twisted). */
        const val ROLL = 0.45f
        const val FLAME = 4f
        const val FLICKER = 0.45f
        const val FLICKER_TICKS = 3L
        const val ENGINE_SALT = 7
        const val MIX = -0x61C8864680B583EBL
        const val SHIFT = 15
        const val MASK = 0xFF
    }
}
