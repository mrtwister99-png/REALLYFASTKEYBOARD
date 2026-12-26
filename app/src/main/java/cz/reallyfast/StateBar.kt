@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/** Cim se vybrany dil listy plni a jak dlouho prepnuti trva. */
enum class BarFill(val ms: Long) { PIXELS(620L), WATER(1500L), MATRIX(1100L), SMOKE(1300L) }

/**
 * Vyber jedne moznosti v jedne zaoblene liste. Vybrany dil neco vyplnuje (`BarFill`): ctverecky a voda ve starem dilu
 * slezou dolu a v novem vyrostou odspodu, znaky v obou padaji shora a kour se ze stareho
 * dilu odfoukne a novy zahali. Popisky jsou obycejne TextView (kvuli odecitaci obrazovky).
 */
@SuppressLint("ViewConstructor")
class StateBar(context: Context, names: List<String>, private val kind: BarFill, private val onPick: (Int) -> Unit) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val labels = ArrayList<TextView>()
    private val pixels = if (kind == BarFill.PIXELS) PixelRiseFx() else null
    private val pool = if (kind == BarFill.WATER) WaterFx() else null
    private val rain = if (kind == BarFill.MATRIX) MatrixFx() else null
    private val smoke = if (kind == BarFill.SMOKE) SmokeFx() else null

    /** Vypln je tmava bez ohledu na akcent: popisek na ni je bily se stinem a obrys ma barvu vyplne. */
    private val dark = rain != null || smoke != null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    // Vyska vyplne kazdeho dilu (0 prazdny .. 1 plny) a hodnota, ze ktere bezici prepnuti vyslo.
    private val level = FloatArray(names.size)
    private val from = FloatArray(names.size)
    private var chosen = 0

    // Cas vlneni v sekundach (po dobehnuti stoji) a jak moc se hladina prave houpe (0..1).
    private var waveTime = 0f
    private var waveFrom = 0f
    private var swing = 0f
    private var barColor = 0
    private var fillColor = 0
    private var offText = 0
    private var onText = 0

    private val decel = DecelerateInterpolator(1.3f)
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = kind.ms
        interpolator = LinearInterpolator()
        addUpdateListener { a ->
            val run = a.animatedFraction
            // Voda je natekla driv, nez se hladina uklidni.
            val t = when (kind) {
                BarFill.WATER -> smooth(run / WATER_FILL)
                BarFill.MATRIX -> run
                BarFill.SMOKE -> smooth(run / SMOKE_IN)
                BarFill.PIXELS -> decel.getInterpolation(run)
            }
            waveTime = waveFrom + decel.getInterpolation(run) * kind.ms / 1000f
            swing = (run / 0.12f).coerceAtMost(1f) * (1f - run) * (1f - run * 0.4f)
            for (i in level.indices) level[i] = from[i] + ((if (i == chosen) 1f else 0f) - from[i]) * t
            apply()
        }
    }

    /** Znaky padaji a kour se prevaluje, dokud je lista videt; za prepnuti hodiny posouva `animator`. */
    private var falling = false
    private var tickAt = 0L
    private val tick = object : Runnable {
        override fun run() {
            if (!falling) return
            val now = SystemClock.uptimeMillis()
            if (!animator.isRunning) {
                waveTime += (now - tickAt).coerceAtMost(100L) / 1000f
                invalidate()
            }
            tickAt = now
            postOnAnimationDelayed(this, TICK_MS)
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
        onText = if (dark) 0xFFFFFFFF.toInt() else on
        apply()
    }

    /** Vybere dil bez ohlaseni (vyber se zmenil jinde); animuje se, jen kdyz je lista videt. */
    fun select(i: Int) {
        if (i != chosen) choose(i, isShown && width > 0)
    }

    private fun pick(i: Int) {
        if (i == chosen) return
        choose(i, true)
        onPick(i)
    }

    private fun choose(i: Int, animate: Boolean) {
        chosen = i
        for ((j, p) in labels.withIndex()) p.isSelected = j == i
        animator.cancel()
        if (animate && RustBridge.settings.animations) {
            level.copyInto(from)
            waveFrom = waveTime
            animator.start()
        } else {
            for (j in level.indices) level[j] = if (j == i) 1f else 0f
            swing = 0f
            apply()
        }
    }

    private fun smooth(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** Popisek zmeni barvu, kdyz vypln prochazi jeho stredem. */
    private fun apply() {
        if (dark) for ((i, p) in labels.withIndex()) {
            // Tmava zare oddeli popisek od vyplne za nim.
            val lit = level[i] > 0.4f
            if (lit != (p.shadowRadius > 0f)) p.setShadowLayer(if (lit) 4f * d else 0f, 0f, 0f, 0xFF000000.toInt())
        }
        for ((i, p) in labels.withIndex()) p.setTextColor(Theme.blend(offText, onText, ((level[i] - 0.3f) / 0.3f).coerceIn(0f, 1f)))
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        fall(isVisible && dark && RustBridge.settings.animations)
    }

    private fun fall(on: Boolean) {
        if (falling == on) return
        falling = on
        removeCallbacks(tick)
        if (on) {
            tickAt = SystemClock.uptimeMillis()
            postOnAnimation(tick)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        fall(false)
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
            pool?.draw(canvas, l, gap, w, fh, fh / 2f, d, v, waveTime + i * 1.7f, swing, fillColor)
            rain?.draw(canvas, l, gap, w, fh, fh / 2f, d, i, v, i != chosen, waveTime, fillColor)
            smoke?.draw(canvas, l, gap, w, fh, fh / 2f, d, v, if (i == chosen) 0f else if (i < chosen) 1f else -1f, waveTime + i * 2.3f, fillColor)
            pixels?.draw(canvas, l, gap, w, fh, fh / 2f, (w / (CELL_DP * d)).roundToInt().coerceAtLeast(1), i, v, fillColor)
            // Tenky obrys jako u ostatnich vybranych tlacitek.
            val sw = maxOf(1f, 0.75f * d)
            rect.set(l + sw / 2f, gap + sw / 2f, l + w - sw / 2f, gap + fh - sw / 2f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = sw
            paint.color = ((if (dark) fillColor else onText) and 0x00FFFFFF) or ((255f * v).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRoundRect(rect, fh / 2f, fh / 2f, paint)
        }
    }

    private companion object {
        const val WATER_FILL = 0.6f
        const val SMOKE_IN = 0.9f
        const val GAP_DP = 3f
        const val CELL_DP = 6f
        const val TICK_MS = 33L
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

/** Voda v dilu listy: hladina se zvlni, stoupa s ni par bublin; na Androidu 12 a starsim jen barevna plocha s vlnkou. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class WaterFx : ShaderFx(SRC) {
    private val wave = Path()

    /** `v` = kolik je napusteno (0..1), `time` = cas vlneni v sekundach, `swing` = jak moc se hladina houpe (0..1). */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, v: Float, time: Float, swing: Float, color: Int) {
        if (w <= 0f || h <= 0f) return
        if (!modern) {
            simple(canvas, left, top, w, h, radius, density, v, time, swing, color)
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("v", v)
        shader.setFloatUniform("t", time)
        shader.setFloatUniform("swing", swing)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private fun simple(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, v: Float, time: Float, swing: Float, color: Int) {
        val amp = density * (0.9f + 3.2f * swing) * (v * 5f).coerceAtMost(1f)
        val level = top + h * (1f - FULL * v)
        clipKey(canvas, left, top, w, h, radius)
        wave.rewind()
        wave.moveTo(left, top + h)
        for (i in 0..STEPS) {
            val x = i / STEPS.toFloat()
            wave.lineTo(left + x * w, level + amp * sin(x * 7.5f + time * 5f))
        }
        wave.lineTo(left + w, top + h)
        wave.close()
        ink(color, 1f)
        canvas.drawPath(wave, paint)
        canvas.restore()
    }

    private companion object {
        /** Plny dil ma hladinu kousek pod hornim okrajem, aby bylo videt, ze je to voda; stejne cislo je i v shaderu. */
        const val FULL = 0.86f
        const val STEPS = 24
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float dp;
            uniform float v;
            uniform float t;
            uniform float swing;
            uniform float3 c;

            float rnd(float n) { return fract(sin(n * 91.345) * 47453.5453); }

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                // Hladina: dve vlny a naklon; u dna se zmensi, aby po vypusteni nic nezbylo.
                float x = fc.x / size.x;
                float amp = dp * min(v * 5.0, 1.0);
                float level = size.y * (1.0 - 0.86 * v);
                float tilt = (x - 0.5) * sin(t * 6.5) * swing * 9.0;
                float front = level + amp * ((0.9 + 2.2 * swing) * sin(x * 7.5 + t * 5.0) + (0.4 + 1.1 * swing) * sin(x * 13.0 - t * 7.0) + tilt);
                float back = level + amp * ((1.3 + 2.4 * swing) * sin(x * 6.2 - t * 4.2 + 2.1) - 1.2 - tilt * 0.6);

                float inFront = smoothstep(-0.7, 0.7, fc.y - front);
                float inBack = smoothstep(-0.7, 0.7, fc.y - back);

                // Hloubka: nahore svetlejsi, u dna tmavsi, a jemne svetelne pruhy.
                float deep = clamp((fc.y - front) / size.y, 0.0, 1.0);
                float3 col = mix(mix(c, float3(1.0), 0.14), mix(c, float3(0.0), 0.3), deep);
                float2 p = fc / (dp * 9.0);
                float ray = sin(p.x * 1.3 + sin(p.y * 1.1 + t * 1.6) * 1.4) * sin(p.y * 1.7 - p.x * 0.5 + t * 1.2);
                col = mix(col, float3(1.0), smoothstep(0.45, 1.0, ray) * 0.12);

                // Bubliny stoupaji ke hladine; je jich videt nejvic, kdyz se voda houpe.
                for (int i = 0; i < 7; i++) {
                    float n = float(i) + 1.0;
                    float rise = fract(rnd(n) + t * (0.35 + 0.4 * rnd(n + 20.0)));
                    float2 at = float2(size.x * (0.12 + 0.76 * rnd(n + 40.0)) + sin(t * 5.0 + n * 2.0) * dp * 1.2, mix(size.y, front, rise));
                    float r = dp * (1.0 + 1.5 * rnd(n + 60.0));
                    float ring = abs(length(fc - at) - r);
                    col = mix(col, float3(1.0), (1.0 - smoothstep(0.0, dp * 0.6, ring)) * (0.12 + 0.6 * min(swing * 2.0, 1.0)) * (1.0 - rise * 0.5));
                }

                // Svetla linka na hladine.
                float line = 1.0 - smoothstep(0.0, dp * 1.3, abs(fc.y - front - dp * 0.5));
                col = mix(col, float3(1.0), line * 0.6);

                float3 far = mix(c, float3(1.0), 0.3);
                float al = max(inFront, inBack * 0.45);
                col = mix(far, col, inFront);
                al *= inside * min(v * 20.0, 1.0);
                return half4(half3(col * al), half(al));
            }
        """
    }
}
