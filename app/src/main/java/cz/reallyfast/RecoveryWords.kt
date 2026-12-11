package cz.reallyfast

import android.content.Context
import java.security.MessageDigest
import java.text.Normalizer

// 12 slov k zaloze: 128 bitu nahody a 4 bity kontrolniho souctu, kazde slovo 11 bitu (jako BIP-39, vlastni cesky seznam).
// Seznam (assets/recovery-words.txt) je soucast formatu zalohy: slova ani jejich poradi se NIKDY nemeni.

object RecoveryWords {
    const val COUNT = 12
    const val ENTROPY_BYTES = 16
    private const val LIST_SIZE = 2048

    fun parseList(text: String): List<String> {
        val list = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        require(list.size == LIST_SIZE) { "seznam slov je poskozeny" }
        return list
    }

    fun load(context: Context): List<String> =
        parseList(context.assets.open("recovery-words.txt").use { it.readBytes().toString(Charsets.UTF_8) })

    private fun checksum(entropy: ByteArray): Int = (MessageDigest.getInstance("SHA-256").digest(entropy)[0].toInt() and 0xff) shr 4

    fun encode(entropy: ByteArray, list: List<String>): List<String> {
        require(entropy.size == ENTROPY_BYTES)
        val sum = checksum(entropy)
        fun bit(i: Int): Int = if (i < 128) (entropy[i / 8].toInt() shr (7 - i % 8)) and 1 else (sum shr (131 - i)) and 1
        return (0 until COUNT).map { w ->
            var index = 0
            for (b in 0 until 11) index = (index shl 1) or bit(w * 11 + b)
            list[index]
        }
    }

    /** Napsana slova: mala pismena bez diakritiky, oddelovac je cokoli jineho nez pismeno (i cisla poradi). */
    fun split(text: String): List<String> {
        val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return plain.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    }

    /** 12 slov zpet na nahodu; null = jiny pocet, nezname slovo nebo nesedi kontrolni soucet. */
    fun decode(words: List<String>, list: List<String>): ByteArray? {
        if (words.size != COUNT) return null
        val entropy = ByteArray(ENTROPY_BYTES)
        var sum = 0
        for ((w, word) in words.withIndex()) {
            val index = list.indexOf(word)
            if (index < 0) return null
            for (b in 0 until 11) {
                val bit = (index shr (10 - b)) and 1
                val i = w * 11 + b
                if (i < 128) entropy[i / 8] = (entropy[i / 8].toInt() or (bit shl (7 - i % 8))).toByte()
                else sum = (sum shl 1) or bit
            }
        }
        return if (sum == checksum(entropy)) entropy else null
    }
}
