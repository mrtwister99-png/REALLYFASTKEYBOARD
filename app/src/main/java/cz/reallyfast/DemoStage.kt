package cz.reallyfast

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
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
import android.widget.FrameLayout
import android.widget.LinearLayout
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
    private fun rebuild() {
        val w = width - (2f * PAD * d).toInt()
        layout = if (w > 0) StaticLayout.Builder.obtain(text, 0, text.length, textPaint, w).setLineSpacing(0f, 1.05f).build() else null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild()
    }

    fun cursorIndex(): Int = if (cursor !in 0..text.length) text.length else cursor

    /** Vodorovny stred casti textu [from, to) na prvnim radku v souradnicich pole. */
    fun spanCenterX(from: Int, to: Int): Float {
        val l = layout ?: return width / 2f
        return PAD * d + (l.getPrimaryHorizontal(from) + l.getPrimaryHorizontal(to)) / 2f
    }

    /** Stred radku se znakem `index` v miste kurzoru pred nim: x a y v souradnicich pole. */
    fun caretX(index: Int): Float = PAD * d + (layout?.getPrimaryHorizontal(index.coerceIn(0, text.length)) ?: 0f)

    fun caretY(index: Int): Float {
        val l = layout ?: return height / 2f
        val line = l.getLineForOffset(index.coerceIn(0, text.length))
        return 8f * d + (l.getLineTop(line) + l.getLineBottom(line)) / 2f
    }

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
        postInvalidateDelayed(225L)
    }

    private companion object {
        const val TEXT_SP = 15f
        const val PAD = 12f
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

    /** Zaverecny text za ukazkou `outroDemo` (dalsi stranka); null = zadny. */
    var outro: String? = null
    var outroDemo = 0

    private val outroPage: Int get() = if (outro == null) -1 else outroDemo * 2 + 2

    /** Stranka, kterou ukazka `demo` zacina. */
    fun startOf(demo: Int): Int = demo * 2 + (if (outro != null && demo > outroDemo) 1 else 0)

    /** Cislo stranky bez zaverecne (suda = uvod, licha = prubeh). */
    private val pairPage: Int get() = if (outro != null && page > outroPage) page - 1 else page

    val pages: Int get() = intros.size * 2 + (if (outro != null) 1 else 0)

    /** Cislo ukazky, ke ktere stranka patri. */
    val demoIndex: Int get() = if (page == outroPage) outroDemo else min(pairPage / 2, intros.size - 1)

    /** Stranka s animovanym prubehem (ne uvodni ani zaverecny text). */
    val animatedPage: Boolean get() = page != outroPage && pairPage % 2 == 1

    /** Posledni stranka sve ukazky (tlacitko dal ukazky zavre). */
    val lastOfDemo: Boolean get() = if (outro != null && demoIndex == outroDemo) page == outroPage else animatedPage

    private fun pageText(): String = if (page == outroPage) outro.orEmpty() else intros[demoIndex]

    var page = 0
        set(value) {
            field = value.coerceIn(0, pages - 1)
            restart()
        }

    init {
        group.addView(field, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (FIELD_DP * d).toInt()))
        group.addView(caption, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (CAPTION_DP * d).toInt()))
        group.addView(bar, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, barPx))
        group.addView(keyboard, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(intro, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        // Spodek je pevne dole: pri zmene velikosti klavesnice se meni jen jeji horni okraj (jako na skutecnem telefonu).
        addView(group, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        addView(dot2, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(dot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // Lista jako na skutecne klavesnici: stejna tlacitka a volne misto nad prvni radou schovane pod ni.
        keyboard.overflowTop = barPx
        keyboard.onTopGap = { applyTopGap() }
        setBarButtons()
        background = GradientDrawable().apply {
            setColor(this@DemoStageView.colors.bg)
            cornerRadius = 14f * d
        }
    }

    private fun setBarButtons() {
        bar.setClipboardVisible(settings.clipboardEnabled)
        bar.setMicVisible(settings.voiceByButton)
    }

    private fun applyTopGap() {
        val eff = if (bar.visibility == VISIBLE) minOf(keyboard.topGap(), barPx).coerceAtLeast(0) else 0
        keyboard.skipTopPx = eff
        val lp = keyboard.layoutParams as? LinearLayout.LayoutParams ?: return
        if (lp.topMargin != -eff) {
            lp.topMargin = -eff
            keyboard.layoutParams = lp
        } else {
            keyboard.invalidate()
        }
    }

    private var panel: View? = null

    /** Misto textoveho pole a listy ukaze vlastni ovladaci panel (ukazka polohy znaku). */
    fun usePanel(view: View, keepBar: Boolean = false) {
        panel = view
        field.visibility = GONE
        caption.visibility = GONE
        if (!keepBar) bar.visibility = GONE
        group.addView(view, 0, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ((FIELD_DP + CAPTION_DP) * d).toInt() + if (keepBar) 0 else barPx))
        applyTopGap()
    }

    private var over: View? = null

    /** Panel misto klaves (jako na skutecne klavesnici pod listou), jen k divani; null = zpatky klavesy. */
    fun showOver(view: View?) {
        over?.let { removeView(it) }
        over = null
        if (view == null) return
        val glass = object : FrameLayout(context) {
            override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean = true
        }
        glass.descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        glass.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        glass.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // S vlastnim ovladacim panelem lista chybi: prekryvaji se jen klavesy.
        val top = if (panel != null) group.top + keyboard.top else group.top + bar.top + barPx
        addView(glass, indexOfChild(dot2), LayoutParams(LayoutParams.MATCH_PARENT, height - top).also { it.topMargin = top })
        over = glass
    }

    private var ghost: TextView? = null

    /** Text tazeny prstem (vlozeni ze schranky): jede s bodem; null = pustit. */
    fun dragText(text: String?) {
        ghost?.let { removeView(it) }
        ghost = null
        if (text == null) return
        val v = TextView(context)
        v.text = text
        v.textSize = 15f
        v.setTextColor(colors.text)
        v.setPadding((10f * d).toInt(), (6f * d).toInt(), (10f * d).toInt(), (6f * d).toInt())
        v.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(this@DemoStageView.colors.card)
            setStroke((1.5f * d).toInt(), this@DemoStageView.colors.accent)
        }
        v.translationX = dot.px
        v.translationY = dot.py - 48f * d
        addView(v, indexOfChild(dot2), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        ghost = v
    }

    /** Bod v souradnicich klavesnice prepocteny na scenu. */
    fun keyboardPos(x: Float, y: Float): Pair<Float, Float> = (keyboard.left + x) to (group.top + keyboard.top + y)

    /** Stred pohledu (nebo zadany bod v nem) uvnitr sceny, pro bod ukazky. */
    fun posIn(v: View, px: Float = v.width / 2f, py: Float = v.height / 2f): Pair<Float, Float> {
        var x = px
        var y = py
        var cur: View = v
        while (cur !== this) {
            val parent = cur.parent as? View ?: break
            x += cur.left - parent.scrollX
            y += cur.top - parent.scrollY
            cur = parent
        }
        return x to y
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
        showOver(null)
        setKeyboardScale(1f)
        setOneHand(0)
        setKeyboardHidden(false, animate = false)
        keyboard.shiftState = SHIFT_OFF
        val demo = demoIndex
        val animated = animatedPage
        intro.visibility = if (animated) GONE else VISIBLE
        group.visibility = if (animated) VISIBLE else GONE
        dot.visibility = if (animated) VISIBLE else GONE
        dot2.visibility = if (animated) VISIBLE else GONE
        if (!animated) {
            intro.text = ""
            events = emptyList()
            endAt = pageText().length * CHAR_MS + 400L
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
        dragText(null)
        panel?.let { group.removeView(it) }
        panel = null
        field.visibility = VISIBLE
        caption.visibility = VISIBLE
        // Po ukazkach uprav rad a diktovani se klavesnice vrati do bezneho stavu.
        if (keyboard.rowEditMode) {
            keyboard.rowEditMode = false
            keyboard.editOffsets = null
            keyboard.selectedRow = -1
            keyboard.dragRow = -1
            keyboard.rowTip = ""
            keyboard.reloadLayout()
        }
        if (keyboard.dictating) {
            keyboard.dictating = false
            keyboard.voiceLevel = 0f
            keyboard.voiceLabel = ""
            keyboard.voiceModeLabel = ""
        }
        // Po ukazce polohy znaku se klavesnice vrati k ulozenemu nastaveni.
        if (keyboard.lockMarks != 0) {
            keyboard.editLabelLocks = null
            keyboard.editHintLocks = null
            keyboard.lockMarks = 0
            keyboard.hintFocus = false
            keyboard.clearLabelOverride()
            keyboard.clearHintOverride()
            keyboard.applyLocks()
        }
        group.removeView(bar)
        bar = newBar()
        group.addView(bar, 2, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, barPx))
        setBarButtons()
        applyTopGap()
        bar.setSuggestions(listOf("", "", ""))
        keyboard.stopDemos()
        keyboard.clearGhost()
        keyboard.demoFanClose()
        hideDemoMore()
        endFlash()
        hideAnchor()
        field.selStart = 0
        field.selEnd = 0
        field.cursor = -1
        field.underStart = 0
        field.underEnd = 0
        field.text = initial(demo)
        caption.text = ""
    }

    private fun frame(t: Long) {
        if (!ready) return
        if (!animatedPage) {
            val full = pageText()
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
            ghost?.let {
                it.translationX = (dot.px - it.width / 2f).coerceAtLeast(0f)
                it.translationY = dot.py - 48f * d
            }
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
        if (c == ' ') return keyOfKind(KIND_SPACE)
        val base = baseCode(c).toChar().lowercaseChar()
        return keyboard.keys.firstOrNull { it.code == base.code && it.kind == KIND_CHAR }
    }

    /** Klavesa na levem / pravem okraji horni rady (pro ukazku vejiru). */
    fun edgeKey(left: Boolean): KeyboardView.Key? {
        val chars = keyboard.keys.filter { it.kind == KIND_CHAR }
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

    /** Misto za znakem `index` v textovem poli. */
    fun fieldPosAt(index: Int): Pair<Float, Float> = (field.left + field.caretX(index)) to (group.top + field.top + field.caretY(index))

    /** Tlacitko schranky v liste. */
    fun clipPos(): Pair<Float, Float> = (bar.left + bar.clipCenterX()) to (group.top + bar.top + barPx / 2f)

    private var flash: View? = null

    /** Zluty obrys kolem policka `slot` (1 az 3) nekolikrat problikne. */
    fun flashSlot(slot: Int) {
        endFlash()
        val ring = View(context)
        ring.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(0)
            setStroke((2.5f * d).toInt(), HELP_YELLOW)
        }
        val w = bar.slotPx(slot - 1)
        val lp = LayoutParams(w, barPx)
        lp.leftMargin = (barPos(slot).first - w / 2f).toInt()
        lp.topMargin = group.top + bar.top
        addView(ring, indexOfChild(dot2), lp)
        flash = ring
        if (settings.animations) {
            ring.animate().cancel()
            ObjectAnimator.ofFloat(ring, "alpha", 1f, 0.1f).apply {
                duration = 320L
                repeatCount = 5
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }
        // Po dobliknuti obrys zmizi (jinak by po poslednim cyklu zustal viset).
        ring.postDelayed({ if (flash === ring) endFlash() }, if (settings.animations) 320L * 6L + 80L else 1500L)
    }

    private var anchor: View? = null

    /** Kolecko v miste, kde prst zacal tahnout (od nej se meri smer nahoru / dolu). */
    fun showAnchor(at: Pair<Float, Float>) {
        hideAnchor()
        val ring = View(context)
        ring.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0)
            setStroke((2f * d).toInt(), HELP_YELLOW)
        }
        val size = (34f * d).toInt()
        val lp = LayoutParams(size, size)
        lp.leftMargin = (at.first - size / 2f).toInt()
        lp.topMargin = (at.second - size / 2f).toInt()
        addView(ring, indexOfChild(dot2), lp)
        anchor = ring
    }

    fun hideAnchor() {
        anchor?.let { removeView(it) }
        anchor = null
    }

    private fun endFlash() {
        flash?.let { removeView(it) }
        flash = null
    }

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

    /** Klavesa se kratce stiskne; `hold` = zustane drzena (uvolni se `release`). */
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
            setColor(theme.barBackground)
            setStroke(d.toInt().coerceAtLeast(1), theme.divider)
        }
        for (word in moreWords) {
            val item = TextView(context)
            item.gravity = Gravity.CENTER
            item.isSingleLine = true
            item.textSize = 17f
            item.setTextColor(theme.barText)
            item.text = word
            col.addView(item, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (MORE_ROW_DP * d).toInt()))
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

    /** Klavesnice i s listou sjede dolu z ukazky, nebo zase vyjede. */
    fun setKeyboardHidden(on: Boolean, animate: Boolean = true) {
        val y = if (on) (barPx + keyboard.height).toFloat() else 0f
        for (v in arrayOf(bar, keyboard)) {
            v.animate().cancel()
            if (animate) v.animate().translationY(y).setDuration(HIDE_MS).start() else v.translationY = y
        }
    }

    private var strip: OneHandStrip? = null

    /** Jednorucni rezim v ukazce: lista a klavesy u jedne strany (-1 vlevo, 1 vpravo), vedle pruh; 0 = cela sirka. */
    @SuppressLint("RtlHardcoded") // strana displeje, ne smer pisma
    fun setOneHand(side: Int) {
        strip?.let { removeView(it) }
        strip = null
        val own = if (side == 0) LayoutParams.MATCH_PARENT else (width * ONE_HAND_WIDTH).toInt()
        for (v in listOf(bar, keyboard)) {
            val lp = v.layoutParams as? LinearLayout.LayoutParams ?: continue
            lp.width = own
            lp.gravity = if (side > 0) Gravity.RIGHT else Gravity.LEFT
            v.layoutParams = lp
        }
        keyboard.compact = side != 0
        setKeyboardScale(if (side == 0) 1f else ONE_HAND_HEIGHT)
        if (side == 0) return
        val v = OneHandStrip(context)
        v.paintWith(theme)
        v.side = side
        addView(v, indexOfChild(dot2), LayoutParams(width - own, keyboard.desiredHeight, Gravity.BOTTOM or if (side > 0) Gravity.LEFT else Gravity.RIGHT))
        strip = v
    }

    /** Tlacitko v pruhu vedle zmensene klavesnice. */
    fun stripPos(): Pair<Float, Float>? = strip?.let { posIn(it) }

    /** Bod sceny: `x` z cele sirky, `y` z vysky klaves (0 az 1). */
    fun stagePos(x: Float, y: Float): Pair<Float, Float> = (width * x) to (group.top + keyboard.top + keyboard.height * y)

    fun holdDot2(on: Boolean) {
        dot2.held = on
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

    companion object {
        private const val FIELD_DP = 70f
        private const val CAPTION_DP = 38f
        private const val CHAR_MS = 22L
        private const val LOOP_PAUSE_MS = 700L
        private const val KEY_MS = 160L
        private const val MORE_ROW_DP = 44f
        private const val TAP_MS = 450L
        private const val HIDE_MS = 260L
    }
}

/**
 * Ukazky v okne `DemoWindow`: nahore nazev aktualni ukazky, pod nim prepinac (Ukazka I, II, III).
 * `names` ma tolik polozek, kolik ukazek scena obsahuje, `tabs` take (jedina ukazka je bez prepinace). Ukazky v `screens`
 * (cislo ukazky -> kopie obrazovky) maji ze sceny jen uvod, prubeh se hraje na kopii obrazovky.
 */
internal fun BaseScreen.showDemoDialog(view: DemoStageView, names: List<Int>, tabs: List<Int>, screens: Map<Int, ScreenDemoView> = emptyMap()) {
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.addView(view, rowParams())
    for (screen in screens.values) column.addView(screen, rowParams())
    val window = DemoWindow(this, names[0], tabs, column)
    fun current(): ScreenDemoView? = if (view.animatedPage) screens[view.demoIndex] else null
    fun show(page: Int) {
        view.page = page
        val now = current()
        view.visibility = if (now == null) View.VISIBLE else View.GONE
        for (screen in screens.values) {
            screen.visibility = if (screen === now) View.VISIBLE else View.GONE
            if (screen === now) screen.restart() else screen.stop()
        }
        window.show(names[view.demoIndex], view.demoIndex, finish = view.lastOfDemo, replay = true)
    }
    view.onFinished = { window.finished() }
    for (screen in screens.values) screen.onFinished = { window.finished() }
    window.onTab = { show(view.startOf(it)) }
    window.onNext = { if (view.lastOfDemo) window.dismiss() else show(view.page + 1) }
    window.onReplay = { current()?.restart() ?: view.restart() }
    show(0)
}
