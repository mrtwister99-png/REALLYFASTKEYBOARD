package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Plus / krizek v liste navrhu (obrys zaobleneho plusu). Po klepnuti na plus se znak zvetsi o 50 %, otoci o 20 stupnu, zespoda se
 * vyplni zelene a soucasne se shora vyplni obrys zlute, pak se dootoci na krizek (45 stupnu) a zbarvi cerveno. Po klepnuti na
 * cerveny krizek se znak smrskne na nulu a znovu se "narodi" plus. onDraw nealokuje (cesta se pripravi pri zmene velikosti).
 */
class CrossFxView(context: Context, startAsCross: Boolean) : View(context) {
    private val d = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val plus = Path()
    private var half = 0f

    /** Barva obrysu v klidu (podle motivu). */
    var color: Int = 0xFFFFFFFF.toInt()
        set(value) {
            field = value
            invalidate()
        }

    // Stav kresleni: zvetseni znaku, otoceni (stupne), vyplneni 0..1 a zbarveni do cervene 0..1.
    private var gs = if (startAsCross) CROSS_SCALE else 1f
    private var rot = if (startAsCross) 45f else 0f
    private var fillP = if (startAsCross) 1f else 0f
    private var redP = if (startAsCross) 1f else 0f
    private var anim: ValueAnimator? = null

    val busy: Boolean get() = anim?.isRunning == true

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        half = minOf(w, h) * 0.34f
        // Plus jako jedna uzavrena kontura: ramena tlusta 0,386 delky, vnejsi rohy zaoblene (tvar podle obrazku), vnitrni ostre.
        val r = half
        val a = r * 0.193f
        val q = r * 0.12f
        plus.reset()
        plus.moveTo(-a, -r + q)
        plus.quadTo(-a, -r, -a + q, -r)
        plus.lineTo(a - q, -r)
        plus.quadTo(a, -r, a, -r + q)
        plus.lineTo(a, -a)
        plus.lineTo(r - q, -a)
        plus.quadTo(r, -a, r, -a + q)
        plus.lineTo(r, a - q)
        plus.quadTo(r, a, r - q, a)
        plus.lineTo(a, a)
        plus.lineTo(a, r - q)
        plus.quadTo(a, r, a - q, r)
        plus.lineTo(-a + q, r)
        plus.quadTo(-a, r, -a, r - q)
        plus.lineTo(-a, a)
        plus.lineTo(-r + q, a)
        plus.quadTo(-r, a, -r, a - q)
        plus.lineTo(-r, -a + q)
        plus.quadTo(-r, -a, -r + q, -a)
        plus.lineTo(-a, -a)
        plus.close()
    }

    override fun onDraw(canvas: Canvas) {
        if (gs <= 0.01f || half <= 0f) return
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(rot)
        canvas.scale(gs, gs)
        strokePaint.strokeWidth = 2.0f * d / gs
        if (fillP > 0f) {
            // Vypln roste zespoda.
            canvas.save()
            canvas.clipRect(-half - 4f, half - 2f * half * fillP, half + 4f, half + 4f)
            fillPaint.color = Theme.blend(GREEN, RED, redP)
            canvas.drawPath(plus, fillPaint)
            canvas.restore()
        }
        strokePaint.color = Theme.blend(color, RED, redP)
        canvas.drawPath(plus, strokePaint)
        if (fillP > 0f) {
            // Zluty obrys roste shora.
            canvas.save()
            canvas.clipRect(-half - 4f, -half - 4f, half + 4f, -half + 2f * half * fillP)
            strokePaint.color = Theme.blend(YELLOW, RED, redP)
            canvas.drawPath(plus, strokePaint)
            canvas.restore()
        }
        canvas.restore()
    }

    private fun ease(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun setT(t: Float) {
        val e1 = ease(t / 0.2f)
        gs = 1f + (CROSS_SCALE - 1f) * e1
        rot = 20f * e1
        fillP = ((t - 0.2f) / 0.4f).coerceIn(0f, 1f)
        val e3 = ease((t - 0.6f) / 0.25f)
        rot = 20f + 25f * e3
        if (t < 0.6f) rot = 20f * e1
        redP = e3
        invalidate()
    }

    /** Spusti celou animaci plus -> krizek; `keep` = krizek zustane (v liste je pole hledani), jinak se po chvili vrati plus. */
    fun play(keep: Boolean) {
        anim?.cancel()
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1100L
        a.addUpdateListener { setT(it.animatedValue as Float) }
        a.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled && !keep) revert()
            }
        })
        anim = a
        a.start()
    }

    /** Navrat z krizku na klidovy plus. */
    private fun revert() {
        val g0 = gs
        val r0 = rot
        val f0 = fillP
        val c0 = redP
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.startDelay = 350L
        a.duration = 350L
        a.addUpdateListener {
            val k = it.animatedValue as Float
            gs = g0 + (1f - g0) * k
            rot = r0 * (1f - k)
            fillP = f0 * (1f - k)
            redP = c0 * (1f - k)
            invalidate()
        }
        anim = a
        a.start()
    }

    /** Hotovy cerveny krizek bez animace. */
    fun setCross() {
        anim?.cancel()
        gs = CROSS_SCALE
        rot = 45f
        fillP = 1f
        redP = 1f
        invalidate()
    }

    /** Znak se smrskne do sebe az na 0 %, pak se zavola `after`. */
    fun shrinkOut(after: () -> Unit) {
        anim?.cancel()
        val g0 = gs
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 220L
        a.interpolator = AccelerateInterpolator()
        a.addUpdateListener {
            gs = g0 * (1f - it.animatedValue as Float)
            invalidate()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                after()
            }
        })
        anim = a
        a.start()
    }

    /** Novy plus se "narodi": od nuly na plnou velikost s mirnym preskokem. */
    fun bornAgain() {
        anim?.cancel()
        rot = 0f
        fillP = 0f
        redP = 0f
        gs = 0f
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 380L
        a.interpolator = OvershootInterpolator(2f)
        a.addUpdateListener {
            gs = it.animatedValue as Float
            invalidate()
        }
        anim = a
        a.start()
    }

    private companion object {
        const val CROSS_SCALE = 1.5f
        const val GREEN = 0xFF22C55E.toInt()
        const val YELLOW = 0xFFFFD60A.toInt()
        const val RED = 0xFFEF4444.toInt()
    }
}
