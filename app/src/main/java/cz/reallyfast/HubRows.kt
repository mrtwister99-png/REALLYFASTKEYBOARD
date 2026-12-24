package cz.reallyfast

import android.widget.LinearLayout

/** Rozbalovaci blok se vzacnymi volbami; obsah se postavi hned, jen je schovany. */
internal fun SettingsScreen.advanced(parent: LinearLayout, build: (LinearLayout) -> Unit) {
    val head = buttonView(getString(R.string.advanced) + "  \u203A", dim) {}
    val lp = rowParams()
    lp.topMargin = dp(16f)
    parent.addView(head, lp)
    val body = LinearLayout(this)
    body.orientation = LinearLayout.VERTICAL
    body.visibility = android.view.View.GONE
    parent.addView(body, rowParams())
    val box = cardBox(body)
    (box.layoutParams as LinearLayout.LayoutParams).topMargin = dp(8f)
    build(box)
    head.setOnClickListener {
        val open = body.visibility != android.view.View.VISIBLE
        body.visibility = if (open) android.view.View.VISIBLE else android.view.View.GONE
        head.text = getString(R.string.advanced) + if (open) "  \u2304" else "  \u203A"
    }
}

/** Jazyk rozhrani aplikace (CZ / EN); po zmene se obrazovka postavi znovu. */
internal fun SettingsScreen.uiLanguageRow(box: LinearLayout) {
    choiceRow(box, R.string.ui_language, listOf(UiLang.CS, UiLang.EN), listOf("CZ", "EN"), { UiLang.get(this) }, {
        if (it != UiLang.get(this)) {
            UiLang.set(this, it)
            recreate()
        }
    })
}
