package cz.reallyfast

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

// Nadpis hlavni obrazovky: slovo Tomovnice bez pozadi, slozene ze ctyr casti, ktere pri spusteni prijedou kazda z jine strany
// (To zleva, mov a ni shora, ce zprava).

private val PARTS = arrayOf("To", "mov", "ni", "ce")
/** Smer prijezdu casti: 0 = zleva, 1 = shora, 2 = zprava. */
private val FROM = intArrayOf(0, 1, 1, 2)
private const val PART_MS = 800f
private const val STEP_MS = 200f

/** Celkova delka animace nadpisu v ms. */
internal const val TITLE_TOTAL_MS = 1400L

internal class TitleView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 36f * d
    }
    private val partX = FloatArray(PARTS.size)
    private val partW = FloatArray(PARTS.size)
    private var baseline = 0f
    private var ascent = 0f

    /** Postup animace 0 az 1 (1 = vse na miste). */
    var progress = 1f
        set(value) {
            field = value
            invalidate()
        }

    init {
        var x = 0f
        for (i in PARTS.indices) {
            partW[i] = paint.measureText(PARTS[i])
            partX[i] = x
            x += partW[i]
        }
        contentDescription = context.getString(R.string.app_name)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val fm = paint.fontMetrics
        ascent = -fm.ascent
        baseline = (h - (fm.descent - fm.ascent)) / 2f - fm.ascent
    }

    override fun onDraw(canvas: Canvas) {
        val t = progress * TITLE_TOTAL_MS
        for (i in PARTS.indices) {
            val q = ((t - i * STEP_MS) / PART_MS).coerceIn(0f, 1f)
            val e = 1f - (1f - q) * (1f - q) * (1f - q)
            var x = partX[i]
            var y = baseline
            when (FROM[i]) {
                0 -> x -= (partX[i] + partW[i] + 4f * d) * (1f - e)
                1 -> y -= (baseline + ascent) * (1f - e)
                else -> x += (width - partX[i] + 4f * d) * (1f - e)
            }
            if (q > 0f) canvas.drawText(PARTS[i], x, y, paint)
        }
    }
}
