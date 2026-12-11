package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.GroundKind
import org.odclcslkrpb5k.spacewars.core.Mission
import org.odclcslkrpb5k.spacewars.core.Sprites
import org.odclcslkrpb5k.spacewars.core.Surface

/**
 * Flying low over a planet: sky and stars above a horizon, the ground below in bands that stream
 * towards her (her own planet green, a stranded planet orange); raiders, friends and the dock come
 * from the horizon and grow; her ship near the bottom.
 */
class GroundPainter(private val art: Art) {
    fun draw(canvas: Canvas, s: Surface) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val horizon = h * HORIZON
        canvas.drawColor(SKY)
        art.stars(canvas, 0f, 0f)
        val home = s.mission != Mission.RESCUE
        // Ground bands, closer ones wider, sliding towards her.
        val time = s.tick * Battle.DT * Surface.SPEED
        for (i in 0 until BANDS) {
            val d0 = 1f - ((i + time * BANDS) % BANDS) / BANDS
            val d1 = d0 - 1f / BANDS
            art.fill.color =
                if (i % 2 == 0) (if (home) GREEN_A else ORANGE_A)
                else (if (home) GREEN_B else ORANGE_B)
            canvas.drawRect(
                0f,
                screenY(d0.coerceIn(0f, 1f), horizon, h),
                w,
                screenY(d1.coerceIn(0f, 1f), horizon, h),
                art.fill,
            )
        }
        // Farthest first.
        for (t in s.things.filter { it.here }.sortedByDescending { it.at(s.tick).z }) {
            val p = t.at(s.tick)
            if (p.z !in 0f..1f) continue
            val k = scale(p.z)
            val size = w * THING * k * if (t.kind == GroundKind.DOCK) DOCK else 1f
            art.draw(
                canvas,
                Sprites.of(t.kind),
                w / 2 + p.x * w / 2 * k,
                screenY(p.z, horizon, h) - size / 2,
                size,
            )
        }
        for (b in s.bolts) {
            art.fill.color = if (b.mine) MINE else THEIRS
            val k = scale(b.z)
            canvas.drawCircle(
                w / 2 + b.x * w / 2 * k,
                screenY(b.z, horizon, h) - w * SHIP * k / 2,
                (w * BOLT * k).coerceAtLeast(2f),
                art.fill,
            )
        }
        val blink = s.tick < s.guardUntil && (s.tick / BLINK) % 2 == 0L
        if (!blink) art.draw(canvas, Sprites.SHIP, w / 2 + s.x * w / 2, h * SHIP_Y, w * SHIP)
    }

    private companion object {
        /**
         * How far down the screen a thing at distance [d] ahead is: the horizon at 1, the bottom
         * at 0.
         */
        fun screenY(d: Float, horizon: Float, h: Float) = horizon + (h - horizon) * scale(d)

        fun scale(d: Float) = 1f / (1f + d * DEPTH)

        const val DEPTH = 5f
        const val HORIZON = 0.38f
        const val BANDS = 12
        const val THING = 0.12f
        const val DOCK = 1.8f
        const val SHIP = 0.14f
        const val SHIP_Y = 0.9f
        const val BOLT = 0.012f
        const val BLINK = 6L
        const val SKY = 0xFF0B1033.toInt()
        const val GREEN_A = 0xFF2E7D32.toInt()
        const val GREEN_B = 0xFF388E3C.toInt()
        const val ORANGE_A = 0xFFE65100.toInt()
        const val ORANGE_B = 0xFFEF6C00.toInt()
        const val MINE = 0xFF80DEEA.toInt()
        const val THEIRS = 0xFFFF7043.toInt()
    }
}
