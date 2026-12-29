package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Jednorucni rezim: zmensena klavesnice i s listou a panely u jednoho okraje, vedle ni pruh s navratem na celou sirku.

/** Podil sirky a vysky zmensene klavesnice. */
internal const val ONE_HAND_WIDTH = 0.78f
internal const val ONE_HAND_HEIGHT = 0.9f

/** Sirka zmensene klavesnice; na sirku nejvys jako cela klavesnice na vysku (`shortSide` = kratsi strana displeje). */
internal fun oneHandWidth(full: Int, shortSide: Int): Int = min(full * ONE_HAND_WIDTH, max(shortSide.toFloat(), full * 0.45f)).toInt()

/** Meritko obsahu klavesy: mensi z pomeru vysky a sirky proti velikosti z nastaveni, nikdy vetsi nez 1. */
internal fun fitScale(height: Float, naturalHeight: Float, width: Float, naturalWidth: Float): Float {
    if (naturalHeight <= 0f || naturalWidth <= 0f) return 1f
    return min(height / naturalHeight, width / naturalWidth).coerceIn(0.4f, 1f)
}

/** Pozna tah dvema prsty vedle sebe od kraje dovnitr a odlisi ho od pinche. */
internal class SideDrag {
    private var dir = 0
    private var ax = 0f
    private var ay = 0f
    private var bx = 0f
    private var by = 0f
    private var width = 0f
    private var unit = 0f

    /** Jeste muze jit o tah od kraje: pinch pocka. */
    var waiting = false
        private set
    /** Oba prsty uz spolu kus ujely (pusteni klavesy nepotvrdi). */
    var dragged = false
        private set

    fun start(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, unit: Float, on: Boolean) {
        ax = x0
        ay = y0
        bx = x1
        by = y1
        this.width = width
        this.unit = unit
        val lo = min(x0, x1)
        val hi = max(x0, x1)
        dir = when {
            !on || width <= 0f -> 0
            lo <= 0.25f * width && hi <= 0.55f * width -> 1
            hi >= 0.75f * width && lo >= 0.45f * width -> -1
            else -> 0
        }
        waiting = dir != 0
        dragged = false
    }

    /** Pohyb prstu; vraci stranu (1 = vpravo, -1 = vlevo), ke ktere se ma klavesnice prilepit, jinak 0. */
    fun move(x0: Float, y0: Float, x1: Float, y1: Float): Int {
        if (dir == 0) return 0
        val a = (x0 - ax) * dir
        val b = (x1 - bx) * dir
        val slow = min(a, b)
        val fast = max(a, b)
        val rise = abs(y0 - ay + y1 - by) / 2f
        // Prsty proti sobe, jeden stoji, nebo jdou hlavne svisle: tohle tah od kraje neni.
        if (slow < -0.15f * unit || (fast > 0.8f * unit && slow < 0.35f * fast) || (rise > 0.5f * unit && rise > (a + b) / 2f)) {
            dir = 0
            waiting = false
            dragged = false
            return 0
        }
        dragged = slow > 0.6f * unit
        if (slow < 0.25f * width) return 0
        val side = dir
        dir = 0
        waiting = false
        return side
    }
}

/** Pruh vedle zmensene klavesnice: kulate tlacitko se sipkami, ktere klavesnici roztahne zpatky pres celou sirku. */
@SuppressLint("ViewConstructor")
internal class OneHandStrip(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrows = Path()
    /** Pokracovani pozadi klavesnice: lista jednou barvou, pod ni prechod (nebo barva blizsiho okraje). */
    private val ground = Paint()
    private var back = 0
    private var front = 0

    /** Kde je klavesnice (-1 vlevo, 1 vpravo): sipky miri od ni. */
    var side = 1
        set(value) {
            field = value
            buildArrows()
        }

    init {
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        contentDescription = context.getString(R.string.one_hand_full)
    }

    fun paintWith(theme: Theme) {
        back = theme.keySpecial or 0xFF000000.toInt()
        front = theme.text or 0xFF000000.toInt()
        invalidate()
    }

    /** Pozadi pruhu vedle listy vysoke `bar` px a klaves vysokych `keys` px. */
    fun groundWith(theme: Theme, dir: Int, bar: Int, keys: Int) {
        val c1 = theme.background or 0xFF000000.toInt()
        val c2 = if (theme.background2 != 0) theme.background2 or 0xFF000000.toInt() else c1
        // Prechod do stran: pruh vlevo navazuje na levy okraj klavesnice, pruh vpravo na pravy.
        val near = if ((dir == 2) == (side > 0)) c1 else c2
        val top = if (dir == 0) c1 else if (dir == 1) c2 else near
        val bottom = if (dir == 0) c2 else if (dir == 1) c1 else near
        ground.shader = LinearGradient(0f, bar.toFloat(), 0f, bar + max(1f, keys.toFloat()), top, bottom, Shader.TileMode.CLAMP)
        invalidate()
    }

    private fun radius(): Float = min(24f * d, min(width, height) * 0.4f)

    private fun buildArrows() {
        arrows.rewind()
        val r = radius()
        val dir = -side
        for (i in 0..1) {
            val tip = width / 2f + dir * r * (0.05f + 0.4f * i)
            arrows.moveTo(tip - dir * r * 0.32f, height / 2f - r * 0.36f)
            arrows.lineTo(tip, height / 2f)
            arrows.lineTo(tip - dir * r * 0.32f, height / 2f + r * 0.36f)
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = buildArrows()

    override fun onDraw(canvas: Canvas) {
        if (ground.shader != null) canvas.drawPaint(ground)
        paint.style = Paint.Style.FILL
        paint.color = back
        canvas.drawCircle(width / 2f, height / 2f, radius(), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * d
        paint.color = front
        canvas.drawPath(arrows, paint)
    }

    /** Klepnuti jen na tlacitko a tesne kolem nej, at se klavesnice neroztahne omylem. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            val reach = radius() + 10f * d
            if (abs(e.x - width / 2f) > reach || abs(e.y - height / 2f) > reach) return false
        }
        return super.onTouchEvent(e)
    }
}

/** Drzi klavesnici (`body`) u zvolene strany a vedle ni pruh; bez jednorucniho rezimu je `body` pres celou sirku. */
@SuppressLint("ViewConstructor")
internal class OneHandFrame(private val body: View, onFull: () -> Unit) : ViewGroup(body.context) {
    private val strip = OneHandStrip(body.context)

    var side = 0
        set(value) {
            if (field == value) return
            field = value
            strip.visibility = if (value == 0) GONE else VISIBLE
            if (value != 0) strip.side = value
            requestLayout()
        }

    init {
        clipChildren = false
        clipToPadding = false
        strip.visibility = GONE
        strip.setOnClickListener { onFull() }
        addView(strip)
        addView(body)
    }

    fun paintWith(theme: Theme, dir: Int, bar: Int, keys: Int) {
        setBackgroundColor(theme.backgroundBottom)
        strip.paintWith(theme)
        strip.groundWith(theme, dir, bar, keys)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val full = MeasureSpec.getSize(widthMeasureSpec)
        val m = resources.displayMetrics
        val own = if (side == 0) full else oneHandWidth(full, min(m.widthPixels, m.heightPixels))
        body.measure(MeasureSpec.makeMeasureSpec(own, MeasureSpec.EXACTLY), getChildMeasureSpec(heightMeasureSpec, 0, LayoutParams.WRAP_CONTENT))
        if (side != 0) strip.measure(
            MeasureSpec.makeMeasureSpec(full - own, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(body.measuredHeight, MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(full, body.measuredHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val x = if (side > 0) r - l - body.measuredWidth else 0
        body.layout(x, 0, x + body.measuredWidth, body.measuredHeight)
        if (side == 0) return
        val s = if (side > 0) 0 else body.measuredWidth
        strip.layout(s, 0, s + strip.measuredWidth, strip.measuredHeight)
    }
}

/** Prepne jednorucni rezim (-1 vlevo, 1 vpravo, 0 = cela sirka) a ulozi ho; vzhled se zmeni pres `applySettings`. */
internal fun KeyboardService.setOneHand(side: Int) {
    if (settings.oneHandSide == side) return
    vibrate(20)
    val edit = settings.edit()
    edit.put("one_hand", if (side < 0) "left" else if (side > 0) "right" else "off")
    RustBridge.setSettings(edit)
}

/** Srovna pohledy podle nastaveni (po vytvoreni a po kazde zmene nastaveni). */
internal fun KeyboardService.syncOneHand() {
    keyboard?.compact = settings.oneHandSide != 0
    oneHand?.side = settings.oneHandSide
    oneHand?.paintWith(theme, gradDirCode(settings.bgGradDir), if (bar?.visibility == View.VISIBLE) barHeight else 0, keysHeight())
}

/** Ukazka IV v Psani: dva prsty od leveho kraje, psani zmensenou klavesnici, na druhou stranu a zpatky na celou sirku. */
internal fun SwipeActivity.buildOneHand(s: DemoStageView) {
    val gap = 0.16f

    /** Tah dvema prsty od casu `from` k dane strane; vraci cas, kdy klavesnice preskoci. */
    fun drag(from: Long, side: Int): Long {
        val down = from + 900L
        s.at(from) {
            s.caption.text = getString(if (side > 0) R.string.one_hand_demo_right else R.string.one_hand_demo_left)
            val x = if (side > 0) 0.08f else 0.92f
            s.moveDot(s.stagePos(x, 0.4f), from, 700L)
            s.moveDot2(s.stagePos(x + side * gap, 0.55f), s.stagePos(x + side * gap, 0.55f), from, 1L)
        }
        s.at(down) {
            s.holdDot(true)
            s.holdDot2(true)
            val x = if (side > 0) 0.62f else 0.38f
            val x2 = if (side > 0) 0.08f + gap else 0.92f - gap
            s.moveDot(s.stagePos(x, 0.4f), down, 1100L)
            s.moveDot2(s.stagePos(x2, 0.55f), s.stagePos(x + side * gap, 0.55f), down, 1100L)
        }
        s.at(down + 1100L) { s.setOneHand(side) }
        s.at(down + 1600L) {
            s.holdDot(false)
            s.holdDot2(false)
            s.hideDot2()
        }
        return down + 1600L
    }

    s.at(0L) { s.moveDot(s.stagePos(0.08f, 0.4f), 0L, 1L, jump = true) }
    val right = drag(200L, 1)
    s.at(right + 300L) { s.caption.text = getString(R.string.one_hand_demo_same) }
    val word = getString(R.string.one_hand_demo_word)
    val type = right + 900L
    for (i in word.indices) {
        val t = type + i * BAR_LETTER_MS
        s.at(t) { s.posOf(s.keyFor(word[i]))?.let { s.moveDot(it, t, BAR_LETTER_MS * 6 / 10) } }
        s.at(t + BAR_LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(word[i]))
            s.field.text = word.substring(0, i + 1)
            s.bar.setSuggestions(RustBridge.suggest(s.field.text.substringAfterLast(' '), word.substringBefore(' '), false))
        }
    }
    val left = drag(type + word.length * BAR_LETTER_MS + 1200L, -1)
    val tap = left + 2200L
    s.at(tap - 1300L) {
        s.caption.text = getString(R.string.one_hand_demo_full)
        s.stripPos()?.let { s.moveDot(it, tap - 1300L, 1000L) }
    }
    s.at(tap) { s.tapDot(tap) }
    s.at(tap + 250L) { s.setOneHand(0) }
    s.endAt = tap + 2600L
}
