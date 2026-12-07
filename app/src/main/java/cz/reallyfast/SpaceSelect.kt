package cz.reallyfast

// Oznacovani textu podrzenim mezerniku: logika bez Androidu (testuje se na JVM).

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
