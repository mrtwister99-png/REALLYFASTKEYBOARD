package cz.reallyfast

import android.content.Context
import android.app.AlertDialog
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import cz.reallyfast.AppearanceActivity.Companion.MACRO_MAPS
import kotlin.math.max
import org.json.JSONObject

// Uprava jedne klavesy: pismeno, dalsi znaky, makro, prohozeni.

/** Sirka bubliny editoru v dp. */
private const val EDITOR_WIDTH = 300f

internal fun AppearanceActivity.cancelSwap() {
    pendingSrc = -1
    pendingChar = ""
    pendingMacro = null
    preview.markedSrc = Int.MIN_VALUE
    updateStatus()
}

// ------------------------------------------------------------------ mapa klaves

internal fun readMap(): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()
    val o = RustBridge.settings.json.optJSONObject("key_map") ?: return out
    for (k in o.keys()) out[k] = o.optString(k)
    return out
}

internal fun readAlts(): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()
    val o = RustBridge.settings.json.optJSONObject("key_alts") ?: return out
    for (k in o.keys()) out[k] = o.optString(k)
    return out
}

/**
 * Mapy se zapisuji jednim volanim, aby se rozlozeni prepocitalo jen jednou. Makra na klavesach se pri
 * zapisu bud vsechna smazou (`clearMacros`), nebo se smaze makro jedne klavesy (`dropMacroFor`).
 */
internal fun writeMaps(
    map: Map<String, String>, alts: Map<String, String>, resetSwaps: Boolean = false,
    clearMacros: Boolean = false, dropMacroFor: String? = null,
) {
    val obj = JSONObject()
    for ((k, v) in map) if (k != v) obj.put(k, v)
    val altsObj = JSONObject()
    for ((k, v) in alts) altsObj.put(k, v)
    val j = RustBridge.settings.edit()
    j.put("key_map", obj)
    j.put("key_alts", altsObj)
    for (name in MACRO_MAPS) {
        if (clearMacros) j.put(name, JSONObject()) 
    }
    if (dropMacroFor != null) dropHold(j) { src, _ -> src == dropMacroFor }
    if (resetSwaps) {
        j.put("swap_mode_enter", false)
        j.put("swap_shift_delete", false)
    }
    RustBridge.setSettings(j)
}

internal fun srcString(key: KeyboardView.Key): String = String(Character.toChars(key.src))

// ------------------------------------------------------------------ vyber klavesy

internal fun AppearanceActivity.onPick(key: KeyboardView.Key) {
    if (key.kind != KIND_CHAR) {
        // ?123/ABC (spodni rada) a Enter se prohazuji spolu, Shift (nebo prepinac symbolu v jeho slotu) a smazani take.
        val swapKey = when (key.kind) {
            KIND_ENTER -> "swap_mode_enter"
            KIND_MODE -> if (preview.isBottomRow(key)) "swap_mode_enter" else "swap_shift_delete"
            KIND_SHIFT, KIND_BACKSPACE -> "swap_shift_delete"
            else -> null
        }
        if (swapKey == null || pendingMacro != null) {
            notice(R.string.layout_not_editable)
            return
        }
        val on = !RustBridge.settings.json.optBoolean(swapKey)
        // Prohozeni specialnich klaves vzdy potvrdi uzivatel (Ano / Ne).
        val ask = if (swapKey == "swap_mode_enter") {
            if (on) R.string.swap_confirm_mode_enter_on else R.string.swap_confirm_mode_enter_off
        } else {
            if (on) R.string.swap_confirm_shift_delete_on else R.string.swap_confirm_shift_delete_off
        }
        confirmDialog(getString(ask), getString(R.string.yes), getString(R.string.no), false) {
            val j = RustBridge.settings.edit()
            j.put(swapKey, on)
            RustBridge.setSettings(j)
            val msg = if (swapKey == "swap_mode_enter") {
                if (on) R.string.swap_mode_enter_on else R.string.swap_mode_enter_off
            } else {
                if (on) R.string.swap_shift_delete_on else R.string.swap_shift_delete_off
            }
            notice(msg)
        }
        return
    }
    if (pendingSrc >= 0) {
        if (key.src != pendingSrc) {
            val map = readMap()
            map[String(Character.toChars(pendingSrc))] = key.label
            map[srcString(key)] = pendingChar
            cancelSwap()
            writeMaps(map, readAlts())
        } else {
            cancelSwap() // klepnuti na tu samou klavesu = zrusit
        }
        return
    }
    pendingMacro?.let {
        cancelSwap()
        placeMacro(srcString(key), key.label.uppercase(), key.alts, it)
        return
    }
    askChar(key)
}

// ------------------------------------------------------------------ editor klavesy (bublina)

internal fun AppearanceActivity.outline(color: Int) = GradientDrawable().apply {
    setColor(0)
    setStroke(dp(1.5f), color)
    cornerRadius = dp(10f).toFloat()
}

/** Tlacitko editoru: vyplnene svou barvou. */
internal fun AppearanceActivity.filledButton(textRes: Int, color: Int, onClick: () -> Unit): TextView {
    val b = label(getString(textRes), 12f, if (Theme.luminance(color) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt())
    b.typeface = Typeface.DEFAULT_BOLD
    b.gravity = Gravity.CENTER
    b.maxLines = 1
    b.isSingleLine = true
    b.setPadding(dp(2f), dp(9f), dp(2f), dp(9f))
    b.background = rounded(color, dp(10f).toFloat())
    b.setOnClickListener { onClick() }
    return b
}

internal fun AppearanceActivity.keyRectInWindow(key: KeyboardView.Key): Rect {
    val loc = IntArray(2)
    preview.getLocationInWindow(loc)
    return Rect(
        loc[0] + key.vx.toInt(), loc[1] + key.y.toInt(),
        loc[0] + (key.vx + key.vw).toInt(), loc[1] + (key.y + key.h).toInt(),
    )
}

internal fun AppearanceActivity.askChar(key: KeyboardView.Key) {
    val theme = preview.theme
    val was = key.holdItems()
    // Starsi nastaveni muze mit makro navic: to se ukaze taky, aby se o nic neprislo.
    val slots = arrayOfNulls<HoldItem>(maxOf(holdLimit(srcString(key)), minOf(was.size, MAX_HOLD_SLOTS)))
    for (i in slots.indices) slots[i] = was.getOrNull(i)

    // Levy sloupec: "Klik" + pole vypadajici jako klavesa.
    val keyW = max(dp(44f), (key.vw - dp(5f)).toInt())
    val keyH = max(dp(44f), (key.h - dp(8f)).toInt())
    val charEdit = EditText(this)
    charEdit.background = rounded(theme.key, RustBridge.settings.keyRadiusDp * resources.displayMetrics.density)
    charEdit.setTextColor(theme.text)
    charEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
    charEdit.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    charEdit.gravity = Gravity.CENTER
    charEdit.setPadding(0, 0, 0, 0)
    charEdit.isSingleLine = true
    charEdit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    charEdit.filters = arrayOf(InputFilter.LengthFilter(1))
    charEdit.setSelectAllOnFocus(true)
    charEdit.setText(key.label)
    val left = LinearLayout(this)
    left.orientation = LinearLayout.VERTICAL
    left.addView(label(getString(R.string.key_editor_click), 12f, dim).also { it.setPadding(0, 0, 0, dp(4f)) })
    left.addView(charEdit, LinearLayout.LayoutParams(keyW, keyH))

    // Pravy sloupec: "Podrz" + policko pro kazdou polozku nabidky (znak, nebo obrazek makra).
    val cells = LinearLayout(this)
    val cellW = minOf(dp(44f), (dp(EDITOR_WIDTH - 24f - 12f - 4f) - keyW - dp(6f) * (slots.size - 1)) / slots.size)
    lateinit var fillCell: (Int) -> Unit
    val changed = {
        // Nabidka jako pri dlouhem stisku, zive podle policek.
        preview.showHoldDemo(key, slots.filterNotNull())
        repositionEditor(animate = true)
    }
    fillCell = { i ->
        val item = slots[i]
        val cell: View = if (item?.macro != null) macroCell(item) {
            confirmDialog(getString(R.string.key_macro_remove, item.macro.name), getString(R.string.key_macro_remove_do), getString(R.string.cancel), true) {
                slots[i] = null
                fillCell(i)
                changed()
            }
        } else charCell(item?.text ?: "", i + 1) {
            slots[i] = if (it.isEmpty()) null else HoldItem(it)
            changed()
        }
        val lp = LinearLayout.LayoutParams(cellW, keyH)
        if (i > 0) lp.leftMargin = dp(6f)
        if (i < cells.childCount) cells.removeViewAt(i)
        cells.addView(cell, i, lp)
    }
    for (i in slots.indices) fillCell(i)
    val right = LinearLayout(this)
    right.orientation = LinearLayout.VERTICAL
    right.addView(label(getString(R.string.key_editor_hold), 12f, dim).also { it.setPadding(0, 0, 0, dp(4f)) })
    right.addView(cells)

    val top = LinearLayout(this)
    top.addView(left, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val rlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    rlp.leftMargin = dp(12f)
    top.addView(right, rlp)

    // Zmeny se zapisou samy pri zavreni bubliny; tlacitka Prohodit / Puvodni / Makro jsou nad nahledem (editBar).
    var savedChar = key.label
    var savedItems: List<HoldItem> = was.take(slots.size)
    editSave = {
        val typed = charEdit.text.toString().trim()
        val items = slots.filterNotNull()
        val sameItems = items.size == savedItems.size && items.indices.all { items[it].text == savedItems[it].text && items[it].macro?.id == savedItems[it].macro?.id }
        // Neplatny znak se nezapise, klavese zustane jeji dosavadni.
        val valid = typed == savedChar || validChar(typed)
        if (!valid) notice(R.string.layout_char_invalid)
        val char = if (valid) typed else savedChar
        if (char != savedChar || !sameItems) {
            savedChar = char
            savedItems = items
            saveKey(key, char, if (sameItems) null else items)
        }
    }
    editSwap = {
        editSave?.invoke()
        closeEditor()
        pendingMacro = null
        pendingSrc = key.src
        pendingChar = savedChar
        preview.markedSrc = key.src
        updateStatus()
    }
    editOriginal = {
        // Rozepsane zmeny se zahodi, klavesa se vraci do puvodniho stavu.
        editSave = null
        closeEditor()
        val map = readMap()
        val altsMap = readAlts()
        map.remove(srcString(key))
        altsMap.remove(srcString(key))
        writeMaps(map, altsMap, dropMacroFor = srcString(key))
    }
    editMacro = {
        editSave?.invoke()
        closeEditor()
        pickMacro(key.src)
    }

    val form = LinearLayout(this)
    form.orientation = LinearLayout.VERTICAL
    form.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
    form.addView(top, rowParams())
    // Fokus drzi nepsaci pohled, aby se skutecna klavesnice neotevrela sama.
    form.isFocusableInTouchMode = true

    val bubble = Bubble(this, form, passThrough = false, widthDp = EDITOR_WIDTH.toInt())
    bubble.outline(accent)
    bubble.passViews = listOf(editBar) // tlacitka v radku nahledu zustavaji pouzitelna
    editor = bubble
    editorKey = key
    editorKeyRect.set(keyRectInWindow(key))
    bubble.onHidden = {
        removeEditorListener()
        val save = editSave
        editor = null
        editorKey = null
        editSwap = null
        editOriginal = null
        editSave = null
        editMacro = null
        preview.hideAltsDemo()
        setEditing()
        save?.invoke()
    }
    preview.showHoldDemo(key, slots.filterNotNull())
    setEditing()
    bubble.show(editorAnchor())
    form.requestFocus()
    rootView.viewTreeObserver.addOnGlobalLayoutListener(editorLayoutListener)
}

/** Policko s obrazkem makra; klepnuti nabidne jeho odebrani. */
private fun AppearanceActivity.macroCell(item: HoldItem, onClick: () -> Unit): View {
    val face = android.widget.ImageView(this)
    face.setImageResource(MacroFaces.IMAGES[item.face])
    face.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
    face.setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
    face.background = rounded(field, dp(10f).toFloat())
    face.contentDescription = getString(R.string.key_macro_item, item.macro?.name ?: "")
    face.setOnClickListener { onClick() }
    return face
}

/**
 * Seznam ulozenych maker (nazev + zkratka). Zvolene makro se prida na podrzeni klavesy `src`; bez ni se ceka na
 * klepnuti na klavesu v nahledu.
 */
internal fun AppearanceActivity.pickMacro(src: Int?) {
    val macros = RustBridge.macros()
    if (macros.isEmpty()) {
        notice(R.string.key_macro_empty, long = true)
        return
    }
    cancelSwap()
    val names = macros.map { if (it.shortcut.isEmpty()) it.name else "${it.name}  (${it.shortcut})" }
    AlertDialog.Builder(this)
        .setTitle(R.string.key_macro_title)
        .setItems(names.toTypedArray()) { _, which ->
            val m = macros[which]
            val key = if (src == null) null else preview.keys.firstOrNull { it.kind == KIND_CHAR && it.src == src }
            if (key != null) {
                placeMacro(srcString(key), key.label.uppercase(), key.alts, m)
            } else {
                pendingMacro = m
                updateStatus()
            }
        }
        .show()
}

internal fun AppearanceActivity.removeEditorListener() {
    val vto = rootView.viewTreeObserver
    if (vto.isAlive) vto.removeOnGlobalLayoutListener(editorLayoutListener)
}

internal fun AppearanceActivity.closeEditor() {
    hideIme()
    editor?.hide()
}

internal fun AppearanceActivity.hideIme() {
    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    imm.hideSoftInputFromWindow(rootView.windowToken, 0)
}

/** Radek nahledu (kde jsou tlacitka) v souradnicich okna. */
internal fun AppearanceActivity.captionRectInWindow(): Rect {
    val loc = IntArray(2)
    editBar.getLocationInWindow(loc)
    return Rect(loc[0], loc[1], loc[0] + editBar.width, loc[1] + editBar.height)
}

/**
 * Kotva editoru: klavesa v dolni rade -> bublina primo nad nabidkou variant (nebo nad klavesou,
 * kdyz variant neni); klavesa ve vyssi rade -> primo nad radkem nahledu, tedy cela nad klavesnici.
 * Kdyz je klavesnice nahledu schovana (otevrena skutecna klavesnice), je kotvou radek s tlacitky.
 * Vzdy v ramci viditelne oblasti okna.
 */
internal fun AppearanceActivity.editorAnchor(): Rect {
    val key = editorKey ?: return Rect(editorKeyRect)
    val r = Rect()
    rootView.getWindowVisibleDisplayFrame(r)
    val l0 = IntArray(2)
    val l1 = IntArray(2)
    rootView.getLocationInWindow(l0)
    rootView.getLocationOnScreen(l1)
    val visibleBottom = r.bottom - (l1[1] - l0[1])
    val keyboardShown = previewBox.visibility == View.VISIBLE && preview.visibility == View.VISIBLE && preview.width > 0
    var top = captionRectInWindow().top
    if (keyboardShown) {
        editorKeyRect.set(keyRectInWindow(key))
        if (preview.isBottomRow(key)) {
            val loc = IntArray(2)
            preview.getLocationInWindow(loc)
            top = loc[1] + preview.stripTopFor(key).toInt()
        }
    }
    top = minOf(top, visibleBottom)
    return Rect(editorKeyRect.left, top, editorKeyRect.right, top)
}

internal fun AppearanceActivity.repositionEditor(animate: Boolean = false) {
    val b = editor ?: return
    b.moveTo(editorAnchor(), animate)
}

/** Podporuje se jen jeden znak z zakladni roviny (jedna Rust `char` = jeden UTF-16 znak). */
private fun validChar(typed: String): Boolean {
    val cp = if (typed.isEmpty()) -1 else typed.codePointAt(0)
    return cp in 0..0xFFFF && !Character.isWhitespace(cp) && !Character.isISOControl(cp)
}

/** Zapise znak klavesy a jeji nabidku pri podrzeni (`items` null = nabidka se nemenila). */
private fun saveKey(key: KeyboardView.Key, char: String, items: List<HoldItem>?) {
    val src = srcString(key)
    val j = RustBridge.settings.edit()
    val map = j.optJSONObject("key_map") ?: JSONObject().also { j.put("key_map", it) }
    if (char == src) map.remove(src) else map.put(src, char)
    if (items != null) putHold(j, src, key.alts, items)
    RustBridge.setSettings(j)
}
