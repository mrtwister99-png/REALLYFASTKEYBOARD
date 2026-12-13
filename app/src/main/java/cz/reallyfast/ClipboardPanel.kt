package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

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
