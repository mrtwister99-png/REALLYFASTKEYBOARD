package cz.reallyfast

// Oznacovani textu podrzenim mezerniku: logika bez Androidu (testuje se na JVM).
// Do stran po slovech, nahoru a dolu po radcich; smery jdou stridat bez zvednuti prstu, bezi vzdy jen jeden.

/** Vychyleni prstu od mista drzeni (v sirkach klavesy), od ktereho se oznacuje, a pod kterym se zase zastavi. */
internal const val SELECT_START = 0.6f
internal const val SELECT_STOP = 0.4f

/** Vychyleni, pri kterem se oznacuje nejrychleji. */
private const val SELECT_FULL = 3f
private const val SELECT_SLOW_MS = 420L
private const val SELECT_FAST_MS = 110L

/** Smer oznacovani (-1, 0, 1) podle vychyleni; dva prahy brani cukani na hranici. */
internal fun selectDirection(offset: Float, current: Int): Int {
    val side = if (offset < 0f) -1 else 1
    val limit = if (side == current) SELECT_STOP else SELECT_START
    return if (kotlin.math.abs(offset) >= limit) side else 0
}

/** Svisle vychyleni (ve vyskach rady) pro oznacovani po radcich. Dolu je pod mezernikem malo mista, proto male. */
internal const val LINE_START = 0.32f
internal const val LINE_STOP = 0.2f
private const val LINE_FULL = 1f
private const val LINE_SLOW_MS = 480L
private const val LINE_FAST_MS = 140L

/** Osy tahu po mezerniku (bity): do stran a po radcich. */
internal const val AXIS_SIDE = 1
internal const val AXIS_LINES = 2

/**
 * Vychyleni, od ktereho se k uz beziciho smeru prida druhy (vetsi nez prah pro zacatek, at drobne ujeti prstu nic
 * nespusti). Do stran v sirkach klavesy, po radcich ve vyskach rady; dolu je pod mezernikem malo mista, proto mene.
 */
internal const val SIDE_JOIN = 1.2f
internal const val LINE_JOIN_UP = 0.7f
internal const val LINE_JOIN_DOWN = 0.45f

/** Prida k bezicim osam `axes` tu, do ktere prst zretelne vyjel. Jednou pridana osa plati do pusteni. */
internal fun joinAxes(x: Float, y: Float, axes: Int): Int {
    var out = axes
    if (kotlin.math.abs(x) >= SIDE_JOIN) out = out or AXIS_SIDE
    if (y <= -LINE_JOIN_UP || y >= LINE_JOIN_DOWN) out = out or AXIS_LINES
    return out
}

/**
 * Smer oznacovani (AXIS_SIDE nebo AXIS_LINES, 0 = prst je jeste u mista drzeni). Vzdy bezi jen jeden: oba najednou
 * by si v poli prepisovaly vyber. `x` je v sirkach klavesy, `y` ve vyskach rady, `current` dosavadni smer.
 * Vyrazne vyjeti nahoru nebo dolu prepne na radky, po navratu a vyjeti do strany zase na slova.
 */
internal fun selectAxis(x: Float, y: Float, current: Int): Int {
    val off = y <= -LINE_JOIN_UP || y >= LINE_JOIN_DOWN
    if (current == AXIS_SIDE) return if (off) AXIS_LINES else AXIS_SIDE
    if (current == AXIS_LINES) return if (!off && kotlin.math.abs(x) >= SIDE_JOIN) AXIS_SIDE else AXIS_LINES
    val nx = kotlin.math.abs(x) / SELECT_START
    val ny = kotlin.math.abs(y) / LINE_START
    return when {
        ny >= 1f && ny > nx * 1.25f -> AXIS_LINES
        nx >= 1f -> AXIS_SIDE
        else -> 0
    }
}

/** Smer po radcich (-1 nahoru, 0, 1 dolu). */
internal fun lineDirection(y: Float, current: Int): Int {
    val side = if (y < 0f) -1 else 1
    val limit = if (side == current) LINE_STOP else LINE_START
    return if (kotlin.math.abs(y) >= limit) side else 0
}

internal fun lineDelay(y: Float): Long {
    val q = ((kotlin.math.abs(y) - LINE_START) / (LINE_FULL - LINE_START)).coerceIn(0f, 1f)
    return LINE_SLOW_MS - ((LINE_SLOW_MS - LINE_FAST_MS) * q).toLong()
}

/** Prodleva mezi slovy: cim dal je prst od mista drzeni, tim rychleji. */
internal fun selectDelay(offset: Float): Long {
    val q = ((kotlin.math.abs(offset) - SELECT_START) / (SELECT_FULL - SELECT_START)).coerceIn(0f, 1f)
    return SELECT_SLOW_MS - ((SELECT_SLOW_MS - SELECT_FAST_MS) * q).toLong()
}

/**
 * Vyber po slovech v zachycenem textu: `anchor` stoji, `focus` se posouva. `jump` vraci delku skoku o slovo
 * (text pred mistem pro smer zpet, za mistem pro smer vpred). Navrat pres kotvu se na ni nejdriv zastavi.
 */
internal class WordSelection(
    private val text: String,
    val anchor: Int,
    focusAt: Int,
    private val jump: (String, Boolean) -> Int,
) {
    var focus = focusAt
        private set

    /** Konec vyberu posunul editor sam (po radcich klavesami); dalsi slova se pocitaji odtud. */
    fun moveTo(index: Int) {
        focus = index.coerceIn(0, text.length)
    }

    /** Je konec vyberu na kraji textu v danem smeru? */
    fun atLimit(forward: Boolean): Boolean = if (forward) focus >= text.length else focus <= 0

    /** Posune konec vyberu o slovo; false = dal uz to nejde. */
    fun step(forward: Boolean): Boolean {
        val chunk = if (forward) text.substring(focus, minOf(text.length, focus + WINDOW)) else text.substring(maxOf(0, focus - WINDOW), focus)
        if (chunk.isEmpty()) return false
        val n = jump(chunk, forward).coerceIn(0, chunk.length)
        if (n == 0) return false
        var next = if (forward) focus + n else focus - n
        if (anchor in focus + 1 until next || anchor in next + 1 until focus) next = anchor
        focus = next
        return true
    }

    private companion object {
        const val WINDOW = 64
    }
}
