package cz.reallyfast

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import org.json.JSONArray
import org.json.JSONObject

// Nahled pred obnovou: co soubor prinese. Makra, povely, opravy a pripnute texty cele, odkazy a e-maily zvyraznene.

private const val MAX_LINES = 300
private const val LINK_COLOR = 0xFFFF9F1C.toInt()

private val LINK = Regex(
    "(?i)(https?://\\S+|www\\.\\S+|[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}|" +
        "\\b[a-z0-9-]+(\\.[a-z0-9-]+)*\\.(com|cz|sk|net|org|info|io|app|dev|xyz|top|ru|cn|me|eu|de|uk|co|link|click)\\b(/\\S*)?)",
)

/** Useky textu, ktere vypadaji jako odkaz nebo e-mail. */
internal fun findLinks(text: String): List<IntRange> = LINK.findAll(text).map { it.range }.toList()

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** Sestavi text nahledu ze (jiz rozsifrovane) zalohy; null = neni to zaloha teto aplikace. */
internal fun importPreview(context: Context, json: String): CharSequence? {
    val o = try {
        JSONObject(json)
    } catch (_: Throwable) {
        return null
    }
    if (o.optString("app") != "reallyFAST") return null
    val out = SpannableStringBuilder()
    var links = 0

    fun heading(s: String) {
        if (out.isNotEmpty()) out.append('\n')
        val from = out.length
        out.append(s).append('\n')
        out.setSpan(StyleSpan(Typeface.BOLD), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        out.setSpan(RelativeSizeSpan(1.08f), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    fun lines(title: Int, items: List<String>) {
        if (items.isEmpty()) return
        heading(context.getString(title, items.size))
        for (item in items.take(MAX_LINES)) {
            val from = out.length
            out.append("• ").append(item).append('\n')
            for (r in findLinks(item)) {
                links++
                val start = from + 2 + r.first
                val end = from + 2 + r.last + 1
                out.setSpan(ForegroundColorSpan(LINK_COLOR), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (items.size > MAX_LINES) out.append(context.getString(R.string.preview_more, items.size - MAX_LINES)).append('\n')
    }

    if (o.optJSONObject("settings") != null) heading(context.getString(R.string.preview_settings))
    lines(R.string.preview_macros, o.optJSONArray("macros").objects().map {
        val shortcut = it.optString("shortcut")
        it.optString("name") + (if (shortcut.isEmpty()) "" else " ($shortcut)") + ": " + it.optString("text")
    })
    lines(R.string.preview_voice, o.optJSONArray("voice").objects().map {
        val text = it.optString("text")
        it.optString("phrase") + " → " + it.optString("action") + (if (text.isEmpty()) "" else ": $text")
    })
    lines(R.string.preview_corrections, o.optJSONArray("corrections").objects().filter { it.optString("good").isNotEmpty() }.map {
        it.optString("bad") + " → " + it.optString("good")
    })
    val clips = o.optJSONArray("pinned_clips")
    lines(R.string.preview_clips, if (clips == null) emptyList() else (0 until clips.length()).map { clips.optString(it) })
    val words = o.optJSONObject("user")?.optJSONArray("words")?.length() ?: 0
    if (words > 0) heading(context.getString(R.string.preview_words, words))
    val swipes = o.optJSONArray("swipe_log")?.length() ?: 0
    if (swipes > 0) heading(context.getString(R.string.preview_swipes, swipes))
    if (out.isEmpty()) heading(context.getString(R.string.preview_empty))

    if (links > 0) {
        val warning = context.getString(R.string.preview_links, links) + "\n\n"
        out.insert(0, warning)
        out.setSpan(ForegroundColorSpan(LINK_COLOR), 0, warning.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        out.setSpan(StyleSpan(Typeface.BOLD), 0, warning.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return out
}
