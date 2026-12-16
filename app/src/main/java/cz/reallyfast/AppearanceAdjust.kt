package cz.reallyfast

import android.view.View
import android.widget.LinearLayout
import kotlin.math.roundToInt

// Nastavovani polohy znaku a napovedy a vysky radku nad nahledem.
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/** Zapne nastavovani polohy napovedy, nebo (`label`) polohy hlavniho znaku na klavese. */
internal fun AppearanceActivity.startAdjust(label: Boolean) {
    if (adjusting) return
    if (testMode) stopTest()
    currentBubble?.hide(immediate = true)
    cancelSwap()
    adjusting = true
    adjLabel = label
    saving = false
    applyPickMode()
    if (shownMode != KeyboardView.MODE_LETTERS) {
        shownMode = KeyboardView.MODE_LETTERS
        preview.setMode(KeyboardView.MODE_LETTERS)
    }
    val s = RustBridge.settings
    adjLocks = parseLocks(s.json.optJSONObject(if (label) "label_locks" else "hint_locks"))
    if (label) {
        preview.editLabelLocks = adjLocks
        preview.lockMarks = KeyboardView.LOCKS_LABEL
    } else {
        preview.editHintLocks = adjLocks
        preview.lockMarks = KeyboardView.LOCKS_HINT
        preview.hintFocus = true
    }
    preview.applyLocks()
    updateLockAllButton()
    showPad()
    adjX = if (label) s.keyLabelX else s.keyHintX
    adjY = if (label) s.keyLabelY else s.keyHintY
    if (label) {
        hintPad.setPosition(adjX, adjY)
        preview.setLabelOverride(adjX, adjY)
    } else {
        refreshHintRange()
    }
    testButton.visibility = View.GONE
    testView.visibility = View.INVISIBLE
    (if (label) labelAdjustButton else hintAdjustButton)?.text = getString(R.string.cancel)
    hintPanel.visibility = View.VISIBLE
    // Tlacitko Ulozit pritece zprava zpoza okraje obrazovky.
    hintSave.animate().cancel()
    hintSave.translationX = resources.displayMetrics.widthPixels.toFloat()
    hintSave.animate().translationX(0f).setDuration(250).start()
    paintPills()
}

/**
 * Volne misto nad prvni radou (rady posunute dolu) se v nahledu prekryje s tim, co je nad nim (stejne jako na skutecne
 * klavesnici s listou navrhu), aby radek nahledu nebyl zbytecne vysoky. V uprave radku plati prave nastavovana vyska listy.
 */
internal fun AppearanceActivity.applyPreviewOverlap() {
    val barDp = if (adjusting && adjRows) adjBarDp else RustBridge.settings.barHeightDp
    val eff = minOf(preview.topGap(), (barDp * resources.displayMetrics.density).toInt()).coerceAtLeast(0)
    preview.skipTopPx = eff
    val lp = preview.layoutParams as? LinearLayout.LayoutParams ?: return
    if (lp.topMargin != -eff) {
        lp.topMargin = -eff
        preview.layoutParams = lp
    } else {
        preview.invalidate()
    }
}

/** Zamkne / odemkne radu (od spodni rady): zapise se hned, aby rozlozeni v nahledu respektovalo zamek. */
internal fun AppearanceActivity.setRowLock(row: Int, on: Boolean) {
    val locks = RustBridge.settings.rowLocks
    if (row !in locks.indices) return
    locks[row] = on
    writeRowLocks(locks)
    preview.reloadLayout()
}

internal fun writeRowLocks(locks: BooleanArray) {
    val arr = org.json.JSONArray()
    for (v in locks) arr.put(v)
    val j = RustBridge.settings.edit()
    j.put("row_locks", arr)
    RustBridge.setSettings(j)
}

/** Zapne upravu vysky radku: ztmavena klavesnice bez pismen, u kazde rady sipka, tah posouva celou radu. */
internal fun AppearanceActivity.startRowEdit() {
    if (adjusting) return
    if (testMode) stopTest()
    currentBubble?.hide(immediate = true)
    cancelSwap()
    adjusting = true
    adjLabel = false
    adjRows = true
    saving = false
    applyPickMode()
    if (shownMode != KeyboardView.MODE_LETTERS) {
        shownMode = KeyboardView.MODE_LETTERS
        preview.setMode(KeyboardView.MODE_LETTERS)
    }
    adjOffsets = RustBridge.settings.rowOffsets
    origLocks = RustBridge.settings.rowLocks
    rowsSaved = false
    preview.editOffsets = adjOffsets.copyOf()
    preview.onRowEdited = { adjOffsets = it }
    preview.onRowLock = { row, on -> setRowLock(row, on) }
    preview.selectedRow = -1
    preview.rowTip = getString(R.string.row_tip)
    preview.rowEditMode = true
    testButton.visibility = View.GONE
    testView.visibility = View.INVISIBLE
    rowEditButton?.text = getString(R.string.cancel)
    hintPad.visibility = View.GONE
    hintTip.visibility = View.GONE
    lockAllButton.visibility = View.GONE
    // Nad nahledem jsou jen sipky pro presny posun vybrane rady a tlacitko Ulozit.
    captionRow.visibility = View.GONE
    rowArrows.visibility = View.VISIBLE
    hintPad.visibility = View.GONE
    hintPanel.layoutParams = hintPanel.layoutParams.also { it.height = dp(116f) }
    adjBarDp = RustBridge.settings.barHeightDp
    barEdit.barDp = adjBarDp
    barEdit.visibility = View.VISIBLE
    applyPreviewOverlap()
    hintPanel.visibility = View.VISIBLE
    hintSave.animate().cancel()
    hintSave.translationX = resources.displayMetrics.widthPixels.toFloat()
    hintSave.animate().translationX(0f).setDuration(250).start()
    paintPills()
}

/**
 * Prenastavi ovladac na rozsah polohy napovedy pro soucasne mezery a zasadi do nej ulozenou
 * hodnotu (pri zmene mezer behem nastavovani se hodnota ohrani novym rozsahem).
 */
internal fun AppearanceActivity.refreshHintRange() {
    val r = hintRange
    if (!preview.hintRange(r)) {
        r[0] = -0.5f
        r[1] = 1.5f
        r[2] = -0.5f
        r[3] = 1.5f
    }
    adjX = adjX.coerceIn(r[0], r[1])
    adjY = adjY.coerceIn(r[2], r[3])
    hintPad.setPosition(adjX, adjY)
    preview.setHintOverride(adjX, adjY)
}

/** Ukonci rezim nastavovani (pri ulozeni jsou hodnoty zapsane uz predtim). */
internal fun AppearanceActivity.finishAdjust() {
    if (!adjusting) return
    adjusting = false
    saving = false
    hintSave.animate().cancel()
    hintSave.translationX = 0f
    hintPanel.visibility = View.GONE
    if (adjRows) {
        adjRows = false
        // Zrusit: zamky se vrati, jak byly pred upravou.
        if (!rowsSaved && !RustBridge.settings.rowLocks.contentEquals(origLocks)) writeRowLocks(origLocks)
        preview.onRowLock = null
        preview.rowEditMode = false
        preview.editOffsets = null
        preview.onRowEdited = null
        hintPad.visibility = View.VISIBLE
        hintTip.visibility = View.VISIBLE
        lockAllButton.visibility = View.VISIBLE
        rowArrows.visibility = View.GONE
        captionRow.visibility = View.VISIBLE
        preview.selectedRow = -1
        preview.rowTip = ""
        hintPanel.layoutParams = hintPanel.layoutParams.also { it.height = dp(170f) }
        barEdit.visibility = View.GONE
        applyPreviewOverlap()
        rowEditButton?.text = getString(R.string.row_edit)
    } else {
        if (adjLabel) {
            preview.clearLabelOverride()
        } else {
            preview.hintFocus = false
            preview.clearHintOverride()
        }
        // Rozpracovane zamky se zahodi; ulozene uz jsou v nastaveni.
        preview.editLabelLocks = null
        preview.editHintLocks = null
        preview.lockMarks = 0
        preview.applyLocks()
        hintPad.clear()
    }
    applyTestButton()
    testView.visibility = View.VISIBLE
    hintAdjustButton?.text = getString(R.string.hint_adjust)
    labelAdjustButton?.text = getString(R.string.label_adjust)
    applyPickMode()
    // Po uprave se v kategoriich 0-4 nahled vraci do zkusebniho rezimu (jde zase psat).
    autoTestIfNeeded()
    paintPills()
}

/** Zvetsena klavesa: klavesa T (s napovedou), at je videt skutecny tvar. */
internal fun AppearanceActivity.showPad() {
    val sample = preview.keys.firstOrNull { it.src == 't'.code } ?: preview.keys.firstOrNull { it.kind == KeyboardView.KIND_CHAR }
    if (sample != null) hintPad.show(sample, adjLabel, preview.theme)
}

/** Klavesy, kterym jde polohu zamknout (znak vsem, napovedu jen tem, ktere ji maji). */
private fun AppearanceActivity.lockableKeys(): List<KeyboardView.Key> =
    preview.keys.filter { it.kind == KeyboardView.KIND_CHAR && (adjLabel || it.hint.isNotEmpty() || it.holdMacro != null) }

private fun AppearanceActivity.allLocked(): Boolean = lockableKeys().let { keys -> keys.isNotEmpty() && keys.all { adjLocks.containsKey(it.src) } }

internal fun AppearanceActivity.updateLockAllButton() {
    lockAllButton.text = getString(if (allLocked()) R.string.unlock_all else R.string.lock_all)
}

/** "Zamknout vse": nezamcene dostanou soucasnou polohu, zamcene si nechaji svou; "Odemknout vse" je vsechny uvolni. */
internal fun AppearanceActivity.toggleAllLocks() {
    if (!adjusting || adjRows || saving) return
    val unlock = allLocked()
    for (k in lockableKeys()) {
        if (unlock) adjLocks.remove(k.src)
        else if (!adjLocks.containsKey(k.src)) adjLocks[k.src] = floatArrayOf(adjX, adjY)
    }
    preview.applyLocks()
    updateLockAllButton()
}

/** Klepnuti na klavesu pri nastavovani polohy: zamkne ji tam, kde je, nebo odemkne (pak se srovna s ostatnimi). */
internal fun AppearanceActivity.toggleLock(key: KeyboardView.Key) {
    if (!adjusting || adjRows || saving || key.kind != KeyboardView.KIND_CHAR) return
    if (!adjLabel && key.hint.isEmpty() && key.holdMacro == null) return
    if (adjLocks.remove(key.src) == null) adjLocks[key.src] = floatArrayOf(adjX, adjY)
    preview.applyLocks()
    updateLockAllButton()
}

internal fun AppearanceActivity.saveAdjust() {
    if (!adjusting || saving) return
    saving = true
    val j = RustBridge.settings.edit()
    if (adjRows) {
        val arr = org.json.JSONArray()
        for (v in adjOffsets) arr.put((v * 1000f).roundToInt() / 1000.0)
        j.put("row_offsets", arr)
        j.put("bar_height_dp", adjBarDp)
        rowsSaved = true
    } else {
        j.put(if (adjLabel) "key_label_x" else "key_hint_x", (adjX * 1000f).roundToInt() / 1000.0)
        j.put(if (adjLabel) "key_label_y" else "key_hint_y", (adjY * 1000f).roundToInt() / 1000.0)
        val locks = org.json.JSONObject()
        for ((code, at) in adjLocks) locks.put(code.toString(), org.json.JSONArray().put((at[0] * 1000f).roundToInt() / 1000.0).put((at[1] * 1000f).roundToInt() / 1000.0))
        j.put(if (adjLabel) "label_locks" else "hint_locks", locks)
    }
    RustBridge.setSettings(j)
    SaveSound.play(this)
    // Tlacitko nejdriv odjede doprava za okraj, az pak se obrazovka vrati do normalu.
    hintSave.animate().cancel()
    hintSave.animate().translationX(resources.displayMetrics.widthPixels.toFloat()).setDuration(250)
        .withEndAction { finishAdjust() }.start()
}
