package cz.reallyfast

import java.text.Normalizer

/**
 * Kontrola vlastniho souboru pisma (bez trid Androidu, jde testovat v JVM). Cte jen hlavicku, adresar tabulek
 * a tabulku cmap; kazdy posun a delka se bere bez znamenka a overuje se v Long, poskozeny soubor nikdy nevyhodi vyjimku.
 */
internal object FontFile {
    const val MAX_BYTES = 10 * 1024 * 1024

    private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val ACCENTS = "\u011B\u0161\u010D\u0159\u017E\u00FD\u00E1\u00ED\u00E9\u00FA\u016F\u010F\u0165\u0148"

    /** Znaky, jejichz pritomnost se v pismu overuje. */
    const val CHECKED = LETTERS + DIGITS + ACCENTS

    enum class Status { OK, NO_LETTERS }

    /** `otf` = obrysy CFF (znacka OTTO); `missing` = overovane znaky, ktere pismo nema; `latin` = ma cele a-z. */
    class Info(val status: Status, val otf: Boolean, val missing: String, val latin: Boolean)

    private const val TAG_TRUETYPE = 0x00010000L
    private const val TAG_OTTO = 0x4F54544FL
    private const val TAG_TRUE = 0x74727565L

    /** null = soubor neni pouzitelne pismo .ttf / .otf. */
    fun inspect(data: ByteArray): Info? {
        val size = data.size.toLong()
        if (size < 12 || size > MAX_BYTES) return null
        val magic = u32(data, 0)
        if (magic != TAG_TRUETYPE && magic != TAG_OTTO && magic != TAG_TRUE) return null
        val count = u16(data, 4)
        if (count == 0 || 12L + 16L * count > size) return null
        val tables = HashMap<String, Pair<Long, Long>>()
        for (i in 0 until count) {
            val rec = 12L + 16L * i
            val tag = String(data, rec.toInt(), 4, Charsets.ISO_8859_1)
            val offset = u32(data, rec + 8)
            val length = u32(data, rec + 12)
            if (offset + length > size) return null
            tables[tag] = offset to length
        }
        if (listOf("cmap", "head", "hhea", "hmtx", "maxp").any { it !in tables }) return null
        val outlines = ("glyf" in tables && "loca" in tables) || "CFF " in tables || "CFF2" in tables
        if (!outlines) return null
        val (cmapAt, cmapLen) = tables.getValue("cmap")
        if (cmapLen < 4) return null
        val end = cmapAt + cmapLen
        val records = u16(data, cmapAt + 2)
        if (4L + 8L * records > cmapLen) return null

        // Nejlepsi unicodova podtabulka ve formatu 4 nebo 12.
        var best = 0
        var bestAt = 0L
        var bestFormat = 0
        for (i in 0 until records) {
            val rec = cmapAt + 4 + 8L * i
            val platform = u16(data, rec)
            val encoding = u16(data, rec + 2)
            val at = cmapAt + u32(data, rec + 4)
            if (at + 2 > end) continue
            val rank = when {
                platform == 3 && encoding == 10 -> 4
                platform == 0 && (encoding == 4 || encoding == 6) -> 3
                platform == 3 && encoding == 1 -> 2
                platform == 0 && encoding != 5 -> 1
                else -> 0
            }
            if (rank <= best) continue
            val format = u16(data, at)
            if (format != 4 && format != 12) continue
            best = rank
            bestAt = at
            bestFormat = format
        }

        val missing = StringBuilder()
        for (c in CHECKED) {
            val found = when (bestFormat) {
                4 -> inFormat4(data, bestAt, end, c.code)
                12 -> inFormat12(data, bestAt, end, c.code)
                else -> false
            }
            if (!found) missing.append(c)
        }
        val absent = missing.toString()
        val status = if (LETTERS.all { it in absent }) Status.NO_LETTERS else Status.OK
        return Info(status, magic == TAG_OTTO, absent, LETTERS.none { it in absent })
    }

    /** Format 4: useky (zacatek, konec) s posunem; cte se jen usek, do ktereho znak patri. */
    private fun inFormat4(data: ByteArray, at: Long, end: Long, c: Int): Boolean {
        if (at + 14 > end) return false
        val segments = u16(data, at + 6) / 2
        val ends = at + 14
        val starts = ends + 2L * segments + 2
        val deltas = starts + 2L * segments
        val ranges = deltas + 2L * segments
        if (segments == 0 || ranges + 2L * segments > end) return false
        for (i in 0 until segments) {
            if (u16(data, ends + 2L * i) < c) continue
            val start = u16(data, starts + 2L * i)
            if (start > c) return false
            val delta = u16(data, deltas + 2L * i)
            val rangeAt = ranges + 2L * i
            val range = u16(data, rangeAt)
            if (range == 0) return (c + delta) and 0xFFFF != 0
            val glyphAt = rangeAt + range + 2L * (c - start)
            if (glyphAt + 2 > end) return false
            val glyph = u16(data, glyphAt)
            return glyph != 0 && (glyph + delta) and 0xFFFF != 0
        }
        return false
    }

    /** Format 12: skupiny serazene podle znaku, hleda se pulenim. */
    private fun inFormat12(data: ByteArray, at: Long, end: Long, c: Int): Boolean {
        if (at + 16 > end) return false
        val groups = minOf(u32(data, at + 12), (end - at - 16) / 12)
        var lo = 0L
        var hi = groups - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val g = at + 16 + 12 * mid
            val start = u32(data, g)
            when {
                c < start -> hi = mid - 1
                c > u32(data, g + 4) -> lo = mid + 1
                else -> return u32(data, g + 8) + (c - start) != 0L
            }
        }
        return false
    }

    // Volajici overil, ze cteny usek lezi uvnitr pole.
    private fun u16(data: ByteArray, at: Long): Int {
        val i = at.toInt()
        return ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
    }

    private fun u32(data: ByteArray, at: Long): Long = (u16(data, at).toLong() shl 16) or u16(data, at + 2).toLong()

    /** Nejvetsi delka nazvu souboru v bajtech UTF-8: s predponou "user:" se musi vejit do 64 (viz validate.rs). */
    private const val MAX_NAME_BYTES = 64 - 5

    /**
     * Bezpecny nazev souboru pro nabidnuty `display`: bez cesty, jen pismena, cislice, mezery, '-' a '_';
     * pripona podle skutecneho typu (`otf`). Kdyz uz stejny nazev (bez ohledu na velikost pismen a priponu)
     * je v `taken`, prida " 2", " 3"...
     */
    fun safeName(display: String?, otf: Boolean, taken: Set<String>): String {
        val ext = if (otf) ".otf" else ".ttf"
        var base = Normalizer.normalize(display ?: "", Normalizer.Form.NFC).substringAfterLast('/').substringAfterLast('\\')
        if (base.substringAfterLast('.', "").lowercase() in setOf("ttf", "otf", "ttc", "woff", "woff2")) base = base.substringBeforeLast('.')
        val clean = StringBuilder()
        var i = 0
        while (i < base.length) {
            val cp = base.codePointAt(i)
            i += Character.charCount(cp)
            if (Character.isLetterOrDigit(cp) || cp == '-'.code || cp == '_'.code) clean.appendCodePoint(cp) else clean.append(' ')
        }
        val name = clean.toString().replace(Regex(" +"), " ").trim().ifEmpty { "Font" }
        val used = taken.map { it.substringBeforeLast('.').lowercase() }.toSet()
        var n = 1
        while (true) {
            val suffix = if (n == 1) "" else " $n"
            val candidate = cut(name, MAX_NAME_BYTES - ext.length - suffix.length).trim() + suffix
            if (candidate.lowercase() !in used) return candidate + ext
            n++
        }
    }

    /** Zkrati na nejvyse `max` bajtu UTF-8, znak se nerozdeli. */
    private fun cut(s: String, max: Int): String {
        var bytes = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            bytes += if (cp < 0x80) 1 else if (cp < 0x800) 2 else if (cp < 0x10000) 3 else 4
            if (bytes > max) break
            i += Character.charCount(cp)
        }
        return s.substring(0, i)
    }
}
