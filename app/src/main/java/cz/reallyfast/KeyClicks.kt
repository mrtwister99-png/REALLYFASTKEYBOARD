package cz.reallyfast

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

/**
 * Zvuk kláves 2: kratka kliknuti ze vlastni nahravky (res/raw/key2_*.wav). Pri kazdem stisku se vybere jine,
 * mezernik, Enter a mazani berou nejsilnejsi z nich. SoundPool drzi vzorky v pameti, takze prehrani je bez zpozdeni.
 */
class KeyClicks(context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = IntArray(RAW.size)
    private val ready = BooleanArray(RAW.size)
    private var last = -1
    /** Stisk, ktery prisel driv, nez byl nejaky vzorek nacteny: zahraje se hned po nacteni (-1 = zadny). */
    private var pending = -1

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) for (i in ids.indices) if (ids[i] == sampleId) ready[i] = true
            val kind = pending
            if (status == 0 && kind >= 0) {
                pending = -1
                play(kind)
            }
        }
        for (i in RAW.indices) ids[i] = pool.load(context.applicationContext, RAW[i], 1)
    }

    /** Prehraje kliknuti pro klavesu druhu `kind` (KeyboardView.KIND_*). */
    fun play(kind: Int, volume: Float = 1f) {
        val heavy = kind == KeyboardView.KIND_BACKSPACE || kind == KeyboardView.KIND_SPACE || kind == KeyboardView.KIND_ENTER
        val from = if (heavy) HEAVY_FROM else 0
        var i = from + Random.nextInt(RAW.size - from)
        // Dvakrat stejne kliknuti za sebou by znelo jako zacyklene.
        if (i == last) i = from + (i - from + 1) % (RAW.size - from)
        // Vzorky se nacitaji na pozadi: dokud vybrany neni, vezme se kterykoli hotovy.
        if (!ready[i]) i = ready.indexOfFirst { it }
        if (i < 0) {
            pending = kind
            return
        }
        last = i
        val rate = 0.96f + Random.nextFloat() * 0.08f
        pool.play(ids[i], volume, volume, 1, 0, rate)
    }

    fun release() {
        pool.release()
    }

    private companion object {
        /** Od tohoto poradi jsou ve vyberu jen silnejsi kliknuti (viz razeni v RAW). */
        const val HEAVY_FROM = 8
        /** Vzorky od nejtissiho po nejsilnejsi. */
        val RAW = intArrayOf(
            R.raw.key2_05, R.raw.key2_02, R.raw.key2_16, R.raw.key2_01,
            R.raw.key2_14, R.raw.key2_04, R.raw.key2_06, R.raw.key2_09,
            R.raw.key2_11, R.raw.key2_03, R.raw.key2_13, R.raw.key2_15,
            R.raw.key2_08, R.raw.key2_12, R.raw.key2_10, R.raw.key2_07,
        )
    }
}
