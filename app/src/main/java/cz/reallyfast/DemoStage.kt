package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.text.StaticLayout
import android.text.TextPaint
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

// Spolecny zaklad animovanych ukazek (Slovnik, Psani): skutecna klavesnice a lista, textove pole, bod, ktery klepe.

/** Textove pole ukazky: zalomeny text, kurzor, oznaceni a bublina Kopirovat. */
@SuppressLint("ViewConstructor")
internal class DemoField(context: Context, private val colors: MacroTutorialColors, private val selectColor: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TEXT_SP * d
        color = colors.text
    }
    private val rect = RectF()
    private val selPath = Path()
    private var layout: StaticLayout? = null
    var text = ""
        set(value) {
            field = value
            if (cursor > value.length) cursor = value.length
            rebuild()
        }
    /** Poloha kurzoru; -1 = na konci textu. */
    var cursor = -1
        set(value) {
            field = value
            invalidate()
        }
    var selStart = 0
        set(value) {
            field = value
            invalidate()
        }
    var selEnd = 0
        set(value) {
            field = value
            invalidate()
        }
    /** Podtrzene slovo [underStart, underEnd) (slovo, ke kteremu se pridava ze slovniku); 0..0 = nic. */
    var underStart = 0
        set(value) {
            field = value
            invalidate()
        }
    var underEnd = 0
        set(value) {
            field = value
            invalidate()
        }
    var bubble: String? = null
        set(value) {
            field = value
            invalidate()
        }

    private fun rebuild() {
        val w = width - (2f * PAD * d).toInt()
        layout = if (w > 0) StaticLayout.Builder.obtain(text, 0, text.length, textPaint, w).setLineSpacing(0f, 1.05f).build() else null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild()
    }

    fun cursorIndex(): Int = if (cursor < 0 || cursor > text.length) text.length else cursor

    /** Vodorovny stred casti textu [from, to) na prvnim radku v souradnicich pole. */
    fun spanCenterX(from: Int, to: Int): Float {
        val l = layout ?: return width / 2f
        return PAD * d + (l.getPrimaryHorizontal(from) + l.getPrimaryHorizontal(to)) / 2f
    }

    fun bubbleCenterX(): Float = width - 8f * d - 48f * d

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = colors.field
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        val l = layout ?: return
        canvas.save()
        canvas.translate(PAD * d, 8f * d)
        if (selEnd > selStart && selEnd <= text.length) {
            l.getSelectionPath(selStart, selEnd, selPath)
            paint.color = selectColor
            canvas.drawPath(selPath, paint)
        }
        l.draw(canvas)
        if (underEnd > underStart && underEnd <= text.length) {
            val line = l.getLineForOffset(underStart)
            val y = l.getLineBottom(line) - 1f * d
            paint.color = colors.accent
            canvas.drawRect(l.getPrimaryHorizontal(underStart), y - 2f * d, l.getPrimaryHorizontal(underEnd), y, paint)
        }
        if ((SystemClock.uptimeMillis() / 450L) % 2L == 0L) {
            val c = cursorIndex()
            val line = l.getLineForOffset(c)
            val x = l.getPrimaryHorizontal(c) + 1f * d
            paint.color = colors.text
            canvas.drawRect(x, l.getLineTop(line).toFloat(), x + 1.5f * d, l.getLineBottom(line).toFloat(), paint)
        }
        canvas.restore()
        bubble?.let {
            paint.color = 0xFF2F2F36.toInt()
            rect.set(width - 8f * d - 96f * d, height / 2f - 15f * d, width - 8f * d, height / 2f + 15f * d)
            canvas.drawRoundRect(rect, 15f * d, 15f * d, paint)
            paint.color = colors.text
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 13f * d
            canvas.drawText(it, rect.centerX(), rect.centerY() + 5f * d, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        postInvalidateDelayed(225L)
    }

    private companion object {
        const val TEXT_SP = 15f
        const val PAD = 12f
    }
}

/** Jednoduchy formular kontaktu: Jmeno, Mobil, Ulozit. */
@SuppressLint("ViewConstructor")
internal class DemoForm(
    context: Context, private val colors: MacroTutorialColors,
    private val nameLabel: String, private val mobileLabel: String, private val number: String, private val saveLabel: String,
) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    var saveDown = false
        set(value) {
            field = value
            invalidate()
        }

    fun saveCenterX() = width - 18f * d - 48f * d
    fun saveCenterY() = height - 14f * d - 20f * d

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = colors.card
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, 16f * d, 16f * d, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * d
        paint.color = colors.dim
        canvas.drawRoundRect(rect, 16f * d, 16f * d, paint)
        paint.style = Paint.Style.FILL
        for (i in 0..1) {
            val y = 14f * d + i * 62f * d
            paint.textSize = 12f * d
            paint.color = colors.dim
            canvas.drawText(if (i == 0) nameLabel else mobileLabel, 18f * d, y + 12f * d, paint)
            paint.color = colors.field
            rect.set(14f * d, y + 18f * d, width - 14f * d, y + 52f * d)
            canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
            paint.textSize = 15f * d
            paint.color = colors.text
            if (i == 1) canvas.drawText(number, 24f * d, rect.centerY() + 5f * d, paint)
            else if ((SystemClock.uptimeMillis() / 450L) % 2L == 0L) canvas.drawRect(24f * d, rect.centerY() - 9f * d, 25.5f * d, rect.centerY() + 9f * d, paint)
        }
        val bw = 96f * d
        val bh = 40f * d
        rect.set(width - 18f * d - bw, height - 14f * d - bh, width - 18f * d, height - 14f * d)
        paint.color = if (saveDown) colors.accent else (colors.accent and 0x00FFFFFF) or 0x55000000
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)
        paint.color = if (Theme.luminance(colors.accent) > 0.55f && saveDown) 0xFF111113.toInt() else colors.text
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 15f * d
        canvas.drawText(saveLabel, rect.centerX(), rect.centerY() + 5f * d, paint)
        paint.textAlign = Paint.Align.LEFT
        postInvalidateDelayed(225L)
    }
}

/**
 * Bod ukazek (prst), vsude stejny, ve trech stavech: volny (plna tecka), klepnuti (tecka se stahne a rozbehne se
 * kruh) a drzeni (`held`: mala tecka uprostred bileho kolecka, dokud se drzi).
 */
@SuppressLint("ViewConstructor")
internal class DemoDot(context: Context, var accent: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var px = 0f
    var py = 0f
    var shown = false
    /** Pulz klepnuti 0..1 (0 = zadny). */
    var tap = 0f
    var held = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        if (shown) drawFinger(canvas, paint, px, py, d, accent, held, tap)
    }
}

/**
 * Nakresli bod ukazek (`d` = hustota, pripadne i se zvetsenim); bez alokace. Tenky cerny a hned za nim bily obrys,
 * uvnitr akcent na 40 % a plna tecka: volny prst ma tecku skoro pres cele kolecko, drzeny vetsi kolecko a malou tecku.
 */
internal fun drawFinger(canvas: Canvas, paint: Paint, x: Float, y: Float, d: Float, accent: Int, held: Boolean, tap: Float) {
    val rgb = accent and 0x00FFFFFF
    if (!held && tap > 0f) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (3.4f - 2.7f * tap) * d
        paint.color = rgb or ((255f * (1f - tap)).toInt().coerceIn(0, 255) shl 24)
        canvas.drawCircle(x, y, (7.3f + 14.7f * tap) * d, paint)
    }
    // Pri klepnuti se kolecko na zacatku stahne, jako kdyz se prst zmackne.
    val pressed = !held && tap > 0f && tap < 0.4f
    val r = (if (held) 11.3f else if (pressed) 5.6f else 7.6f) * d
    val core = (if (held) 4.7f else if (pressed) 3.8f else 5.2f) * d
    val line = 1f * d
    paint.style = Paint.Style.FILL
    paint.color = rgb or (0x66 shl 24)
    canvas.drawCircle(x, y, r - 2f * line, paint)
    paint.color = rgb or (0xFF shl 24)
    canvas.drawCircle(x, y, core, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = line
    paint.color = 0xFFFFFFFF.toInt()
    canvas.drawCircle(x, y, r - 1.5f * line, paint)
    paint.color = 0xFF000000.toInt()
    canvas.drawCircle(x, y, r - 0.5f * line, paint)
}

/**
 * Scena ukazek: pro kazdou ukazku uvodni text (stranka 2n) a animovany prubeh (stranka 2n+1). Prubeh se stale opakuje,
 * uvod po dopsani zustane stat. Prubeh sklada `build` z udalosti (`at`) a pohybu bodu.
 */
@SuppressLint("ViewConstructor")
internal class DemoStageView(
    context: Context,
    private val colors: MacroTutorialColors,
    private val intros: List<String>,
    private val initial: (Int) -> String,
    private val build: (DemoStageView, Int) -> Unit,
) : FrameLayout(context) {

    private class Event(val at: Long, val run: () -> Unit)

    private val d = resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private val settings = RustBridge.settings
    val theme = Theme.from(settings)
    private val barPx = (settings.barHeightDp * d).toInt()

    private val intro = TextView(context).apply {
        setTextColor(colors.text)
        textSize = 17f
        setLineSpacing(0f, 1.15f)
        setPadding((14f * d).toInt(), (14f * d).toInt(), (14f * d).toInt(), 0)
    }
    private val group = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val field = DemoField(context, colors, (colors.accent and 0x00FFFFFF) or 0x66000000)
    val caption = TextView(context).apply {
        setTextColor(colors.dim)
        textSize = 13f
        maxLines = 2
        setPadding((4f * d).toInt(), (4f * d).toInt(), (4f * d).toInt(), (4f * d).toInt())
        gravity = Gravity.CENTER_VERTICAL
    }
    var bar = newBar()
        private set
    val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        this.theme = this@DemoStageView.theme
        desiredHeight = minOf(
            keyboardKeysHeight(resources, settings, barPx),
            (resources.displayMetrics.heightPixels * 0.34f).toInt(),
        )
    }
    val form = DemoForm(
        context, colors, context.getString(R.string.demo_contact_name), context.getString(R.string.demo_contact_mobile),
        context.getString(R.string.demo_contact_number), context.getString(R.string.save),
    )
    private val dot = DemoDot(context, colors.accent)
    /** Druhy prst (ukazka pinche). */
    private val dot2 = DemoDot(context, colors.accent)
    /** Vychozi (plna) vyska klavesnice ukazky; pinch ji zive meni. */
    private val keyboardBase = keyboard.desiredHeight

    /** Dalsi navrhy, ktere lista ukaze po podrzeni navrhu (ukazka Lista predikci). */
    var moreWords: List<String> = emptyList()

    private var events: List<Event> = emptyList()
    private val pending = ArrayList<Event>()
    private var next = 0
    private var startAt = 0L
    /** Konec prubehu (ms); nastavuje `build`. */
    var endAt = 0L
    private var announced = false
    private var running = false
    private var ready = false

    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f
    private var moveT0 = 0L
    private var moveT1 = 0L
    private var tapAt = -1L
    private var tap2At = -1L
    private var from2X = 0f
    private var from2Y = 0f
    private var to2X = 0f
    private var to2Y = 0f
    private var move2T0 = 0L
    private var move2T1 = 0L

    /** Stranka prave dohrala (dialog rozblika tlacitko dal). */
    var onFinished: (() -> Unit)? = null

    val pages: Int get() = intros.size * 2

    var page = 0
        set(value) {
            field = value.coerceIn(0, pages - 1)
            restart()
        }

    init {
        group.addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (FIELD_DP * d).toInt()))
        group.addView(caption, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (CAPTION_DP * d).toInt()))
        group.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barPx))
        group.addView(keyboard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(intro, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Spodek je pevne dole: pri zmene velikosti klavesnice se meni jen jeji horni okraj (jako na skutecnem telefonu).
        addView(group, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        form.visibility = GONE
        addView(form, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (190f * d).toInt(), Gravity.TOP).also {
            it.setMargins((18f * d).toInt(), (70f * d).toInt(), (18f * d).toInt(), 0)
        })
        addView(dot2, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(dot, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        background = GradientDrawable().apply {
            setColor(this@DemoStageView.colors.bg)
            cornerRadius = 14f * d
        }
    }

    private fun newBar() = SuggestionBar(context, theme, object : SuggestionBar.Callbacks {
        override fun onSuggestionPicked(index: Int, word: String) {}
        override fun onMoreSuggestions(slot: Int): List<String> = moreWords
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
        // Vsechny stranky maji stejnou vysku (podle skutecne klavesnice), aby se okno nehybalo.
        setMeasuredDimension(measuredWidth, ((FIELD_DP + CAPTION_DP) * d).toInt() + barPx + keyboardBase)
    }

    fun restart() {
        main.removeCallbacksAndMessages(null)
        running = false
        ready = false
        announced = false
        next = 0
        tapAt = -1L
        tap2At = -1L
        move2T1 = 0L
        dot.shown = false
        dot.tap = 0f
        dot.held = false
        dot2.shown = false
        dot2.held = false
        setKeyboardScale(1f)
        form.visibility = GONE
        val demo = page / 2
        val animated = page % 2 == 1
        intro.visibility = if (animated) GONE else VISIBLE
        group.visibility = if (animated) VISIBLE else GONE
        dot.visibility = if (animated) VISIBLE else GONE
        dot2.visibility = if (animated) VISIBLE else GONE
        if (!animated) {
            intro.text = ""
            events = emptyList()
            endAt = intros[demo].length * CHAR_MS + 400L
            ready = true
        } else {
            resetStage(demo)
            post {
                pending.clear()
                build(this, demo)
                events = pending.sortedBy { it.at }
                next = 0
                startAt = SystemClock.uptimeMillis()
                ready = true
            }
        }
        startAt = SystemClock.uptimeMillis()
        running = true
        main.post(tick)
    }

    /** Cista scena: nova lista (stary stav se zahodi), puvodni text pole, zadne oznaceni. */
    private fun resetStage(demo: Int) {
        group.removeView(bar)
        bar = newBar()
        group.addView(bar, 2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barPx))
        bar.setSuggestions(listOf("", "", ""))
        keyboard.stopDemos()
        hideDemoMore()
        field.selStart = 0
        field.selEnd = 0
        field.bubble = null
        field.cursor = -1
        field.underStart = 0
        field.underEnd = 0
        field.text = initial(demo)
        caption.text = ""
    }

    private fun frame(t: Long) {
        if (!ready) return
        if (page % 2 == 0) {
            val full = intros[page / 2]
            val n = min(full.length.toLong(), t / CHAR_MS).toInt()
            if (intro.text.length != n) intro.text = full.substring(0, n)
            if (t >= endAt && !announced) {
                announced = true
                onFinished?.invoke()
            }
            return
        }
        while (next < events.size && events[next].at <= t) events[next++].run()
        if (dot.shown) {
            val q = if (t >= moveT1) 1f else if (t <= moveT0) 0f else (t - moveT0).toFloat() / (moveT1 - moveT0)
            val e = q * q * (3f - 2f * q)
            dot.px = fromX + (toX - fromX) * e
            dot.py = fromY + (toY - fromY) * e
            dot.tap = if (tapAt >= 0L && t - tapAt < TAP_MS) (t - tapAt).toFloat() / TAP_MS else 0f
            dot.invalidate()
        }
        if (dot2.shown) {
            if (move2T1 > 0L) {
                val q = if (t >= move2T1) 1f else if (t <= move2T0) 0f else (t - move2T0).toFloat() / (move2T1 - move2T0)
                val e = q * q * (3f - 2f * q)
                dot2.px = from2X + (to2X - from2X) * e
                dot2.py = from2Y + (to2Y - from2Y) * e
            }
            dot2.tap = if (tap2At >= 0L && t - tap2At < TAP_MS) (t - tap2At).toFloat() / TAP_MS else 0f
            dot2.invalidate()
        }
        if (t >= endAt && !announced) {
            announced = true
            onFinished?.invoke()
        }
        if (t >= endAt + LOOP_PAUSE_MS) restart()
    }

    // ------------------------------------------------------------------ nastroje pro skladani ukazek

    /** Udalost v case `t` (ms od zacatku prubehu). */
    fun at(t: Long, run: () -> Unit) {
        pending.add(Event(t, run))
    }

    private fun centerOf(k: KeyboardView.Key): Pair<Float, Float> =
        (keyboard.left + k.vx + k.vw / 2f) to (group.top + keyboard.top + k.y + k.h / 2f)

    /** Klavesa se znakem `c` (pismeno, cislice i carka); null, kdyz na rozlozeni neni. */
    fun keyFor(c: Char): KeyboardView.Key? {
        if (c == ' ') return keyOfKind(KeyboardView.KIND_SPACE)
        val base = KeyboardView.baseCode(c).toChar().lowercaseChar()
        return keyboard.keys.firstOrNull { it.code == base.code && it.kind == KeyboardView.KIND_CHAR }
    }

    /** Klavesa na levem / pravem okraji horni rady (pro ukazku vejiru). */
    fun edgeKey(left: Boolean): KeyboardView.Key? {
        val chars = keyboard.keys.filter { it.kind == KeyboardView.KIND_CHAR }
        val top = chars.minOfOrNull { it.y } ?: return null
        val row = chars.filter { kotlin.math.abs(it.y - top) <= 1f }
        return if (left) row.minByOrNull { it.x } else row.maxByOrNull { it.x }
    }

    /** Stred znaku `i` v otevrenem vejiri (souradnice sceny). */
    fun fanItemPos(i: Int): Pair<Float, Float>? =
        keyboard.demoFanPos(i)?.let { (keyboard.left + it.first) to (group.top + keyboard.top + it.second) }

    fun keyOfKind(kind: Int): KeyboardView.Key? = keyboard.keys.firstOrNull { it.kind == kind }

    fun posOf(k: KeyboardView.Key?): Pair<Float, Float>? = k?.let { centerOf(it) }

    /** Polozka v liste: 0 = plus, 1 az 3 = policka navrhu zleva (podle skutecne listy). */
    fun barPos(slot: Int): Pair<Float, Float> {
        val y = group.top + bar.top + barPx / 2f
        val x = if (slot == 0) bar.plusCenterX() else bar.slotCenterX(slot - 1)
        return (bar.left + x) to y
    }

    fun fieldPos(centerX: Float): Pair<Float, Float> = (field.left + centerX) to (group.top + field.top + field.height / 2f)

    fun centerPos(): Pair<Float, Float> = (width / 2f) to (group.top + keyboard.top + keyboard.desiredHeight / 2f)

    fun formSavePos(): Pair<Float, Float> = (form.left + form.saveCenterX()) to (form.top + form.saveCenterY())

    fun moveDot(to: Pair<Float, Float>, from: Long, ms: Long, jump: Boolean = false) {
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

    fun tapDot(at: Long) {
        tapAt = at
    }

    /** Prst drzi (bez klavesy, nebo pri tazeni). */
    fun holdDot(on: Boolean) {
        dot.held = on
        dot.invalidate()
    }

    /** Druhy prst ukazky: objevi se v bode `start` a od casu `from` dojede za `ms` do `to`. */
    fun moveDot2(start: Pair<Float, Float>, to: Pair<Float, Float>, from: Long, ms: Long) {
        dot2.px = start.first
        dot2.py = start.second
        dot2.shown = true
        from2X = start.first
        from2Y = start.second
        to2X = to.first
        to2Y = to.second
        move2T0 = from
        move2T1 = from + ms
        dot2.invalidate()
    }

    fun hideDot2() {
        dot2.shown = false
        move2T1 = 0L
        dot2.invalidate()
    }

    fun tapDot2(at: Long) {
        tap2At = at
    }

    /** Klavesa se krátce stiskne; `hold` = zustane drzena (uvolni se `release`). */
    fun pressKey(k: KeyboardView.Key?, hold: Boolean = false) {
        keyboard.press(k, true)
        if (hold) holdDot(true) else main.postDelayed({ keyboard.press(k, false) }, KEY_MS)
    }

    /** Natahne klavesu mazani za tecnym prstem (stejne jako na klavesnici). */
    fun stretchDelete(k: KeyboardView.Key?, look: Int, strength: Float) {
        if (k != null) keyboard.demoStretch(k, dot.px - keyboard.left, look, strength)
    }

    fun releaseKey(k: KeyboardView.Key?) {
        holdDot(false)
        keyboard.press(k, false)
    }

    private var moreList: LinearLayout? = null

    /**
     * Nabidka dalsich navrhu nad polickem `slot` (1 az 3), nakreslena primo ve scene pod bodem: skutecne okno
     * listy by bod prekrylo.
     */
    fun showDemoMore(slot: Int) {
        hideDemoMore()
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.background = GradientDrawable().apply {
            cornerRadius = 12f * d
            setColor(theme.background)
            setStroke(d.toInt().coerceAtLeast(1), theme.divider)
        }
        for (word in moreWords) {
            val item = TextView(context)
            item.gravity = Gravity.CENTER
            item.isSingleLine = true
            item.textSize = 17f
            item.setTextColor(theme.barText)
            item.text = word
            col.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (MORE_ROW_DP * d).toInt()))
        }
        val w = maxOf(bar.slotPx(slot - 1), (120f * d).toInt())
        val lp = LayoutParams(w, (MORE_ROW_DP * d).toInt() * moreWords.size)
        lp.leftMargin = (barPos(slot).first - w / 2f).toInt()
        lp.topMargin = moreTop()
        addView(col, indexOfChild(dot2), lp)
        moreList = col
    }

    private fun moreTop(): Int = group.top + bar.top - (4f * d).toInt() - (MORE_ROW_DP * d).toInt() * moreWords.size

    /** Stred polozky `index` otevrene nabidky nad polickem `slot`. */
    fun morePos(slot: Int, index: Int): Pair<Float, Float> {
        val row = (MORE_ROW_DP * d).toInt()
        return barPos(slot).first to (moreTop() + row * index + row / 2f)
    }

    /** Polozka se pri klepnuti rozsviti. */
    fun pickDemoMore(index: Int) {
        moreList?.getChildAt(index)?.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(theme.keyPressed)
        }
    }

    fun hideDemoMore() {
        moreList?.let { removeView(it) }
        moreList = null
    }

    /** Zmeni vysku klavesnice ukazky na `f`-nasobek (skutecne prepocitani klaves); okno ukazky zustava stejne velke. */
    fun setKeyboardScale(f: Float) {
        val h = (keyboardBase * f).toInt().coerceAtLeast(1)
        if (keyboard.desiredHeight == h) return
        keyboard.desiredHeight = h
        keyboard.requestLayout()
    }

    /** Jeden krok pinche: dva prsty ve vzdalenosti `span` (0..1 z pul sirky) a klavesnice v meritku `scale`. */
    fun pinchStep(span: Float, scale: Float, at: Long) {
        setKeyboardScale(scale)
        val y = group.top + keyboard.top + keyboardBase * scale / 2f
        val half = width * 0.40f * span
        moveDot(((width / 2f) - half) to y, at, 1L, jump = true)
        dot2.px = (width / 2f) + half
        dot2.py = y
        dot2.shown = true
        dot.held = true
        dot2.held = true
        dot2.invalidate()
    }

    /** Oba prsty pinche pusti. */
    fun pinchEnd() {
        holdDot(false)
        dot2.held = false
        dot2.invalidate()
    }

    fun showForm(on: Boolean) {
        form.visibility = if (on) VISIBLE else GONE
    }

    companion object {
        private const val FIELD_DP = 70f
        private const val CAPTION_DP = 38f
        private const val CHAR_MS = 22L
        private const val LOOP_PAUSE_MS = 700L
        private const val KEY_MS = 160L
        private const val MORE_ROW_DP = 44f
        private const val TAP_MS = 450L
    }
}

/**
 * Dialog s ukazkami: nahore nazev aktualni ukazky, pod nim prepinac (Ukazka I, II, III), dole Zavrit, Znovu a Pokracovat / Hotovo.
 * `names` a `tabs` maji tolik polozek, kolik ukazek scena obsahuje.
 */
internal fun BaseScreen.showDemoDialog(view: DemoStageView, names: List<Int>, tabs: List<Int>) {
    val holder = LinearLayout(this)
    holder.orientation = LinearLayout.VERTICAL
    holder.setPadding(dp(8f), dp(8f), dp(8f), 0)
    val tabRow = LinearLayout(this)
    val starts = IntArray(names.size + 1) { it * 2 }
    val tabViews = tabs.mapIndexed { i, res ->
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
        .setTitle(names[0])
        .setView(scroll)
        .setPositiveButton(R.string.macro_help_next, null)
        .setNeutralButton(R.string.macro_help_replay, null)
        .setNegativeButton(R.string.macro_help_close, null)
        .show()
    // Zluty obrys okna s ukazkami (stejny jako u kulatych otazniku).
    frameDialog(dialog, HELP_YELLOW)
    val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    val blink = TutorialBlink(next, accent)
    view.onFinished = { blink.start() }
    dialog.setOnDismissListener { blink.stop() }
    fun show(page: Int) {
        blink.stop()
        view.page = page
        val part = page / 2
        dialog.setTitle(names[part])
        next.setText(if (page % 2 == 0) R.string.macro_help_next else R.string.macro_help_finish)
        for ((i, tab) in tabViews.withIndex()) {
            val on = i == part
            tab.background = if (on) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            tab.setTextColor(if (on) onAccent else text)
            tab.isSelected = on
        }
    }
    for ((i, tab) in tabViews.withIndex()) tab.setOnClickListener { show(starts[i]) }
    show(0)
    next.setOnClickListener {
        if (view.page % 2 == 1) dialog.dismiss() else show(view.page + 1)
    }
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
        blink.stop()
        view.restart()
    }
}
