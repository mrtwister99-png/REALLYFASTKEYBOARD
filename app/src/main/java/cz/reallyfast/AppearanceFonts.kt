package cz.reallyfast

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// Vyber pisma klaves.
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/** Pismo ze souboru v assets/fonts (nebo systemove); pri chybe systemove. */
internal fun AppearanceActivity.faceOf(name: String): Typeface {
    if (name == "system") return Typeface.DEFAULT
    return fontFaces.getOrPut(name) {
        try { Typeface.createFromAsset(assets, "fonts/${KeyFonts.file(assets, name, 400)}") } catch (_: Throwable) { Typeface.DEFAULT }
    }
}

/**
 * Vyber pisma: radek ukazuje vybrane pismo jeho vlastnim pismem; klepnuti rozvine seznam, kde je
 * kazde pismo vykreslene sebou samym (ukazka textu + nazev). Seznam se sklada az pri prvnim otevreni.
 */
internal fun AppearanceActivity.fontRow(box: LinearLayout, labelRes: Int) {
    val fonts = ArrayList<String>()
    fonts.add("system")
    fonts.addAll(KeyFonts.list(assets))
    fun nice(f: String) = if (f == "system") getString(R.string.font_system) else f.substringBeforeLast('.')
    fun current(): String = RustBridge.settings.json.optString("key_font", "system").let { if (it in fonts) it else "system" }   
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.setPadding(0, dp(4f), 0, dp(6f))
    val head = LinearLayout(this)
    head.gravity = Gravity.CENTER_VERTICAL
    head.minimumHeight = dp(52f)
    head.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val shown = label("", 16f, accent)
    shown.maxLines = 1
    head.addView(shown)
    val arrow = label("\u203A", 24f, dim)
    arrow.setPadding(dp(10f), 0, dp(4f), 0)
    head.addView(arrow)
    col.addView(head, rowParams())
    val list = LinearLayout(this)
    list.orientation = LinearLayout.VERTICAL
    list.visibility = View.GONE
    col.addView(list, rowParams())
    val items = ArrayList<LinearLayout>()
    val names = ArrayList<TextView>()
    val samples = ArrayList<TextView>()
    fun paint() {
        val cur = current()
        shown.text = nice(cur)
        shown.typeface = faceOf(cur)
        shown.setTextColor(accent)
        val onA = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        for ((i, row) in items.withIndex()) {
            val on = fonts[i] == cur
            row.background = if (on) selectedPill(accent, dp(14f).toFloat()) else rounded(field, dp(14f).toFloat())
            samples[i].setTextColor(if (on) onA else text)
            names[i].setTextColor(if (on) onA else dim)
        }
    }
    fun fill() {
        for (f in fonts) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            val sample = label(getString(R.string.font_sample), 22f)
            sample.typeface = faceOf(f)
            sample.maxLines = 1
            val name = label(if (KeyFonts.isFamily(assets, f)) getString(R.string.font_has_weights, nice(f)) else nice(f), 11f, dim)
            item.addView(sample, rowParams())
            item.addView(name, rowParams())
            item.setOnClickListener {
                keepInPlace(head) {
                    update("key_font", f)
                    list.visibility = View.GONE
                    arrow.text = "›"
                }
                 onSettingTouched("key_font", col)
            }
            val lp = rowParams()
            lp.topMargin = dp(6f)
            list.addView(item, lp)
            items.add(item)
            samples.add(sample)
            names.add(name)
        }
        paint()
    }
    head.setOnClickListener {
        val open = list.visibility != View.VISIBLE
        keepInPlace(head) {
            if (open && items.isEmpty()) fill()
            list.visibility = if (open) View.VISIBLE else View.GONE
            arrow.text = if (open) "⌄" else "›"
        }
         onSettingTouched("key_font", col)
    }
    box.addView(col, rowParams())
    paint()
    fontPainters.add { paint() }
}
