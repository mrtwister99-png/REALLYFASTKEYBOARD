@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.widget.LinearLayout
import kotlin.math.cos
import kotlin.math.sin

/**
 * Kour vyberu: jeden spolecny mrak pres celou listu (tmave cerveny) a tentyz mrak modre ve vybranem dilu. Pri vyberu
 * se dil zahali, pri odchodu modrou odfoukne vitr smerem k novemu dilu. Sum je predpocitany v dlazdici, takze jeden bod
 * stoji jen tri cteni textury. Na Androidu 12 a starsim jen barevna plocha s oblacky.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class SmokeFx : ShaderFx(SRC) {
    init {
        if (modern) shader.setInputBuffer("tex", BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
    }

    /**
     * `x0` = posun mraku (kazda lista ma jiny kus), `v` = hustota (0..1), `blow` = kam prave odfukuje (-1 vlevo, 1 vpravo,
     * 0 = nemizi), `time` = cas v sekundach, `shine` = jak bile jsou hrebeny.
     */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, x0: Float, v: Float, blow: Float, time: Float, color: Int, shine: Float) {
        if (w <= 0f || h <= 0f || v <= 0f) return
        val unit = UNIT_DP * density
        if (!modern) {
            clipKey(canvas, left, top, w, h, radius)
            ink(Theme.blend(0xFF000000.toInt(), color, 0.5f), v)
            canvas.drawRect(left, top, left + w, top + h, paint)
            val count = (w / unit * 1.4f).toInt() + 2
            for (i in 0 until count) {
                val x = left + w * (i + 0.5f) / count + blow * (1f - v) * w + sin(time * 0.7f + i * 1.9f) * 5f * density
                val y = top + h * (0.5f + 0.3f * cos(time * 0.6f + i * 2.4f))
                ink(Theme.blend(0xFF000000.toInt(), color, 0.55f + 0.2f * (i % 3)), 0.4f * v)
                canvas.drawCircle(x, y, unit * (0.4f + 0.12f * (i % 2)), paint)
            }
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("origin", x0 + left / unit, top / unit)
        shader.setFloatUniform("unit", unit)
        shader.setFloatUniform("v", v)
        shader.setFloatUniform("t", time)
        shader.setFloatUniform("blow", blow)
        shader.setFloatUniform("shine", shine)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    companion object {
        /** Tmave cerveny kour mimo vybrany dil. */
        const val RED = 0xFF78101A.toInt()

        /** Velikost oblaku nezavisi na velikosti listy. */
        private const val UNIT_DP = 44f
        private const val SIDE = 256

        /** Dlazdice se dvema ruznymi mraky (cervena a zelena slozka), na okrajich navazuje. */
        private val tile: Bitmap by lazy(LazyThreadSafetyMode.NONE) {
            val sum = Array(2) { FloatArray(SIDE * SIDE) }
            for ((k, out) in sum.withIndex()) {
                var cells = 8
                for (part in floatArrayOf(0.5f, 0.27f, 0.15f, 0.08f)) {
                    val grid = FloatArray(cells * cells) { sparkRand(cells * 31 + k, it, 41) }
                    val step = SIDE / cells
                    for (y in 0 until SIDE) for (x in 0 until SIDE) {
                        val gx = x / step
                        val gy = y / step
                        val fx = smooth((x % step) / step.toFloat())
                        val fy = smooth((y % step) / step.toFloat())
                        val nx = (gx + 1) % cells
                        val ny = (gy + 1) % cells * cells
                        val a = grid[gy * cells + gx] + (grid[gy * cells + nx] - grid[gy * cells + gx]) * fx
                        val b = grid[ny + gx] + (grid[ny + nx] - grid[ny + gx]) * fx
                        out[y * SIDE + x] += part * (a + (b - a) * fy)
                    }
                    cells *= 2
                }
            }
            val pixels = IntArray(SIDE * SIDE) {
                0xFF000000.toInt() or ((sum[0][it] * 255f).toInt().coerceIn(0, 255) shl 16) or ((sum[1][it] * 255f).toInt().coerceIn(0, 255) shl 8)
            }
            Bitmap.createBitmap(pixels, SIDE, SIDE, Bitmap.Config.ARGB_8888)
        }

        private fun smooth(x: Float) = x * x * (3f - 2f * x)

        private const val SRC = """
            uniform shader tex;
            uniform float2 size;
            uniform float rad;
            uniform float2 origin;
            uniform float unit;
            uniform float v;
            uniform float t;
            uniform float blow;
            uniform float shine;
            uniform float3 c;

            // Jeden dil mraku ma 32 bodu dlazdice; natoceni schova jeji mrizku.
            float2 tap(float2 p) {
                return float2(tex.eval(float2(0.8 * p.x - 0.6 * p.y, 0.6 * p.x + 0.8 * p.y) * 32.0).rg);
            }

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                float open = 1.0 - v;
                float gust = abs(blow);
                float2 p = fc / unit;
                // Odfouknuti: kour ujizdi do strany a protahuje se.
                p.x = p.x * (1.0 - 0.45 * gust * open) - blow * open * 2.6;
                p = (p + origin) * 1.5;

                // Kour se prevaluje: zkresleni druhym mrakem, vse pomalu stoupa.
                float2 rise = float2(t * 0.09, t * 0.3);
                float2 warp = tap(p * 0.8 + float2(-t * 0.11, t * 0.17));
                float n = tap(p + 1.9 * warp + rise).x;
                float n2 = tap(p * 1.6 + 2.4 * warp.yx - rise * 0.6 + 11.0).y;

                // Houstnuti: ridka mista se zaplni posledni.
                float cut = 1.0 - 1.3 * v;
                float al = smoothstep(cut, cut + 0.42, n);
                // Pri odfouknuti mizi dil od navetrne strany.
                float along = blow < 0.0 ? 1.0 - fc.x / size.x : fc.x / size.x;
                al *= mix(1.0, smoothstep(open * 1.5 - 0.5, open * 1.5, along), gust);

                float light = smoothstep(0.2, 0.8, n * 0.62 + n2 * 0.38);
                float3 col = mix(c * 0.24, mix(c, float3(1.0), 0.34 * shine) * 0.86, light);
                // Svetlejsi hreben oblaku.
                col = mix(col, float3(1.0), smoothstep(0.62, 0.85, n) * shine);
                al = clamp(al, 0.0, 1.0) * inside * min(v * 8.0, 1.0);
                return half4(half3(clamp(col, 0.0, 1.0) * al), half(al));
            }
        """
    }
}

/** Zaklad vyberu s kourem: dokud je na obrazovce videt, kour se prevaluje (asi 30 snimku za sekundu). */
abstract class SmokeLayout(context: Context) : LinearLayout(context) {
    protected val d = resources.displayMetrics.density
    protected val smoke = SmokeFx()

    /** Kazda lista ukazuje jiny kus mraku. */
    protected val smokeAt = 3.7f * (made++ % 40)
    private val seen = android.graphics.Rect()
    private var rolling = false
    private val tick = object : Runnable {
        override fun run() {
            if (!rolling) return
            // Lista odrolovana mimo obrazovku se neprekresluje.
            if (getGlobalVisibleRect(seen)) invalidate()
            postOnAnimationDelayed(this, TICK_MS)
        }
    }

    init {
        setWillNotDraw(false)
        UiSounds.prepare(context)
    }

    /** Cas koure v sekundach; bez animaci stoji. */
    protected fun smokeTime() = if (RustBridge.settings.animations) (SystemClock.uptimeMillis() % 3_600_000L) / 1000f else 12f

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        roll(isVisible && RustBridge.settings.animations)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        roll(false)
    }

    private fun roll(on: Boolean) {
        if (rolling == on) return
        rolling = on
        removeCallbacks(tick)
        if (on) postOnAnimation(tick)
    }

    private companion object {
        const val TICK_MS = 33L
        var made = 0
    }
}
