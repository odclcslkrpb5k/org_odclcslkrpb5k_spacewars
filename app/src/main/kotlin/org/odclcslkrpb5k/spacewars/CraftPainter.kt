package org.odclcslkrpb5k.spacewars

import android.graphics.Canvas
import kotlin.math.cos
import kotlin.math.sin
import org.odclcslkrpb5k.spacewars.core.Battle
import org.odclcslkrpb5k.spacewars.core.Craft
import org.odclcslkrpb5k.spacewars.core.CraftKind
import org.odclcslkrpb5k.spacewars.core.EnemyModels
import org.odclcslkrpb5k.spacewars.core.Voxels

/**
 * The robots' craft and the bugs, drawn from their models of cubes ([EnemyModels]): turned to how
 * the camera sees each where it is, tipped forward a little more so their tops show; saucers
 * spinning, darts rocking as they weave, a hit carrier wobbling; and chunks flying off a craft for
 * a moment after each hit that did not pop it, so she knows her shot landed.
 */
class CraftPainter(private val art: Art, private val cubes: VoxelPainter) {
    private val widths = CraftKind.entries.associateWith { Voxels.width(EnemyModels.of(it, 0)) }

    /** Craft [c] at [tick], drawn at [at]. */
    fun draw(canvas: Canvas, c: Craft, tick: Long, at: Spot) {
        val age = (tick - c.born) * Battle.DT
        val turn =
            when (c.kind) {
                CraftKind.DRONE,
                CraftKind.MINION -> age * SPIN
                CraftKind.DART,
                CraftKind.CARRIER,
                CraftKind.BUG -> 0f
            }
        val roll =
            when (c.kind) {
                CraftKind.DART -> sin(age * ROCK_SPEED) * ROCK
                CraftKind.CARRIER -> c.jiggle(tick) * WOBBLE
                CraftKind.DRONE,
                CraftKind.MINION,
                CraftKind.BUG -> 0f
            }
        val base = Voxels.viewFrom(at.dx, at.dy, roll)
        // Saucers tipped less: tipped as far as the others, they read as round blobs.
        val tip = if (c.kind == CraftKind.DRONE || c.kind == CraftKind.MINION) SAUCER_TIP else TIP
        val view = base.copy(yaw = base.yaw + turn, pitch = base.pitch + tip)
        val placed = Voxels.place(EnemyModels.of(c, tick), view)
        cubes.draw(canvas, placed, at.x, at.y, at.width / widths.getValue(c.kind))
        chunks(canvas, c, tick, at)
    }

    /**
     * The carrier blowing up, [age] ticks after: a white flash, a ring of fire spreading, and its
     * own cubes flying apart, tumbling and fading, over [EXPLODE_TICKS].
     */
    fun explode(canvas: Canvas, age: Long, at: Spot) {
        if (age !in 0 until EXPLODE_TICKS) return
        val k = age.toFloat() / EXPLODE_TICKS
        // The flash: the whole view lit white for a moment, fading fast.
        if (age < FLASH_TICKS) {
            art.fill.color =
                (((1 - age.toFloat() / FLASH_TICKS) * FLASH).toInt() shl ALPHA) or WHITE
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), art.fill)
        }
        // Two rings of fire, the second a little behind.
        for (ring in 0 until RINGS) {
            val rk = (k * RING_SPEED - ring * RING_GAP).coerceIn(0f, 1f)
            if (rk <= 0f || rk >= 1f) continue
            art.fill.color =
                (((1 - rk) * OPAQUE).toInt() shl ALPHA) or if (ring == 0) FIRE else EMBER
            val r = rk * at.width * RING_REACH
            for (i in 0 until RING_BITS) {
                val a = i * 2 * Math.PI / RING_BITS
                val x = at.x + (cos(a) * r).toFloat()
                val y = at.y + (sin(a) * r * RING_FLAT).toFloat()
                val s = at.width * RING_BIT * (1 - rk)
                canvas.drawRect(x - s, y - s, x + s, y + s, art.fill)
            }
        }
        // Its cubes, each flying out from where it was, faster the farther out it sat.
        val model = EnemyModels.CARRIER
        val u = at.width / widths.getValue(CraftKind.CARRIER)
        val spread = 1f + k * BLAST * (1 + k)
        val fade = ((1 - k) * OPAQUE).toInt() shl ALPHA
        for ((i, v) in model.withIndex()) {
            if (i % PIECE_EVERY != 0) continue
            val spin = k * TUMBLE * (if (i % 2 == 0) 1 else -1)
            val x = at.x + (v.x * cos(spin) - v.z * sin(spin)) * u * spread
            val y = at.y - (v.y + v.z * sin(spin)) * u * spread + k * k * at.width * CHUNK_FALL
            art.fill.color =
                fade or (org.odclcslkrpb5k.spacewars.core.Sprites.PALETTE.getValue(v.color) and RGB)
            val s = u * PIECE * (1 - k / 2)
            canvas.drawRect(x - s, y - s, x + s, y + s, art.fill)
        }
    }

    /** Chunks flying out from each recent hit, fading as they go. */
    private fun chunks(canvas: Canvas, c: Craft, tick: Long, at: Spot) {
        for ((n, hit) in c.hitTicks.withIndex()) {
            val d = tick - hit
            if (d !in 0 until CHUNK_TICKS) continue
            val k = d.toFloat() / CHUNK_TICKS
            art.fill.color = (((1 - k) * OPAQUE).toInt() shl ALPHA) or CHUNK
            for (i in 0 until CHUNKS) {
                val a = (i + n * HALF_TURN) * 2 * Math.PI / CHUNKS
                val r = k * at.width * CHUNK_REACH
                val x = at.x + (cos(a) * r).toFloat()
                // Chunks arc a little, falling as they fly.
                val y = at.y + (sin(a) * r).toFloat() + k * k * at.width * CHUNK_FALL
                val s = at.width * CHUNK_SIZE
                canvas.drawRect(x - s, y - s, x + s, y + s, art.fill)
            }
        }
    }

    private companion object {
        const val SPIN = 1.2f
        const val ROCK_SPEED = 1.3f
        const val ROCK = 0.4f
        const val WOBBLE = 6f
        const val TIP = 0.6f
        const val SAUCER_TIP = 0.2f
        const val CHUNK_TICKS = 36L
        const val CHUNKS = 7
        const val HALF_TURN = 0.5
        const val CHUNK_REACH = 0.8f
        const val CHUNK_FALL = 0.4f
        const val CHUNK_SIZE = 0.035f
        const val OPAQUE = 255
        const val ALPHA = 24
        const val CHUNK = 0xB39DDB

        /** The carrier's explosion: how long, its flash, rings and flying cubes. */
        const val EXPLODE_TICKS = 90L
        const val FLASH_TICKS = 10L
        const val FLASH = 200
        const val WHITE = 0xFFFFFF
        const val RINGS = 2
        const val RING_SPEED = 1.6f
        const val RING_GAP = 0.25f
        const val RING_REACH = 2.2f
        const val RING_FLAT = 0.6
        const val RING_BITS = 28
        const val RING_BIT = 0.03f
        const val FIRE = 0xFFB300
        const val EMBER = 0xFF5722
        const val BLAST = 3f
        const val TUMBLE = 4f
        const val PIECE_EVERY = 2
        const val PIECE = 0.9f
        const val RGB = 0xFFFFFF
    }
}

/** Where a craft is drawn: its middle ([x], [y]), [width] across, and ([dx], [dy]) off-centre. */
data class Spot(val x: Float, val y: Float, val width: Float, val dx: Float, val dy: Float)
