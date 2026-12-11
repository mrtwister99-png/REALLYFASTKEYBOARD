package cz.reallyfast

import android.content.Context
import android.media.MediaPlayer

/** Zvuky uvodu: vystrel (res/raw/strela.mp3) a nabiti (res/raw/nabiti.mp3). Prehravace se pripravi dopredu a po uvodu uvolni. */
internal class IntroSound(context: Context) {
    private val ctx = context.applicationContext
    private val players = arrayOfNulls<MediaPlayer>(2)

    init {
        players[SHOT] = open(R.raw.strela)
        players[RELOAD] = open(R.raw.nabiti)
    }

    private fun open(res: Int): MediaPlayer? = try {
        MediaPlayer.create(ctx, res)
    } catch (_: Throwable) {
        null
    }

    fun play(which: Int) {
        try {
            players[which]?.start()
        } catch (_: Throwable) {
            // zvuk neni dulezity
        }
    }

    fun release() {
        for (i in players.indices) {
            try {
                players[i]?.release()
            } catch (_: Throwable) {
            }
            players[i] = null
        }
    }

    companion object {
        const val SHOT = 0
        const val RELOAD = 1
    }
}
