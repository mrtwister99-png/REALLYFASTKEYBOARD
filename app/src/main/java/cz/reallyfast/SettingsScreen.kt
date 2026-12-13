package cz.reallyfast

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

/**
 * Hotovy styl: barvy, ktere se nastavi jednim klepnutim (vzdy jako vlastni tema). Se `slot` >= 0 se misto barev
 * nacte cely vychozi vzhled daneho profilu (barvy tady pak slouzi jen miniature a oznaceni).
 */
private class Preset(val name: String, val bg: String, val key: String, val text: String, val accent: String, val slot: Int = -1)

/** Miniatura klavesnice v barvach stylu. */
@SuppressLint("ViewConstructor")
private class PresetTile(context: Context, private val colors: Theme, private val filled: Boolean) : View(context) {
    var selectedStyle = false
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 12f * d
        paint.style = Paint.Style.FILL
        paint.color = colors.background
        rect.set(d, d, w - d, h - d)
        canvas.drawRoundRect(rect, r, r, paint)
        val pad = 8f * d
        val gap = 3f * d
        val kw = (w - 2 * pad - 3 * gap) / 4f
        val kh = (h - 2 * pad - 2 * gap) / 3f
        // Bez vyplne klaves jsou videt jen znaky: misto klavesy kratka carka v barve pisma.
        paint.color = if (filled) colors.key else colors.text
        for (row in 0 until 2) for (col in 0 until 4) {
            val x = pad + col * (kw + gap)
            val y = pad + row * (kh + gap)
            if (filled) rect.set(x, y, x + kw, y + kh)
            else rect.set(x + kw * 0.32f, y + kh * 0.28f, x + kw * 0.68f, y + kh * 0.72f)
            canvas.drawRoundRect(rect, 3f * d, 3f * d, paint)
        }
        val y = pad + 2 * (kh + gap)
        if (filled) rect.set(pad, y, pad + 3 * kw + 2 * gap, y + kh)
        else rect.set(pad + kw * 0.6f, y + kh * 0.42f, pad + 3 * kw + 2 * gap - kw * 0.6f, y + kh * 0.58f)
        canvas.drawRoundRect(rect, 3f * d, 3f * d, paint)
        paint.color = colors.accent
        rect.set(pad + 3 * (kw + gap), y, w - pad, y + kh)
        canvas.drawRoundRect(rect, 3f * d, 3f * d, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (if (selectedStyle) 2f else 1f) * d
        paint.color = if (selectedStyle) colors.accent else 0x33FFFFFF
        rect.set(d, d, w - d, h - d)
        canvas.drawRoundRect(rect, r, r, paint)
    }
}

/**
 * Spolecny zaklad obrazovek s nastavenim: radky (prepinac, posuvnik, volba, barva, styly).
 * Kazda zmena se hned zapise pres Rust do settings.json (RustBridge.setSettings -> validace ->
 * soubor + zaloha v SharedPreferences) a bezici klavesnice ji prevezme bez restartu.
 */
abstract class SettingsScreen : BaseScreen() {

    private companion object {
        /** Jak casto se behem tazeni ve vyberu barvy zapisuje. */
        private const val LIVE_COLOR_MS = 60L
        /** Zakladni styl, ze ktereho vychazeji pripravene styly bez vlastniho slotu. */
        private const val BASE_SLOT = 2
        val PRESETS = listOf(
            // Se `slot` nacitaji cely vzhled z jadra (0 az 4 = vychozi profily, 5 az 10 = styly navic), ostatni meni jen barvy.
            Preset("Default", "#101012", "", "#F5F5F7", "#1C70FF", slot = 0),
            Preset("Amber", "#101012", "", "#F5F5F7", "#F59E0B"),
            Preset("Paper", "#E6E8EC", "#FFFFFF", "#15151A", "#2563EB"),
            Preset("Black&white", "#446169", "#FFFFFF", "#000000", "#FF3100", slot = 8),
            Preset("Easy", "#E9E9E9", "", "#030373", "#2563EB", slot = 6),
            Preset("Night", "#1B161C", "#33027D", "#B3B3B3", "#AFC43A", slot = 9),
            Preset("We cute", "#DBDBDB", "#7C050D", "#FCFCFC", "#007EFF", slot = 5),
            Preset("Go for it!", "#2929BB", "#959595", "#000000", "#FF0000", slot = 7),
            Preset("No way!", "#080808", "", "#515151", "#07F800", slot = 10),
        )
        /** Klice tri barev motivu: pri zmene se motiv prepne na "custom" (viz writeColor). */
        val THEME_COLOR_KEYS = listOf("custom_background", "custom_key", "custom_text")
    }

    private val refreshers = ArrayList<() -> Unit>()
    private var colorDialog: Dialog? = null
    private val listener: () -> Unit = {
        onSettingsChanged()
        for (r in refreshers) r()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RustBridge.init(this)
        RustBridge.listeners.add(listener)
    }

    override fun onPause() {
        colorDialog?.dismiss()
        super.onPause()
    }

    override fun onDestroy() {
        colorDialog?.dismiss()
        RustBridge.listeners.remove(listener)
        super.onDestroy()
    }

    /** Zavolano pri kazde zmene nastaveni, pred obnovenim radku. */
    protected open fun onSettingsChanged() {}

    /** Zavolano po zapisu jedne hodnoty z radku (napr. ukazka neonu v nahledu). */
    protected open fun onSettingUpdated(key: String, value: Any) {}

    /** Vyber barvy nastaveni `key` se otevrel / zavrel (nahled muze po dobu vyberu drzet ukazku). */
    protected open fun onColorPickerState(key: String, open: Boolean) {}

    /** Zavolano tesne pred zapisem hodnoty (rozlozeni je jeste puvodni). */
    protected open fun onSettingWillUpdate(key: String, value: Any) {}

    /** Uzivatel se dotkl radku nastaveni `key` (klepnuti, zmena, zacatek tahu): ukazka a napoveda. `anchor` = radek. */
    protected open fun onSettingTouched(key: String, anchor: View) {}

    /** Svisly kontejner rolovaciho obsahu obrazovky. */
    protected fun contentColumn(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(16f), dp(20f), dp(16f), dp(28f))
        return c
    }

    internal fun update(key: String, value: Any) {
        onSettingWillUpdate(key, value)
        val j = RustBridge.settings.edit()
        j.put(key, value)
        RustBridge.setSettings(j)
        onSettingUpdated(key, value)
    }

    /** Zapise vic hodnot jednim volanim (rozlozeni se prepocita jednou); ukazky se pusti pro kazdy klic. */
    internal fun updateAll(vararg pairs: Pair<String, Any>) {
        for ((k, v) in pairs) onSettingWillUpdate(k, v)
        val j = RustBridge.settings.edit()
        for ((k, v) in pairs) j.put(k, v)
        RustBridge.setSettings(j)
        for ((k, v) in pairs) onSettingUpdated(k, v)
    }

    // ------------------------------------------------------------------ stavebni prvky

    /**
     * Prepinac. S `helpRes` je mezi popiskem a prepinacem kulate "?"; klepnuti otevre nad nim
     * bublinu s napovedou, ktera se po `helpMs` (nebo klepnutim kamkoli) zase zasune.
     */
    internal fun switchRow(
        box: LinearLayout, labelRes: Int, key: String, helpRes: Int = 0, helpMs: Long = 5000, hintRes: Int = 0,
        dependsOn: String = "", blockedMessage: (() -> Int)? = null,
    ) {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(52f)
        row.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (helpRes != 0) {
            val circle = TextView(this)
            circle.text = "?"
            circle.gravity = Gravity.CENTER
            circle.setTextColor(dim)
            circle.textSize = 13f
            circle.typeface = Typeface.DEFAULT_BOLD
            circle.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0)
                setStroke(dp(1.5f), HELP_YELLOW)
            }
            val hit = FrameLayout(this)
            hit.contentDescription = getString(helpRes)
            hit.addView(circle, FrameLayout.LayoutParams(dp(24f), dp(24f), Gravity.CENTER))
            var help: Bubble? = null
            hit.setOnClickListener {
                val old = help
                // Klepnuti na "?" pri otevrene bubline ji jen zavre (zavrela se uz pri dotyku).
                if (old != null && (old.isShowing || SystemClock.uptimeMillis() - old.hideStartedAt < 500)) return@setOnClickListener
                val tv = label(getString(helpRes), 13.5f)
                tv.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                val bubble = Bubble(this, tv, passThrough = true, autoHideMs = helpMs)
                help = bubble
                bubble.show(bubble.anchorOf(circle))
            }
            row.addView(hit, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        }
        val sw = ToggleView(this)
        sw.accent = accent
        sw.contentDescription = getString(labelRes)
        sw.setChecked(RustBridge.settings.json.optBoolean(key), false)
        sw.onChange = { checked ->
            val blocked = if (checked) blockedMessage?.invoke() ?: 0 else 0
            if (blocked != 0) {
                // Zapnout nejde: prepinac se vrati a ukaze se proc.
                sw.setChecked(false, false)
                Toast.makeText(this, blocked, Toast.LENGTH_LONG).show()
            } else if (RustBridge.settings.json.optBoolean(key) != checked) {
                update(key, checked)
                onSettingTouched(key, row)
            }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        box.addView(row, rowParams())
        val hint = if (hintRes != 0) hintText(box, getString(hintRes)) else null
        // Radek zavisly na jinem prepinaci je zasedly a nereaguje, dokud je ten vypnuty.
        fun applyEnabled() {
            val on = dependsOn.isEmpty() || RustBridge.settings.json.optBoolean(dependsOn)
            row.isEnabled = on
            sw.isEnabled = on
            val a = if (on) 1f else 0.4f
            // Radek, ktery jde zapnout az po splneni podminky, je zasedly, ale klepnuti vysvetli proc.
            row.alpha = if (on && blockedMessage != null && blockedMessage() != 0) 0.55f else a
            hint?.alpha = a
        }
        applyEnabled()
        refreshers.add {
            sw.accent = accent
            sw.setChecked(RustBridge.settings.json.optBoolean(key), false)
            applyEnabled()
        }
    }

    /**
     * Posuvnik. `scale` = delitel (100 pro float hodnoty typu 0.5-1.5).
     * Hodnota se zapisuje uz behem tazeni, aby nahled reagoval okamzite.
     */
    internal fun sliderRow(box: LinearLayout, labelRes: Int, key: String, min: Int, max: Int, scale: Int, step: Int = 1, enabledWhen: (() -> Boolean)? = null, unset: Int = min, format: (Int) -> String) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(10f), 0, dp(6f))
        val head = LinearLayout(this)
        head.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val value = label("", 14f, dim)
        head.addView(value)
        col.addView(head, rowParams())
        val seekRow = LinearLayout(this)
        seekRow.gravity = Gravity.CENTER_VERTICAL
        val minus = ChevronView(this, false, dim)
        val plus = ChevronView(this, true, dim)
        seekRow.addView(minus, LinearLayout.LayoutParams(dp(26f), dp(26f)))
        // Linka je od ctverecku odsazena o 4 dp z kazde strany.
        val seek = GapSeekBar(this, dp(27f), dp(4f), accent, 0xFF3A3A42.toInt())
        // Posuvne tlacitko je ctverecek v barve akcentu (misto kulate vychozi podoby).
        val thumb = SquareThumb(dp(27f), accent, seek)
        seek.thumb = thumb
        // Zadne kolecko kolem prstu: je videt jen ctverecek.
        seek.background = null
        col.clipChildren = false
        seekRow.clipChildren = false
        box.clipChildren = false
        seek.max = (max - min) / step
        fun current(): Int {
            val j = RustBridge.settings.json
            // Hodnota pod rozsahem (0 = automaticky) patri na levy doraz, pripadne na misto `unset`.
            if (scale == 1 && unset != min && j.optInt(key, 0) == 0) return unset
            return (if (scale == 1) j.optInt(key, min) else (j.optDouble(key, min.toDouble() / scale) * scale).roundToInt()).coerceAtLeast(min)
        }
        seek.progress = (current() - min) / step
        value.text = format(current())
        var lastWrite = 0L
        fun commit(v: Int) {
            if (v == current()) return
            if (scale == 1) update(key, v) else update(key, v.toDouble() / scale)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                val v = progress * step + min
                value.text = format(v)
                if (fromUser) {
                    // Pri tahu se zapisuje nejvyse jednou za 100 ms, posledni hodnota az po pusteni.
                    val now = SystemClock.uptimeMillis()
                    if (now - lastWrite >= 100L) {
                        lastWrite = now
                        commit(v)
                    }
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar) {
                thumb.setHeld(true)
                onSettingTouched(key, col)
            }
            override fun onStopTrackingTouch(sb: SeekBar) {
                thumb.setHeld(false)
                commit(sb.progress * step + min)
            }
        })
        minus.setOnClickListener { minus.flash(); val v = (current() - step).coerceAtLeast(min); seek.progress = (v - min) / step; commit(v); value.text = format(v); onSettingTouched(key, col) }
        plus.setOnClickListener { plus.flash(); val v = (current() + step).coerceAtMost(max); seek.progress = (v - min) / step; commit(v); value.text = format(v); onSettingTouched(key, col) }
        seekRow.addView(seek, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        seekRow.addView(plus, LinearLayout.LayoutParams(dp(26f), dp(26f)))
        col.addView(seekRow, rowParams())
        box.addView(col, rowParams())
        // Zatmaveny posuvnik: nastaveni, ktere zvolene pismo nemeni, se zasedne a nereaguje.
        fun applyEnabled() {
            val on = enabledWhen?.invoke() ?: true
            col.alpha = if (on) 1f else 0.35f
            seek.isEnabled = on
            minus.isEnabled = on
            plus.isEnabled = on
        }
        applyEnabled()
        refreshers.add {
            val v = current()
            if (seek.progress != (v - min) / step) seek.progress = (v - min) / step
            value.text = format(v)
            applyEnabled()
        }
    }

    internal fun choiceRow(box: LinearLayout, labelRes: Int, key: String, values: List<String>, labels: List<String>) {
        choiceRow(box, labelRes, values, labels, { RustBridge.settings.json.optString(key) }, { update(key, it) }, key)
    }

    /** Volba z pilulek; `current` vraci vybranou hodnotu (nebo cokoli mimo `values` = nic vybrano), `onPick` ji zapise. */
    internal fun choiceRow(
        box: LinearLayout, labelRes: Int, values: List<String>, labels: List<String>,
        current: () -> String, onPick: (String) -> Unit, touchKey: String = "",
    ) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(10f), 0, dp(10f))
        col.addView(label(getString(labelRes)), rowParams())
        val row = LinearLayout(this)
        val pills = ArrayList<TextView>()
        fun paint() {
            val cur = current()
            val a = accent
            val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
            for ((i, p) in pills.withIndex()) {
                val on = values[i] == cur
                p.background = if (on) selectedPill(a, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
                p.setTextColor(if (on) onA else text)
            }
        }
        for (i in values.indices) {
            val p = label(labels[i], 14f)
            p.gravity = Gravity.CENTER
            p.setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
            p.setOnClickListener {
                onPick(values[i])
                if (touchKey.isNotEmpty()) onSettingTouched(touchKey, col)
            }
            pills.add(p)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) lp.leftMargin = dp(6f)
            row.addView(p, lp)
        }
        val lp = rowParams()
        lp.topMargin = dp(8f)
        col.addView(row, lp)
        box.addView(col, rowParams())
        paint()
        refreshers.add { paint() }
    }

    /**
     * Rozbalovaci volba: radek ukazuje vybranou hodnotu a sipku; klepnuti rozvine cely seznam
     * (vybrana polozka v accent barve), vyber seznam zase sbali.
     */
    internal fun dropdownRow(
        box: LinearLayout, labelRes: Int, values: List<String>, labels: List<String>,
        current: () -> String, onPick: (String) -> Unit, touchKey: String = "",
    ) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(4f), 0, dp(6f))
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.minimumHeight = dp(52f)
        head.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val shown = label("", 15f, accent)
        head.addView(shown)
        val arrow = label("\u203A", 24f, dim)
        arrow.setPadding(dp(10f), 0, dp(4f), 0)
        head.addView(arrow)
        col.addView(head, rowParams())
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.visibility = View.GONE
        val items = ArrayList<TextView>()
        fun paint() {
            val cur = current()
            val a = accent
            val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
            for ((i, p) in items.withIndex()) {
                val on = values[i] == cur
                p.background = if (on) selectedPill(a, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
                p.setTextColor(if (on) onA else text)
            }
            shown.text = values.indexOf(cur).let { if (it >= 0) labels[it] else "" }
        }
        fun open(on: Boolean) {
            list.visibility = if (on) View.VISIBLE else View.GONE
            arrow.text = if (on) "\u2304" else "\u203A"
        }
        for (i in values.indices) {
            val p = label(labels[i], 15f)
            p.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
            p.setOnClickListener {
                keepInPlace(head) {
                    onPick(values[i])
                    open(false)
                }
                if (touchKey.isNotEmpty()) onSettingTouched(touchKey, col)
            }
            items.add(p)
            val lp = rowParams()
            lp.topMargin = dp(6f)
            list.addView(p, lp)
        }
        col.addView(list, rowParams())
        head.setOnClickListener {
            if (list.visibility != View.VISIBLE) {
                open(true)
                revealList(head, list)
            } else {
                keepInPlace(head) { open(false) }
            }
            if (touchKey.isNotEmpty()) onSettingTouched(touchKey, col)
        }
        box.addView(col, rowParams())
        paint()
        refreshers.add { paint() }
    }

    /**
     * Po rozbaleni seznamu se obsah posune nahoru tak, aby bylo videt co nejvic polozek;
     * radek `head` (nadpis seznamu) ale zustane na obrazovce.
     */
    private fun revealList(head: View, list: View) {
        var p = head.parent
        while (p != null && p !is ScrollView) p = p.parent
        val sv: ScrollView = p ?: return
        list.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                list.viewTreeObserver.removeOnPreDrawListener(this)
                val a = IntArray(2)
                val b = IntArray(2)
                sv.getLocationInWindow(a)
                head.getLocationInWindow(b)
                val svTop = a[1]
                val svBottom = a[1] + sv.height
                val headTop = b[1]
                list.getLocationInWindow(b)
                val listBottom = b[1] + list.height
                val over = listBottom + dp(12f) - svBottom
                val room = headTop - svTop - dp(8f)
                val d = minOf(over, room)
                if (d > 0) sv.smoothScrollBy(0, d)
                return true
            }
        })
    }

    /**
     * Rozbaleni a sbaleni vyberu meni vysku obsahu; radek `anchor` nesmi pri tom ujet po obrazovce
     * (jinak by se po vyberu polozky obsah posunul o tolik, o kolik se seznam zkratil).
     */
    internal fun keepInPlace(anchor: View, change: () -> Unit) {
        var p = anchor.parent
        while (p != null && p !is ScrollView) p = p.parent
        val sv: ScrollView? = p
        if (sv == null) {
            change()
            return
        }
        val loc = IntArray(2)
        anchor.getLocationInWindow(loc)
        val before = loc[1]
        change()
        anchor.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                anchor.viewTreeObserver.removeOnPreDrawListener(this)
                anchor.getLocationInWindow(loc)
                val d = loc[1] - before
                if (d == 0) return true
                sv.scrollBy(0, d)
                return false
            }
        })
    }

    /** Barva, kterou radek ukazuje: u barev motivu ta skutecna (z Theme), jinak ulozena hodnota ("" = automaticka). */
    private fun shownColor(key: String): String {
        val t = Theme.from(RustBridge.settings)
        return when (key) {
            "custom_background" -> hex(t.background)
            "custom_key" -> RustBridge.settings.customKey
            "custom_text" -> hex(t.text)
            else -> RustBridge.settings.json.optString(key)
        }
    }

    /** Barva, ktera se ukaze v kole u automaticke hodnoty (to, co se pouzije misto ni). */
    private fun autoColor(key: String): Int {
        val t = Theme.from(RustBridge.settings)
        return when (key) {
            "popup_color", "alts_color" -> Theme.autoPopup(t.key)
            "trail_color" -> t.accent
            "custom_key" -> t.key
            "hint_color", "tap_hint_color", "trace_hint_color", "passed_hint_color" -> t.hint
            "tap_text_color" -> t.accent
            "digit_key_color", "key_color2" -> t.key
            "background_color2" -> t.background
            "glow_color" -> t.accent
            "tap_key_color", "neon_color2", "outline_color", "outline_color2", "outline_tap_color", "outline_hover_color",
            "outline_passed_color", "trail_color2", "glow_color2", "tap_text_color2", "outline_tap_color2",
            "trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "trace_text_color", "trace_text_color2", "hover_text_color2", "outline_hover_color2", "passed_text_color2", "outline_passed_color2" -> t.accent
            else -> t.text
        }
    }

    /**
     * Zapis barvy. U barev motivu (pozadi, klavesy, text) se pri jinem motivu nez "custom" zapise jednim
     * volanim motiv "custom" se vsemi tremi aktualnimi (skutecnymi) barvami a upravenou barvou.
     */
    private fun writeColor(key: String, color: String, quiet: Boolean = false) {
        val s = RustBridge.settings
        if (key in THEME_COLOR_KEYS && s.theme != "custom") {
            val t = Theme.from(s)
            val j = s.edit()
            j.put("theme", "custom")
            j.put("custom_background", hex(t.background))
            // Barva klaves se sama nedoplnuje: bez zvolene barvy zustavaji bez vyplne.
            j.put("custom_key", if (s.keyFill) hex(t.key) else "")
            j.put("custom_text", hex(t.text))
            j.put(key, color)
            RustBridge.setSettings(j)
            if (!quiet) onSettingUpdated(key, color)
        } else if (quiet) {
            // Behem tazeni se jen zapise (nahled se prekresli), ukazka se pusti az po zvednuti prstu.
            val j = s.edit()
            j.put(key, color)
            RustBridge.setSettings(j)
        } else {
            update(key, color)
        }
    }

    /** Barva vybrana v dialogu: zapise ji; kdyz uz ji zapsal tah, pusti aspon ukazku. */
    private fun commitColor(key: String, color: String) {
        if (!color.equals(shownColor(key), ignoreCase = true)) writeColor(key, color) else onSettingUpdated(key, color)
    }

    /** Barevny radek: popisek a vpravo kulaty vzorek aktualni barvy; klepnuti otevre vyber barvy nahore. */
    internal fun colorRow(box: LinearLayout, labelRes: Int, key: String, allowAuto: Boolean = false, allowRainbow: Boolean = true, dependsOn: String = "") {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(52f)
        row.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val swatch = View(this)
        row.addView(swatch, LinearLayout.LayoutParams(dp(36f), dp(36f)))
        fun paint() {
            val cur = shownColor(key)
            val d = GradientDrawable()
            d.shape = GradientDrawable.OVAL
            if (cur == Theme.RAINBOW) {
                // Duha: kruh s kruhovym prechodem vsech odstinu.
                d.gradientType = GradientDrawable.SWEEP_GRADIENT
                d.colors = Theme.RAINBOW_COLORS + Theme.RAINBOW_COLORS[0]
                d.setStroke(dp(1.5f), 0x66FFFFFF)
            } else if (cur.isEmpty()) {
                // Automaticka barva: prazdny kruh s carkovanym obrysem.
                d.setColor(0)
                d.setStroke(dp(1.5f), 0x99FFFFFF.toInt(), dp(3f).toFloat(), dp(3f).toFloat())
            } else {
                d.setColor(Theme.parse(cur, 0xFF000000.toInt()))
                d.setStroke(dp(1.5f), 0x66FFFFFF)
            }
            swatch.background = d
        }
        // Jen kolecko s barvou otevre vyber barvy; klepnuti na popisek ukaze jen napovedu.
        row.setOnClickListener { onSettingTouched(key, row) }
        swatch.setOnClickListener {
            onSettingTouched(key, row)
            val cur = shownColor(key)
            val initial = if (cur.isEmpty() || cur == Theme.RAINBOW) autoColor(key) else Theme.parse(cur, 0xFFFFFFFF.toInt())
            showColorPicker(getString(labelRes), initial, allowAuto,
                onRevert = { revertColor(key, cur) },
                onCommit = { c -> commitColor(key, hex(c)) },
                onLive = { c -> if (!hex(c).equals(shownColor(key), ignoreCase = true)) writeColor(key, hex(c), quiet = true) },
                onAuto = { if (shownColor(key).isNotEmpty()) update(key, "") },
                onRainbow = if (allowRainbow) ({ if (shownColor(key) != Theme.RAINBOW) update(key, Theme.RAINBOW) }) else null,
                key = key)
        }
        box.addView(row, rowParams())
        // Radek zavisly na prepinaci je zasedly a nereaguje, dokud je ten vypnuty.
        fun applyEnabled() {
            val on = dependsOn.isEmpty() || RustBridge.settings.json.optBoolean(dependsOn)
            row.isEnabled = on
            swatch.isEnabled = on
            row.alpha = if (on) 1f else 0.4f
        }
        applyEnabled()
        paint()
        refreshers.add {
            paint()
            applyEnabled()
        }
    }

    /** Rada kulatych vzorku barev (klepnutim se otevre vyber barvy); zobrazuje se jen, kdyz `visible` vraci true. */
    internal fun colorDotsRow(box: LinearLayout, items: List<Pair<Int, String>>, visible: () -> Boolean) {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(4f), 0, dp(12f))
        val dots = ArrayList<View>()
        for ((labelRes, key) in items) {
            val dot = View(this)
            val lp = LinearLayout.LayoutParams(dp(40f), dp(40f))
            lp.rightMargin = dp(14f)
            row.addView(dot, lp)
            dots.add(dot)
            dot.setOnClickListener {
                onSettingTouched(key, row)
                val before = shownColor(key)
                showColorPicker(getString(labelRes), Theme.parse(before, 0xFFFFFFFF.toInt()), false,
                    onRevert = { revertColor(key, before) },
                    onCommit = { c -> commitColor(key, hex(c)) },
                    onLive = { c -> if (!hex(c).equals(shownColor(key), ignoreCase = true)) writeColor(key, hex(c), quiet = true) },
                    onAuto = {},
                    onRainbow = { if (shownColor(key) != Theme.RAINBOW) update(key, Theme.RAINBOW) })
            }
        }
        fun paint() {
            row.visibility = if (visible()) View.VISIBLE else View.GONE
            for ((i, d) in dots.withIndex()) {
                d.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    val value = shownColor(items[i].second)
                    if (value == Theme.RAINBOW) {
                        gradientType = GradientDrawable.SWEEP_GRADIENT
                        colors = Theme.RAINBOW_COLORS + Theme.RAINBOW_COLORS[0]
                    } else setColor(Theme.parse(value, 0xFF000000.toInt()))
                    setStroke(dp(1.5f), 0x66FFFFFF)
                }
            }
        }
        box.addView(row, rowParams())
        paint()
        refreshers.add { paint() }
    }

    /**
     * Vyber barvy: dialog nahore na obrazovce bez ztmaveni (nahled klavesnice dole zustava videt): ctverec
     * (sytost a jas) s pruhem odstinu, hex kod a tlacitko OK. Hodnota se zapisuje (`onCommit`) po zvednuti
     * prstu nebo po zadani platneho hex kodu; "Vychozi" (jen s `allowAuto`) zavola `onAuto` a dialog zavre.
     */
    private fun showColorPicker(titleText: String, initial: Int, allowAuto: Boolean, onCommit: (Int) -> Unit, onAuto: () -> Unit, onRainbow: (() -> Unit)? = null, key: String = "", onRevert: (() -> Unit)? = null, onLive: ((Int) -> Unit)? = null) {
        colorDialog?.dismiss()
        // Zavreni bez OK (zpet, klepnuti mimo) vrati barvu pred otevrenim; OK, Vychozi a Duha zmenu potvrdi.
        var confirmed = false
        var changed = false
        if (key.isNotEmpty()) onColorPickerState(key, true)
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16f), dp(14f), dp(16f), dp(12f))
        root.background = rounded(card, dp(16f).toFloat())
        root.addView(label(titleText, 15f, dim), rowParams())

        val plane = ColorPlaneView(this)
        plane.setColor(initial)
        val plp = rowParams()
        plp.topMargin = dp(6f)
        plp.height = dp(220f)
        root.addView(plane, plp)

        // Hex kod barvy: jde z nej kopirovat i do nej vlozit (bez #).
        val hex = EditText(this)
        var hexBusy = false
        fun showHex(c: Int) {
            hexBusy = true
            hex.setText(String.format("%06x", c and 0xFFFFFF))
            hexBusy = false
        }
        hex.setTextColor(text)
        hex.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
        hex.typeface = Typeface.MONOSPACE
        hex.isSingleLine = true
        hex.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        hex.filters = arrayOf(android.text.InputFilter.LengthFilter(7))
        hex.contentDescription = getString(R.string.color_hex)
        hex.background = rounded(0xFF2A2A30.toInt(), dp(10f).toFloat())
        hex.setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
        hex.setSelectAllOnFocus(true)
        showHex(initial)

        fun dialogButton(target: LinearLayout, t: CharSequence, color: Int, outlined: Boolean, action: () -> Unit) {
            val b = label(t, 15f, color)
            b.gravity = Gravity.CENTER
            b.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            b.minHeight = dp(44f)
            b.minWidth = dp(72f)
            b.setPadding(dp(14f), 0, dp(14f), 0)
            b.background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(0)
                if (outlined) setStroke(dp(1.5f), color)
            }
            b.setOnClickListener { action() }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.leftMargin = dp(8f)
            target.addView(b, lp)
        }

        val bottom = LinearLayout(this)
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.addView(hex, LinearLayout.LayoutParams(dp(130f), ViewGroup.LayoutParams.WRAP_CONTENT))
        // Kopirovani kodu jednim klepnutim.
        val copy = CopyIconView(this, text, card)
        copy.contentDescription = getString(R.string.color_copy)
        copy.setOnClickListener {
            val value = hex.text.toString()
            val clipboard = getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.color_hex), value))
            copy.play()
            Toast.makeText(this, getString(R.string.color_copied, value), Toast.LENGTH_SHORT).show()
        }
        val clp = LinearLayout.LayoutParams(dp(44f), dp(44f))
        clp.leftMargin = dp(4f)
        bottom.addView(copy, clp)
        bottom.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        dialogButton(bottom, getString(R.string.color_done), accent, true) {
            confirmed = true
            dialog.dismiss()
        }
        val blp = rowParams()
        blp.topMargin = dp(10f)
        root.addView(bottom, blp)

        if (allowAuto || onRainbow != null) {
            val extra = LinearLayout(this)
            extra.gravity = Gravity.CENTER_VERTICAL or Gravity.END
            if (onRainbow != null) dialogButton(extra, getString(R.string.color_rainbow), Theme.RAINBOW_COLORS[1], false) {
                confirmed = true
                dialog.dismiss()
                onRainbow()
            }
            if (allowAuto) dialogButton(extra, getString(R.string.color_default), dim, false) {
                confirmed = true
                dialog.dismiss()
                onAuto()
            }
            val elp = rowParams()
            elp.topMargin = dp(4f)
            root.addView(extra, elp)
        }

        hex.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) {
                if (hexBusy) return
                val t = e.toString().trim().removePrefix("#")
                if (t.length != 6) return
                val v = t.toIntOrNull(16) ?: return
                val c = 0xFF000000.toInt() or v
                plane.setColor(c)
                changed = true
                onCommit(c)
            }
        })
        // Pri tazeni se barva prubezne zapisuje, nejvyse jednou za LIVE_COLOR_MS.
        var livePending = false
        val live = Runnable {
            livePending = false
            changed = true
            onLive?.invoke(plane.currentColor())
        }
        plane.onPicking = { c ->
            showHex(c)
            if (onLive != null && !livePending) {
                livePending = true
                plane.postDelayed(live, LIVE_COLOR_MS)
            }
        }
        plane.onCommit = { c ->
            plane.removeCallbacks(live)
            livePending = false
            showHex(c)
            changed = true
            onCommit(c)
        }

        dialog.setContentView(root)
        dialog.setOnDismissListener {
            plane.removeCallbacks(live)
            if (!confirmed && changed) onRevert?.invoke()
            if (colorDialog === dialog) colorDialog = null
            if (key.isNotEmpty()) onColorPickerState(key, false)
        }
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(0))
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            val width = minOf(resources.displayMetrics.widthPixels - dp(32f), dp(380f))
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            val lp = w.attributes
            lp.y = dp(36f)
            w.attributes = lp
        }
        colorDialog = dialog
        dialog.show()
    }

    /** Vrati barvu nastaveni `key` na puvodni hodnotu (prazdna = automaticka, duha, nebo hex). */
    private fun revertColor(key: String, original: String) {
        if (original.equals(shownColor(key), ignoreCase = true)) return
        if (original.isEmpty() || original == Theme.RAINBOW) update(key, original) else writeColor(key, original)
    }

    /** Vodorovny pruh hotovych stylu s miniaturami. */
    internal fun presetRow(box: LinearLayout) {
        box.addView(label(getString(R.string.styles), 15f).also { it.setPadding(0, dp(12f), 0, dp(8f)) }, rowParams())
        val scroll = HorizontalScrollView(this)
        scroll.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        val tiles = ArrayList<PresetTile>()
        // Styl je vybrany, kdyz se skutecne barvy (z Theme) shoduji s jeho barvami.
        fun isCurrent(p: Preset): Boolean {
            val t = Theme.from(RustBridge.settings)
            val keys = RustBridge.settings.customKey.equals(p.key, ignoreCase = true)
            return t.background == Theme.parse(p.bg, 0) && keys &&
                t.text == Theme.parse(p.text, 0) && t.accent == Theme.parse(p.accent, 0)
        }
        for ((i, p) in PRESETS.withIndex()) {
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER_HORIZONTAL
            // Styl bez vyplne klaves ma v miniature jen naznacene znaky.
            val colors = Theme.of(Theme.parse(p.bg, 0), Theme.parse(p.key.ifEmpty { "#A8A8AE" }, 0), Theme.parse(p.text, 0), Theme.parse(p.accent, 0))
            val tile = PresetTile(this, colors, p.key.isNotEmpty())
            tile.contentDescription = p.name
            tiles.add(tile)
            col.addView(tile, LinearLayout.LayoutParams(dp(92f), dp(62f)))
            col.addView(label(p.name, 12f, dim).also {
                it.gravity = Gravity.CENTER
                it.setPadding(0, dp(5f), 0, 0)
            })
            col.setOnClickListener {
                // Obrazovka muze po vyberu stylu ukazat nahled.
                if (p.slot >= 0) {
                    RustBridge.loadDefaultStyle(p.slot)
                    onSettingTouched("preset", col)
                    return@setOnClickListener
                }
                val before = RustBridge.settings.json
                // Nejdriv zakladni vzhled (profil 3), aby po predchozim stylu nezustaly zbytky; pak barvy stylu.
                RustBridge.loadDefaultStyle(BASE_SLOT)
                val j = RustBridge.settings.edit()
                j.put("theme", "custom")
                j.put("accent_color", p.accent)
                j.put("custom_background", p.bg)
                j.put("custom_key", p.key)
                j.put("custom_text", p.text)
                // Pripraveny styl ma vzdy neon a barvy efektu podle sveho akcentu.
                j.put("key_glow", true)
                j.put("tap_effect", "neon")
                j.put("glow_style", "neon")
                j.put("neon_color", p.accent)
                j.put("glow_color", p.accent)
                for (k in arrayOf("neon_color2", "glow_color2", "trail_color", "trail_color2")) j.put(k, "")
                RustBridge.setSettings(j)
                Lantern.chose(this, p.name, before, RustBridge.settings.json)
                onSettingTouched("preset", col)
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (i > 0) lp.leftMargin = dp(10f)
            row.addView(col, lp)
        }
        scroll.addView(row)
        val lp = rowParams()
        lp.bottomMargin = dp(8f)
        box.addView(scroll, lp)
        val paint = { for ((i, t) in tiles.withIndex()) t.selectedStyle = isCurrent(PRESETS[i]) }
        paint()
        refreshers.add(paint)
    }
}
