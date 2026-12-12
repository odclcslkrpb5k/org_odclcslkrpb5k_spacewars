package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import org.odclcslkrpb5k.spacewars.core.Sprites

/**
 * How her ship sits: rolled into a turn ([bank], -1 left to 1 right), nose up or down ([pitch]),
 * how hard its rockets burn ([thrust], 1 cruising), a barrel roll's angle ([turn], radians), and
 * the [tick] that makes the flames flicker.
 */
data class Pose(
    val tick: Long,
    val bank: Float = 0f,
    val pitch: Float = 0f,
    val thrust: Float = 1f,
    val turn: Float = 0f,
)

/**
 * Her ship, alive: it rolls into turns (tipped over, the far wing foreshortened, and drawn banked
 * past half a roll), stretches a little nose-up and squashes nose-down, and burns a flickering
 * rocket flame under each engine.
 */
class ShipPainter(private val art: Art) {
    /** Her ship [width] across, centred on ([cx], [cy]), in [pose]. */
    fun draw(canvas: Canvas, cx: Float, cy: Float, width: Float, pose: Pose) {
        canvas.withTranslation(cx, cy) {
            rotate(pose.bank * ROLL_DEGREES)
            val across = (1f - abs(pose.bank) * ROLL_SQUASH) * cos(pose.turn)
            // The banked picture is rolled right; a roll left is its mirror image.
            scale(if (pose.bank < 0) -across else across, 1f + pose.pitch * PITCH_STRETCH)
            val banked = abs(pose.bank) > BANKED
            flames(this, width, pose, if (banked) BANKED_ENGINES else ENGINES)
            art.draw(this, if (banked) Sprites.SHIP_BANKED else Sprites.SHIP, 0f, 0f, width)
        }
    }

    /** A flame under each engine at [engines] (sprite columns, centre and width), flickering. */
    private fun flames(
        canvas: Canvas,
        width: Float,
        pose: Pose,
        engines: List<Pair<Float, Float>>,
    ) {
        val px = width / Sprites.SHIP.width
        val bottom = px * Sprites.SHIP.height / 2
        engines.forEachIndexed { i, (col, cols) ->
            val flicker = flicker(pose.tick / FLICKER_TICKS + i * ENGINE_SALT)
            val long = px * FLAME * pose.thrust * (1f - FLICKER + FLICKER * flicker)
            val x = (col - Sprites.SHIP.width / 2f) * px
            art.fill.color = OUTER
            canvas.drawRect(x - cols * px / 2, bottom, x + cols * px / 2, bottom + long, art.fill)
            art.fill.color = INNER
            val core = cols * px * CORE / 2
            canvas.drawRect(x - core, bottom, x + core, bottom + long * CORE, art.fill)
        }
    }

    private companion object {
        /** A number in 0..1, the same for the same [n], scrambled. */
        fun flicker(n: Long): Float {
            var h = (n * MIX).toInt()
            h = h xor (h ushr SHIFT)
            return (h and MASK) / MASK.toFloat()
        }

        const val ROLL_DEGREES = 18f
        const val ROLL_SQUASH = 0.3f
        const val PITCH_STRETCH = 0.15f
        const val BANKED = 0.5f
        const val FLAME = 4f
        const val FLICKER = 0.45f
        const val FLICKER_TICKS = 3L
        const val ENGINE_SALT = 7
        const val CORE = 0.5f
        const val MIX = -0x61C8864680B583EBL
        const val SHIFT = 15
        const val MASK = 0xFF
        const val OUTER = 0xFFFF8F00.toInt()
        const val INNER = 0xFFFFF59D.toInt()

        /** Her engines' columns in the sprite (centre, width): two wing pods and the main one. */
        val ENGINES = listOf(2f to 2f, 8f to 4f, 14f to 2f)

        /** Rolled, the far wing's engine is out of sight. */
        val BANKED_ENGINES = listOf(2f to 2f, 7.5f to 3f)
    }
}
