package cz.reallyfast

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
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
        head = hubHead(root, titleRes, descRes, tabs, h, { i -> if (h?.screens?.get(i) != null) openHubTab(h, i, tab) else showTab(i) }) { helpFor(tab)?.invoke() }

        scroll = ScrollView(this)
        content = contentColumn()
        content.setPadding(dp(16f), dp(4f), dp(16f), dp(24f))
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        testField(root)
        setContentView(root)

        val wanted = savedInstanceState?.getInt(EXTRA_TAB) ?: intent?.getIntExtra(EXTRA_TAB, 0) ?: 0
        val first = wanted.coerceIn(0, tabs.size - 1)
        if (h?.screens?.get(first) != null) {
            openHubTab(h, first)
            return
        }
        if (savedInstanceState == null) head.start(cameFrom())
        showTab(first)
        if (h === TOOLS_HUB && savedInstanceState == null && cameFrom() >= 0) slideIn(content)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_TAB, tab)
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
internal class HubHead(private val bar: StateBar, private val dots: List<Pair<Int, HelpDot>>) {
    private var pending = false

    /** Obrazovka se otevrela prepnutim ze zalozky `from`: vyber zacne na ni a prvni `show` ho prepne s animaci. */
    fun start(from: Int) {
        if (from < 0) return
        bar.select(from)
        light(from)
        pending = true
    }

    fun show(tab: Int, hasHelp: Boolean = true) {
        if (pending) bar.post { switch(tab) } else switch(tab)
        pending = false
        // Jediny otaznik spolecny vsem zalozkam (-1) se bez ukazky schova, ostatni jen zhasnou.
        for ((own, dot) in dots) if (own < 0) (dot.parent as View).visibility = if (hasHelp) View.VISIBLE else View.INVISIBLE
    }

    private fun switch(tab: Int) {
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
    val dots = ArrayList<Pair<Int, HelpDot>>()
    for (own in hub?.helps ?: listOf(-1)) {
        val dot = HelpDot(this)
        val hit = FrameLayout(this)
        hit.contentDescription = getString(R.string.swipe_help_title) + if (own >= 0) ": " + getString(tabs[own]) else ""
        hit.addView(dot, FrameLayout.LayoutParams(dp(30f), dp(30f), Gravity.CENTER))
        hit.setOnClickListener { if (dot.lit) onHelp() else onPick(own) }
        titleRow.addView(hit, LinearLayout.LayoutParams(dp(42f), dp(48f)))
        dots.add(own to dot)
    }
    head.addView(label(getString(descRes), 13f, dim), rowParams())
    root.addView(head, rowParams())
    val bar = StateBar(this, tabs.map { getString(it) }, onPick)
    // Stejny mrak na vsech zalozkach, at pri vymene obrazovky neposkoci.
    bar.smokeAt = 5f
    val lp = rowParams()
    lp.height = dp(48f)
    lp.setMargins(dp(16f), dp(10f), dp(16f), dp(6f))
    root.addView(bar, lp)
    return HubHead(bar, dots)
}

/** Zkusebni pole ukotvene dole: otevre se v nem prava klavesnice. */
internal fun SettingsScreen.testField(root: LinearLayout) {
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
}

/**
 * Karty obsahu prijedou po sobe ze stran; strana se losuje, ale nikdy tri za sebou stejna. Nadpis jede se svou kartou.
 * Spusti se az pred prvnim snimkem, kdy je obsah sestaveny cely.
 */
internal fun SettingsScreen.slideIn(column: LinearLayout) {
    if (!RustBridge.settings.animations) return
    column.clipToPadding = false
    column.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        private var side = 0
        private var same = 0
        private var order = 0
        private var titled = false

        override fun onPreDraw(): Boolean {
            column.viewTreeObserver.removeOnPreDrawListener(this)
            walk(column)
            return true
        }

        private fun walk(box: LinearLayout) {
            for (i in 0 until box.childCount) {
                val v = box.getChildAt(i)
                if (v.visibility != View.VISIBLE) continue
                // Obal bez pozadi jen drzi dalsi karty, kazda z nich jede sama.
                if (v is LinearLayout && v.orientation == LinearLayout.VERTICAL && v.background == null) walk(v) else slide(v)
            }
        }

        private fun slide(v: View) {
            if (!titled) draw()
            titled = v is TextView
            v.translationX = side * resources.displayMetrics.widthPixels.toFloat()
            v.animate().translationX(0f).setStartDelay(min(order - 1, 8) * 70L).setDuration(520L).setInterpolator(DecelerateInterpolator(2f)).start()
        }

        private fun draw() {
            var next = if (Random.nextBoolean()) 1 else -1
            if (next == side && same >= 2) next = -next
            same = if (next == side) same + 1 else 1
            side = next
            order++
        }
    })
}

/** Zalozka, ze ktere se na obrazovku prislo (-1 = odjinud). */
internal fun Activity.cameFrom(): Int = intent?.getIntExtra(EXTRA_FROM, -1) ?: -1

/** Rozcestnik, jehoz nektere zalozky jsou samostatne obrazovky; nadpis a zalozky maji spolecne. */
internal class Hub(
    val titleRes: Int,
    val descRes: Int,
    val tabs: List<Int>,
    /** Obrazovka zalozky; null = obsah sklada `home`. */
    val screens: List<Class<*>?>,
    val home: Class<*>,
    /** Zalozky s ukazkou: kazda ma v nadpisu sve "?", ktere sviti, jen kdyz je otevrena. */
    val helps: List<Int>,
)

internal val TOOLS_HUB = Hub(
    R.string.hub_tools, R.string.hub_tools_desc,
    listOf(R.string.clipboard, R.string.sec_dictionary, R.string.macros, R.string.voice_open),
    listOf(null, DictionaryActivity::class.java, MacrosActivity::class.java, VoiceActivity::class.java),
    ToolsActivity::class.java,
    helps = listOf(1, 2, 3),
)

internal val PRIVACY_HUB = Hub(
    R.string.hub_privacy, R.string.hub_privacy_desc,
    listOf(R.string.tab_privacy, R.string.tab_backup, R.string.tab_sound, R.string.tab_app),
    listOf(null, BackupActivity::class.java, null, null),
    PrivacyActivity::class.java,
    helps = listOf(1),
)

/** Prepne na zalozku `i`: nahradi tuhle obrazovku bez prechodu, takze to vypada jako prepnuti zalozky. */
internal fun Activity.openHubTab(hub: Hub, i: Int, from: Int = -1) {
    val own = hub.screens[i]
    startActivity(Intent(this, own ?: hub.home).putExtra(EXTRA_FROM, from).also { if (own == null) it.putExtra(EXTRA_TAB, i) })
    finish()
    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
}
