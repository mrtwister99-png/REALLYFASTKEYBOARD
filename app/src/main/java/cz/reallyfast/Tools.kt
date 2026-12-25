package cz.reallyfast

import android.widget.LinearLayout

/** Rozcestnik Nastroje: schranka, slovnik, makra a diktovani. */
class ToolsActivity : HubScreen() {
    override val titleRes = TOOLS_HUB.titleRes
    override val descRes = TOOLS_HUB.descRes
    override val tabs = TOOLS_HUB.tabs
    override val hub = TOOLS_HUB

    // Slovnik, makra a diktovani maji vlastni obrazovky (viz TOOLS_HUB), tady se sklada jen schranka.
    override fun buildTab(tab: Int, box: LinearLayout) {
        val s = section(box, getString(R.string.sec_clipboard))
        switchRow(s, R.string.clipboard_enabled, "clipboard_enabled")
        sliderRow(s, R.string.clipboard_ttl, "clipboard_ttl_minutes", 5, 240, 1) { getString(R.string.unit_minutes, it) }
        hintText(box, getString(R.string.privacy_sensitive))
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
