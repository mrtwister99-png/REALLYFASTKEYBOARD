package cz.reallyfast

import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout

/** Rozcestnik Nastroje: schranka, slovnik, makra a diktovani. */
class ToolsActivity : HubScreen() {
    override val titleRes = TOOLS_HUB.titleRes
    override val descRes = TOOLS_HUB.descRes
    override val tabs = TOOLS_HUB.tabs
    override val hub = TOOLS_HUB

    override fun helpFor(tab: Int): (() -> Unit) = { showClipboardHelp() }

    private var pinned: LinearLayout? = null
    private val paintPinned: () -> Unit = { showPinned() }

    override fun onResume() {
        super.onResume()
        RustBridge.onClipsChanged = paintPinned
        showPinned()
    }

    override fun onPause() {
        if (RustBridge.onClipsChanged === paintPinned) RustBridge.onClipsChanged = null
        super.onPause()
    }

    /** Pripnute polozky schranky; krizek polozku odepne. */
    private fun showPinned() {
        val box = pinned ?: return
        box.removeAllViews()
        val items = RustBridge.clipList().filter { it.pinned }
        if (items.isEmpty()) hintText(box, getString(R.string.clip_pinned_empty))
        for (item in items) {
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = rounded(field, dp(12f).toFloat())
            val body = label(item.text, 15f)
            body.maxLines = 2
            body.ellipsize = TextUtils.TruncateAt.END
            body.setPadding(dp(14f), dp(10f), dp(6f), dp(10f))
            row.addView(body, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val remove = IconView(this, IconView.CLOSE)
            remove.color = dim
            remove.contentDescription = getString(R.string.unpin)
            remove.setOnClickListener {
                RustBridge.clipPin(item.id, false)
                notice(R.string.clip_unpinned)
            }
            row.addView(remove, LinearLayout.LayoutParams(dp(46f), dp(48f)))
            box.addView(row, rowParams().also { it.topMargin = dp(8f) })
        }
        hintText(box, getString(R.string.clip_pinned_hint))
    }

    // Slovnik, makra a diktovani maji vlastni obrazovky (viz TOOLS_HUB), tady se sklada jen schranka.
    override fun buildTab(tab: Int, box: LinearLayout) {
        val s = section(box, getString(R.string.sec_clipboard))
        switchRow(s, R.string.clipboard_enabled, "clipboard_enabled")
        sliderRow(s, R.string.clipboard_ttl, "clipboard_ttl_minutes", 5, 240, 1) { getString(R.string.unit_minutes, it) }
        hintText(box, getString(R.string.privacy_sensitive))
        pinned = section(box, getString(R.string.clip_tab_pinned))
        showPinned()
        advanced(box) { adv ->
            buttonRow(adv, getString(R.string.clipboard_clear), danger) {
                confirmDanger(getString(R.string.clipboard_clear_confirm), getString(R.string.delete)) {
                    RustBridge.clipClear()
                    notice(R.string.clipboard_cleared)
                }
            }
        }
    }
}
