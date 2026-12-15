package cz.reallyfast

/**
 * Rezim offline diktovani (model Whisper): jazyk, kterym se mluvi, a jazyk, ve kterem se pise.
 * Vybira se klepnutim nad mikrofonem na obrazovce diktovani a pamatuje se.
 */
object DictationMode {
    const val CS_CS = 0
    const val EN_EN = 1
    const val CS_EN = 2
    const val COUNT = 3

    /** Dokud uzivatel nevybral, ridi se rezim jazykem klavesnice. */
    fun default(keyboardLanguage: String): Int = if (keyboardLanguage.startsWith("cs")) CS_CS else EN_EN

    /** Neplatna ulozena hodnota (nebo zadna) se nahradi vychozi. */
    fun resolve(saved: Int, keyboardLanguage: String): Int = if (saved in 0 until COUNT) saved else default(keyboardLanguage)

    fun next(mode: Int): Int = (mode + 1) % COUNT

    /** Jazyk, kterym se mluvi (kod pro Whisper). */
    fun spoken(mode: Int): String = if (mode == EN_EN) "en" else "cs"

    /** Whisper ma mluvenou cestinu prelozit do anglictiny. */
    fun translate(mode: Int): Boolean = mode == CS_EN
}
