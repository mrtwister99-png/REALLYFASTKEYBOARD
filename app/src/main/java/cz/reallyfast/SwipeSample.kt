package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

// Ukazka nahore v kategorii Swipe: pismena skutecne klavesnice a bod, ktery porad dokola tahne slovo.
// Ukazuje jen vybranou cast (ocas, stopa, nebo uspesne slovo), at je videt, co se zrovna nastavuje.

private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"
private const val WORD = "ahoj"
private const val CHECK_MS = 150L
private const val HEADROOM_DP = 30f

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class SwipeSampleView(context: Context) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    private val screenW = resources.displayMetrics.widthPixels
    private val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        soloKeys = LETTERS
        sampleOnly = KeyboardView.ONLY_TAIL
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    /** Zobrazena cast (KeyboardView.ONLY_*). */
    var part: Int
        get() = keyboard.sampleOnly
        set(value) {
            if (value == keyboard.sampleOnly) return
            keyboard.sampleOnly = value
            restart()
        }

    private val tick = object : Runnable {
        override fun run() {
            if (isShown && windowVisibility == View.VISIBLE) {
                place()
                if (!keyboard.fingerRunning && width > 0) keyboard.demoFingerSwipe(WORD) {}
            } else {
                keyboard.stopFinger()
            }
            postDelayed(this, CHECK_MS)
        }
    }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 14f * d)
            }
        }
        addView(keyboard, LayoutParams(screenW, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    // Ukazka na dotyk nereaguje.
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true

    /** Znovu nacte nastaveni; prubeh pokracuje. */
    fun refresh() {
        val s = RustBridge.settings
        val theme = Theme.from(s)
        setBackgroundColor(theme.background)
        keyboard.theme = theme
        keyboard.desiredHeight = minOf(
            keyboardKeysHeight(resources, s, (s.barHeightDp * d).toInt()),
            (resources.displayMetrics.heightPixels * 0.45f).toInt(),
        )
        keyboard.reloadLayout()
    }

    private fun restart() {
        keyboard.stopDemos()
        refresh()
    }

    /** Zmenseni tak, aby se vsechny rady vesly do okenka (na vysku i na sirku), a vystredeni. */
    private fun place() {
        val keys = keyboard.keys
        if (keys.isEmpty() || width == 0) return
        var top = Float.MAX_VALUE
        var bottom = 0f
        for (k in keys) {
            if (k.y < top) top = k.y
            if (k.y + k.h > bottom) bottom = k.y + k.h
        }
        val scale = minOf(width.toFloat() / screenW, (height - (HEADROOM_DP + 4f) * d) / maxOf(1f, bottom - top))
        val ty = HEADROOM_DP * d - top * scale
        keyboard.pivotX = 0f
        keyboard.pivotY = 0f
        keyboard.scaleX = scale
        keyboard.scaleY = scale
        keyboard.translationX = (width - screenW * scale) / 2f
        keyboard.translationY = ty
        // Bod si drzi svou velikost i na zmensene klavesnici; slovo stylu Text pristane v prouzku nad klavesami.
        keyboard.fingerScale = 0.8f / scale
        keyboard.flyLandY = (HEADROOM_DP * d / 2f - ty) / scale
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restart()
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        keyboard.stopDemos()
        super.onDetachedFromWindow()
    }
}
