package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

// Ukazka nahore v kategorii Swipe: pismena skutecne klavesnice a bod, ktery porad dokola tahne slovo.
// Ukazuje jen vybranou cast (ocas, stopa, nebo uspesne slovo), at je videt, co se zrovna nastavuje.

private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"
private const val WORD = "ahoj"
private const val DOWN_MS = 700L
private const val SEGMENT_MS = 500L
private const val PAUSE_MS = 2400L
private const val PULSE_MS = 400f
private const val IDLE_MS = 300L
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
    private val dot = DemoDot(context, 0)
    private var startAt = 0L
    /** Co uz v tomto prubehu probehlo: 0 nic, 1 prst na klavese, 2 prst zvednuty. */
    private var stage = 0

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
        addView(keyboard, LayoutParams(screenW, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(dot, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Ukazka na dotyk nereaguje.
        dot.setOnTouchListener { _, _ -> true }
    }

    /** Znovu nacte nastaveni; prubeh pokracuje. */
    fun refresh() {
        val s = RustBridge.settings
        val theme = Theme.from(s)
        dot.accent = theme.accent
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
        stage = 0
        startAt = SystemClock.uptimeMillis()
    }

    private fun frame() {
        val t = SystemClock.uptimeMillis() - startAt
        val total = DOWN_MS + (WORD.length - 1) * SEGMENT_MS
        if (t >= total + PAUSE_MS) {
            restart()
            return
        }
        val keys = keyboard.keys
        if (keys.isEmpty() || width == 0) return
        var top = Float.MAX_VALUE
        var bottom = 0f
        for (k in keys) {
            if (k.y < top) top = k.y
            if (k.y + k.h > bottom) bottom = k.y + k.h
        }
        // Zmenseni tak, aby se vsechny rady vesly do okenka (na vysku i na sirku), a vystredeni.
        val scale = minOf(width.toFloat() / screenW, (height - (HEADROOM_DP + 4f) * d) / maxOf(1f, bottom - top))
        val tx = (width - screenW * scale) / 2f
        val ty = HEADROOM_DP * d - top * scale
        keyboard.pivotX = 0f
        keyboard.pivotY = 0f
        keyboard.scaleX = scale
        keyboard.scaleY = scale
        keyboard.translationX = tx
        keyboard.translationY = ty
        // Slovo stylu Text pristane v prouzku nad klavesami.
        keyboard.flyLandY = (HEADROOM_DP * d / 2f - ty) / scale

        val moving = (t - DOWN_MS).coerceAtLeast(0L)
        val seg = (moving / SEGMENT_MS).toInt().coerceAtMost(WORD.length - 2)
        val q = ((moving - seg * SEGMENT_MS).toFloat() / SEGMENT_MS).coerceIn(0f, 1f)
        val e = q * q * (3f - 2f * q)
        val a = keyboard.demoKeyFor(WORD[seg]) ?: return
        val b = keyboard.demoKeyFor(WORD[seg + 1]) ?: return
        val x = a.vx + a.vw / 2f + (b.vx + b.vw / 2f - a.vx - a.vw / 2f) * e
        val y = a.y + a.h / 2f + (b.y + b.h / 2f - a.y - a.h / 2f) * e

        if (t >= DOWN_MS && t < total) {
            if (stage == 0) {
                stage = 1
                keyboard.demoStrokeStart(x, y)
            } else {
                keyboard.demoStrokeTo(x, y)
            }
        } else if (t >= total && stage == 1) {
            stage = 2
            keyboard.demoStrokeEnd()
            if (part == KeyboardView.ONLY_WORD) keyboard.glowWord(WORD)
        }
        // Pred polozenim bod prijede zdola, po zvednuti zmizi.
        val come = (t.toFloat() / DOWN_MS).coerceIn(0f, 1f)
        dot.px = x * scale + tx
        dot.py = y * scale + ty + (1f - come) * 40f * d
        dot.tap = if (t >= DOWN_MS && t < DOWN_MS + PULSE_MS) (t - DOWN_MS) / PULSE_MS else 0f
        dot.shown = t < total + 150L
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
