@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zalozky ve vice radach pod sebou. Vybrana je zalita rtuti: pri prepnuti se rtut ze stare zalozky stahne do kapky,
 * ta pretece (i pres radu) a v nove se zase rozlije. Popisky jsou potomci, kresli se pod nimi. onDraw nealokuje.
 */
@SuppressLint("ViewConstructor")
class MercuryTabs(context: Context) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val tabs = ArrayList<TextView>()
    private val fx = MercuryFx()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var chosen = -1
    private var last = -1

    /** Jak velka byla rtut ve stare zalozce, kdyz prepnuti zacalo (pri rychlem preklikavani mene nez 1). */
    private var startSize = 1f
    private var sizeNew = 1f
    private var run = 1f
    private var base = 0
    private var offText = 0

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = MOVE_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
            run = it.animatedFraction
            apply()
        }
    }

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    /** Zaregistruje popisek; pridat do rady (potomka tohoto pohledu) ho musi volajici. */
    fun register(p: TextView) {
        tabs.add(p)
    }

    /** Barva nevybrane zalozky a jejiho popisku. */
    fun colors(tab: Int, off: Int) {
        base = tab
        offText = off
        apply()
    }

    fun select(i: Int) {
        if (i == chosen) return
        animator.cancel()
        last = chosen
        startSize = sizeNew.coerceIn(0.2f, 1f)
        chosen = i
        for ((j, p) in tabs.withIndex()) p.isSelected = j == i
        if (last >= 0 && width > 0 && isShown && RustBridge.settings.animations) {
            run = 0f
            animator.start()
        } else {
            run = 1f
        }
        apply()
    }

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val c = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** Stara zalozka se vyprazdni v prvni pulce, nova se plni v druhe a na konci se jeste zhoupne. */
    private fun oldSize() = startSize * (1f - smooth(0f, 0.5f, run))

    private fun apply() {
        sizeNew = if (run >= 1f) 1f else {
            val after = ((run - 0.62f) / 0.38f).coerceAtLeast(0f)
            smooth(0.34f, 0.66f, run) + 0.05f * sin(after * 3f * PI.toFloat()) * exp(-3f * after)
        }
        for ((i, p) in tabs.withIndex()) {
            val cover = if (i == chosen) sizeNew else if (i == last && run < 1f) oldSize() else 0f
            p.setTextColor(Theme.blend(offText, ON_METAL, ((cover - 0.35f) / 0.35f).coerceIn(0f, 1f)))
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
    }

    /** Obdelnik zalozky v souradnicich tohoto pohledu. */
    private fun place(i: Int) {
        val p = tabs[i]
        val row = p.parent as View
        rect.set((row.left + p.left).toFloat(), (row.top + p.top).toFloat(), (row.left + p.right).toFloat(), (row.top + p.bottom).toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        for (i in tabs.indices) {
            place(i)
            paint.color = base
            paint.alpha = (tabs[i].alpha * 255f).toInt()
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint)
        }
        if (chosen < 0) return
        val moving = run < 1f && last >= 0
        place(if (moving) last else chosen)
        val ax = rect.centerX()
        val ay = rect.centerY()
        val aw = rect.width() / 2f
        val ah = rect.height() / 2f
        place(chosen)
        fx.draw(
            canvas, ax, ay, aw, ah, if (moving) oldSize() else 0f,
            rect.centerX(), rect.centerY(), rect.width() / 2f, rect.height() / 2f, sizeNew,
            if (moving) smooth(0.08f, 0.62f, run) else 1f, if (moving) smooth(0.2f, 0.74f, run) else 1f,
            if (moving) sin(run * PI.toFloat()) else 0f, run, d,
        )
    }

    private companion object {
        const val MOVE_MS = 900L
        /** Popisek na rtuti je vzdy tmavy (rtut je svetla). */
        const val ON_METAL = 0xFF101216.toInt()
    }
}

/** Rtut: stara zalozka (a), dve kapky na ceste a nova zalozka (b) slite do jednoho tvaru s kovovym leskem. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class MercuryFx : ShaderFx(SRC) {

    /**
     * Stredy a polovicni rozmery obou zalozek, `sa`/`sb` = jak jsou plne (0..1), `m1`/`m2` = kde na ceste jsou kapky (0..1),
     * `drop` = jejich velikost (0..1), `t` = postup kvuli vlneni.
     */
    fun draw(
        canvas: Canvas, ax: Float, ay: Float, aw: Float, ah: Float, sa: Float,
        bx: Float, by: Float, bw: Float, bh: Float, sb: Float,
        m1: Float, m2: Float, drop: Float, t: Float, density: Float,
    ) {
        if (bw <= 0f || bh <= 0f) return
        val r1 = bh * 0.72f * sqrt(drop)
        val r2 = bh * 0.46f * sqrt(drop)
        val x1 = ax + (bx - ax) * m1
        val y1 = ay + (by - ay) * m1
        val x2 = ax + (bx - ax) * m2
        val y2 = ay + (by - ay) * m2
        if (!modern) {
            simple(canvas, ax, ay, aw, ah, sa)
            simple(canvas, bx, by, bw, bh, sb)
            simple(canvas, x1, y1, r1, r1, drop)
            simple(canvas, x2, y2, r2, r2, drop)
            return
        }
        shader.setFloatUniform("a", ax, ay, aw * sa, ah * sqrt(sa))
        shader.setFloatUniform("b", bx, by, bw * sb, bh * sqrt(sb))
        shader.setFloatUniform("m1", x1, y1, r1)
        shader.setFloatUniform("m2", x2, y2, r2)
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("deep", bh)
        shader.setFloatUniform("t", t)
        shader.setFloatUniform("wave", drop)
        val pad = 8f * density
        area(canvas, 0f, 0f, minOf(ax - aw, bx - bw) - pad, minOf(ay - ah, by - bh) - pad, maxOf(ax + aw, bx + bw) + pad, maxOf(ay + ah, by + bh) + pad)
    }

    /** Bez shaderu: stribrny tvar se svetlou linkou. */
    private fun simple(canvas: Canvas, x: Float, y: Float, hw: Float, hh: Float, s: Float) {
        if (s <= 0.02f) return
        val h = hh * sqrt(minOf(s, 1f))
        box.set(x - hw * s, y - h, x + hw * s, y + h)
        ink(0xFFC9CED6.toInt(), 1f)
        canvas.drawRoundRect(box, h, h, paint)
        box.inset(h * 0.12f, h * 0.12f)
        ink(0xFFFFFFFF.toInt(), 0.5f, h * 0.08f)
        canvas.drawRoundRect(box, h, h, paint)
    }

    private companion object {
        const val SRC = """
            uniform float4 a;
            uniform float4 b;
            uniform float3 m1;
            uniform float3 m2;
            uniform float dp;
            uniform float deep;
            uniform float t;
            uniform float wave;

            float pill(float2 p, float4 s) {
                float r = min(s.z, s.w);
                float2 q = abs(p - s.xy) - s.zw + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float join(float x, float y, float k) {
                float h = max(k - abs(x - y), 0.0) / k;
                return min(x, y) - h * h * k * 0.25;
            }

            // Vzdalenost k povrchu; prazdne casti se vynechaji a mala jen lehce prilnou.
            float body(float2 p) {
                float d = b.w > dp ? pill(p, b) : 1000.0;
                if (a.w > dp) d = join(d, pill(p, a), dp * clamp(a.w / dp, 1.0, 14.0));
                if (m1.z > dp) d = join(d, length(p - m1.xy) - m1.z, dp * clamp(m1.z / dp, 1.0, 14.0));
                if (m2.z > dp) d = join(d, length(p - m2.xy) - m2.z, dp * clamp(m2.z / dp, 1.0, 12.0));
                return d;
            }

            // Odraz okoli: nahore svetlo, pod nim tmavy pruh, uprostred klidna stribrna, dole horizont.
            float shine(float y) {
                float v = mix(1.0, 0.5, smoothstep(-1.0, -0.62, y));
                v = mix(v, 0.84, smoothstep(-0.55, -0.12, y));
                v = mix(v, 0.76, smoothstep(0.05, 0.4, y));
                v = mix(v, 0.3, smoothstep(0.45, 0.78, y));
                return mix(v, 0.82, smoothstep(0.86, 1.0, y));
            }

            half4 main(float2 fc) {
                float d = body(fc);
                float al = 1.0 - smoothstep(-0.8, 0.5, d);
                if (al <= 0.0) return half4(0.0);
                float e = dp * 0.8;
                float2 g = float2(body(fc + float2(e, 0.0)) - body(fc - float2(e, 0.0)), body(fc + float2(0.0, e)) - body(fc - float2(0.0, e)));
                g /= max(length(g), 0.0001);
                // Vypoukly okraj, uprostred skoro rovina.
                float rim = 1.0 - clamp(-d / (deep * 0.62), 0.0, 1.0);
                float2 n = g * rim * rim;
                float2 p = fc / dp;
                n += wave * 0.35 * float2(sin(p.y * 0.22 + t * 15.0), sin(p.x * 0.13 - t * 19.0));
                float v = shine(clamp(n.y + n.x * 0.35 + 0.05 * sin(p.x * 0.07 + t * 9.0), -1.0, 1.0));
                float3 col = v * float3(0.95, 0.98, 1.03);
                // Odlesk vlevo nahore.
                col += pow(max(dot(n, float2(-0.55, -0.83)), 0.0), 7.0) * 0.6;
                col = clamp(col, 0.0, 1.0);
                return half4(half3(col * al), half(al));
            }
        """
    }
}
