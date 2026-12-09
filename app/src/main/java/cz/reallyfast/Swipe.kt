package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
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
        // Ladeni: jen prepinac, export a smazani zaznamu jsou v Zaloze a obnove.
        switchRow(box, R.string.swipe_log, "swipe_log", R.string.swipe_log_hint, 10000)
        buttonRow(box, getString(R.string.swipe_adapt_reset), danger) {
            confirmDanger(getString(R.string.swipe_adapt_reset_confirm), getString(R.string.swipe_adapt_reset_do)) {
                RustBridge.resetCalibration()
                Toast.makeText(this, R.string.swipe_adapt_reset_done, Toast.LENGTH_SHORT).show()
            }
        }

        // Gesta
        box = section(container, getString(R.string.sec_gestures))
        switchRow(box, R.string.gesture_delete_word, "gesture_delete_word")
        switchRow(box, R.string.gesture_space_cursor, "gesture_space_cursor")
        switchRow(box, R.string.gesture_swipe_up_caps, "gesture_swipe_up_caps")
        switchRow(box, R.string.gesture_swipe_down_hide, "gesture_swipe_down_hide")
        switchRow(box, R.string.gesture_pinch_resize, "gesture_pinch_resize")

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
        addHelpButton(getString(R.string.swipe_help_title)) { showHelp() }
    }

    /** Ukazky tahu (se zastavenim na pismenu) a natahovaciho mazani, po strankach jako u maker. */
    private fun showHelp() {
        val texts = SwipeTutorialTexts(
            getString(R.string.swipe_help_intro), getString(R.string.swipe_help_word1), getString(R.string.swipe_help_word2),
            getString(R.string.swipe_help_word_label), getString(R.string.swipe_help_swiping), getString(R.string.swipe_help_held),
            getString(R.string.swipe_help_written), getString(R.string.swipe_help_erase_intro), getString(R.string.swipe_help_erasing),
            getString(R.string.swipe_help_restoring), getString(R.string.swipe_help_erase_done), getString(R.string.swipe_help_sample),
            getString(R.string.swipe_help_space_intro), getString(R.string.swipe_help_space_hold), getString(R.string.swipe_help_space_select),
            getString(R.string.swipe_help_space_paragraph), getString(R.string.swipe_help_space_back), getString(R.string.swipe_help_space_done),
            getString(R.string.swipe_help_space_sample),
        )
        val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
        val view = SwipeTutorialView(this, texts, colors, RustBridge.settings.json.optString("layout") == "qwerty")
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.setPadding(dp(8f), dp(8f), dp(8f), 0)
        // Nahore prepinac tri samostatnych ukazek: I. psani tahem, II. mazani tahem, III. mezernik a text.
        val tabRow = LinearLayout(this)
        val starts = intArrayOf(0, SwipeTutorialView.SECOND_PART, SwipeTutorialView.THIRD_PART, SwipeTutorialView.PAGES)
        val tabs = listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space).mapIndexed { i, res ->
            val tab = label(getString(res), 12f)
            tab.gravity = Gravity.CENTER
            tab.setPadding(dp(6f), dp(8f), dp(6f), dp(8f))
            tab.minHeight = dp(48f)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            if (i > 0) lp.leftMargin = dp(6f)
            tabRow.addView(tab, lp)
            tab
        }
        val tlp = rowParams()
        tlp.bottomMargin = dp(8f)
        holder.addView(tabRow, tlp)
        holder.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.swipe_help_title)
            .setView(holder)
            .setPositiveButton(R.string.macro_help_next, null)
            .setNeutralButton(R.string.macro_help_replay, null)
            .setNegativeButton(R.string.macro_help_close, null)
            .show()
        val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        val blink = TutorialBlink(next, accent)
        view.onFinished = { blink.start() }
        dialog.setOnDismissListener { blink.stop() }
        fun show(page: Int) {
            blink.stop()
            view.page = page
            val part = if (page >= starts[2]) 2 else if (page >= starts[1]) 1 else 0
            val first = starts[part]
            val last = starts[part + 1] - 1
            dialog.setTitle(getString(if (part == 0) R.string.swipe_name_1 else if (part == 1) R.string.swipe_name_2 else R.string.swipe_name_3))
            next.setText(if (page < last) R.string.macro_help_next else R.string.macro_help_finish)
            for ((i, tab) in tabs.withIndex()) {
                val on = i == part
                tab.background = if (on) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
                tab.setTextColor(if (on) onAccent else text)
                tab.isSelected = on
            }
        }
        for ((i, tab) in tabs.withIndex()) tab.setOnClickListener { show(starts[i]) }
        show(0)
        next.setOnClickListener {
            val end = view.page + 1 in starts
            if (end) dialog.dismiss() else show(view.page + 1)
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            blink.stop()
            view.restart()
        }
    }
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
