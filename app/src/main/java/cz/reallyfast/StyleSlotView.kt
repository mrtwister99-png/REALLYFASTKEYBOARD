package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/**
 * Tlacitko profilu vzhledu jako skutecna klavesa: pozadi, klavesa s obrysem v barve akcentu, cislo profilu jako znak
 * a male "t" jako napoveda - vse barvami, pismem, zaoblenim a polohami ulozeneho stylu. Vybrany ma ramecek.
 */
@SuppressLint("ViewConstructor")
internal class StyleSlotView(context: Context, private val number: String, private val fixed: Int = 0) : View(context) {
    /** Vzhled profilu; barvy a pismo se pripravi tady, ne pri kresleni. */
    var look: Settings? = null
        set(value) {
            field = value
            colors = value?.let { Theme.from(it) }
            if (value != null) {
                face = faceFor(value.keyFont)
                hintColor = Theme.parse(value.hintColor, colors!!.hint)
                filled = value.keyFill
            }
            invalidate()
        }
    private var colors: Theme? = null
    private var face: Typeface = Typeface.DEFAULT_BOLD
    private var hintColor = 0
    private var filled = false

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
        const val DIM = 0.45f
        val faces = HashMap<String, Typeface>()
    }

    private fun faceFor(name: String): Typeface {
        if (name == "system" || name.isBlank()) return Typeface.DEFAULT_BOLD
        return faces.getOrPut(name) {
            try {
                Typeface.createFromAsset(context.assets, "fonts/" + KeyFonts.file(context.assets, name, 600))
            } catch (_: Throwable) {
                Typeface.DEFAULT_BOLD
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (fixed > 0) fixed else MeasureSpec.getSize(widthMeasureSpec).takeIf { it > 0 } ?: (56f * d).toInt()
        setMeasuredDimension(w, w)
    }

    override fun onDraw(canvas: Canvas) {
        val c = colors ?: return
        val s = look ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 12f * d
        paint.style = Paint.Style.FILL
        paint.color = c.background
        rect.set(d, d, w - d, h - d)
        canvas.drawRoundRect(rect, r, r, paint)

        // Klavesa: vypln jen kdyz ji styl ma, obrys vzdy v barve akcentu.
        val left = w * 0.14f
        val top = h * 0.11f
        val right = w - left
        val bottom = h - top
        val kr = minOf(s.keyRadiusDp * d, (right - left) / 2f)
        rect.set(left, top, right, bottom)
        if (filled) {
            paint.color = c.key
            canvas.drawRoundRect(rect, kr, kr, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * d
        paint.color = c.accent
        canvas.drawRoundRect(rect, kr, kr, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = face
        paint.color = c.text
        paint.textSize = h * 0.36f
        canvas.drawText(number, w / 2f, h * 0.55f - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.color = hintColor
        paint.textSize = h * 0.18f
        val hx = left + (right - left) * (0.2f + 0.6f * s.keyHintX.coerceIn(0f, 1f))
        val hy = top + (bottom - top) * (0.2f + 0.6f * s.keyHintY.coerceIn(0f, 1f))
        canvas.drawText("t", hx, hy - (paint.ascent() + paint.descent()) / 2f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (if (chosen) 3f else 1f) * d
        paint.color = if (chosen) ring else 0x33FFFFFF
        rect.set(1.5f * d, 1.5f * d, w - 1.5f * d, h - 1.5f * d)
        canvas.drawRoundRect(rect, r, r, paint)
    }
}
