package cz.reallyfast

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Ukazka vytvoreni makra nad kopii skutecneho okna "Nove makro": nazev, text, prikaz, klavesa, obrazek a ulozeni.

private const val DIALOG_BG = 0xFF424242.toInt()
private const val DIALOG_BLUE = 0xFF0A84FF.toInt()
private const val EXAMPLE_NAME = "E-mail"
private const val EXAMPLE_BODY = "tomovnice@klavesnice.cz"
private const val EXAMPLE_COMMAND = "/email"
private const val DEMO_FACE = 1
private const val FACES_PER_ROW = 5

internal fun MacrosActivity.macroFormDemo(): ScreenDemoView = ScreenDemoView(this, accent, text, 430) { s -> buildForm(s) }

private fun MacrosActivity.demoField(hint: String, lines: Int): TextView {
    val v = label("", 15f)
    v.hint = hint
    v.setHintTextColor(dim)
    v.minLines = lines
    v.background = rounded(field, dp(12f).toFloat())
    v.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
    return v
}

private fun MacrosActivity.demoBadge(v: TextView, key: String?) {
    v.text = key ?: "✕"
    v.setTextColor(if (key == null) dim else text)
    v.background = rounded(field, dp(10f).toFloat()).apply { setStroke(dp(1.5f), if (key == null) dim else accent) }
}

private fun MacrosActivity.demoFace(on: Boolean) = GradientDrawable().apply {
    cornerRadius = dp(10f).toFloat()
    setColor(0)
    setStroke(dp(if (on) 3f else 1f), if (on) accent else 0x33FFFFFF)
}

private fun MacrosActivity.buildForm(s: ScreenDemoView) {
    val form = LinearLayout(this)
    form.orientation = LinearLayout.VERTICAL
    form.background = rounded(DIALOG_BG, dp(4f).toFloat())
    form.setPadding(dp(14f), dp(14f), dp(14f), dp(10f))
    val title = label(getString(R.string.macro_new), 19f)
    title.typeface = Typeface.DEFAULT_BOLD
    form.addView(title, rowParams())
    val name = demoField(getString(R.string.macro_name), 1)
    val body = demoField(getString(R.string.macro_text), 3)
    val command = demoField(getString(R.string.macro_shortcut), 1)
    for (v in listOf(name, body, command)) form.addView(v, rowParams().also { it.topMargin = dp(8f) })

    val keyRow = LinearLayout(this)
    keyRow.gravity = Gravity.CENTER_VERTICAL
    keyRow.setPadding(0, dp(10f), 0, 0)
    val about = LinearLayout(this)
    about.orientation = LinearLayout.VERTICAL
    about.addView(label(getString(R.string.macro_button_title), 14f))
    about.addView(label(getString(R.string.macro_button_hint), 12f, dim))
    keyRow.addView(about, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val badge = label("", 18f)
    badge.gravity = Gravity.CENTER
    badge.typeface = Typeface.DEFAULT_BOLD
    demoBadge(badge, null)
    keyRow.addView(badge, LinearLayout.LayoutParams(dp(52f), dp(52f)).also { it.leftMargin = dp(12f) })
    form.addView(keyRow, rowParams())

    form.addView(label(getString(R.string.key_macro_face_title), 13f, dim).also { it.setPadding(0, dp(12f), 0, dp(6f)) }, rowParams())
    val faces = ArrayList<ImageView>()
    var line = LinearLayout(this)
    for ((i, res) in MacroFaces.IMAGES.withIndex()) {
        if (i % FACES_PER_ROW == 0) {
            line = LinearLayout(this)
            form.addView(line, rowParams().also { if (i > 0) it.topMargin = dp(6f) })
        }
        val img = ImageView(this)
        img.setImageResource(res)
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        img.setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        img.background = demoFace(false)
        faces.add(img)
        line.addView(img, LinearLayout.LayoutParams(0, dp(46f), 1f).also { if (i % FACES_PER_ROW > 0) it.leftMargin = dp(6f) })
    }

    val buttons = LinearLayout(this)
    buttons.gravity = Gravity.END
    fun dialogButton(res: Int): TextView {
        val b = label(getString(res).uppercase(), 15f, DIALOG_BLUE)
        b.typeface = Typeface.DEFAULT_BOLD
        b.setPadding(dp(14f), dp(12f), dp(10f), dp(8f))
        buttons.addView(b)
        return b
    }
    dialogButton(R.string.cancel)
    val save = dialogButton(R.string.save)
    form.addView(buttons, rowParams())
    s.content.addView(form, rowParams())

    fun say(t: Long, res: Int) = s.at(t) { s.caption.text = getString(res) }
    fun type(t: Long, into: TextView, value: String, perChar: Long): Long {
        for (i in value.indices) s.at(t + (i + 1) * perChar) { into.text = value.substring(0, i + 1) }
        return t + value.length * perChar
    }

    say(0L, R.string.macro_help_s1)
    s.tap(900L, { name })
    var t = type(1000L, name, EXAMPLE_NAME, 110L)
    say(t + 300L, R.string.macro_help_s2)
    s.tap(t + 1200L, { body })
    t = type(t + 1300L, body, EXAMPLE_BODY, 50L)
    say(t + 300L, R.string.macro_help_s3)
    s.tap(t + 1200L, { command })
    t = type(t + 1300L, command, EXAMPLE_COMMAND, 130L)

    // Klavesa: nabidka jako po klepnuti na policko.
    say(t + 300L, R.string.macro_help_s_key)
    val pickAt = t + 1600L
    var chosen: View? = null
    s.tap(pickAt, { badge }) {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(DIALOG_BG, dp(4f).toFloat())
        card.setPadding(dp(18f), dp(14f), dp(18f), dp(10f))
        card.addView(label(getString(R.string.macro_button_title), 17f))
        for (item in listOf(getString(R.string.macro_button_none), "Q", "W", "E", "R")) {
            val row = label(item, 16f)
            row.setPadding(0, dp(11f), 0, dp(11f))
            card.addView(row, rowParams())
            if (item == "E") chosen = row
        }
        s.overlay.addView(card, FrameLayout.LayoutParams(dp(230f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        s.overlay.visibility = View.VISIBLE
    }
    s.tap(pickAt + 1300L, { chosen ?: badge }) {
        s.overlay.removeAllViews()
        s.overlay.visibility = View.GONE
        demoBadge(badge, "E")
    }

    t = pickAt + 1900L
    say(t, R.string.macro_help_s_face)
    s.tap(t + 1400L, { faces[DEMO_FACE] }) {
        for ((i, v) in faces.withIndex()) v.background = demoFace(i == DEMO_FACE)
    }
    say(t + 2200L, R.string.macro_help_s4)
    s.tap(t + 3300L, { save }) {
        save.animate().alpha(0.3f).apply { duration = 150L }.withEndAction { save.animate().alpha(1f).apply { duration = 150L } }
    }
    say(t + 4000L, R.string.macro_help_result)
    s.endAt = t + 4600L
}
