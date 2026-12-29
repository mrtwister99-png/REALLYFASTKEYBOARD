package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs

/** Rozcestnik Psani a gesta: klepani, swipe, gesta a jazyk s rozlozenim. */
class SwipeActivity : HubScreen() {
    override val hub = TYPING_HUB
    override val dockTab = TAB_LANGUAGE

    /** Klavesnice pod zalozkou Jazyk. */
    private var board: KeyboardView? = null

    override fun helpFor(tab: Int): (() -> Unit)? = when (tab) {
        0 -> ({ showTypingHelp() })
        1 -> ({ showSwipeHelp() })
        2 -> ({ showGestureHelp() })
        else -> null
    }

    override fun buildTab(tab: Int, box: LinearLayout) {
        when (tab) {
            0 -> buildTapTab(box)
            1 -> buildSwipeTab(box)
            2 -> buildGestureTab(box)
            else -> buildLanguageTab(box)
        }
    }

    /** Zmensena obdoba skutecne klavesnice, jen k divani. Nalezato by na nastaveni nezbylo misto, tam zustava zkusebni pole. */
    override fun makeDock(): View? {
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return null
        val kv = KeyboardView(this)
        kv.preview = true
        kv.swipeAllowed = false
        kv.voiceAllowed = false
        board = kv
        val glass = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true
            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(e: MotionEvent): Boolean = true
        }
        glass.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        glass.addView(kv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        paintBoard()
        return glass
    }

    private fun paintBoard() {
        val kv = board ?: return
        val s = RustBridge.settings
        kv.theme = Theme.from(s)
        kv.desiredHeight = minOf(keyboardKeysHeight(resources, s, dp(s.barHeightDp.toFloat())), (resources.displayMetrics.heightPixels * 0.4f).toInt())
        kv.reloadLayout()
    }

    override fun onSettingsChanged() = paintBoard()

    /** V klavesnici zablika to, ceho se volba tyka. */
    override fun onSettingTouched(key: String, anchor: View) {
        if (tab == TAB_LANGUAGE) board?.spotLayoutKey(key)
    }

    private fun buildTapTab(container: LinearLayout) {
        var box = section(container, getString(R.string.sec_fixes))
        switchRow(box, R.string.autocorrect, "autocorrect")
        switchRow(box, R.string.auto_replace, "auto_replace", hintRes = R.string.auto_replace_hint)
        switchRow(box, R.string.auto_diacritics, "auto_diacritics", hintRes = R.string.auto_diacritics_hint)
        switchRow(box, R.string.predictions, "predictions")
        switchRow(box, R.string.show_suggestions, "show_suggestions")
        box = section(container, getString(R.string.sec_typing_auto))
        switchRow(box, R.string.auto_capitalize, "auto_capitalize")
        switchRow(box, R.string.double_space_to_period, "double_space_to_period")
        switchRow(box, R.string.learn_from_typing, "learn_from_typing")
        advanced(container) { adv ->
            switchRow(adv, R.string.tap_adapt, "tap_adapt", hintRes = R.string.tap_adapt_hint)
            sliderRow(adv, R.string.long_press_delay, "long_press_delay_ms", 150, 500, 1) { getString(R.string.unit_ms, it) }
            buttonRow(adv, getString(R.string.tap_adapt_reset), danger) {
                confirmDanger(getString(R.string.tap_adapt_reset_confirm), getString(R.string.swipe_adapt_reset_do)) {
                    RustBridge.resetTapAdapt()
                    notice(R.string.tap_adapt_reset_done)
                }
            }
        }
    }

    private fun buildSwipeTab(container: LinearLayout) {
        var box = section(container, getString(R.string.sec_swipe))
        switchRow(box, R.string.swipe_enabled, "swipe_enabled")
        sliderRow(box, R.string.swipe_sensitivity, "swipe_sensitivity", 50, 150, 100) { String.format(Locale.getDefault(), "%.2f", it / 100f) }
        // Pocet slov napsanych tahem.
        box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(16f) }
        val count = label(SwipeStats.count(this).toString(), 34f)
        count.gravity = Gravity.CENTER
        count.typeface = android.graphics.Typeface.DEFAULT_BOLD
        count.setPadding(0, dp(10f), 0, 0)
        box.addView(count, rowParams())
        val caption = label(getString(R.string.swipe_count_label), 13f, dim)
        caption.gravity = Gravity.CENTER
        caption.setPadding(0, 0, 0, dp(12f))
        box.addView(caption, rowParams())
        advanced(container) { adv ->
            switchRow(adv, R.string.swipe_adapt, "swipe_adapt")
            // Ladeni: zaznam tahu; export, import a smazani jsou hned pod zapomenutim prizpusobeni.
            switchRow(adv, R.string.swipe_log, "swipe_log", R.string.swipe_log_hint, 10000)
            buttonRow(adv, getString(R.string.swipe_adapt_reset), danger) {
                confirmDanger(getString(R.string.swipe_adapt_reset_confirm), getString(R.string.swipe_adapt_reset_do)) {
                    RustBridge.resetCalibration()
                    notice(R.string.swipe_adapt_reset_done)
                }
            }
            logButtons(adv)
        }
    }

    private fun logButtons(box: LinearLayout) {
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
                notice(R.string.swipe_log_cleared)
            }
        }
    }

    private fun buildGestureTab(container: LinearLayout) {
        var box = section(container, getString(R.string.sec_gestures))
        switchRow(box, R.string.gesture_delete_word, "gesture_delete_word")
        switchRow(box, R.string.gesture_space_cursor, "gesture_space_cursor")
        switchRow(box, R.string.gesture_swipe_up_caps, "gesture_swipe_up_caps")
        switchRow(box, R.string.gesture_swipe_down_hide, "gesture_swipe_down_hide")
        switchRow(box, R.string.gesture_pinch_resize, "gesture_pinch_resize")
        switchRow(box, R.string.gesture_one_hand, "gesture_one_hand")
        choiceRow(
            box, R.string.one_hand, "one_hand", listOf("off", "left", "right"),
            listOf(getString(R.string.one_hand_off), getString(R.string.key_place_left), getString(R.string.one_hand_right)),
        )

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

        box = section(container, getString(R.string.sec_fan))
        hintText(box, getString(R.string.fan_hint))
        fanRow(box, R.string.fan_left, "fan_left")
        fanRow(box, R.string.fan_right, "fan_right")
    }

    private fun buildLanguageTab(container: LinearLayout) {
        var box = section(container, getString(R.string.language))
        choiceRow(box, R.string.language, "language", listOf("cs", "en", "cs+en"), listOf(getString(R.string.lang_cs), getString(R.string.lang_en), getString(R.string.lang_both)))
        uiLanguageRow(box)
        box = section(container, getString(R.string.layout))
        choiceRow(box, R.string.layout, "layout", listOf("qwertz", "qwerty"), listOf("QWERTZ", "QWERTY"))
        switchRow(box, R.string.show_number_row, "show_number_row")
        switchRow(box, R.string.number_divider, "number_divider", hintRes = R.string.number_divider_hint, dependsOn = "show_number_row")
        choiceRow(box, R.string.macro_key_label, "macro_key", listOf("left", "right"), listOf(getString(R.string.key_place_left), getString(R.string.key_place_right)))
        hintText(box, getString(R.string.bottom_row_hint))
        buttonRow(box, getString(R.string.keys_open), accent) {
            startActivity(Intent(this, AppearanceActivity::class.java).putExtra(EXTRA_TAB, AppearanceActivity.CAT_KEYS))
        }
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
                notice(R.string.swipe_log_exported)
            } else if (requestCode == REQ_LOG_IMPORT) {
                val json = readLimitedJson(uri)
                val n = if (json == null) -1L else RustBridge.importSwipeLog(json).toLong()
                paintLogCount()
                if (n >= 0) notice(getString(R.string.swipe_log_imported, n))
                else notice(R.string.swipe_log_import_failed)
            }
        } catch (_: Throwable) {
            notice(R.string.backup_export_failed)
        }
    }

    private companion object {
        const val REQ_LOG_EXPORT = 12
        const val REQ_LOG_IMPORT = 13
        const val TAB_LANGUAGE = 3
    }
}

/** Musi sedet s MAX_FAN_LEN v settings.rs. */
private const val FAN_CELLS = 5

/** Znaky vejiru: popisek a pod nim policko pro kazdy znak (prazdna se preskoci, vsechna prazdna = vejir z teto strany vypnuty). */
private fun SwipeActivity.fanRow(box: LinearLayout, labelRes: Int, key: String) {
    box.addView(label(getString(labelRes)).also { it.setPadding(0, dp(12f), 0, dp(8f)) }, rowParams())
    val row = LinearLayout(this)
    row.setPadding(0, 0, 0, dp(8f))
    val chars = mergeHold(RustBridge.settings.json.optString(key), emptyList())
    val values = Array(FAN_CELLS) { chars.getOrNull(it)?.text ?: "" }
    for (i in values.indices) {
        val cell = charCell(values[i], i + 1) {
            values[i] = it
            val j = RustBridge.settings.edit()
            j.put(key, values.joinToString(""))
            RustBridge.setSettings(j)
        }
        val lp = LinearLayout.LayoutParams(0, dp(48f), 1f)
        if (i > 0) lp.leftMargin = dp(8f)
        row.addView(cell, lp)
    }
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
