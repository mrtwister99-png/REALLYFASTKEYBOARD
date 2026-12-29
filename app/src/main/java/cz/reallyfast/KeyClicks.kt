package cz.reallyfast

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

/**
 * Vlastni zvuky klaves: `style` 2 = kratka kliknuti z nahravky (res/raw/key2_*.wav), 3 = vesmirne tony (key3_*.wav, vytvorene
 * syntezou). Pri kazdem stisku se vybere jiny vzorek, mezernik, Enter a mazani berou silnejsi (hlubsi) z nich.
 * SoundPool drzi vzorky v pameti, takze prehrani je bez zpozdeni.
 */
class KeyClicks(context: Context, val style: String = CLICKS) {
    private val raw = if (style == SPACE) RAW_SPACE else RAW_CLICKS
    /** Kliknuti kolisa ve vysce vic, tony jen nepatrne, aby spolu dal ladily. */
    private val bend = if (style == SPACE) 0.01f else 0.08f
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = IntArray(raw.size)
    private val ready = BooleanArray(raw.size)
    private var last = -1
    /** Stisk, ktery prisel driv, nez byl nejaky vzorek nacteny: zahraje se hned po nacteni (-1 = zadny). */
    private var pending = -1
    private var pendingVolume = 1f

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) for (i in ids.indices) if (ids[i] == sampleId) ready[i] = true
            val kind = pending
            if (status == 0 && kind >= 0) {
                pending = -1
                play(kind, pendingVolume)
            }
        }
        for (i in raw.indices) ids[i] = pool.load(context.applicationContext, raw[i], 1)
    }

    /** Prehraje kliknuti pro klavesu druhu `kind` (KeyboardView.KIND_*). */
    fun play(kind: Int, volume: Float = 1f) {
        val heavy = kind == KIND_BACKSPACE || kind == KIND_SPACE || kind == KIND_ENTER
        val from = if (heavy) HEAVY_FROM else 0
        var i = from + Random.nextInt(raw.size - from)
        // Dvakrat stejne kliknuti za sebou by znelo jako zacyklene.
        if (i == last) i = from + (i - from + 1) % (raw.size - from)
        // Vzorky se nacitaji na pozadi: dokud vybrany neni, vezme se kterykoli hotovy.
        if (!ready[i]) i = ready.indexOfFirst { it }
        if (i < 0) {
            pending = kind
            pendingVolume = volume
            return
        }
        last = i
        val rate = 1f + (Random.nextFloat() - 0.5f) * bend
        pool.play(ids[i], volume, volume, 1, 0, rate)
    }

    fun release() {
        pool.release()
    }

    companion object {
        const val CLICKS = "2"
        const val SPACE = "3"
        /** Od tohoto poradi jsou ve vyberu jen silnejsi vzorky; plati pro obe rady RAW_*. */
        private const val HEAVY_FROM = 8

        /** Ma `style` vlastni vzorky? Zvuk 1 hraje system. */
        fun has(style: String): Boolean = style == CLICKS || style == SPACE

        /** Prehravac pro `style`: dosavadni, nebo novy, kdyz se druh zvuku zmenil (stary se uvolni). */
        fun of(context: Context, style: String, now: KeyClicks?): KeyClicks {
            if (now?.style == style) return now
            now?.release()
            return KeyClicks(context, style)
        }

        /** Kliknuti od nejtissiho po nejsilnejsi. */
        private val RAW_CLICKS = intArrayOf(
            R.raw.key2_05, R.raw.key2_02, R.raw.key2_16, R.raw.key2_01,
            R.raw.key2_14, R.raw.key2_04, R.raw.key2_06, R.raw.key2_09,
            R.raw.key2_11, R.raw.key2_03, R.raw.key2_13, R.raw.key2_15,
            R.raw.key2_08, R.raw.key2_12, R.raw.key2_10, R.raw.key2_07,
        )

        /** Osm tonu jedne stupnice pro znaky, za nimi tri hluboke. */
        private val RAW_SPACE = intArrayOf(
            R.raw.key3_01, R.raw.key3_02, R.raw.key3_03, R.raw.key3_04,
            R.raw.key3_05, R.raw.key3_06, R.raw.key3_07, R.raw.key3_08,
            R.raw.key3_09, R.raw.key3_10, R.raw.key3_11,
        )
    }
}
