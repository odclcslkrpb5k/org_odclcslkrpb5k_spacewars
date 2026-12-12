package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import android.graphics.Paint
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.CraftKind
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.Sprites
import org.odclcslkrpb5k.spacewars.core.Warp

/**
 * Open space: the battle in pseudo-3D (a point at depth z is drawn 1 / (1 + 4z) of the way out from
 * the middle, so craft come from far away and grow), her ship near the front, bolts, a sight where
 * her cannons point; and the jump between sectors: stars streaking past and two images of her ship
 * to keep together.
 */
class SpacePainter(
    private val art: Art,
    private val ship: ShipPainter,
    private val craft: CraftPainter,
) {
    private val sight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun battle(canvas: Canvas, b: Battle) {
        canvas.drawColor(SPACE)
        // The carrier's blast shakes the view for a moment.
        val blast = b.crafts.firstOrNull { it.kind == CraftKind.CARRIER }?.poppedAt
        val shaking = blast != null && b.tick - blast < SHAKE_TICKS
        if (shaking) {
            val left = 1f - (b.tick - blast).toFloat() / SHAKE_TICKS
            canvas.save()
            canvas.translate(
                kotlin.math.sin(b.tick * SHAKE_X) * canvas.width * SHAKE * left,
                kotlin.math.cos(b.tick * SHAKE_Y) * canvas.height * SHAKE * left,
            )
        }
        paintBattle(canvas, b)
        if (shaking) canvas.restore()
    }

    private fun paintBattle(canvas: Canvas, b: Battle) {
        art.stars(canvas, b.tick * Battle.DT, STREAM)
        val w = canvas.width / 2f
        val h = canvas.height / 2f
        fun sx(x: Float, z: Float) = w + x * w * scale(z)
        fun sy(y: Float, z: Float) = h + y * h * scale(z)
        // Farthest first, so nearer craft are drawn over them.
        for (c in b.crafts.sortedByDescending { it.at(b.tick).z }) {
            val p = c.at(b.tick)
            // A bug flying past her is drawn a little way past her depth, swelling, then gone.
            if (p.z < PASSING) continue
            val popped = c.poppedAt
            if (popped != null && c.kind == CraftKind.CARRIER) {
                val k = scale(p.z)
                val spot = Spot(sx(p.x, p.z), sy(p.y, p.z), w * CRAFT * k * sizeOf(c.kind), 0f, 0f)
                craft.explode(canvas, b.tick - popped, spot)
            } else if (popped != null) {
                burst(canvas, sx(p.x, p.z), sy(p.y, p.z), b.tick - popped, w * CRAFT * scale(p.z))
            } else {
                val k = scale(p.z)
                val spot =
                    Spot(
                        sx(p.x, p.z),
                        sy(p.y, p.z),
                        w * CRAFT * k * sizeOf(c.kind),
                        p.x * k,
                        p.y * k,
                    )
                craft.draw(canvas, c, b.tick, spot)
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
        if (!blink) {
            val pose = Pose(b.tick, dx = b.x, dy = b.y, bank = b.bank)
            ship.draw(canvas, sx(b.x, 0f), sy(b.y, 0f), w * SHIP, pose)
        }
    }

    /**
     * A fight won, [age] ticks ago: the stars slowing, her ship doing a barrel roll as it climbs a
     * little, and confetti bursting out of it.
     */
    fun cheer(canvas: Canvas, b: Battle, age: Long) {
        val k = (age.toFloat() / Session.CHEER_TICKS).coerceIn(0f, 1f)
        canvas.drawColor(SPACE)
        art.stars(canvas, b.tick * Battle.DT + age * Battle.DT * (1 - k / 2), STREAM)
        val w = canvas.width / 2f
        val h = canvas.height / 2f
        val x = w + b.x * w
        val y = h + b.y * h - k * h * CLIMB
        for (i in 0 until CONFETTI) {
            val a = i * 2 * Math.PI / CONFETTI
            val d = k * w * CONFETTI_REACH * (1 + (i % 3) * 0.25f)
            val px = x + (kotlin.math.cos(a) * d).toFloat()
            val py = y + (kotlin.math.sin(a) * d).toFloat() + k * k * h * FALL
            art.fill.color = COLORS[i % COLORS.size]
            val size = w * PIECE_SIZE
            canvas.drawRect(px, py, px + size, py + size, art.fill)
        }
        val turn = (2 * Math.PI * (k * 2).coerceAtMost(1f)).toFloat()
        ship.draw(
            canvas,
            x,
            y,
            w * SHIP,
            Pose(b.tick + age, b.x, b.y - k * CLIMB, thrust = 1.5f, turn = turn),
        )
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

        fun sizeOf(kind: CraftKind) =
            when (kind) {
                CraftKind.CARRIER -> BIG
                CraftKind.MINION -> SMALL
                CraftKind.BUG -> BUG
                CraftKind.DRONE,
                CraftKind.DART -> 1f
            }

        const val DEPTH = 4f
        const val STREAM = 0.15f
        const val JUMP_STREAM = 1.5f
        const val CRAFT = 0.22f
        const val BIG = 2.2f
        const val SMALL = 0.6f
        const val BUG = 0.7f
        const val SHAKE_TICKS = 40L
        const val SHAKE = 0.012f
        const val SHAKE_X = 1.7f
        const val SHAKE_Y = 2.3f
        const val PASSING = -0.12f
        const val CLIMB = 0.3f
        const val CONFETTI = 24
        const val CONFETTI_REACH = 0.5f
        const val FALL = 0.3f
        const val PIECE_SIZE = 0.012f

        /** Confetti: yellow, pink, cyan, green, white. */
        val COLORS =
            intArrayOf(
                0xFFFFD54F.toInt(),
                0xFFF06292.toInt(),
                0xFF4DD0E1.toInt(),
                0xFF66BB6A.toInt(),
                0xFFFFFFFF.toInt(),
            )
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
