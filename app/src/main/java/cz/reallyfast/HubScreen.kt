package cz.reallyfast

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min
import kotlin.random.Random

/** Zalozka, na ktere se ma obrazovka otevrit. */
internal const val EXTRA_TAB = "tab"

/** Zalozka, ze ktere se prislo: vyber se z ni po otevreni obrazovky prepne. */
private const val EXTRA_FROM = "from_tab"

/** Kdy prepnuti zacalo (`uptimeMillis`): vyber a otazniky na nove obrazovce na nej navazou. */
private const val EXTRA_SINCE = "since"

/** Jak dlouho odjizdi a prijizdi jedna karta a rozestup mezi kartami: prijezd je znatelne pomalejsi nez odjezd. */
private const val LEAVE_MS = 260L
private const val LEAVE_STEP_MS = 40L
private const val ENTER_MS = 900L
private const val ENTER_STEP_MS = 90L

/** Prvni vstup: hlavicka shora a zkusebni pole zdola, karty az po nich. */
private const val ARRIVE_WAIT_MS = 120L
private const val ARRIVE_MS = 520L
private const val ARRIVE_LEAD_MS = 460L

/** Zpet: hlavicka a spodek vyrazi chvili po kartach. */
private const val DEPART_LEAD_MS = 180L
private const val DEPART_MS = 300L

/**
 * Rozcestnik s nadpisem, zalozkami a zkusebnim polem ukotvenym dole (tam se otevre prava klavesnice,
 * takze je kazda zmena hned videt). Obsah zalozky se sklada az pri jejim otevreni.
 */
abstract class HubScreen : SettingsScreen() {
    /** Nadpis, zalozky a ktere z nich maji vlastni obrazovku (slovnik, makra...). */
    internal abstract val hub: Hub

    protected abstract fun buildTab(tab: Int, box: LinearLayout)

    /** Ukazka k zalozce (kulate "?" v nadpisu); null = zadna. */
    protected open fun helpFor(tab: Int): (() -> Unit)? = null

    /** Pohled, ktery u zalozky `dockTab` stoji dole misto zkusebniho pole; null = zadny. */
    protected open fun makeDock(): View? = null

    protected open val dockTab: Int = -1

    protected var tab = 0
        private set
    private lateinit var content: LinearLayout
    private lateinit var scroll: TabScroll
    private lateinit var head: HubHead
    private lateinit var root: LinearLayout
    private lateinit var test: EditText

    /** Co prave stoji dole: zkusebni pole, nebo pohled zalozky. */
    private lateinit var bottom: View
    private var dock: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val h = hub
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        head = hubHead(root, h, { i -> pickTab(h, i) }) { helpFor(tab)?.invoke() }

        scroll = TabScroll(this)
        scroll.onSide = { head.step(tab, it) }
        content = contentColumn()
        content.setPadding(dp(16f), dp(4f), dp(16f), dp(24f))
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        test = testField(root)
        bottom = test
        dock = makeDock()?.also {
            it.visibility = View.GONE
            root.addView(it, rowParams())
        }
        setContentView(root)

        val wanted = savedInstanceState?.getInt(EXTRA_TAB) ?: intent?.getIntExtra(EXTRA_TAB, 0) ?: 0
        val first = wanted.coerceIn(0, h.tabs.size - 1)
        if (h.screens[first] != null) {
            openHubTab(h, first)
            return
        }
        if (savedInstanceState == null) head.start(cameFrom(), cameSince())
        showTab(first)
        if (savedInstanceState == null) {
            // Dokud karty prijizdeji, posuvnik u kraje se neukazuje.
            if (canSlide()) {
                scroll.isVerticalScrollBarEnabled = false
                scroll.postDelayed({ scroll.isVerticalScrollBarEnabled = true }, ARRIVE_LEAD_MS + ENTER_MS)
            }
            arrive(root, head, bottom, content)
        }
    }

    /** Zpet: karty odjedou do stran, hlavicka nahoru, spodek dolu a az potom se obrazovka zavre. */
    override fun onBackRequested(): Boolean = depart(head, bottom, content)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_TAB, tab)
    }

    /** Prepnuti zalozky: v oblastech s vlastnimi obrazovkami karty nejdriv odjedou a nove pak prijedou. */
    private fun pickTab(h: Hub, i: Int) {
        if (h.screens[i] != null) {
            leaveTo(h, i, tab, content)
            return
        }
        if (i == tab || !canSlide()) {
            showTab(i)
            return
        }
        tabLeaving = true
        currentBubble?.hide(immediate = true)
        val old = bottom
        val swap = bottomFor(i) !== old
        if (swap) {
            closeIme()
            goTo(old, fallBelow(), 0L)
        }
        content.postDelayed({
            tabLeaving = false
            if (!isFinishing && !isDestroyed) {
                old.translationY = 0f
                showTab(i)
                if (swap) riseBottom()
                slideIn(content)
            }
        }, slideOut(content).coerceAtLeast(if (swap) LEAVE_MS else 0L))
    }

    private fun bottomFor(i: Int): View = dock?.takeIf { i == dockTab } ?: test

    /** Nove vlozeny spodek vyjede zespoda. */
    private fun riseBottom() {
        val v = bottom
        root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                root.viewTreeObserver.removeOnPreDrawListener(this)
                comeFrom(v, (root.height - v.top).toFloat(), 0L)
                return true
            }
        })
    }

    protected fun showTab(i: Int) {
        currentBubble?.hide(immediate = true)
        tab = i
        bottom = bottomFor(i)
        for (v in listOfNotNull(test, dock)) v.visibility = if (v === bottom) View.VISIBLE else View.GONE
        resetRows()
        content.removeAllViews()
        buildTab(i, content)
        head.show(i)
        scroll.scrollTo(0, 0)
    }
}

/** Nadpis rozcestniku, zalozky v liste s kourem a otazniky; `show` prepne vyber i otazniky na danou zalozku. */
internal class HubHead(
    val top: View,
    val bar: StateBar,
    private val dots: List<Pair<Int, HelpDot>>,
    private val count: Int,
    private val pick: (Int) -> Unit,
) {
    /** Tah do strany: sousedni zalozka, za krajnimi uz nic neni. */
    fun step(from: Int, by: Int) {
        val to = from + by
        if (to in 0 until count) pick(to)
    }

    private var pending = false
    private var since = 0L

    /** Obrazovka se otevrela prepnutim ze zalozky `from` v case `since`: prvni `show` v te animaci pokracuje. */
    fun start(from: Int, since: Long) {
        if (from < 0) return
        bar.select(from)
        light(from)
        this.since = since
        pending = true
    }

    fun show(tab: Int) {
        if (pending) carryOn(tab) else switch(tab)
        pending = false
    }

    /** Pred prvnim snimkem (kdy uz je lista rozmerena), at vyber ani na chvili neskoci zpatky. */
    private fun carryOn(tab: Int) {
        bar.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                bar.viewTreeObserver.removeOnPreDrawListener(this)
                switch(tab)
                val ran = SystemClock.uptimeMillis() - since
                bar.resume(ran)
                for ((_, dot) in dots) dot.resume(ran)
                return true
            }
        })
    }

    /** Prepne jen vyber a svetla otazniku. */
    fun switch(tab: Int) {
        bar.select(tab)
        light(tab)
    }

    private fun light(tab: Int) {
        for ((own, dot) in dots) dot.lit = own == tab
    }
}

/** Postavi hlavicku do `root`. `onHelp` se vola jen u sviticiho otazniku, zhasnuty prepne na svou zalozku. */
internal fun SettingsScreen.hubHead(root: LinearLayout, hub: Hub, onPick: (Int) -> Unit, onHelp: () -> Unit): HubHead {
    val head = LinearLayout(this)
    head.orientation = LinearLayout.VERTICAL
    head.setPadding(dp(16f), dp(14f), dp(16f), 0)
    val titleRow = title(head, getString(hub.titleRes)).parent as LinearLayout
    titleRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    // Vic otazniku vedle sebe stoji tesne u sebe; pri rozsviceni kousek presahnou sve misto.
    val dotWidth = dp(33f)
    titleRow.clipChildren = false
    val dots = ArrayList<Pair<Int, HelpDot>>()
    lateinit var made: HubHead
    val pick: (Int) -> Unit = { i ->
        made.switch(i)
        onPick(i)
    }
    for (own in hub.helps) {
        val dot = HelpDot(this)
        val hit = FrameLayout(this)
        hit.clipChildren = false
        hit.contentDescription = getString(R.string.swipe_help_title) + ": " + getString(hub.tabs[own])
        hit.addView(dot, FrameLayout.LayoutParams(dp(30f), dp(30f), Gravity.CENTER))
        hit.setOnClickListener { if (dot.lit) onHelp() else pick(own) }
        titleRow.addView(hit, LinearLayout.LayoutParams(dotWidth, dp(48f)))
        dots.add(own to dot)
    }
    head.addView(label(getString(hub.descRes), 13f, dim), rowParams())
    root.addView(head, rowParams())
    val bar = StateBar(this, hub.tabs.map { getString(it) }, pick)
    // Stejny mrak na vsech zalozkach, at pri vymene obrazovky neposkoci.
    bar.smokeAt = 5f
    val lp = rowParams()
    lp.height = dp(48f)
    lp.setMargins(dp(16f), dp(10f), dp(16f), dp(6f))
    root.addView(bar, lp)
    made = HubHead(head, bar, dots, hub.tabs.size, pick)
    return made
}

/** Zkusebni pole ukotvene dole: otevre se v nem prava klavesnice. */
internal fun SettingsScreen.testField(root: LinearLayout): EditText {
    val test = EditText(this)
    test.hint = getString(R.string.test_hint)
    test.setHintTextColor(dim)
    test.setTextColor(text)
    test.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
    test.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    test.maxLines = 3
    test.background = rounded(field, dp(12f).toFloat())
    test.setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
    val lp = rowParams()
    lp.setMargins(dp(12f), dp(6f), dp(12f), dp(10f))
    root.addView(test, lp)
    return test
}

/** Karty obsahu shora dolu; obal bez pozadi jen drzi dalsi karty, kazda z nich jede sama. */
internal fun cards(box: LinearLayout, out: ArrayList<View> = ArrayList()): ArrayList<View> {
    for (i in 0 until box.childCount) {
        val v = box.getChildAt(i)
        if (v.visibility != View.VISIBLE) continue
        if (v is LinearLayout && v.orientation == LinearLayout.VERTICAL && v.background == null) {
            // Karta pri jizde presahne svuj obal; ten ji nesmi oriznout.
            v.clipChildren = false
            cards(v, out)
        } else out.add(v)
    }
    return out
}

/** Losuje kartam stranu (-1 vlevo, 1 vpravo), ale nikdy tri za sebou stejne. Nadpis jede se svou kartou. */
private class SideDraw {
    private var side = 0
    private var same = 0
    private var titled = false

    /** Kolikata karta jede (od 0). */
    var order = -1
        private set

    fun next(v: View): Int {
        if (!titled) {
            var drawn = if (Random.nextBoolean()) 1 else -1
            if (drawn == side && same >= 2) drawn = -drawn
            same = if (drawn == side) same + 1 else 1
            side = drawn
            order++
        }
        titled = v is TextView
        return side
    }
}

/**
 * Otevreni obrazovky: pri prepnuti zalozky prijedou jen karty. Pri prvnim vstupu prijede shora nadpis s otazniky a
 * zalozkami, zdola zkusebni pole, a az potom karty ze stran.
 */
internal fun SettingsScreen.arrive(root: LinearLayout, head: HubHead, bottom: View?, column: LinearLayout) {
    if (cameFrom() >= 0) {
        slideIn(column)
        return
    }
    if (!canSlide()) return
    root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            root.viewTreeObserver.removeOnPreDrawListener(this)
            val above = -head.bar.bottom.toFloat()
            for (v in arrayOf(head.top, head.bar)) comeFrom(v, above, ARRIVE_WAIT_MS)
            if (bottom != null) comeFrom(bottom, (root.height - bottom.top).toFloat(), ARRIVE_WAIT_MS)
            return true
        }
    })
    slideIn(column, ARRIVE_LEAD_MS)
}

/** Zpet z obrazovky: opak `arrive`, na konci se obrazovka zavre. false = bez animaci, at se zavre hned. */
internal fun SettingsScreen.depart(head: HubHead, bottom: View?, column: LinearLayout): Boolean {
    if (tabLeaving) return true
    if (!canSlide()) return false
    tabLeaving = true
    currentBubble?.hide(immediate = true)
    closeIme()
    val lead = min(slideOut(column), DEPART_LEAD_MS)
    val above = -head.bar.bottom.toFloat()
    for (v in arrayOf(head.top, head.bar)) goTo(v, above, lead)
    if (bottom != null) goTo(bottom, fallBelow(), lead)
    column.postDelayed({ if (!isFinishing && !isDestroyed) finish() }, lead + DEPART_MS)
    return true
}

/** O kolik dolu musi neco sjet, aby to jiste nebylo videt (i kdyz se prave zavira klavesnice). */
private fun Activity.fallBelow(): Float = resources.displayMetrics.heightPixels.toFloat()

private fun goTo(v: View, y: Float, wait: Long) {
    v.animate().translationY(y).setStartDelay(wait).setDuration(DEPART_MS).setInterpolator(AccelerateInterpolator(1.5f)).start()
}

internal fun Activity.closeIme() {
    val v = currentFocus ?: return
    (getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
    v.clearFocus()
}

private fun comeFrom(v: View, y: Float, wait: Long) {
    v.translationY = y
    v.animate().translationY(0f).setStartDelay(wait).setDuration(ARRIVE_MS).setInterpolator(DecelerateInterpolator(2f)).start()
}

/** Karty obsahu prijedou po sobe ze stran (prvni po `lead` ms). Spusti se az pred prvnim snimkem, kdy je obsah sestaveny cely. */
internal fun SettingsScreen.slideIn(column: LinearLayout, lead: Long = 0L) {
    if (!RustBridge.settings.animations) return
    column.clipToPadding = false
    column.clipChildren = false
    column.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            column.viewTreeObserver.removeOnPreDrawListener(this)
            val wide = resources.displayMetrics.widthPixels.toFloat()
            val sides = SideDraw()
            for (v in cards(column)) {
                v.translationX = sides.next(v) * wide
                v.animate().translationX(0f).setStartDelay(lead + min(sides.order, 8) * ENTER_STEP_MS).setDuration(ENTER_MS).setInterpolator(DecelerateInterpolator(2f)).start()
            }
            return true
        }
    })
}

/** Jsou animace zapnute v aplikaci i v telefonu? */
internal fun canSlide(): Boolean = RustBridge.settings.animations && ValueAnimator.areAnimatorsEnabled()

/** Karty, ktere jsou videt, odjedou po sobe do stran. Vrati, za jak dlouho (ms) budou pryc. */
internal fun SettingsScreen.slideOut(column: LinearLayout): Long {
    column.clipToPadding = false
    column.clipChildren = false
    val wide = resources.displayMetrics.widthPixels.toFloat()
    val sides = SideDraw()
    val seen = Rect()
    var total = 0L
    for (v in cards(column)) {
        // Karta mimo obrazovku (odrolovana, nebo jeste neprijela) zustane, kde je.
        if (!v.getGlobalVisibleRect(seen)) {
            v.animate().cancel()
            continue
        }
        val to = sides.next(v) * wide
        val wait = min(sides.order, 5) * LEAVE_STEP_MS
        v.animate().translationX(to).setStartDelay(wait).setDuration(LEAVE_MS).setInterpolator(AccelerateInterpolator(1.5f)).start()
        total = wait + LEAVE_MS
    }
    return total
}

/** Prepne na zalozku `i` na jine obrazovce; nejdriv odjedou karty soucasne zalozky (`column`). */
internal fun SettingsScreen.leaveTo(hub: Hub, i: Int, from: Int, column: LinearLayout) {
    if (tabLeaving) return
    val since = SystemClock.uptimeMillis()
    if (!canSlide()) {
        openHubTab(hub, i, from, since)
        return
    }
    tabLeaving = true
    currentBubble?.hide(immediate = true)
    column.postDelayed({ if (!isFinishing && !isDestroyed) openHubTab(hub, i, from, since) }, slideOut(column))
}

/** Zalozka, ze ktere se na obrazovku prislo (-1 = odjinud). */
internal fun Activity.cameFrom(): Int = intent?.getIntExtra(EXTRA_FROM, -1) ?: -1

/** Kdy prepnuti na tuhle obrazovku zacalo (`uptimeMillis`). */
internal fun Activity.cameSince(): Long = intent?.getLongExtra(EXTRA_SINCE, 0L) ?: 0L

/** Rozcestnik, jehoz nektere zalozky jsou samostatne obrazovky; nadpis a zalozky maji spolecne. */
internal class Hub(
    val titleRes: Int,
    val descRes: Int,
    val tabs: List<Int>,
    /** Obrazovka zalozky; null = obsah sklada `home`. */
    val screens: List<Class<*>?>,
    val home: Class<*>,
    /** Zalozky, ktere maji v nadpisu sve "?"; sviti, jen kdyz je zalozka otevrena. */
    val helps: List<Int>,
)

internal val TOOLS_HUB = Hub(
    R.string.hub_tools, R.string.hub_tools_desc,
    listOf(R.string.clipboard, R.string.sec_dictionary, R.string.macros, R.string.voice_open),
    listOf(null, DictionaryActivity::class.java, MacrosActivity::class.java, VoiceActivity::class.java),
    ToolsActivity::class.java,
    helps = listOf(0, 1, 2, 3),
)

internal val PRIVACY_HUB = Hub(
    R.string.hub_privacy, R.string.hub_privacy_desc,
    listOf(R.string.tab_privacy, R.string.tab_backup, R.string.tab_sound, R.string.tab_app),
    listOf(null, BackupActivity::class.java, null, null),
    PrivacyActivity::class.java,
    helps = listOf(0, 1),
)

internal val TYPING_HUB = Hub(
    R.string.hub_typing, R.string.hub_typing_desc,
    listOf(R.string.tab_tap, R.string.tab_swipe, R.string.tab_gestures, R.string.tab_language),
    listOf(null, null, null, null),
    SwipeActivity::class.java,
    helps = listOf(0, 1, 2),
)

/** Prepne na zalozku `i`: nahradi tuhle obrazovku bez prechodu, takze to vypada jako prepnuti zalozky. */
internal fun Activity.openHubTab(hub: Hub, i: Int, from: Int = -1, since: Long = 0L) {
    val own = hub.screens[i]
    startActivity(Intent(this, own ?: hub.home).putExtra(EXTRA_FROM, from).putExtra(EXTRA_SINCE, since).also { if (own == null) it.putExtra(EXTRA_TAB, i) })
    finish()
    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
}
