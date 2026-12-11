package cz.reallyfast

import java.text.Normalizer
import kotlin.math.ln

// Odhad sily hesla k zaloze. Zamerne prisny: soubor jde otevrit heslem NEBO slovy, takze rozhoduje ta slabsi cesta.

object PasswordStrength {
    const val MIN_LENGTH = 10

    enum class Level { SHORT, COMMON, WEAK, OK, STRONG }

    private val COMMON = listOf(
        "heslo", "password", "qwertz", "qwerty", "asdfgh", "123456", "654321", "111111", "000000", "klavesnice", "keyboard",
        "fazt", "reallyfast", "tomovnice", "brokovnice", "android", "iloveyou", "admin", "letmein", "ahoj", "lasko", "martin", "tomas", "praha", "sparta", "slavia",
    )
    private val RUNS = listOf("abcdefghijklmnopqrstuvwxyz", "01234567890", "qwertzuiop", "qwertyuiop", "asdfghjkl", "yxcvbnm", "zxcvbnm")

    /** Delka, do ktere se opakovane znaky a rady (abcd, 1234, qwer) pocitaji jen zlomkem. */
    private fun effectiveLength(s: String): Double {
        var length = 0.0
        for (i in s.indices) {
            val repeated = i > 0 && s[i] == s[i - 1]
            val inRun = i > 0 && RUNS.any { run -> run.contains("${s[i - 1]}${s[i]}") || run.contains("${s[i]}${s[i - 1]}") }
            length += if (repeated || inRun) 0.25 else 1.0
        }
        return length
    }

    fun rate(password: CharSequence): Level {
        if (password.length < MIN_LENGTH) return Level.SHORT
        val s = password.toString()
        val plain = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        var rest = plain
        for (word in COMMON) rest = rest.replace(word, "")
        if (rest != plain && rest.length < 6) return Level.COMMON
        var pool = 0
        if (s.any { it in 'a'..'z' }) pool += 26
        if (s.any { it in 'A'..'Z' }) pool += 26
        if (s.any { it.isDigit() }) pool += 10
        if (s.any { it !in 'a'..'z' && it !in 'A'..'Z' && !it.isDigit() }) pool += 33
        val bits = effectiveLength(plain) * ln(pool.coerceAtLeast(2).toDouble()) / ln(2.0)
        return when {
            bits < 45 -> Level.WEAK
            bits < 70 -> Level.OK
            else -> Level.STRONG
        }
    }

    fun accepted(level: Level): Boolean = level == Level.OK || level == Level.STRONG
}
