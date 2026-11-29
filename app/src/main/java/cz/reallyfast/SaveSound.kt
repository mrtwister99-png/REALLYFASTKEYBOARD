package cz.reallyfast

import android.content.Context
import android.media.MediaPlayer

/** Zvuk pri ulozeni v nastaveni (res/raw/save.mp3); prehraje se jednou a hned se uvolni. */
object SaveSound {
    fun play(ctx: Context) {
        try {
            val mp = MediaPlayer.create(ctx.applicationContext, R.raw.save) ?: return
            mp.setOnCompletionListener { it.release() }
            mp.setOnErrorListener { p, _, _ ->
                p.release()
                true
            }
            mp.start()
        } catch (_: Throwable) {
            // zvuk neni dulezity
        }
    }
}
