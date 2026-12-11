package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.abs

/** Kategorie Swipe: psani tahem, gesta a natahovaci mazani (kde je plna rychlost). */
class SwipeActivity : SettingsScreen() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        scroll.fitsSystemWindows = true
        val container = contentColumn()
        // Dole misto pro kulate "?", aby neprekryvalo posledni tlacitko.
        container.setPadding(dp(16f), dp(20f), dp(16f), dp(90f))
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)
        title(container, getString(R.string.swipe_open))

        // Psani tahem
        var box = section(container, getString(R.string.sec_swipe))
        switchRow(box, R.string.swipe_enabled, "swipe_enabled")
        sliderRow(box, R.string.swipe_sensitivity, "swipe_sensitivity", 50, 150, 100) { String.format(Locale.getDefault(), "%.2f", it / 100f) }
        switchRow(box, R.string.swipe_adapt, "swipe_adapt")
        // Ladeni: zaznam tahu; export, import a smazani jsou hned pod zapomenutim prizpusobeni.
        switchRow(box, R.string.swipe_log, "swipe_log", R.string.swipe_log_hint, 10000)
        buttonRow(box, getString(R.string.swipe_adapt_reset), danger) {
            confirmDanger(getString(R.string.swipe_adapt_reset_confirm), getString(R.string.swipe_adapt_reset_do)) {
                RustBridge.resetCalibration()
                Toast.makeText(this, R.string.swipe_adapt_reset_done, Toast.LENGTH_SHORT).show()
            }
        }
        swipeLogButton = buttonRow(box, getString(R.string.swipe_log_export, RustBridge.swipeLogCount()), accent) {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, getString(R.string.file_swipe_log))
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_LOG_EXPORT)
        }
        buttonRow(box, getString(R.string.swipe_log_import), accent) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_LOG_IMPORT)
        }
        buttonRow(box, getString(R.string.swipe_log_clear), danger) {
            confirmDanger(getString(R.string.swipe_log_clear_confirm), getString(R.string.delete)) {
                RustBridge.clearSwipeLog()
                paintLogCount()
                Toast.makeText(this, R.string.swipe_log_cleared, Toast.LENGTH_SHORT).show()
            }
        }

        // Gesta
        box = section(container, getString(R.string.sec_gestures))
        switchRow(box, R.string.gesture_delete_word, "gesture_delete_word")
        switchRow(box, R.string.gesture_space_cursor, "gesture_space_cursor")
        switchRow(box, R.string.gesture_swipe_up_caps, "gesture_swipe_up_caps")
        switchRow(box, R.string.gesture_swipe_down_hide, "gesture_swipe_down_hide")
        switchRow(box, R.string.gesture_pinch_resize, "gesture_pinch_resize")

        box = section(container, getString(R.string.sec_fan))
        hintText(box, getString(R.string.fan_hint))
        fanRow(box, R.string.fan_left, "fan_left")
        fanRow(box, R.string.fan_right, "fan_right")

        box = section(container, getString(R.string.erase_axis_title))
        hintText(box, getString(R.string.erase_axis_hint))
        val axis = EraseAxisView(this, accentText = text, dim = dim, key = field)
        val lp = rowParams()
        lp.topMargin = dp(12f)
        box.addView(axis, lp)
        val values = label("", 14f, dim)
        values.setPadding(0, dp(10f), 0, dp(4f))
        box.addView(values, rowParams())
        fun show() {
            values.text = getString(R.string.erase_axis_values, String.format(Locale.getDefault(), "%.1f", axis.full))
        }
        fun load() {
            axis.set(RustBridge.settings.eraseFullAt)
            show()
        }
        fun save(full: Float) {
            val j = RustBridge.settings.edit()
            j.put("erase_full_at", full.toDouble())
            RustBridge.setSettings(j)
        }
        axis.onChange = { show() }
        axis.onDone = { save(axis.full); load() }
        buttonRow(box, getString(R.string.erase_axis_reset), accent) {
            save(4.5f)
            load()
        }
        load()
        addHelpButton(getString(R.string.swipe_help_title)) { showSwipeHelp() }
    }

    private var swipeLogButton: TextView? = null

    private fun paintLogCount() {
        swipeLogButton?.text = getString(R.string.swipe_log_export, RustBridge.swipeLogCount())
    }

    override fun onResume() {
        super.onResume()
        paintLogCount()
    }

    @Suppress("DEPRECATION") // bez AndroidX neni jina cesta k vysledku aktivity
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        try {
            if (requestCode == REQ_LOG_EXPORT) {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(RustBridge.exportSwipeLog().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, R.string.swipe_log_exported, Toast.LENGTH_SHORT).show()
            } else if (requestCode == REQ_LOG_IMPORT) {
                val json = readLimitedJson(uri)
                val n = if (json == null) -1L else RustBridge.importSwipeLog(json).toLong()
                paintLogCount()
                if (n >= 0) Toast.makeText(this, getString(R.string.swipe_log_imported, n), Toast.LENGTH_SHORT).show()
                else Toast.makeText(this, R.string.swipe_log_import_failed, Toast.LENGTH_SHORT).show()
            }
        } catch (_: Throwable) {
            Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val REQ_LOG_EXPORT = 12
        const val REQ_LOG_IMPORT = 13
    }
}

/** Radek se znaky vejiru: popisek a pole (nejvyse 8 znaku, mezery se zahodi, prazdne = vejir z teto strany vypnuty). */
private fun SwipeActivity.fanRow(box: LinearLayout, labelRes: Int, key: String) {
    val row = LinearLayout(this)
    row.gravity = Gravity.CENTER_VERTICAL
    row.minimumHeight = dp(52f)
    row.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val edit = android.widget.EditText(this)
    edit.setTextColor(text)
    edit.setHintTextColor(dim)
    edit.setSingleLine()
    edit.filters = arrayOf(android.text.InputFilter.LengthFilter(8))
    edit.background = rounded(field, dp(10f).toFloat())
    edit.setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
    edit.setText(RustBridge.settings.json.optString(key))
    var saved = edit.text.toString()
    edit.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: android.text.Editable?) {
            val v = s?.toString()?.filter { !it.isWhitespace() } ?: ""
            if (v == saved) return
            saved = v
            val j = RustBridge.settings.edit()
            j.put(key, v)
            RustBridge.setSettings(j)
        }
    })
    row.addView(edit, LinearLayout.LayoutParams(dp(150f), ViewGroup.LayoutParams.WRAP_CONTENT))
    box.addView(row, rowParams())
}

/**
 * Posuvnik natahovaciho mazani nad napodobenou spodni radou klaves (klavesa smazani je vpravo, osa vede dovnitr
 * klavesnice, jednotkou je sirka klavesy): rychlost roste od nuly u klavesy smazani do 100 % u uchopitelneho bodu.
 * Kresleni nealokuje.
 */
@SuppressLint("ViewConstructor")
internal class EraseAxisView(context: Context, private val accentText: Int, private val dim: Int, private val key: Int) : View(context) {
    var full = 4.5f
        private set
    var onChange: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var held = false
    private val letters = arrayOf("M", "N", "B", "V", "C", "X", "Y", "")
    private val startLabel = "\u232B"
    private val zeroLabel = "0 %"
    private val fullLabel = "100 %"
    /** Barvy useku od 0 do 100 % (oranzova do cervene), pripravene predem. */
    private val steps = IntArray(STEPS) { Theme.blend(ORANGE, RED, it / (STEPS - 1f)) }

    fun set(value: Float) {
        full = value
        invalidate()
    }

    private fun deleteWidth() = width / (UNITS + 1.5f) * 1.5f
    private fun unit() = (width - deleteWidth() - 2f * PAD * d) / UNITS
    /** Vnitrni hrana klavesy smazani: nula osy. */
    private fun zero() = width - PAD * d - deleteWidth()
    private fun xOf(units: Float) = zero() - units * unit()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (150f * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val u = unit()
        val top = 6f * d
        val keyH = 42f * d
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 14f * d
        for (i in 0 until UNITS.toInt()) {
            val right = zero() - i * u
            paint.color = key
            rect.set(right - u + 2f * d, top, right - 2f * d, top + keyH)
            canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
            paint.color = dim
            canvas.drawText(letters[i], right - u / 2f, top + keyH / 2f + 5f * d, paint)
        }
        paint.color = key
        rect.set(zero() + 2f * d, top, width - PAD * d, top + keyH)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.color = accentText
        canvas.drawText(startLabel, rect.centerX(), top + keyH / 2f + 5f * d, paint)

        // Klin rychlosti: u nuly tenky, u 100 % nejsirsi.
        val y = top + keyH + 40f * d
        val part = full * u / STEPS
        for (i in 0 until STEPS) {
            val thickness = (3f + 12f * i / (STEPS - 1f)) * d
            paint.color = steps[i]
            rect.set(zero() - (i + 1) * part, y - thickness / 2f, zero() - i * part + 1f, y + thickness / 2f)
            canvas.drawRect(rect, paint)
        }
        val x = xOf(full)
        val r = (if (held) 16f else 13f) * d
        paint.color = accentText
        canvas.drawCircle(x, y, r, paint)
        paint.color = RED
        canvas.drawCircle(x, y, r * 0.5f, paint)
        paint.textSize = 13f * d
        paint.color = dim
        canvas.drawText(zeroLabel, zero(), y + 30f * d, paint)
        paint.color = accentText
        canvas.drawText(fullLabel, x, y + 30f * d, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (abs(event.x - xOf(full)) > 40f * d) return false
                held = true
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (held) {
                full = ((zero() - event.x) / unit()).coerceIn(1f, UNITS)
                onChange?.invoke()
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (held) {
                held = false
                onDone?.invoke()
                invalidate()
            }
        }
        return true
    }

    private companion object {
        const val UNITS = 8f
        const val PAD = 4f
        const val STEPS = 24
        const val ORANGE = 0xFFFF9F1C.toInt()
        const val RED = 0xFFFF2D2D.toInt()
    }
}
