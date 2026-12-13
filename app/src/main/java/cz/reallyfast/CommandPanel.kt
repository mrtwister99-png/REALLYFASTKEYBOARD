package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Novy hlasovy povel z klavesnice: to, co uzivatel rekl (`phrase`), je spoustec; tady si vybere, co povel udela:
 * vlozi makro, nebo vlozi polozku ze schranky. Ulozi se jako povel s akci "text".
 */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
class CommandPanel(context: Context, private val theme: Theme, private val phrase: String, private val callbacks: Callbacks) : LinearLayout(context) {
    interface Callbacks {
        fun onPanelBack()
        fun onCommandSaved(ok: Boolean)
    }

    private val body = LinearLayout(context)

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
        val title = TextView(context).apply {
            text = context.getString(R.string.voice_learn_title, phrase)
            setTextColor(theme.textDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER_VERTICAL
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        header.addView(title, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(44f)))
        body.orientation = VERTICAL
        body.setPadding(dp(8f), 0, dp(8f), dp(8f))
        val scroll = ScrollView(context)
        scroll.addView(body, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        showChoices()
    }

    private fun row(text: String, onClick: () -> Unit) {
        val tv = TextView(context).apply {
            this.text = text
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            background = rounded(theme.key, dp(14f).toFloat())
            setOnClickListener { onClick() }
        }
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6f)
        body.addView(tv, lp)
    }

    private fun note(text: String) {
        val tv = TextView(context).apply {
            this.text = text
            setTextColor(theme.textDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
        }
        body.addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun save(text: String, action: String = "text") {
        callbacks.onCommandSaved(RustBridge.saveVoiceCommand(0, phrase, action, text))
    }

    private fun showChoices() {
        body.removeAllViews()
        row(context.getString(R.string.voice_learn_macro)) { showMacros() }
        row(context.getString(R.string.voice_learn_clip)) { showClips() }
        row(context.getString(R.string.voice_learn_classic)) { showClassic() }
    }

    /** Klasicke povely (smazat slovo, novy radek ...): stejne akce jako v Hlas -> Povely. */
    private fun showClassic() {
        body.removeAllViews()
        val actions = listOf("delete_word", "delete_last", "newline", "enter", "stop")
        val names = intArrayOf(R.string.voice_action_delete_word, R.string.voice_action_delete_last, R.string.voice_action_newline, R.string.voice_action_enter, R.string.voice_action_stop)
        for (i in actions.indices) row(context.getString(names[i])) { save("", actions[i]) }
    }

    private fun showMacros() {
        body.removeAllViews()
        val macros = RustBridge.macros()
        if (macros.isEmpty()) note(context.getString(R.string.voice_learn_macro_empty))
        for (m in macros) row(m.name + "  \u00b7  " + m.text.replace('\n', ' ')) { save(m.text) }
    }

    private fun showClips() {
        body.removeAllViews()
        val items = RustBridge.clipList()
        if (items.isEmpty()) note(context.getString(R.string.voice_learn_clip_empty))
        for (c in items) row(c.text) { save(c.text) }
    }
}
