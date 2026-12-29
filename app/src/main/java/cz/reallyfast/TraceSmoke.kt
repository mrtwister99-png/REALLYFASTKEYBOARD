package cz.reallyfast

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Key
import kotlin.math.min
import kotlin.math.sin

// Stopa "Kour": projeta klavesa se zahali kourem, ten stoupa vzhuru, roztahuje se a zmizi. Kresleni nealokuje.

/** Cista logika (test ShapesTest): prubeh jednoho oblacku. */
internal object SmokePuff {
    const val COUNT = 9
    /** Prvnich par oblacku klavesu zahali hned, dalsi se z ni jeste chvili kouri. */
    private const val COVER = 3
    const val LAST_MS = 480L
    const val LIFE_MS = 1300L
    const val TOTAL_MS = LAST_MS + LIFE_MS

    fun birth(i: Int): Long = if (i < COVER) i * 40L else (i - COVER + 1) * LAST_MS / (COUNT - COVER)

    /** Doba zivota oblacku: nahoda 0..1 ji zkrati nejvys o tretinu. */
    fun life(rnd: Float): Float = LIFE_MS * (1f - 0.33f * rnd)

    /** Hustota 0..1 v case q = 0..1: rychle zhoustne, pozvolna se rozplyne. */
    fun alpha(q: Float): Float = when {
        q <= 0f || q >= 1f -> 0f
        q < 0.14f -> q / 0.14f
        else -> { val f = (q - 0.14f) / 0.86f; (1f - f) * (1f - f) * (1f + 0.6f * f) }
    }
}

/** Textury oblacku a kresleni; vytvori se pri zmene nastaveni, ne pri kresleni. */
internal class TraceSmoke {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    /** Oblacky jedne klavesy; vraci false, kdyz uz kour zmizel. Barva `c2` (0 = neni) se strida s `c1`. */
    fun draw(canvas: Canvas, k: Key, seed: Int, t: Long, c1: Int, c2: Int, size: Float, rise: Float): Boolean {
        if (t >= SmokePuff.TOTAL_MS) return false
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        for (i in 0 until SmokePuff.COUNT) {
            val age = t - SmokePuff.birth(i)
            if (age <= 0L) continue
            val q = age / SmokePuff.life(sparkRand(seed, i, 1))
            val a = SmokePuff.alpha(q)
            if (a <= 0f) continue
            // Kour nejdriv visi na klavese, pak se odlepi a stoupa; do stran plapola jako plamen.
            val lift = q * q * (0.55f + 0.45f * q)
            val side = sparkRand(seed, i, 2) - 0.5f
            val x = cx + side * size * 0.9f + sin(q * 9f + i * 1.7f) * size * 0.3f * q
            val y = cy + (sparkRand(seed, i, 3) - 0.35f) * size * 0.6f - lift * rise * (0.75f + 0.5f * sparkRand(seed, i, 4))
            val r = size * (0.5f + 0.75f * q) * (0.8f + 0.4f * sparkRand(seed, i, 5)) * (1f + 0.1f * sin(q * 15f + i * 2.3f))
            val c = if (c2 != 0 && i % 2 == 1) c2 else c1
            val light = Theme.blend(c, 0xFFFFFFFF.toInt(), 0.28f * sparkRand(seed, i, 6))
            paint.color = (light and 0x00FFFFFF) or ((190f * a).toInt().coerceIn(0, 255) shl 24)
            dst.set(-r, -r, r, r)
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(360f * sparkRand(seed, i, 7) + 70f * q * (if (i % 2 == 0) 1f else -1f))
            canvas.drawBitmap(puffs[i % puffs.size], null, dst, paint)
            canvas.restore()
        }
        return true
    }

    companion object {
        private const val SIDE = 96

        /** Tri ruzne chomace slozene z mekkych kouli; jen pruhlednost, barvu da stetec. */
        private val puffs: Array<Bitmap> by lazy(LazyThreadSafetyMode.NONE) {
            Array(3) { n ->
                val b = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ALPHA_8)
                val canvas = Canvas(b)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 16) {
                    val r = SIDE * (0.13f + 0.13f * sparkRand(n, i, 21))
                    val far = (SIDE / 2f - r) * sparkRand(n, i, 22)
                    val turn = 6.2832f * sparkRand(n, i, 23)
                    val x = SIDE / 2f + far * sin(turn)
                    val y = SIDE / 2f + far * sin(turn + 1.5708f)
                    p.shader = RadialGradient(x, y, r, Color.argb(120, 0, 0, 0), 0, Shader.TileMode.CLAMP)
                    canvas.drawCircle(x, y, r, p)
                }
                b
            }
        }

        fun warm() { puffs.size }
    }
}

/** Kouri se prave nektera klavesa? */
internal fun KeyboardView.smokeShown(): Boolean {
    if (!traceSmoke) return false
    for (i in keys.indices) if (keys[i].smoking()) return true
    return false
}

/** Klavesa se prave zakourila. */
internal fun KeyboardView.startSmoke(k: Key) {
    if (!traceSmoke) return
    // Kour z minuleho tahu se dokouri vedle noveho; kdyz neni volne misto, skonci nejstarsi.
    var slot = 0
    for (i in 0 until SMOKE_SLOTS) {
        if (k.smokeAt[i] < k.smokeAt[slot]) slot = i
    }
    k.smokeAt[slot] = SystemClock.uptimeMillis()
    k.smokeSeed[slot] = random.nextInt(1 shl 20)
    k.smokeAlt[slot] = isSecond(C2_TRACE_KEY, k.passSeq)
}

internal fun Key.smoking(): Boolean {
    for (at in smokeAt) if (at != 0L) return true
    return false
}

internal fun Key.clearSmoke() = smokeAt.fill(0L)

/** Kour ze vsech projetych klaves (nad klavesami, pod znaky). Vraci true, dokud se jeste kouri. */
internal fun KeyboardView.drawTraceSmoke(canvas: Canvas, now: Long): Boolean {
    val fx = smokeFx ?: return false
    if (!traceSmoke) return false
    var live = false
    for (i in keys.indices) {
        val k = keys[i]
        if (!k.smoking()) continue
        applyRainbow(k.vx + k.vw / 2f)
        val first = if (passedKeyCol != 0) passedKeyCol else smokeGray
        val c2 = if (traceKeyNext) 0 else traceKeyCol2
        for (s in 0 until SMOKE_SLOTS) {
            if (k.smokeAt[s] == 0L) continue
            val c1 = if (traceKeyNext && traceKeyCol2 != 0 && k.smokeAlt[s]) traceKeyCol2 else first
            if (fx.draw(canvas, k, k.smokeSeed[s], ((now - k.smokeAt[s]) / traceTime).toLong(), c1, c2, min(k.vw, k.h) * 0.75f, k.h * 1.15f)) live = true else k.smokeAt[s] = 0L
        }
    }
    return live
}
