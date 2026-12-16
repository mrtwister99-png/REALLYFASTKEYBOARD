package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Texty ukazky (preklad se bere ze strings.xml); priklad s e-mailem, text i prikaz jsou zamerne vymyslene. */
internal class MacroTutorialTexts(
    val intro: String,
    val use: String, val done: String, val labelMsg: String, val chat: String, val cmdHint: String,
)

/** Barvy obrazovky maker (stejne jako ostatni obrazovky nastaveni). */
internal class MacroTutorialColors(val bg: Int, val card: Int, val field: Int, val text: Int, val dim: Int, val accent: Int)

/**
 * Navod k makrum ve trech strankach: 0 = co makro je, 1 = jak se vytvori (napodobeny formular: Nazev E-mail,
 * Text s adresou, Prikaz /email, OK), 2 = jak se pouzije (v napodobene zprave se /email po mezere promeni v text).
 * Kazda stranka se napise a po dohrani zustane stat; dal se jde tlacitkem Pokracovat (v dialogu). Bez alokace pri kresleni.
 */
@SuppressLint("ViewConstructor")
internal class MacroTutorialView(
    context: Context,
    private val tx: MacroTutorialTexts,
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

    /** Aktualni stranka navodu (0 az 2); zmena ji spusti od zacatku. */
    var page = 0
        set(value) {
            field = value.coerceIn(0, PAGES - 1)
            restart()
        }

    /** Zalomeny text: radky jako rozsahy znaku, aby se pri psani po pismenech nic nealokovalo. */
    private class Wrapped(val text: String, paint: Paint, width: Float) {
        val starts = IntArray(MAX_LINES)
        val ends = IntArray(MAX_LINES)
        var lines = 0

        init {
            var lineStart = 0
            var pos = 0
            while (pos < text.length && lines < MAX_LINES) {
                var next = text.indexOf(' ', pos)
                next = if (next < 0) text.length else next + 1
                val visibleEnd = if (next > pos && text[next - 1] == ' ') next - 1 else next
                if (pos > lineStart && paint.measureText(text, lineStart, visibleEnd) > width) {
                    starts[lines] = lineStart
                    ends[lines] = pos
                    lines++
                    lineStart = pos
                }
                pos = next
            }
            if (lineStart < text.length && lines < MAX_LINES) {
                starts[lines] = lineStart
                ends[lines] = text.length
                lines++
            }
        }

        /** Vykresli prvnich `reveal` znaku; znaky pred `split` barvou `a`, ostatni barvou `b`. */
        fun draw(canvas: Canvas, p: Paint, x: Float, y: Float, lineH: Float, reveal: Int, split: Int, a: Int, b: Int) {
            for (i in 0 until lines) {
                val s = starts[i]
                val e = min(ends[i], reveal)
                if (e <= s) continue
                val cut = min(max(split, s), e)
                var cx = x
                if (cut > s) {
                    p.color = a
                    canvas.drawText(text, s, cut, cx, y + i * lineH, p)
                    cx += p.measureText(text, s, cut)
                }
                if (e > cut) {
                    p.color = b
                    canvas.drawText(text, cut, e, cx, y + i * lineH, p)
                }
            }
        }

        private companion object {
            const val MAX_LINES = 10
        }
    }

    private var wIntro: Wrapped? = null
    private var wUse: Wrapped? = null
    private var wDone: Wrapped? = null
    private var wBefore: Wrapped? = null
    private var wAfter: Wrapped? = null
    private var wBase: Wrapped? = null
    private var wHint: Wrapped? = null

    private val example = Example()

    /** Vymyslena data ukazky (nejsou to zadne skutecne udaje). */
    private class Example {
        val name = "E-mail"
        val body = "tomovnice@klavesnice.cz"
        val command = "/email"
    }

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
        val inner = w - 2f * PAD * d
        paint.textSize = INTRO_SP * d
        wIntro = Wrapped(tx.intro, paint, inner)
        paint.textSize = CAPTION_SP * d
        wUse = Wrapped(tx.use, paint, inner)
        wDone = Wrapped(tx.done, paint, inner)
        wHint = Wrapped(tx.cmdHint, paint, inner)
        paint.textSize = BODY_SP * d
        val msgW = inner - 2f * FIELD_PAD * d
        // Zdroje orezavaji mezery na konci retezce: mezera pred prikazem se doplni tady.
        val chat = tx.chat.trimEnd() + " "
        wBefore = Wrapped(chat + example.command, paint, msgW)
        wAfter = Wrapped(chat + example.body, paint, msgW)
        wBase = Wrapped(chat, paint, msgW)
    }

    private fun typed(len: Int, t: Long, from: Long, perChar: Long): Int = ((t - from) / perChar).toInt().coerceIn(0, len)

    private fun ramp(t: Long, from: Long, to: Long): Float = ((t - from).toFloat() / (to - from)).coerceIn(0f, 1f)

    /** Konec stranky: az se napise posledni text a chvili pocka. */
    private fun endOf(): Long = when (page) {
        0 -> (wIntro?.text?.length ?: 0) * CAPTION_CHAR_MS + 500L
        else -> DONE_MS + ((wDone?.text?.length ?: 0) + (wHint?.text?.length ?: 0)) * CAPTION_CHAR_MS + 900L
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val end = endOf()
        val t = if (finished) end else SystemClock.uptimeMillis() - startAt
        if (t >= end && !finished) {
            finished = true
            post(announce)
        }
        paint.style = Paint.Style.FILL
        paint.color = col.bg
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)

        val pad = PAD * d
        paint.textAlign = Paint.Align.LEFT
        if (page == 0) {
            // Uvod: jen text, vetsi pismo.
            paint.textSize = INTRO_SP * d
            wIntro?.let { it.draw(canvas, paint, pad, pad + INTRO_SP * d, INTRO_LINE * d, typed(it.text.length, t, 300L, CAPTION_CHAR_MS), -1, col.text, col.text) }
        } else if (page == 2) {
            paint.textSize = CAPTION_SP * d
            val cap = if (t < DONE_MS) wUse else wDone
            val capFrom = if (t < DONE_MS) USE_MS else DONE_MS
            cap?.let { it.draw(canvas, paint, pad, pad + CAPTION_SP * d, CAPTION_LINE * d, typed(it.text.length, t, capFrom, CAPTION_CHAR_MS), -1, col.text, col.text) }
            drawChat(canvas, t, pad + 3f * CAPTION_LINE * d + 12f * d, w, pad, ramp(t, USE_MS, USE_MS + 400L))
        }
        if (!finished) postInvalidateOnAnimation()
    }

    private fun a(color: Int, f: Float): Int = (color and 0x00FFFFFF) or ((255f * f).toInt().coerceIn(0, 255) shl 24)

    private fun drawChat(canvas: Canvas, t: Long, top: Float, w: Float, pad: Float, alpha: Float) {
        if (alpha <= 0f) return
        drawChatBox(canvas, t, top, w, pad, alpha)
        // Pod zpravou poznamka, ze prikaz muze zacinat jakkoli.
        val hint = wHint
        if (hint != null && t >= DONE_MS) {
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = CAPTION_SP * d
            paint.color = col.dim
            val from = DONE_MS + (wDone?.text?.length ?: 0) * CAPTION_CHAR_MS + 300L
            hint.draw(canvas, paint, pad, top + 18f * d + 116f * d + 30f * d, CAPTION_LINE * d, typed(hint.text.length, t, from, CAPTION_CHAR_MS), -1, col.dim, col.dim)
        }
    }

    private fun drawChatBox(canvas: Canvas, t: Long, top: Float, w: Float, pad: Float, alpha: Float) {
        val fp = FIELD_PAD * d
        paint.style = Paint.Style.FILL
        paint.textSize = LABEL_SP * d
        paint.color = a(col.dim, alpha)
        canvas.drawText(tx.labelMsg, pad + 4f * d, top + LABEL_SP * d, paint)
        rect.set(pad, top + 18f * d, w - pad, top + 18f * d + 116f * d)
        paint.color = a(col.field, alpha)
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * d
        paint.color = a(col.accent, alpha)
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)
        paint.style = Paint.Style.FILL
        paint.textSize = BODY_SP * d
        val x = rect.left + fp
        val y = rect.top + 14f * d + BODY_SP * d
        val lineH = (BODY_SP + 7f) * d
        val base = wBase?.text?.length ?: 0
        val sentence = typed(base, t, CHAT_MS, 45L)
        val cmd = typed(example.command.length, t, CMD_USE_MS, 140L)
        if (t < REPLACE_MS) {
            val shown = min(base, sentence) + (if (sentence >= base) cmd else 0)
            wBefore?.draw(canvas, paint, x, y, lineH, shown, base, a(col.text, alpha), a(col.accent, alpha))
            if ((t / 450L) % 2L == 0L && !finished) {
                // Kurzor za poslednim napsanym znakem (na posledním radku).
                val b = wBefore
                if (b != null && b.lines > 0) {
                    var li = 0
                    for (i in 0 until b.lines) if (shown > b.starts[i]) li = i
                    val cx = x + paint.measureText(b.text, b.starts[li], min(shown, b.ends[li])) + 2f * d
                    paint.color = a(col.text, alpha)
                    canvas.drawRect(cx, y + li * lineH - BODY_SP * d * 0.9f, cx + 1.5f * d, y + li * lineH + 4f * d, paint)
                }
            }
        } else {
            // Mezera: prikaz se promeni v ulozeny text, ktery se kratce zvyrazni.
            val flash = 1f - ramp(t, REPLACE_MS, REPLACE_MS + 1500L)
            wAfter?.let {
                if (flash > 0f) {
                    paint.style = Paint.Style.FILL
                    paint.color = a(col.accent, alpha * 0.22f * flash)
                    for (i in 0 until it.lines) {
                        val ls = max(it.starts[i], base)
                        val le = it.ends[i]
                        if (le <= ls) continue
                        val x0 = x + (if (ls > it.starts[i]) paint.measureText(it.text, it.starts[i], ls) else 0f)
                        val x1 = x + paint.measureText(it.text, it.starts[i], le)
                        rect.set(x0 - 2f * d, y + i * lineH - BODY_SP * d, x1 + 2f * d, y + i * lineH + 6f * d)
                        canvas.drawRoundRect(rect, 5f * d, 5f * d, paint)
                    }
                }
                it.draw(canvas, paint, x, y, lineH, it.text.length, base, a(col.text, alpha), a(col.accent, alpha))
            }
        }
    }

    companion object {
        const val PAGES = 3
        private const val PAD = 16f
        private const val FIELD_PAD = 14f
        private const val INTRO_SP = 17f
        private const val INTRO_LINE = 26f
        private const val CAPTION_SP = 15f
        private const val CAPTION_LINE = 21f
        private const val BODY_SP = 15f
        private const val LABEL_SP = 12f
        private const val CAPTION_CHAR_MS = 22L

        // Casovy plan stranky 2.
        private const val USE_MS = 0L
        private const val CHAT_MS = 500L
        private const val CMD_USE_MS = 2300L
        private const val REPLACE_MS = 4000L
        private const val DONE_MS = 4200L
    }
}
