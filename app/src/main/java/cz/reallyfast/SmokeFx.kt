@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Kour vyberu: jeden mrak, ktery vyplnuje vybrany dil modre. Pri prepnuti z nej vyjede, mezi dily je tmave cerveny a v novem
 * dilu zase zmodra. Sum je predpocitany v dlazdici, takze jeden bod stoji jen tri cteni textury. Na Androidu 12 a starsim
 * jen barevna plocha s oblacky.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class SmokeFx : ShaderFx(SRC) {
    init {
        if (modern) shader.setInputBuffer("tex", BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
    }

    /**
     * Nakresli mrak do plochy `field` (zaobleni `radius`). `cloud` = kde mrak prave je, `a` a `b` = stary a novy dil (v nich je
     * modry), `go` = jak moc je na ceste (0 stoji, 1 uprostred), `v` = hustota, `x0` = kazda lista ma jiny kus mraku.
     */
    fun draw(canvas: Canvas, field: RectF, radius: Float, cloud: RectF, a: RectF, b: RectF, go: Float, density: Float, x0: Float, v: Float, time: Float) {
        if (field.width() <= 0f || field.height() <= 0f || v <= 0f) return
        val unit = UNIT_DP * density
        if (!modern) {
            if (go > 0f) puffs(canvas, field, radius, cloud, unit, time, RED, v * go)
            if (a != b) puffs(canvas, a, radius, cloud, unit, time, AppColors.ACCENT, v)
            puffs(canvas, b, radius, cloud, unit, time, AppColors.ACCENT, v)
            return
        }
        val l = field.left
        val t = field.top
        shader.setFloatUniform("size", field.width(), field.height())
        shader.setFloatUniform("rad", fitRadius(radius, field.width(), field.height()))
        shader.setFloatUniform("cloud", cloud.centerX() - l, cloud.centerY() - t, cloud.width() / 2f, cloud.height() / 2f)
        shader.setFloatUniform("pa", a.centerX() - l, a.centerY() - t, a.width() / 2f, a.height() / 2f)
        shader.setFloatUniform("pb", b.centerX() - l, b.centerY() - t, b.width() / 2f, b.height() / 2f)
        shader.setFloatUniform("go", go)
        shader.setFloatUniform("x0", x0)
        shader.setFloatUniform("unit", unit)
        shader.setFloatUniform("v", v)
        shader.setFloatUniform("t", time)
        shader.setRgb("blue", AppColors.ACCENT)
        shader.setRgb("red", RED)
        area(canvas, l, t, 0f, 0f, field.width(), field.height())
    }

    /** Nahrada pro starsi Android: plocha mraku s oblacky, oriznuta na dany dil. */
    private fun puffs(canvas: Canvas, part: RectF, radius: Float, cloud: RectF, unit: Float, time: Float, color: Int, v: Float) {
        clipKey(canvas, part.left, part.top, part.width(), part.height(), radius)
        val r = cloud.height() / 2f
        ink(Theme.blend(0xFF000000.toInt(), color, 0.5f), v)
        canvas.drawRoundRect(cloud, r, r, paint)
        val count = (cloud.width() / unit * 1.4f).toInt() + 2
        for (i in 0 until count) {
            val x = cloud.left + cloud.width() * (i + 0.5f) / count + sin(time * 0.7f + i * 1.9f) * unit * 0.1f
            val y = cloud.top + cloud.height() * (0.5f + 0.3f * cos(time * 0.6f + i * 2.4f))
            ink(Theme.blend(0xFF000000.toInt(), color, 0.55f + 0.2f * (i % 3)), 0.4f * v)
            canvas.drawCircle(x, y, unit * (0.4f + 0.12f * (i % 2)), paint)
        }
        canvas.restore()
    }

    companion object {
        /** Barva koure na ceste mezi dily. */
        private const val RED = 0xFF8E1420.toInt()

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
            uniform float4 cloud;
            uniform float4 pa;
            uniform float4 pb;
            uniform float go;
            uniform float x0;
            uniform float unit;
            uniform float v;
            uniform float t;
            uniform float3 blue;
            uniform float3 red;

            // Jeden dil mraku ma 32 bodu dlazdice; natoceni schova jeji mrizku.
            float2 tap(float2 p) {
                return float2(tex.eval(float2(0.8 * p.x - 0.6 * p.y, 0.6 * p.x + 0.8 * p.y) * 32.0).rg);
            }

            // Vzdalenost od zaobleneho obdelniku: xy stred, zw polovina rozmeru.
            float away(float2 p, float4 b, float r) {
                float2 q = abs(p - b.xy) - b.zw + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float within(float2 p, float4 b) {
                return 1.0 - smoothstep(-1.0, 0.5, away(p, b, min(b.z, b.w)));
            }

            half4 main(float2 fc) {
                float inside = 1.0 - smoothstep(-1.0, 0.5, away(fc, float4(size * 0.5, size * 0.5), rad));
                float part = max(within(fc, pa), within(fc, pb));

                // Kour jede s mrakem a na ceste se protahuje.
                float2 p = (fc - cloud.xy) / unit;
                p.x *= 1.0 - 0.35 * go;
                p = (p + float2(x0, 0.0)) * 1.5;

                // Kour se prevaluje: zkresleni druhym mrakem, vse pomalu stoupa.
                float2 rise = float2(t * 0.09, t * 0.3);
                float2 warp = tap(p * 0.8 + float2(-t * 0.11, t * 0.17));
                float n = tap(p + 1.9 * warp + rise).x;
                float n2 = tap(p * 1.6 + 2.4 * warp.yx - rise * 0.6 + 11.0).y;

                // Stojici mrak vyplni cely dil, na ceste ma rozplyle okraje a ridka mista mizi prvni.
                float soft = go * unit * 0.75 + 0.01;
                float full = v * (1.0 - smoothstep(-soft * 0.6, soft, away(fc, cloud, min(cloud.z, cloud.w))));
                float cut = 1.0 - 1.3 * full;
                float al = smoothstep(cut, cut + 0.42, n) * min(full * 6.0, 1.0);
                al *= mix(min(go * 4.0, 1.0), 1.0, part);

                float3 c = mix(red, blue, part);
                float shine = mix(0.08, 0.35, part);
                float light = smoothstep(0.2, 0.8, n * 0.62 + n2 * 0.38);
                float3 col = mix(c * 0.24, mix(c, float3(1.0), 0.34 * shine) * 0.86, light);
                // Svetlejsi hreben oblaku.
                col = mix(col, float3(1.0), smoothstep(0.62, 0.85, n) * shine);
                al = clamp(al, 0.0, 1.0) * inside;
                return half4(half3(clamp(col, 0.0, 1.0) * al), half(al));
            }
        """
    }
}

/**
 * Zaklad vyberu s kourem: drzi vybrany dil a cestu mraku mezi dily. Dokud je na obrazovce videt, kour se prevaluje (asi
 * 30 snimku za sekundu). Kolem vybraneho dilu sviti neonova trubice: pri prepnuti stara zhasne a nova se s kratkym bliknutim
 * rozsviti. Potomek jen rekne, kde ktery dil lezi (`place`).
 */
abstract class SmokeLayout(context: Context, count: Int) : LinearLayout(context) {
    protected val d = resources.displayMetrics.density
    private val smoke = SmokeFx()

    /** Kazda lista ukazuje jiny kus mraku. */
    internal var smokeAt = 3.7f * (made++ % 40)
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

    /** Vybrany dil (-1 = zadny) a dil, ze ktereho mrak vyjel. */
    protected var chosen = -1
        private set
    protected var origin = -1
        private set

    /** Prubeh prepnuti 0..1 (1 = mrak stoji ve vybranem dilu). */
    protected var run = 1f
        private set
    private var thick = 0f
    private var thickFrom = 0f
    private val start = RectF()
    private val cloud = RectF()
    private val partA = RectF()
    private val partB = RectF()
    private val field = RectF()
    private val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AppColors.FIELD }

    /** Jak moc trubice kolem dilu sviti (0 zhasnuta .. 1 plne) a odkud bezici prepnuti vyslo. */
    private val level = FloatArray(count)
    private val levelFrom = FloatArray(count)
    private val neon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val neonAt = RectF()
    private val glow = AppColors.ACCENT and 0x00FFFFFF
    private val hot = Theme.blend(AppColors.ACCENT, 0xFFFFFFFF.toInt(), 0.65f) and 0x00FFFFFF

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SWITCH_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
            run = it.animatedFraction
            thick = thickFrom + ((if (chosen < 0) 0f else 1f) - thickFrom) * run
            onRun()
            invalidate()
        }
    }

    init {
        setWillNotDraw(false)
        UiSounds.prepare(context)
    }

    /** Kde lezi dil `i` (v souradnicich teto listy). */
    protected abstract fun place(i: Int, out: RectF)

    /** Prubeh prepnuti se zmenil: stara trubice zhasina hned, nova se rozsviti, az do ni kour vjizdi. */
    private fun onRun() {
        for (i in level.indices) level[i] = if (i == chosen) max(neonOff(levelFrom[i], run), neonOn(run)) else neonOff(levelFrom[i], run)
    }

    /** Posle mrak do dilu `i`; bez animace tam hned stoji. */
    protected fun send(i: Int, animate: Boolean) {
        if (i == chosen) return
        val moving = animate && width > 0 && RustBridge.settings.animations
        if (moving) {
            // Preruseny prejezd pokracuje odtud, kde mrak prave je; modry zustane dil, ke kteremu ma bliz.
            locate()
            if (run >= 1f || nearer(partB, partA)) origin = chosen
            start.set(cloud)
        }
        animator.cancel()
        level.copyInto(levelFrom)
        chosen = i
        if (moving && origin == i) origin = -1
        if (moving) {
            thickFrom = thick
            run = 0f
            animator.start()
        } else {
            origin = -1
            run = 1f
            thick = if (i < 0) 0f else 1f
            onRun()
            invalidate()
        }
    }

    /** Prave spustene prepnuti pokracuje, jako by bezelo uz `ms` (zacalo na predchozi obrazovce). */
    internal fun resume(ms: Long) {
        if (animator.isRunning) animator.currentPlayTime = ms.coerceIn(0L, SWITCH_MS)
    }

    private fun nearer(a: RectF, b: RectF) =
        abs(a.centerX() - cloud.centerX()) + abs(a.centerY() - cloud.centerY()) <= abs(b.centerX() - cloud.centerX()) + abs(b.centerY() - cloud.centerY())

    /** Spocita dily a misto mraku pro soucasny prubeh. */
    private fun locate() {
        if (chosen >= 0) place(chosen, partB)
        if (origin >= 0) place(origin, partA) else partA.set(partB)
        if (chosen < 0) partB.set(partA)
        if (run >= 1f || start.isEmpty || thickFrom <= 0f) {
            cloud.set(partB)
            return
        }
        val x = run * run * (3f - 2f * run)
        cloud.set(
            start.left + (partB.left - start.left) * x, start.top + (partB.top - start.top) * x,
            start.right + (partB.right - start.right) * x, start.bottom + (partB.bottom - start.bottom) * x,
        )
    }

    /** Podklad listy a mrak; stojici mrak se pocita jen ve svem dilu, na ceste v cele liste. */
    protected fun drawSmoke(canvas: Canvas, radius: Float) {
        field.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(field, radius, radius, plate)
        locate()
        val go = if (run >= 1f || thickFrom <= 0f || chosen < 0) 0f else sin(run * PI.toFloat())
        if (go <= 0f) smoke.draw(canvas, partB, partB.height() / 2f, cloud, partB, partB, 0f, d, smokeAt, thick, smokeTime())
        else smoke.draw(canvas, field, radius, cloud, partA, partB, go, d, smokeAt, thick, smokeTime())
    }

    /** Neonove trubice kolem dilu; zar tvori `rings` soustrednych obrysu, ktere se k trubici scitaji (kazdy sili `ring`). */
    protected fun drawNeon(canvas: Canvas, rings: Int, ring: Float) {
        for (i in level.indices) {
            val v = level[i]
            if (v <= 0f) continue
            place(i, neonAt)
            for (k in rings downTo 1) tube(canvas, 2f + k * 1.7f, glow, ring * v)
            tube(canvas, 2.4f, glow, v)
            tube(canvas, 1.1f, hot, v)
        }
    }

    private fun tube(canvas: Canvas, wide: Float, rgb: Int, a: Float) {
        neon.strokeWidth = wide * d
        neon.color = rgb or ((255f * a).toInt().coerceIn(0, 255) shl 24)
        val r = neonAt.height() / 2f
        canvas.drawRoundRect(neonAt, r, r, neon)
    }

    /** Cas koure v sekundach; bez animaci stoji. */
    private fun smokeTime() = if (RustBridge.settings.animations) (SystemClock.uptimeMillis() % 3_600_000L) / 1000f else 12f

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        roll(isVisible && RustBridge.settings.animations)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        roll(false)
        if (animator.isRunning) animator.end()
    }

    private fun roll(on: Boolean) {
        if (rolling == on) return
        rolling = on
        removeCallbacks(tick)
        if (on) postOnAnimation(tick)
    }

    companion object {
        /** Jak dlouho mrak jede z dilu do dilu. */
        const val SWITCH_MS = 900L
        private const val TICK_MS = 33L
        private const val STRIKE_AT = 0.45f
        private var made = 0

        /** Zhasinani svetla, ktere svitilo na `from`, v prubehu prepnuti `run`. */
        internal fun neonOff(from: Float, run: Float) = from * (1f - run / 0.3f).coerceAtLeast(0f)

        /** Rozsviceni v prubehu prepnuti: dve kratka bliknuti a pak plynuly nabeh. */
        internal fun neonOn(run: Float): Float {
            val x = (run - STRIKE_AT) / (1f - STRIKE_AT)
            return when {
                x <= 0f -> 0f
                x < 0.14f -> 0.75f * x / 0.14f
                x < 0.24f -> 0.18f
                x < 0.38f -> 0.9f
                x < 0.46f -> 0.35f
                else -> 0.35f + 0.65f * ((x - 0.46f) / 0.4f).coerceAtMost(1f)
            }
        }
    }
}
