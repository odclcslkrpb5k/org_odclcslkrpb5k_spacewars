package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import android.graphics.Paint
import org.odclcslkrpb5k.spacewars.core.Cell
import org.odclcslkrpb5k.spacewars.core.Galaxy
import org.odclcslkrpb5k.spacewars.core.Place
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.Sprites

/**
 * The star map: the system's sectors in a grid under the scores. Each sector shows what is there
 * (her planet, flashing red while attacked; stranded planets, green once rescued; the gate; the
 * beacon, its lamp lit once she has reached it; clouds; fleets, roaming ones as darts, bug swarms
 * as bugs). Sectors she can jump to glow; her ship sits on hers. Below the grid, a bar runs down to
 * the roaming fleets' next step.
 */
class MapPainter(private val art: Art) {
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var cell = 1f
    private var left = 0f
    private var top = 0f

    fun layout(width: Int, height: Int) {
        cell = minOf(width * WIDE / Galaxy.COLS, height * TALL / Galaxy.ROWS)
        left = (width - cell * Galaxy.COLS) / 2
        top = height * TOP + (height * TALL - cell * Galaxy.ROWS) / 2
    }

    /** The sector under a screen point, or null outside the grid. */
    fun cellAt(x: Float, y: Float): Cell? {
        val c = Cell(((x - left) / cell).toInt(), ((y - top) / cell).toInt())
        val inside =
            x >= left && y >= top && c.x in 0 until Galaxy.COLS && c.y in 0 until Galaxy.ROWS
        return if (inside) c else null
    }

    fun draw(canvas: Canvas, s: Session) {
        canvas.drawColor(SPACE)
        art.stars(canvas, 0f, 0f)
        val reach = s.reachable()
        val flash = (s.tick / FLASH_TICKS) % 2 == 0L
        for (y in 0 until Galaxy.ROWS) for (x in 0 until Galaxy.COLS) sector(
            canvas,
            s,
            Cell(x, y),
            reach,
            flash,
        )
        guide(canvas, s)
        val (cx, cy) = middle(s.at)
        art.draw(canvas, Sprites.SHIP, cx + cell * SHIP_OFF, cy + cell * SHIP_OFF, cell * SHIP_W)
        countdown(canvas, s)
    }

    /**
     * Where to go, without words: low on fuel, her planet glows gold (fly home); otherwise, unless
     * her planet is under attack (it flashes red), the way on (the gate or the beacon) glows
     * softly.
     */
    private fun guide(canvas: Canvas, s: Session) {
        val goal =
            when {
                s.fuel <= Session.FULL * LOW_FUEL -> s.here.home to HOME_GLOW
                s.state.attackers == 0 && !s.lit -> s.here.exit to WAY_GLOW
                else -> return
            }
        val pulse = (kotlin.math.sin(s.tick * PULSE_SPEED) + 1) / 2
        edge.color = ((PULSE_LOW + (OPAQUE - PULSE_LOW) * pulse).toInt() shl ALPHA) or goal.second
        edge.strokeWidth = cell * RING
        val (cx, cy) = middle(goal.first)
        val r = cell * (HALF - RING) * (1 + pulse.toFloat() * PULSE_GROW)
        canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r / 2, r / 2, edge)
    }

    /** The middle of sector [c] on the screen. */
    fun middle(c: Cell) = (left + (c.x + HALF) * cell) to (top + (c.y + HALF) * cell)

    private fun sector(canvas: Canvas, s: Session, c: Cell, reach: Set<Cell>, flash: Boolean) {
        val x0 = left + c.x * cell
        val y0 = top + c.y * cell
        val pad = cell * PAD
        art.fill.color = if (c in reach) REACHABLE else SECTOR
        canvas.drawRoundRect(
            x0 + pad,
            y0 + pad,
            x0 + cell - pad,
            y0 + cell - pad,
            pad * 2,
            pad * 2,
            art.fill,
        )
        val (cx, cy) = middle(c)
        val place = s.here.places[c]
        val fleet = s.state.fleets.firstOrNull { it.at == c }
        when {
            c in s.here.clouds -> art.draw(canvas, Sprites.CLOUD, cx, cy, cell * ICON)
            place == Place.RESCUE -> {
                val palette = if (c in s.state.rescued) Sprites.BLOOMED else Sprites.PALETTE
                art.drawIn(canvas, art.bitmap(Sprites.STRANDED, palette), cx, cy, cell * ICON)
            }
            place == Place.BEACON -> {
                val palette = if (s.lit) Sprites.PALETTE else Sprites.DARK_LAMP
                art.drawIn(
                    canvas,
                    art.bitmap(Sprites.BEACON, palette),
                    cx,
                    cy,
                    cell * ICON * BEACON,
                )
            }
            place != null -> art.draw(canvas, Sprites.of(place), cx, cy, cell * ICON)
            else -> Unit
        }
        if (fleet != null) {
            val icon =
                when {
                    fleet.swarm -> Sprites.BUG
                    fleet.roams -> Sprites.DART
                    else -> Sprites.DRONE
                }
            art.draw(canvas, icon, cx, cy, cell * FLEET)
        }
        if (place == Place.HOME && s.state.attackers > 0 && flash) {
            edge.color = ALARM
            edge.strokeWidth = cell * RING
            canvas.drawRoundRect(
                x0 + pad,
                y0 + pad,
                x0 + cell - pad,
                y0 + cell - pad,
                pad * 2,
                pad * 2,
                edge,
            )
        }
    }

    /**
     * A bar under the grid, shrinking to the roaming fleets' next step (shown when there are any).
     */
    private fun countdown(canvas: Canvas, s: Session) {
        if (s.state.fleets.none { it.roams } || s.state.attackers > 0) return
        val k = s.countdown.toFloat() / Session.ROAM_TICKS
        val y = top + cell * Galaxy.ROWS + cell * GAP
        art.fill.color = BAR_BACK
        canvas.drawRect(left, y, left + cell * Galaxy.COLS, y + cell * BAR, art.fill)
        art.fill.color = BAR_COLOR
        canvas.drawRect(left, y, left + cell * Galaxy.COLS * k, y + cell * BAR, art.fill)
        art.draw(canvas, Sprites.DART, left - cell * DART_AT, y + cell * BAR / 2, cell * DART_W)
    }

    private companion object {
        const val LOW_FUEL = 0.3f
        const val HOME_GLOW = 0xFFD54F
        const val WAY_GLOW = 0x4DD0E1
        const val PULSE_SPEED = 0.08
        const val PULSE_LOW = 60
        const val PULSE_GROW = 0.08f
        const val OPAQUE = 255
        const val ALPHA = 24
        const val WIDE = 0.86f
        const val TALL = 0.74f
        const val TOP = 0.12f
        const val HALF = 0.5f
        const val PAD = 0.05f
        const val ICON = 0.62f
        const val BEACON = 0.7f
        const val FLEET = 0.5f
        const val SHIP_W = 0.32f
        const val SHIP_OFF = 0.28f
        const val RING = 0.06f
        const val GAP = 0.15f
        const val BAR = 0.08f
        const val DART_AT = 0.25f
        const val DART_W = 0.3f
        const val FLASH_TICKS = 20L
        const val SPACE = 0xFF05051A.toInt()
        const val SECTOR = 0x332196F3
        const val REACHABLE = 0x664DD0E1
        const val ALARM = 0xFFFF5252.toInt()
        const val BAR_BACK = 0x33FFFFFF
        const val BAR_COLOR = 0xFFE53935.toInt()
    }
}
