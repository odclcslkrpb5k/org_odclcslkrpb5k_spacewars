package org.odclcslkrpb5k.spacewars

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.odclcslkrpb5k.spacewars.core.Sprite
import org.odclcslkrpb5k.spacewars.core.Sprites

/**
 * Pixel art for the screens: each sprite turned into a bitmap once (in a palette), drawn scaled
 * without smoothing so it stays crisp. Also the shared text and the starfield. Main thread or the
 * render thread only.
 */
class Art {
    private val crisp = Paint().apply { isFilterBitmap = false }
    private val rect = RectF()
    private val cache = mutableMapOf<Pair<Sprite, Map<Char, Int>>, Bitmap>()

    val fill = Paint()
    val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            isFakeBoldText = true
            setShadowLayer(SHADOW, 0f, 0f, Color.BLACK)
        }

    fun bitmap(sprite: Sprite, palette: Map<Char, Int> = Sprites.PALETTE): Bitmap =
        cache.getOrPut(sprite to palette) {
            Bitmap.createBitmap(
                sprite.pixels(palette),
                sprite.width,
                sprite.height,
                Bitmap.Config.ARGB_8888,
            )
        }

    /** [sprite] [width] pixels wide, keeping its shape, centred on ([cx], [cy]). */
    fun draw(canvas: Canvas, sprite: Sprite, cx: Float, cy: Float, width: Float) {
        drawIn(canvas, bitmap(sprite), cx, cy, width)
    }

    /** As [draw], in another [palette] (the beacon's dark lamp). */
    fun drawIn(canvas: Canvas, b: Bitmap, cx: Float, cy: Float, width: Float) {
        val h = width * b.height / b.width
        rect.set(cx - width / 2, cy - h / 2, cx + width / 2, cy + h / 2)
        canvas.drawBitmap(b, null, rect, crisp)
    }

    /**
     * A starfield that streams out from the middle (the ship flying on): [count] stars, each the
     * same every frame for the same [time] in seconds.
     */
    fun stars(canvas: Canvas, time: Float, speed: Float) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        fill.color = STAR
        for (i in 0 until STARS) {
            // Each star's direction and starting depth from a scrambled number of its own, so they
            // scatter rather than line up.
            val angle = scatter(i, 1) * 2 * Math.PI
            val depth = ((scatter(i, 2) + time * speed) % 1f)
            val r = depth * depth * w * REACH
            val x = w / 2 + kotlin.math.cos(angle).toFloat() * r
            val y = h / 2 + kotlin.math.sin(angle).toFloat() * r
            val size = 1f + depth * STAR_SIZE
            canvas.drawRect(x, y, x + size, y + size, fill)
        }
    }

    /** A number in 0..1 for star [i], the same every time, scrambled ([salt] for another). */
    private fun scatter(i: Int, salt: Int): Float {
        var h = i * MIX_A + salt * MIX_B
        h = h xor (h ushr SHIFT)
        h *= MIX_C
        h = h xor (h ushr SHIFT)
        return (h and MASK) / MASK.toFloat()
    }

    private companion object {
        const val SHADOW = 6f
        const val STAR = 0xFFE0E0FF.toInt()
        const val STARS = 90
        const val MIX_A = 0x45D9F3B
        const val MIX_B = 0x2C1B3C6D
        const val MIX_C = 0x297A2D39
        const val SHIFT = 16
        const val MASK = 0xFFFF
        const val REACH = 0.75f
        const val STAR_SIZE = 4f
    }
}
