package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Companion.KIND_CHAR
import cz.reallyfast.KeyboardView.Key
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

// Zamcene polohy znaku a napovedy jednotlivych klaves: zamcena klavesa si drzi vlastni polohu, ostatni se ridi
// spolecnou.

/** Zamky z nastaveni (kod pozice -> [x, y]). */
internal fun parseLocks(o: JSONObject?): HashMap<Int, FloatArray> {
    val out = HashMap<Int, FloatArray>()
    if (o == null) return out
    for (name in o.keys()) {
        val code = name.toIntOrNull() ?: continue
        val a = o.optJSONArray(name) ?: continue
        out[code] = floatArrayOf(a.optDouble(0, 0.5).toFloat(), a.optDouble(1, 0.5).toFloat())
    }
    return out
}

/** Zapise zamky do klaves (pri nacteni rozlozeni a po kazde zmene zamku), aby se pri kresleni nic nehledalo. */
internal fun KeyboardView.applyLocks() {
    val s = RustBridge.settings
    val labels = editLabelLocks ?: parseLocks(s.json.optJSONObject("label_locks"))
    val hints = editHintLocks ?: parseLocks(s.json.optJSONObject("hint_locks"))
    for (k in keys) {
        val l = if (k.kind == KIND_CHAR && sampleKey == null) labels[k.src] else null
        val h = if (k.kind == KIND_CHAR && sampleKey == null) hints[k.src] else null
        k.labelLockX = l?.get(0) ?: Float.NaN
        k.labelLockY = l?.get(1) ?: Float.NaN
        k.hintLockX = h?.get(0) ?: Float.NaN
        k.hintLockY = h?.get(1) ?: Float.NaN
    }
    invalidate()
}

/**
 * O kolik pixelu se posune znak (`label`) nebo napoveda pri zmene hodnoty o 1 (`span`) a v jakem rozsahu se hodnota
 * smi pohybovat (`range` = xMin, xMax, yMin, yMax). false = neni zadna znakova klavesa.
 */
internal fun KeyboardView.positionSpan(label: Boolean, span: FloatArray, range: FloatArray): Boolean {
    val k = keys.firstOrNull { it.kind == KIND_CHAR } ?: return false
    val hw = k.vw / 2f - padX
    val hh = k.h / 2f - padY
    if (label) {
        span[0] = 2f * max(0f, hw - labelSize * 0.3f - 2f * density)
        span[1] = 2f * max(0f, hh - labelSize * 0.36f - 2f * density)
        range[0] = 0f
        range[1] = 1f
        range[2] = 0f
        range[3] = 1f
    } else {
        val pb = KeyboardView.LABEL_BASE_DP * density
        span[0] = 2f * (hw - pb * 0.34f)
        span[1] = 2f * hh - pb * 0.74f
        if (!hintRange(range)) return false
    }
    return true
}

/** Zamecek v rohu zamcenych klaves (jen behem nastavovani polohy). */
internal fun KeyboardView.drawPositionLocks(canvas: Canvas) {
    if (lockMarks == 0) return
    for (k in keys) {
        val x = if (lockMarks == KeyboardView.LOCKS_LABEL) k.labelLockX else k.hintLockX
        if (x.isNaN()) continue
        val size = min(k.vw, k.h) * 0.28f
        drawRowLock(canvas, k.vx + padX + size * 0.6f, k.y + k.h - padY - size * 0.65f, size, true)
    }
}
