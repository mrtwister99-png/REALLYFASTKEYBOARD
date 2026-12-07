package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** Ctvercove tlacitko slotu stylu: pozadi, klavesa a cislo v barvach ulozeneho stylu; vybrany ma obrys v accent barve. */
@SuppressLint("ViewConstructor")
internal class StyleSlotView(context: Context, private val number: String, private val fixed: Int = 0) : View(context) {
    var colors: Theme? = null
        set(value) {
            field = value
            invalidate()
        }
    var chosen = false
        set(value) {
            if (field != value) {
                field = value
                alpha = if (value) 1f else DIM
                invalidate()
            }
        }
    var ring = 0xFF0080FF.toInt()
    private val d = resources.displayMetrics.density

    init {
        // Neaktivni profily jsou "zhasle", aby bylo na prvni pohled videt, ve kterem jsme.
        alpha = DIM
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()

    private companion object {
        const val DIM = 0.38f
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (fixed > 0) fixed else MeasureSpec.getSize(widthMeasureSpec).takeIf { it > 0 } ?: (56f * d).toInt()
        setMeasuredDimension(w, w)
    }

    override fun onDraw(canvas: Canvas) {
        val c = colors ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 12f * d
        paint.style = Paint.Style.FILL
        paint.color = c.background
        rect.set(d, d, w - d, h - d)
        canvas.drawRoundRect(rect, r, r, paint)
        val inset = w * 0.2f
        paint.color = c.key
        rect.set(inset, inset, w - inset, h - inset)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.color = c.text
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = h * 0.32f
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(number, w / 2f, h / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (if (chosen) 3f else 1f) * d
        paint.color = if (chosen) ring else 0x33FFFFFF
        rect.set(1.5f * d, 1.5f * d, w - 1.5f * d, h - 1.5f * d)
        canvas.drawRoundRect(rect, r, r, paint)
    }
}
