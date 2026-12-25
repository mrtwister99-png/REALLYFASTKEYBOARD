package cz.reallyfast

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Zalozka, na ktere se ma obrazovka otevrit. */
internal const val EXTRA_TAB = "tab"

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
    private val pills = ArrayList<TextView>()
    private var help: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true

        val head = LinearLayout(this)
        head.orientation = LinearLayout.VERTICAL
        head.setPadding(dp(16f), dp(14f), dp(16f), 0)
        val titleRow = title(head, getString(titleRes)).parent as LinearLayout
        titleRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val dot = FrameLayout(this)
        dot.contentDescription = getString(R.string.swipe_help_title)
        dot.addView(HelpDot(this), FrameLayout.LayoutParams(dp(30f), dp(30f), Gravity.CENTER))
        dot.setOnClickListener { helpFor(tab)?.invoke() }
        titleRow.addView(dot, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        help = dot
        head.addView(label(getString(descRes), 13f, dim), rowParams())
        root.addView(head, rowParams())

        val bar = LinearLayout(this)
        bar.setPadding(dp(12f), dp(10f), dp(12f), dp(6f))
        for ((i, res) in tabs.withIndex()) {
            val p = tabPill(getString(res))
            p.setOnClickListener {
                val h = hub
                if (h?.screens?.get(i) != null) openHubTab(h, i) else showTab(i)
            }
            pills.add(p)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f))
            lp.leftMargin = dp(4f)
            lp.rightMargin = dp(4f)
            bar.addView(p, lp)
        }
        val tabScroll = HorizontalScrollView(this)
        tabScroll.isHorizontalScrollBarEnabled = false
        tabScroll.addView(bar)
        root.addView(tabScroll, rowParams())

        scroll = ScrollView(this)
        content = contentColumn()
        content.setPadding(dp(16f), dp(4f), dp(16f), dp(24f))
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val test = EditText(this)
        test.hint = getString(R.string.test_hint)
        test.setHintTextColor(dim)
        test.setTextColor(text)
        test.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        test.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        test.maxLines = 3
        test.background = rounded(field, dp(12f).toFloat())
        test.setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        val tlp = rowParams()
        tlp.setMargins(dp(12f), dp(6f), dp(12f), dp(10f))
        root.addView(test, tlp)
        setContentView(root)

        val wanted = savedInstanceState?.getInt(EXTRA_TAB) ?: intent?.getIntExtra(EXTRA_TAB, 0) ?: 0
        val first = wanted.coerceIn(0, tabs.size - 1)
        val h = hub
        if (h?.screens?.get(first) != null) openHubTab(h, first) else showTab(first)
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
        for ((j, p) in pills.withIndex()) paintTabPill(p, j == i)
        help?.visibility = if (helpFor(i) != null) View.VISIBLE else View.INVISIBLE
        scroll.scrollTo(0, 0)
    }
}

/** Rozcestnik, jehoz nektere zalozky jsou samostatne obrazovky; nadpis a zalozky maji spolecne. */
internal class Hub(
    val titleRes: Int,
    val descRes: Int,
    val tabs: List<Int>,
    /** Obrazovka zalozky; null = obsah sklada `home`. */
    val screens: List<Class<*>?>,
    val home: Class<*>,
)

internal val TOOLS_HUB = Hub(
    R.string.hub_tools, R.string.hub_tools_desc,
    listOf(R.string.clipboard, R.string.sec_dictionary, R.string.macros, R.string.voice_open),
    listOf(null, DictionaryActivity::class.java, MacrosActivity::class.java, VoiceActivity::class.java),
    ToolsActivity::class.java,
)

internal val PRIVACY_HUB = Hub(
    R.string.hub_privacy, R.string.hub_privacy_desc,
    listOf(R.string.tab_privacy, R.string.tab_backup, R.string.tab_sound, R.string.tab_app),
    listOf(null, BackupActivity::class.java, null, null),
    PrivacyActivity::class.java,
)

/** Prepne na zalozku `i`: nahradi tuhle obrazovku bez prechodu, takze to vypada jako prepnuti zalozky. */
internal fun Activity.openHubTab(hub: Hub, i: Int) {
    val own = hub.screens[i]
    startActivity(Intent(this, own ?: hub.home).also { if (own == null) it.putExtra(EXTRA_TAB, i) })
    finish()
    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
}
