package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

/**
 * Vyber jedne moznosti v jedne zaoblene liste; vybrany dil je plny modreho koure a obtazeny neonem. Pri prepnuti kour
 * prejede do noveho dilu, cestou je tmave cerveny, a neon noveho dilu blikne. Popisky jsou obycejne TextView (kvuli odecitaci obrazovky).
 */
@SuppressLint("ViewConstructor")
class StateBar(context: Context, names: List<String>, private val onPick: (Int) -> Unit) : SmokeLayout(context, names.size) {
    private val labels = ArrayList<TextView>()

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
        choose(0, false)
    }

    /** Vybere dil bez ohlaseni (vyber se zmenil jinde, -1 = zadny); animuje se, jen kdyz je lista videt. */
    fun select(i: Int) {
        if (i != chosen) choose(i, isShown && width > 0)
    }

    private fun pick(i: Int) {
        if (i == chosen) return
        UiSounds.tap(i > chosen)
        choose(i, true)
        onPick(i)
    }

    private fun choose(i: Int, animate: Boolean) {
        for ((j, p) in labels.withIndex()) p.isSelected = j == i
        send(i, animate)
    }

    override fun place(i: Int, out: RectF) {
        val p = labels[i]
        val gap = GAP_DP * d
        out.set(p.left + gap, gap, p.right - gap, height - gap)
    }

    override fun onDraw(canvas: Canvas) {
        drawSmoke(canvas, height / 2f)
        drawNeon(canvas, HALO, 0.12f)
    }

    private companion object {
        const val GAP_DP = 4f

        /** Zar se vejde do mezery kolem dilu. */
        const val HALO = 3
    }
}
