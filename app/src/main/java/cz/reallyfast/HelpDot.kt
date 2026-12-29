package cz.reallyfast

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val RING_RED = 0xFFFF3B30.toInt()
private const val RING_ORANGE = 0xFFFF9500.toInt()

/** Jeden nadech obrysu (cervena -> oranzova -> cervena). */
private const val PULSE_MS = 5000L
private const val FRAME_MS = 50L

/** Zhasnuty otaznik: sedocervena, na ktere je vyriznuty znak jeste videt. */
private const val UNLIT = 0xFF77636A.toInt()

/**
 * Kulaty otaznik: zluta vypln, znak vyriznuty (prosvita pozadi) a obrys, ktery velmi pomalu prechazi z cervene do
 * oranzove. Zhasnuty (`lit` = false) je sedy a stoji; na obrazovce se rozsveci bliknutim a povyskocenim spolu se zalozkou. Kresleni nealokuje.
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
            if (field == value) return
            field = value
            animator.cancel()
            powerFrom = power
            if (isShown && RustBridge.settings.animations) animator.start() else glow(1f)
        }

    /** Jak moc prave sviti (0 zhasnuty .. 1 plne) a odkud bezici zmena vysla. */
    private var power = 1f
    private var powerFrom = 1f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SmokeLayout.SWITCH_MS
        interpolator = LinearInterpolator()
        addUpdateListener { glow(it.animatedFraction) }
    }

    /** Prave spustena zmena pokracuje, jako by bezela uz `ms` (zacala na predchozi obrazovce). */
    fun resume(ms: Long) {
        if (animator.isRunning) animator.currentPlayTime = ms.coerceIn(0L, SmokeLayout.SWITCH_MS)
    }

    private fun glow(run: Float) {
        power = if (lit) max(SmokeLayout.neonOff(powerFrom, run), SmokeLayout.neonOn(run)) else SmokeLayout.neonOff(powerFrom, run)
        val pop = if (lit) 1f + 0.2f * sin(((run - 0.45f) / 0.55f).coerceIn(0f, 1f) * PI.toFloat()) else 1f
        scaleX = pop
        scaleY = pop
        fill.color = Theme.blend(UNLIT, HELP_YELLOW, power)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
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
        ring.color = Theme.blend(AppColors.RAISED, Theme.blend(RING_RED, RING_ORANGE, 0.5f - 0.5f * cos(phase * 2f * PI.toFloat())), power)
        canvas.drawCircle(cx, cy, r, ring)
        if (moving) postInvalidateDelayed(FRAME_MS)
    }
}
