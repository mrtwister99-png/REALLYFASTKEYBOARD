package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Zalozky ve vice radach v jednom spolecnem bloku; vybrana sviti jako neonova trubice. Pri prepnuti stara zhasne
 * a nova se s kratkym bliknutim rozsviti. Popisky jsou potomci, kresli se nad zari. onDraw nealokuje.
 */
@SuppressLint("ViewConstructor")
class NeonTabs(context: Context, count: Int) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val tabs = ArrayList<TextView>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    /** Jak moc zalozka sviti (0 zhasnuta .. 1 plne) a odkud bezici prepnuti vyslo. */
    private val level = FloatArray(count)
    private val from = FloatArray(count)
    private var chosen = -1
    private var block = 0
    private var edge = 0
    private var glow = 0
    private var hot = 0
    private var offText = 0
    private var onText = 0

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SWITCH_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
            val run = it.animatedFraction
            for (i in level.indices) {
                level[i] = if (i == chosen) from[i] + (1f - from[i]) * strike(run) else from[i] * (1f - run / 0.4f).coerceAtLeast(0f)
            }
            apply()
        }
    }

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        val pad = (PAD_DP * d).toInt()
        setPadding(pad, pad, pad, pad)
    }

    /** Zaregistruje popisek; pridat do rady (potomka tohoto pohledu) ho musi volajici. */
    fun register(p: TextView) {
        tabs.add(p)
    }

    /** Barva bloku, jeho obrysu, neonu a zhasnuteho popisku. */
    fun colors(block: Int, edge: Int, glow: Int, off: Int) {
        this.block = block
        this.edge = edge
        this.glow = glow and 0x00FFFFFF
        hot = Theme.blend(glow, WHITE, 0.65f) and 0x00FFFFFF
        offText = off
        onText = Theme.blend(glow, WHITE, 0.45f)
        apply()
    }

    fun select(i: Int) {
        if (i == chosen) return
        animator.cancel()
        val first = chosen < 0
        chosen = i
        for ((j, p) in tabs.withIndex()) p.isSelected = j == i
        if (!first && width > 0 && isShown && RustBridge.settings.animations) {
            level.copyInto(from)
            animator.start()
        } else {
            for (j in level.indices) level[j] = if (j == i) 1f else 0f
            apply()
        }
    }

    /** Rozsviceni trubice: dve kratka bliknuti a pak plynuly nabeh. */
    private fun strike(run: Float): Float = when {
        run < 0.14f -> 0.75f * run / 0.14f
        run < 0.24f -> 0.18f
        run < 0.38f -> 0.9f
        run < 0.46f -> 0.35f
        else -> 0.35f + 0.65f * ((run - 0.46f) / 0.4f).coerceAtMost(1f)
    }

    private fun apply() {
        for ((i, p) in tabs.withIndex()) {
            val v = level[i].coerceIn(0f, 1f)
            p.setTextColor(Theme.blend(offText, onText, v))
            if (v > 0f) p.setShadowLayer(9f * d * v, 0f, 0f, alpha(glow, 0.9f * v)) else if (p.shadowRadius > 0f) p.setShadowLayer(0f, 0f, 0f, 0)
        }
        invalidate()
    }

    private fun alpha(rgb: Int, a: Float) = rgb or ((255f * a).toInt().coerceIn(0, 255) shl 24)

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
    }

    override fun onDraw(canvas: Canvas) {
        val line = maxOf(1f, d)
        rect.set(line / 2f, line / 2f, width - line / 2f, height - line / 2f)
        val round = BLOCK_DP * d
        paint.style = Paint.Style.FILL
        paint.color = block
        canvas.drawRoundRect(rect, round, round, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = line
        paint.color = edge
        canvas.drawRoundRect(rect, round, round, paint)
        for (i in tabs.indices) {
            val v = level[i]
            if (v <= 0f) continue
            val p = tabs[i]
            val row = p.parent as View
            rect.set((row.left + p.left).toFloat(), (row.top + p.top).toFloat(), (row.left + p.right).toFloat(), (row.top + p.bottom).toFloat())
            rect.inset(2f * d, 2f * d)
            val r = rect.height() / 2f
            paint.style = Paint.Style.FILL
            paint.color = alpha(glow, 0.13f * v)
            canvas.drawRoundRect(rect, r, r, paint)
            // Zare: soustredne obrysy od nejsirsiho, ktere se k trubici scitaji.
            paint.style = Paint.Style.STROKE
            for (k in HALO downTo 1) {
                paint.strokeWidth = (2f + k * 1.7f) * d
                paint.color = alpha(glow, 0.085f * v)
                canvas.drawRoundRect(rect, r, r, paint)
            }
            paint.strokeWidth = 2.4f * d
            paint.color = alpha(glow, v)
            canvas.drawRoundRect(rect, r, r, paint)
            paint.strokeWidth = 1.1f * d
            paint.color = alpha(hot, v)
            canvas.drawRoundRect(rect, r, r, paint)
        }
    }

    private companion object {
        const val SWITCH_MS = 620L
        const val PAD_DP = 7f
        const val BLOCK_DP = 24f
        const val HALO = 8
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
