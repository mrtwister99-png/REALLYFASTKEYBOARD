package cz.reallyfast

/** Rozpoznani druhu zkopirovaneho textu (odkaz, e-mail, telefon, cislo) a jeho popisek v liste. */
object ClipOffer {
    enum class Kind { LINK, EMAIL, PHONE, NUMBER, TEXT }

    private val URL = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)
    private val BARE_URL = Regex("^([a-z0-9-]+\\.)+(cz|sk|com|net|org|eu|io|info|de|uk|app|dev|me|tv|be|ly|gl|co)([/?#]\\S*)?$", RegexOption.IGNORE_CASE)
    private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val PHONE = Regex("^\\+?[0-9][0-9 ()/-]{6,}$")
    private val IBAN = Regex("^[A-Za-z]{2}[0-9]{2}[A-Za-z0-9 ]{10,30}$")
    private val NUMBER = Regex("^[0-9][0-9 .,/-]{2,}$")
    private val SPACES = Regex("\\s+")
    private val SCHEME = Regex("^(https?://)?(www\\.)?", RegexOption.IGNORE_CASE)

    /** Nabidka ma smysl jen pro kratky text bez dlouheho zalomeni. */
    fun usable(text: String): Boolean = text.isNotBlank() && text.length <= 300 && text.count { it == '\n' } < 3

    fun kind(text: String): Kind {
        val t = text.trim().replace(SPACES, " ")
        if (URL.matches(t) || BARE_URL.matches(t)) return Kind.LINK
        if (EMAIL.matches(t)) return Kind.EMAIL
        if (PHONE.matches(t) && !t.contains('/')) {
            val digits = t.count { it.isDigit() }
            // Telefon: s predvolbou, nebo devitimistne (ceske); delsi rady cisel jsou spis ucty a kody.
            if (digits in 9..13 && (t.startsWith("+") || t.startsWith("00") || digits == 9)) return Kind.PHONE
        }
        if (IBAN.matches(t) || NUMBER.matches(t)) return Kind.NUMBER
        return Kind.TEXT
    }

    fun label(text: String): String {
        val t = text.trim().replace(SPACES, " ")
        return when (kind(text)) {
            Kind.LINK -> "🔗 " + t.replaceFirst(SCHEME, "").trimEnd('/')
            Kind.EMAIL -> "✉ $t"
            Kind.PHONE -> "☎ $t"
            Kind.NUMBER -> "# $t"
            Kind.TEXT -> "📋 $t"
        }
    }
}
