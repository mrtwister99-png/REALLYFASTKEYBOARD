package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import java.text.Normalizer
import kotlin.math.min

/** Texty ukazek slovniku (preklad ze strings.xml). */
internal class DictionaryTutorialTexts(
    val intro1: String, val intro2: String, val word: String, val prefix: String, val typed: String,
    val empty: String, val tapPlus: String, val typeWord: String, val pressEnter: String, val done: String,
    val writing: String, val tapPlusWritten: String, val doneWritten: String,
    val barHint: String, val added1: String, val added2: String, val enter: String,
)

/**
 * Dve ukazky pridani slova do slovniku: I. nove slovo (+ v prazdnem poli, napsat, Enter), II. prave napsane slovo
 * (dopsat vetu a klepnout na +). Stranky: 0 uvod I, 1 prubeh I, 2 uvod II, 3 prubeh II. Prubeh se stale opakuje,
 * uvod po dopsani zustane stat. Pri kresleni se nealokuje.
 */
@SuppressLint("ViewConstructor")
internal class DictionaryTutorialView(
    context: Context,
    private val tx: DictionaryTutorialTexts,
    private val col: MacroTutorialColors,
    qwerty: Boolean,
) : View(context) {

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var startAt = 0L
    private var finished = false
    private var announced = false
    /** Stranka prave dohrala (dialog rozblika tlacitko dal). */
    var onFinished: (() -> Unit)? = null
    private val announce = Runnable { onFinished?.invoke() }

    var page = 0
        set(value) {
            field = value.coerceIn(0, PAGES - 1)
            restart()
        }

    private val rows = if (qwerty) arrayOf("qwertyuiop", "asdfghjkl", "zxcvbnm") else arrayOf("qwertzuiop", "asdfghjkl", "yxcvbnm")
    private val letters = Array(26) { ('A' + it).toString() }
    private val keyX = FloatArray(26)
    private val keyY = FloatArray(26)
    private var keyW = 0f
    private var keyH = 0f
    private var spaceY = 0f
    private val sentence = tx.prefix.trimEnd() + " " + tx.typed
    private val prefixLength = sentence.length - tx.typed.length
    /** Index klavesy (0..25) pro kazdy znak psaneho textu; -1 = mezernik. */
    private val sentenceKeys = IntArray(sentence.length) { keyIndex(sentence[it]) }
    private val wordKeys = IntArray(tx.word.length) { keyIndex(tx.word[it]) }

    private var lIntro1: Lines? = null
    private var lIntro2: Lines? = null
    private var lEmpty: Lines? = null
    private var lTapPlus: Lines? = null
    private var lType: Lines? = null
    private var lEnter: Lines? = null
    private var lDone: Lines? = null
    private var lWriting: Lines? = null
    private var lTapWritten: Lines? = null
    private var lDoneWritten: Lines? = null
    private var lSentence: Lines? = null

    private fun keyIndex(c: Char): Int {
        val base = Normalizer.normalize(c.lowercase(), Normalizer.Form.NFD)[0]
        return if (base in 'a'..'z') base - 'a' else -1
    }

    /** Zalomeny text po radcich (pripraveny pri zmene velikosti). */
    private class Lines(val text: String, paint: Paint, width: Float) {
        val starts = IntArray(MAX_LINES)
        val ends = IntArray(MAX_LINES)
        var count = 0

        init {
            var lineStart = 0
            var pos = 0
            while (pos < text.length && count < MAX_LINES) {
                var next = text.indexOf(' ', pos)
                next = if (next < 0) text.length else next + 1
                if (pos > lineStart && paint.measureText(text, lineStart, next) > width) {
                    starts[count] = lineStart
                    ends[count] = pos
                    count++
                    lineStart = pos
                }
                pos = next
            }
            if (lineStart < text.length && count < MAX_LINES) {
                starts[count] = lineStart
                ends[count] = text.length
                count++
            }
        }

        fun draw(canvas: Canvas, p: Paint, x: Float, y: Float, lineH: Float, reveal: Int) {
            for (i in 0 until count) {
                val e = min(ends[i], reveal)
                if (e > starts[i]) canvas.drawText(text, starts[i], e, x, y + i * lineH, p)
            }
        }

        private companion object {
            const val MAX_LINES = 10
        }
    }

    fun restart() {
        removeCallbacks(announce)
        startAt = SystemClock.uptimeMillis()
        finished = false
        announced = false
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restart()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec).takeIf { it > 0 } ?: (320f * d).toInt()
        setMeasuredDimension(w, (360f * d).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inner = w - 2f * PAD * d
        paint.textSize = INTRO_SP * d
        lIntro1 = Lines(tx.intro1, paint, inner)
        lIntro2 = Lines(tx.intro2, paint, inner)
        paint.textSize = CAPTION_SP * d
        lEmpty = Lines(tx.empty, paint, inner)
        lTapPlus = Lines(tx.tapPlus, paint, inner)
        lType = Lines(tx.typeWord, paint, inner)
        lEnter = Lines(tx.pressEnter, paint, inner)
        lDone = Lines(tx.done, paint, inner)
        lWriting = Lines(tx.writing, paint, inner)
        lTapWritten = Lines(tx.tapPlusWritten, paint, inner)
        lDoneWritten = Lines(tx.doneWritten, paint, inner)
        paint.textSize = BODY_SP * d
        lSentence = Lines(sentence, paint, inner - 24f * d)
        keyW = inner / 10f
        keyH = 36f * d
        val keysTop = h - 4f * (keyH + 5f * d) - 8f * d
        for ((r, row) in rows.withIndex()) {
            val left = PAD * d + (10 - row.length) * keyW / 2f - if (r == 2) keyW * 0.5f else 0f
            for ((i, c) in row.withIndex()) {
                keyX[c - 'a'] = left + i * keyW + keyW / 2f
                keyY[c - 'a'] = keysTop + r * (keyH + 5f * d) + keyH / 2f
            }
        }
        spaceY = keysTop + 3f * (keyH + 5f * d) + keyH / 2f
    }

    override fun onDraw(canvas: Canvas) {
        val intro = page == 0 || page == 2
        val end = when (page) {
            0 -> tx.intro1.length * CHAR_MS + 400L
            2 -> tx.intro2.length * CHAR_MS + 400L
            1 -> wordEnterAt() + 2000L
            else -> sentencePlusAt() + 2000L
        }
        var t = if (finished) end else SystemClock.uptimeMillis() - startAt
        if (t >= end && !announced) {
            announced = true
            post(announce)
        }
        if (intro) {
            if (t >= end) finished = true
        } else if (t >= end + LOOP_PAUSE_MS) {
            startAt = SystemClock.uptimeMillis()
            t = 0L
        }
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        paint.color = col.bg
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)
        if (intro) {
            paint.textSize = INTRO_SP * d
            paint.color = col.text
            val lines = if (page == 0) lIntro1 else lIntro2
            lines?.draw(canvas, paint, PAD * d, PAD * d + INTRO_SP * d, 26f * d, (t / CHAR_MS).toInt())
        } else if (page == 1) {
            drawNewWord(canvas, t)
        } else {
            drawWritten(canvas, t)
        }
        if (!finished) postInvalidateOnAnimation()
    }

    private fun wordEnterAt(): Long = TYPE_AT_MS + tx.word.length * LETTER_MS + 700L

    private fun sentencePlusAt(): Long = WRITE_AT_MS + tx.typed.length * WRITE_MS + 900L

    /** I.: prazdne pole, klepnuti na plus, slovo se pise do listy, Enter. */
    private fun drawNewWord(canvas: Canvas, t: Long) {
        val enterAt = wordEnterAt()
        val typed = if (t < TYPE_AT_MS) 0 else min(tx.word.length.toLong(), (t - TYPE_AT_MS) / LETTER_MS + 1L).toInt()
        val adding = t >= PLUS_AT_MS && t < enterAt
        val added = t >= enterAt
        drawField(canvas, 0, t)
        drawCaption(canvas, when {
            added -> lDone
            t >= TYPE_AT_MS + tx.word.length * LETTER_MS -> lEnter
            t >= TYPE_AT_MS -> lType
            t >= PLUS_AT_MS - 600L -> lTapPlus
            else -> lEmpty
        })
        val barText = when {
            added -> tx.added1
            adding && typed == 0 -> tx.barHint
            adding -> tx.word
            else -> ""
        }
        drawBar(canvas, barText, if (adding && typed > 0) typed else barText.length, adding && typed == 0, added, t in PLUS_AT_MS - 300L until PLUS_AT_MS + 300L)
        val key = if (adding && typed > 0 && t < TYPE_AT_MS + tx.word.length * LETTER_MS) wordKeys[typed - 1] else NO_KEY
        drawKeyboard(canvas, key, t in enterAt - 150L until enterAt + 300L)
    }

    /** II.: rozepsana veta se dopise a plus ulozi posledni slovo. */
    private fun drawWritten(canvas: Canvas, t: Long) {
        val plusAt = sentencePlusAt()
        val writtenEnd = WRITE_AT_MS + tx.typed.length * WRITE_MS
        val n = if (t < WRITE_AT_MS) 0 else min(tx.typed.length.toLong(), (t - WRITE_AT_MS) / WRITE_MS + 1L).toInt()
        val added = t >= plusAt
        drawField(canvas, prefixLength + n, t)
        drawCaption(canvas, if (added) lDoneWritten else if (t >= writtenEnd) lTapWritten else lWriting)
        drawBar(canvas, if (added) tx.added2 else "", tx.added2.length, false, added, t in plusAt - 300L until plusAt + 300L)
        val key = if (n > 0 && t < writtenEnd) sentenceKeys[prefixLength + n - 1] else NO_KEY
        drawKeyboard(canvas, key, false)
    }

    private fun drawField(canvas: Canvas, reveal: Int, t: Long) {
        val pad = PAD * d
        paint.color = col.field
        rect.set(pad, pad, width - pad, pad + 70f * d)
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        paint.textSize = BODY_SP * d
        paint.color = col.text
        val lines = lSentence ?: return
        val x = pad + 12f * d
        val first = pad + 28f * d
        lines.draw(canvas, paint, x, first, 22f * d, reveal)
        if ((t / 450L) % 2L != 0L) return
        var line = 0
        for (i in 0 until lines.count) if (reveal > lines.starts[i]) line = i
        val cx = x + (if (reveal > 0) paint.measureText(sentence, lines.starts[line], min(reveal, lines.ends[line])) else 0f) + 1f * d
        val y = first + line * 22f * d
        canvas.drawRect(cx, y - 15f * d, cx + 1.5f * d, y + 4f * d, paint)
    }

    private fun drawCaption(canvas: Canvas, lines: Lines?) {
        paint.textSize = CAPTION_SP * d
        paint.color = col.dim
        lines?.draw(canvas, paint, PAD * d, PAD * d + 94f * d, 20f * d, Int.MAX_VALUE)
    }

    /** Lista nad klavesnici: vlevo plus, vedle nej napoveda, psane slovo nebo hlaska o pridani. */
    private fun drawBar(canvas: Canvas, text: String, length: Int, hint: Boolean, added: Boolean, pressed: Boolean) {
        val pad = PAD * d
        val top = pad + 140f * d
        val cy = top + 22f * d
        paint.color = col.card
        rect.set(pad, top, width - pad, top + 44f * d)
        canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
        val px = pad + 22f * d
        if (pressed) {
            paint.color = (col.accent and 0x00FFFFFF) or 0x66000000
            canvas.drawCircle(px, cy, 18f * d, paint)
        }
        paint.color = if (added) GREEN else col.text
        canvas.drawRect(px - 9f * d, cy - 1.3f * d, px + 9f * d, cy + 1.3f * d, paint)
        canvas.drawRect(px - 1.3f * d, cy - 9f * d, px + 1.3f * d, cy + 9f * d, paint)
        if (pressed) {
            paint.color = col.text
            canvas.drawCircle(px + 7f * d, cy + 8f * d, 9f * d, paint)
        }
        if (text.isEmpty()) return
        paint.textSize = (if (added || hint) 13f else 18f) * d
        paint.color = if (added) GREEN else if (hint) col.dim else col.text
        canvas.drawText(text, 0, min(length, text.length), pad + 48f * d, cy + 6f * d, paint)
    }

    private fun drawKeyboard(canvas: Canvas, pressedKey: Int, enterDown: Boolean) {
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 14f * d
        for (i in 0 until 26) {
            val down = i == pressedKey
            paint.color = if (down) col.accent else col.card
            rect.set(keyX[i] - keyW / 2f + 2f * d, keyY[i] - keyH / 2f, keyX[i] + keyW / 2f - 2f * d, keyY[i] + keyH / 2f)
            canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
            paint.color = col.text
            canvas.drawText(letters[i], keyX[i], keyY[i] + 5f * d, paint)
        }
        val pad = PAD * d
        val spaceLeft = pad + keyW * 2f
        val spaceRight = width - pad - keyW * 2.4f
        paint.color = if (pressedKey == SPACE_KEY) col.accent else col.card
        rect.set(spaceLeft, spaceY - keyH / 2f, spaceRight, spaceY + keyH / 2f)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.color = if (enterDown) col.accent else col.card
        rect.set(spaceRight + 5f * d, spaceY - keyH / 2f, width - pad, spaceY + keyH / 2f)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.color = col.text
        canvas.drawText(tx.enter, (spaceRight + 5f * d + width - pad) / 2f, spaceY + 5f * d, paint)
        // Prst na prave stisknute klavese.
        if (pressedKey >= 0) canvas.drawCircle(keyX[pressedKey] + 7f * d, keyY[pressedKey] + 9f * d, 9f * d, paint)
        else if (pressedKey == SPACE_KEY) canvas.drawCircle((spaceLeft + spaceRight) / 2f, spaceY + 6f * d, 9f * d, paint)
        if (enterDown) canvas.drawCircle(width - pad - keyW, spaceY + 10f * d, 9f * d, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    companion object {
        const val PAGES = 4
        /** Prvni stranka druhe ukazky. */
        const val SECOND_PART = 2
        private const val SPACE_KEY = -1
        private const val NO_KEY = -2
        private const val PAD = 14f
        private const val INTRO_SP = 17f
        private const val CAPTION_SP = 14f
        private const val BODY_SP = 15f
        private const val CHAR_MS = 22L
        private const val LOOP_PAUSE_MS = 600L
        private const val PLUS_AT_MS = 1500L
        private const val TYPE_AT_MS = 2600L
        private const val LETTER_MS = 380L
        private const val WRITE_AT_MS = 900L
        private const val WRITE_MS = 220L
        private const val GREEN = 0xFF22C55E.toInt()
    }
}

/** Dialog s ukazkami slovniku: nahore Ukazka I a II, dole Zavrit, Znovu a Pokracovat / Hotovo (stejne jako ve Swipe). */
internal fun DictionaryActivity.showDictionaryHelp() {
    val word = getString(R.string.dict_help_word)
    val typed = getString(R.string.dict_help_typed)
    val texts = DictionaryTutorialTexts(
        getString(R.string.dict_help_intro1), getString(R.string.dict_help_intro2), word, getString(R.string.dict_help_prefix), typed,
        getString(R.string.dict_help_empty), getString(R.string.dict_help_tap_plus), getString(R.string.dict_help_type_word),
        getString(R.string.dict_help_press_enter), getString(R.string.dict_help_done), getString(R.string.dict_help_writing),
        getString(R.string.dict_help_tap_plus_written), getString(R.string.dict_help_done_written),
        getString(R.string.add_word_hint), getString(R.string.word_added, word),
        getString(R.string.word_added, typed.substringAfterLast(' ')), "\u21B5",
    )
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val view = DictionaryTutorialView(this, texts, colors, RustBridge.settings.json.optString("layout") == "qwerty")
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
        val part = if (page >= starts[1]) 1 else 0
        val last = starts[part + 1] - 1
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
