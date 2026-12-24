package cz.reallyfast

import android.content.Intent
import android.widget.LinearLayout

/** Rozcestnik Nastroje: schranka, slovnik, makra a diktovani. */
class ToolsActivity : HubScreen() {
    override val titleRes = R.string.hub_tools
    override val descRes = R.string.hub_tools_desc
    override val tabs = listOf(R.string.clipboard, R.string.sec_dictionary, R.string.macros, R.string.voice_open)

    override fun buildTab(tab: Int, box: LinearLayout) {
        when (tab) {
            0 -> {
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
            1 -> {
                val s = section(box, getString(R.string.sec_dictionary))
                hintText(s, getString(R.string.tools_dictionary_info))
                buttonRow(s, getString(R.string.dictionary_open), accent) { startActivity(Intent(this, DictionaryActivity::class.java)) }
                switchRow(s, R.string.learn_from_typing, "learn_from_typing")
            }
            2 -> {
                val s = section(box, getString(R.string.macros))
                hintText(s, getString(R.string.tools_macros_info))
                buttonRow(s, getString(R.string.macros_open), accent) { startActivity(Intent(this, MacrosActivity::class.java)) }
                choiceRow(s, R.string.macro_key_label, "macro_key", listOf("left", "right"), listOf(getString(R.string.key_place_left), getString(R.string.key_place_right)))
                hintText(s, getString(R.string.bottom_row_hint))
            }
            else -> {
                val s = section(box, getString(R.string.voice_open))
                switchRow(s, R.string.voice_input, "voice_input")
                switchRow(s, R.string.voice_button, "voice_button")
                hintText(s, getString(R.string.tools_voice_info))
                buttonRow(s, getString(R.string.voice_more), accent) { startActivity(Intent(this, VoiceActivity::class.java)) }
            }
        }
    }
}
