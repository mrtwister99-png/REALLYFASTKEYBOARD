package cz.reallyfast

// Obrys znaku (Waiting): barva podle stavu klavesy a sirka tahu. Cista logika bez Androidu (test CharOutlineTest).

/** Prolnuti dvou ARGB barev; z pruhledne (0) se druha barva jen postupne objevi. */
internal fun mixArgb(a: Int, b: Int, t: Float): Int {
    if (t <= 0f) return a
    if (t >= 1f) return b
    val a0 = if (a == 0) b and 0x00FFFFFF else a
    val u = 1f - t
    var out = 0
    for (shift in 0..24 step 8) {
        val v = (((a0 ushr shift) and 0xFF) * u + ((b ushr shift) and 0xFF) * t).toInt()
        out = out or (v.coerceIn(0, 255) shl shift)
    }
    return out
}

internal object CharOutline {
    /** O kolik dp obrys precniva pres znak na kazdou stranu. */
    const val EDGE_DP = 1f

    /**
     * Barva obrysu znaku; 0 = nekreslit. `base` je vychozi obrys (0 = vypnuty), pak stavy po klepnuti, na stope
     * a u uspesneho slova se silou 0..1 (posledni vyhrava). Stav bez vlastni barvy (0) nechava to, co bylo.
     */
    fun color(base: Int, tap: Int, tapA: Float, trace: Int, traceA: Float, done: Int, doneA: Float): Int {
        var c = base
        if (tap != 0 && tapA > 0f) c = mixArgb(c, tap, tapA)
        if (trace != 0 && traceA > 0f) c = mixArgb(c, trace, traceA)
        if (done != 0 && doneA > 0f) c = mixArgb(c, done, doneA)
        return c
    }

    /**
     * Sirka tahu obrysu. `textStroke` je dokresleni tucnosti znaku tahem (0 = zadne): obrys ho musi presahnout,
     * jinak by ho tucne pismeno cele prekrylo.
     */
    fun strokeWidth(textStroke: Float, density: Float): Float = textStroke + 2f * EDGE_DP * density
}
