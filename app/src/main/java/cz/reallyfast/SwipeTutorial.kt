package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/** Texty ukazky tahu a mazani (preklad ze strings.xml). */
internal class SwipeTutorialTexts(
    val intro: String, val word1: String, val word2: String, val wordLabel: String, val swiping: String, val held: String,
    val written: String, val eraseIntro: String, val erasing: String, val restoring: String, val eraseDone: String, val sample: String,
    val spaceIntro: String, val spaceHold: String, val spaceSelect: String, val spaceParagraph: String, val spaceBack: String,
    val spaceDone: String, val selectSample: String,
)

/**
 * Tri samostatne ukazky: I. psani tahem se zastavenim na pismenu (diakritika, zdvojene pismeno), II. natahovaci
 * mazani a vraceni textu, III. oznacovani mezernikem. Stranky: 0 uvod I, 1 a 2 slova, 3 uvod II, 4 mazani,
 * 5 uvod III, 6 veta, 7 odstavec. Ukazky (slova, mazani, mezernik) se stale opakuji, uvody po dopsani zustanou stat;
 * dal se jde tlacitkem Pokracovat (v dialogu). Pri kresleni se nealokuje.
 */
@SuppressLint("ViewConstructor")
internal class SwipeTutorialView(
    context: Context,
    private val tx: SwipeTutorialTexts,
    private val col: MacroTutorialColors,
    private val qwerty: Boolean,
) : View(context) {

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var startAt = 0L
    private var finished = false
    /** Dohrani stranky uz bylo ohlaseno (opakovana ukazka ho hlasi jen poprve). */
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
    private val keyX = FloatArray(26)
    private val keyY = FloatArray(26)
    private val rowLeft = FloatArray(3)
    private var keyW = 0f
    private var keyH = 0f
    private var keysTop = 0f

    /** Draha slova: pismena, kam prst dorazi a kdy odjede (ms) a zda na nem ceka. */
    private class Path(word: String) {
        val letters: IntArray
        val hold: BooleanArray
        val arrive: LongArray
        val leave: LongArray
        val end: Long

        init {
            val lower = word.lowercase()
            val base = CharArray(lower.length) { Normalizer.normalize(lower[it].toString(), Normalizer.Form.NFD)[0] }
            val keys = ArrayList<Int>()
            val waits = ArrayList<Boolean>()
            var i = 0
            while (i < base.size) {
                val doubled = i + 1 < base.size && base[i + 1] == base[i]
                if (base[i] in 'a'..'z') {
                    keys.add(base[i] - 'a')
                    waits.add(doubled || lower[i] != base[i])
                }
                i += if (doubled) 2 else 1
            }
            letters = keys.toIntArray()
            hold = waits.toBooleanArray()
            arrive = LongArray(letters.size)
            leave = LongArray(letters.size)
            var t = START_MS
            for (k in letters.indices) {
                if (k > 0) t += MOVE_MS
                arrive[k] = t
                t += if (hold[k]) HOLD_MS else 0L
                leave[k] = t
            }
            end = t + 200L
        }
    }

    private val path1 = Path(tx.word1)
    private val path2 = Path(tx.word2)
    private val title1 = tx.wordLabel + " " + tx.word1
    private val title2 = tx.wordLabel + " " + tx.word2
    private val letterStrings = Array(26) { ('A' + it).toString() }
    private val deleteIcon = "⌫"
    /** Zacatky slov ukazkoveho odstavce a kolik z nich patri do posledni vety. */
    private val wordStarts = tx.selectSample.indices.filter { it == 0 || tx.selectSample[it - 1] == ' ' }.toIntArray()
    private val sentenceWords = (tx.selectSample.lastIndexOf(". ", tx.selectSample.length - 2) + 2).let { at -> wordStarts.count { it >= at } }.coerceAtLeast(1)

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
            const val MAX_LINES = 9
        }
    }

    private var lIntro: Lines? = null
    private var lErase: Lines? = null
    private var lSwiping: Lines? = null
    private var lHeld: Lines? = null
    private var lWritten: Lines? = null
    private var lErasing: Lines? = null
    private var lRestoring: Lines? = null
    private var lEraseDone: Lines? = null
    private var lSample: Lines? = null
    private var lSpaceIntro: Lines? = null
    private var lSpaceHold: Lines? = null
    private var lSpaceSelect: Lines? = null
    private var lSpaceParagraph: Lines? = null
    private var lSpaceBack: Lines? = null
    private var lSpaceDone: Lines? = null
    private var lSelect: Lines? = null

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
        setMeasuredDimension(w, (340f * d).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inner = w - 2f * PAD * d
        paint.textSize = INTRO_SP * d
        lIntro = Lines(tx.intro, paint, inner)
        lErase = Lines(tx.eraseIntro, paint, inner)
        lSpaceIntro = Lines(tx.spaceIntro, paint, inner)
        paint.textSize = CAPTION_SP * d
        lSwiping = Lines(tx.swiping, paint, inner)
        lHeld = Lines(tx.held, paint, inner)
        lWritten = Lines(tx.written, paint, inner)
        lErasing = Lines(tx.erasing, paint, inner)
        lRestoring = Lines(tx.restoring, paint, inner)
        lEraseDone = Lines(tx.eraseDone, paint, inner)
        lSpaceHold = Lines(tx.spaceHold, paint, inner)
        lSpaceSelect = Lines(tx.spaceSelect, paint, inner)
        lSpaceParagraph = Lines(tx.spaceParagraph, paint, inner)
        lSpaceBack = Lines(tx.spaceBack, paint, inner)
        lSpaceDone = Lines(tx.spaceDone, paint, inner)
        paint.textSize = BODY_SP * d
        lSample = Lines(tx.sample, paint, inner - 24f * d)
        lSelect = Lines(tx.selectSample, paint, inner - 24f * d)
        keyW = inner / 10f
        keyH = 40f * d
        keysTop = h - 3f * (keyH + 6f * d) - 10f * d
        for ((r, row) in rows.withIndex()) {
            rowLeft[r] = PAD * d + (10 - row.length) * keyW / 2f - if (r == 2) keyW * 0.5f else 0f
            for ((i, c) in row.withIndex()) {
                keyX[c - 'a'] = rowLeft[r] + i * keyW + keyW / 2f
                keyY[c - 'a'] = keysTop + r * (keyH + 6f * d) + keyH / 2f
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val end = when (page) {
            0 -> introEnd(tx.intro)
            1 -> path1.end + 1400L
            2 -> path2.end + 1400L
            SECOND_PART -> introEnd(tx.eraseIntro)
            4 -> ERASE_END_MS
            THIRD_PART -> introEnd(tx.spaceIntro)
            6 -> SELECT_FROM_MS + sentenceWords * SENTENCE_STEP_MS + 2200L
            else -> SELECT_FROM_MS + wordStarts.size * PARAGRAPH_STEP_MS + 2200L
        }
        // Uvody (psany text) se neopakuji.
        val loops = page != 0 && page != SECOND_PART && page != THIRD_PART
        var t = if (finished) end else SystemClock.uptimeMillis() - startAt
        if (t >= end && !announced) {
            announced = true
            post(announce)
        }
        if (!loops) {
            if (t >= end) finished = true
        } else if (t >= end + LOOP_PAUSE_MS) {
            startAt = SystemClock.uptimeMillis()
            t = 0L
        }
        paint.style = Paint.Style.FILL
        paint.color = col.bg
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)
        paint.textAlign = Paint.Align.LEFT
        when (page) {
            0 -> drawIntro(canvas, lIntro, t)
            1 -> drawWord(canvas, path1, title1, tx.word1, t)
            2 -> drawWord(canvas, path2, title2, tx.word2, t)
            SECOND_PART -> drawIntro(canvas, lErase, t)
            4 -> drawErase(canvas, t)
            THIRD_PART -> drawIntro(canvas, lSpaceIntro, t)
            6 -> drawSpace(canvas, t, false)
            else -> drawSpace(canvas, t, true)
        }
        if (!finished) postInvalidateOnAnimation()
    }

    private fun introEnd(text: String): Long = text.length * CHAR_MS + 400L

    private fun drawIntro(canvas: Canvas, lines: Lines?, t: Long) {
        paint.textSize = INTRO_SP * d
        paint.color = col.text
        lines?.draw(canvas, paint, PAD * d, PAD * d + INTRO_SP * d, 26f * d, (t / CHAR_MS).toInt())
    }

    private fun drawCaption(canvas: Canvas, lines: Lines?, y: Float) {
        paint.textSize = CAPTION_SP * d
        paint.color = col.dim
        lines?.draw(canvas, paint, PAD * d, y, 20f * d, Int.MAX_VALUE)
    }

    private fun drawWord(canvas: Canvas, path: Path, title: String, word: String, t: Long) {
        val pad = PAD * d
        paint.textSize = 19f * d
        paint.color = col.text
        paint.isFakeBoldText = true
        canvas.drawText(title, pad, pad + 18f * d, paint)
        paint.isFakeBoldText = false

        // Kde prst je a na kterem pismenu prave ceka.
        var waiting = -1
        var segment = 0
        for (k in path.letters.indices) {
            if (t >= path.arrive[k]) segment = k
            if (path.hold[k] && t >= path.arrive[k] && t < path.leave[k]) waiting = k
        }
        val done = t >= path.end
        val next = min(segment + 1, path.letters.size - 1)
        val q = if (t <= path.leave[segment] || next == segment) 0f
        else ((t - path.leave[segment]).toFloat() / max(1L, path.arrive[next] - path.leave[segment])).coerceIn(0f, 1f)
        val fx = keyX[path.letters[segment]] + (keyX[path.letters[next]] - keyX[path.letters[segment]]) * q
        val fy = keyY[path.letters[segment]] + (keyY[path.letters[next]] - keyY[path.letters[segment]]) * q

        // Vysledne slovo se napise po zvednuti prstu.
        paint.color = col.field
        rect.set(pad, pad + 32f * d, width - pad, pad + 78f * d)
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        if (done) {
            paint.textSize = 24f * d
            paint.color = col.accent
            canvas.drawText(word, pad + 14f * d, pad + 63f * d, paint)
        }
        drawCaption(canvas, if (done) lWritten else if (waiting >= 0) lHeld else lSwiping, pad + 100f * d)

        drawKeyboard(canvas)
        if (!done && t >= START_MS - 300L) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f * d
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = col.accent
            for (k in 1..segment) canvas.drawLine(keyX[path.letters[k - 1]], keyY[path.letters[k - 1]], keyX[path.letters[k]], keyY[path.letters[k]], paint)
            canvas.drawLine(keyX[path.letters[segment]], keyY[path.letters[segment]], fx, fy, paint)
            if (waiting >= 0) {
                // Kruh, ktery se pri cekani plni.
                val part = ((t - path.arrive[waiting]).toFloat() / HOLD_MS).coerceIn(0f, 1f)
                rect.set(fx - 22f * d, fy - 22f * d, fx + 22f * d, fy + 22f * d)
                paint.strokeWidth = 4f * d
                paint.color = ORANGE
                canvas.drawArc(rect, -90f, 360f * part, false, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = col.text
            canvas.drawCircle(fx, fy, 10f * d, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawKeyboard(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 15f * d
        for (i in 0 until 26) {
            paint.color = col.card
            rect.set(keyX[i] - keyW / 2f + 2f * d, keyY[i] - keyH / 2f, keyX[i] + keyW / 2f - 2f * d, keyY[i] + keyH / 2f)
            canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
            paint.color = col.text
            canvas.drawText(letterStrings[i], keyX[i], keyY[i] + 5f * d, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawErase(canvas: Canvas, t: Long) {
        val pad = PAD * d
        val sample = lSample ?: return
        val total = tx.sample.length
        // Tah doleva 0,8-3,6 s (mazani zrychluje), navrat 4,2-6 s.
        val out = ((t - 800f) / 2800f).coerceIn(0f, 1f)
        val back = ((t - 4200f) / 1800f).coerceIn(0f, 1f)
        val deleted = (total * 0.75f * out * out * (1f - back) + 0.5f).toInt()
        paint.color = col.field
        rect.set(pad, pad, width - pad, pad + 96f * d)
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        paint.textSize = BODY_SP * d
        paint.color = col.text
        sample.draw(canvas, paint, pad + 12f * d, pad + 28f * d, 22f * d, total - deleted)
        drawCaption(canvas, if (t >= 6000L) lEraseDone else if (t >= 3900L) lRestoring else lErasing, pad + 122f * d)

        drawKeyboard(canvas)
        // Klavesa smazani vpravo ve spodni rade se natahuje za prstem.
        val y = keyY['m' - 'a']
        val right = width - pad
        val left = right - keyW * 1.5f
        val reach = out * (1f - back) * keyW * 5f
        val stretching = t >= 800L && t < 6000L
        rect.set(left - reach + 2f * d, y - keyH / 2f, right - 2f * d, y + keyH / 2f)
        paint.color = if (!stretching) col.card else if (back > 0f) BLUE else Theme.blend(ORANGE, RED, out)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = col.text
        paint.textSize = 18f * d
        canvas.drawText(deleteIcon, (left + right) / 2f, y + 6f * d, paint)
        paint.textAlign = Paint.Align.LEFT
        if (stretching) {
            paint.color = col.text
            canvas.drawCircle(min(left + keyW * 0.7f, left - reach + keyW * 0.7f), y, 10f * d, paint)
        }
    }

    /** III. ukazka: drzeny mezernik a oznacovani od kurzoru doleva; `paragraph` = az po zacatek odstavce. */
    private fun drawSpace(canvas: Canvas, t: Long, paragraph: Boolean) {
        val pad = PAD * d
        val lines = lSelect ?: return
        val words = if (paragraph) wordStarts.size else sentenceWords
        val stepMs = if (paragraph) PARAGRAPH_STEP_MS else SENTENCE_STEP_MS
        val lastAt = SELECT_FROM_MS + (words - 1) * stepMs
        val backAt = lastAt + 400L
        val releaseAt = backAt + 1000L
        val n = if (t < SELECT_FROM_MS) 0 else min(words.toLong(), (t - SELECT_FROM_MS) / stepMs + 1L).toInt()

        // Text s kurzorem na konci; oznacena cast ma podklad v barve akcentu.
        paint.color = col.field
        rect.set(pad, pad, width - pad, pad + 128f * d)
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        paint.textSize = BODY_SP * d
        val x = pad + 12f * d
        val first = pad + 28f * d
        val lineH = 22f * d
        val from = if (n > 0) wordStarts[wordStarts.size - n] else tx.selectSample.length
        paint.color = (col.accent and 0x00FFFFFF) or 0x66000000
        for (i in 0 until lines.count) {
            val s = lines.starts[i]
            val e = lines.ends[i]
            val a = max(s, from)
            if (e <= a) continue
            val y = first + i * lineH
            rect.set(x + paint.measureText(tx.selectSample, s, a), y - 16f * d, x + paint.measureText(tx.selectSample, s, e), y + 5f * d)
            canvas.drawRect(rect, paint)
        }
        paint.color = col.text
        lines.draw(canvas, paint, x, first, lineH, tx.selectSample.length)
        if (n == 0 && lines.count > 0 && (t / 450L) % 2L == 0L) {
            val last = lines.count - 1
            val cx = x + paint.measureText(tx.selectSample, lines.starts[last], lines.ends[last]) + 2f * d
            val y = first + last * lineH
            canvas.drawRect(cx, y - 15f * d, cx + 1.5f * d, y + 4f * d, paint)
        }

        val caption = when {
            t < SELECT_FROM_MS -> lSpaceHold
            t < backAt -> if (paragraph) lSpaceParagraph else lSpaceSelect
            t < releaseAt -> lSpaceBack
            else -> lSpaceDone
        }
        drawCaption(canvas, caption, pad + 154f * d)

        // Spodni rada: carka, siroky mezernik, tecka.
        val keyTop = height - 70f * d
        val keyBottom = keyTop + keyH
        val spaceLeft = pad + keyW * 1.6f
        val spaceRight = width - pad - keyW * 1.6f
        val down = t >= PRESS_MS && t < releaseAt
        paint.color = col.card
        rect.set(pad, keyTop, spaceLeft - 6f * d, keyBottom)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        rect.set(spaceRight + 6f * d, keyTop, width - pad, keyBottom)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
        paint.color = if (down) col.accent else col.card
        rect.set(spaceLeft, keyTop, spaceRight, keyBottom)
        canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)

        if (!down) return
        // Prst: drzi, odjede doleva (u odstavce dal), a vrati se na misto drzeni.
        val anchor = spaceLeft + (spaceRight - spaceLeft) * 0.7f
        val reach = (anchor - spaceLeft) * if (paragraph) 1.05f else 0.5f
        val out = ((t - HOLD_END_MS).toFloat() / (SELECT_FROM_MS - HOLD_END_MS)).coerceIn(0f, 1f)
        val back = ((t - backAt).toFloat() / 400f).coerceIn(0f, 1f)
        val fx = anchor - reach * out * (1f - back)
        val fy = keyTop + keyH / 2f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f * d
        paint.color = ORANGE
        // Znacka mista drzeni a kruh, ktery se pri podrzeni plni.
        val held = ((t - PRESS_MS).toFloat() / (HOLD_END_MS - PRESS_MS)).coerceIn(0f, 1f)
        rect.set(anchor - 20f * d, fy - 20f * d, anchor + 20f * d, fy + 20f * d)
        canvas.drawArc(rect, -90f, 360f * held, false, paint)
        paint.style = Paint.Style.FILL
        paint.color = col.text
        canvas.drawCircle(fx, fy, 10f * d, paint)
    }

    companion object {
        const val PAGES = 8
        /** Prvni stranka druhe ukazky (mazani). */
        const val SECOND_PART = 3
        /** Prvni stranka treti ukazky (mezernik). */
        const val THIRD_PART = 5
        /** Jak dlouho zustane videt vysledek, nez se ukazka rozehraje znovu. */
        private const val LOOP_PAUSE_MS = 600L
        private const val PRESS_MS = 600L
        private const val HOLD_END_MS = 1300L
        private const val SELECT_FROM_MS = 1800L
        private const val SENTENCE_STEP_MS = 340L
        private const val PARAGRAPH_STEP_MS = 190L
        private const val PAD = 16f
        private const val INTRO_SP = 17f
        private const val CAPTION_SP = 14f
        private const val BODY_SP = 15f
        private const val CHAR_MS = 18L
        private const val START_MS = 900L
        private const val MOVE_MS = 520L
        private const val HOLD_MS = 900L
        private const val ERASE_END_MS = 6400L
        private const val ORANGE = 0xFFFF9F1C.toInt()
        private const val RED = 0xFFFF2D2D.toInt()
        private const val BLUE = 0xFF2D8CFF.toInt()
    }
}
