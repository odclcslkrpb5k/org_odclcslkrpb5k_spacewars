package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import android.graphics.Paint
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.Sprites
import org.odclcslkrpb5k.spacewars.core.Warp

/**
 * Open space: the battle in pseudo-3D (a point at depth z is drawn 1 / (1 + 4z) of the way out from
 * the middle, so craft come from far away and grow), her ship near the front, bolts, a sight where
 * her cannons point; and the jump between sectors: stars streaking past and two images of her ship
 * to keep together.
 */
class SpacePainter(private val art: Art) {
    private val sight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun battle(canvas: Canvas, b: Battle) {
        canvas.drawColor(SPACE)
        art.stars(canvas, b.tick * Battle.DT, STREAM)
        val w = canvas.width / 2f
        val h = canvas.height / 2f
        fun sx(x: Float, z: Float) = w + x * w * scale(z)
        fun sy(y: Float, z: Float) = h + y * h * scale(z)
        // Farthest first, so nearer craft are drawn over them.
        for (c in b.crafts.sortedByDescending { it.at(b.tick).z }) {
            val p = c.at(b.tick)
            val popped = c.poppedAt
            if (popped != null) {
                burst(canvas, sx(p.x, p.z), sy(p.y, p.z), b.tick - popped, w * CRAFT * scale(p.z))
            } else {
                val size = w * CRAFT * scale(p.z) * if (c.kind.hits > 1) BIG else 1f
                art.draw(canvas, Sprites.of(c.kind), sx(p.x, p.z), sy(p.y, p.z), size)
            }
        }
        for (bolt in b.bolts) {
            art.fill.color = if (bolt.mine) MINE else THEIRS
            val r = BOLT * w * scale(bolt.z)
            canvas.drawCircle(sx(bolt.x, bolt.z), sy(bolt.y, bolt.z), r.coerceAtLeast(2f), art.fill)
        }
        // Where her cannons point: a sight drawn a little way ahead.
        sight.color = SIGHT
        sight.strokeWidth = w * SIGHT_LINE
        canvas.drawCircle(sx(b.x, SIGHT_Z), sy(b.y, SIGHT_Z), w * SIGHT_R, sight)
        val blink = b.tick < b.guardUntil && (b.tick / BLINK) % 2 == 0L
        if (!blink) art.draw(canvas, Sprites.SHIP, sx(b.x, 0f), sy(b.y, 0f), w * SHIP)
    }

    /** A popped craft: bits flying out from where it was, fading. */
    private fun burst(canvas: Canvas, x: Float, y: Float, age: Long, size: Float) {
        if (age > BURST_TICKS) return
        val k = age.toFloat() / BURST_TICKS
        art.fill.color = (((1 - k) * OPAQUE).toInt() shl ALPHA) or BITS
        for (i in 0 until PIECES) {
            val a = i * 2 * Math.PI / PIECES
            val d = k * size * SPREAD
            val px = x + (kotlin.math.cos(a) * d).toFloat()
            val py = y + (kotlin.math.sin(a) * d).toFloat()
            canvas.drawRect(px, py, px + size * PIECE, py + size * PIECE, art.fill)
        }
    }

    /**
     * The jump: streaking stars, and her ship's two images, apart by how far she let them drift.
     */
    fun jump(canvas: Canvas, warp: Warp) {
        canvas.drawColor(WARP_SPACE)
        art.stars(canvas, warp.tick * Battle.DT, JUMP_STREAM)
        val w = canvas.width / 2f
        val h = canvas.height * JUMP_Y
        val gap = warp.apart * w * GHOST_GAP
        val ghost = art.bitmap(Sprites.SHIP, GHOST)
        art.drawIn(canvas, ghost, w - gap, h, w * JUMP_SHIP)
        art.drawIn(canvas, ghost, w + gap, h, w * JUMP_SHIP)
        if (kotlin.math.abs(warp.apart) < TOGETHER)
            art.draw(canvas, Sprites.SHIP, w, h, w * JUMP_SHIP)
    }

    private companion object {
        fun scale(z: Float) = 1f / (1f + z * DEPTH)

        const val DEPTH = 4f
        const val STREAM = 0.15f
        const val JUMP_STREAM = 1.5f
        const val CRAFT = 0.22f
        const val BIG = 1.6f
        const val BOLT = 0.018f
        const val SHIP = 0.2f
        const val SIGHT_Z = 0.5f
        const val SIGHT_R = 0.03f
        const val SIGHT_LINE = 0.004f
        const val BLINK = 6L
        const val BURST_TICKS = 30L
        const val PIECES = 10
        const val PIECE = 0.12f
        const val SPREAD = 1.2f
        const val OPAQUE = 255
        const val ALPHA = 24
        const val BITS = 0xFFD54F
        const val JUMP_Y = 0.7f
        const val GHOST_GAP = 0.5f
        const val JUMP_SHIP = 0.22f
        const val TOGETHER = 0.06f
        const val SPACE = 0xFF05051A.toInt()
        const val WARP_SPACE = 0xFF0A0A30.toInt()
        const val MINE = 0xFF80DEEA.toInt()
        const val THEIRS = 0xFFFF7043.toInt()
        const val SIGHT = 0x88FFFFFF.toInt()

        /** Her ship's ghost images during the jump: see-through blue. */
        val GHOST: Map<Char, Int> =
            Sprites.PALETTE.mapValues { (k, v) ->
                if (k == '.') v else (v and 0x00FFFFFF) or 0x88000000.toInt()
            }
    }
}
