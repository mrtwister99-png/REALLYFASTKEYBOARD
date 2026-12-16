package cz.reallyfast

import android.util.Log

/**
 * Zapise do logu, kde a jaka chyba vznikla. Text vyjimky se zamerne nevypisuje, muze obsahovat psany text
 * nebo obsah zalohy.
 */
internal fun logFail(where: String, e: Throwable) {
    try {
        Log.w("reallyfast", "$where: ${e.javaClass.name}")
    } catch (_: Throwable) {
        // v JVM testech android.util.Log neni
    }
}
