package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout

// Samostatna klavesa T v kategorii Po klepnuti: porad dokola na ni klepa bod a ukazuje jen tu vlastnost, ktera se
// prave upravuje (nahled dole ukazuje vsechno najednou). Kresli ji skutecna klavesnice, jen s jedinou klavesou.

/** Co ma ukazkova klavesa po klepnuti ukazovat; 0 = vsechno. */
internal const val TAP_SHOW_EFFECT = 1
internal const val TAP_SHOW_TEXT = 2
internal const val TAP_SHOW_OUTLINE = 3
internal const val TAP_SHOW_EFFECT2 = 4
internal const val TAP_SHOW_TEXT2 = 5
internal const val TAP_SHOW_OUTLINE2 = 6

private const val CYCLE_EFFECT_MS = 2600L
/** Barva znaku a obrysu po klepnuti drzi asi 2,5 s a pak bledne: prubeh musi dobehnout cely. */
private const val CYCLE_COLOR_MS = 4400L
private const val MOVE_FROM_MS = 300L
private const val PRESS_MS = 850L
private const val RELEASE_MS = 1020L
private const val BACK_MS = 350L
private const val IDLE_MS = 300L
private const val PULSE_MS = 450f

/** Vlastnost, kterou ukazka ukaze po zmene nastaveni `key`; 0 = nesouvisi s klepnutim. */
internal fun tapShowFor(key: String): Int = when (key) {
    "tap_effect", "key_glow", "neon_color", "paint_color1", "paint_color2", "paint_color3" -> TAP_SHOW_EFFECT
    "tap_text_color" -> TAP_SHOW_TEXT
    "outline_tap_color" -> TAP_SHOW_OUTLINE
    "neon_color2", "paint_more", "paint_color4", "paint_color5", "paint_color6" -> TAP_SHOW_EFFECT2
    "tap_text_color2" -> TAP_SHOW_TEXT2
    "outline_tap_color2" -> TAP_SHOW_OUTLINE2
    else -> 0
}

/** Obal radku nastaveni: dotyk na cemkoli uvnitr ohlasi, co se bude upravovat; dotyk sam nebere. */
@SuppressLint("ViewConstructor")
internal class TapFocusBox(context: Context, private val onTouched: () -> Unit) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) onTouched()
        return false
    }
}

@SuppressLint("ViewConstructor")
internal class TapSampleView(context: Context) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    private val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        soloSrc = 't'.code
        tapShow = TAP_SHOW_EFFECT
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val dot = DemoDot(context, 0)
    private var startAt = 0L
    private var down = false

    var show: Int
        get() = keyboard.tapShow
        set(value) {
            if (value == 0 || value == keyboard.tapShow) return
            keyboard.tapShow = value
            restart()
        }

    private val tick = object : Runnable {
        override fun run() {
            if (isShown && windowVisibility == View.VISIBLE) {
                frame()
                postOnAnimation(this)
            } else {
                // Zavrena kategorie: jen obcas zkontrolovat, zda uz je videt.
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
        val s = RustBridge.settings
        keyboard.desiredHeight = minOf(
            keyboardKeysHeight(resources, s, (s.barHeightDp * d).toInt()),
            (resources.displayMetrics.heightPixels * 0.45f).toInt(),
        )
        addView(keyboard, LayoutParams(resources.displayMetrics.widthPixels, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(dot, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Zacne klepani od zacatku. */
    private fun restart() {
        refresh()
        startAt = SystemClock.uptimeMillis()
    }

    /** Znovu nacte nastaveni (prubeh klepani pokracuje). */
    fun refresh() {
        val s = RustBridge.settings
        val theme = Theme.from(s)
        dot.accent = theme.accent
        keyboard.theme = theme
        keyboard.desiredHeight = minOf(
            keyboardKeysHeight(resources, s, (s.barHeightDp * d).toInt()),
            (resources.displayMetrics.heightPixels * 0.45f).toInt(),
        )
        keyboard.reloadLayout()
        down = false
    }

    private fun frame() {
        var t = SystemClock.uptimeMillis() - startAt
        val cycle = if (show == TAP_SHOW_EFFECT || show == TAP_SHOW_EFFECT2) CYCLE_EFFECT_MS else CYCLE_COLOR_MS
        if (t >= cycle) {
            // Kazdy prubeh znovu nacte nastaveni (styl se mohl zmenit i jinudy nez radkem).
            restart()
            t = 0L
        }
        val k = keyboard.keys.firstOrNull() ?: return
        // Klavesa lezi v dolni casti okenka, nad ni je misto pro prichazejici bod.
        keyboard.translationX = width / 2f - (k.vx + k.vw / 2f)
        keyboard.translationY = height * 0.62f - (k.y + k.h / 2f)
        if (!down && t >= PRESS_MS && t < RELEASE_MS) {
            down = true
            keyboard.press(k, true)
        } else if (down && t >= RELEASE_MS) {
            down = false
            keyboard.press(k, false)
        }
        // Po klepnuti bod brzy odjede, aby neprekryval to, co se ukazuje; na konci prubehu zacne znovu shora.
        val q = if (t < RELEASE_MS) ((t - MOVE_FROM_MS).toFloat() / (PRESS_MS - MOVE_FROM_MS)).coerceIn(0f, 1f)
        else 1f - ((t - RELEASE_MS).toFloat() / BACK_MS).coerceIn(0f, 1f)
        val e = q * q * (3f - 2f * q)
        val above = height * 0.62f - k.h / 2f - 12f * d
        dot.px = width / 2f
        dot.py = above + (height * 0.62f - above) * e
        dot.tap = if (t >= PRESS_MS && t < PRESS_MS + PULSE_MS) (t - PRESS_MS) / PULSE_MS else 0f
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
        super.onDetachedFromWindow()
    }
}
