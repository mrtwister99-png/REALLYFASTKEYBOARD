package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Kategorie Swipe: zatim body natahovaciho mazani (kde zacina pomale a rychle mazani a kde konci osa). */
class SwipeActivity : SubScreen() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.swipe_open)
        val box = section(container, getString(R.string.erase_axis_title))
        hintText(box, getString(R.string.erase_axis_hint))
        val axis = EraseAxisView(this, accentText = text, dim = dim, key = field)
        val lp = rowParams()
        lp.topMargin = dp(12f)
        box.addView(axis, lp)
        val values = label("", 14f, dim)
        values.setPadding(0, dp(10f), 0, dp(4f))
        box.addView(values, rowParams())
        fun show() {
            values.text = getString(
                R.string.erase_axis_values,
                String.format(Locale.getDefault(), "%.1f", axis.slow),
                String.format(Locale.getDefault(), "%.1f", axis.fast),
                String.format(Locale.getDefault(), "%.1f", axis.full),
            )
        }
        fun load() {
            val s = RustBridge.settings
            axis.set(s.eraseSlowAt, s.eraseFastAt, s.eraseFullAt)
            show()
        }
        fun save(slow: Float, fast: Float, full: Float) {
            val j = RustBridge.settings.edit()
            j.put("erase_slow_at", slow.toDouble())
            j.put("erase_fast_at", fast.toDouble())
            j.put("erase_full_at", full.toDouble())
            RustBridge.setSettings(j)
        }
        axis.onChange = { show() }
        axis.onDone = { save(axis.slow, axis.fast, axis.full); load() }
        buttonRow(box, getString(R.string.erase_axis_reset), accent) {
            save(1f, 3f, 4.5f)
            load()
        }
        load()
    }
}

/**
 * Osa natahovaciho mazani nad napodobenou spodni radou klaves (klavesa smazani je vpravo, osa vede dovnitr
 * klavesnice, jednotkou je sirka klavesy). Tri uchopitelne body: zacatek pomaleho mazani, zacatek rychleho
 * a konec osy. Kresleni nealokuje.
 */
@SuppressLint("ViewConstructor")
internal class EraseAxisView(context: Context, private val accentText: Int, private val dim: Int, private val key: Int) : View(context) {
    var slow = 1f
        private set
    var fast = 3f
        private set
    var full = 4.5f
        private set
    var onChange: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var held = -1
    private val letters = arrayOf("M", "N", "B", "V", "C", "X", "Y", "")
    private val startLabel = "⌫"
    private val names = arrayOf("1", "2", "◀")

    fun set(s: Float, f: Float, e: Float) {
        slow = s
        fast = f
        full = e
        invalidate()
    }

    private fun deleteWidth() = width / (UNITS + 1.5f) * 1.5f
    private fun unit() = (width - deleteWidth() - 2f * PAD * d) / UNITS
    /** Vnitrni hrana klavesy smazani: nula osy. */
    private fun zero() = width - PAD * d - deleteWidth()
    private fun xOf(units: Float) = zero() - units * unit()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (150f * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val u = unit()
        val top = 6f * d
        val keyH = 42f * d
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 14f * d
        for (i in 0 until UNITS.toInt()) {
            val right = zero() - i * u
            paint.color = key
            rect.set(right - u + 2f * d, top, right - 2f * d, top + keyH)
            canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
            paint.color = dim
            canvas.drawText(letters[i], right - u / 2f, top + keyH / 2f + 5f * d, paint)
        }
        paint.color = key
        rect.set(zero() + 2f * d, top, width - PAD * d, top + keyH)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.color = accentText
        canvas.drawText(startLabel, rect.centerX(), top + keyH / 2f + 5f * d, paint)

        val y = top + keyH + 40f * d
        segment(canvas, xOf(slow), zero(), y, dim, 4f * d)
        segment(canvas, xOf(fast), xOf(slow), y, ORANGE, 6f * d)
        segment(canvas, xOf(full), xOf(fast), y, RED, 9f * d)
        handle(canvas, 0, xOf(slow), y, ORANGE)
        handle(canvas, 1, xOf(fast), y, RED)
        handle(canvas, 2, xOf(full), y, accentText)
    }

    private fun segment(canvas: Canvas, from: Float, to: Float, y: Float, color: Int, thickness: Float) {
        paint.style = Paint.Style.FILL
        paint.color = color
        rect.set(from, y - thickness / 2f, to, y + thickness / 2f)
        canvas.drawRoundRect(rect, thickness / 2f, thickness / 2f, paint)
    }

    private fun handle(canvas: Canvas, index: Int, x: Float, y: Float, color: Int) {
        val r = (if (held == index) 15f else 12f) * d
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(x, y, r, paint)
        paint.color = key
        canvas.drawCircle(x, y, r * 0.45f, paint)
        paint.color = color
        paint.textSize = 13f * d
        canvas.drawText(names[index], x, y + 30f * d, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val a = abs(event.x - xOf(slow))
                val b = abs(event.x - xOf(fast))
                val c = abs(event.x - xOf(full))
                val best = min(a, min(b, c))
                if (best > 36f * d) return false
                held = if (best == a) 0 else if (best == b) 1 else 2
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (held >= 0) {
                val v = (zero() - event.x) / unit()
                when (held) {
                    0 -> slow = v.coerceIn(0.3f, min(6f, fast - GAP))
                    1 -> fast = v.coerceIn(slow + GAP, max(slow + GAP, min(7f, full - GAP)))
                    else -> full = v.coerceIn(fast + GAP, UNITS)
                }
                onChange?.invoke()
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (held >= 0) {
                held = -1
                onDone?.invoke()
                invalidate()
            }
        }
        return true
    }

    private companion object {
        const val UNITS = 8f
        const val PAD = 4f
        const val GAP = 0.3f
        const val ORANGE = 0xFFFF9F1C.toInt()
        const val RED = 0xFFFF2D2D.toInt()
    }
}
