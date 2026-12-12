package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.sin
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.GroundKind
import org.odclcslkrpb5k.spacewars.core.Mission
import org.odclcslkrpb5k.spacewars.core.Mode
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.Sprites
import org.odclcslkrpb5k.spacewars.core.Surface

/**
 * Where the camera is over a planet: how far the ground has streamed past ([time]), her ship's
 * height on the screen ([shipY], a share of it) and size ([shipScale]), its [pose], and how red the
 * sky pulses ([alarm], 0 calm).
 */
data class GroundView(
    val time: Float,
    val shipY: Float,
    val shipScale: Float,
    val pose: Pose,
    val alarm: Float = 0f,
    val alarmTick: Long = 0,
)

/**
 * Flying low over a planet: sky and stars above a horizon with mountains along it, the ground below
 * in bands with craters and rocks that stream towards her (her own planet green, a stranded planet
 * orange); raiders, friends and the depot come from the horizon and grow; her ship near the bottom.
 * Also the moments around it: refuelling at the depot, and blasting off (the ground slowing to a
 * stop, her ship climbing away into the sky; the sky pulsing red if she shot the depot).
 */
class GroundPainter(private val art: Art, private val ship: ShipPainter) {
    private val path = Path()

    /** In flight. */
    fun draw(canvas: Canvas, s: Surface) {
        val pose = Pose(s.tick, bank = s.bank)
        val blink = s.tick < s.guardUntil && (s.tick / BLINK) % 2 == 0L
        paint(canvas, s, GroundView(timeOf(s), SHIP_Y, if (blink) 0f else 1f, pose))
    }

    /** Docked: everything still, her ship's rockets idling, while the tank fills. */
    fun refuel(canvas: Canvas, m: Mode.Refuelling, now: Long) {
        paint(
            canvas,
            m.surface,
            GroundView(timeOf(m.surface), SHIP_Y, 1f, Pose(now, thrust = IDLE)),
        )
    }

    /**
     * Leaving: for [SLOW_TICKS] the ground slows to a stop; then her ship climbs into the sky,
     * shrinking into the distance, rockets roaring. With the alarm, the sky pulses red, faster and
     * fiercer until she is gone.
     */
    fun blastOff(canvas: Canvas, m: Mode.BlastOff, now: Long) {
        val age = (now - m.since).toFloat()
        val slowing = age.coerceAtMost(SLOW_TICKS)
        val perTick = Battle.DT * Surface.SPEED
        val time = timeOf(m.surface) + perTick * (slowing - slowing * slowing / (2 * SLOW_TICKS))
        val k = ((age - SLOW_TICKS) / (m.ticks - SLOW_TICKS)).coerceIn(0f, 1f)
        val climb = k * k
        val view =
            GroundView(
                time,
                shipY = SHIP_Y - (SHIP_Y - HORIZON) * climb,
                shipScale = 1f - GONE * climb,
                pose = Pose(now, thrust = 1f + ROAR * k),
                alarm = if (m.alarm) (age / Session.BLAST_TICKS).coerceAtMost(1f) else 0f,
                alarmTick = now - m.since,
            )
        paint(canvas, m.surface, view)
    }

    private fun paint(canvas: Canvas, s: Surface, view: GroundView) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val horizon = h * HORIZON
        val home = s.mission != Mission.RESCUE
        canvas.drawColor(SKY)
        art.stars(canvas, 0f, 0f)
        // The mountains stand on the ground's far edge.
        mountains(canvas, s.seed, w, screenY(1f, horizon, h), home)
        bands(canvas, view.time, w, h, home)
        craters(canvas, s.seed, view.time, w, h)
        things(canvas, s, w, h)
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
        // The red reaches down to the ground's far edge, behind the mountains.
        if (view.alarm > 0f) alarm(canvas, view, screenY(1f, horizon, h))
        if (view.shipScale > 0f) {
            val size = w * SHIP * view.shipScale
            // Seen from the horizon, where the ground runs to: from above, until she climbs to it.
            val pose = view.pose.copy(dx = s.x, dy = (view.shipY - HORIZON) * 2)
            ship.draw(canvas, w / 2 + s.x * w / 2, h * view.shipY, size, pose)
        }
    }

    /** A jagged line of mountains along the horizon, the same for the same planet. */
    private fun mountains(canvas: Canvas, seed: Long, w: Float, horizon: Float, home: Boolean) {
        path.reset()
        path.moveTo(0f, horizon)
        for (i in 0..PEAKS) {
            val x = w * i / PEAKS
            val tall = (PEAK_LOW + (1 - PEAK_LOW) * unit(seed, i)) * horizon * PEAK_HEIGHT
            path.lineTo(x - w / PEAKS / 2, horizon - tall * VALLEY)
            path.lineTo(x, horizon - tall)
        }
        path.lineTo(w, horizon)
        path.close()
        art.fill.color = if (home) MOUNTAIN_GREEN else MOUNTAIN_BROWN
        canvas.drawPath(path, art.fill)
    }

    /** Ground bands, closer ones wider, sliding towards her. */
    private fun bands(canvas: Canvas, time: Float, w: Float, h: Float, home: Boolean) {
        val horizon = h * HORIZON
        for (i in 0 until BANDS) {
            val d0 = 1f - ((i + time * BANDS) % BANDS) / BANDS
            val d1 = d0 - 1f / BANDS
            art.fill.color =
                if (i % 2 == 0) (if (home) GREEN_A else ORANGE_A)
                else (if (home) GREEN_B else ORANGE_B)
            val top = screenY(d0.coerceIn(0f, 1f), horizon, h)
            canvas.drawRect(0f, top, w, screenY(d1.coerceIn(0f, 1f), horizon, h), art.fill)
        }
    }

    /**
     * Craters (dark hollows with a light rim) and rocks scattered over the ground, coming towards
     * her and round again, the same for the same planet.
     */
    private fun craters(canvas: Canvas, seed: Long, time: Float, w: Float, h: Float) {
        val horizon = h * HORIZON
        val order =
            (0 until CRATERS).sortedBy { (unit(seed, it + PHASE) - time).mod(1f) }.reversed()
        for (i in order) {
            val d = (unit(seed, i + PHASE) - time).mod(1f)
            val k = scale(d)
            val x = w / 2 + (unit(seed, i + LANE) * 2 - 1) * SPREAD * w / 2 * k
            val y = screenY(d, horizon, h)
            val r = w * CRATER * k * (CRATER_SMALL + unit(seed, i + SIZE))
            if (i % ROCK_EVERY == 0) {
                art.fill.color = ROCK
                canvas.drawRect(x - r / 2, y - r * ROCK_TALL, x + r / 2, y, art.fill)
            } else {
                art.fill.color = RIM
                canvas.drawOval(x - r, y - r * FLAT, x + r, y + r * FLAT, art.fill)
                art.fill.color = HOLLOW
                val inner = r * HOLLOW_SHARE
                canvas.drawOval(
                    x - inner,
                    y - inner * FLAT + r * DIP,
                    x + inner,
                    y + r * FLAT,
                    art.fill,
                )
            }
        }
    }

    /** Raiders, friends and the depot, farthest first. */
    private fun things(canvas: Canvas, s: Surface, w: Float, h: Float) {
        val horizon = h * HORIZON
        for (t in s.things.filter { it.here }.sortedByDescending { it.at(s.tick).z }) {
            val p = t.at(s.tick)
            if (p.z !in 0f..1f) continue
            val k = scale(p.z)
            val size = w * THING * k * if (t.kind == GroundKind.DOCK) DOCK else 1f
            val x = w / 2 + p.x * w / 2 * k
            art.draw(canvas, Sprites.of(t.kind), x, screenY(p.z, horizon, h) - size / 2, size)
        }
    }

    /** The depot shot: the sky pulses red, quicker and stronger as [GroundView.alarm] grows. */
    private fun alarm(canvas: Canvas, view: GroundView, groundTop: Float) {
        val a = view.alarm.coerceIn(0f, 1f)
        val seconds = view.alarmTick * Battle.DT
        // The pulse quickens: its phase grows with the square of the time.
        val beat = (sin(2 * PI * (PULSE * seconds + PULSE_GAIN * seconds * seconds)) + 1) / 2
        val strength = a * (PULSE_FLOOR + (1 - PULSE_FLOOR) * beat.toFloat())
        art.fill.color = ((strength * OPAQUE).toInt() shl ALPHA) or RED
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), groundTop, art.fill)
        art.fill.color = ((strength * OPAQUE * GROUND_RED).toInt() shl ALPHA) or RED
        canvas.drawRect(0f, groundTop, canvas.width.toFloat(), canvas.height.toFloat(), art.fill)
    }

    private companion object {
        fun timeOf(s: Surface) = s.tick * Battle.DT * Surface.SPEED

        /**
         * How far down the screen a thing at distance [d] ahead is: the horizon at 1, the bottom
         * at 0.
         */
        fun screenY(d: Float, horizon: Float, h: Float) = horizon + (h - horizon) * scale(d)

        fun scale(d: Float) = 1f / (1f + d * DEPTH)

        /** A number in 0..1 for [i] on the planet of [seed], the same every time. */
        fun unit(seed: Long, i: Int): Float {
            var x = seed xor (i * MIX_A)
            x = (x xor (x ushr SHIFT)) * MIX_B
            x = x xor (x ushr SHIFT)
            return (x and MASK).toFloat() / MASK
        }

        const val DEPTH = 5f
        const val HORIZON = 0.38f
        const val BANDS = 12
        const val THING = 0.12f
        const val DOCK = 1.8f
        const val SHIP = 0.14f
        const val SHIP_Y = 0.9f
        const val BOLT = 0.012f
        const val BLINK = 6L
        const val IDLE = 0.4f
        const val SLOW_TICKS = 30f
        const val GONE = 0.92f
        const val ROAR = 1.5f
        const val PEAKS = 9
        const val PEAK_LOW = 0.3f
        const val PEAK_HEIGHT = 0.18f
        const val VALLEY = 0.35f
        const val CRATERS = 14
        const val PHASE = 100
        const val LANE = 200
        const val SIZE = 300
        const val SPREAD = 1.6f
        const val CRATER = 0.05f
        const val CRATER_SMALL = 0.5f
        const val ROCK_EVERY = 4
        const val ROCK_TALL = 0.8f
        const val FLAT = 0.3f
        const val HOLLOW_SHARE = 0.75f
        const val DIP = 0.05f
        const val PULSE = 1.2
        const val PULSE_GAIN = 1.0
        const val PULSE_FLOOR = 0.25f
        const val GROUND_RED = 0.35f
        const val OPAQUE = 230
        const val ALPHA = 24
        const val RED = 0xE53935
        const val MIX_A = -0x61C8864680B583EBL
        const val MIX_B = -0x40A7B892E31B1A47L
        const val SHIFT = 31
        const val MASK = 0xFFFFL
        const val SKY = 0xFF0B1033.toInt()
        const val GREEN_A = 0xFF2E7D32.toInt()
        const val GREEN_B = 0xFF388E3C.toInt()
        const val ORANGE_A = 0xFFE65100.toInt()
        const val ORANGE_B = 0xFFEF6C00.toInt()
        const val MOUNTAIN_GREEN = 0xFF1B4D2A.toInt()
        const val MOUNTAIN_BROWN = 0xFF6D3A12.toInt()
        const val RIM = 0x33FFFFFF
        const val HOLLOW = 0x55000000
        const val ROCK = 0xFF5D4037.toInt()
        const val MINE = 0xFF80DEEA.toInt()
        const val THEIRS = 0xFFFF7043.toInt()
    }
}
