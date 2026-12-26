@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Vyber jednoho stavu v jedne zaoblene liste. Vybrany dil vyplnuji ctverecky jako u efektu Pixelious: pri prepnuti
 * vypln stareho dilu sleze dolu a v novem vyroste odspodu. Popisky jsou obycejne TextView (kvuli odecitaci obrazovky).
 */
@SuppressLint("ViewConstructor")
class StateBar(context: Context, names: List<String>, private val onPick: (Int) -> Unit) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val labels = ArrayList<TextView>()
    private val fx = PixelRiseFx()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    // Vyska vyplne kazdeho dilu (0 prazdny .. 1 plny) a hodnota, ze ktere bezici prepnuti vyslo.
    private val level = FloatArray(names.size)
    private val from = FloatArray(names.size)
    private var chosen = 0
    private var barColor = 0
    private var fillColor = 0
    private var offText = 0
    private var onText = 0

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SWITCH_MS
        interpolator = DecelerateInterpolator(1.3f)
        addUpdateListener { a ->
            val t = a.animatedFraction
            for (i in level.indices) level[i] = from[i] + ((if (i == chosen) 1f else 0f) - from[i]) * t
            apply()
        }
    }

    init {
        setWillNotDraw(false)
        isBaselineAligned = false
        for ((i, name) in names.withIndex()) {
            val p = TextView(context)
            p.text = name
            p.gravity = Gravity.CENTER
            p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            p.maxLines = 2
            p.ellipsize = TextUtils.TruncateAt.END
            p.setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
            p.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            p.setOnClickListener { pick(i) }
            labels.add(p)
            addView(p, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        level[0] = 1f
        labels[0].isSelected = true
    }

    /** Barvy listy, vyplne a popisku (mimo vypln a na ni). */
    fun colors(bar: Int, fill: Int, off: Int, on: Int) {
        barColor = bar
        fillColor = fill
        offText = off
        onText = on
        apply()
    }

    private fun pick(i: Int) {
        if (i == chosen) return
        chosen = i
        for ((j, p) in labels.withIndex()) p.isSelected = j == i
        animator.cancel()
        if (RustBridge.settings.animations) {
            level.copyInto(from)
            animator.start()
        } else {
            for (j in level.indices) level[j] = if (j == i) 1f else 0f
            apply()
        }
        onPick(i)
    }

    /** Popisek zmeni barvu, kdyz vypln prochazi jeho stredem. */
    private fun apply() {
        for ((i, p) in labels.withIndex()) p.setTextColor(Theme.blend(offText, onText, ((level[i] - 0.3f) / 0.3f).coerceIn(0f, 1f)))
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        rect.set(0f, 0f, width.toFloat(), h)
        paint.style = Paint.Style.FILL
        paint.color = barColor
        canvas.drawRoundRect(rect, h / 2f, h / 2f, paint)
        val gap = GAP_DP * d
        for (i in level.indices) {
            val v = level[i]
            if (v <= 0f) continue
            val p = labels[i]
            val l = p.left + gap
            val w = p.width - 2f * gap
            val fh = h - 2f * gap
            fx.draw(canvas, l, gap, w, fh, fh / 2f, (w / (CELL_DP * d)).roundToInt().coerceAtLeast(1), i, v, fillColor)
            // Tenky obrys jako u ostatnich vybranych tlacitek.
            val sw = maxOf(1f, 0.75f * d)
            rect.set(l + sw / 2f, gap + sw / 2f, l + w - sw / 2f, gap + fh - sw / 2f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = sw
            paint.color = (onText and 0x00FFFFFF) or ((255f * v).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRoundRect(rect, fh / 2f, fh / 2f, paint)
        }
    }

    private companion object {
        const val SWITCH_MS = 620L
        const val GAP_DP = 3f
        const val CELL_DP = 6f
    }
}

/** Vypln ze ctverecku, ktera roste odspodu; na Androidu 12 a starsim ji nahradi obycejne ctverecky. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class PixelRiseFx : ShaderFx(SRC) {

    /** `columns` ctverecku na sirku, `v` = vyska vyplne 0..1. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, columns: Int, seed: Int, v: Float, color: Int) {
        if (w <= 0f || h <= 0f) return
        if (!modern) {
            simple(canvas, left, top, w, h, radius, columns, seed, v, color)
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("cell", w / columns)
        shader.setFloatUniform("seed", seed.toFloat())
        shader.setFloatUniform("v", v)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private fun simple(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, columns: Int, seed: Int, v: Float, color: Int) {
        val cell = w / columns
        val rows = ceil(h / cell).toInt()
        clipKey(canvas, left, top, w, h, radius)
        for (row in 0 until rows) for (col in 0 until columns) {
            val at = row * columns + col
            val up = (rows - 1 - row) / rows.toFloat()
            if (v * (1f + SPREAD + BIRTH) - up - sparkRand(seed, at, 21) * SPREAD <= BIRTH / 2f) continue
            val tone = sparkRand(seed, at, 22) - 0.5f
            ink(Theme.blend(color, if (tone < 0f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), kotlin.math.abs(tone) * 0.4f), 1f)
            // O vlas vetsi, at mezi ctverecky neprosvita pozadi.
            canvas.drawRect(left + col * cell, top + row * cell, left + (col + 1) * cell + 0.5f, top + (row + 1) * cell + 0.5f, paint)
        }
        canvas.restore()
    }

    private companion object {
        /** Rozhazeni hrany vyplne a doba zrodu ctverecku (v dilech vysky); stejna cisla jsou i v shaderu. */
        const val SPREAD = 0.45f
        const val BIRTH = 0.25f
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float cell;
            uniform float seed;
            uniform float v;
            uniform float3 c;

            float rnd(float2 p, float salt) {
                float3 q = fract(float3(p.xyx) * 0.1031 + (seed * 0.137 + salt) * 0.1137);
                q += dot(q, q.yzx + 33.33);
                return fract((q.x + q.y) * q.z);
            }

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                float2 id = floor(fc / cell);
                float2 f = fract(fc / cell) - 0.5;

                // Rada od spodu 0..1: spodni ctverecky se rodi prvni a mizi posledni.
                float rows = ceil(size.y / cell);
                float up = (rows - 1.0 - id.y) / rows;
                float born = clamp((v * 1.7 - up - rnd(id, 1.0) * 0.45) / 0.25, 0.0, 1.0);
                if (born <= 0.0) return half4(0.0);
                float x = born - 1.0;
                float s = 1.0 + 2.7 * x * x * x + 1.7 * x * x;

                float edge = (max(abs(f.x), abs(f.y)) - 0.5 * s) * cell - 0.7 * min(s, 1.0);
                float mask = 1.0 - smoothstep(-0.5, 0.5, edge);

                // Odstiny jsou mirnejsi nez na klavese, aby byl popisek dobre citelny.
                float tone = rnd(id, 4.0) - 0.5;
                tone += 0.25 * (1.0 - v) * sin(v * 18.0 + rnd(id, 5.0) * 6.2832);
                float3 col = tone < 0.0 ? mix(c, float3(0.0), -tone * 0.42) : mix(c, float3(1.0), tone * 0.3);

                float2 g = f / max(s, 0.001);
                col = mix(col, float3(1.0), smoothstep(0.28, 0.46, max(-g.x, -g.y)) * 0.16);
                col = mix(col, float3(0.0), smoothstep(0.28, 0.46, max(g.x, g.y)) * 0.18);

                // Zablesk na hrane vyplne.
                col = mix(col, float3(1.0), (1.0 - born) * 0.85);
                float al = inside * mask;
                return half4(half3(col * al), half(al));
            }
        """
    }
}
