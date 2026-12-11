package cz.reallyfast

import android.content.res.AssetManager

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
