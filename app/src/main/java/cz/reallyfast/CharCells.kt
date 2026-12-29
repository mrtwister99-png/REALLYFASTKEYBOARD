package cz.reallyfast

import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText

/** Co zustane v policku na jeden znak, kdyz v nem byl `old` a ted je tam `now`: posledni nove napsany znak. */
internal fun oneChar(old: String, now: String): String {
    var s = now.filter { !it.isWhitespace() && !Character.isISOControl(it) }
    if (s.isEmpty()) return ""
    if (old.isNotEmpty() && s.codePointCount(0, s.length) > 1) s = s.replaceFirst(old, "")
    return s.substring(s.offsetByCodePoints(s.length, -1))
}

/** Policko na jeden znak: dalsi napsany znak nahradi ten predchozi. */
internal fun SettingsScreen.charCell(value: String, number: Int, onChange: (String) -> Unit): EditText {
    val edit = EditText(this)
    edit.background = rounded(field, dp(10f).toFloat())
    edit.setTextColor(text)
    edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
    edit.gravity = Gravity.CENTER
    edit.setPadding(0, 0, 0, 0)
    edit.isSingleLine = true
    edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    edit.setSelectAllOnFocus(true)
    edit.contentDescription = getString(R.string.char_cell, number)
    edit.setText(value)
    var last = value
    edit.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) {
            if (s == null) return
            val one = oneChar(last, s.toString())
            if (one != s.toString()) {
                // Zapis vyvola tuhle metodu znovu, uz s jednim znakem.
                s.replace(0, s.length, one)
                return
            }
            if (one == last) return
            last = one
            onChange(one)
        }
    })
    return edit
}
