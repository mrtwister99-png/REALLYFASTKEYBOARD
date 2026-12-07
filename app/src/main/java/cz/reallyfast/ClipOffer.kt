package cz.reallyfast

/** Popisek zkopirovaneho textu v liste: znacka podle druhu (odkaz, e-mail, telefon, cislo, text) a kratky nahled. */
object ClipOffer {
    private val URL = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)
    private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val PHONE = Regex("^\\+?[0-9][0-9 ()/-]{6,}$")
    private val NUMBER = Regex("^[0-9][0-9 .,/-]{2,}$")
    private val SPACES = Regex("\\s+")
    private val SCHEME = Regex("^(https?://)?(www\\.)?", RegexOption.IGNORE_CASE)

    /** Nabidka ma smysl jen pro kratky text bez dlouheho zalomeni. */
    fun usable(text: String): Boolean = text.isNotBlank() && text.length <= 300 && text.count { it == '\n' } < 3

    fun label(text: String): String {
        val t = text.trim().replace(SPACES, " ")
        return when {
            URL.matches(t) -> "🔗 " + t.replaceFirst(SCHEME, "").trimEnd('/')
            EMAIL.matches(t) -> "✉ $t"
            PHONE.matches(t) -> "☎ $t"
            NUMBER.matches(t) -> "# $t"
            else -> "📋 $t"
        }
    }
}
