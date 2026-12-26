package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.animation.LinearInterpolator
import android.widget.TextView

/**
 * Vyber jedne moznosti v jedne zaoblene liste plne tmave cerveneho koure; ve vybranem dilu je kour modry. Pri prepnuti
 * se modra ze stareho dilu odfoukne a novy zahali. Popisky jsou obycejne TextView (kvuli odecitaci obrazovky).
 */
@SuppressLint("ViewConstructor")
class StateBar(context: Context, names: List<String>, private val onPick: (Int) -> Unit) : SmokeLayout(context) {
    private val labels = ArrayList<TextView>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    // Hustota modreho koure v kazdem dilu (0..1) a hodnota, ze ktere bezici prepnuti vyslo.
    private val level = FloatArray(names.size)
    private val from = FloatArray(names.size)
    private var chosen = 0

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SWITCH_MS
        interpolator = LinearInterpolator()
        addUpdateListener { a ->
            val x = (a.animatedFraction / 0.9f).coerceAtMost(1f)
            val t = x * x * (3f - 2f * x)
            for (i in level.indices) level[i] = from[i] + ((if (i == chosen) 1f else 0f) - from[i]) * t
            invalidate()
        }
    }

    init {
        isBaselineAligned = false
        val pad = (8 * d).toInt()
        for ((i, name) in names.withIndex()) {
            val p = TextView(context)
            p.text = name
            p.gravity = Gravity.CENTER
            p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            p.maxLines = 2
            p.ellipsize = TextUtils.TruncateAt.END
            p.setPadding(pad, 0, pad, 0)
            p.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, TypedValue.COMPLEX_UNIT_SP)
            p.setTextColor(0xFFFFFFFF.toInt())
            // Tmava zare oddeli popisek od koure za nim.
            p.setShadowLayer(4f * d, 0f, 0f, 0xFF000000.toInt())
            p.setOnClickListener { pick(i) }
            labels.add(p)
            addView(p, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        level[0] = 1f
        labels[0].isSelected = true
    }

    /** Vybere dil bez ohlaseni (vyber se zmenil jinde, -1 = zadny); animuje se, jen kdyz je lista videt. */
    fun select(i: Int) {
        if (i != chosen) choose(i, isShown && width > 0)
    }

    private fun pick(i: Int) {
        if (i == chosen) return
        UiSounds.slide(i > chosen)
        choose(i, true)
        onPick(i)
    }

    private fun choose(i: Int, animate: Boolean) {
        chosen = i
        for ((j, p) in labels.withIndex()) p.isSelected = j == i
        animator.cancel()
        if (animate && RustBridge.settings.animations) {
            level.copyInto(from)
            animator.start()
        } else {
            for (j in level.indices) level[j] = if (j == i) 1f else 0f
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val time = smokeTime()
        smoke.draw(canvas, 0f, 0f, width.toFloat(), h, h / 2f, d, smokeAt, 1f, 0f, time, SmokeFx.RED, 0.06f)
        val gap = GAP_DP * d
        val fh = h - 2f * gap
        val sw = maxOf(1f, d)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = sw
        for (i in level.indices) {
            val v = level[i]
            if (v <= 0f) continue
            val p = labels[i]
            val l = p.left + gap
            val w = p.width - 2f * gap
            smoke.draw(canvas, l, gap, w, fh, fh / 2f, d, smokeAt, v, if (i == chosen) 0f else if (i < chosen) 1f else -1f, time, AppColors.ACCENT, 0.35f)
            rect.set(l + sw / 2f, gap + sw / 2f, l + w - sw / 2f, gap + fh - sw / 2f)
            paint.color = (AppColors.ACCENT and 0x00FFFFFF) or ((255f * v).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRoundRect(rect, fh / 2f, fh / 2f, paint)
        }
    }

    private companion object {
        const val SWITCH_MS = 1300L
        const val GAP_DP = 3f
    }
}
