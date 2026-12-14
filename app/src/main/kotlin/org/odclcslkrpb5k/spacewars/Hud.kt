package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import androidx.core.graphics.withRotation
import kotlin.math.abs
import kotlin.math.sin
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.Galaxy
import org.odclcslkrpb5k.spacewars.core.Mode
import org.odclcslkrpb5k.spacewars.core.Sensitivity
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.Sprites

/**
 * Over every screen: her score top left; the best top right, gold with a trophy that bounces once
 * she has passed it this game; the systems as dots top middle (filled for those crossed); her fuel
 * as a bar at the bottom; in flight, her energy as small ships; on the map, the tilt sensitivity
 * button. Then the moments: refuelling (a big gauge) and the beacon lit.
 */
class Hud(private val art: Art) {
    fun draw(canvas: Canvas, s: Session, best: Best, energy: Int?) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val u = h * UNIT
        art.text.textSize = u * TEXT
        art.text.color = WHITE
        canvas.drawText("${s.liveScore}", u * MARGIN, u * BASE, art.text)
        art.text.color = GOLD
        val number = "${best.score}"
        val right = w - u * MARGIN - art.text.measureText(number)
        canvas.drawText(number, right, u * BASE, art.text)
        val bounce = if (best.beaten) abs(sin(s.tick * BOUNCE_SPEED)).toFloat() * u * BOUNCE else 0f
        art.draw(canvas, Sprites.TROPHY, right - u * TROPHY, u * TROPHY_Y - bounce, u * TROPHY_W)
        for (n in 0 until Galaxy.SYSTEMS) {
            art.fill.color = if (n < s.system || s.lit) GOLD else if (n == s.system) WHITE else DIM
            canvas.drawCircle(
                w / 2 + (n - (Galaxy.SYSTEMS - 1) / 2f) * u * DOT_GAP,
                u * DOT_Y,
                u * DOT,
                art.fill,
            )
        }
        fuel(canvas, s, h, u)
        fight(canvas, s, h, u)
        if (energy != null) {
            for (i in 0 until Battle.ENERGY) {
                val sprite = art.bitmap(Sprites.SHIP, if (i < energy) Sprites.PALETTE else SPENT)
                art.drawIn(
                    canvas,
                    sprite,
                    w - u * (MARGIN + i * SHIP_GAP + 1),
                    h - u * FUEL_Y,
                    u * SHIP_W,
                )
            }
        }
    }

    /** Her fuel: a can, then a bar; low, the bar flashes (time to fly home). */
    private fun fuel(canvas: Canvas, s: Session, h: Float, u: Float) {
        val k = s.fuel / Session.FULL
        val y = h - u * FUEL_Y
        art.draw(canvas, Sprites.FUEL, u * (MARGIN + ICON / 2), y, u * ICON)
        val flashOff = k <= LOW && (s.tick / LOW_FLASH_TICKS) % 2 == 0L
        val color = if (k > LOW) FUEL_OK else if (k > EMPTY) FUEL_LOW else FUEL_OUT
        bar(canvas, y, u, k, if (flashOff) DIM else color)
    }

    /**
     * In a fight, above her fuel: the fight's icon (as on the map) and a red bar, full at the
     * start, shrinking with each enemy popped.
     */
    private fun fight(canvas: Canvas, s: Session, h: Float, u: Float) {
        val m = s.mode
        val fleet = s.opponent
        if (m !is Mode.Fighting || fleet == null) return
        val y = h - u * FIGHT_Y
        val icon =
            when {
                fleet.swarm -> Sprites.BUG
                fleet.roams -> Sprites.DART
                else -> Sprites.DRONE
            }
        art.draw(canvas, icon, u * (MARGIN + ICON / 2), y, u * ICON)
        bar(canvas, y, u, m.battle.left, FIGHT_RED)
    }

    /** A bar [k] full in [color], over a dim one, centred on [y], right of an icon. */
    private fun bar(canvas: Canvas, y: Float, u: Float, k: Float, color: Int) {
        val x0 = u * (MARGIN + ICON + ICON_GAP)
        val y0 = y - u * FUEL_H / 2
        val len = canvas.width * FUEL_LEN
        art.fill.color = DIM
        canvas.drawRect(x0, y0, x0 + len, y0 + u * FUEL_H, art.fill)
        art.fill.color = color
        canvas.drawRect(x0, y0, x0 + len * k.coerceIn(0f, 1f), y0 + u * FUEL_H, art.fill)
    }

    /**
     * Refuelling: a big gauge in the middle of the screen, filling to the top as the fuel flows in,
     * in segments, its newest segment glowing.
     */
    fun refuel(canvas: Canvas, s: Session) {
        val w = canvas.width.toFloat()
        val u = canvas.height * UNIT
        val len = w * GAUGE_LEN
        val x0 = (w - len) / 2
        val y0 = u * GAUGE_Y
        art.fill.color = GAUGE_BACK
        canvas.drawRect(
            x0 - u * GAUGE_EDGE,
            y0 - u * GAUGE_EDGE,
            x0 + len + u * GAUGE_EDGE,
            y0 + u * GAUGE_H + u * GAUGE_EDGE,
            art.fill,
        )
        val k = (s.fuel / Session.FULL).coerceIn(0f, 1f)
        val step = len / SEGMENTS
        val full = (k * SEGMENTS).toInt()
        for (i in 0 until SEGMENTS) {
            art.fill.color =
                when {
                    i < full -> FUEL_OK
                    i == full && (s.tick / GLOW_TICKS) % 2 == 0L -> FUEL_GLOW
                    else -> DIM
                }
            canvas.drawRect(
                x0 + i * step + SEGMENT_GAP,
                y0,
                x0 + (i + 1) * step - SEGMENT_GAP,
                y0 + u * GAUGE_H,
                art.fill,
            )
        }
    }

    /** Where the tilt sensitivity button is: bottom right of the map. */
    private fun button(w: Float, h: Float, u: Float) =
        android.graphics.RectF(
            w - u * (MARGIN + BUTTON_W),
            h - u * (MARGIN + BUTTON_H),
            w - u * MARGIN,
            h - u * MARGIN,
        )

    /**
     * The tilt sensitivity button, on the map: a tilted tablet and three bars, as many lit as the
     * setting is quick (one gentle, two normal, three quick).
     */
    fun sensitivity(canvas: Canvas, setting: Sensitivity) {
        val u = canvas.height * UNIT
        val r = button(canvas.width.toFloat(), canvas.height.toFloat(), u)
        art.fill.color = BUTTON
        canvas.drawRoundRect(r, u * CORNER, u * CORNER, art.fill)
        canvas.withRotation(-TABLET_TILT, r.left + u * TABLET_X, r.centerY()) {
            art.fill.color = WHITE
            drawRoundRect(
                r.left + u * (TABLET_X - TABLET_W / 2),
                r.centerY() - u * TABLET_H / 2,
                r.left + u * (TABLET_X + TABLET_W / 2),
                r.centerY() + u * TABLET_H / 2,
                u * BAR_W / 2,
                u * BAR_W / 2,
                art.fill,
            )
        }
        for (i in Sensitivity.entries.indices) {
            art.fill.color = if (i <= setting.ordinal) GOLD else DIM
            val x = r.left + u * (BARS_X + i * BAR_GAP)
            val top = r.bottom - u * (BAR_BASE + (i + 1) * BAR_STEP)
            canvas.drawRect(x, top, x + u * BAR_W, r.bottom - u * BAR_BASE, art.fill)
        }
    }

    /** Whether ([x], [y]) on a [w] by [h] screen is on the sensitivity button (generously). */
    fun onSensitivity(x: Float, y: Float, w: Float, h: Float): Boolean {
        val u = h * UNIT
        val r = button(w, h, u)
        r.inset(-u * SLACK, -u * SLACK)
        return r.contains(x, y)
    }

    /** The beacon lit: the tower big in the middle, its lamp shining, rays turning round it. */
    fun lit(canvas: Canvas, s: Session) {
        canvas.drawColor(SPACE)
        art.stars(canvas, s.tick * Battle.DT, LIT_STREAM)
        val w = canvas.width / 2f
        val h = canvas.height / 2f
        art.fill.color = RAY
        for (i in 0 until RAYS) {
            val a = i * 2 * Math.PI / RAYS + s.tick * RAY_SPIN
            canvas.drawLine(
                w,
                h * LAMP,
                w + (kotlin.math.cos(a) * w).toFloat(),
                h * LAMP + (kotlin.math.sin(a) * w).toFloat(),
                art.fill.apply { strokeWidth = RAY_W },
            )
        }
        art.draw(canvas, Sprites.BEACON, w, h, h * BEACON)
    }

    private companion object {
        const val UNIT = 0.08f
        const val ICON = 0.5f
        const val ICON_GAP = 0.15f
        const val FIGHT_Y = 1.15f
        const val LOW_FLASH_TICKS = 15L
        const val FIGHT_RED = 0xFFE53935.toInt()
        const val GAUGE_LEN = 0.5f
        const val GAUGE_Y = 2.2f
        const val GAUGE_H = 1.1f
        const val GAUGE_EDGE = 0.15f
        const val SEGMENTS = 10
        const val SEGMENT_GAP = 3f
        const val GLOW_TICKS = 8L
        const val BUTTON_W = 2.6f
        const val BUTTON_H = 1.4f
        const val CORNER = 0.25f
        const val TABLET_TILT = 18f
        const val TABLET_X = 0.75f
        const val TABLET_W = 0.9f
        const val TABLET_H = 0.6f
        const val BARS_X = 1.45f
        const val BAR_GAP = 0.36f
        const val BAR_W = 0.22f
        const val BAR_BASE = 0.3f
        const val BAR_STEP = 0.25f
        const val SLACK = 0.4f
        const val BUTTON = 0x33FFFFFF
        const val GAUGE_BACK = 0xCC0B1033.toInt()
        const val FUEL_GLOW = 0xFFB9F6CA.toInt()
        const val TEXT = 0.75f
        const val MARGIN = 0.4f
        const val BASE = 0.85f
        const val TROPHY = 0.55f
        const val TROPHY_Y = 0.55f
        const val TROPHY_W = 0.7f
        const val BOUNCE = 0.25f
        const val BOUNCE_SPEED = 0.2
        const val DOT = 0.15f
        const val DOT_GAP = 0.55f
        const val DOT_Y = 0.55f
        const val FUEL_Y = 0.6f
        const val FUEL_H = 0.25f
        const val FUEL_LEN = 0.25f
        const val LOW = 0.3f
        const val EMPTY = 0.12f
        const val SHIP_GAP = 0.9f
        const val SHIP_W = 0.7f
        const val LIT_STREAM = 0.4f
        const val LAMP = 0.62f
        const val RAYS = 12
        const val RAY_SPIN = 0.01
        const val RAY_W = 6f
        const val BEACON = 1.3f
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GOLD = 0xFFFFD54F.toInt()
        const val DIM = 0x55FFFFFF
        const val FUEL_OK = 0xFF66BB6A.toInt()
        const val FUEL_LOW = 0xFFFFCA28.toInt()
        const val FUEL_OUT = 0xFFE53935.toInt()
        const val SPACE = 0xFF05051A.toInt()
        const val RAY = 0x55FFD54F
        val SPENT: Map<Char, Int> =
            Sprites.PALETTE.mapValues { (k, v) -> if (k == '.') v else 0x55888888 }
    }
}

/** The best score, and whether this game has passed the best from before it. */
class Best(val score: Int, val beaten: Boolean)
