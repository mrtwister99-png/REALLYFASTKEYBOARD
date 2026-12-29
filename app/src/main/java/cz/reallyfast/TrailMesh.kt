package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Ocasy Neonovy, Stuha a Blesk: pas podel drahy prstu jako sit trojuhelniku s barvou v kazdem bode.
// Diky tomu ma zare mekke okraje bez rozmazavani a na jeden ocas staci jedno kresleni. Pole se vytvori jednou.

internal const val MESH_OFF = 0
internal const val MESH_NEON = 1
internal const val MESH_RIBBON = 2
internal const val MESH_BOLT = 3

/** Nejvyse bodu podel ocasu, sloupcu napric a bodu zaobleni u prstu. */
private const val MESH_POINTS = 170
private const val MESH_COLS = 7
private const val MESH_CAP = 5
private const val BOLT_FLICKER_MS = 80L

internal class TrailMesh {
    private val px = FloatArray(MESH_POINTS)
    private val py = FloatArray(MESH_POINTS)
    private val nx = FloatArray(MESH_POINTS)
    private val ny = FloatArray(MESH_POINTS)
    private val verts = FloatArray(MESH_POINTS * MESH_COLS * 2)
    private val colors = IntArray(MESH_POINTS * MESH_COLS)
    private val indices = ShortArray((MESH_POINTS - 1) * (MESH_COLS - 1) * 6)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var count = 0
    /** Draha od zacatku tahu k prvnimu bodu ocasu: vzor (otoceni stuhy) diky ni stoji na miste. */
    private var before = 0f
    private var step = 1f

    // Prurez zare: poloha napric (-1..1), pruhlednost a podil bile. Blesk ma tenci jadro.
    private val neonAt = floatArrayOf(-1f, -0.42f, -0.22f, 0f, 0.22f, 0.42f, 1f)
    private val boltAt = floatArrayOf(-1f, -0.3f, -0.12f, 0f, 0.12f, 0.3f, 1f)
    private val glowAlpha = floatArrayOf(0f, 0.34f, 0.95f, 1f, 0.95f, 0.34f, 0f)
    private val glowWhite = floatArrayOf(0f, 0f, 0.15f, 0.9f, 0.15f, 0f, 0f)

    init {
        var n = 0
        for (i in 0 until MESH_POINTS - 1) for (c in 0 until MESH_COLS - 1) {
            val a = i * MESH_COLS + c
            val b = a + MESH_COLS
            indices[n++] = a.toShort(); indices[n++] = b.toShort(); indices[n++] = (a + 1).toShort()
            indices[n++] = (a + 1).toShort(); indices[n++] = b.toShort(); indices[n++] = (b + 1).toShort()
        }
    }

    fun draw(v: KeyboardView, canvas: Canvas, now: Long) {
        val d = v.density
        when (v.meshTrail) {
            MESH_NEON -> {
                sample(v, 4f * d, MESH_CAP)
                if (count < 2) return
                smooth()
                normals()
                // Jemne chveni trubice, aby zare zila i pri stojicim prstu.
                val hum = 0.94f + 0.06f * sin(now % 700L / 700f * 2f * PI.toFloat())
                glow(v, neonAt, (7f + v.trailWidthDp * 1.7f) * d, hum)
                flush(canvas)
            }
            MESH_BOLT -> drawBolt(v, canvas, now, d)
            else -> {
                sample(v, 4f * d, 0)
                if (count < 2) return
                smooth()
                ribbon(v, now, d)
                flush(canvas)
            }
        }
    }

    /** Rozlozi viditelny ocas na stejne dlouhe kroky od konce k prstu; `spare` bodu necha volnych na zaobleni. */
    private fun sample(v: KeyboardView, wanted: Float, spare: Int) {
        val s = v.samples
        val first = v.trailStart(TRAIL_POINTS)
        val last = v.trailCount - 1
        count = 0
        before = 0f
        for (i in 1..first) before += hypot(s[i * 3] - s[i * 3 - 3], s[i * 3 + 1] - s[i * 3 - 2])
        before -= hypot(s[first * 3] - v.trailTailX, s[first * 3 + 1] - v.trailTailY)
        var total = 0f
        var x0 = v.trailTailX
        var y0 = v.trailTailY
        for (i in first + 1..last) {
            total += hypot(s[i * 3] - x0, s[i * 3 + 1] - y0)
            x0 = s[i * 3]
            y0 = s[i * 3 + 1]
        }
        if (total < wanted) return
        val most = MESH_POINTS - spare - 1
        val parts = min(most, (total / wanted).toInt())
        step = total / parts
        x0 = v.trailTailX
        y0 = v.trailTailY
        px[0] = x0
        py[0] = y0
        count = 1
        var done = 0f
        for (i in first + 1..last) {
            val x = s[i * 3]
            val y = s[i * 3 + 1]
            val seg = hypot(x - x0, y - y0)
            while (seg > 0f && count < parts && count * step <= done + seg) {
                val t = (count * step - done) / seg
                px[count] = x0 + (x - x0) * t
                py[count] = y0 + (y - y0) * t
                count++
            }
            done += seg
            x0 = x
            y0 = y
        }
        px[count] = x0
        py[count] = y0
        count++
    }

    /** Vyhladi drahu (krajni body zustanou), at se pas v ohybech nelame. */
    private fun smooth() {
        repeat(2) {
            var bx = px[0]
            var by = py[0]
            for (i in 1 until count - 1) {
                val x = px[i]
                val y = py[i]
                px[i] = (bx + 2f * x + px[i + 1]) / 4f
                py[i] = (by + 2f * y + py[i + 1]) / 4f
                bx = x
                by = y
            }
        }
    }

    /** Kolmice ke smeru drahy v kazdem bode. */
    private fun normals() {
        for (i in 0 until count) {
            val a = max(0, i - 1)
            val b = min(count - 1, i + 1)
            val dx = px[b] - px[a]
            val dy = py[b] - py[a]
            val len = hypot(dx, dy)
            if (len > 0f) {
                nx[i] = -dy / len
                ny[i] = dx / len
            } else {
                nx[i] = if (i > 0) nx[i - 1] else 0f
                ny[i] = if (i > 0) ny[i - 1] else 1f
            }
        }
    }

    /** Zarici pas: bile jadro, kolem barva ocasu a mekka zare; ke konci se zuzuje a u prstu je zaobleny. */
    private fun glow(v: KeyboardView, at: FloatArray, half: Float, power: Float) {
        val body = count
        for (i in 0 until body) {
            val f = i / (body - 1f)
            put(i, px[i], py[i], nx[i], ny[i], at, half * (0.2f + 0.8f * f), v.trailSeg(f, px[i]), min(1f, f * 2.2f) * power)
        }
        val e = body - 1
        val rgb = v.trailSeg(1f, px[e])
        for (j in 1..MESH_CAP) {
            val u = j / MESH_CAP.toFloat()
            // Smer dopredu je kolmice otocena zpet: (ny, -nx).
            val x = px[e] + ny[e] * half * u
            val y = py[e] - nx[e] * half * u
            put(count, x, y, nx[e], ny[e], at, half * sqrt(1f - u * u), rgb, power * (1f - u) * (1f - u))
            count++
        }
    }

    private fun put(i: Int, x: Float, y: Float, ox: Float, oy: Float, at: FloatArray, half: Float, rgb: Int, a: Float) {
        for (c in 0 until MESH_COLS) {
            val k = i * MESH_COLS + c
            verts[k * 2] = x + ox * at[c] * half
            verts[k * 2 + 1] = y + oy * at[c] * half
            colors[k] = shade(rgb, glowWhite[c], (255f * glowAlpha[c] * a).toInt())
        }
    }

    /** Barva smichana s bilou (`w` > 0) nebo cernou (`w` < 0). */
    private fun shade(rgb: Int, w: Float, alpha: Int): Int {
        val to = if (w > 0f) 255f else 0f
        val q = abs(w)
        val r = Color.red(rgb) + (to - Color.red(rgb)) * q
        val g = Color.green(rgb) + (to - Color.green(rgb)) * q
        val b = Color.blue(rgb) + (to - Color.blue(rgb)) * q
        return (alpha.coerceIn(0, 255) shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
    }

    /** Satenova stuha: vlaje kolem drahy a preklapi se, takze je videt stridave svetly lic a tmavsi rub. */
    private fun ribbon(v: KeyboardView, now: Long, d: Float) {
        normals()
        val twist = 85f * d
        val drift = now % 2400L / 2400f * 2f * PI.toFloat()
        val sway = (2f + v.trailWidthDp * 0.5f) * d
        for (i in 0 until count) {
            val f = i / (count - 1f)
            // U prstu vlani ustane, aby stuha vychazela presne z nej.
            val calm = min(1f, (count - 1 - i) * step / (30f * d))
            val phase = (before + i * step) / twist * 2f * PI.toFloat() - drift
            val off = sin(phase * 0.5f + 0.7f) * sway * calm * min(1f, f * 3f)
            px[i] += nx[i] * off
            py[i] += ny[i] * off
        }
        normals()
        val full = (3f + v.trailWidthDp * 1.5f) * d
        val soft = 1f * d
        for (i in 0 until count) {
            val f = i / (count - 1f)
            val phase = (before + i * step) / twist * 2f * PI.toFloat() - drift
            val turn = cos(phase)
            // I na hrane zustane stuha videt; ke konci se zuzuje do spicky.
            val half = full * (0.16f + 0.84f * abs(turn)) * min(1f, 0.15f + f * 2f)
            val rgb = v.trailSeg(f, px[i])
            val base = if (turn >= 0f) 0.12f else -0.38f
            val a = (255f * min(1f, f * 3f)).toInt()
            for (c in 0 until MESH_COLS) {
                val k = i * MESH_COLS + c
                val u = (c - 1) / 2f - 1f // vnitrni sloupce -1..1, krajni jen zmekci okraj
                val o = when (c) { 0 -> -half - soft; MESH_COLS - 1 -> half + soft; else -> u * half }
                verts[k * 2] = px[i] + nx[i] * o
                verts[k * 2 + 1] = py[i] + ny[i] * o
                // Leskly pruh prejizdi napric podle toho, jak je stuha natocena.
                val gleam = max(0f, 1f - abs(u - sin(phase) * 0.9f) * 1.6f) * (if (turn >= 0f) 0.5f else 0.2f)
                colors[k] = shade(rgb, (base + gleam).coerceIn(-1f, 1f), if (c == 0 || c == MESH_COLS - 1) 0 else a)
            }
        }
    }

    /** Blesk: lomena draha, ktera se po BOLT_FLICKER_MS zlomi jinak, s par vetvemi do stran. */
    private fun drawBolt(v: KeyboardView, canvas: Canvas, now: Long, d: Float) {
        sample(v, 11f * d, MESH_CAP)
        if (count < 2) return
        normals()
        val bucket = (now / BOLT_FLICKER_MS % 100_000L).toInt()
        val jag = (3.5f + v.trailWidthDp * 0.55f) * d
        val body = count
        for (i in 1 until body - 1) {
            val off = (sparkRand(bucket, i, 31) - 0.5f) * 2f * jag
            px[i] += nx[i] * off
            py[i] += ny[i] * off
        }
        val power = 0.78f + 0.22f * sparkRand(bucket, 0, 32)
        val half = (6f + v.trailWidthDp * 1.4f) * d
        // Vetve: z nahodneho mista blesku vyrazi do strany dva kratke useky.
        val stroke = v.stroke
        stroke.style = Paint.Style.STROKE
        stroke.strokeCap = Paint.Cap.ROUND
        for (b in 0 until min(4, body / 5)) {
            val i = 1 + (sparkRand(bucket, b, 33) * (body - 2)).toInt()
            val f = i / (body - 1f)
            val side = if (sparkRand(bucket, b, 34) < 0.5f) -1f else 1f
            val len = (9f + 13f * sparkRand(bucket, b, 35)) * d
            // Vetev miri do strany a kousek zpatky.
            val x1 = px[i] + (nx[i] * side * 0.8f - ny[i] * 0.45f) * len
            val y1 = py[i] + (ny[i] * side * 0.8f + nx[i] * 0.45f) * len
            val x2 = x1 + (nx[i] * side * 0.35f - ny[i] * 0.8f) * len * 0.7f
            val y2 = y1 + (ny[i] * side * 0.35f + nx[i] * 0.8f) * len * 0.7f
            val rgb = v.trailSeg(f, px[i])
            val a = min(1f, f * 2f) * power
            stroke.strokeWidth = half * 0.45f
            stroke.color = rgb or ((60f * a).toInt().coerceIn(0, 255) shl 24)
            canvas.drawLine(px[i], py[i], x1, y1, stroke)
            canvas.drawLine(x1, y1, x2, y2, stroke)
            stroke.strokeWidth = half * 0.13f
            stroke.color = shade(rgb, 0.55f, (230f * a).toInt())
            canvas.drawLine(px[i], py[i], x1, y1, stroke)
            canvas.drawLine(x1, y1, x2, y2, stroke)
        }
        normals()
        glow(v, boltAt, half, power)
        flush(canvas)
    }

    private fun flush(canvas: Canvas) {
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, count * MESH_COLS * 2, verts, 0, null, 0, colors, 0,
            indices, 0, (count - 1) * (MESH_COLS - 1) * 6, paint)
    }
}
