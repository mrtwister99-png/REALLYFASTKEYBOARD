package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Zalozky ve vice radach v jednom bloku; vybrana je plna modreho koure a sviti kolem ni neonova trubice (viz SmokeLayout).
 * Popisky jsou potomci, kresli se nad zari.
 */
@SuppressLint("ViewConstructor")
class NeonTabs(context: Context, count: Int) : SmokeLayout(context, count) {
    private val tabs = ArrayList<TextView>()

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
        for ((j, p) in tabs.withIndex()) p.isSelected = j == i
        send(i, chosen >= 0 && isShown)
    }

    override fun place(i: Int, out: RectF) {
        val p = tabs[i]
        val row = p.parent as View
        out.set((row.left + p.left).toFloat(), (row.top + p.top).toFloat(), (row.left + p.right).toFloat(), (row.top + p.bottom).toFloat())
        out.inset(2f * d, 2f * d)
    }

    override fun onDraw(canvas: Canvas) {
        drawSmoke(canvas, BLOCK_DP * d)
        drawNeon(canvas, HALO, 0.085f)
    }

    private companion object {
        const val PAD_DP = 7f
        const val BLOCK_DP = 24f
        const val HALO = 8
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
