package cz.reallyfast

import kotlin.math.max

// Ktera klavesa je pod prstem a kde lezi.
// Presunuto z KeyboardView.kt, kde zustava stav.

/** Nacte posuny z jadra (viz `RustBridge.tapOffsets`). */
internal fun KeyboardView.setTapOffsets(encoded: String) {
    tapOffsets.fill(0f)
    encoded.split(';').take(26).forEachIndexed { i, pair ->
        val c = pair.indexOf(',')
        if (c > 0) {
            tapOffsets[2 * i] = pair.substring(0, c).toFloatOrNull() ?: 0f
            tapOffsets[2 * i + 1] = pair.substring(c + 1).toFloatOrNull() ?: 0f
        }
    }
}

/**
 * Klavesa pod dotykem pro psani. Mezi pismeny rozhoduji posunute klavesy (kam uzivatel opravdu klepa);
 * ostatni klavesy se nehybou.
 */
internal fun KeyboardView.tapKeyAt(x: Float, y: Float): KeyboardView.Key? {
    val hit = keyAt(x, y) ?: return null
    var best = hit
    if (hit.isLetter && mode == MODE_LETTERS && !preview) {
        var bestD = Float.MAX_VALUE
        var bestC = Float.MAX_VALUE
        for (k in keys) {
            if (!k.isLetter) continue
            val i = 2 * (k.code - 'a'.code)
            val left = k.x + tapOffsets[i] * k.w
            val top = k.y + tapOffsets[i + 1] * k.h
            val dx = max(max(left - x, 0f), x - (left + k.w))
            val dy = max(max(top - y, 0f), y - (top + k.h))
            val d = dx * dx + dy * dy
            val cx = (x - left) / k.w - 0.5f
            val cy = (y - top) / k.h - 0.5f
            val c = cx * cx + cy * cy
            if (d < bestD || d == bestD && c < bestC) {
                bestD = d
                bestC = c
                best = k
            }
        }
    }
    best.hitX = x
    best.hitY = y
    return best
}

internal fun KeyboardView.keyAt(x: Float, y: Float): KeyboardView.Key? {
    var best: KeyboardView.Key? = null
    var bestD = Float.MAX_VALUE
    for (k in keys) {
        val dx = max(max(k.x - x, 0f), x - (k.x + k.w))
        val dy = max(max(k.y - y, 0f), y - (k.y + k.h))
        val d = dx * dx + dy * dy
        if (d == 0f) return k
        if (d < bestD) {
            bestD = d
            best = k
        }
    }
    return best
}

/** Je klavesa v nejnizsi rade klaves (spodni rada se mezernikem)? */
internal fun KeyboardView.isBottomRow(key: KeyboardView.Key): Boolean {
    var lowest = 0f
    for (k in keys) if (k.y > lowest) lowest = k.y
    return key.y >= lowest - 0.5f
}

/** Horni okraj nabidky variant (souradnice pohledu), kdyz je zobrazena pro `key`; jinak horni okraj klavesy. */
internal fun KeyboardView.stripTopFor(key: KeyboardView.Key): Float = if (altsDemo && popupKey === key) popupTop else key.y
