package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.withRotation
import kotlin.math.sin
import org.odclcslkrpb5k.spacewars.core.Hint
import org.odclcslkrpb5k.spacewars.core.Mode
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.Sprites

/**
 * Hints for a player who cannot read: a see-through hand acting out what to do, over the game,
 * never stopping it. On the map the hand taps a sector she can reach (the way on, if she can reach
 * it), with a ripple; in a jump a tablet tilts the way that brings the two images together; in
 * flight a tablet rocks side to side (tilt steers); in a fight the hand presses and holds each edge
 * in turn, the edge glowing (hold there to fire).
 */
class HintPainter(private val art: Art, private val map: MapPainter) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val hand = art.bitmap(Sprites.HAND, GHOST)

    fun draw(canvas: Canvas, s: Session) {
        when (s.hints.showing) {
            Hint.TAP_MAP -> tapMap(canvas, s)
            Hint.KEEP_TOGETHER -> {
                val m = s.mode
                val lean = if (m is Mode.Jumping && m.warp.apart > 0f) -1f else 1f
                tablet(canvas, s.tick, lean)
            }
            Hint.TILT -> tablet(canvas, s.tick, null)
            Hint.FIRE -> fire(canvas, s.tick)
            null -> Unit
        }
    }

    /** The hand moving to a sector she can reach and tapping it, a ripple spreading. */
    private fun tapMap(canvas: Canvas, s: Session) {
        val reach = s.reachable()
        val target =
            if (s.here.exit in reach) s.here.exit
            else
                reach.minByOrNull { c ->
                    kotlin.math.abs(c.x - s.here.exit.x) + kotlin.math.abs(c.y - s.here.exit.y)
                } ?: return
        val (tx, ty) = map.middle(target)
        val k = (s.tick % TAP_CYCLE).toFloat() / TAP_CYCLE
        val size = canvas.height * HAND
        // In from below and to the right, then a press, then the ripple.
        val come = (k / ARRIVE).coerceAtMost(1f)
        val ease = 1 - (1 - come) * (1 - come)
        val x = tx + (1 - ease) * size * FROM
        val y = ty + (1 - ease) * size * FROM
        val press = if (k in ARRIVE..PRESSED) PRESS else 1f
        if (k > ARRIVE) {
            val rk = (k - ARRIVE) / (1 - ARRIVE)
            ring.color = (((1 - rk) * RING_ALPHA).toInt() shl ALPHA) or WHITE
            ring.strokeWidth = size * RING_WIDTH
            canvas.drawCircle(tx, ty, size * RIPPLE * rk, ring)
        }
        drawHand(canvas, x, y, size * press)
    }

    /**
     * A tablet at the top middle (clear of her ship), see-through: rocking side to side ([lean]
     * null), or tipping again and again towards [lean] (-1 left, 1 right).
     */
    private fun tablet(canvas: Canvas, tick: Long, lean: Float?) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val swing = sin(tick * ROCK_SPEED).toFloat()
        val angle = if (lean == null) swing * ROCK else lean * ROCK * (1 + swing) / 2
        val cx = w / 2
        val cy = h * TABLET_Y
        val tw = h * TABLET_W
        val th = tw * TABLET_SHAPE
        canvas.withRotation(angle, cx, cy) {
            art.fill.color = TABLET_EDGE
            drawRoundRect(
                cx - tw / 2,
                cy - th / 2,
                cx + tw / 2,
                cy + th / 2,
                th * ROUND,
                th * ROUND,
                art.fill,
            )
            art.fill.color = TABLET_SCREEN
            val e = th * EDGE
            drawRect(cx - tw / 2 + e, cy - th / 2 + e, cx + tw / 2 - e, cy + th / 2 - e, art.fill)
        }
    }

    /** The hand pressing the left edge, then the right, that edge glowing while held. */
    private fun fire(canvas: Canvas, tick: Long) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val right = (tick / FIRE_CYCLE) % 2 == 1L
        val k = (tick % FIRE_CYCLE).toFloat() / FIRE_CYCLE
        val glow = sin(k * Math.PI).toFloat()
        art.fill.color = ((glow * ZONE_ALPHA).toInt() shl ALPHA) or WHITE
        // A strip glowing along the edge (not the whole zone: that washed out her ship there).
        val strip = w * STRIP
        if (right) canvas.drawRect(w - strip, 0f, w, h, art.fill)
        else canvas.drawRect(0f, 0f, strip, h, art.fill)
        val zone = w * GameView.ZONE
        val x = if (right) w - zone / 2 else zone / 2
        drawHand(canvas, x, h * FIRE_Y, h * HAND * (1 - glow * (1 - PRESS)))
    }

    /** The hand with its fingertip at ([x], [y]), [size] tall. */
    private fun drawHand(canvas: Canvas, x: Float, y: Float, size: Float) {
        val width = size * hand.width / hand.height
        // The fingertip is the top of the picture, a third of the way across.
        art.drawIn(canvas, hand, x + width * TIP_ACROSS, y + size / 2, width)
    }

    private companion object {
        /** The hand, see-through. */
        val GHOST: Map<Char, Int> =
            Sprites.PALETTE.mapValues { (k, v) -> if (k == '.') v else (v and RGB) or SEE_THROUGH }

        const val RGB = 0x00FFFFFF
        const val SEE_THROUGH = -0x34000000
        const val TAP_CYCLE = 100L
        const val ARRIVE = 0.4f
        const val PRESSED = 0.55f
        const val PRESS = 0.85f
        const val FROM = 1.2f
        const val HAND = 0.16f
        const val RIPPLE = 0.9f
        const val RING_WIDTH = 0.05f
        const val RING_ALPHA = 220
        const val TIP_ACROSS = 0.08f
        const val ROCK_SPEED = 0.07
        const val ROCK = 20f
        const val TABLET_Y = 0.22f
        const val TABLET_W = 0.2f
        const val TABLET_SHAPE = 0.65f
        const val EDGE = 0.12f
        const val ROUND = 0.16f
        const val TABLET_EDGE = -0x4c333334
        const val TABLET_SCREEN = -0x4cc2b39c
        const val FIRE_CYCLE = 70L
        const val ZONE_ALPHA = 110
        const val STRIP = 0.04f
        const val FIRE_Y = 0.6f
        const val WHITE = 0xFFFFFF
        const val ALPHA = 24
    }
}
