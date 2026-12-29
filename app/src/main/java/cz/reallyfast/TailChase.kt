package cz.reallyfast

import android.os.SystemClock
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// Navazani ocasu: kdyz novy tah zacne, dokud ocas predchoziho jeste dojizdi, doleti jeho hlava k prstu a jede dal
// s nim. Draha je jedna: stara cara, most ke zacatku noveho tahu a jeho vzorky; `samples` pro rozpoznani se nemeni.

/** Nejvyse vzorku ocasu slozeneho ze dvou tahu a nejvyse bodu mostu. */
internal const val TAIL_MAX = 2 * MAX_SAMPLES
private const val BRIDGE_MAX = 48

/** Cista logika (test TailChaseTest). Draha = trojice x, y, cas. */
internal object TailChase {
    const val MS = 260L
    /** Zbytek kratsi nez tohle uz se nenavazuje, stejne by nebyl videt. */
    const val MIN_LEFT_MS = 60f

    /** Jaka cast zpozdeni hlavy zbyva `t` ms po navazani (1 .. 0). */
    fun left(t: Long): Float {
        val q = (t / MS.toFloat()).coerceIn(0f, 1f)
        return 1f - q * q * (3f - 2f * q)
    }

    fun length(pts: FloatArray, from: Int, to: Int): Float {
        var sum = 0f
        for (i in from + 1..to) sum += hypot(pts[i * 3] - pts[i * 3 - 3], pts[i * 3 + 1] - pts[i * 3 - 2])
        return sum
    }

    /**
     * Prida za `count` bodu most do (x, y, time); krajni body v nem nejsou. Most vyjede smerem, kterym stara cara
     * skoncila, a plynule se stoci. Vraci novy pocet bodu.
     */
    fun bridge(pts: FloatArray, count: Int, x: Float, y: Float, time: Float, step: Float, room: Int): Int {
        val last = (count - 1) * 3
        val ax = pts[last]
        val ay = pts[last + 1]
        val at = pts[last + 2]
        val far = hypot(x - ax, y - ay)
        val n = min(room, (far / max(1f, step)).toInt())
        if (n <= 0) return count
        // Smer konce stare cary z nekolika poslednich bodu.
        val back = max(0, count - 6) * 3
        var dx = ax - pts[back]
        var dy = ay - pts[back + 1]
        val d = hypot(dx, dy)
        if (d > 0f) { dx /= d; dy /= d }
        val mx = ax + dx * far * 0.3f
        val my = ay + dy * far * 0.3f
        for (i in 1..n) {
            val q = i / (n + 1f)
            val o = 1f - q
            val k = (count + i - 1) * 3
            pts[k] = o * o * ax + 2f * o * q * mx + q * q * x
            pts[k + 1] = o * o * ay + 2f * o * q * my + q * q * y
            pts[k + 2] = at + (time - at) * q
        }
        return count + n
    }

    /** Misto na draze `lag` px pred koncem: vraci index bodu, ktery ma hlava nahradit, a jeji polohu a cas do `out`. */
    fun head(pts: FloatArray, count: Int, lag: Float, out: FloatArray): Int {
        var rest = lag
        var i = count - 1
        while (i > 1) {
            val seg = hypot(pts[i * 3] - pts[i * 3 - 3], pts[i * 3 + 1] - pts[i * 3 - 2])
            if (seg >= rest) break
            rest -= seg
            i--
        }
        val seg = hypot(pts[i * 3] - pts[i * 3 - 3], pts[i * 3 + 1] - pts[i * 3 - 2])
        val f = if (seg > 0f) min(1f, rest / seg) else 0f
        for (c in 0 until 3) out[c] = pts[i * 3 + c] + (pts[i * 3 - 3 + c] - pts[i * 3 + c]) * f
        return i
    }
}

/** O kolik px je hlava ocasu prave pozadu; 0 = je u prstu. */
internal fun TailRun.lagNow(now: Long): Float = if (lagAt == 0L) 0f else lag * TailChase.left(now - lagAt)

/** Novy tah zacal (jeho prvni vzorky uz jsou v `samples`): posledni ocas, ktery jeste dojizdi, se k nemu pripoji. */
internal fun KeyboardView.joinTail() {
    if (!animate || !drawTrailEnabled || trailCount < 1 || tailJoin.count > 0) return
    val now = SystemClock.uptimeMillis()
    var old: TailRun? = null
    for (r in tailRuns) if (r.count >= 2 && (old == null || r.endedAt > old.endedAt)) old = r
    if (old == null) return
    val shift = (old.downTime - downTime).toFloat()
    val lastAt = old.pts[(old.count - 1) * 3 + 2]
    if (lastAt - ((now - old.downTime) - TAIL_DELAY_MS * trailLength) < TailChase.MIN_LEFT_MS) return
    val burn = if (fireTrail && meshTrail == MESH_OFF) (now - old.endedAt) / FIRE_OUT_MS else 0f
    if (burn >= 0.9f) return
    val join = tailJoin
    val keep = min(old.count, MAX_SAMPLES - BRIDGE_MAX)
    System.arraycopy(old.pts, (old.count - keep) * 3, join.pts, 0, keep * 3)
    for (i in 0 until keep) join.pts[i * 3 + 2] = min(0f, join.pts[i * 3 + 2] + shift)
    join.count = TailChase.bridge(join.pts, keep, samples[0], samples[1], samples[2], 9f * density, BRIDGE_MAX)
    val end = join.count - 1
    join.lag = old.lagNow(now) + TailChase.length(join.pts, keep - 1, end) +
        hypot(samples[0] - join.pts[end * 3], samples[1] - join.pts[end * 3 + 1]) + TailChase.length(samples, 0, trailCount - 1)
    join.lagAt = now
    join.burn = burn.coerceIn(0f, 1f)
    old.count = 0
}
