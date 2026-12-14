package org.odclcslkrpb5k.spacewars

import android.content.Context
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import org.odclcslkrpb5k.spacewars.adapters.Speaker
import org.odclcslkrpb5k.spacewars.adapters.TiltSensor
import org.odclcslkrpb5k.spacewars.core.FlightInput
import org.odclcslkrpb5k.spacewars.core.Happened
import org.odclcslkrpb5k.spacewars.core.Mode
import org.odclcslkrpb5k.spacewars.core.Sensitivity
import org.odclcslkrpb5k.spacewars.core.Session
import org.odclcslkrpb5k.spacewars.core.Tilt
import org.odclcslkrpb5k.spacewars.core.Tones

/**
 * The game's screen. Each display frame (Choreographer) runs as many fixed ticks as the time since
 * the last frame holds, then draws once. The game is a core [Session]: it lives there, never in a
 * copy here.
 *
 * On the map a tap on a sector jumps there. In flight, tilt steers: level is however she holds the
 * tablet when a jump begins, and a tap in the top-left corner sets level again; a finger held on
 * the left or right [ZONE] of the screen fires that side's cannon.
 */
class GameView(context: Context) :
    SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {
    private val art = Art()
    private val map = MapPainter(art)
    private val cubes = VoxelPainter(art)
    private val ship = ShipPainter(cubes)
    private val space = SpacePainter(art, ship, CraftPainter(art, cubes))
    private val ground = GroundPainter(art, ship)
    private val hud = Hud(art)
    private val tow = TowPainter(art, cubes, ship)
    private val hintPainter = HintPainter(art, map)
    private val speaker = Speaker()
    private var surface = false
    private var running = false
    private var lastNanos = 0L
    private var owed = 0L
    private var level = 0f to 0f
    private var wasFlying = false
    private val fingers = mutableMapOf<Int, Float>()

    /** The tablet's tilt; set before the view is resumed (without it, steering stays level). */
    var tilt: TiltSensor? = null

    /** How much tilt steers fully; the map's button changes it, and [onSensitivity] hears. */
    var sensitivity: Sensitivity = Sensitivity.NORMAL
    var onSensitivity: (Sensitivity) -> Unit = {}

    /** The game being played; set before the view is resumed. */
    var session: Session? = null

    /**
     * The best score so far, raised as she passes it; [bestBefore] is the best before this game.
     */
    var best: Int = 0
    var bestBefore: Int = 0

    init {
        holder.addCallback(this)
    }

    fun resume() {
        running = true
        lastNanos = 0L
        if (surface) schedule()
    }

    fun pause() {
        running = false
        fingers.clear()
        Choreographer.getInstance().removeFrameCallback(this)
    }

    private fun schedule() {
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surface = true
        if (running) schedule()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        map.layout(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surface = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    /** Gravity in the screen's axes, for the way the screen is turned now. */
    private fun gravity() = Tilt.screen(tilt?.gx ?: 0f, tilt?.gy ?: 0f, display?.rotation ?: 0)

    private fun input(): FlightInput {
        val (sx, sy) = Tilt.steer(gravity(), level, sensitivity)
        val w = width.toFloat()
        val left = fingers.values.any { it < w * ZONE }
        val right = fingers.values.any { it > w * (1 - ZONE) }
        return FlightInput(sx, sy, fireLeft = left, fireRight = right)
    }

    override fun doFrame(frameTimeNanos: Long) {
        val s = session
        if (!running || !surface || s == null) return
        val elapsed = if (lastNanos == 0L) 0L else frameTimeNanos - lastNanos
        lastNanos = frameTimeNanos
        owed = (owed + elapsed).coerceAtMost(MAX_OWED_NANOS)
        while (owed >= TICK_NANOS) {
            owed -= TICK_NANOS
            tick(s)
        }
        if (s.liveScore > best) best = s.liveScore
        val canvas = holder.lockHardwareCanvas()
        if (canvas != null) {
            paint(canvas, s)
            holder.unlockCanvasAndPost(canvas)
        }
        schedule()
    }

    /** One tick; a jump beginning a flight sets level to however she holds the tablet now. */
    private fun tick(s: Session) {
        val m = s.mode
        val flying = m is Mode.Jumping || m is Mode.Fighting || m is Mode.Landing
        if (flying && !wasFlying) level = gravity()
        wasFlying = flying
        s.step(input()) { sound(it) }
    }

    private fun paint(canvas: android.graphics.Canvas, s: Session) {
        val energy =
            when (val m = s.mode) {
                Mode.Map ->
                    null.also {
                        map.draw(canvas, s)
                        hud.sensitivity(canvas, sensitivity)
                    }
                is Mode.Jumping -> null.also { space.jump(canvas, m.warp) }
                is Mode.Fighting -> m.battle.energy.also { space.battle(canvas, m.battle) }
                is Mode.Landing -> m.surface.energy.also { ground.draw(canvas, m.surface) }
                is Mode.Cheering -> null.also { space.cheer(canvas, m.battle, s.tick - m.since) }
                is Mode.Refuelling ->
                    null.also {
                        ground.refuel(canvas, m, s.tick)
                        hud.refuel(canvas, s)
                    }
                is Mode.BlastOff -> null.also { ground.blastOff(canvas, m, s.tick) }
                is Mode.Towed -> null.also { tow.draw(canvas, s.tick, m) }
                is Mode.Lit -> null.also { hud.lit(canvas, s) }
            }
        hud.draw(canvas, s, Best(best, beaten = s.liveScore > bestBefore), energy)
        hintPainter.draw(canvas, s)
    }

    private fun sound(h: Happened) {
        val tone =
            when (h) {
                Happened.WARPING -> Tones.WARP
                Happened.JUMPED -> Tones.SLOW
                Happened.ARRIVED -> null
                Happened.POPPED -> Tones.POP
                Happened.HURT -> Tones.HURT
                Happened.PICKED -> Tones.PICK
                Happened.DOCKED -> Tones.DOCK
                Happened.ALARM -> Tones.ALARM
                Happened.WON -> Tones.WON
                Happened.TOWED -> Tones.TRUCK
                Happened.LIT -> Tones.LIT
                Happened.FIRED -> Tones.FIRE
                Happened.REFUELLED -> Tones.FULL
                Happened.DEPOT_HIT -> Tones.SIREN
                Happened.DEPOT_OUT -> Tones.CLOSED
                Happened.BLASTED -> Tones.LIFT
                Happened.LAUNCHED -> Tones.LAUNCH
                Happened.CLANK -> Tones.CLANK
                Happened.BOOM -> Tones.BOOM
                Happened.WILD -> Tones.WILD
                Happened.ENEMY_FIRED -> Tones.ENEMY_FIRE
                Happened.WRECKED -> Tones.WRECK
                Happened.STALLED -> Tones.STALL
                Happened.GATE -> Tones.GATE
                Happened.ROAMED -> Tones.ROAM
                Happened.INFESTED -> Tones.INFEST
                Happened.GLUG -> Tones.GLUG
            }
        tone?.let(speaker::play)
    }

    /** She was away [minutes] (the game paused): bugs may have spread meanwhile. */
    fun returned(minutes: Long) {
        session?.infest(minutes) { sound(it) }
    }

    /** The view is gone for good: its sounds are let go. */
    fun release() = speaker.release()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val s = session ?: return true
        val i = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(i)
                val y = event.getY(i)
                if (x < width * CORNER && y < height * CORNER && s.mode !is Mode.Map)
                    level = gravity()
                else fingers[event.getPointerId(i)] = x
            }
            MotionEvent.ACTION_MOVE ->
                for (p in 0 until event.pointerCount) {
                    if (event.getPointerId(p) in fingers)
                        fingers[event.getPointerId(p)] = event.getX(p)
                }
            MotionEvent.ACTION_POINTER_UP -> fingers.remove(event.getPointerId(i))
            MotionEvent.ACTION_UP -> {
                fingers.clear()
                performClick()
                if (s.mode == Mode.Map) mapTap(s, event, i)
            }
            MotionEvent.ACTION_CANCEL -> fingers.clear()
            else -> Unit
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /**
     * On the map: a tap on the sensitivity button changes the setting, and holding it
     * [RESET_MILLIS] (a parent, for a new player) forgets the hints she has learned; a tap on a
     * sector jumps there.
     */
    private fun mapTap(s: Session, event: MotionEvent, i: Int) {
        val x = event.getX(i)
        val y = event.getY(i)
        if (!hud.onSensitivity(x, y, width.toFloat(), height.toFloat())) {
            map.cellAt(x, y)?.let(s::tap)
            return
        }
        if (event.eventTime - event.downTime >= RESET_MILLIS) {
            s.hints.reset()
            speaker.play(Tones.GATE)
        } else {
            sensitivity = sensitivity.next()
            speaker.play(Tones.PICK)
        }
        onSensitivity(sensitivity)
    }

    companion object {
        /** The share of the screen's width at each side where a held finger fires. */
        const val ZONE: Float = 0.25f

        /** The share of each side of the top-left corner where a tap sets level again. */
        const val CORNER: Float = 0.12f

        /** How long a parent holds the sensitivity button to reset the hints. */
        const val RESET_MILLIS: Long = 3_000L
        private const val NANOS_PER_SECOND = 1e9
        private const val TICK_NANOS = (NANOS_PER_SECOND / 60).toLong()
        private const val MAX_OWED_NANOS = TICK_NANOS * 6
    }
}
