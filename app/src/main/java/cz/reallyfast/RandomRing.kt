package cz.reallyfast

import android.annotation.SuppressLint
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import kotlin.math.hypot

private const val FILL_MS = 1100f
private const val HOLD_MS = 700f
private const val PAUSE_MS = 150f
private const val CYCLE_MS = (FILL_MS * 2f + HOLD_MS + PAUSE_MS)

/** Zpusoby plneni: z jednoho mista dokola, dvema smery z jednoho mista, 2 az 5 kusu z kraju do stredu, ze strany na stranu. */
private const val MODE_AROUND = 0
private const val MODE_SIDES = 1
private const val MODE_PARTS = 2
private const val MODES = 4

/**
 * Vypln tlacitka nahodneho stylu: kolecko se naplni od 0 do 100 %, chvili drzi a stejnou cestou zase zmizi. Kazde kolo
 * ma nahodny zpusob plneni, zacatek a smer; barva porad prechazi duhou. V onDraw se nic nealokuje.
 * S polomerem rohu `corner` (px) vyplnuje misto kolecka zaobleny obdelnik.
 */
@SuppressLint("ViewConstructor")
internal class RandomRingView(context: Context, private val corner: Float = 0f) : View(context) {
    private val d = resources.displayMetrics.density
    private val random = java.util.Random()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** Za jak dlouho projde barva celou duhu. */
    private val hueMs = 2400L
    private val oval = RectF()
    /** Plocha, ke ktere se vztahuje plneni ze strany na stranu. */
    private val box = RectF()
    private val hsv = floatArrayOf(0f, 0.85f, 1f)
    private var mode = MODE_AROUND
    private var start = -90f
    private var dir = 1f
    private var parts = 3
    /** Odkud se plni vodorovne / svisle: 0 zleva, 1 zprava, 2 shora, 3 zdola. */
    private var from = 0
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
        mode = random.nextInt(MODES)
        parts = 2 + random.nextInt(4)
        from = random.nextInt(4)
        start = random.nextInt(360).toFloat()
        dir = if (random.nextBoolean()) 1f else -1f
    }

    init {
        if (corner > 0f) {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, corner)
            }
            clipToOutline = true
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (corner > 0f) {
            // Kruh opsany obdelniku: vysece zaplni i rohy a zbytek orizne obrys pohledu.
            box.set(0f, 0f, w.toFloat(), h.toFloat())
            val r = hypot(w / 2f, h / 2f)
            oval.set(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r)
        } else {
            val ins = 3f * d
            oval.set(ins, ins, w - ins, h - ins)
            box.set(oval)
        }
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
            // Nekolik dilu, kazdy roste z obou svych kraju k sobe.
            MODE_PARTS -> {
                val size = 360f / parts
                for (i in 0 until parts) {
                    val at = start + i * size
                    canvas.drawArc(oval, at, size / 2f * f, true, paint)
                    canvas.drawArc(oval, at + size, -size / 2f * f, true, paint)
                }
            }
            // Zbyvajici zpusob: z jedne strany na protejsi.
            else -> {
                val w = box.width() * f
                val h = box.height() * f
                canvas.save()
                when (from) {
                    0 -> canvas.clipRect(box.left, box.top, box.left + w, box.bottom)
                    1 -> canvas.clipRect(box.right - w, box.top, box.right, box.bottom)
                    2 -> canvas.clipRect(box.left, box.top, box.right, box.top + h)
                    else -> canvas.clipRect(box.left, box.bottom - h, box.right, box.bottom)
                }
                canvas.drawOval(oval, paint)
                canvas.restore()
            }
        }
    }
}
