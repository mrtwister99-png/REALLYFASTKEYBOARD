package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Plus / krizek v liste navrhu (obrys zaobleneho plusu). Po klepnuti na plus se znak zvetsi o 50 %, otoci o 20 stupnu, zespoda se
 * vyplni zelene a soucasne se shora vyplni obrys zlute, pak se dootoci na krizek (45 stupnu) a zbarvi cerveno. Po klepnuti na
 * cerveny krizek se znak smrskne na nulu a znovu se "narodi" plus. onDraw nealokuje (cesta se pripravi pri zmene velikosti).
 */
@SuppressLint("ViewConstructor")
class CrossFxView(context: Context, startAsCross: Boolean) : View(context) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val plus = Path()
    private var half = 0f
    /** Tloustka obrysu: stejna jako linka mikrofonu v liste (o 32 % silnejsi nez 9 z 500 bodu, obrazek je 0,8 tlacitka). */
    private var line = 0f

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

    // Potvrzeni slova: cerveny krizek se otoci o 190 stupnu, zespoda se vyplni zlute a shora se obrys vyplni zelene, pak se srovna na plus.
    private var confActive = false
    private var confP = 0f
    private var confFade = 1f
    private var confRed = 1f

    val busy: Boolean get() = anim?.isRunning == true

    // Ghost mode: obrys plusu se pretvaruje na G. Oba tvary jsou rozdelene na stejny pocet bodu, ktere si odpovidaji.
    private val letter = Path()
    private val mix = Path()
    private val plusPts = FloatArray(POINTS * 2)
    private val letterPts = FloatArray(POINTS * 2)
    private var morph = 0f
    private var morphAnim: ValueAnimator? = null
    var ghost = false
        private set

    /** Pretvaruje plus na G (`on`) nebo zpatky; bez animace hned. */
    fun setGhost(on: Boolean, animate: Boolean) {
        ghost = on
        morphAnim?.cancel()
        val to = if (on) 1f else 0f
        if (!animate) {
            morph = to
            invalidate()
            return
        }
        val a = ValueAnimator.ofFloat(morph, to)
        a.duration = 700L
        a.addUpdateListener {
            morph = it.animatedValue as Float
            invalidate()
        }
        morphAnim = a
        a.start()
    }

    /** Tvar znaku v tomto snimku; `mix` se jen prepisuje. */
    private fun shape(): Path {
        if (morph <= 0f) return plus
        if (morph >= 1f) return letter
        mix.rewind()
        for (i in 0 until POINTS) {
            val x = plusPts[2 * i] + (letterPts[2 * i] - plusPts[2 * i]) * morph
            val y = plusPts[2 * i + 1] + (letterPts[2 * i + 1] - plusPts[2 * i + 1]) * morph
            if (i == 0) mix.moveTo(x, y) else mix.lineTo(x, y)
        }
        mix.close()
        return mix
    }

    /** Obrys pismene G se stejne silnymi tahy jako plus a body obou tvaru (vola se pri zmene velikosti). */
    private fun buildLetter(r: Float, a: Float) {
        val out = r * 0.92f
        val inner = out - 2f * a
        val edge = Math.toDegrees(kotlin.math.asin((a / inner).toDouble())).toFloat()
        letter.reset()
        letter.moveTo(out, -a)
        letter.lineTo(out, 0f)
        letter.arcTo(RectF(-out, -out, out, out), 0f, 318f, false)
        letter.arcTo(RectF(-inner, -inner, inner, inner), 318f, edge - 318f, false)
        letter.lineTo(a, a)
        letter.lineTo(a, -a)
        letter.close()
        sample(plus, plusPts, 0)
        // Pocatek G se posune tak, aby body cestovaly co nejkratsi cestou.
        var best = 0
        var least = Float.MAX_VALUE
        for (shift in 0 until POINTS step 4) {
            sample(letter, letterPts, shift)
            var sum = 0f
            for (i in letterPts.indices) sum += (letterPts[i] - plusPts[i]) * (letterPts[i] - plusPts[i])
            if (sum < least) {
                least = sum
                best = shift
            }
        }
        sample(letter, letterPts, best)
    }

    private fun sample(path: Path, into: FloatArray, shift: Int) {
        val measure = PathMeasure(path, true)
        val at = FloatArray(2)
        for (i in 0 until POINTS) {
            measure.getPosTan(measure.length * ((i + shift) % POINTS) / POINTS, at, null)
            into[2 * i] = at[0]
            into[2 * i + 1] = at[1]
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        half = minOf(w, h) * 0.34f
        line = maxOf(1f, minOf(w, h) * 0.8f * 11.9f / 500f)
        // Plus jako jedna uzavrena kontura: ramena tlusta 0,386 delky, vnejsi rohy zaoblene (tvar podle obrazku), vnitrni ostre.
        val r = half
        // Tenky plus (ramena asi petina delky), aby ladil s ikonami schranky a mikrofonu.
        val a = r * 0.1f
        val q = r * 0.05f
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
        if (half > 0f) buildLetter(r, a)
    }

    override fun onDraw(canvas: Canvas) {
        if (gs <= 0.01f || half <= 0f) return
        if (confActive) {
            drawConfirm(canvas)
            return
        }
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        // Behem premeny se znak jednou otoci.
        canvas.rotate(rot + 360f * ease(morph))
        canvas.scale(gs, gs)
        strokePaint.strokeWidth = line / gs
        val shape = shape()
        if (fillP > 0f) {
            // Vypln roste zespoda.
            canvas.save()
            canvas.clipRect(-half - 4f, half - 2f * half * fillP, half + 4f, half + 4f)
            fillPaint.color = Theme.blend(GREEN, RED, redP)
            canvas.drawPath(shape, fillPaint)
            canvas.restore()
        }
        strokePaint.color = Theme.blend(color, RED, redP)
        canvas.drawPath(shape, strokePaint)
        if (fillP > 0f) {
            // Zluty obrys roste shora.
            canvas.save()
            canvas.clipRect(-half - 4f, -half - 4f, half + 4f, -half + 2f * half * fillP)
            strokePaint.color = Theme.blend(YELLOW, RED, redP)
            canvas.drawPath(shape, strokePaint)
            canvas.restore()
        }
        canvas.restore()
    }

    private fun drawConfirm(canvas: Canvas) {
        val alpha = (255f * confFade).toInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(rot)
        canvas.scale(gs, gs)
        strokePaint.strokeWidth = line / gs
        // Klidovy obrys pod tim (po dobehnuti zustane jen on).
        strokePaint.color = color
        canvas.drawPath(plus, strokePaint)
        // Cervena vypln (na zacatku se odbarvi) a zluta cast zespoda.
        val redAlpha = (alpha * confRed).toInt().coerceIn(0, 255)
        fillPaint.color = RED
        fillPaint.alpha = redAlpha
        canvas.drawPath(plus, fillPaint)
        canvas.save()
        canvas.clipRect(-half - 4f, half - 2f * half * confP, half + 4f, half + 4f)
        fillPaint.color = YELLOW
        fillPaint.alpha = alpha
        canvas.drawPath(plus, fillPaint)
        canvas.restore()
        // Cerveny obrys a jeho zelena cast shora.
        strokePaint.color = RED
        strokePaint.alpha = redAlpha
        canvas.drawPath(plus, strokePaint)
        canvas.save()
        canvas.clipRect(-half - 4f, -half - 4f, half + 4f, -half + 2f * half * confP)
        strokePaint.color = GREEN
        strokePaint.alpha = alpha
        canvas.drawPath(plus, strokePaint)
        canvas.restore()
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

    /**
     * Potvrzeni noveho slova: cerveny krizek se otoci o 190 stupnu, uz cestou se zespoda vyplni zlute a shora obrys zelene,
     * pak se srovna na vychozi polohu (plus) a drzi; potom se zavola `after`.
     */
    fun playConfirm(after: () -> Unit) {
        anim?.cancel()
        confActive = true
        confP = 0f
        confFade = 1f
        confRed = 1f
        gs = CROSS_SCALE
        rot = 45f
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1500L
        a.addUpdateListener {
            val t = it.animatedValue as Float
            // 0 - 0,2: nejdriv se krizek odbarvi z cervene; 0,2 - 0,8: otoceni o 190 stupnu s vyplnenim; 0,8 - 1: srovnani na plus.
            confRed = 1f - ease(t / 0.2f)
            val u = ((t - 0.2f) / 0.6f).coerceIn(0f, 1f)
            confP = ease(u)
            rot = if (t < 0.8f) 45f + 190f * confP else 235f + 35f * ease((t - 0.8f) / 0.2f)
            gs = if (t < 0.8f) CROSS_SCALE else CROSS_SCALE - (CROSS_SCALE - 1f) * ease((t - 0.8f) / 0.2f)
            confFade = 1f - ease((t - 0.88f) / 0.12f)
            invalidate()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (cancelled) return
                setIdle()
                after()
            }
        })
        anim = a
        a.start()
    }

    /** Klidovy plus ve vychozi poloze (bez animace). */
    fun setIdle() {
        anim?.cancel()
        confActive = false
        gs = 1f
        rot = 0f
        fillP = 0f
        redP = 0f
        invalidate()
    }

    /** Odchod bez potvrzeni: znak se vcucne do sebe (zmensuje se az na 0 a pritom se toci), pak se zavola `after`. */
    fun suckIn(after: () -> Unit) {
        anim?.cancel()
        confActive = false
        val g0 = gs
        val r0 = rot
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 380L
        a.interpolator = AccelerateInterpolator()
        a.addUpdateListener {
            val v = it.animatedValue as Float
            gs = g0 * (1f - v)
            rot = r0 + 270f * v
            invalidate()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled) after()
            }
        })
        anim = a
        a.start()
    }

    /** Hotovy cerveny krizek bez animace. */
    fun setCross() {
        anim?.cancel()
        confActive = false
        gs = CROSS_SCALE
        rot = 45f
        fillP = 1f
        redP = 1f
        invalidate()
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
        const val POINTS = 120
        const val GREEN = 0xFF22C55E.toInt()
        const val YELLOW = 0xFFFFD60A.toInt()
        const val RED = 0xFFEF4444.toInt()
    }
}
