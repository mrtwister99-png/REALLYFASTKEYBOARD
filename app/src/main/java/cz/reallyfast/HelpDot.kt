package cz.reallyfast

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min

private const val RING_RED = 0xFFFF3B30.toInt()
private const val RING_ORANGE = 0xFFFF9500.toInt()

/** Jeden nadech obrysu (cervena -> oranzova -> cervena). */
private const val PULSE_MS = 5000L
private const val FRAME_MS = 50L

/** Zhasnuty otaznik: sedocervena, na ktere je vyriznuty znak jeste videt. */
private const val UNLIT = 0xFF77636A.toInt()

/**
 * Kulaty otaznik: zluta vypln, znak vyriznuty (prosvita pozadi) a obrys, ktery velmi pomalu prechazi z cervene do
 * oranzove. Zhasnuty (`lit` = false) je sedy a stoji. Kresleni nealokuje.
 */
internal class HelpDot(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = HELP_YELLOW }
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    var lit = true
        set(value) {
            field = value
            fill.color = if (value) HELP_YELLOW else UNLIT
            invalidate()
        }

    init {
        // Vyriznuty znak potrebuje vlastni vrstvu, jinak by CLEAR smazal i to pod tlacitkem.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val stroke = maxOf(1.5f * d, size * 0.06f)
        val r = size / 2f - stroke / 2f
        canvas.drawCircle(cx, cy, r, fill)
        hole.textSize = size * 0.66f
        canvas.drawText("?", cx, cy - (hole.ascent() + hole.descent()) / 2f, hole)
        val moving = lit && RustBridge.settings.animations
        val phase = if (moving) (SystemClock.uptimeMillis() % PULSE_MS) / PULSE_MS.toFloat() else 0.5f
        ring.strokeWidth = stroke
        ring.color = if (lit) Theme.blend(RING_RED, RING_ORANGE, 0.5f - 0.5f * cos(phase * 2f * PI.toFloat())) else AppColors.RAISED
        canvas.drawCircle(cx, cy, r, ring)
        if (moving) postInvalidateDelayed(FRAME_MS)
    }
}
