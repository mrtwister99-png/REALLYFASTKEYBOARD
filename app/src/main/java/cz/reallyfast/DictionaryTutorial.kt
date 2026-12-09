package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.min

/** Texty ukazek slovniku (preklad ze strings.xml). */
internal class DictionaryTutorialTexts(
    val intro1: String, val intro2: String, val word: String, val prefix: String, val typed: String,
    val empty: String, val tapPlus: String, val typeWord: String, val pressEnter: String, val done: String,
    val writing: String, val tapPlusWritten: String, val doneWritten: String,
    val barHint: String, val added1: String, val added2: String,
)

/** Textove pole ukazky: napsany text a blikajici kurzor. */
@SuppressLint("ViewConstructor")
private class FieldView(context: Context, private val colors: MacroTutorialColors) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    var text = ""
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = colors.field
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        paint.textSize = 15f * d
        paint.color = colors.text
        val x = 12f * d
        val y = 28f * d
        canvas.drawText(text, 0, text.length, x, y, paint)
        if ((SystemClock.uptimeMillis() / 450L) % 2L == 0L) {
            val cx = x + paint.measureText(text, 0, text.length) + 1f * d
            canvas.drawRect(cx, y - 15f * d, cx + 1.5f * d, y + 4f * d, paint)
        }
        postInvalidateDelayed(225L)
    }
}

/** Bod, kterym ukazka "klepe": jede po obrazovce a pri klepnuti zapulzuje. */
@SuppressLint("ViewConstructor")
private class DotView(context: Context, private val accent: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var px = 0f
    var py = 0f
    var shown = false
    /** Pulz klepnuti 0..1 (0 = zadny). */
    var tap = 0f

    override fun onDraw(canvas: Canvas) {
        if (!shown) return
        paint.style = Paint.Style.FILL
        if (tap > 0f) {
            paint.color = (accent and 0x00FFFFFF) or ((140f * (1f - tap)).toInt().coerceIn(0, 255) shl 24)
            canvas.drawCircle(px, py, (11f + 20f * tap) * d, paint)
        }
        paint.color = 0xCCFFFFFF.toInt()
        canvas.drawCircle(px, py, 10f * d, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * d
        paint.color = accent
        canvas.drawCircle(px, py, 10f * d, paint)
    }
}

/**
 * Dve ukazky pridani slova do slovniku se skutecnou klavesnici a listou: I. nove slovo (+ v prazdnem poli, napsat,
 * Enter), II. prave napsane slovo (dopsat a klepnout na +). Stranky: 0 uvod I, 1 prubeh I, 2 uvod II, 3 prubeh II.
 * Prubeh se stale opakuje, uvod po dopsani zustane stat.
 */
@SuppressLint("ViewConstructor")
internal class DictionaryTutorialView(
    context: Context,
    private val tx: DictionaryTutorialTexts,
    private val colors: MacroTutorialColors,
) : FrameLayout(context) {

    private class Event(val at: Long, val run: () -> Unit)

    private val d = resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private val settings = RustBridge.settings
    private val theme = Theme.from(settings)
    private val barPx = (settings.barHeightDp * d).toInt()

    private val intro = TextView(context).apply {
        setTextColor(colors.text)
        textSize = 17f
        setLineSpacing(0f, 1.15f)
        setPadding((14f * d).toInt(), (14f * d).toInt(), (14f * d).toInt(), 0)
    }
    private val group = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val field = FieldView(context, colors)
    private val caption = TextView(context).apply {
        setTextColor(colors.dim)
        textSize = 14f
        setPadding((4f * d).toInt(), (6f * d).toInt(), (4f * d).toInt(), (6f * d).toInt())
        gravity = Gravity.CENTER_VERTICAL
    }
    private var bar = newBar()
    private val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        this.theme = this@DictionaryTutorialView.theme
        desiredHeight = minOf(
            keyboardKeysHeight(resources, settings, barPx),
            (resources.displayMetrics.heightPixels * 0.34f).toInt(),
        )
    }
    private val dot = DotView(context, colors.accent)

    private var events: List<Event> = emptyList()
    private var next = 0
    private var startAt = 0L
    private var endAt = 0L
    private var announced = false
    private var running = false
    private var typedText: String = ""

    // Pohyb bodu: z (fromX, fromY) do (toX, toY) mezi casy t0 a t1.
    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f
    private var moveT0 = 0L
    private var moveT1 = 0L
    private var tapAt = -1L

    /** Stranka prave dohrala (dialog rozblika tlacitko dal). */
    var onFinished: (() -> Unit)? = null

    var page = 0
        set(value) {
            field = value.coerceIn(0, PAGES - 1)
            restart()
        }

    init {
        group.addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (46f * d).toInt()))
        group.addView(caption, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (46f * d).toInt()))
        group.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barPx))
        group.addView(keyboard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(intro, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(group, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(dot, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(this@DictionaryTutorialView.colors.bg)
            cornerRadius = 14f * d
        }
    }

    private fun newBar() = SuggestionBar(context, theme, object : SuggestionBar.Callbacks {
        override fun onSuggestionPicked(index: Int, word: String) {}
        override fun onMoreSuggestions(slot: Int): List<String> = emptyList()
        override fun onSuggestionVariants(slot: Int): List<String> = emptyList()
        override fun onVariantPicked(slot: Int, word: String) {}
        override fun onClipboardClicked() {}
        override fun onClipPaste(text: String) {}
        override fun onClipAction(text: String) {}
        override fun onCalcPicked() {}
        override fun onCalcCopy() {}
        override fun onVoiceClicked() {}
        override fun onVoiceLearn() {}
        override fun onAddWordClicked() {}
        override fun onSearchResultPicked(emoji: String) {}
        override fun onSearchClosed() {}
    })

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            frame(SystemClock.uptimeMillis() - startAt)
            main.postDelayed(this, 16L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restart()
    }

    override fun onDetachedFromWindow() {
        running = false
        main.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        // Obe stranky maji stejnou vysku (podle skutecne klavesnice), aby se okno nehybalo.
        val h = (46f * d * 2f).toInt() + barPx + keyboard.desiredHeight
        setMeasuredDimension(measuredWidth, h)
    }

    fun restart() {
        main.removeCallbacksAndMessages(null)
        running = false
        announced = false
        next = 0
        tapAt = -1L
        dot.shown = false
        dot.tap = 0f
        val animated = page == 1 || page == 3
        intro.visibility = if (animated) GONE else VISIBLE
        group.visibility = if (animated) VISIBLE else GONE
        dot.visibility = if (animated) VISIBLE else GONE
        if (!animated) {
            intro.text = ""
            events = emptyList()
            endAt = (if (page == 0) tx.intro1 else tx.intro2).length * CHAR_MS + 400L
        } else {
            resetBar()
            post { buildEvents() }
        }
        startAt = SystemClock.uptimeMillis()
        running = true
        main.post(tick)
    }

    /** Cista lista: stary stav (hlaska, pole hledani) se zahodi novou listou. */
    private fun resetBar() {
        group.removeView(bar)
        bar = newBar()
        group.addView(bar, 2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barPx))
        bar.setSuggestions(listOf("", "", ""))
        typedText = ""
        field.text = if (page == 3) tx.prefix + " " else ""
        caption.text = ""
    }

    private fun frame(t: Long) {
        if (page == 0 || page == 2) {
            val full = if (page == 0) tx.intro1 else tx.intro2
            val n = min(full.length.toLong(), t / CHAR_MS).toInt()
            if (intro.text.length != n) intro.text = full.substring(0, n)
            if (t >= endAt && !announced) {
                announced = true
                onFinished?.invoke()
            }
            return
        }
        while (next < events.size && events[next].at <= t) events[next++].run()
        // Pohyb a pulz bodu.
        if (dot.shown) {
            val q = if (t >= moveT1) 1f else if (t <= moveT0) 0f else (t - moveT0).toFloat() / (moveT1 - moveT0)
            val e = q * q * (3f - 2f * q)
            dot.px = fromX + (toX - fromX) * e
            dot.py = fromY + (toY - fromY) * e
            dot.tap = if (tapAt >= 0L && t - tapAt < TAP_MS) (t - tapAt).toFloat() / TAP_MS else 0f
            dot.invalidate()
        }
        if (t >= endAt && !announced) {
            announced = true
            onFinished?.invoke()
        }
        if (t >= endAt + LOOP_PAUSE_MS) restart()
    }

    // ------------------------------------------------------------------ pomocne polohy a akce

    private fun centerOf(k: KeyboardView.Key): Pair<Float, Float> =
        (keyboard.left + k.vx + k.vw / 2f) to (group.top + keyboard.top + k.y + k.h / 2f)

    private fun keyPos(c: Char): Pair<Float, Float>? = keyboard.demoKeyFor(c)?.let { centerOf(it) }

    private fun enterPos(): Pair<Float, Float>? = keyboard.keys.firstOrNull { it.kind == KeyboardView.KIND_ENTER }?.let { centerOf(it) }

    private fun plusPos(): Pair<Float, Float> = (bar.left + 22f * d) to (group.top + bar.top + barPx / 2f)

    private fun centerPos(): Pair<Float, Float> = (width / 2f) to (group.top + keyboard.top + keyboard.desiredHeight / 2f)

    private fun moveDot(to: Pair<Float, Float>, from: Long, ms: Long, jump: Boolean = false) {
        dot.shown = true
        if (jump) {
            dot.px = to.first
            dot.py = to.second
        }
        fromX = dot.px
        fromY = dot.py
        toX = to.first
        toY = to.second
        moveT0 = from
        moveT1 = from + ms
    }

    private fun tapDot(at: Long) {
        tapAt = at
    }

    private fun pressKey(k: KeyboardView.Key?) {
        keyboard.press(k, true)
        main.postDelayed({ keyboard.press(k, false) }, KEY_MS)
    }

    private fun buildEvents() {
        val list = ArrayList<Event>()
        fun at(t: Long, run: () -> Unit) = list.add(Event(t, run))
        if (page == 1) buildNewWord(::at) else buildWritten(::at)
        events = list.sortedBy { it.at }
        next = 0
        startAt = SystemClock.uptimeMillis()
    }

    /** I.: prazdne pole; bod ze stredu pojede na plus, slovo se pise do listy, Enter. */
    private fun buildNewWord(at: (Long, () -> Unit) -> Any) {
        val word = tx.word
        at(0L) {
            caption.text = tx.empty
            moveDot(centerPos(), 0L, 1L, jump = true)
        }
        at(1300L) {
            caption.text = tx.tapPlus
            moveDot(plusPos(), 1300L, 900L)
        }
        val plusAt = 2400L
        at(plusAt) {
            tapDot(plusAt)
            bar.spinPlus()
            bar.showSearch("", emptyList(), tx.barHint)
        }
        val typeFrom = 3300L
        at(typeFrom - 100L) { caption.text = tx.typeWord }
        for (i in word.indices) {
            val t = typeFrom + i * LETTER_MS
            at(t) {
                keyPos(word[i])?.let { moveDot(it, t, LETTER_MS * 6 / 10) }
            }
            at(t + LETTER_MS * 6 / 10) {
                pressKey(keyboard.demoKeyFor(word[i]))
                bar.showSearch(word.substring(0, i + 1), emptyList(), tx.barHint)
            }
        }
        val enterAt = typeFrom + word.length * LETTER_MS + 500L
        at(enterAt - 700L) {
            caption.text = tx.pressEnter
            enterPos()?.let { moveDot(it, enterAt - 700L, 600L) }
        }
        at(enterAt) {
            tapDot(enterAt)
            pressKey(keyboard.keys.firstOrNull { it.kind == KeyboardView.KIND_ENTER })
            bar.markConfirmed()
            bar.hideSearch()
        }
        at(enterAt + 1700L) {
            caption.text = tx.done
            bar.setStatus(tx.added1)
        }
        endAt = enterAt + 4200L
    }

    /** II.: v poli je rozepsana veta, dopise se posledni slovo a bod pojede z posledniho pismene na plus. */
    private fun buildWritten(at: (Long, () -> Unit) -> Any) {
        val word = tx.typed
        at(0L) { caption.text = tx.writing }
        val typeFrom = 900L
        for (i in word.indices) {
            val t = typeFrom + i * LETTER_MS
            at(t) {
                keyPos(word[i])?.let { moveDot(it, t, if (i == 0) 1L else LETTER_MS * 6 / 10, jump = i == 0) }
            }
            at(t + LETTER_MS * 6 / 10) {
                pressKey(keyboard.demoKeyFor(word[i]))
                typedText = word.substring(0, i + 1)
                field.text = tx.prefix + " " + typedText
                bar.setSuggestions(listOf("", typedText, ""))
            }
        }
        val plusAt = typeFrom + word.length * LETTER_MS + 1400L
        at(plusAt - 1200L) {
            caption.text = tx.tapPlusWritten
            moveDot(plusPos(), plusAt - 1200L, 1000L)
        }
        at(plusAt) {
            tapDot(plusAt)
            bar.spinPlus()
            bar.setStatus(tx.added2)
            caption.text = tx.doneWritten
        }
        endAt = plusAt + 3200L
    }

    companion object {
        const val PAGES = 4
        /** Prvni stranka druhe ukazky. */
        const val SECOND_PART = 2
        private const val CHAR_MS = 22L
        private const val LOOP_PAUSE_MS = 600L
        private const val LETTER_MS = 520L
        private const val KEY_MS = 160L
        private const val TAP_MS = 450L
    }
}

/** Dialog s ukazkami slovniku: nahore nazev ukazky, pod nim prepinac, dole Zavrit, Znovu a Pokracovat / Hotovo. */
internal fun DictionaryActivity.showDictionaryHelp() {
    val word = getString(R.string.dict_help_word)
    val typed = getString(R.string.dict_help_typed)
    val texts = DictionaryTutorialTexts(
        getString(R.string.dict_help_intro1), getString(R.string.dict_help_intro2), word, getString(R.string.dict_help_prefix), typed,
        getString(R.string.dict_help_empty), getString(R.string.dict_help_tap_plus), getString(R.string.dict_help_type_word),
        getString(R.string.dict_help_press_enter), getString(R.string.dict_help_done), getString(R.string.dict_help_writing),
        getString(R.string.dict_help_tap_plus_written), getString(R.string.dict_help_done_written),
        getString(R.string.add_word_hint), getString(R.string.word_added, word), getString(R.string.word_added, typed),
    )
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val view = DictionaryTutorialView(this, texts, colors)
    val holder = LinearLayout(this)
    holder.orientation = LinearLayout.VERTICAL
    holder.setPadding(dp(8f), dp(8f), dp(8f), 0)
    val tabRow = LinearLayout(this)
    val starts = intArrayOf(0, DictionaryTutorialView.SECOND_PART, DictionaryTutorialView.PAGES)
    val tabs = listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase).mapIndexed { i, res ->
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
    val scroll = ScrollView(this)
    scroll.addView(holder)
    val dialog = AlertDialog.Builder(this)
        .setTitle(R.string.dict_name_1)
        .setView(scroll)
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
        val part = if (page >= starts[1]) 1 else 0
        val last = starts[part + 1] - 1
        dialog.setTitle(if (part == 0) R.string.dict_name_1 else R.string.dict_name_2)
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
        if (view.page + 1 in starts) dialog.dismiss() else show(view.page + 1)
    }
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
        blink.stop()
        view.restart()
    }
}
