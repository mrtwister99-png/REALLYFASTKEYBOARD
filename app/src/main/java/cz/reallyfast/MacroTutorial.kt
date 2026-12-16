package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.min

/** Barvy obrazovky maker (stejne jako ostatni obrazovky nastaveni). */
internal class MacroTutorialColors(val bg: Int, val card: Int, val field: Int, val text: Int, val dim: Int, val accent: Int)

/** Vymysleny prikaz a text ukazky (nejsou to zadne skutecne udaje). */
private const val USE_COMMAND = "/email"
private const val USE_BODY = "tomovnice@klavesnice.cz"
private const val USE_LETTER_MS = 320L

/**
 * Treti stranka navodu: ve zprave uz je prvni veta, bod dopise posledni vetu s prikazem /email a klepne na mezernik,
 * prikaz se promeni v ulozeny text. Porad dokola.
 */
internal fun MacrosActivity.macroUseDemo(): DemoStageView {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val chat = getString(R.string.macro_help_chat).trimEnd() + " "
    val cut = chat.lastIndexOf(". ") + 2
    val start = chat.substring(0, cut)
    val line = chat.substring(cut) + USE_COMMAND
    return DemoStageView(this, colors, listOf(""), { start }) { s, _ ->
        s.at(0L) {
            s.caption.text = getString(R.string.macro_help_use)
            s.moveDot(s.centerPos(), 0L, 1L, jump = true)
        }
        for (i in line.indices) {
            val t = 900L + i * USE_LETTER_MS
            s.at(t) { s.posOf(s.keyFor(line[i]))?.let { s.moveDot(it, t, USE_LETTER_MS * 6 / 10) } }
            s.at(t + USE_LETTER_MS * 6 / 10) {
                s.pressKey(s.keyFor(line[i]))
                s.field.text = start + line.substring(0, i + 1)
            }
        }
        val typed = 900L + line.length * USE_LETTER_MS
        s.at(typed + 300L) { s.posOf(s.keyFor(' '))?.let { s.moveDot(it, typed + 300L, 700L) } }
        val space = typed + 1100L
        s.at(space) {
            s.tapDot(space)
            s.pressKey(s.keyFor(' '))
            val done = start + line.dropLast(USE_COMMAND.length) + USE_BODY
            s.field.text = "$done "
            s.field.underStart = done.length - USE_BODY.length
            s.field.underEnd = done.length
            s.caption.text = getString(R.string.macro_help_done)
        }
        s.at(space + 2800L) { s.caption.text = getString(R.string.macro_help_cmd_hint) }
        s.endAt = space + 5600L
    }
}

/** Prvni stranka navodu k makrum (co makro je): text se napise po znacich a zustane stat. Bez alokace pri kresleni. */
@SuppressLint("ViewConstructor")
internal class MacroTutorialView(
    context: Context,
    private val intro: String,
    private val col: MacroTutorialColors,
) : View(context) {

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var startAt = 0L
    private var finished = false
    /** Stranka prave dohrala (dialog rozblika tlacitko dal). */
    var onFinished: (() -> Unit)? = null
    private val announce = Runnable { onFinished?.invoke() }
    /** Radky uvodu jako rozsahy znaku, aby se pri psani po pismenech nic nealokovalo. */
    private val starts = IntArray(MAX_LINES)
    private val ends = IntArray(MAX_LINES)
    private var lines = 0

    fun restart() {
        removeCallbacks(announce)
        startAt = SystemClock.uptimeMillis()
        finished = false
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
        val width = w - 2f * PAD * d
        paint.textSize = INTRO_SP * d
        lines = 0
        var lineStart = 0
        var pos = 0
        while (pos < intro.length && lines < MAX_LINES) {
            var next = intro.indexOf(' ', pos)
            next = if (next < 0) intro.length else next + 1
            val visibleEnd = if (next > pos && intro[next - 1] == ' ') next - 1 else next
            if (pos > lineStart && paint.measureText(intro, lineStart, visibleEnd) > width) {
                starts[lines] = lineStart
                ends[lines] = pos
                lines++
                lineStart = pos
            }
            pos = next
        }
        if (lineStart < intro.length && lines < MAX_LINES) {
            starts[lines] = lineStart
            ends[lines] = intro.length
            lines++
        }
    }

    override fun onDraw(canvas: Canvas) {
        val end = intro.length * CHAR_MS + 500L
        val t = if (finished) end else SystemClock.uptimeMillis() - startAt
        if (t >= end && !finished) {
            finished = true
            post(announce)
        }
        paint.style = Paint.Style.FILL
        paint.color = col.bg
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = INTRO_SP * d
        paint.color = col.text
        val reveal = ((t - 300L) / CHAR_MS).toInt().coerceIn(0, intro.length)
        val pad = PAD * d
        for (i in 0 until lines) {
            val e = min(ends[i], reveal)
            if (e > starts[i]) canvas.drawText(intro, starts[i], e, pad, pad + INTRO_SP * d + i * INTRO_LINE * d, paint)
        }
        if (!finished) postInvalidateOnAnimation()
    }

    companion object {
        const val PAGES = 3
        private const val MAX_LINES = 12
        private const val PAD = 16f
        private const val INTRO_SP = 17f
        private const val INTRO_LINE = 26f
        private const val CHAR_MS = 22L
    }
}
