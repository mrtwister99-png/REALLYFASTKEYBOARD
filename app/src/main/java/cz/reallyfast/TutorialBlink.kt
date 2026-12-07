package cz.reallyfast

import android.animation.ValueAnimator
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.widget.Button

/**
 * Problikavani tlacitka Pokracovat / Hotovo v dialogu ukazky barvou akcentu, jakmile stranka dohraje.
 * Pri vypnutych animacich tlacitko jen zustane vybarvene.
 */
internal class TutorialBlink(private val button: Button, private val accent: Int) {
    private var anim: ValueAnimator? = null
    private var original: Drawable? = null
    private val originalText = button.textColors
    private var on = false
    private val face = GradientDrawable().apply { cornerRadius = 12f * button.resources.displayMetrics.density }
    private val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()

    fun start() {
        if (on) return
        on = true
        original = button.background
        face.setColor(accent)
        button.background = face
        button.setTextColor(onAccent)
        if (!RustBridge.settings.animations) return
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val f = it.animatedValue as Float
                face.alpha = (255f * f).toInt()
                button.setTextColor(Theme.blend(originalText.defaultColor, onAccent, f))
            }
            start()
        }
    }

    fun stop() {
        anim?.cancel()
        anim = null
        if (!on) return
        on = false
        face.alpha = 255
        button.background = original
        button.setTextColor(originalText)
    }
}
