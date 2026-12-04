package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Ovladac polohy male napovedy (a v linearnim rezimu hlavniho znaku): velky velmi tmavy modry kruh a v nem mensi modra kulicka.
 * Poloha kulicky = poloha napovedy na klavese (x: 0 vlevo .. 1 vpravo, y: 0 nahore .. 1 dole; mimo
 * 0..1 je napoveda za okrajem klavesy, az na obrysu sousedni klavesy). Kruh se premapuje na ctverec
 * [-1, 1]^2; vnitrni cast (+-INNER) pokryva vnitrek klavesy, zbytek az po krajni hodnotu (`setRange`,
 * podle aktualnich mezer). Okraj kruhu = nejdal, kam napoveda smi. Tece se prstem (dotyk kdekoli v
 * kruhu presune kulicku tam); vsechny rozmery se pocitaji mimo onDraw, onDraw nealokuje.
 */
@SuppressLint("ViewConstructor")
internal class HintPad(context: Context, private val onChange: (Float, Float) -> Unit) : View(context) {
    private val d = resources.displayMetrics.density
    private val bigR = 75f * d
    private val knobR = 16f * d
    private val reach = bigR - knobR
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var kx = 0f
    private var ky = 0f
    private var xMin = -0.5f
    private var xMax = 1.5f
    private var yMin = -0.5f
    private var yMax = 1.5f

    /** Linearni rezim (poloha znaku): cely ovladac je rozsah 0..1, bez vnitrniho kruhu. */
    var linear = false
        set(value) {
            field = value
            invalidate()
        }

    /** Rozsah hodnot napovedy (viz KeyboardView.hintRange); zavolat pred setHint. */
    fun setRange(minX: Float, maxX: Float, minY: Float, maxY: Float) {
        xMin = minX.coerceAtMost(-0.01f)
        xMax = maxX.coerceAtLeast(1.01f)
        yMin = minY.coerceAtMost(-0.01f)
        yMax = maxY.coerceAtLeast(1.01f)
    }

    /** Hodnota napovedy -> poloha na ose ctverce [-1, 1]. */
    private fun toAxis(h: Float, lo: Float, hi: Float): Float = when {
        linear -> (h - 0.5f) * 2f
        h < 0f -> -INNER - (h / lo) * (1f - INNER)
        h > 1f -> INNER + ((h - 1f) / (hi - 1f)) * (1f - INNER)
        else -> (h - 0.5f) * 2f * INNER
    }.coerceIn(-1f, 1f)

    /** Poloha na ose ctverce [-1, 1] -> hodnota napovedy. */
    private fun fromAxis(u: Float, lo: Float, hi: Float): Float = when {
        linear -> 0.5f + u / 2f
        u < -INNER -> (-(u + INNER) / (1f - INNER)) * lo
        u > INNER -> 1f + ((u - INNER) / (1f - INNER)) * (hi - 1f)
        else -> 0.5f + u / (2f * INNER)
    }

    /** Nastavi kulicku podle polohy napovedy (bez volani onChange). */
    fun setHint(x: Float, y: Float) {
        val u = toAxis(x, xMin, xMax)
        val v = toAxis(y, yMin, yMax)
        val n = hypot(u, v)
        val m = max(abs(u), abs(v))
        // Ctverec -> kruh: smer zustane, delka = vetsi ze souradnic.
        val f = if (n > 0f) m / n else 0f
        kx = u * f * reach
        ky = v * f * reach
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        paint.style = Paint.Style.FILL
        paint.color = 0xFF0A1730.toInt()
        canvas.drawCircle(cx, cy, bigR, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d
        paint.color = 0x553B82F6
        canvas.drawCircle(cx, cy, bigR - d / 2f, paint)
        // Vnitrek klavesy: stred kruhu (ctverec [-INNER, INNER]^2 se na kruh premapovava na kruh o polomeru INNER).
        if (!linear) canvas.drawCircle(cx, cy, INNER * reach, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF3B82F6.toInt()
        canvas.drawCircle(cx + kx, cy + ky, knobR, paint)
    }

    @SuppressLint("ClickableViewAccessibility") // ovladani prstem, pro TalkBack je tlacitko Ulozit
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(e.x - cx, e.y - cy) > bigR) return false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {}
            else -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        kx = e.x - cx
        ky = e.y - cy
        val dist = hypot(kx, ky)
        if (dist > reach) {
            kx *= reach / dist
            ky *= reach / dist
        }
        invalidate()
        // Kruh -> ctverec: smer zustane, delka se natahne na vetsi ze souradnic (okraj kruhu = okraj ctverce).
        val a = kx / reach
        val b = ky / reach
        val n = hypot(a, b)
        val m = max(abs(a), abs(b))
        val s = if (m > 0f) n / m else 0f
        onChange(fromAxis(a * s, xMin, xMax), fromAxis(b * s, yMin, yMax))
        return true
    }

    private companion object {
        /** Cast polomeru (na ose), kterou zabira vnitrek klavesy. */
        const val INNER = 0.6f
    }
}
