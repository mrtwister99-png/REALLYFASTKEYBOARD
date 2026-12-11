package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Vyber efektu po klepnuti v samostatnem okne: vlevo seznam nazvu, vpravo ukazka vybraneho efektu na trech klavesach.

/** Klavesy ukazky (vedle sebe na QWERTZ i QWERTY). */
private const val SAMPLE_KEYS = "ert"
private const val STEP_MS = 1500L
private const val PRESS_MS = 650L
private const val RELEASE_MS = 820L
private const val HIDE_MS = 1050L
private const val PULSE_MS = 400f
private const val END_PAUSE_MS = 900L
private const val IDLE_MS = 300L

/** Efekt, ktery je prave nastaveny ("none" = vypnuty). */
private fun currentEffect(): String {
    val j = RustBridge.settings.json
    return if (j.optBoolean("key_glow")) j.optString("tap_effect") else "none"
}

/** Radek s nazvem vybraneho efektu; klepnuti otevre okno s vyberem. */
internal fun AppearanceActivity.effectRow(box: LinearLayout) {
    val (values, labels) = tapEffects()
    val row = LinearLayout(this)
    row.gravity = Gravity.CENTER_VERTICAL
    row.minimumHeight = dp(52f)
    row.addView(label(getString(R.string.tap_effect_label)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val shown = label("", 15f, accent)
    row.addView(shown)
    val arrow = label("›", 24f, dim)
    arrow.setPadding(dp(10f), 0, dp(4f), 0)
    row.addView(arrow)
    val paint = {
        shown.text = values.indexOf(currentEffect()).let { if (it >= 0) labels[it] else "" }
        shown.setTextColor(accent)
    }
    paint()
    fontPainters.add { paint() }
    row.setOnClickListener { showEffectDialog(values, labels) }
    box.addView(row, rowParams())
}

private fun AppearanceActivity.showEffectDialog(values: List<String>, labels: List<String>) {
    currentBubble?.hide(immediate = true)
    val holder = LinearLayout(this)
    holder.setPadding(dp(12f), dp(8f), dp(12f), 0)
    val list = LinearLayout(this)
    list.orientation = LinearLayout.VERTICAL
    val scroll = ScrollView(this)
    scroll.addView(list)
    val sample = EffectSampleView(this)
    val items = ArrayList<TextView>()
    val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    fun paintItems() {
        val cur = currentEffect()
        for ((i, item) in items.withIndex()) {
            val on = values[i] == cur
            item.background = if (on) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            item.setTextColor(if (on) onAccent else text)
            item.isSelected = on
        }
    }
    for (i in values.indices) {
        val item = label(labels[i], 15f)
        item.gravity = Gravity.CENTER_VERTICAL
        item.minHeight = dp(48f)
        item.setPadding(dp(12f), dp(6f), dp(8f), dp(6f))
        item.setOnClickListener {
            val v = values[i]
            if (v == "none") update("key_glow", false) else updateAll("key_glow" to true, "tap_effect" to v)
            paintItems()
            sample.restart()
        }
        items.add(item)
        val lp = rowParams()
        if (i > 0) lp.topMargin = dp(6f)
        list.addView(item, lp)
    }
    paintItems()
    holder.addView(scroll, LinearLayout.LayoutParams(0, dp(300f), 0.42f))
    val slp = LinearLayout.LayoutParams(0, dp(300f), 0.58f)
    slp.leftMargin = dp(10f)
    holder.addView(sample, slp)
    val dialog = AlertDialog.Builder(this)
        .setTitle(R.string.tap_effect_label)
        .setView(holder)
        .setPositiveButton(R.string.macro_help_finish, null)
        .show()
    dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
        setColor(0xFF1B1B1F.toInt())
        cornerRadius = dp(16f).toFloat()
    })
    // Zbytek obrazovky ztmavit.
    dialog.window?.setDimAmount(0.8f)
    // Seznam se posune tak, aby u vybrane polozky byly videt i predchozi a nasledujici.
    val chosen = values.indexOf(currentEffect()).coerceAtLeast(0)
    scroll.post { scroll.scrollTo(0, items[chosen].top - scroll.height / 2 + items[chosen].height / 2) }
}

/**
 * Tri klavesy skutecne klavesnice a bod: prijede zleva na prvni, klepne a zmizi, objevi se znovu pred klavesami,
 * jede na druhou a pak na treti; porad dokola.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class EffectSampleView(context: Context) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    private val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        soloKeys = SAMPLE_KEYS
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val dot = DemoDot(context, 0)
    private var startAt = 0L
    private var pressed: KeyboardView.Key? = null
    /** Poradi klavesy, na kterou uz se v tomto prubehu kleplo. */
    private var tapped = -1

    private val tick = object : Runnable {
        override fun run() {
            if (isShown && windowVisibility == View.VISIBLE) {
                frame()
                postOnAnimation(this)
            } else {
                postDelayed(this, IDLE_MS)
            }
        }
    }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 14f * d)
            }
        }
        addView(keyboard, LayoutParams(resources.displayMetrics.widthPixels, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(dot, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Ukazka na dotyk nereaguje.
        dot.setOnTouchListener { _, _ -> true }
    }

    /** Znovu nacte nastaveni a zacne od prvni klavesy. */
    fun restart() {
        val s = RustBridge.settings
        val theme = Theme.from(s)
        release()
        dot.accent = theme.accent
        setBackgroundColor(theme.background)
        keyboard.theme = theme
        keyboard.desiredHeight = minOf(
            keyboardKeysHeight(resources, s, (s.barHeightDp * d).toInt()),
            (resources.displayMetrics.heightPixels * 0.45f).toInt(),
        )
        keyboard.reloadLayout()
        tapped = -1
        startAt = SystemClock.uptimeMillis()
    }

    private fun release() {
        pressed?.let { keyboard.press(it, false) }
        pressed = null
    }

    private fun frame() {
        val t = SystemClock.uptimeMillis() - startAt
        val keys = keyboard.keys
        if (keys.size < SAMPLE_KEYS.length) return
        if (t >= SAMPLE_KEYS.length * STEP_MS + END_PAUSE_MS) {
            release()
            tapped = -1
            startAt = SystemClock.uptimeMillis()
            return
        }
        val first = keys[0]
        val last = keys[SAMPLE_KEYS.length - 1]
        // Tri klavesy stoji uprostred okenka (o kousek vpravo, vlevo je misto pro prichazejici bod).
        val tx = width / 2f + 8f * d - (first.vx + last.vx + last.vw) / 2f
        val ty = height / 2f - (first.y + first.h / 2f)
        keyboard.translationX = tx
        keyboard.translationY = ty
        val i = (t / STEP_MS).toInt()
        val u = t % STEP_MS
        if (i >= SAMPLE_KEYS.length || u >= HIDE_MS) {
            release()
            if (dot.shown) {
                dot.shown = false
                dot.invalidate()
            }
            return
        }
        val k = keys[i]
        if (u >= PRESS_MS && u < RELEASE_MS && tapped != i) {
            tapped = i
            pressed = k
            keyboard.press(k, true)
        } else if (u >= RELEASE_MS) {
            release()
        }
        val q = (u / PRESS_MS.toFloat()).coerceIn(0f, 1f)
        val e = q * q * (3f - 2f * q)
        val fromX = maxOf(14f * d, tx + first.vx - 16f * d)
        dot.px = fromX + (tx + k.vx + k.vw / 2f - fromX) * e
        dot.py = ty + k.y + k.h / 2f
        dot.tap = if (u >= PRESS_MS && u < PRESS_MS + PULSE_MS) (u - PRESS_MS) / PULSE_MS else 0f
        dot.shown = true
        dot.invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restart()
        postOnAnimation(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        release()
        super.onDetachedFromWindow()
    }
}
