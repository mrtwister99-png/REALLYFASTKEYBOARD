package cz.reallyfast

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Jazyk rozhrani aplikace (cesky / anglicky), nezavisly na jazyce systemu; vychozi je cesky.
 * Obrazovky ho berou pres `wrap` v attachBaseContext, klavesnice (sluzba) pres `applyTo` pri zobrazeni.
 */
object UiLang {
    private const val PREFS = "ui_lang"
    private const val KEY = "lang"
    const val CS = "cs"
    const val EN = "en"

    fun get(ctx: Context): String {
        val v = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, CS)
        return if (v == EN) EN else CS
    }

    fun set(ctx: Context, lang: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, if (lang == EN) EN else CS).apply()
    }

    /** Kontext se zvolenym jazykem pro obrazovky (attachBaseContext). */
    fun wrap(base: Context): Context {
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag(get(base)))
        return base.createConfigurationContext(cfg)
    }

    /** Prepne zdroje sluzby (klavesnice) na zvoleny jazyk; vraci true, pokud se jazyk zmenil. */
    @Suppress("DEPRECATION")
    fun applyTo(service: Context, applied: String): Boolean {
        val lang = get(service)
        if (lang == applied) return false
        val cfg = Configuration(service.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag(lang))
        service.resources.updateConfiguration(cfg, service.resources.displayMetrics)
        return true
    }
}
