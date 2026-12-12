package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import kotlin.math.cos
import kotlin.math.sin
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.TowTruck
import org.odclcslkrpb5k.spacewars.core.Voxels

/**
 * Her ship wrecked and towed home ([org.odclcslkrpb5k.spacewars.core.Mode.Towed]): first the wreck,
 * adrift among the stars, tumbling slowly, sparking and smoking; then a space tow truck backs in,
 * its amber light flashing, stops ahead of her, lets down its line, and hauls her away.
 */
class TowPainter(
    private val art: Art,
    private val cubes: VoxelPainter,
    private val ship: ShipPainter,
) {
    fun draw(canvas: Canvas, now: Long, since: Long) {
        val age = now - since
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        canvas.drawColor(SPACE)
        art.stars(canvas, now * Battle.DT, STREAM)
        val towing = age >= Session.WRECK_TICKS
        val k =
            ((age - Session.WRECK_TICKS).toFloat() / (Session.TOW_TICKS - Session.WRECK_TICKS))
                .coerceIn(0f, 1f)
        // Hauled away in the last part, faster and faster.
        val haul = ((k - HOOKED) / (1 - HOOKED)).coerceIn(0f, 1f)
        val shipX = w / 2 + haul * haul * w * HAUL
        val shipY = h / 2
        val size = w * SHIP
        val at = Spot(shipX, shipY, size, 0f, 0f)
        smoke(canvas, now, age, at)
        val tumble = age * Battle.DT * TUMBLE
        ship.draw(
            canvas,
            shipX,
            shipY,
            size,
            Pose(now, dy = sin(tumble) * DRIFT, thrust = 0f, turn = tumble),
        )
        if (!towing) sparks(canvas, now, shipX, shipY, size) else truck(canvas, now, k, at)
    }

    /** The truck: backing in, stopping ahead of her, the line down, then pulling her away. */
    private fun truck(canvas: Canvas, now: Long, k: Float, at: Spot) {
        val shipX = at.x
        val shipY = at.y
        val size = at.width
        val w = canvas.width.toFloat()
        val park = shipX + size * AHEAD
        val arriving = (k / ARRIVE).coerceAtMost(1f)
        // Backing in from off the right, as a tow truck backs up to a car, slowing as it parks.
        val from = w + size * TRUCK
        val x =
            if (k < ARRIVE) from - (from - park) * (1 - (1 - arriving) * (1 - arriving)) else park
        val y = shipY - size * ABOVE
        val model = if ((now / LIGHT_TICKS) % 2 == 0L) TowTruck.LIT else TowTruck.DARK
        val u = size * TRUCK / Voxels.width(TowTruck.LIT)
        cubes.draw(canvas, Voxels.place(model, TRUCK_VIEW), x, y, u)
        // The tow line, once it is let down.
        if (k >= ARRIVE) {
            val hookX = x + TowTruck.HOOK.x * u
            val hookY = y - TowTruck.HOOK.y * u
            val reach = ((k - ARRIVE) / (HOOKED - ARRIVE)).coerceIn(0f, 1f)
            art.fill.color = LINE
            art.fill.strokeWidth = w * LINE_WIDTH
            canvas.drawLine(
                hookX,
                hookY,
                hookX + (shipX - hookX) * reach,
                hookY + (shipY - hookY) * reach,
                art.fill,
            )
        }
    }

    /** Sparks spitting from the wreck: little bright bits, new each frame. */
    private fun sparks(canvas: Canvas, now: Long, x: Float, y: Float, size: Float) {
        for (i in 0 until SPARKS) {
            val n = now * SPARKS + i
            val a = unit(n, 1) * 2 * Math.PI
            val r = unit(n, 2) * size * SPARK_REACH
            art.fill.color = if (i % 2 == 0) SPARK_WHITE else SPARK_YELLOW
            val px = x + (cos(a) * r).toFloat()
            val py = y + (sin(a) * r).toFloat()
            val s = size * SPARK
            canvas.drawRect(px - s, py - s, px + s, py + s, art.fill)
        }
    }

    /** Puffs of smoke rising and spreading from the wreck, fading (thinner once she is hooked). */
    private fun smoke(canvas: Canvas, now: Long, age: Long, at: Spot) {
        val x = at.x
        val y = at.y
        val size = at.width
        val thick = if (age < Session.WRECK_TICKS) 1f else THIN
        for (p in 0 until PUFFS) {
            val life = (now + p * PUFF_GAP) % PUFF_TICKS
            val k = life.toFloat() / PUFF_TICKS
            val alpha = ((1 - k) * SMOKE_ALPHA * thick).toInt()
            art.fill.color = (alpha shl ALPHA) or SMOKE
            val px =
                x + (unit(p.toLong(), PUFF_SALT) - HALF) * size * PUFF_SPREAD -
                    k * size * DRIFT_BACK
            val py = y - k * size * RISE
            canvas.drawCircle(px, py, size * PUFF * (PUFF_START + k), art.fill)
        }
    }

    private companion object {
        /** A number in 0..1 for [n], the same every time ([salt] for another). */
        fun unit(n: Long, salt: Int): Float {
            var h = n * MIX + salt * SALT
            h = (h xor (h ushr SHIFT)) * MIX
            return ((h ushr SHIFT) and MASK).toFloat() / MASK
        }

        val TRUCK_VIEW = org.odclcslkrpb5k.spacewars.core.View(yaw = 0.35f, pitch = 0.3f)
        const val STREAM = 0.05f
        const val SHIP = 0.16f
        const val TUMBLE = 0.8f
        const val DRIFT = 0.4f
        const val HAUL = 0.9f
        const val ARRIVE = 0.3f
        const val HOOKED = 0.45f
        const val AHEAD = 1.7f
        const val ABOVE = 0.35f
        const val TRUCK = 1.4f
        const val LIGHT_TICKS = 10L
        const val LINE = 0xFFB0BEC5.toInt()
        const val LINE_WIDTH = 0.004f
        const val SPARKS = 6
        const val SPARK_REACH = 0.7f
        const val SPARK = 0.012f
        const val SPARK_WHITE = 0xFFFFFFFF.toInt()
        const val SPARK_YELLOW = 0xFFFFD54F.toInt()
        const val PUFFS = 8
        const val PUFF_SALT = 3
        const val HALF = 0.5f
        const val PUFF_START = 0.4f
        const val PUFF_GAP = 9L
        const val PUFF_TICKS = 72L
        const val PUFF = 0.18f
        const val PUFF_SPREAD = 0.6f
        const val DRIFT_BACK = 0.5f
        const val RISE = 0.9f
        const val THIN = 0.4f
        const val SMOKE_ALPHA = 150
        const val SMOKE = 0x78909C
        const val ALPHA = 24
        const val SPACE = 0xFF05051A.toInt()
        const val MIX = -0x61C8864680B583EBL
        const val SALT = 0x2545F4914F6CDD1DL
        const val SHIFT = 31
        const val MASK = 0xFFFFL
    }
}
