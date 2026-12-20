package cz.reallyfast

import android.content.res.AssetManager
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build

// Pisma klaves z assets/fonts. Soubory "Nazev-Tloustka.ttf" (aspon dva) tvori jedno pismo "Nazev" s volitelnou tloustkou.

internal object KeyFonts {
    private val STYLES = mapOf(
        "Thin" to 100, "ExtraLight" to 200, "Light" to 300, "Regular" to 400, "Medium" to 500,
        "SemiBold" to 600, "Bold" to 700, "ExtraBold" to 800, "Black" to 900,
    )

    /** Pismo s vice rezy: nazev -> (tloustka, soubor). */
    private var families: Map<String, List<Pair<Int, String>>> = emptyMap()
    private var names: List<String>? = null

    /** Vsechna nabizena pisma (bez systemoveho): rodiny a samostatne soubory. */
    fun list(assets: AssetManager): List<String> {
        names?.let { return it }
        val files = try {
            (assets.list("fonts") ?: emptyArray()).filter { it.endsWith(".ttf", true) || it.endsWith(".otf", true) || it.endsWith(".ttc", true) }
        } catch (_: Throwable) {
            emptyList()
        }
        val grouped = HashMap<String, MutableList<Pair<Int, String>>>()
        for (f in files) {
            val base = f.substringBeforeLast('.')
            val weight = STYLES[base.substringAfterLast('-', "")] ?: continue
            grouped.getOrPut(base.substringBeforeLast('-')) { ArrayList() }.add(weight to f)
        }
        families = grouped.filterValues { it.size > 1 }
        val inFamily = families.values.flatten().map { it.second }.toSet()
        val all = (files.filter { it !in inFamily } + families.keys).sortedBy { it.lowercase() }
        names = all
        return all
    }

    private const val FALLBACK_FILE = "Oxanium-Regular.ttf"

    /**
     * Nacte pismo ze souboru v assets/fonts. Znaky, ktere v nem chybi (napr. hacky a carky), se kresli zaloznim pismem Oxanium
     * (od Androidu 10; na starsim zustava systemove nahradni pismo). Pri chybe vyhodi vyjimku jako createFromAsset.
     */
    fun load(assets: AssetManager, file: String): Typeface {
        if (Build.VERSION.SDK_INT < 29 || file == FALLBACK_FILE) return Typeface.createFromAsset(assets, "fonts/$file")
        return try {
            val main = FontFamily.Builder(Font.Builder(assets, "fonts/$file").build()).build()
            val back = FontFamily.Builder(Font.Builder(assets, "fonts/$FALLBACK_FILE").build()).build()
            Typeface.CustomFallbackBuilder(main).addCustomFallback(back).build()
        } catch (_: Throwable) {
            Typeface.createFromAsset(assets, "fonts/$file")
        }
    }

    /** Ma pismo vic rezu (jde u nej menit tloustka)? */
    fun isFamily(assets: AssetManager, name: String): Boolean {
        list(assets)
        return name in families
    }

    /** Soubor pisma `name` pro tloustku `weight` (u rodiny nejblizsi rez). */
    fun file(assets: AssetManager, name: String, weight: Int): String {
        list(assets)
        val faces = families[name] ?: return name
        return faces.minByOrNull { kotlin.math.abs(it.first - weight) }!!.second
    }
}
