package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Spolecny zaklad panelu, ktere se otevrou misto klaves (schranka, emoji, novy povel): pozadi, horni lista s tlacitkem ABC
 * a pod ni posuvny obsah. Potomek prida do `header` sve prvky a pak zavola `addBody`.
 */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
abstract class KeyboardPanel(context: Context, protected val theme: Theme, onBack: () -> Unit) : LinearLayout(context) {
    protected val header = LinearLayout(context)
    protected val scroll = ScrollView(context)

    init {
        orientation = VERTICAL
        setBackgroundColor(theme.background)
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val back = TextView(context).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextColor(theme.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            contentDescription = context.getString(R.string.back_to_keyboard)
            setOnClickListener { onBack() }
        }
        header.addView(back, LayoutParams(dp(52f), LayoutParams.MATCH_PARENT))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(44f)))
    }

    /** Obsah pod listou. S `emptyText` vrati i popisek uprostred, ktery potomek ukazuje, kdyz nic neni. */
    protected fun addBody(content: View, emptyText: CharSequence? = null): TextView? {
        scroll.addView(content, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        if (emptyText == null) {
            addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            return null
        }
        val body = FrameLayout(context)
        body.addView(scroll, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val empty = TextView(context)
        empty.text = emptyText
        empty.gravity = Gravity.CENTER
        empty.setTextColor(theme.textDim)
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        body.addView(empty, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        return empty
    }
}
