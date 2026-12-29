package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import cz.reallyfast.KeyboardView.Key
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Efekt po klepnuti "Tvary": klavesa se promeni v trojuhelnik, kolecko, ctverec, sestiuhelnik, obdelnik,
// kosoctverec, kapku nebo srdicko a zpet.

/** Jak dlouho drzi klavesu "prst" v ukazce. */
internal const val SHAPE_DEMO_MS = 260L

/** Cista logika (test ShapesTest). */
internal object Shapes {
    const val KINDS = 8
    /** Hvezda: jen pro uspesne slovo All Stars, Tvary ji nelosuji. */
    const val STAR = KINDS
    const val POINTS = 72
    const val IN_MS = 260L
    /** Nejkratsi doba, po kterou je tvar videt i pri rychlem klepnuti. */
    const val HOLD_MS = 760L
    const val OUT_MS = 700L

    /** Body tvaru `kind` kolem nuly (x, y za sebou), velikost priblizne 1; bod i lezi (u kapky a srdicka priblizne) ve smeru i * 360 / POINTS stupnu. */
    val unit: Array<FloatArray> = Array(KINDS + 1) { kind ->
        FloatArray(POINTS * 2).also { out ->
            for (i in 0 until POINTS) {
                val a = 2f * PI.toFloat() * i / POINTS
                val c = cos(a)
                val s = sin(a)
                if (kind == STAR) {
                    star(i, out)
                    continue
                }
                if (kind >= 6) {
                    curve(kind, a + PI.toFloat() / 2f, i * 2, out)
                    continue
                }
                val r = when (kind) {
                    0 -> 1.25f * polygon(a, 3)
                    1 -> 1f
                    2 -> 0.92f / max(abs(c), abs(s))
                    3 -> 1.1f * polygon(a, 6)
                    4 -> min(1.2f / max(abs(c), 0.001f), 0.69f / max(abs(s), 0.001f))
                    else -> 1f / (abs(c) / 0.88f + abs(s) / 1.2f)
                }
                out[i * 2] = r * c
                // Trojuhelnik ma teziste niz: posune se, at je uprostred klavesy.
                out[i * 2 + 1] = r * s + if (kind == 0) 0.2f else 0f
            }
        }
    }

    /** Peticipa hvezda: jeji deset vrcholu pripadne na nejblizsi body, mezi nimi jsou rovne hrany. */
    private fun star(i: Int, out: FloatArray) {
        val from = i - POINTS * 3 / 4 + POINTS
        val at = from % POINTS
        var n = 0
        while (n < 9 && corner(n + 1) <= at) n++
        val f = (at - corner(n)) / (corner(n + 1) - corner(n)).toFloat()
        val a = PI.toFloat() * n / 5f
        val b = PI.toFloat() * (n + 1) / 5f
        val ra = if (n % 2 == 0) 1.25f else 0.64f
        val rb = if (n % 2 == 0) 0.64f else 1.25f
        out[i * 2] = ra * sin(a) * (1f - f) + rb * sin(b) * f
        out[i * 2 + 1] = -ra * cos(a) * (1f - f) - rb * cos(b) * f
    }

    private fun corner(n: Int): Int = (n * POINTS + 5) / 10

    /** Kapka (6) a srdicko (7) jako krivka; `t` = 0 je nahore uprostred (spicka, zarez) a roste po smeru hodin. */
    private fun curve(kind: Int, t: Float, at: Int, out: FloatArray) {
        if (kind == 6) {
            val half = abs(sin(t / 2f))
            out[at] = 1.15f * sin(t) * half * sqrt(half)
            out[at + 1] = -1.15f * cos(t)
        } else {
            val s = sin(t)
            out[at] = 1.12f * s * s * s
            out[at + 1] = (-13f * cos(t) + 5f * cos(2f * t) + 2f * cos(3f * t) + cos(4f * t) - 2.5f) / 14.5f * 1.08f
        }
    }

    /** Polomer pravidelneho mnohouhelniku s vrcholem nahore ve smeru `a`. */
    private fun polygon(a: Float, sides: Int): Float {
        val part = 2f * PI.toFloat() / sides
        var x = (a + PI.toFloat() / 2f) % part
        if (x < 0f) x += part
        return cos(part / 2f) / cos(x - part / 2f)
    }

    /** Dalsi tvar: vzdy jiny nez posledni; `roll` je 0 .. KINDS - 2. */
    fun next(last: Int, roll: Int): Int = if (last < 0) roll else (last + 1 + roll) % KINDS

    /** Promena 0 (klavesa) .. 1 (tvar, s malym presahem) po `t` ms od stisku; `up` = kdy zacal navrat, -1 = jeste ne. */
    fun amount(t: Long, up: Long): Float {
        if (t <= 0L) return 0f
        if (up in 0L..t) {
            val q = ((t - up) / OUT_MS.toFloat()).coerceIn(0f, 1f)
            return 1f - q * q * (3f - 2f * q)
        }
        val x = (t / IN_MS.toFloat()).coerceIn(0f, 1f) - 1f
        return 1f + 2.70158f * x * x * x + 1.70158f * x * x
    }

    /** Bod zaobleneho obdelniku (polovicni rozmery hw, hh) ve smeru bodu `i`. Vysledek do out[0], out[1]. */
    fun keyPoint(i: Int, hw: Float, hh: Float, radius: Float, out: FloatArray) {
        val sq = unit[2]
        var x = sq[i * 2] / 0.92f * hw
        var y = sq[i * 2 + 1] / 0.92f * hh
        val r = min(radius, min(hw, hh))
        val cx = hw - r
        val cy = hh - r
        if (r > 0f && abs(x) > cx && abs(y) > cy) {
            val sx = if (x < 0f) -1f else 1f
            val sy = if (y < 0f) -1f else 1f
            val dx = abs(x) - cx
            val dy = abs(y) - cy
            val d = max(hypot(dx, dy), 0.0001f)
            x = sx * (cx + dx / d * r)
            y = sy * (cy + dy / d * r)
        }
        out[0] = x
        out[1] = y
    }
}

/** Zacatek promeny klavesy `k`. */
internal fun KeyboardView.startShape(k: Key, at: Long, demo: Boolean) {
    shapeLast = Shapes.next(shapeLast, random.nextInt(Shapes.KINDS - 1))
    k.shapeKind = shapeLast
    k.shapeAt = at
    k.shapeUp = if (demo) at + SHAPE_DEMO_MS else 0L
}

/** Spocita promenu klavesy pro tento snimek (frameShape = tvar, -1 = obycejna klavesa). */
internal fun KeyboardView.updateShape(k: Key, now: Long) {
    frameShape = -1
    if (k.shapeAt == 0L) return
    // Z klepnuti se stal tah: klavesu uz nikdo nedrzi, i kdyz ji nikdo nepustil.
    if (k.shapeUp == 0L && (!k.pressed || touchMode == T_SWIPE)) k.shapeUp = now
    val t = now - k.shapeAt
    val up = if (k.shapeUp == 0L) -1L else max(k.shapeUp - k.shapeAt, Shapes.HOLD_MS)
    if (!animate || (up >= 0L && t >= up + Shapes.OUT_MS)) {
        k.shapeAt = 0L
        return
    }
    if (t < Shapes.IN_MS || up >= 0L) frameAnimating = true
    if (t <= 0L) return
    frameShape = k.shapeKind
    frameShapeA = Shapes.amount(t, up)
    frameShapeWide = k.kind == KIND_SPACE
}

/** Nakresli `rect` jako klavesu: obycejne zaobleny obdelnik, pri efektu Tvary promeneny tvar. Bez alokace. */
internal fun KeyboardView.drawBox(canvas: Canvas, radius: Float, paint: Paint) {
    val kind = frameShape
    if (kind < 0) {
        canvas.drawRoundRect(rect, radius, radius, paint)
        return
    }
    val hw = rect.width() / 2f
    val hh = rect.height() / 2f
    if (hw <= 0f || hh <= 0f) return
    val cx = rect.centerX()
    val cy = rect.centerY()
    // Mezernik si necha sirku, ostatni klavesy se zmeni v pravidelny tvar.
    val ry = min(hh * 0.95f, if (frameShapeWide) hh else hw * 1.12f)
    val rx = if (frameShapeWide) hw * 0.8f else ry
    val pts = Shapes.unit[kind]
    val m = frameShapeA
    shapePath.rewind()
    for (i in 0 until Shapes.POINTS) {
        Shapes.keyPoint(i, hw, hh, radius, shapePt)
        val x = cx + shapePt[0] + (pts[i * 2] * rx - shapePt[0]) * m
        val y = cy + shapePt[1] + (pts[i * 2 + 1] * ry - shapePt[1]) * m
        if (i == 0) shapePath.moveTo(x, y) else shapePath.lineTo(x, y)
    }
    shapePath.close()
    canvas.drawPath(shapePath, paint)
}
