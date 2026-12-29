package cz.reallyfast

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo

// Delsi prace se soubory a s jadrem mimo hlavni vlakno.

/** Kratka prace okno "strpeni" vubec neukaze, aby jen neprobliklo. */
private const val WAIT_SHOWN_AFTER_MS = 250L

/**
 * Udela `work` mimo hlavni vlakno a vysledek preda `done` zpatky na hlavnim; null = nepovedlo se. Dotyky mezitim drzi
 * okno "strpeni" a obrazovka se neotoci (otoceni by ji zalozilo znovu a vysledek by nemel kam prijit).
 */
internal fun <T> Activity.inBackground(work: () -> T?, done: (T?) -> Unit) {
    val orientation = requestedOrientation
    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
    val wait = AlertDialog.Builder(this).setMessage(R.string.backup_working).setCancelable(false).show()
    val window = wait.window
    val dim = window?.attributes?.dimAmount ?: 0f
    window?.setDimAmount(0f)
    window?.decorView?.alpha = 0f
    window?.decorView?.postDelayed({
        window.setDimAmount(dim)
        window.decorView.alpha = 1f
    }, WAIT_SHOWN_AFTER_MS)
    Thread {
        val result = try {
            work()
        } catch (e: Throwable) {
            logFail("na pozadi", e)
            null
        }
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            wait.dismiss()
            requestedOrientation = orientation
            done(result)
        }
    }.start()
}
