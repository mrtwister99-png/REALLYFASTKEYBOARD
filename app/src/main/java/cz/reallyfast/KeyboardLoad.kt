package cz.reallyfast

import cz.reallyfast.KeyboardView.Key
import kotlin.math.abs
import kotlin.math.max
import org.json.JSONObject

// Nacteni rozlozeni klaves z jadra (i ukazkove rady a jedne klavesy) a maker na klavesach.
// Presunuto z KeyboardView.kt (rozsireni tridy).

internal fun KeyboardView.reloadLayoutInner() {
    updateFit()
    applyAppearance()
    RustBridge.settings.json.optJSONArray("row_locks").let { a -> for (i in 0 until 5) rowLocked[i] = a?.optBoolean(i, false) ?: false }
    if (width <= 0 || height <= 0) return
    // Nahled: kdyz se meni jen vzhled (barvy, obrysy, pismo...) a klavesy zustavaji na mistech, rozehrana
    // ukazka bezi dal; jinak by ji kazda zmena barvy pri vyberu zastavila v pulce.
    var layoutJson: String? = null
    if (preview && !rowEditMode) {
        val t = sampleKey
        if (sampleRow.isEmpty() && t == null) {
            layoutJson = try {
                RustBridge.layout(width, height, mode, !previewTouch, null)
            } catch (_: Throwable) {
                null
            }
        }
        val key = if (t == null) "" else "${t.w},${t.h},${t.vw},${t.vx - t.x},${t.label},${t.alts},$sampleMargin"
        val narrow = if (keyWidthDp > 0) minKeyUnit().toInt() else 0
        val shape = "$width,$height,$mode,$previewTouch,$keyWidthDp,$narrow,$fit,$sampleRow,$key,$layoutJson"
        if (shape == layoutShape && keys.isNotEmpty()) {
            resolveMacros()
            applyLocks()
            updateMetrics()
            updateHintInfo()
            invalidate()
            return
        }
        layoutShape = shape
    } else if (!rowEditMode) {
        // Klavesnice se casto nacita znovu jen kvuli textovemu poli: stejne klavesy zustanou a animace na nich dobehnou.
        layoutJson = try {
            RustBridge.layout(width, height, mode, preview && !previewTouch, null)
        } catch (_: Throwable) {
            null
        }
        val narrow = if (keyWidthDp > 0) minKeyUnit().toInt() else 0
        val shape = "real,$width,$height,$mode,$previewTouch,$keyWidthDp,$narrow,$fit,$layoutJson"
        if (layoutJson != null && shape == layoutShape && keys.isNotEmpty()) {
            if (!pinching) cancelTouch()
            popupKey = null
            if (menuKind != MENU_KIND_QUICK) closeMenu()
            resolveMacros()
            applyLocks()
            updateMetrics()
            updateHintInfo()
            invalidate()
            return
        }
        layoutShape = shape
    } else {
        layoutShape = null
    }
    // Zmena velikosti dvema prsty prestavuje klavesy behem gesta: to se zrusit nesmi.
    if (!pinching) cancelTouch()
    previewKey = null
    clearRuns()
    hideWordOverlay()
    clearGlitch()
    popupKey = null
    altsDemo = false
    handler.removeCallbacksAndMessages(demoToken)
    // Zruseny snimek ukazky s bodem uz nepobezi: bez tohoto by fingerRunning zustal true a ukazka se nikdy znovu nespustila.
    fingerRunning = false
    fingerShown = false
    fingerHeld = false
    val reopenQuick = menuKey != null && menuSticky && menuKind == MENU_KIND_QUICK
    closeMenu()
    if (sampleRow.isNotEmpty()) {
        loadSampleRow()
        return
    }
    if (sampleKey != null) {
        loadSampleKey()
        return
    }
    val parsed = ArrayList<Key>(48)
    numberRow = false
    try {
        // Zkusebni rezim nahledu registruje geometrii pro swipe (preview = false -> Rust si ji zapamatuje).
        val root = JSONObject(layoutJson ?: RustBridge.layout(width, height, mode, preview && !previewTouch, if (rowEditMode) editOffsets else null))
        numberRow = root.optBoolean("number_row", false)
        root.optJSONArray("row_offsets")?.let { a ->
            // Bez rady cislic vraci Rust jen 4 posuny: paty slot si drzi svou hodnotu.
            val kept = (if (rowEditMode) editOffsets else null) ?: RustBridge.settings.rowOffsets
            for (i in 0 until 5) effOffsets[i] = if (i < a.length()) a.optDouble(i, 0.0).toFloat() else kept.getOrElse(i) { 0f }
        }
        val arr = root.getJSONArray("keys")
        val rows = max(1, root.optInt("rows", 5))
        unitW = width / 10f
        rowH = height / rows.toFloat()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            parsed.add(
                Key(
                    o.getDouble("x").toFloat(), o.getDouble("y").toFloat(),
                    o.getDouble("w").toFloat(), o.getDouble("h").toFloat(),
                    o.getDouble("vx").toFloat(), o.getDouble("vw").toFloat(),
                    o.getInt("code"), o.getInt("kind"),
                    o.getString("label"), o.getString("alts"), o.getString("desc"),
                    o.optInt("src", o.getInt("code")),
                )
            )
        }
    } catch (_: Throwable) {
        // Jadro neni k dispozici: klavesnice zustane prazdna, ale nespadne.
    }
    val adjusted = if (keyWidthDp > 0 && parsed.isNotEmpty()) {
        val unit = width / 10f; val fixed = fixedKeyWidth(unit)
        parsed.map { k -> val units = if (unit > 0f) k.vw / unit else 1f; val newVw = fixed * units.coerceIn(1f, 5f); val centre = k.vx + k.vw / 2f; val newVx = (centre - newVw / 2f).coerceIn(k.x, maxOf(k.x, k.x + k.w - newVw)); Key(k.x, k.y, k.w, k.h, newVx, newVw, k.code, k.kind, k.label, k.alts, k.desc, k.src) }
    } else parsed
    keys = adjusted
    // Horni okraje radku (od nejvyssiho) pro ovladaci sipky upravy radku.
    rowCount = 0
    for (k in adjusted) {
        var known = false
        for (i in 0 until rowCount) if (abs(rowTops[i] - k.y) < 1f) known = true
        if (!known && rowCount < 5) rowTops[rowCount++] = k.y
    }
    java.util.Arrays.sort(rowTops, 0, rowCount)
    val gap = if (rowCount > 0) max(0f, rowTops[0]).toInt() else 0
    if (gap != lastGap) {
        lastGap = gap
        onTopGap?.let { cb -> post { cb(gap) } }
    }
    resolveMacros()
    applyLocks()
    var inRow = 0
    var rowY = -1f
    for (k in keys) {
        if (k.y != rowY) {
            rowY = k.y
            inRow = 0
        }
        k.odd = inRow % 2 == 1
        inRow++
    }
    sizeGlow(parsed.size)
    updateMetrics()
    updateHintInfo()
    // Zmena jazyka z nabidky prestavi klavesy: nabidka se otevre znovu nad novou klavesou ?123.
    if (reopenQuick) keys.firstOrNull { it.kind == KIND_MODE && (it.code == CODE_SYMBOLS || it.code == CODE_LETTERS) }
        ?.let { openMenu(it, quickLabels(), quickIcons, MENU_KIND_QUICK, sticky = true) }
    invalidate()
}

/** Jedna rada klaves pres celou sirku, uprostred vysky (pohled je vysoky jako dve klavesy); bez maker a napoved. */
internal fun KeyboardView.loadSampleRow() {
    numberRow = false
    unitW = width / sampleRow.length.toFloat()
    rowH = height / 2f
    keys = sampleRow.mapIndexed { i, c ->
        Key(i * unitW, rowH / 2f, unitW, rowH, i * unitW, unitW, c.lowercaseChar().code, KIND_CHAR, c.uppercase(), "", c.toString())
    }
    rowCount = 1
    rowTops[0] = rowH / 2f
    for ((i, k) in keys.withIndex()) {
        k.odd = i % 2 == 1
        k.paintId = -2 - i
    }
    sizeGlow(keys.size)
    updateMetrics()
    updateHintInfo()
    invalidate()
}

internal fun KeyboardView.loadSampleKey() {
    val t = sampleKey ?: return
    val m = sampleMargin.toFloat()
    numberRow = false
    unitW = t.w
    rowH = t.h
    keys = listOf(Key(m, m, t.w, t.h, m + (t.vx - t.x), t.vw, t.code, KIND_CHAR, t.label, t.alts, t.desc, t.src))
    rowCount = 1
    rowTops[0] = m
    sizeGlow(1)
    updateMetrics()
    updateHintInfo()
    invalidate()
}

/** Klavesa pismene `code` na `position`-tem miste slova (v ukazkove rade se pismena opakuji), jinak prvni s nim; -1. */
internal fun KeyboardView.wordKeyIndex(code: Int, position: Int): Int {
    if (sampleRow.isNotEmpty() && position < keys.size && keys[position].code == code) return position
    for (i in keys.indices) if (keys[i].kind == KIND_CHAR && keys[i].code == code) return i
    return -1
}

/**
 * Prida klavesam makra z `key_macros_hold` (podrzeni, s obrazkem makra z `macro_faces`);
 * makro, ktere uz neexistuje, klavesu nechava obycejnou.
 * Vola se jen pri nacteni rozlozeni (to bezi pri kazde zmene nastaveni i pri zobrazeni klavesnice), ne pri
 * kresleni ani klepnuti.
 */
internal fun KeyboardView.resolveMacros() {
    if (RustBridge.settings.keyMacrosHold.size() == 0) {
        for (k in keys) k.holdMacros = emptyList()
        return
    }
    val list = RustBridge.macros()
    for (k in keys) k.holdMacros = if (k.kind == KIND_CHAR) holdMacrosOf(k.src, list) else emptyList()
}
