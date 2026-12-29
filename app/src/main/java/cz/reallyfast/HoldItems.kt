package cz.reallyfast

import android.app.AlertDialog
import org.json.JSONObject

// Co klavesa nabidne pri podrzeni: znaky a makra v jednom poradi. Znaky drzi `key_alts`, makra `key_macros_hold`
// (klic = puvodni znak pozice a za nim poradi 1 az 4; bez cisla je makro na prvnim miste).

/** Musi sedet s MAX_KEY_MACROS v settings.rs. */
internal const val MAX_KEY_MACROS = 48

/** Musi sedet s MAX_HOLD_SLOTS v settings.rs. */
internal const val MAX_HOLD_SLOTS = 5

/** Makro na podrzeni klavesy: kolikate v nabidce je a jaky ma obrazek. */
internal class HoldMacro(val slot: Int, val macro: RustBridge.Macro, val face: Int)

/** Jedna polozka nabidky: znak, nebo makro (pak je `text` prazdny). */
internal class HoldItem(val text: String, val macro: RustBridge.Macro? = null, val face: Int = 0)

/** Slozi znaky a makra (serazena podle mista) do nabidky; makro za koncem se prida na konec. */
internal fun mergeHold(alts: String, macros: List<HoldMacro>): ArrayList<HoldItem> {
    val out = ArrayList<HoldItem>(alts.length + macros.size)
    var at = 0
    var next = 0
    while (at < alts.length || next < macros.size) {
        if (next < macros.size && (at >= alts.length || macros[next].slot <= out.size)) {
            val m = macros[next++]
            out.add(HoldItem("", m.macro, m.face))
        } else {
            val end = alts.offsetByCodePoints(at, 1)
            out.add(HoldItem(alts.substring(at, end)))
            at = end
        }
    }
    return out
}

internal fun KeyboardView.Key.holdItems(): ArrayList<HoldItem> = mergeHold(alts, holdMacros)

/** Kolik polozek se na podrzeni vejde; musi sedet s `hold_limit` v layout.rs. */
internal fun holdLimit(src: String): Int = if (src == "," || src == ".") AppearanceActivity.MAX_PUNCT_ALTS else AppearanceActivity.MAX_ALTS_EDIT

/** Klic mapy maker: znak pozice a poradi v nabidce. */
internal fun holdKey(src: String, slot: Int): String = if (slot == 0) src else src + slot

/** Znak pozice z klice mapy maker. */
internal fun holdSrc(key: String): String = if (key.isEmpty()) "" else key.substring(0, key.offsetByCodePoints(0, 1))

/** Smaze z upravovaneho nastaveni makra, pro ktera plati `test` (znak pozice, id). */
internal fun dropHold(j: JSONObject, test: (String, Long) -> Boolean) {
    val o = j.optJSONObject("key_macros_hold") ?: return
    for (k in o.keys().asSequence().toList()) if (test(holdSrc(k), o.optLong(k))) o.remove(k)
}

/** Zapise do upravovaneho nastaveni celou nabidku klavesy; znaky jen kdyz se lisi od `oldAlts`. */
internal fun putHold(j: JSONObject, src: String, oldAlts: String, items: List<HoldItem>) {
    val alts = items.joinToString("") { it.text }
    if (alts != oldAlts) (j.optJSONObject("key_alts") ?: JSONObject().also { j.put("key_alts", it) }).put(src, alts)
    dropHold(j) { s, _ -> s == src }
    val o = j.optJSONObject("key_macros_hold") ?: JSONObject().also { j.put("key_macros_hold", it) }
    for ((i, item) in items.withIndex()) item.macro?.let { if (i < MAX_HOLD_SLOTS) o.put(holdKey(src, i), it.id) }
}

/** Makra na podrzeni klavesy `src` (serazena podle mista); smazana makra se vynechaji. */
internal fun holdMacrosOf(src: Int, macros: List<RustBridge.Macro>): List<HoldMacro> {
    val s = RustBridge.settings
    val slots = s.keyMacrosHold.get(src) ?: return emptyList()
    val out = ArrayList<HoldMacro>(3)
    for (i in slots.indices) {
        if (slots[i] <= 0) continue
        val m = macros.firstOrNull { it.id == slots[i].toLong() } ?: continue
        out.add(HoldMacro(i, m, s.macroFaces.get(slots[i], 0).coerceIn(0, MacroFaces.COUNT - 1)))
    }
    return out
}

/** Znaky, ktere klavesa `src` nabizi pri podrzeni (hleda se na vsech strankach klavesnice). */
internal fun holdAltsOf(src: String): String {
    val code = src.codePointAt(0)
    for (mode in intArrayOf(MODE_LETTERS, MODE_SYMBOLS, MODE_SYMBOLS2)) try {
        val keys = JSONObject(RustBridge.layout(1000, 1000, mode, true)).getJSONArray("keys")
        for (i in 0 until keys.length()) {
            val k = keys.getJSONObject(i)
            if (k.getInt("kind") == KIND_CHAR && k.optInt("src", k.getInt("code")) == code) return k.getString("alts")
        }
    } catch (_: Throwable) {
        // Jadro neni k dispozici.
    }
    return ""
}

/**
 * Prida makro na podrzeni klavesy: na dalsi volne misto za znaky a makra, ktera tam uz jsou. Kdyz je plno, uzivatel
 * vybere, co se nahradi. `before` upravi nastaveni tesne pred zapisem, `done` se vola po zapisu.
 */
internal fun SettingsScreen.placeMacro(
    src: String, name: String, alts: String, m: RustBridge.Macro, before: (JSONObject) -> Unit = {}, done: () -> Unit = {},
) {
    val items = mergeHold(alts, holdMacrosOf(src.codePointAt(0), RustBridge.macros()))
    if (items.any { it.macro?.id == m.id }) {
        notice(getString(R.string.key_macro_there, m.name, name))
        return
    }
    fun write() {
        val j = RustBridge.settings.edit()
        before(j)
        putHold(j, src, alts, items)
        if ((j.optJSONObject("key_macros_hold")?.length() ?: 0) > MAX_KEY_MACROS) {
            notice(R.string.macro_button_full, long = true)
            return
        }
        RustBridge.setSettings(j)
        notice(getString(R.string.key_macro_placed, m.name, name))
        done()
    }
    if (items.size < holdLimit(src)) {
        items.add(HoldItem("", m))
        write()
        return
    }
    val names = items.mapIndexed { i, it -> "${i + 1}.   " + (it.macro?.let { old -> getString(R.string.key_macro_item, old.name) } ?: it.text) }
    AlertDialog.Builder(this)
        .setTitle(getString(R.string.key_macro_replace, name))
        .setItems(names.toTypedArray()) { _, which ->
            items[which] = HoldItem("", m)
            write()
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
}
