package cz.reallyfast

import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Vyber vzhledu v samostatnem okne (efekt po klepnuti, ocas, stopa, animace slova): nahore ukazka na rade klaves,
// pod ni seznam; zbytek obrazovky ztmavne.

/** Radek s nazvem vybrane volby; klepnuti otevre okno. `part` = co ukazka predvadi (SAMPLE_TAP nebo ONLY_*). */
internal fun AppearanceActivity.pickerRow(
    box: LinearLayout, labelRes: Int, values: List<String>, labels: List<String>, part: Int,
    current: () -> String, onPick: (String) -> Unit,
): View {
    val row = LinearLayout(this)
    row.gravity = Gravity.CENTER_VERTICAL
    row.minimumHeight = dp(52f)
    row.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val shown = label("", 15f, accent)
    row.addView(shown)
    val arrow = label("\u203A", 24f, dim)
    arrow.setPadding(dp(10f), 0, dp(4f), 0)
    row.addView(arrow)
    val paint = {
        shown.text = values.indexOf(current()).let { if (it >= 0) labels[it] else "" }
        shown.setTextColor(accent)
    }
    paint()
    fontPainters.add { paint() }
    row.setOnClickListener { showPicker(labelRes, values, labels, part, current, onPick) }
    box.addView(row, rowParams())
    return row
}

private fun AppearanceActivity.showPicker(
    titleRes: Int, values: List<String>, labels: List<String>, part: Int, current: () -> String, onPick: (String) -> Unit,
) {
    currentBubble?.hide(immediate = true)
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(10f), dp(8f), dp(10f), 0)
    val sample = RowSampleView(this, part)
    column.addView(sample, rowParams())
    val list = LinearLayout(this)
    list.orientation = LinearLayout.VERTICAL
    val scroll = ScrollView(this)
    scroll.addView(list)
    val items = ArrayList<TextView>()
    val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    fun paintItems() {
        val cur = current()
        for ((i, item) in items.withIndex()) {
            val on = values[i] == cur
            item.background = if (on) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            item.setTextColor(if (on) onAccent else text)
            item.isSelected = on
        }
    }
    for (i in values.indices) {
        val item = label(labels[i], 15f)
        item.gravity = Gravity.CENTER_VERTICAL
        item.minHeight = dp(46f)
        item.setPadding(dp(14f), dp(6f), dp(10f), dp(6f))
        item.setOnClickListener {
            onPick(values[i])
            paintItems()
            sample.restart()
        }
        items.add(item)
        val lp = rowParams()
        if (i > 0) lp.topMargin = dp(6f)
        list.addView(item, lp)
    }
    paintItems()
    val listHeight = minOf(dp(52f) * values.size, (resources.displayMetrics.heightPixels * 0.4f).toInt())
    column.addView(scroll, rowParams().also { it.height = listHeight; it.topMargin = dp(10f) })
    val dialog = AlertDialog.Builder(this)
        .setTitle(titleRes)
        .setView(column)
        .setPositiveButton(R.string.macro_help_finish, null)
        .show()
    frameDialog(dialog)
    // Zbytek obrazovky ztmavit.
    dialog.window?.setDimAmount(0.8f)
    // Seznam se posune tak, aby u vybrane polozky byly videt i predchozi a nasledujici.
    val chosen = values.indexOf(current()).coerceAtLeast(0)
    scroll.post { scroll.scrollTo(0, items[chosen].top - scroll.height / 2 + items[chosen].height / 2) }
}

/** Vyber efektu po klepnuti ("none" = vypnuty). */
internal fun AppearanceActivity.effectRow(box: LinearLayout) {
    val (values, labels) = tapEffects()
    pickerRow(box, R.string.tap_effect_label, values, labels, SAMPLE_TAP,
        { val j = RustBridge.settings.json; if (j.optBoolean("key_glow")) j.optString("tap_effect") else "none" },
        { v -> if (v == "none") update("key_glow", false) else updateAll("key_glow" to true, "tap_effect" to v) })
}
