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
 * Zalozky ve vice radach v jednom bloku plnem tmave cerveneho koure; vybrana je plna modreho a sviti kolem ni neonova
 * trubice. Pri prepnuti stara zhasne a jeji kour odfoukne, nova se s kratkym bliknutim rozsviti a zahali. Popisky jsou potomci, kresli se nad zari. onDraw nealokuje.
 */
@SuppressLint("ViewConstructor")
class NeonTabs(context: Context, count: Int, private val columns: Int) : SmokeLayout(context) {
    private val tabs = ArrayList<TextView>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    /** Jak moc zalozka sviti (0 zhasnuta .. 1 plne) a odkud bezici prepnuti vyslo. */
    private val level = FloatArray(count)
    private val from = FloatArray(count)
    private var chosen = -1

    /** Hustota modreho koure v zalozkach, bez blikani. */
    private val fog = FloatArray(count)
    private val fogFrom = FloatArray(count)
    private val glow = AppColors.ACCENT and 0x00FFFFFF
    private val hot = Theme.blend(AppColors.ACCENT, WHITE, 0.65f) and 0x00FFFFFF

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SWITCH_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
            val x = it.animatedFraction
            val run = (x * SWITCH_MS / STRIKE_MS).coerceAtMost(1f)
            val t = x * x * (3f - 2f * x)
            for (i in level.indices) {
                level[i] = if (i == chosen) from[i] + (1f - from[i]) * strike(run) else from[i] * (1f - run / 0.4f).coerceAtLeast(0f)
                fog[i] = fogFrom[i] + ((if (i == chosen) 1f else 0f) - fogFrom[i]) * t
            }
            invalidate()
        }
    }

    init {
        orientation = VERTICAL
        val pad = (PAD_DP * d).toInt()
        setPadding(pad, pad, pad, pad)
    }

    /** Zaregistruje popisek; pridat do rady (potomka tohoto pohledu) ho musi volajici. */
    fun register(p: TextView) {
        p.setTextColor(WHITE)
        p.setShadowLayer(4f * d, 0f, 0f, 0xFF000000.toInt())
        tabs.add(p)
    }

    fun select(i: Int) {
        if (i == chosen) return
        animator.cancel()
        val first = chosen < 0
        chosen = i
        for ((j, p) in tabs.withIndex()) p.isSelected = j == i
        if (!first && width > 0 && isShown && RustBridge.settings.animations) {
            level.copyInto(from)
            fog.copyInto(fogFrom)
            animator.start()
        } else {
            for (j in level.indices) {
                level[j] = if (j == i) 1f else 0f
                fog[j] = level[j]
            }
            invalidate()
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

    private fun alpha(rgb: Int, a: Float) = rgb or ((255f * a).toInt().coerceIn(0, 255) shl 24)

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
    }

    override fun onDraw(canvas: Canvas) {
        val time = smokeTime()
        smoke.draw(canvas, 0f, 0f, width.toFloat(), height.toFloat(), BLOCK_DP * d, d, smokeAt, 1f, 0f, time, SmokeFx.RED, 0.06f)
        for (i in tabs.indices) {
            val v = level[i]
            if (v <= 0f && fog[i] <= 0f) continue
            val p = tabs[i]
            val row = p.parent as View
            rect.set((row.left + p.left).toFloat(), (row.top + p.top).toFloat(), (row.left + p.right).toFloat(), (row.top + p.bottom).toFloat())
            rect.inset(2f * d, 2f * d)
            val r = rect.height() / 2f
            // Vitr vane k nove zalozce; v tomtez sloupci doprava.
            val blow = if (i == chosen) 0f else if (i % columns > chosen % columns) -1f else 1f
            smoke.draw(canvas, rect.left, rect.top, rect.width(), rect.height(), r, d, smokeAt, fog[i], blow, time, AppColors.ACCENT, 0.35f)
            if (v <= 0f) continue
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
        const val SWITCH_MS = 1100L
        const val STRIKE_MS = 620L
        const val PAD_DP = 7f
        const val BLOCK_DP = 24f
        const val HALO = 8
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
