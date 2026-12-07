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

/** Texty ukazky (preklad se bere ze strings.xml); priklad IBAN, text a prikaz jsou zamerne vymyslene. */
internal class MacroTutorialTexts(
    val intro: String, val step1: String, val step2: String, val step3: String, val step4: String,
    val use: String, val done: String, val labelName: String, val labelText: String, val labelCmd: String,
    val ok: String, val labelMsg: String, val chat: String,
)

/** Barvy obrazovky maker (stejne jako ostatni obrazovky nastaveni). */
internal class MacroTutorialColors(val bg: Int, val card: Int, val field: Int, val text: Int, val dim: Int, val accent: Int)

/**
 * Animovana ukazka "jak vytvorit makro a jak ho pouzit": nejdriv se napise uvod, pak se v napodobenem formulari
 * postupne vyplni Nazev (IBAN), Text (cislo uctu) a Prikaz (/iban), potvrdi se OK a nakonec se v napodobene zprave
 * napise /iban a mezera ho promeni v ulozeny text. Cas rizeny hodinami, zadne alokace pri kresleni.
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
    private val onAccent = if (Theme.luminance(col.accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()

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
            const val MAX_LINES = 6
        }
    }

    private var wIntro: Wrapped? = null
    private var wS1: Wrapped? = null
    private var wS2: Wrapped? = null
    private var wS3: Wrapped? = null
    private var wS4: Wrapped? = null
    private var wUse: Wrapped? = null
    private var wDone: Wrapped? = null
    private var wBefore: Wrapped? = null
    private var wAfter: Wrapped? = null
    private var wBase: Wrapped? = null

    private val example = Example()
    private val labels = arrayOf(tx.labelName, tx.labelText, tx.labelCmd)
    private val values = arrayOf(example.name, example.body, example.command)
    private val starts = longArrayOf(NAME_MS, BODY_MS, CMD_MS)
    private val speeds = longArrayOf(110L, 50L, 130L)
    private val fieldFrom = longArrayOf(S1_MS, S2_MS, S3_MS)
    private val fieldTo = longArrayOf(S2_MS, S3_MS, S4_MS)

    /** Vymyslena data ukazky (nejsou to zadne skutecne udaje). */
    private class Example {
        val name = "IBAN"
        val body = "CZ00 0123 4567 8901 2345 6789"
        val command = "/iban"
    }

    fun restart() {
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
        paint.textSize = CAPTION_SP * d
        wIntro = Wrapped(tx.intro, paint, inner)
        wS1 = Wrapped(tx.step1, paint, inner)
        wS2 = Wrapped(tx.step2, paint, inner)
        wS3 = Wrapped(tx.step3, paint, inner)
        wS4 = Wrapped(tx.step4, paint, inner)
        wUse = Wrapped(tx.use, paint, inner)
        wDone = Wrapped(tx.done, paint, inner)
        paint.textSize = BODY_SP * d
        val msgW = inner - 2f * FIELD_PAD * d
        wBefore = Wrapped(tx.chat + example.command, paint, msgW)
        wAfter = Wrapped(tx.chat + example.body, paint, msgW)
        wBase = Wrapped(tx.chat, paint, msgW)
    }

    private fun typed(len: Int, t: Long, from: Long, perChar: Long): Int = ((t - from) / perChar).toInt().coerceIn(0, len)

    private fun ramp(t: Long, from: Long, to: Long): Float = ((t - from).toFloat() / (to - from)).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = if (finished) END_MS else SystemClock.uptimeMillis() - startAt
        if (t >= END_MS) finished = true
        paint.style = Paint.Style.FILL
        paint.color = col.bg
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, 14f * d, 14f * d, paint)

        val pad = PAD * d
        val lineH = CAPTION_LINE * d
        // Popisek nahore: uvod, pak kroky 1 az 4, ukazka pouziti a zaver; kazdy se pise po pismenech.
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = CAPTION_SP * d
        val cap: Wrapped?
        val capFrom: Long
        when {
            t < S1_MS -> { cap = wIntro; capFrom = 300L }
            t < S2_MS -> { cap = wS1; capFrom = S1_MS }
            t < S3_MS -> { cap = wS2; capFrom = S2_MS }
            t < S4_MS -> { cap = wS3; capFrom = S3_MS }
            t < USE_MS -> { cap = wS4; capFrom = S4_MS }
            t < DONE_MS -> { cap = wUse; capFrom = USE_MS }
            else -> { cap = wDone; capFrom = DONE_MS }
        }
        cap?.let { it.draw(canvas, paint, pad, pad + CAPTION_SP * d, lineH, typed(it.text.length, t, capFrom, CAPTION_CHAR_MS), -1, col.text, col.text) }

        val top = pad + 3f * lineH + 12f * d
        val formA = if (t < S1_MS) 0f else min(ramp(t, S1_MS, S1_MS + 400L), 1f - ramp(t, FORM_OUT_MS, USE_MS))
        if (formA > 0f) drawForm(canvas, t, top, w, pad, formA)
        val chatA = if (t < USE_MS) 0f else ramp(t, USE_MS, USE_MS + 400L)
        if (chatA > 0f) drawChat(canvas, t, top, w, pad, chatA)

        if (!finished) postInvalidateOnAnimation()
    }

    private fun a(color: Int, f: Float): Int = (color and 0x00FFFFFF) or ((255f * f).toInt().coerceIn(0, 255) shl 24)

    private fun drawForm(canvas: Canvas, t: Long, top: Float, w: Float, pad: Float, alpha: Float) {
        val fp = FIELD_PAD * d
        rect.set(pad, top, w - pad, top + 232f * d)
        paint.style = Paint.Style.FILL
        paint.color = a(col.card, alpha)
        canvas.drawRoundRect(rect, 16f * d, 16f * d, paint)
        val active = if (t < S2_MS) 0 else if (t < S3_MS) 1 else 2
        for (i in 0 until 3) {
            val y = top + 14f * d + i * 62f * d
            paint.textSize = LABEL_SP * d
            paint.color = a(col.dim, alpha)
            canvas.drawText(labels[i], pad + 14f * d, y + LABEL_SP * d, paint)
            rect.set(pad + 12f * d, y + 18f * d, w - pad - 12f * d, y + 54f * d)
            paint.style = Paint.Style.FILL
            paint.color = a(col.field, alpha)
            canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
            val on = t >= fieldFrom[i] && t < fieldTo[i]
            if (on) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f * d
                paint.color = a(col.accent, alpha)
                canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
                paint.style = Paint.Style.FILL
            }
            val n = typed(values[i].length, t, starts[i], speeds[i])
            paint.textSize = BODY_SP * d
            paint.color = a(if (i == 2) col.accent else col.text, alpha)
            val baseY = rect.centerY() + BODY_SP * d * 0.36f
            if (n > 0) canvas.drawText(values[i], 0, n, rect.left + fp, baseY, paint)
            if (i == active && on && (t / 450L) % 2L == 0L) {
                val cx = rect.left + fp + (if (n > 0) paint.measureText(values[i], 0, n) else 0f) + 2f * d
                paint.color = a(col.text, alpha)
                canvas.drawRect(cx, rect.centerY() - 9f * d, cx + 1.5f * d, rect.centerY() + 9f * d, paint)
            }
        }
        // Tlacitko OK: v kroku 4 se stiskne (zmensi a prsvitne vlnou).
        val press = if (t in OK_MS..(OK_MS + 300L)) 1f - kotlin.math.abs(ramp(t, OK_MS, OK_MS + 300L) * 2f - 1f) else 0f
        val bw = 88f * d
        val bh = 38f * d
        val bx = w - pad - 14f * d - bw
        val by = top + 232f * d - 12f * d - bh
        val grow = 1f - 0.07f * press
        rect.set(bx + bw * (1f - grow) / 2f, by + bh * (1f - grow) / 2f, bx + bw - bw * (1f - grow) / 2f, by + bh - bh * (1f - grow) / 2f)
        paint.style = Paint.Style.FILL
        paint.color = a(col.accent, alpha)
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        if (t in OK_MS..(OK_MS + 600L)) {
            val q = ramp(t, OK_MS, OK_MS + 600L)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * d
            paint.color = a(col.accent, alpha * (1f - q))
            val g = 10f * d * q
            rect.set(bx - g, by - g, bx + bw + g, by + bh + g)
            canvas.drawRoundRect(rect, 12f * d + g, 12f * d + g, paint)
            paint.style = Paint.Style.FILL
        }
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = BODY_SP * d
        paint.color = a(onAccent, alpha)
        canvas.drawText(tx.ok, bx + bw / 2f, by + bh / 2f + BODY_SP * d * 0.36f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawChat(canvas: Canvas, t: Long, top: Float, w: Float, pad: Float, alpha: Float) {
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
        val replaced = t >= REPLACE_MS
        if (!replaced) {
            wBefore?.draw(canvas, paint, x, y, lineH, base.coerceAtMost(sentence) + (if (sentence >= base) cmd else 0), base, a(col.text, alpha), a(col.accent, alpha))
            if ((t / 450L) % 2L == 0L && !finished) {
                // Kurzor za poslednim napsanym znakem (posledni radek).
                val b = wBefore
                if (b != null && b.lines > 0) {
                    val shown = base.coerceAtMost(sentence) + (if (sentence >= base) cmd else 0)
                    var li = 0
                    for (i in 0 until b.lines) if (shown > b.starts[i]) li = i
                    val cx = x + paint.measureText(b.text, b.starts[li], min(shown, b.ends[li])) + 2f * d
                    paint.color = a(col.text, alpha)
                    canvas.drawRect(cx, y + li * lineH - BODY_SP * d * 0.9f, cx + 1.5f * d, y + li * lineH + 4f * d, paint)
                }
            }
        } else {
            // Mezera: prikaz se promeni v ulozeny text, ktery se krátce zvyrazni.
            val flash = 1f - ramp(t, REPLACE_MS, REPLACE_MS + 1500L)
            wAfter?.let {
                if (flash > 0f) {
                    paint.style = Paint.Style.FILL
                    paint.color = a(col.accent, alpha * 0.22f * flash)
                    val s = wBase?.text?.length ?: 0
                    for (i in 0 until it.lines) {
                        val ls = max(it.starts[i], s)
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

    private companion object {
        const val PAD = 16f
        const val FIELD_PAD = 14f
        const val CAPTION_SP = 15f
        const val CAPTION_LINE = 21f
        const val BODY_SP = 15f
        const val LABEL_SP = 12f
        const val CAPTION_CHAR_MS = 22L

        // Casovy plan (ms od zacatku).
        const val S1_MS = 5200L
        const val NAME_MS = 5900L
        const val S2_MS = 7600L
        const val BODY_MS = 8300L
        const val S3_MS = 10400L
        const val CMD_MS = 11100L
        const val S4_MS = 13200L
        const val OK_MS = 13900L
        const val FORM_OUT_MS = 14900L
        const val USE_MS = 15600L
        const val CHAT_MS = 16000L
        const val CMD_USE_MS = 17900L
        const val REPLACE_MS = 19700L
        const val DONE_MS = 19900L
        const val END_MS = 23500L
    }
}
