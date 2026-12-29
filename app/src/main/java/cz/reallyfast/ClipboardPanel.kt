package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

/** Panel schranky: historie az 100 polozek, pripnuti, smazani polozky, smazani vseho. */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
class ClipboardPanel(context: Context, theme: Theme, private val callbacks: Callbacks) : KeyboardPanel(context, theme, { callbacks.onPanelBack() }) {
    interface Callbacks {
        fun onClipPaste(text: String)
        fun onPanelBack()
    }

    private val list = LinearLayout(context)
    private val empty: TextView
    /** Zalozky nahore: Posledni, Pripnute, Odkazy, E-maily, Telefony, Cisla (bez prazdnych). */
    private val tabs = LinearLayout(context)
    private var tab = TAB_RECENT

    /** Vymyslene polozky misto skutecne historie (ukazka): tlacitka panelu pak s historii nic neudelaji. */
    internal var sample: List<RustBridge.ClipItem>? = null

    init {
        tabs.orientation = HORIZONTAL
        tabs.gravity = Gravity.CENTER_VERTICAL
        val tabScroll = HorizontalScrollView(context)
        tabScroll.isHorizontalScrollBarEnabled = false
        tabScroll.addView(tabs, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        header.addView(tabScroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        val clear = TextView(context).apply {
            text = context.getString(R.string.clear_all)
            setTextColor(theme.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(dp(14f), 0, dp(14f), 0)
            setOnClickListener {
                if (sample != null) return@setOnClickListener
                RustBridge.clipClear()
                refresh()
            }
        }
        header.addView(clear, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))

        list.orientation = VERTICAL
        list.setPadding(dp(8f), 0, dp(8f), dp(8f))
        empty = addBody(list, context.getString(R.string.clipboard_empty))!!
        empty.setPadding(dp(24f), 0, dp(24f), 0)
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
                tag = id
                setOnClickListener { openTab(id) }
            }
            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f))
            lp.rightMargin = dp(4f)
            tabs.addView(tv, lp)
        }
    }

    internal fun openTab(id: Int) {
        tab = id
        refresh()
    }

    /** Tlacitko zalozky `id`; null, kdyz se prave neukazuje. */
    internal fun tabView(id: Int): View? = tabs.findViewWithTag(id)

    /** Posune radek zalozek tak, aby byla zalozka `id` videt. */
    internal fun revealTab(id: Int) {
        val v = tabView(id) ?: return
        (tabs.parent as HorizontalScrollView).scrollTo(if (id == TAB_RECENT) 0 else v.left, 0)
    }

    /** Cast radku (`PART_*`) pro bod ukazky. */
    internal fun rowPart(row: Int, part: Int): View? = (list.getChildAt(row) as? LinearLayout)?.getChildAt(part)

    fun refresh() {
        val all = sample ?: RustBridge.clipList()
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
                    if (sample != null) return@setOnClickListener
                    if (!RustBridge.clipPin(item.id, !item.pinned)) {
                        context.notice(R.string.clip_pin_full)
                    }
                    refresh()
                }
            }
            row.addView(pin, LayoutParams(dp(44f), dp(48f)))
            val del = IconView(context, IconView.TRASH).apply {
                color = theme.textDim
                contentDescription = context.getString(R.string.delete)
                setOnClickListener {
                    if (sample != null) return@setOnClickListener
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

    internal companion object {
        const val TAB_RECENT = 0
        const val TAB_PINNED = 1
        const val TAB_LINKS = 2
        const val TAB_EMAILS = 3
        const val TAB_PHONES = 4
        const val TAB_NUMBERS = 5

        /** Poradi casti v radku polozky. */
        const val PART_TEXT = 0
        const val PART_PIN = 1
        const val PART_DELETE = 2
    }
}
