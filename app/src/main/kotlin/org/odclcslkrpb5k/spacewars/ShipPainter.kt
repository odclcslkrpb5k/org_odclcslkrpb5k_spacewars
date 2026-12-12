package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import kotlin.math.roundToInt
import org.odclcslkrpb5k.spacewars.core.ShipModel
import org.odclcslkrpb5k.spacewars.core.Sprites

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
 * flickering behind each engine. Farther cubes are a little darker, so the shape reads.
 */
class ShipPainter(private val art: Art) {
    /** Her ship [width] across (wing to wing, level), centred on ([cx], [cy]), in [pose]. */
    fun draw(canvas: Canvas, cx: Float, cy: Float, width: Float, pose: Pose) {
        val u = width / Sprites.SHIP.width
        val lengths =
            ShipModel.ENGINES.indices.map { i ->
                val flicker = flicker(pose.tick / FLICKER_TICKS + i * ENGINE_SALT)
                val cubes = FLAME * pose.thrust * (1f - FLICKER + FLICKER * flicker)
                cubes.roundToInt().coerceAtLeast(1)
            }
        val view = ShipModel.viewFrom(pose.dx, pose.dy, pose.bank * ROLL + pose.turn)
        val placed = ShipModel.place(ShipModel.VOXELS + ShipModel.flames(lengths), view)
        val far = placed.first().near
        val span = (placed.last().near - far).coerceAtLeast(1f)
        val half = u * CUBE / 2
        for (p in placed) {
            val light = DARKEST + (1 - DARKEST) * (p.near - far) / span
            art.fill.color = shade(Sprites.PALETTE.getValue(p.color), light)
            val x = cx + p.x * u
            val y = cy - p.y * u
            canvas.drawRect(x - half, y - half, x + half, y + half, art.fill)
        }
    }

    private companion object {
        /** A number in 0..1, the same for the same [n], scrambled. */
        fun flicker(n: Long): Float {
            var h = (n * MIX).toInt()
            h = h xor (h ushr SHIFT)
            return (h and MASK) / MASK.toFloat()
        }

        /** [color] with its red, green and blue scaled by [light]. */
        fun shade(color: Int, light: Float): Int {
            fun channel(shift: Int) = (((color ushr shift) and BYTE) * light).toInt() shl shift
            return (color and ALPHA_MASK) or channel(RED) or channel(GREEN) or channel(0)
        }

        /** A full roll into a turn, in radians (about 26 degrees; more looked twisted). */
        const val ROLL = 0.45f

        /** Each cube a little bigger than its spacing, so no gaps show between them. */
        const val CUBE = 1.08f
        const val DARKEST = 0.7f
        const val FLAME = 4f
        const val FLICKER = 0.45f
        const val FLICKER_TICKS = 3L
        const val ENGINE_SALT = 7
        const val MIX = -0x61C8864680B583EBL
        const val SHIFT = 15
        const val MASK = 0xFF
        const val BYTE = 0xFF
        const val RED = 16
        const val GREEN = 8
        const val ALPHA_MASK = -0x1000000
    }
}
