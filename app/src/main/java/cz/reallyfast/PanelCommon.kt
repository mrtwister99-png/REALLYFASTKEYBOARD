package cz.reallyfast

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View

// Spolecne pomucky listy a panelu klavesnice.

internal fun View.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

internal fun rounded(color: Int, radius: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

/** Pruhledne pozadi, ktere se pri dotyku jemne zvyrazni (zaoblena "pilulka"). */
internal fun pressable(color: Int, radius: Float): Drawable =
    RippleDrawable(ColorStateList.valueOf(color), null, rounded(0xFFFFFFFF.toInt(), radius))

/** Plynule zobrazeni panelu: prolnuti + kratky posun zdola. Respektuje vypnute animace. */
internal fun View.reveal() {
    animate().cancel()
    if (!RustBridge.settings.animations) {
        alpha = 1f
        translationY = 0f
        return
    }
    alpha = 0f
    translationY = 10f * resources.displayMetrics.density
    animate().alpha(1f).translationY(0f).setDuration(150).start()
}
