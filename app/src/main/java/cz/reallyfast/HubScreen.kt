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
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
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

/**
 * Rozcestnik s nadpisem, zalozkami a zkusebnim polem ukotvenym dole (tam se otevre prava klavesnice,
 * takze je kazda zmena hned videt). Obsah zalozky se sklada az pri jejim otevreni.
 */
abstract class HubScreen : SettingsScreen() {
    protected abstract val titleRes: Int
    protected abstract val descRes: Int
    protected abstract val tabs: List<Int>

    protected abstract fun buildTab(tab: Int, box: LinearLayout)

    /** Zalozky s vlastni obrazovkou (slovnik, makra...); null = rozcestnik bez nich. */
    internal open val hub: Hub? = null

    /** Ukazka k zalozce (kulate "?" v nadpisu); null = zadna. */
    protected open fun helpFor(tab: Int): (() -> Unit)? = null

    protected var tab = 0
        private set
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var head: HubHead

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val h = hub
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        head = hubHead(root, titleRes, descRes, tabs, h, { i -> pickTab(h, i) }) { helpFor(tab)?.invoke() }

        scroll = ScrollView(this)
        content = contentColumn()
        content.setPadding(dp(16f), dp(4f), dp(16f), dp(24f))
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val test = testField(root)
        setContentView(root)

        val wanted = savedInstanceState?.getInt(EXTRA_TAB) ?: intent?.getIntExtra(EXTRA_TAB, 0) ?: 0
        val first = wanted.coerceIn(0, tabs.size - 1)
        if (h?.screens?.get(first) != null) {
            openHubTab(h, first)
            return
        }
        if (savedInstanceState == null) head.start(cameFrom(), cameSince())
        showTab(first)
        if (h != null && savedInstanceState == null) arrive(root, head, test, content)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_TAB, tab)
    }

    /** Prepnuti zalozky: v oblastech s vlastnimi obrazovkami karty nejdriv odjedou a nove pak prijedou. */
    private fun pickTab(h: Hub?, i: Int) {
        if (h?.screens?.get(i) != null) {
            leaveTo(h, i, tab, content)
            return
        }
        if (h == null || i == tab || !canSlide()) {
            showTab(i)
            return
        }
        tabLeaving = true
        currentBubble?.hide(immediate = true)
        content.postDelayed({
            tabLeaving = false
            if (!isFinishing && !isDestroyed) {
                showTab(i)
                slideIn(content)
            }
        }, slideOut(content))
    }

    protected fun showTab(i: Int) {
        currentBubble?.hide(immediate = true)
        tab = i
        resetRows()
        content.removeAllViews()
        buildTab(i, content)
        head.show(i, helpFor(i) != null)
        scroll.scrollTo(0, 0)
    }
}

/** Nadpis rozcestniku, zalozky v liste s kourem a otazniky; `show` prepne vyber i otazniky na danou zalozku. */
internal class HubHead(val top: View, val bar: StateBar, private val dots: List<Pair<Int, HelpDot>>) {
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

    fun show(tab: Int, hasHelp: Boolean = true) {
        if (pending) carryOn(tab) else switch(tab)
        pending = false
        // Jediny otaznik spolecny vsem zalozkam (-1) se bez ukazky schova, ostatni jen zhasnou.
        for ((own, dot) in dots) if (own < 0) (dot.parent as View).visibility = if (hasHelp) View.VISIBLE else View.INVISIBLE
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
        for ((own, dot) in dots) if (own >= 0) dot.lit = own == tab
    }
}

/** Postavi hlavicku do `root`. `onHelp` se vola jen u sviticiho otazniku, zhasnuty prepne na svou zalozku. */
internal fun SettingsScreen.hubHead(root: LinearLayout, titleRes: Int, descRes: Int, tabs: List<Int>, hub: Hub?, onPick: (Int) -> Unit, onHelp: () -> Unit): HubHead {
    val head = LinearLayout(this)
    head.orientation = LinearLayout.VERTICAL
    head.setPadding(dp(16f), dp(14f), dp(16f), 0)
    val titleRow = title(head, getString(titleRes)).parent as LinearLayout
    titleRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    // Vic otazniku vedle sebe stoji tesne u sebe; pri rozsviceni kousek presahnou sve misto.
    val helps = hub?.helps ?: listOf(-1)
    val dotWidth = dp(if (helps.size > 1) 33f else 42f)
    titleRow.clipChildren = false
    val dots = ArrayList<Pair<Int, HelpDot>>()
    lateinit var made: HubHead
    val pick: (Int) -> Unit = { i ->
        made.switch(i)
        onPick(i)
    }
    for (own in helps) {
        val dot = HelpDot(this)
        val hit = FrameLayout(this)
        hit.clipChildren = false
        hit.contentDescription = getString(R.string.swipe_help_title) + if (own >= 0) ": " + getString(tabs[own]) else ""
        hit.addView(dot, FrameLayout.LayoutParams(dp(30f), dp(30f), Gravity.CENTER))
        hit.setOnClickListener { if (dot.lit) onHelp() else pick(own) }
        titleRow.addView(hit, LinearLayout.LayoutParams(dotWidth, dp(48f)))
        dots.add(own to dot)
    }
    head.addView(label(getString(descRes), 13f, dim), rowParams())
    root.addView(head, rowParams())
    val bar = StateBar(this, tabs.map { getString(it) }, pick)
    // Stejny mrak na vsech zalozkach, at pri vymene obrazovky neposkoci.
    bar.smokeAt = 5f
    val lp = rowParams()
    lp.height = dp(48f)
    lp.setMargins(dp(16f), dp(10f), dp(16f), dp(6f))
    root.addView(bar, lp)
    made = HubHead(head, bar, dots)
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
private fun cards(box: LinearLayout, out: ArrayList<View> = ArrayList()): ArrayList<View> {
    for (i in 0 until box.childCount) {
        val v = box.getChildAt(i)
        if (v.visibility != View.VISIBLE) continue
        if (v is LinearLayout && v.orientation == LinearLayout.VERTICAL && v.background == null) cards(v, out) else out.add(v)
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
internal fun SettingsScreen.arrive(root: LinearLayout, head: HubHead, test: View?, column: LinearLayout) {
    if (cameFrom() >= 0) {
        slideIn(column)
        return
    }
    if (!canSlide()) return
    root.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            root.viewTreeObserver.removeOnPreDrawListener(this)
            val above = -head.bar.bottom.toFloat()
            for (v in arrayOf(head.top, head.bar)) comeFrom(v, above)
            if (test != null) comeFrom(test, (root.height - test.top).toFloat())
            return true
        }
    })
    slideIn(column, ARRIVE_LEAD_MS)
}

private fun comeFrom(v: View, y: Float) {
    v.translationY = y
    v.animate().translationY(0f).setStartDelay(ARRIVE_WAIT_MS).setDuration(ARRIVE_MS).setInterpolator(DecelerateInterpolator(2f)).start()
}

/** Karty obsahu prijedou po sobe ze stran (prvni po `lead` ms). Spusti se az pred prvnim snimkem, kdy je obsah sestaveny cely. */
internal fun SettingsScreen.slideIn(column: LinearLayout, lead: Long = 0L) {
    if (!RustBridge.settings.animations) return
    column.clipToPadding = false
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
private fun canSlide(): Boolean = RustBridge.settings.animations && ValueAnimator.areAnimatorsEnabled()

/** Karty, ktere jsou videt, odjedou po sobe do stran. Vrati, za jak dlouho (ms) budou pryc. */
private fun SettingsScreen.slideOut(column: LinearLayout): Long {
    column.clipToPadding = false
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

/** Prepne na zalozku `i`: nahradi tuhle obrazovku bez prechodu, takze to vypada jako prepnuti zalozky. */
internal fun Activity.openHubTab(hub: Hub, i: Int, from: Int = -1, since: Long = 0L) {
    val own = hub.screens[i]
    startActivity(Intent(this, own ?: hub.home).putExtra(EXTRA_FROM, from).putExtra(EXTRA_SINCE, since).also { if (own == null) it.putExtra(EXTRA_TAB, i) })
    finish()
    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
}
