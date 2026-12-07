package cz.reallyfast

import android.content.Context

/** Pocitadlo slov napsanych tahem; jen cislo v telefonu, zadne texty. */
object SwipeStats {
    private const val FILE = "stats"
    private const val KEY = "swipe_words"

    fun count(context: Context): Int = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY, 0)

    fun add(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY, prefs.getInt(KEY, 0) + 1).apply()
    }
}
