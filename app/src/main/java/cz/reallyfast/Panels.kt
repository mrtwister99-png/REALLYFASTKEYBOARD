package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max

private fun View.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

private fun rounded(color: Int, radius: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

/** Pruhledne pozadi, ktere se pri dotyku jemne zvyrazni (zaoblena "pilulka"). */
private fun pressable(color: Int, radius: Float): Drawable =
    RippleDrawable(ColorStateList.valueOf(color), null, rounded(0xFFFFFFFF.toInt(), radius))

/** Plynule zobrazeni panelu: prolnuti + kratky posun zdola. Respektuje vypnute animace. */
internal fun View.reveal() {
    animate().cancel()
    if (!RustBridge.settings.animations) {
        alpha = 1f
        translationY = 0f
        return
    }
    alpha = 0f
    translationY = 10f * resources.displayMetrics.density
    animate().alpha(1f).translationY(0f).setDuration(150).start()
}

/** Jednoducha carova ikona kreslena na Canvas (zadne bitmapy, zadne zavislosti na fontu). */
@SuppressLint("ViewConstructor")
class IconView(context: Context, private val icon: Int) : View(context) {
    companion object {
        const val CLIPBOARD = 0
        const val SEARCH = 1
        const val CLOSE = 2
        const val TRASH = 3
        const val PIN = 4
        const val BACKSPACE = 5
        const val PLUS = 6
        const val MIC = 7
    }

    private var tintFilter = android.graphics.PorterDuffColorFilter(0xFFFFFFFF.toInt(), android.graphics.PorterDuff.Mode.SRC_IN)

    var color: Int = 0xFFFFFFFF.toInt()
        set(value) {
            field = value
            tintFilter = android.graphics.PorterDuffColorFilter(value, android.graphics.PorterDuff.Mode.SRC_IN)
            invalidate()
        }
    var filled = false
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    // Schranka a mikrofon jsou obrazky (bile carove ikony); barvi se podle motivu. Nacte se jednou, onDraw nealokuje.
    private val source: android.graphics.Bitmap? = when (icon) {
        CLIPBOARD -> decodeIcon(R.drawable.ic_bar_schranka)
        MIC -> decodeIcon(R.drawable.ic_bar_mikrofon)
        else -> null
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private fun decodeIcon(id: Int): android.graphics.Bitmap? = try {
        android.graphics.BitmapFactory.decodeResource(resources, id)
    } catch (_: Throwable) {
        null
    }

    // Obrazek se jednou zmensi presne na velikost ikony (po pulkach, aby linky nebyly zkreslene) a kresli se 1:1 na cele pixely.
    private var scaledBmp: android.graphics.Bitmap? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val src = source
        scaledBmp = if (src != null && w > 0 && h > 0) scaleIcon(src, (minOf(w, h) * 0.8f).toInt().coerceAtLeast(8)) else null
    }

    private fun scaleIcon(src: android.graphics.Bitmap, target: Int): android.graphics.Bitmap {
        var b = src
        while (b.width / 2 >= target) b = android.graphics.Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        return if (b.width == target) b else android.graphics.Bitmap.createScaledBitmap(b, target, target, true)
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = scaledBmp
        if (bmp != null) {
            bitmapPaint.colorFilter = tintFilter
            canvas.drawBitmap(bmp, ((width - bmp.width) / 2).toFloat(), ((height - bmp.height) / 2).toFloat(), bitmapPaint)
            return
        }
        val cx = width / 2f
        val cy = height / 2f
        val s = minOf(width, height) * 0.2f
        paint.color = color
        paint.strokeWidth = 1.7f * resources.displayMetrics.density
        paint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        path.reset()
        when (icon) {
            CLIPBOARD -> {
                rect.set(cx - s * 0.85f, cy - s * 0.9f, cx + s * 0.85f, cy + s * 1.1f)
                canvas.drawRoundRect(rect, s * 0.25f, s * 0.25f, paint)
                rect.set(cx - s * 0.4f, cy - s * 1.2f, cx + s * 0.4f, cy - s * 0.65f)
                canvas.drawRoundRect(rect, s * 0.15f, s * 0.15f, paint)
                canvas.drawLine(cx - s * 0.4f, cy + s * 0.05f, cx + s * 0.4f, cy + s * 0.05f, paint)
                canvas.drawLine(cx - s * 0.4f, cy + s * 0.55f, cx + s * 0.4f, cy + s * 0.55f, paint)
            }
            SEARCH -> {
                canvas.drawCircle(cx - s * 0.2f, cy - s * 0.2f, s * 0.7f, paint)
                canvas.drawLine(cx + s * 0.35f, cy + s * 0.35f, cx + s, cy + s, paint)
            }
            CLOSE -> {
                canvas.drawLine(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f, paint)
                canvas.drawLine(cx + s * 0.7f, cy - s * 0.7f, cx - s * 0.7f, cy + s * 0.7f, paint)
            }
            PLUS -> {
                canvas.drawLine(cx - s * 0.8f, cy, cx + s * 0.8f, cy, paint)
                canvas.drawLine(cx, cy - s * 0.8f, cx, cy + s * 0.8f, paint)
            }
            TRASH -> {
                canvas.drawLine(cx - s, cy - s * 0.7f, cx + s, cy - s * 0.7f, paint)
                canvas.drawLine(cx - s * 0.35f, cy - s * 1.05f, cx + s * 0.35f, cy - s * 1.05f, paint)
                path.moveTo(cx - s * 0.75f, cy - s * 0.7f)
                path.lineTo(cx - s * 0.6f, cy + s * 1.05f)
                path.lineTo(cx + s * 0.6f, cy + s * 1.05f)
                path.lineTo(cx + s * 0.75f, cy - s * 0.7f)
                canvas.drawPath(path, paint)
            }
            PIN -> {
                path.moveTo(cx - s * 0.55f, cy - s)
                path.lineTo(cx + s * 0.55f, cy - s)
                path.lineTo(cx + s * 0.4f, cy - s * 0.1f)
                path.lineTo(cx + s * 0.85f, cy + s * 0.35f)
                path.lineTo(cx - s * 0.85f, cy + s * 0.35f)
                path.lineTo(cx - s * 0.4f, cy - s * 0.1f)
                path.close()
                canvas.drawPath(path, paint)
                canvas.drawLine(cx, cy + s * 0.35f, cx, cy + s * 1.15f, paint)
            }
            MIC -> {
                // Mikrofon: kapsle, oblouk pod ni a nozicka.
                rect.set(cx - s * 0.5f, cy - s * 1.15f, cx + s * 0.5f, cy + s * 0.35f)
                canvas.drawRoundRect(rect, s * 0.5f, s * 0.5f, paint)
                rect.set(cx - s * 0.95f, cy - s * 0.55f, cx + s * 0.95f, cy + s * 0.85f)
                canvas.drawArc(rect, 0f, 180f, false, paint)
                canvas.drawLine(cx, cy + s * 0.85f, cx, cy + s * 1.2f, paint)
                canvas.drawLine(cx - s * 0.45f, cy + s * 1.2f, cx + s * 0.45f, cy + s * 1.2f, paint)
            }
            BACKSPACE -> {
                path.moveTo(cx - s * 1.3f, cy)
                path.lineTo(cx - s * 0.5f, cy - s * 0.8f)
                path.lineTo(cx + s * 1.1f, cy - s * 0.8f)
                path.lineTo(cx + s * 1.1f, cy + s * 0.8f)
                path.lineTo(cx - s * 0.5f, cy + s * 0.8f)
                path.close()
                path.moveTo(cx - s * 0.1f, cy - s * 0.35f)
                path.lineTo(cx + s * 0.6f, cy + s * 0.35f)
                path.moveTo(cx + s * 0.6f, cy - s * 0.35f)
                path.lineTo(cx - s * 0.1f, cy + s * 0.35f)
                canvas.drawPath(path, paint)
            }
        }
    }
}

/** Dlouhe slovo v policku: pomalu se posouva tam a zpet (s pauzami na koncich), aby bylo videt cele. */
internal class SlowScroll(private val tv: TextView) {
    private var anim: android.animation.ValueAnimator? = null

    /** Vola se po zmene textu (a po rozmeru): rozhodne, jestli se slovo vejde, a pripadne rozbehne posun. */
    fun update() {
        stop()
        val density = tv.resources.displayMetrics.density
        val avail = tv.width - tv.paddingLeft - tv.paddingRight
        val over = tv.paint.measureText(tv.text.toString()) - avail
        if (avail <= 0 || over <= 1f) {
            tv.setHorizontallyScrolling(false)
            tv.ellipsize = TextUtils.TruncateAt.MIDDLE
            tv.gravity = Gravity.CENTER
            return
        }
        tv.ellipsize = null
        tv.setHorizontallyScrolling(true)
        tv.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        val distance = over.toInt() + 1
        val a = android.animation.ValueAnimator.ofInt(0, distance)
        // Pomalu (asi 24 dp za vterinu), na obou koncich chvili pocka.
        a.duration = (distance / (SPEED_DP * density) * 1000f / 0.7f).toLong().coerceAtLeast(1500L)
        a.repeatMode = android.animation.ValueAnimator.REVERSE
        a.repeatCount = android.animation.ValueAnimator.INFINITE
        a.interpolator = android.animation.TimeInterpolator { x -> ((x - 0.15f) / 0.7f).coerceIn(0f, 1f) }
        a.addUpdateListener { tv.scrollTo(it.animatedValue as Int, 0) }
        anim = a
        a.start()
    }

    fun stop() {
        anim?.cancel()
        anim = null
        tv.scrollTo(0, 0)
    }

    private companion object {
        const val SPEED_DP = 24f
    }
}

/**
 * Horni lista: 3 navrhy + tlacitko schranky. V rezimu hledani emoji zobrazuje dotaz a vysledky.
 */
@SuppressLint("ViewConstructor")
class SuggestionBar(context: Context, private var theme: Theme, private val callbacks: Callbacks) : FrameLayout(context) {
    interface Callbacks {
        fun onSuggestionPicked(index: Int, word: String)
        /** Podrzeni navrhu ve slotu `slot` (0-2): jeho dvojice dalsich slov (nejvyse 2), ktera se ukazou nad nim. */
        fun onMoreSuggestions(slot: Int): List<String>
        /** Podoby slova ve slotu s diakritikou pro vejir; prazdne = misto vejire se ukazou dalsi slova. */
        fun onSuggestionVariants(slot: Int): List<String>
        fun onVariantPicked(slot: Int, word: String)
        fun onClipboardClicked()
        /** Klepnuti na vlozeni polozky z podrzene schranky. */
        fun onClipPaste(text: String)
        /** Chytra akce k zkopirovanemu textu (ulozit telefon do kontaktu, sdilet odkaz, napsat e-mail). */
        fun onClipAction(text: String)
        /** Klepnuti na vysledek vypoctu uprostred listy (samostatna akce, ne slovni navrh). */
        fun onCalcPicked()
        /** Ikona vedle vysledku: zkopiruje ho do schranky. */
        fun onCalcCopy()
        fun onVoiceClicked()
        /** Podrzeni mikrofonu: rekni povel a vyber, co udela. */
        fun onVoiceLearn()
        fun onAddWordClicked()
        fun onSearchResultPicked(emoji: String)
        fun onSearchClosed()
    }

    companion object {
        /** Index predavany pri vyberu slova z podrzeneho navrhu (mimo tri sloty). */
        const val MORE_INDEX = 3
        private const val PASTE_ICON = "\uD83D\uDCCB"
    }

    private val normalRow = LinearLayout(context)
    private val searchRow = LinearLayout(context)
    private val slots = ArrayList<TextView>(3)
    private val scrollers = ArrayList<SlowScroll>(3)
    private val moreScrollers = ArrayList<SlowScroll>()
    private val dividers = ArrayList<View>(2)
    private val clipButton = IconView(context, IconView.CLIPBOARD)
    private val micButton = IconView(context, IconView.MIC)
    private val addButton = CrossFxView(context, false)
    private val queryView = TextView(context)
    private val resultsRow = LinearLayout(context)
    private val closeButton = CrossFxView(context, true)
    private var words: List<String> = emptyList()
    private var highlighted = -1
    /** Prave zkopirovany text nabizeny k vlozeni (null = zadny); ukazuje se uprostred listy. */
    private var offer: String? = null
    /** Zobrazeny stavovy text (null = normalni navrhy); pri zmene motivu se vykresli znovu. */
    private var status: String? = null

    /** Plus po klepnuti: zvetsi se, otoci, vyplni (zelene zespoda, zlute obrys shora) a dootoci na cerveny krizek; pak se vrati. */
    fun spinPlus() {
        if (addButton.busy || hiding) return
        addButton.play(keep = false)
    }

    init {
        normalRow.orientation = LinearLayout.HORIZONTAL
        normalRow.gravity = Gravity.CENTER_VERTICAL
        addButton.contentDescription = context.getString(R.string.add_word)
        addButton.setOnClickListener { callbacks.onAddWordClicked() }
        normalRow.addView(addButton, LinearLayout.LayoutParams(dp(44f), LayoutParams.MATCH_PARENT))
        for (i in 0 until 3) {
            val tv = TextView(context).apply {
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.MIDDLE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(dp(6f), 0, dp(6f), 0)
                isClickable = true
                setOnClickListener {
                    val w = words.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: return@setOnClickListener
                    if (calcShown && i == 1) callbacks.onCalcCopy()
                    else if (calcShown) callbacks.onCalcPicked()
                    else if (offerShown && (i == 1 || (i == 0 && phoneOffer))) callbacks.onClipPaste(words[1])
                    else if (offerActionShown && i == 2) callbacks.onClipAction(words[1])
                    else callbacks.onSuggestionPicked(i, w)
                }
                setOnLongClickListener {
                    if (status != null || words.getOrNull(i) == null) return@setOnLongClickListener false
                    val variants = if (offerShown || calcShown) emptyList() else callbacks.onSuggestionVariants(i)
                    if (variants.isEmpty()) showMore(this, callbacks.onMoreSuggestions(i)) else showFan(this, i, variants)
                    true
                }
                setOnTouchListener { v, e -> fanTouch(v, e) }
            }
            slots.add(tv)
            scrollers.add(SlowScroll(tv))
            val slp = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            slp.setMargins(dp(3f), dp(5f), dp(3f), dp(5f))
            normalRow.addView(tv, slp)
            if (i < 2) {
                val d = View(context)
                dividers.add(d)
                normalRow.addView(d, LinearLayout.LayoutParams(dp(1f), dp(18f)))
            }
        }
        clipButton.contentDescription = context.getString(R.string.clipboard)
        clipButton.setOnClickListener { callbacks.onClipboardClicked() }
        clipButton.setOnLongClickListener {
            showPinned()
            true
        }
        normalRow.addView(clipButton, LinearLayout.LayoutParams(dp(48f), LayoutParams.MATCH_PARENT))
        micButton.contentDescription = context.getString(R.string.voice_start)
        micButton.setOnClickListener { callbacks.onVoiceClicked() }
        micButton.setOnLongClickListener {
            callbacks.onVoiceLearn()
            true
        }
        normalRow.addView(micButton, LinearLayout.LayoutParams(dp(40f), LayoutParams.MATCH_PARENT))

        searchRow.orientation = LinearLayout.HORIZONTAL
        searchRow.gravity = Gravity.CENTER_VERTICAL
        searchRow.visibility = GONE
        closeButton.contentDescription = context.getString(R.string.close)
        closeButton.setOnClickListener { callbacks.onSearchClosed() }
        searchRow.addView(closeButton, LinearLayout.LayoutParams(dp(44f), LayoutParams.MATCH_PARENT))
        queryView.isSingleLine = true
        queryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        queryView.gravity = Gravity.CENTER_VERTICAL
        queryView.setPadding(dp(4f), 0, dp(10f), 0)
        searchRow.addView(queryView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        val scroll = HorizontalScrollView(context)
        scroll.isHorizontalScrollBarEnabled = false
        resultsRow.orientation = LinearLayout.HORIZONTAL
        scroll.addView(resultsRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        searchRow.addView(scroll, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        addView(normalRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(searchRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        applyTheme(theme)
    }

    fun applyTheme(t: Theme) {
        theme = t
        setBackgroundColor(t.background)
        for (d in dividers) d.setBackgroundColor(t.divider)
        for (tv in slots) tv.background = pressable(t.keyPressed, dp(10f).toFloat())
        clipButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        micButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        addButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        closeButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        // Schranka ma tenke linky: bila (na svetle liste tmava), aby ladila s mikrofonem.
        clipButton.color = if (Theme.luminance(t.background) < 0.5f) 0xFFFFFFFF.toInt() else 0xFF111113.toInt()
        micButton.color = t.barDim
        addButton.color = t.barDim
        closeButton.color = t.barDim
        queryView.setTextColor(t.barText)
        status?.let { setStatus(it) } ?: setSuggestions(words, highlighted)
    }

    private var morePopup: android.widget.PopupWindow? = null

    fun hideMore() {
        for (s in moreScrollers) s.stop()
        moreScrollers.clear()
        morePopup?.dismiss()
        morePopup = null
        fanSlot = -1
        fanViews = emptyList()
        fanWords = emptyList()
    }

    // Vejir podob slova: vodorovna rada nad listou. Prst, ktery slovo drzi, na podobu sklouzne a pusti;
    // pusteni bez pohybu necha vejir otevreny na klepnuti.
    private var fanSlot = -1
    private var fanViews: List<TextView> = emptyList()
    private var fanWords: List<String> = emptyList()
    private var fanLeft = 0
    private var fanItemWidth = 1
    private var fanSelected = -1
    private var fingerX = 0f
    private var fingerY = 0f
    private var downX = 0f
    private var downY = 0f
    private var slid = false

    private fun showFan(anchor: View, slot: Int, list: List<String>) {
        hideMore()
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        val itemW = minOf(dp(100f), (this.width - dp(16f)) / list.size)
        val h = dp(48f)
        val views = list.map { w ->
            TextView(context).apply {
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.MIDDLE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setPadding(dp(4f), 0, dp(4f), 0)
                setTextColor(theme.barText)
                text = w
                background = pressable(theme.keyPressed, dp(10f).toFloat())
                setOnClickListener {
                    hideMore()
                    callbacks.onVariantPicked(slot, w)
                }
                row.addView(this, LinearLayout.LayoutParams(itemW, h))
                // Dlouhe slovo se v uzke bunce vejiru pomalu posouva, aby bylo videt cele.
                val scroller = SlowScroll(this)
                moreScrollers.add(scroller)
                post { scroller.update() }
            }
        }
        val width = itemW * list.size
        // Nad drzenym slovem, ale cely v sirce listy.
        val left = (anchor.left + anchor.width / 2 - width / 2).coerceIn(dp(8f), maxOf(dp(8f), this.width - dp(8f) - width))
        val pw = android.widget.PopupWindow(row, width, h, false)
        pw.isOutsideTouchable = true
        pw.elevation = dp(8f).toFloat()
        pw.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dp(12f).toFloat()
            setColor(theme.background)
            setStroke(dp(1f), theme.divider)
        })
        try {
            pw.showAsDropDown(anchor, left - anchor.left, -(anchor.height + h + dp(4f)))
        } catch (_: Throwable) {
            return // okno nejde zobrazit (napr. klavesnice se zrovna zavira)
        }
        morePopup = pw
        fanSlot = slot
        fanViews = views
        fanWords = list
        fanLeft = left
        fanItemWidth = itemW
        fanSelected = -1
        slid = false
        downX = fingerX
        downY = fingerY
    }

    /** Dotyk na slotu: dokud je vejir otevreny, tah vybira podobu a pusteni ji potvrdi. */
    private fun fanTouch(slot: View, e: MotionEvent): Boolean {
        fingerX = e.x
        fingerY = e.y
        if (e.actionMasked == MotionEvent.ACTION_DOWN || fanSlot < 0 || slots.getOrNull(fanSlot) !== slot) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.x - downX) > dp(10f) || abs(e.y - downY) > dp(10f)) slid = true
                // Stazeni prstu hluboko pod listu vyber zrusi.
                fanSelected = if (slid && e.y < slot.height + dp(40f)) {
                    ((slot.left + e.x - fanLeft) / fanItemWidth).toInt().coerceIn(0, fanViews.size - 1)
                } else -1
                for ((i, v) in fanViews.withIndex()) {
                    v.isPressed = i == fanSelected
                    v.setTextColor(if (i == fanSelected) theme.barAccent else theme.barText)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                slot.isPressed = false
                if (e.actionMasked == MotionEvent.ACTION_CANCEL) {
                    hideMore()
                } else if (slid) {
                    val index = fanSlot
                    val word = fanWords.getOrNull(fanSelected)
                    hideMore()
                    if (word != null) callbacks.onVariantPicked(index, word)
                }
            }
        }
        return true
    }

    /** Dalsi navrhy se po podrzeni ukazou svisle nad slotem; klepnuti na slovo ho vybere, klepnuti mimo zavre. */
    private fun showMore(anchor: View, list: List<String>) =
        showList(anchor, list, 2, 17f, false) { callbacks.onSuggestionPicked(MORE_INDEX, it) }

    /** Po podrzeni schranky: pripnute polozky (az 100) v rolovaci nabidce nad listou; klepnuti vlozi text. */
    private fun showPinned() {
        val pinned = RustBridge.clipList().filter { it.pinned }.map { it.text }
        if (pinned.isEmpty()) {
            Toast.makeText(context, R.string.clip_pinned_empty, Toast.LENGTH_SHORT).show()
            return
        }
        showList(clipButton, pinned, 6, 15f, true) { callbacks.onClipPaste(it) }
    }

    /**
     * Svisla nabidka nad `anchor`: `maxRows` radku, vic polozek se rolu je. `wide` = pres celou sirku listy.
     * Pozicovano vuci kotvici (ne vuci obrazovce), protoze okno klavesnice nezacina na vrcholu obrazovky.
     */
    private fun showList(anchor: View, list: List<String>, maxRows: Int, textSp: Float, wide: Boolean, onPick: (String) -> Unit) {
        hideMore()
        if (list.isEmpty()) return
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        for (w in list) {
            val tv = TextView(context).apply {
                gravity = if (wide) Gravity.CENTER_VERTICAL else Gravity.CENTER
                isSingleLine = true
                ellipsize = if (wide) TextUtils.TruncateAt.END else TextUtils.TruncateAt.MIDDLE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                setPadding(dp(14f), 0, dp(14f), 0)
                setTextColor(theme.barText)
                text = w
                background = pressable(theme.keyPressed, dp(10f).toFloat())
                setOnClickListener {
                    hideMore()
                    onPick(w)
                }
            }
            col.addView(tv, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(44f)))
            // Dlouhe slovo v uzke nabidce se pomalu posouva, aby bylo videt cele.
            if (!wide) {
                val scroller = SlowScroll(tv)
                moreScrollers.add(scroller)
                tv.post { scroller.update() }
            }
        }
        val rows = minOf(list.size, maxRows)
        val h = dp(44f) * rows
        val barW = this.width
        val wPx = if (wide) barW - dp(16f) else maxOf(anchor.width, dp(120f))
        val content: View = if (list.size > maxRows) {
            ScrollView(context).also { it.addView(col, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)) }
        } else col
        val pw = android.widget.PopupWindow(content, wPx, h, false)
        pw.isOutsideTouchable = true
        pw.elevation = dp(8f).toFloat()
        pw.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dp(12f).toFloat()
            setColor(theme.background)
            setStroke(dp(1f), theme.divider)
        })
        try {
            // Dolni okraj okna lezi 4 dp nad hornim okrajem kotvy, tedy primo nad ni.
            val x = if (wide) {
                // zarovnat na levy okraj listy (+ 8 dp), kotva (tlacitko schranky) je vpravo
                val loc = IntArray(2)
                val barLoc = IntArray(2)
                anchor.getLocationInWindow(loc)
                this.getLocationInWindow(barLoc)
                dp(8f) - (loc[0] - barLoc[0])
            } else (anchor.width - wPx) / 2
            pw.showAsDropDown(anchor, x, -(anchor.height + h + dp(4f)))
            morePopup = pw
        } catch (_: Throwable) {
            // okno nejde zobrazit (napr. klavesnice se zrovna zavira)
        }
    }

    override fun onDetachedFromWindow() {
        hideMore()
        super.onDetachedFromWindow()
    }

    /** Stavovy text pres celou sirku mezi tlacitky + a schranka; `setSuggestions` vrati normalni stav. */
    fun setStatus(text: String) {
        hideMore()
        status = text
        words = emptyList()
        highlighted = -1
        slots[0].visibility = GONE
        slots[2].visibility = GONE
        for (d in dividers) d.visibility = GONE
        offerShown = false
        offerActionShown = false
        calcShown = false
        slots[1].setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        slotWidth(slots[1], false)
        val tv = slots[1]
        tv.ellipsize = TextUtils.TruncateAt.END
        tv.text = text
        tv.alpha = 1f
        tv.isClickable = false
        tv.setTextColor(theme.barAccent)
        for (i in 0 until 3) slots[i].post { scrollers[i].update() }
        tv.contentDescription = text
    }

    private var offerShown = false
    /** Nabizeny text je citlivy: v liste se ukaze zamek s teckami misto obsahu. */
    private var offerSensitive = false
    private var offerMasked = false
    /** Zkopirovane telefonni cislo: vlevo male tlacitko vlozeni, uprostred cele cislo, vpravo Do kontaktu. */
    private var phoneOffer = false

    /** Podrzeni navrhu ve slote `i` (0 az 2), jako kdyby ho uzivatel podrzel; pro ukazky. */
    fun longPressSlot(i: Int) {
        slots[i].performLongClick()
    }

    /** Vodorovny stred policka listy (0 az 2) a tlacitka plus, v souradnicich listy; pro ukazky. */
    fun slotCenterX(i: Int): Float = slots[i].let { it.left + it.width / 2f }
    fun slotPx(i: Int): Int = slots[i].width
    fun plusCenterX(): Float = addButton.left + addButton.width / 2f
    private var offerActionShown = false
    private var calc: String? = null
    private var calcShown = false

    /** Uzke policko (jen ikona), nebo obycejne se stejnym dilem sirky. */
    private fun slotWidth(tv: TextView, narrow: Boolean) {
        val lp = tv.layoutParams as LinearLayout.LayoutParams
        val width = if (narrow) dp(52f) else 0
        val weight = if (narrow) 0f else 1f
        if (lp.width == width && lp.weight == weight) return
        lp.width = width
        lp.weight = weight
        tv.layoutParams = lp
    }

    /** Ikona kopirovani (dva listy) jako obsah policka, v barve textu listy. */
    /** Ikona vlozeni: stejny obrazek jako tlacitko schranky v liste, v barve textu listy. */
    private fun pasteIcon(): CharSequence {
        val icon = context.getDrawable(R.drawable.ic_bar_schranka)!!.mutate()
        icon.setTint(theme.barText)
        icon.setBounds(0, 0, dp(24f), dp(24f))
        return android.text.SpannableString(" ").apply {
            val align = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) android.text.style.ImageSpan.ALIGN_CENTER else android.text.style.ImageSpan.ALIGN_BASELINE
            setSpan(android.text.style.ImageSpan(icon, align), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun copyIcon(): CharSequence {
        val icon = context.getDrawable(R.drawable.ic_copy)!!.mutate()
        icon.setTint(theme.barText)
        icon.setBounds(0, 0, dp(22f), dp(22f))
        return android.text.SpannableString(" ").apply {
            val align = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) android.text.style.ImageSpan.ALIGN_CENTER else android.text.style.ImageSpan.ALIGN_BASELINE
            setSpan(android.text.style.ImageSpan(icon, align), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Vysledek vypoctu pro nasledujici zobrazeni navrhu (uprostred listy); `null` = zadny. */
    fun setCalc(result: String?) {
        calc = result
    }

    /** Cela otazka k chytre akci (pro odečitače obrazovky). */
    private fun clipQuestion(text: String): String = context.getString(when (ClipOffer.kind(text)) {
        ClipOffer.Kind.PHONE -> R.string.clip_q_phone
        ClipOffer.Kind.LINK -> R.string.clip_q_link
        else -> R.string.clip_q_email
    })

    /** Nabidne zkopirovany text (stitek s popisem); `null` nabidku zrusi. Prekresli se pri dalsim `setSuggestions`. */
    fun setOffer(text: String?, sensitive: Boolean = false) {
        offer = text
        offerSensitive = sensitive && text != null
    }

    /** Zobrazi az 3 navrhy; `highlight` = index zvyrazneneho (accent barva), -1 = zadny. S nabidkou schranky je uprostred ona. */
    fun setSuggestions(list: List<String>, highlight: Int = -1) {
        hideMore()
        status = null
        // Nabidka plati jen pro nasledujici zobrazeni navrhu (swipe a dalsi stavy ji nepouziji).
        val sum = calc
        calc = null
        calcShown = sum != null
        // Vypocet ma prednost pred nabidkou schranky.
        val clip = if (sum != null) null else offer
        offer = null
        offerShown = clip != null
        offerMasked = clip != null && offerSensitive
        offerSensitive = false
        val action = if (clip != null && !offerMasked) when (ClipOffer.kind(clip)) {
            ClipOffer.Kind.PHONE -> context.getString(R.string.clip_act_phone)
            ClipOffer.Kind.LINK -> context.getString(R.string.clip_act_link)
            ClipOffer.Kind.EMAIL -> context.getString(R.string.clip_act_email)
            else -> null
        } else null
        offerActionShown = action != null
        val phone = clip != null && !offerMasked && ClipOffer.kind(clip) == ClipOffer.Kind.PHONE
        phoneOffer = phone
        // Pri vypoctu zadne navrhy slov: jen ikona kopirovani a vysledek.
        words = if (sum != null) listOf("", sum, "= $sum")
        else if (clip != null) listOf(if (phone) PASTE_ICON else list.getOrNull(0) ?: "", clip, action ?: list.getOrNull(1) ?: "") else list
        highlighted = if (sum != null) 2 else if (clip != null) 1 else highlight
        for (d in dividers) d.visibility = VISIBLE
        // U vypoctu zustanou jen dve policka (ikona a vysledek).
        val pair = sum != null
        if (pair) dividers.getOrNull(0)?.visibility = GONE
        for (i in 0 until 3) {
            val tv = slots[i]
            tv.visibility = if (pair && i == 0) GONE else VISIBLE
            // Pri vypoctu je kopirovani v uzke bunce vlevo a vysledek ma zbytek sirky; u cisla je v uzke bunci vlozeni.
            slotWidth(tv, (sum != null && i == 1) || (phone && i == 0))
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (phone && i == 0) 22f else if (phone && i == 1) 18f else if (sum != null && i == 2) 20f else 16f)
            tv.ellipsize = TextUtils.TruncateAt.MIDDLE
            val w = words.getOrNull(i)?.takeIf { it.isNotEmpty() || offerShown && i == 1 }
            val shownText = if (offerShown && i == 1 && w != null) (if (offerMasked) "🔒 " + "•".repeat(minOf(w.length, 10)) else ClipOffer.label(w)) else w
            val copy = sum != null && i == 1
            val changed = copy || (shownText ?: "") != tv.text.toString()
            tv.text = if (copy) copyIcon() else if (phone && i == 0) pasteIcon() else shownText ?: ""
            if (changed && w != null && RustBridge.settings.animations) {
                tv.animate().cancel()
                tv.alpha = 0.3f
                tv.animate().alpha(1f).setDuration(110).start()
            } else if (changed) {
                tv.alpha = 1f
            }
            tv.isClickable = w != null
            tv.setTextColor(if (i == highlighted || offerActionShown && i == 2) theme.barAccent else theme.barText)
            tv.contentDescription = if (copy) context.getString(R.string.calc_copy_cd, sum)
            else if (offerActionShown && i == 2) clipQuestion(words[1])
            else if (phone && i <= 1) context.getString(R.string.clip_paste_cd, words[1]) else shownText
        }
        for (i in 0 until 3) slots[i].post { scrollers[i].update() }
    }

    /** Slova prave zobrazena v liste (bez stavoveho textu). */
    val shownWords: List<String> get() = if (status == null && !offerShown && !calcShown) words else emptyList()

    fun setClipboardVisible(visible: Boolean) {
        clipButton.visibility = if (visible) VISIBLE else GONE
    }

    fun setMicVisible(visible: Boolean) {
        micButton.visibility = if (visible) VISIBLE else GONE
    }

    fun showSearch(query: String, results: List<String>, hint: String = context.getString(R.string.emoji_search_hint)) {
        if (hiding) {
            // Rezim se otevrel znovu, nez dobehla animace odchodu: krizek zustane.
            hiding = false
            closeButton.setCross()
        } else if (searchRow.visibility != VISIBLE) {
            confirmedClose = false
            closeButton.play(keep = true)
        }
        normalRow.visibility = GONE
        searchRow.visibility = VISIBLE
        queryView.text = if (query.isEmpty()) hint else "$query▏"
        queryView.setTextColor(if (query.isEmpty()) theme.barDim else theme.barText)
        resultsRow.removeAllViews()
        for (e in results) {
            val tv = TextView(context).apply {
                text = e
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTextColor(theme.barText)
                background = pressable(theme.keyPressed, dp(10f).toFloat())
                setOnClickListener { callbacks.onSearchResultPicked(e) }
            }
            resultsRow.addView(tv, LinearLayout.LayoutParams(dp(46f), LayoutParams.MATCH_PARENT))
        }
    }

    /** Je v liste videt pole hledani / opravy (s krizkem)? */
    val searchShown: Boolean get() = searchRow.visibility == VISIBLE

    /** Pole hledani / pridani slova se zavira kvuli potvrzenemu slovu (krizek se otoci, vyplni a srovna na plus). */
    private var confirmedClose = false
    private var hiding = false

    fun markConfirmed() {
        confirmedClose = true
    }

    fun hideSearch() {
        if (searchRow.visibility != VISIBLE || hiding) return
        val confirmed = confirmedClose
        confirmedClose = false
        hiding = true
        if (confirmed) {
            closeButton.playConfirm { finishHide(false) }
        } else {
            // Odchod bez potvrzeni: krizek se vcucne do sebe a novy plus se narodi.
            closeButton.suckIn { finishHide(true) }
        }
    }

    private fun finishHide(born: Boolean) {
        if (!hiding) return
        hiding = false
        searchRow.visibility = GONE
        normalRow.visibility = VISIBLE
        closeButton.setCross()
        if (born) addButton.bornAgain() else addButton.setIdle()
    }
}

/** Mrizka emoji kreslena na Canvas; rolovani zajistuje rodicovsky ScrollView. */
@SuppressLint("ViewConstructor")
class EmojiGrid(context: Context) : View(context) {
    var onPick: ((String) -> Unit)? = null
    var items: List<String> = emptyList()
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }
    var textColor: Int = 0xFFFFFFFF.toInt()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var cols = 8
    private var cell = 1f
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        cols = max(6, w / dp(46f))
        cell = w / cols.toFloat()
        val rows = (items.size + cols - 1) / cols
        setMeasuredDimension(w, max(dp(48f), (rows * cell).toInt()))
    }

    override fun onDraw(canvas: Canvas) {
        paint.textSize = cell * 0.58f
        paint.color = textColor
        val dy = -(paint.ascent() + paint.descent()) / 2f
        for (i in items.indices) {
            val e = items[i]
            val cx = (i % cols + 0.5f) * cell
            val cy = (i / cols + 0.5f) * cell
            canvas.drawText(e, cx, cy + dy, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // jen vyber bunky, zadna samostatna akce kliknuti
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
            }
            MotionEvent.ACTION_UP -> if (abs(e.x - downX) < slop && abs(e.y - downY) < slop) {
                val index = (e.y / cell).toInt() * cols + (e.x / cell).toInt().coerceIn(0, cols - 1)
                items.getOrNull(index)?.let { onPick?.invoke(it) }
            }
        }
        return true
    }
}

/** Panel emoji: kategorie (nedavne, smajlici, zvirata, jidlo, aktivity, symboly) + hledani. */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
class EmojiPanel(context: Context, private val theme: Theme, private val callbacks: Callbacks) : LinearLayout(context) {
    interface Callbacks {
        fun onEmojiPicked(emoji: String)
        fun onEmojiSearch()
        fun onPanelBack()
        fun onPanelBackspace()
    }

    private val tabs = ArrayList<TextView>(6)
    private val grid = EmojiGrid(context)
    private val scroll = ScrollView(context)
    private val empty = TextView(context)
    private var category = 1

    init {
        orientation = VERTICAL
        setBackgroundColor(theme.background)
        val header = LinearLayout(context)
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val back = TextView(context).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            contentDescription = context.getString(R.string.back_to_keyboard)
            setOnClickListener { callbacks.onPanelBack() }
        }
        header.addView(back, LayoutParams(dp(52f), LayoutParams.MATCH_PARENT))
        val icons = listOf("🕘", "😀", "🐶", "🍎", "⚽", "❤️")
        val names = context.resources.getStringArray(R.array.emoji_categories)
        for (i in icons.indices) {
            val tv = TextView(context).apply {
                text = icons[i]
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                contentDescription = names.getOrNull(i)
                setOnClickListener { select(i) }
            }
            tabs.add(tv)
            header.addView(tv, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        val search = IconView(context, IconView.SEARCH).apply {
            color = theme.text
            contentDescription = context.getString(R.string.emoji_search)
            setOnClickListener { callbacks.onEmojiSearch() }
        }
        header.addView(search, LayoutParams(dp(44f), LayoutParams.MATCH_PARENT))
        val del = IconView(context, IconView.BACKSPACE).apply {
            color = theme.text
            contentDescription = context.getString(R.string.delete)
            setOnClickListener { callbacks.onPanelBackspace() }
        }
        header.addView(del, LayoutParams(dp(48f), LayoutParams.MATCH_PARENT))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(44f)))

        grid.textColor = theme.text
        grid.onPick = { callbacks.onEmojiPicked(it) }
        scroll.addView(grid, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val body = FrameLayout(context)
        body.addView(scroll, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        empty.text = context.getString(R.string.emoji_recent_empty)
        empty.gravity = Gravity.CENTER
        empty.setTextColor(theme.textDim)
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        body.addView(empty, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    /** Otevre panel: nedavne emoji, pokud nejake jsou, jinak smajliky. */
    fun open() {
        select(if (RustBridge.emojiCategory(0).isEmpty()) 1 else 0)
    }

    private fun select(cat: Int) {
        category = cat
        for ((i, t) in tabs.withIndex()) {
            t.background = if (i == cat) rounded(theme.key, dp(12f).toFloat()) else null
            t.alpha = if (i == cat) 1f else 0.6f
        }
        val list = RustBridge.emojiCategory(cat)
        grid.items = list
        empty.visibility = if (list.isEmpty()) VISIBLE else GONE
        scroll.scrollTo(0, 0)
    }
}

/** Panel schranky: historie az 100 polozek, pripnuti, smazani polozky, smazani vseho. */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
class ClipboardPanel(context: Context, private val theme: Theme, private val callbacks: Callbacks) : LinearLayout(context) {
    interface Callbacks {
        fun onClipPaste(text: String)
        fun onPanelBack()
    }

    private val list = LinearLayout(context)
    private val empty = TextView(context)
    /** Zalozky nahore: Posledni, Pripnute, Odkazy, E-maily, Telefony, Cisla (bez prazdnych). */
    private val tabs = LinearLayout(context)
    private var tab = TAB_RECENT

    init {
        orientation = VERTICAL
        setBackgroundColor(theme.background)
        val header = LinearLayout(context)
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val back = TextView(context).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            contentDescription = context.getString(R.string.back_to_keyboard)
            setOnClickListener { callbacks.onPanelBack() }
        }
        header.addView(back, LayoutParams(dp(52f), LayoutParams.MATCH_PARENT))
        tabs.orientation = HORIZONTAL
        tabs.gravity = Gravity.CENTER_VERTICAL
        val tabScroll = HorizontalScrollView(context)
        tabScroll.isHorizontalScrollBarEnabled = false
        tabScroll.addView(tabs, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        header.addView(tabScroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        val clear = TextView(context).apply {
            text = context.getString(R.string.clear_all)
            setTextColor(theme.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(dp(14f), 0, dp(14f), 0)
            setOnClickListener {
                RustBridge.clipClear()
                refresh()
            }
        }
        header.addView(clear, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(44f)))

        list.orientation = VERTICAL
        list.setPadding(dp(8f), 0, dp(8f), dp(8f))
        val scroll = ScrollView(context)
        scroll.addView(list, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val body = FrameLayout(context)
        body.addView(scroll, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        empty.text = context.getString(R.string.clipboard_empty)
        empty.gravity = Gravity.CENTER
        empty.setTextColor(theme.textDim)
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        empty.setPadding(dp(24f), 0, dp(24f), 0)
        body.addView(empty, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun belongs(tabId: Int, item: RustBridge.ClipItem, kind: ClipOffer.Kind): Boolean = when (tabId) {
        TAB_PINNED -> item.pinned
        TAB_LINKS -> kind == ClipOffer.Kind.LINK
        TAB_EMAILS -> kind == ClipOffer.Kind.EMAIL
        TAB_PHONES -> kind == ClipOffer.Kind.PHONE
        TAB_NUMBERS -> kind == ClipOffer.Kind.NUMBER
        else -> true
    }

    /** Prekresli zalozky: vybrana je zvyraznena, prazdne (krome Posledni) se neukazuji. */
    private fun buildTabs(all: List<RustBridge.ClipItem>, kinds: List<ClipOffer.Kind>) {
        tabs.removeAllViews()
        val names = intArrayOf(R.string.clip_tab_recent, R.string.clip_tab_pinned, R.string.clip_tab_links, R.string.clip_tab_emails, R.string.clip_tab_phones, R.string.clip_tab_numbers)
        if (tab != TAB_RECENT && all.indices.none { belongs(tab, all[it], kinds[it]) }) tab = TAB_RECENT
        for (id in names.indices) {
            val count = all.indices.count { belongs(id, all[it], kinds[it]) }
            if (id != TAB_RECENT && count == 0) continue
            val on = id == tab
            val tv = TextView(context).apply {
                text = if (id == TAB_RECENT) context.getString(names[id]) else context.getString(names[id]) + " " + count
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
                setPadding(dp(12f), 0, dp(12f), 0)
                setTextColor(if (on) theme.accent else theme.textDim)
                background = if (on) rounded(theme.key, dp(14f).toFloat()) else null
                setOnClickListener {
                    tab = id
                    refresh()
                }
            }
            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f))
            lp.rightMargin = dp(4f)
            tabs.addView(tv, lp)
        }
    }

    fun refresh() {
        val all = RustBridge.clipList()
        val kinds = all.map { ClipOffer.kind(it.text) }
        buildTabs(all, kinds)
        val items = all.filterIndexed { i, it -> belongs(tab, it, kinds[i]) }
        list.removeAllViews()
        empty.visibility = if (items.isEmpty()) VISIBLE else GONE
        for (item in items) {
            val row = LinearLayout(context)
            row.orientation = HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = rounded(theme.key, dp(14f).toFloat())
            val text = TextView(context).apply {
                this.text = item.text
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(theme.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(14f), dp(10f), dp(6f), dp(10f))
                setOnClickListener { callbacks.onClipPaste(item.text) }
            }
            row.addView(text, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            val pin = IconView(context, IconView.PIN).apply {
                color = if (item.pinned) theme.accent else theme.textDim
                filled = item.pinned
                contentDescription = context.getString(if (item.pinned) R.string.unpin else R.string.pin)
                setOnClickListener {
                    if (!RustBridge.clipPin(item.id, !item.pinned)) {
                        Toast.makeText(context, R.string.clip_pin_full, Toast.LENGTH_SHORT).show()
                    }
                    refresh()
                }
            }
            row.addView(pin, LayoutParams(dp(44f), dp(48f)))
            val del = IconView(context, IconView.TRASH).apply {
                color = theme.textDim
                contentDescription = context.getString(R.string.delete)
                setOnClickListener {
                    RustBridge.clipDelete(item.id)
                    refresh()
                }
            }
            row.addView(del, LayoutParams(dp(44f), dp(48f)))
            val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(6f)
            list.addView(row, lp)
        }
    }

    private companion object {
        const val TAB_RECENT = 0
        const val TAB_PINNED = 1
        const val TAB_LINKS = 2
        const val TAB_EMAILS = 3
        const val TAB_PHONES = 4
        const val TAB_NUMBERS = 5
    }
}

/**
 * Novy hlasovy povel z klavesnice: to, co uzivatel rekl (`phrase`), je spoustec; tady si vybere, co povel udela:
 * vlozi makro, nebo vlozi polozku ze schranky. Ulozi se jako povel s akci "text".
 */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
class CommandPanel(context: Context, private val theme: Theme, private val phrase: String, private val callbacks: Callbacks) : LinearLayout(context) {
    interface Callbacks {
        fun onPanelBack()
        fun onCommandSaved(ok: Boolean)
    }

    private val body = LinearLayout(context)

    init {
        orientation = VERTICAL
        setBackgroundColor(theme.background)
        val header = LinearLayout(context)
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val back = TextView(context).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            contentDescription = context.getString(R.string.back_to_keyboard)
            setOnClickListener { callbacks.onPanelBack() }
        }
        header.addView(back, LayoutParams(dp(52f), LayoutParams.MATCH_PARENT))
        val title = TextView(context).apply {
            text = context.getString(R.string.voice_learn_title, phrase)
            setTextColor(theme.textDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER_VERTICAL
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        header.addView(title, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(44f)))
        body.orientation = VERTICAL
        body.setPadding(dp(8f), 0, dp(8f), dp(8f))
        val scroll = ScrollView(context)
        scroll.addView(body, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        showChoices()
    }

    private fun row(text: String, onClick: () -> Unit) {
        val tv = TextView(context).apply {
            this.text = text
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            background = rounded(theme.key, dp(14f).toFloat())
            setOnClickListener { onClick() }
        }
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6f)
        body.addView(tv, lp)
    }

    private fun note(text: String) {
        val tv = TextView(context).apply {
            this.text = text
            setTextColor(theme.textDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
        }
        body.addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun save(text: String, action: String = "text") {
        callbacks.onCommandSaved(RustBridge.saveVoiceCommand(0, phrase, action, text))
    }

    private fun showChoices() {
        body.removeAllViews()
        row(context.getString(R.string.voice_learn_macro)) { showMacros() }
        row(context.getString(R.string.voice_learn_clip)) { showClips() }
        row(context.getString(R.string.voice_learn_classic)) { showClassic() }
    }

    /** Klasicke povely (smazat slovo, novy radek ...): stejne akce jako v Hlas -> Povely. */
    private fun showClassic() {
        body.removeAllViews()
        val actions = listOf("delete_word", "delete_last", "newline", "enter", "stop")
        val names = intArrayOf(R.string.voice_action_delete_word, R.string.voice_action_delete_last, R.string.voice_action_newline, R.string.voice_action_enter, R.string.voice_action_stop)
        for (i in actions.indices) row(context.getString(names[i])) { save("", actions[i]) }
    }

    private fun showMacros() {
        body.removeAllViews()
        val macros = RustBridge.macros()
        if (macros.isEmpty()) note(context.getString(R.string.voice_learn_macro_empty))
        for (m in macros) row(m.name + "  \u00b7  " + m.text.replace('\n', ' ')) { save(m.text) }
    }

    private fun showClips() {
        body.removeAllViews()
        val items = RustBridge.clipList()
        if (items.isEmpty()) note(context.getString(R.string.voice_learn_clip_empty))
        for (c in items) row(c.text) { save(c.text) }
    }
}
