package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.Toast

// Informacni hlasky: s otevrenou klavesnici prebehnou pres mezernik, jinak systemovy toast.

internal object Notice {
    /** Bezici sluzba klavesnice (nastavuje ji sama v onCreate / onDestroy, takze po sobe nic nedrzi). */
    @SuppressLint("StaticFieldLeak")
    var host: KeyboardService? = null

    /** Kdyz klavesnice zmizi driv nez za tuhle dobu od zacatku hlasky, ukaze se hlaska jeste toastem. */
    private const val SEEN_MS = 1500L

    /** Preda hlasku mezerniku; false = klavesnici ted neni videt (nebo mezernik obsadilo neco dulezitejsiho). */
    fun onSpaceBar(text: CharSequence): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) return false
        val service = host ?: return false
        if (!service.isInputViewShown) return false
        val keyboard = service.keyboard ?: return false
        if (!keyboard.isShown || keyboard.windowVisibility != View.VISIBLE) return false
        return keyboard.showInfoNotice(text.toString())
    }

    /** Klavesnice se schovala: nedoctena hlaska pokracuje jako toast. */
    fun keyboardHidden() {
        val service = host ?: return
        val keyboard = service.keyboard ?: return
        if (keyboard.infoStart == 0L) return
        if (SystemClock.uptimeMillis() - keyboard.infoStart < SEEN_MS) {
            Toast.makeText(service, keyboard.infoText, Toast.LENGTH_LONG).show()
        }
        keyboard.infoStart = 0L
    }
}

/** Kratka informace uzivateli (`long` = delsi systemovy toast, kdyz klavesnice neni otevrena). */
internal fun Context.notice(text: CharSequence, long: Boolean = false) {
    if (!Notice.onSpaceBar(text)) Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
}

internal fun Context.notice(textRes: Int, long: Boolean = false) = notice(getText(textRes), long)
