package cz.reallyfast

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Kod ke sdileni vzhledu kamaradovi: JSON s vybranymi nastavenimi (viz Rust `share_snapshot`) zabaleny (deflate) a prevedeny na text
 * `FAZT1-...`, ktery se da poslat v obycejne zprave. Zadna sit, jen text.
 */
object ShareCode {
    // Novy zacatek kodu je NICE1-; starsi kody (TOMO1-, FAZT1-) se dal prijimaji beze zmeny.
    private const val PREFIX = "NICE1-"
    private const val MAX_JSON = 64 * 1024
    private val TOKEN = Regex("(?:NICE1|TOMO1|FAZT1)-([A-Za-z0-9_-]+)")

    /** Webova galerie vzhledu; otevira ji prohlizec (aplikace sama internet nema). Po nasazeni webu sem patri jeho adresa. */
    const val GALLERY_URL = "https://galerie.totujestenebylo.cz"

    /** Odkaz, ktery otevre aplikaci (kdyz je nainstalovana) nebo webovou stranku s odkazem do obchodu; kod je za #, na server nejde. */
    fun link(code: String): String = "$GALLERY_URL/k#$code"

    /** Stranka galerie pro pridani klavesnice; kod je za #, na server nejde. */
    fun addLink(code: String): String = "$GALLERY_URL/pridat#$code"

    /**
     * Cast adresy, ve ktere ma byt kod: fragment, jinak posledni dil cesty (`tomovnice://k/KOD`). Null = v adrese nic
     * neni (i samotne `/k`). Jestli je to platny kod, pozna `decode`.
     */
    fun fromAddress(address: String): String? {
        val fragment = address.substringAfter('#', "")
        if (fragment.isNotEmpty()) return fragment
        val path = address.substringBefore('#').substringBefore('?').substringAfter("://", "").substringAfter('/', "")
        return path.trimEnd('/').substringAfterLast('/').takeIf { it.isNotEmpty() && it != "k" }
    }

    /** Adresa aplikace v obchode Google Play. */
    const val STORE_URL = "https://play.google.com/store/apps/details?id=cz.reallyfast"

    fun encode(json: String): String {
        if (json.isEmpty()) return ""
        return try {
            val raw = json.toByteArray(Charsets.UTF_8)
            val d = Deflater(Deflater.BEST_COMPRESSION, true)
            d.setInput(raw)
            d.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!d.finished()) out.write(buf, 0, d.deflate(buf))
            d.end()
            PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
        } catch (_: Throwable) {
            ""
        }
    }

    /** JSON z kodu (kod muze byt kdekoli v textu, okolni slova a mezery se ignoruji); null = v textu zadny platny kod neni. */
    fun decode(text: String): String? {
        val m = TOKEN.find(text) ?: return null
        return try {
            val data = Base64.getUrlDecoder().decode(m.groupValues[1])
            val inf = Inflater(true)
            inf.setInput(data)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > MAX_JSON) {
                    inf.end()
                    return null
                }
            }
            inf.end()
            val s = out.toString("UTF-8")
            if (s.startsWith("{")) s else null
        } catch (_: Throwable) {
            null
        }
    }
}

/**
 * Otevre stranku v "custom tab": uzka lista nad nasi aplikaci, stranku nacita prohlizec (aplikace dal internet nema).
 * Staci hole extras zameru; prohlizec bez podpory je ignoruje a stranku otevre normalne. Vyjimky resi volajici.
 */
fun android.content.Context.openWebCard(url: String) {
    val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
    // Prazdna relace je to, co z obycejneho otevreni dela custom tab.
    val session = android.os.Bundle()
    session.putBinder("android.support.customtabs.extra.SESSION", null)
    i.putExtras(session)
    // Barva listy = barva `bg` aplikace.
    i.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF101012.toInt())
    i.putExtra("androidx.browser.customtabs.extra.COLOR_SCHEME", 2) // tmave
    i.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1) // ukazat nazev stranky
    i.putExtra("androidx.browser.customtabs.extra.SHARE_STATE", 2) // bez tlacitka sdilet
    startActivity(i)
}

/** Webova galerie vzhledu v prohlizeci; bez prohlizece aspon ukaze adresu. */
fun android.content.Context.openGallery() {
    try {
        openWebCard(ShareCode.GALLERY_URL)
    } catch (_: Throwable) {
        notice(ShareCode.GALLERY_URL, long = true)
    }
}
