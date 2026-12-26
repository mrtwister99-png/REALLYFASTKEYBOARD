package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max

/**
 * Zalozky ve vice radach v jednom bloku; vybrana je plna modreho koure a sviti kolem ni neonova trubice. Pri prepnuti stara
 * zhasne, kour z ni tmave cerveny prejede do nove a ta se s kratkym bliknutim rozsviti. Popisky jsou potomci, kresli se nad zari.
 * onDraw nealokuje.
 */
@SuppressLint("ViewConstructor")
class NeonTabs(context: Context, count: Int) : SmokeLayout(context) {
    private val tabs = ArrayList<TextView>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    /** Jak moc zalozka sviti (0 zhasnuta .. 1 plne) a odkud bezici prepnuti vyslo. */
    private val level = FloatArray(count)
    private val from = FloatArray(count)
    private val glow = AppColors.ACCENT and 0x00FFFFFF
    private val hot = Theme.blend(AppColors.ACCENT, WHITE, 0.65f) and 0x00FFFFFF

    override fun onRun() {
        // Stara zhasne hned, nova se rozsviti, az do ni kour vjizdi.
        val out = (1f - run / 0.3f).coerceAtLeast(0f)
        val lit = ((run - STRIKE_AT) / (1f - STRIKE_AT)).coerceIn(0f, 1f)
        for (i in level.indices) level[i] = if (i == chosen) max(from[i] * out, strike(lit)) else from[i] * out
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
        level.copyInto(from)
        for ((j, p) in tabs.withIndex()) p.isSelected = j == i
        send(i, chosen >= 0 && isShown)
        if (run >= 1f) for (j in level.indices) level[j] = if (j == i) 1f else 0f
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

    override fun place(i: Int, out: RectF) {
        val p = tabs[i]
        val row = p.parent as View
        out.set((row.left + p.left).toFloat(), (row.top + p.top).toFloat(), (row.left + p.right).toFloat(), (row.top + p.bottom).toFloat())
        out.inset(2f * d, 2f * d)
    }

    override fun onDraw(canvas: Canvas) {
        drawSmoke(canvas, BLOCK_DP * d)
        for (i in tabs.indices) {
            val v = level[i]
            if (v <= 0f) continue
            place(i, rect)
            val r = rect.height() / 2f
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
        const val STRIKE_AT = 0.45f
        const val PAD_DP = 7f
        const val BLOCK_DP = 24f
        const val HALO = 8
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
