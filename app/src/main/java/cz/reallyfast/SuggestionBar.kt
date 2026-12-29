package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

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
@SuppressLint("ViewConstructor", "ClickableViewAccessibility") // tah vejirem; klepnuti a podrzeni maji vlastni posluchace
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
        /** Text ze schranky k pretazeni prstem do textu (null = schranka je prazdna). */
        fun onClipDragText(): String? = null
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

    /** Ghost mode: plus se pretvaruje na G a po jeho konci zpatky. */
    fun setGhost(on: Boolean) {
        if (addButton.ghost == on) return
        addButton.setGhost(on, animate = isShown && RustBridge.settings.animations)
        addButton.contentDescription = context.getString(if (on) R.string.ghost_label else R.string.add_word)
    }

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
            // Bez pripnutych se hlaska ukaze az po pusteni, aby nerusila podrzeni pred tazenim.
            if (RustBridge.clipList().any { it.pinned }) showPinned() else pinnedHintPending = true
            true
        }
        clipButton.setOnTouchListener { v, e -> clipTouch(v, e) }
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
        setBackgroundColor(t.barBackground)
        for (d in dividers) d.setBackgroundColor(t.divider)
        for (tv in slots) tv.background = pressable(t.keyPressed, dp(10f).toFloat())
        clipButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        micButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        addButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        closeButton.background = pressable(t.keyPressed, dp(10f).toFloat())
        // Vsechny tri ikony listy maji stejnou barvu.
        clipButton.color = t.barText
        micButton.color = t.barText
        addButton.color = t.barText
        closeButton.color = t.barDim
        queryView.setTextColor(t.barText)
        status?.let { setStatus(it) } ?: setSuggestions(words, highlighted)
    }

    private var clipDownX = 0f
    private var clipDownY = 0f
    private var clipDragged = false
    private var pinnedHintPending = false

    /** Schranka v liste: podrzet a tahnout nahoru pretahne zkopirovany text prstem na misto, kam patri. */
    private fun clipTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clipDownX = e.x
                clipDownY = e.y
                clipDragged = false
                pinnedHintPending = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (clipDragged) return true
                val dx = e.x - clipDownX
                val dy = e.y - clipDownY
                if (-dy > dp(10f) && -dy > abs(dx)) {
                    clipDragged = true
                    v.cancelLongPress()
                    v.isPressed = false
                    pinnedHintPending = false
                    hideMore()
                    startClipDrag(v)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (clipDragged) return true
                if (pinnedHintPending && e.actionMasked == MotionEvent.ACTION_UP) showPinned()
                pinnedHintPending = false
            }
        }
        return false
    }

    private fun startClipDrag(anchor: View) {
        val text = callbacks.onClipDragText()
        if (text.isNullOrEmpty()) {
            context.notice(R.string.clip_drag_empty)
            return
        }
        try {
            val flags = DRAG_FLAG_GLOBAL or DRAG_FLAG_OPAQUE
            anchor.startDragAndDrop(android.content.ClipData.newPlainText("", text), ClipShadow(anchor), null, flags)
        } catch (_: Throwable) {
            // tazeni nejde spustit (napr. okno se zrovna zavira)
        }
    }

    /** Co jede pod prstem pri pretahovani: kolecko s ikonou schranky, stred presne na prstu. */
    private inner class ClipShadow(anchor: View) : DragShadowBuilder(anchor) {
        private val size = dp(56f)
        private val iconSize = dp(40f)
        private val circle = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val icon = IconView(context, IconView.CLIPBOARD).apply {
            color = clipButton.color
            val spec = MeasureSpec.makeMeasureSpec(iconSize, MeasureSpec.EXACTLY)
            measure(spec, spec)
            layout(0, 0, iconSize, iconSize)
        }

        override fun onProvideShadowMetrics(outShadowSize: android.graphics.Point, outShadowTouchPoint: android.graphics.Point) {
            outShadowSize.set(size, size)
            outShadowTouchPoint.set(size / 2, size / 2)
        }

        override fun onDrawShadow(canvas: android.graphics.Canvas) {
            circle.color = theme.barBackground or 0xFF000000.toInt()
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, circle)
            val off = (size - iconSize) / 2f
            canvas.translate(off, off)
            icon.draw(canvas)
        }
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
        val pw = barPopup(row, width, h)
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
            context.notice(R.string.clip_pinned_empty)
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
        val pw = barPopup(content, wPx, h)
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

    /** Prazdne okno nad listou ve vzhledu listy; zavre ho klepnuti vedle. */
    private fun barPopup(content: View, w: Int, h: Int): android.widget.PopupWindow {
        val pw = android.widget.PopupWindow(content, w, h, false)
        pw.isOutsideTouchable = true
        pw.elevation = dp(8f).toFloat()
        pw.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dp(12f).toFloat()
            setColor(theme.barBackground)
            setStroke(dp(1f), theme.divider)
        })
        return pw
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
        wideOffer = false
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

    /** Vodorovny stred policka listy (0 az 2) a tlacitka plus, v souradnicich listy; pro ukazky. */
    fun slotCenterX(i: Int): Float = slots[i].let { it.left + it.width / 2f }
    fun slotPx(i: Int): Int = slots[i].width
    fun clipCenterX(): Float = clipButton.left + clipButton.width / 2f
    fun plusCenterX(): Float = addButton.left + addButton.width / 2f
    private var offerActionShown = false
    private var calc: String? = null
    private var calcShown = false

    /** Odkaz a e-mail maji listu pro sebe: vlevo text pres vsechno volne misto, vpravo akce tak siroka, jak potrebuje. */
    private var wideOffer = false

    /** Uzke policko (jen ikona), policko podle textu (`wrap`), nebo obycejne se stejnym dilem sirky. */
    private fun slotWidth(tv: TextView, narrow: Boolean, wrap: Boolean = false) {
        val lp = tv.layoutParams as LinearLayout.LayoutParams
        val width = if (narrow) dp(52f) else if (wrap) LinearLayout.LayoutParams.WRAP_CONTENT else 0
        val weight = if (narrow || wrap) 0f else 1f
        if (lp.width == width && lp.weight == weight) return
        lp.width = width
        lp.weight = weight
        tv.layoutParams = lp
    }

    /** Zmensi pismo nabidky (nejvys na 11 sp), aby byl odkaz nebo e-mail videt cely; delsi se pomalu posouva. */
    private fun fitOffer(tv: TextView) {
        val room = tv.width - tv.paddingLeft - tv.paddingRight
        if (room <= 0) return
        var size = 16f
        while (size > 11f && tv.paint.measureText(tv.text.toString()) > room) {
            size -= 1f
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        }
    }

    /** Ikona vlozeni: stejny obrazek jako tlacitko schranky v liste. */
    private fun pasteIcon(): CharSequence = barIcon(R.drawable.ic_bar_schranka, 24f)

    /** Ikona kopirovani (dva listy). */
    private fun copyIcon(): CharSequence = barIcon(R.drawable.ic_copy, 22f)

    /** Ikona `res` jako obsah policka, v barve textu listy. */
    private fun barIcon(res: Int, sizeDp: Float): CharSequence {
        val icon = context.getDrawable(res)!!.mutate()
        icon.setTint(theme.barText)
        icon.setBounds(0, 0, dp(sizeDp), dp(sizeDp))
        return android.text.SpannableString(" ").apply {
            val align = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) android.text.style.ImageSpan.ALIGN_CENTER else android.text.style.ImageSpan.ALIGN_BASELINE
            setSpan(android.text.style.ImageSpan(icon, align), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Vysledek vypoctu pro nasledujici zobrazeni navrhu (uprostred listy); `null` = zadny. */
    fun setCalc(result: String?) {
        calc = result
    }

    /** Cela otazka k chytre akci (pro odecitace obrazovky). */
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
        val wide = action != null && !phone
        wideOffer = wide
        // Pri vypoctu zadne navrhy slov: jen ikona kopirovani a vysledek.
        words = if (sum != null) listOf("", sum, "= $sum")
        else if (clip != null) listOf(if (phone) PASTE_ICON else if (wide) "" else list.getOrNull(0) ?: "", clip, action ?: list.getOrNull(1) ?: "") else list
        highlighted = if (sum != null) 2 else if (clip != null) 1 else highlight
        for (d in dividers) d.visibility = VISIBLE
        // U vypoctu, odkazu a e-mailu zustanou jen dve policka.
        val pair = sum != null || wide
        if (pair) dividers.getOrNull(0)?.visibility = GONE
        for (i in 0 until 3) {
            val tv = slots[i]
            tv.visibility = if (pair && i == 0) GONE else VISIBLE
            // Pri vypoctu je kopirovani v uzke bunce vlevo a vysledek ma zbytek sirky; u cisla je v uzke bunci vlozeni.
            slotWidth(tv, (sum != null && i == 1) || (phone && i == 0), wrap = wide && i == 2)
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
        for (i in 0 until 3) slots[i].post {
            if (wideOffer && i == 1) fitOffer(slots[1])
            scrollers[i].update()
        }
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

    /** Vysledek hledani na `index`-tem miste (cil bodu v ukazce). */
    internal fun resultView(index: Int): View? = resultsRow.getChildAt(index)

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
