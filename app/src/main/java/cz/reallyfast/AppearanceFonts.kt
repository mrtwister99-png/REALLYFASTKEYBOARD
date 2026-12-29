package cz.reallyfast

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// Vyber pisma klaves.
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/** Pismo ze souboru v assets/fonts, vlastni, nebo systemove; pri chybe systemove. */
internal fun AppearanceActivity.faceOf(name: String): Typeface {
    if (name == "system") return Typeface.DEFAULT
    return fontFaces.getOrPut(name) {
        try {
            if (KeyFonts.isUser(name)) KeyFonts.loadUser(this, name) else KeyFonts.load(assets, KeyFonts.file(assets, name, 400))
        } catch (_: Throwable) {
            Typeface.DEFAULT
        }
    }
}

/** Upozorneni na omezeni vlastniho pisma a potom vyber souboru. */
private fun AppearanceActivity.askUserFont() {
    confirmDialog(getString(R.string.font_add_warning), getString(R.string.font_add_pick), getString(R.string.cancel), false) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        try {
            @Suppress("DEPRECATION") startActivityForResult(i, AppearanceActivity.REQ_FONT)
        } catch (_: Throwable) {
            notice(R.string.font_import_failed, long = true)
        }
    }
}

/**
 * Vyber pisma: radek ukazuje vybrane pismo jeho vlastnim pismem; klepnuti rozvine seznam, kde je
 * kazde pismo vykreslene sebou samym (ukazka textu + nazev). Seznam se sklada az pri prvnim otevreni.
 */
internal fun AppearanceActivity.fontRow(box: LinearLayout, labelRes: Int) {
    val fonts = ArrayList<String>()
    // Systemove, pak vlastni pisma uzivatele, pak pribalena.
    fun collect() {
        fonts.clear()
        fonts.add("system")
        fonts.addAll(KeyFonts.userList(this))
        fonts.addAll(KeyFonts.list(assets))
    }
    collect()
    fun nice(f: String) = if (f == "system") getString(R.string.font_system) else KeyFonts.title(f)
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
    buttonRow(open, getString(R.string.font_add), accent) { askUserFont() }
    hintText(open, getString(R.string.font_add_hint))
    open.addView(scroller, rowParams())
    col.addView(open, rowParams())
    val items = ArrayList<LinearLayout>()
    val names = ArrayList<TextView>()
    val samples = ArrayList<TextView>()
    /** Krizky u vlastnich pisem (jinde null). */
    val crosses = ArrayList<TextView?>()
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
            crosses[i]?.setTextColor(if (on) onA else dim)
        }
    }
    // Vyska okna = prvni tri polozky (i s odstupy); meri se po rozlozeni.
    fun fitHeight() {
        list.post {
            var h = 0
            for (i in 0 until minOf(3, list.childCount)) {
                val c = list.getChildAt(i)
                h += c.height + (c.layoutParams as ViewGroup.MarginLayoutParams).topMargin
            }
            if (h > 0) { scroller.layoutParams.height = h; scroller.requestLayout() }
        }
    }
    var refill: () -> Unit = {}
    fun askDelete(f: String) {
        confirmDialog(getString(R.string.font_delete_confirm, nice(f)), getString(R.string.delete), getString(R.string.cancel), true) {
            val used = RustBridge.settings.keyFont == f
            KeyFonts.deleteUser(this, f)
            fontFaces.remove(f)
            refill()
            if (used) update("key_font", "system")
        }
    }
    fun fill() {
        for (f in fonts) {
            val column = LinearLayout(this)
            column.orientation = LinearLayout.VERTICAL
            val sample = label(getString(R.string.font_sample), 22f)
            sample.typeface = faceOf(f)
            sample.maxLines = 1
            val title = when {
                KeyFonts.isUser(f) -> getString(R.string.font_own, nice(f))
                KeyFonts.isFamily(assets, f) -> getString(R.string.font_has_weights, nice(f))
                else -> nice(f)
            }
            val name = label(title, 11f, dim)
            column.addView(sample, rowParams())
            column.addView(name, rowParams())
            val item = LinearLayout(this)
            item.gravity = Gravity.CENTER_VERTICAL
            item.setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            item.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            var cross: TextView? = null
            if (KeyFonts.isUser(f)) {
                cross = label("\u2715", 18f, dim)
                cross.gravity = Gravity.CENTER
                cross.contentDescription = getString(R.string.font_delete, nice(f))
                cross.setOnClickListener { askDelete(f) }
                item.addView(cross, LinearLayout.LayoutParams(dp(44f), dp(44f)))
            }
            item.setOnClickListener {
                keepInPlace(head) {
                    update("key_font", f)
                    open.visibility = View.GONE
                    arrow.text = "\u203A"
                }
                onSettingTouched("key_font", col)
            }
            val lp = rowParams()
            lp.topMargin = dp(6f)
            list.addView(item, lp)
            items.add(item)
            samples.add(sample)
            names.add(name)
            crosses.add(cross)
        }
        fitHeight()
        paint()
    }
    refill = {
        collect()
        val built = items.isNotEmpty()
        list.removeAllViews()
        items.clear()
        samples.clear()
        names.clear()
        crosses.clear()
        if (built) fill() else paint()
    }
    reloadFonts = refill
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

/** Zkopiruje vybrany soubor pisma na pozadi, rekne vysledek a pismo nastavi. */
internal fun AppearanceActivity.importFont(uri: Uri) {
    val app = applicationContext
    Thread {
        val result = KeyFonts.importUser(app, uri)
        runOnUiThread {
            if (result.status != KeyFonts.ImportStatus.OK) {
                // Text z obrazovky: applicationContext nezna jazyk vybrany v aplikaci.
                app.notice(
                    getText(when (result.status) {
                        KeyFonts.ImportStatus.NOT_A_FONT -> R.string.font_import_not_font
                        KeyFonts.ImportStatus.NO_LETTERS -> R.string.font_import_no_letters
                        KeyFonts.ImportStatus.TOO_BIG -> R.string.font_import_too_big
                        else -> R.string.font_import_failed
                    }),
                    long = true,
                )
                return@runOnUiThread
            }
            if (result.missing.isEmpty()) app.notice(getText(R.string.font_import_done))
            else app.notice(getString(R.string.font_import_missing, result.missing.toList().joinToString(" ")), long = true)
            if (isDestroyed) return@runOnUiThread
            if (inFront) useUserFont(result.name) else pendingFont = result.name
        }
    }.start()
}

internal fun AppearanceActivity.useUserFont(name: String) {
    fontFaces.remove(name)
    reloadFonts?.invoke()
    update("key_font", name)
}
