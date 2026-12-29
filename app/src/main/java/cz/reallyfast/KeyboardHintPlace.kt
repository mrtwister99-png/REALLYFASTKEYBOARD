package cz.reallyfast

import kotlin.math.max

// Poloha male napovedy a hlavniho znaku na klavese.
// Presunuto z KeyboardView.kt, kde zustava stav.

/** Ziva poloha napovedy bez ukladani (tazeni v nastaveni). */
internal fun KeyboardView.setHintOverride(x: Float, y: Float) {
    hintOverride = true
    hintX = x.coerceIn(HINT_MIN, HINT_MAX)
    hintY = y.coerceIn(HINT_MIN, HINT_MAX)
    invalidate()
}

/**
 * Rozsah polohy napovedy pro soucasne mezery: out = [xMin, xMax, yMin, yMax] v normalizovanych
 * souradnicich (0..1 = uvnitr klavesy). Krajni hodnota klade napovedu na obrys sousedni klavesy.
 * Vraci false, kdyz neni zadna znakova klavesa.
 */
internal fun KeyboardView.hintRange(out: FloatArray): Boolean {
    val k = hintSample ?: keys.firstOrNull { it.kind == KIND_CHAR } ?: return false
    val hw = max(1f, k.vw / 2f - padX)
    val hh = max(1f, k.h / 2f - padY)
    val pb = LABEL_BASE_DP * density * fit // poloha napovedy nezavisi na velikosti znaku
    val mx = pb * 0.34f
    val spanX = max(1f, 2f * (hw - mx))
    val yT = -hh + pb * 0.52f
    val yB = hh - pb * 0.22f
    val spanY = max(1f, yB - yT)
    out[0] = (-(2f * padX + mx) / spanX).coerceIn(HINT_MIN, 0f)
    out[1] = (1f + (2f * padX + mx) / spanX).coerceIn(1f, HINT_MAX)
    out[2] = (-(2f * padY + pb * 0.52f) / spanY).coerceIn(HINT_MIN, 0f)
    out[3] = (1f + (2f * padY + pb * 0.22f) / spanY).coerceIn(1f, HINT_MAX)
    return true
}

/** Ziva poloha hlavniho znaku bez ukladani (tazeni v nastaveni). */
internal fun KeyboardView.setLabelOverride(x: Float, y: Float) {
    labelOverride = true
    labelX = x.coerceIn(0f, 1f)
    labelY = y.coerceIn(0f, 1f)
    invalidate()
}

internal fun KeyboardView.clearLabelOverride() {
    labelOverride = false
    applyAppearance()
    invalidate()
}

internal fun KeyboardView.clearHintOverride() {
    hintOverride = false
    applyAppearance()
    invalidate()
}

/** Pocita se pri zmene klaves / rezimu, ne v onDraw. */
internal fun KeyboardView.updateHintInfo() {
    anyHint = false
    hintSample = null
    for (k in keys) if (k.hint.isNotEmpty() && k.holdMacro == null) anyHint = true
    if (hintFocus && !anyHint) hintSample = keys.firstOrNull { it.kind == KIND_CHAR }
}
