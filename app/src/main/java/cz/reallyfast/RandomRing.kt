package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator

private const val FILL_MS = 1100f
private const val HOLD_MS = 700f
private const val PAUSE_MS = 150f
private const val CYCLE_MS = (FILL_MS * 2f + HOLD_MS + PAUSE_MS)

/** Zpusoby plneni: z jednoho mista dokola, z jedne strany na druhou, tri casti z kraju do stredu. */
private const val MODE_AROUND = 0
private const val MODE_SIDES = 1
private const val MODE_THIRDS = 2

/**
 * Vypln tlacitka nahodneho stylu: kolecko se naplni od 0 do 100 %, chvili drzi a stejnou cestou zase zmizi. Kazde kolo
 * ma nahodny zpusob plneni, zacatek a smer; barva porad prechazi duhou. V onDraw se nic nealokuje.
 */
internal class RandomRingView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val random = java.util.Random()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** Za jak dlouho projde barva celou duhu. */
    private val hueMs = 2400L
    private val oval = RectF()
    private val hsv = floatArrayOf(0f, 0.85f, 1f)
    private var mode = MODE_AROUND
    private var start = -90f
    private var dir = 1f
    private var t = 0f

    private val animator = ValueAnimator.ofFloat(0f, CYCLE_MS).apply {
        duration = CYCLE_MS.toLong()
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationRepeat(animation: Animator) = shuffle()
        })
    }

    private fun shuffle() {
        mode = random.nextInt(3)
        start = random.nextInt(360).toFloat()
        dir = if (random.nextBoolean()) 1f else -1f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val ins = 3f * d
        oval.set(ins, ins, w - ins, h - ins)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        shuffle()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val q = when {
            t < FILL_MS -> t / FILL_MS
            t < FILL_MS + HOLD_MS -> 1f
            t < FILL_MS * 2f + HOLD_MS -> 1f - (t - FILL_MS - HOLD_MS) / FILL_MS
            else -> 0f
        }.coerceIn(0f, 1f)
        if (q <= 0f) return
        hsv[0] = (SystemClock.uptimeMillis() % hueMs) * 360f / hueMs
        paint.color = Color.HSVToColor(hsv)
        val f = q * q * (3f - 2f * q)
        when (mode) {
            MODE_AROUND -> canvas.drawArc(oval, start, dir * 360f * f, true, paint)
            // Dva oblouky z jednoho mista, sejdou se na protejsi strane.
            MODE_SIDES -> {
                canvas.drawArc(oval, start, 180f * f, true, paint)
                canvas.drawArc(oval, start, -180f * f, true, paint)
            }
            // Tri tretiny, kazda roste z obou svych kraju k sobe.
            else -> for (i in 0 until 3) {
                val from = start + i * 120f
                canvas.drawArc(oval, from, 60f * f, true, paint)
                canvas.drawArc(oval, from + 120f, -60f * f, true, paint)
            }
        }
    }
}
