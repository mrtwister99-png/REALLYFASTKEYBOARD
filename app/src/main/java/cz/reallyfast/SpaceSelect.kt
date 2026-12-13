package cz.reallyfast

// Oznacovani textu podrzenim mezerniku: logika bez Androidu (testuje se na JVM).
// Do stran po slovech, nahoru a dolu po radcich.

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

/**
 * Jede prst po radcich (nahoru / dolu), nebo po slovech (do stran)? `x` je v sirkach klavesy, `y` ve vyskach rady,
 * `current` je dosavadni stav; prepnuti chce zretelnou prevahu druheho smeru.
 */
internal fun selectVertical(x: Float, y: Float, current: Boolean): Boolean {
    val nx = kotlin.math.abs(x) / SELECT_START
    val ny = kotlin.math.abs(y) / LINE_START
    if (current) return kotlin.math.abs(y) >= LINE_STOP && !(nx >= 1f && nx > ny * 1.25f)
    return ny >= 1f && ny > nx * 1.25f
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
        if ((focus < anchor && next > anchor) || (focus > anchor && next < anchor)) next = anchor
        focus = next
        return true
    }

    private companion object {
        const val WINDOW = 64
    }
}
