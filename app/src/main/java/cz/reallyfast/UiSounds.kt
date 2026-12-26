package cz.reallyfast

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import kotlin.random.Random

/**
 * Zvuky ovladacich prvku aplikace: cvachtani zele na posuvnicich zapnuti / vypnuti prepinace a zafouknuti pri prepnuti vyberu. Vlastni vzorky
 * (res/raw/ui_*.wav), hraji jako systemovy zvuk, takze v tichem rezimu mlci. Nacitaji se s prvnim ovladacim prvkem.
 */
internal object UiSounds {
    private val raw = intArrayOf(R.raw.ui_jelly1, R.raw.ui_jelly2, R.raw.ui_jelly3, R.raw.ui_jelly_end, R.raw.ui_on, R.raw.ui_off, R.raw.ui_slide)
    private val ids = IntArray(raw.size)
    private var pool: SoundPool? = null
    private var lastAt = 0L
    private var last = -1

    /** Nacte vzorky na pozadi (jen poprve), aby prvni pouziti nemelo zpozdeni. */
    fun prepare(context: Context) {
        if (pool != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        for (i in raw.indices) ids[i] = p.load(context.applicationContext, raw[i], 1)
        pool = p
    }

    /** Zele se pohnulo; `pace` 0..1 = jak rychle. Rychlejsi pohyb zni vys a silneji; vola se klidne pri kazde zmene. */
    fun jelly(pace: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < JELLY_GAP_MS) return
        lastAt = now
        var i = Random.nextInt(3)
        if (i == last) i = (i + 1) % 3
        last = i
        val k = pace.coerceIn(0f, 1f)
        play(i, 0.35f + 0.4f * k, 0.88f + 0.32f * k + Random.nextFloat() * 0.08f)
    }

    /** Posuvnik pusten: zele se jeste doklepe. */
    fun jellyEnd() = play(3, 0.6f, 0.96f + Random.nextFloat() * 0.08f)

    fun toggle(on: Boolean) = play(if (on) 4 else 5, 0.7f, 1f)

    /** Prepnuti vyberu: kratke zafouknuti, doprava o neco vyssi nez doleva. */
    fun slide(forward: Boolean) = play(6, 0.6f, (if (forward) 1.08f else 0.9f) + Random.nextFloat() * 0.05f)

    private fun play(i: Int, volume: Float, rate: Float) {
        pool?.play(ids[i], volume, volume, 1, 0, rate)
    }

    private const val JELLY_GAP_MS = 95L
}
