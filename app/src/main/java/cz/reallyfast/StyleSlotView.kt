package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/**
 * Dlazdice profilu vzhledu: mala klavesnice v barvach ulozeneho stylu a pod ni cislo profilu. Vsude, kde se
 * vybira profil, vypada stejne. Vybrany ma ramecek a cislo v barve `ring`.
 */
@SuppressLint("ViewConstructor")
internal class StyleSlotView(context: Context, private val number: String) : View(context) {
    /** Vzhled profilu; barvy se pripravi tady, ne pri kresleni. Null = zadny (prazdna dlazdice). */
    var look: Settings? = null
        set(value) {
            field = value
            colors = value?.let { Theme.from(it) }
            filled = value?.keyFill == true
            invalidate()
        }
    private var colors: Theme? = null
    private var filled = false

    var chosen = false
        set(value) {
            if (field != value) {
                field = value
                if (!running) light = if (value) 1f else 0f
            }
        }
    /** Svetlo dlazdice 0..1 (ramecek, cislo a jas); behem behu ho ridi SlotLight, jinak plati `chosen`. */
    var light = 0f
        set(value) {
            if (field != value) {
                field = value
                dim()
                invalidate()
            }
        }
    /** True: svetlo prave ridi SlotLight. */
    var running = false
        set(value) {
            field = value
            if (!value) light = if (chosen) 1f else 0f
        }
    /** True: ostatni profily jsou ztlumene, at je videt, ktery je vybrany. */
    var dimOthers = false
        set(value) {
            field = value
            dim()
        }

    private fun dim() {
        alpha = restAlpha
    }
    /** Jas dlazdice podle svetla. */
    val restAlpha: Float
        get() = if (dimOthers) 0.4f + 0.6f * light else 1f
    var ring = AppColors.ACCENT
        set(value) {
            field = value
            invalidate()
        }
    /** Barva cisla nevybraneho profilu. */
    var faint = 0xFF8E8E93.toInt()
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val numberHeight = 17f * d
        val h = height - numberHeight
        if (w <= 0f || h <= 0f) return
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = if (light > 0.5f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.textSize = 12f * d
        paint.color = mixArgb(faint, ring, light)
        canvas.drawText(number, w / 2f, height - 4f * d, paint)

        drawMiniKeyboard(canvas, paint, rect, w, h, d, colors, filled, ring, light)
    }
}

/**
 * Miniatura klavesnice v barvach `colors` (null = jen ramecek) v obdelniku `w` x `h`. `ring` = barva ramecku
 * vybrane dlazdice, 0 = nevybrana; `light` = jak moc je ramecek rozsviceny. Nic nealokuje, vola se z onDraw.
 */
internal fun drawMiniKeyboard(
    canvas: Canvas, paint: Paint, rect: android.graphics.RectF, w: Float, h: Float, d: Float,
    colors: Theme?, filled: Boolean, ring: Int, light: Float = if (ring != 0) 1f else 0f,
) {
    val r = 12f * d
    if (colors != null) {
        paint.style = Paint.Style.FILL
        paint.color = colors.background
        rect.set(d, d, w - d, h - d)
        canvas.drawRoundRect(rect, r, r, paint)
        // U male dlazdice se okraj i mezery zmensi, at klavesy zustanou citelne.
        val pad = minOf(8f * d, h * 0.16f)
        val gap = minOf(3f * d, h * 0.06f)
        val kw = (w - 2 * pad - 3 * gap) / 4f
        val kh = (h - 2 * pad - 2 * gap) / 3f
        val kr = minOf(3f * d, kh / 2f)
        // Bez vyplne klaves jsou videt jen znaky: misto klavesy kratka carka v barve pisma.
        paint.color = if (filled) colors.key else colors.text
        for (row in 0 until 2) for (col in 0 until 4) {
            val x = pad + col * (kw + gap)
            val y = pad + row * (kh + gap)
            if (filled) rect.set(x, y, x + kw, y + kh)
            else rect.set(x + kw * 0.32f, y + kh * 0.28f, x + kw * 0.68f, y + kh * 0.72f)
            canvas.drawRoundRect(rect, kr, kr, paint)
        }
        val y = pad + 2 * (kh + gap)
        if (filled) rect.set(pad, y, pad + 3 * kw + 2 * gap, y + kh)
        else rect.set(pad + kw * 0.6f, y + kh * 0.42f, pad + 3 * kw + 2 * gap - kw * 0.6f, y + kh * 0.58f)
        canvas.drawRoundRect(rect, kr, kr, paint)
        paint.color = colors.accent
        rect.set(pad + 3 * (kw + gap), y, w - pad, y + kh)
        canvas.drawRoundRect(rect, kr, kr, paint)
    }
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = (1f + 1.5f * light) * d
    paint.color = mixArgb(0x33FFFFFF, ring, light)
    rect.set(1.5f * d, 1.5f * d, w - 1.5f * d, h - 1.5f * d)
    canvas.drawRoundRect(rect, r, r, paint)
}
