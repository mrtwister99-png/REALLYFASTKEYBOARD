package cz.reallyfast

import android.content.Context
import android.app.AlertDialog
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import cz.reallyfast.AppearanceActivity.Companion.MACRO_MAPS
import cz.reallyfast.AppearanceActivity.Companion.MAX_ALTS_EDIT
import kotlin.math.max
import org.json.JSONObject

// Uprava jedne klavesy: pismeno, dalsi znaky, makro, prohozeni.

internal fun AppearanceActivity.cancelSwap() {
    pendingSrc = -1
    pendingChar = ""
    preview.markedSrc = Int.MIN_VALUE
    updateStatus()
}

// ------------------------------------------------------------------ mapa klaves

internal fun AppearanceActivity.readMap(): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()
    val o = RustBridge.settings.json.optJSONObject("key_map") ?: return out
    for (k in o.keys()) out[k] = o.optString(k)
    return out
}

internal fun AppearanceActivity.readAlts(): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()
    val o = RustBridge.settings.json.optJSONObject("key_alts") ?: return out
    for (k in o.keys()) out[k] = o.optString(k)
    return out
}

internal fun AppearanceActivity.readMacroKeys(): Set<String> {
    val j = RustBridge.settings.json
    val out = HashSet<String>()
    for (name in arrayOf("key_macros", "key_macros_hold")) j.optJSONObject(name)?.keys()?.forEach { out.add(it) }
    return out
}

/**
 * Mapy se zapisuji jednim volanim, aby se rozlozeni prepocitalo jen jednou. Makra na klavesach se pri
 * zapisu bud vsechna smazou (`clearMacros`), nebo se smaze makro jedne klavesy (`dropMacroFor`).
 */
internal fun AppearanceActivity.writeMaps(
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
        if (clearMacros) j.put(name, JSONObject()) else if (dropMacroFor != null) j.optJSONObject(name)?.remove(dropMacroFor)
    }
    if (resetSwaps) {
        j.put("swap_mode_enter", false)
        j.put("swap_shift_delete", false)
    }
    RustBridge.setSettings(j)
}

internal fun AppearanceActivity.srcString(key: KeyboardView.Key): String = String(Character.toChars(key.src))

// ------------------------------------------------------------------ vyber klavesy

internal fun AppearanceActivity.onPick(key: KeyboardView.Key) {
    if (key.kind != KeyboardView.KIND_CHAR) {
        // ?123/ABC (spodni rada) a Enter se prohazuji spolu, Shift (nebo prepinac symbolu v jeho slotu) a smazani take.
        val swapKey = when (key.kind) {
            KeyboardView.KIND_ENTER -> "swap_mode_enter"
            KeyboardView.KIND_MODE -> if (preview.isBottomRow(key)) "swap_mode_enter" else "swap_shift_delete"
            KeyboardView.KIND_SHIFT, KeyboardView.KIND_BACKSPACE -> "swap_shift_delete"
            else -> null
        }
        if (swapKey == null) {
            Toast.makeText(this, R.string.layout_not_editable, Toast.LENGTH_SHORT).show()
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
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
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
    askChar(key)
}

// ------------------------------------------------------------------ editor klavesy (bublina)

internal fun AppearanceActivity.outline(color: Int) = GradientDrawable().apply {
    setColor(0)
    setStroke(dp(1.5f), color)
    cornerRadius = dp(10f).toFloat()
}

/** Tlacitko editoru: pruhledne s barevnym obrysem a barevnym textem. */
internal fun AppearanceActivity.outlinedButton(textRes: Int, color: Int, onClick: () -> Unit): TextView {
    val b = label(getString(textRes), 12f, color)
    b.typeface = Typeface.DEFAULT_BOLD
    b.gravity = Gravity.CENTER
    b.maxLines = 1
    b.isSingleLine = true
    b.setPadding(dp(2f), dp(7f), dp(2f), dp(7f))
    b.background = outline(color)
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
    val preAlts = key.alts.take(MAX_ALTS_EDIT)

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

    // Pravy sloupec: "Podrz" + pole pro znaky pri podrzeni.
    val altsEdit = EditText(this)
    altsEdit.background = rounded(field, dp(10f).toFloat())
    altsEdit.setTextColor(text)
    altsEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
    altsEdit.setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
    altsEdit.isSingleLine = true
    altsEdit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    altsEdit.filters = arrayOf(InputFilter.LengthFilter(MAX_ALTS_EDIT))
    altsEdit.setText(preAlts)
    val right = LinearLayout(this)
    right.orientation = LinearLayout.VERTICAL
    right.addView(label(getString(R.string.key_editor_hold), 12f, dim).also { it.setPadding(0, 0, 0, dp(4f)) })
    right.addView(altsEdit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyH))

    val top = LinearLayout(this)
    top.addView(left, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val rlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    rlp.leftMargin = dp(12f)
    top.addView(right, rlp)

    // Tlacitka Prohodit / Puvodni / Ulozit jsou v radku nahledu (editBar); tady jen jejich akce.
    editSwap = {
        closeEditor()
        pendingSrc = key.src
        pendingChar = key.label
        preview.markedSrc = key.src
        updateStatus()
    }
    editOriginal = {
        closeEditor()
        val map = readMap()
        val altsMap = readAlts()
        map.remove(srcString(key))
        altsMap.remove(srcString(key))
        writeMaps(map, altsMap, dropMacroFor = srcString(key))
    }
    editMacro = { pickMacro(key) }
    editSave = {
        val typedAlts = altsEdit.text.toString()
        // Nezmenene pole zustane beze zmeny (vychozi varianty delsi nez 5 se tak neorezou).
        val outAlts = if (typedAlts == preAlts) key.alts else typedAlts
        if (saveChar(key, charEdit.text.toString().trim(), outAlts, key.alts)) closeEditor()
    }

    val form = LinearLayout(this)
    form.orientation = LinearLayout.VERTICAL
    form.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
    form.addView(top, rowParams())
    // Prirazena makra klavesy: male tlumene radky pod polem.
    key.macro?.let { m -> form.addView(macroLine(R.string.key_editor_macro_click, m), rowParams()) }
    key.holdMacro?.let { m -> form.addView(macroLine(R.string.key_editor_macro_hold, m), rowParams()) }
    // Fokus drzi nepsaci pohled, aby se skutecna klavesnice neotevrela sama.
    form.isFocusableInTouchMode = true

    val bubble = Bubble(this, form, passThrough = false, widthDp = 300)
    bubble.passViews = listOf(editBar) // tlacitka v radku nahledu zustavaji pouzitelna
    editor = bubble
    editorKey = key
    editorKeyRect.set(keyRectInWindow(key))
    bubble.onHidden = {
        removeEditorListener()
        editor = null
        editorKey = null
        editSwap = null
        editOriginal = null
        editSave = null
        editMacro = null
        preview.hideAltsDemo()
        setEditing(false)
    }
    // Nabidka variant jako pri dlouhem stisku, zive podle pole "Podrz".
    preview.showAltsDemo(key, preAlts)
    altsEdit.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) {
            if (editor == null) return
            preview.showAltsDemo(key, s?.toString() ?: "")
            repositionEditor(animate = true)
        }
    })
    setEditing(true)
    bubble.show(editorAnchor())
    form.requestFocus()
    rootView.viewTreeObserver.addOnGlobalLayoutListener(editorLayoutListener)
}

internal fun AppearanceActivity.macroLine(fmtRes: Int, m: RustBridge.Macro): TextView =
    label(getString(fmtRes, m.name), 12f, dim).also {
        it.setPadding(0, dp(8f), 0, 0)
        it.maxLines = 1
        it.ellipsize = TextUtils.TruncateAt.END
    }

/**
 * Seznam ulozenych maker (nazev + zkratka) a "Bez makra". Zvolene makro se pak priradi na klik nebo na podrzeni
 * (druhy dialog); pri klepnuti se klavese nahodne vybere jeden z obrazku. Po zapisu se editor zavre.
 */
internal fun AppearanceActivity.pickMacro(key: KeyboardView.Key) {
    val macros = RustBridge.macros()
    if (macros.isEmpty()) {
        Toast.makeText(this, R.string.key_macro_empty, Toast.LENGTH_LONG).show()
        return
    }
    val names = ArrayList<String>(macros.size + 1)
    names.add(getString(R.string.key_macro_none))
    for (m in macros) names.add(if (m.shortcut.isEmpty()) m.name else "${m.name}  (${m.shortcut})")
    AlertDialog.Builder(this)
        .setTitle(R.string.key_macro_title)
        .setItems(names.toTypedArray()) { _, which ->
            if (which == 0) writeKeyMacro(key, 0, hold = false) else pickMacroPlace(key, macros[which - 1].id)
        }
        .show()
}

/** Kam s makrem: na klik (klavesa ukaze obrazek) nebo na podrzeni (klavesa zustane, jak je). */
internal fun AppearanceActivity.pickMacroPlace(key: KeyboardView.Key, id: Long) {
    AlertDialog.Builder(this)
        .setTitle(R.string.key_macro_place_title)
        .setItems(arrayOf(getString(R.string.key_macro_on_click), getString(R.string.key_macro_on_hold))) { _, which ->
            writeKeyMacro(key, id, hold = which == 1)
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

/** Zapise makro klavese (`id` 0 = smazat obe makra klavesy i s obrazkem) a zavre editor. */
internal fun AppearanceActivity.writeKeyMacro(key: KeyboardView.Key, id: Long, hold: Boolean) {
    closeEditor()
    val src = srcString(key)
    val j = RustBridge.settings.edit()
    for (name in MACRO_MAPS) {
        val o = j.optJSONObject(name) ?: JSONObject().also { j.put(name, it) }
        if (id == 0L) o.remove(src)
    }
    if (id != 0L) {
        if (hold) {
            j.getJSONObject("key_macros_hold").put(src, id)
        } else {
            j.getJSONObject("key_macros").put(src, id)
        }
    }
    RustBridge.setSettings(j)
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
    captionRow.getLocationInWindow(loc)
    return Rect(loc[0], loc[1], loc[0] + captionRow.width, loc[1] + captionRow.height)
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

/** Ulozi znak a znaky pri podrzeni; false = neplatny znak (editor zustane otevreny). */
internal fun AppearanceActivity.saveChar(key: KeyboardView.Key, typed: String, typedAlts: String, oldAlts: String): Boolean {
    // Podporuje se jen jeden znak z zakladni roviny (jedna Rust `char` = jeden UTF-16 znak).
    val cp = if (typed.isEmpty()) -1 else typed.codePointAt(0)
    if (cp !in 0..0xFFFF || Character.isWhitespace(cp) || Character.isISOControl(cp)) {
        Toast.makeText(this, R.string.layout_char_invalid, Toast.LENGTH_SHORT).show()
        return false
    }
    val map = readMap()
    map[srcString(key)] = String(Character.toChars(cp))
    val altsMap = readAlts()
    val cleanAlts = typedAlts.filter { !it.isWhitespace() && !Character.isISOControl(it) }
    if (cleanAlts != oldAlts) altsMap[srcString(key)] = cleanAlts
    writeMaps(map, altsMap)
    return true
}
