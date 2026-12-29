@file:Suppress("DEPRECATION")

package cz.reallyfast

import android.content.Context
import android.graphics.Rect
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

// Rozdily mezi verzemi Androidu (od 8.0) na jednom miste: vibrace, okraje obrazovky, systemove listy a cteni souboru.

internal fun deviceVibrator(c: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    else c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

/** Vibrace jako dotykova odezva: system na ni uplatni vlastni nastaveni intenzity. */
internal fun Vibrator.vibrateTouch(effect: VibrationEffect) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
    } else {
        vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
    }
}

/** Okraje zabrane systemovymi listami, pripadne i otevrenou klavesnici. */
internal fun systemInsets(insets: WindowInsets, withIme: Boolean = false): Rect {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val types = WindowInsets.Type.systemBars() or (if (withIme) WindowInsets.Type.ime() else 0)
        val i = insets.getInsets(types)
        return Rect(i.left, i.top, i.right, i.bottom)
    }
    return Rect(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
}

internal fun navigationInset(insets: WindowInsets): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) insets.getInsets(WindowInsets.Type.navigationBars()).bottom
    else insets.systemWindowInsetBottom

internal fun consumed(insets: WindowInsets): WindowInsets =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WindowInsets.CONSUMED else insets.consumeSystemWindowInsets()

/** Je nad oknem prave otevrena systemova klavesnice? */
internal fun keyboardShown(v: View): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return v.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
    val frame = Rect()
    v.getWindowVisibleDisplayFrame(frame)
    return v.rootView.height - frame.bottom > v.rootView.height * 0.15f
}

/**
 * Hlasi otevreni a zavreni systemove klavesnice nad pohledem `root`. Pred Androidem 11 ji system neohlasuje, pozna se podle toho,
 * ze viditelna cast okna je vyrazne nizsi nez obrazovka.
 */
internal fun watchIme(root: View, onChange: (Boolean) -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        root.setOnApplyWindowInsetsListener { v, insets ->
            onChange(insets.isVisible(WindowInsets.Type.ime()))
            v.onApplyWindowInsets(insets)
        }
        return
    }
    val frame = Rect()
    var shown = false
    root.viewTreeObserver.addOnGlobalLayoutListener {
        root.getWindowVisibleDisplayFrame(frame)
        val screen = root.rootView.height
        val now = screen > 0 && screen - frame.bottom > screen * 0.15f
        if (now != shown) {
            shown = now
            onChange(now)
        }
    }
}

/** Tmave ikony v navigacni liste na svetlem pozadi (a naopak). */
internal fun lightNavigationBar(window: Window, light: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val flag = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) flag else 0, flag)
    } else {
        val flag = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val old = window.decorView.systemUiVisibility
        window.decorView.systemUiVisibility = if (light) old or flag else old and flag.inv()
    }
}

/** Nejvetsi soubor, ktery se prijme k importu (zaloha, slovnik, zaznam tahu). */
private const val MAX_IMPORT_BYTES = 15 * 1024 * 1024

/** Obsah souboru; null = je vetsi nez `max`. Kdyz nejde otevrit, vyhodi vyjimku. */
internal fun Context.readLimited(uri: Uri, max: Int): ByteArray? =
    (contentResolver.openInputStream(uri) ?: throw IOException("open")).use { it.readUpTo(max + 1) }.takeIf { it.size <= max }

/** Soubor k importu jako text; null pri chybe nebo prilis velkem souboru. Volat mimo hlavni vlakno. */
internal fun Context.readLimitedJson(uri: Uri): String? = try {
    readLimited(uri, MAX_IMPORT_BYTES)?.toString(Charsets.UTF_8)
} catch (e: Throwable) {
    logFail("import: cteni", e)
    null
}

/** Zapise text do souboru, ktery vybral uzivatel (prepise ho); chyba = vyjimka. Volat mimo hlavni vlakno. */
internal fun Context.writeText(uri: Uri, text: String) =
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }

/** Precte nejvyse `max` bajtu ze vstupu. */
internal fun InputStream.readUpTo(max: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
