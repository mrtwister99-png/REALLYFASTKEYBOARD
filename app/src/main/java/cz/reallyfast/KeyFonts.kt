package cz.reallyfast

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.annotation.SuppressLint
import android.annotation.TargetApi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

// Pisma klaves z assets/fonts. Soubory "Nazev-Tloustka.ttf" (aspon dva) tvori jedno pismo "Nazev" s volitelnou tloustkou.
// Vlastni pisma uzivatele lezi ve filesDir/fonts a v nastaveni maji predponu "user:".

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
            withFallback(assets, Font.Builder(assets, "fonts/$file").build())
        } catch (_: Throwable) {
            Typeface.createFromAsset(assets, "fonts/$file")
        }
    }

    /** Pismo `main` doplnene o Oxanium pro znaky, ktere v nem chybi. */
    @SuppressLint("UseRequiresApi")
    @TargetApi(29)
    private fun withFallback(assets: AssetManager, main: Font): Typeface {
        val back = FontFamily.Builder(Font.Builder(assets, "fonts/$FALLBACK_FILE").build()).build()
        return Typeface.CustomFallbackBuilder(FontFamily.Builder(main).build()).addCustomFallback(back).build()
    }

    // ------------------------------------------------------------------ vlastni pisma uzivatele

    /** Predpona hodnoty `key_font` pro vlastni pismo (musi sedet s USER_FONT_PREFIX v settings.rs). */
    const val USER_PREFIX = "user:"

    fun isUser(name: String) = name.startsWith(USER_PREFIX)

    fun userDir(context: Context) = File(context.filesDir, "fonts")

    fun userFile(context: Context, name: String) = File(userDir(context), name.removePrefix(USER_PREFIX))

    private fun isFontName(file: String) = file.endsWith(".ttf", true) || file.endsWith(".otf", true)

    /** Vlozena pisma (nazvy s predponou), serazena podle nazvu. */
    fun userList(context: Context): List<String> =
        (userDir(context).list() ?: emptyArray()).filter { isFontName(it) }.sortedBy { it.lowercase() }.map { USER_PREFIX + it }

    /** Nazev pisma pro zobrazeni: bez predpony a pripony. */
    fun title(name: String) = name.removePrefix(USER_PREFIX).substringBeforeLast('.')

    /** Nacte vlozene pismo (se stejnym zaloznim pismem jako `load`); poskozeny nebo chybejici soubor vyhodi vyjimku. */
    fun loadUser(context: Context, name: String): Typeface = faceFromFile(context, userFile(context, name))

    private fun faceFromFile(context: Context, file: File): Typeface {
        if (Build.VERSION.SDK_INT >= 29) return withFallback(context.assets, Font.Builder(file).build())
        return Typeface.Builder(file).build() ?: throw IOException("font")
    }

    enum class ImportStatus { OK, NOT_A_FONT, NO_LETTERS, TOO_BIG, FAILED }

    /** `name` (s predponou) a `missing` (chybejici znaky) jen pri OK. */
    class Imported(val status: ImportStatus, val name: String = "", val missing: String = "")

    /** Zkopiruje vybrany soubor mezi vlastni pisma. Vola se mimo hlavni vlakno. */
    fun importUser(context: Context, uri: Uri): Imported {
        var tmp: File? = null
        return try {
            val data = readLimited(context, uri) ?: return Imported(ImportStatus.TOO_BIG)
            val info = FontFile.inspect(data) ?: return Imported(ImportStatus.NOT_A_FONT)
            if (info.status == FontFile.Status.NO_LETTERS) return Imported(ImportStatus.NO_LETTERS)
            val have = userList(context)
            // Stejny obsah uz tu je: druha kopie se nedela.
            have.firstOrNull { userFile(context, it).let { f -> f.length() == data.size.toLong() && f.readBytes().contentEquals(data) } }
                ?.let { return Imported(ImportStatus.OK, it, info.missing) }
            val dir = userDir(context)
            dir.mkdirs()
            val file = File.createTempFile("import", ".tmp", dir)
            tmp = file
            file.writeBytes(data)
            // Zkusebni nacteni a kresleni: vadne pismo selze tady, ne az v klavesnici.
            tryDraw(faceFromFile(context, file))
            val name = FontFile.safeName(displayName(context, uri), info.otf, have.map { it.removePrefix(USER_PREFIX) }.toSet())
            if (!file.renameTo(File(dir, name))) return Imported(ImportStatus.FAILED)
            Imported(ImportStatus.OK, USER_PREFIX + name, info.missing)
        } catch (_: Throwable) {
            Imported(ImportStatus.FAILED)
        } finally {
            // Po prejmenovani uz docasny soubor neni; jinak se smaze.
            tmp?.delete()
        }
    }

    fun deleteUser(context: Context, name: String) {
        userFile(context, name).delete()
    }

    /** Obsah souboru; null = vetsi nez FontFile.MAX_BYTES. */
    private fun readLimited(context: Context, uri: Uri): ByteArray? {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("open")
        input.use {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) return out.toByteArray()
                if (out.size() + n > FontFile.MAX_BYTES) return null
                out.write(buffer, 0, n)
            }
        }
    }

    private fun displayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Throwable) {
        null
    } ?: uri.lastPathSegment

    private fun tryDraw(face: Typeface) {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = face
        paint.textSize = 40f
        for (c in FontFile.CHECKED) {
            val s = c.toString()
            paint.measureText(s)
            canvas.drawText(s, 8f, 48f, paint)
        }
        bitmap.recycle()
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
