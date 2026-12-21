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
        try { KeyFonts.load(assets, KeyFonts.file(assets, name, 400)) } catch (_: Throwable) { Typeface.DEFAULT }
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
    // Seznam je v posuvnem okne s vyskou tri polozek, zbytek se dostane posouvanim.
    // dispatchTouchEvent dostane dotyk vzdy (i kdyz ho polozky seznamu zachyti), takze vnejsi obrazovka se po dobu tahu neposouva.
    val scroller = object : android.widget.ScrollView(this) {
        override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
            if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
            return super.dispatchTouchEvent(e)
        }
    }
    scroller.isVerticalScrollBarEnabled = true
    scroller.overScrollMode = View.OVER_SCROLL_NEVER
    scroller.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val note = label(getString(R.string.font_note), 12f, dim)
    note.setPadding(dp(4f), 0, dp(4f), dp(4f))
    val open = LinearLayout(this)
    open.orientation = LinearLayout.VERTICAL
    open.visibility = View.GONE
    open.addView(note, rowParams())
    open.addView(scroller, rowParams())
    col.addView(open, rowParams())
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
                    open.visibility = View.GONE
                    arrow.text = "›"
                }
                 onSettingTouched("key_font", col)
            }
            val lp = rowParams()
            lp.topMargin = dp(6f)
            list.addView(item, lp)
            items.add(item)
            if (items.size == 3) {
                // Vyska okna = prvni tri polozky (i s odstupy); meri se po rozlozeni.
                list.post {
                    var h = 0
                    for (i in 0 until minOf(3, list.childCount)) {
                        val c = list.getChildAt(i)
                        h += c.height + (c.layoutParams as ViewGroup.MarginLayoutParams).topMargin
                    }
                    if (h > 0) { scroller.layoutParams.height = h; scroller.requestLayout() }
                }
            }
            samples.add(sample)
            names.add(name)
        }
        paint()
    }
    head.setOnClickListener {
        val show = open.visibility != View.VISIBLE
        keepInPlace(head) {
            if (show && items.isEmpty()) fill()
            open.visibility = if (show) View.VISIBLE else View.GONE
            arrow.text = if (show) "⌄" else "›"
        }
         onSettingTouched("key_font", col)
    }
    box.addView(col, rowParams())
    paint()
    fontPainters.add { paint() }
}
