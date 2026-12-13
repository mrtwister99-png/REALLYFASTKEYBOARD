package cz.reallyfast

import android.content.Intent
import android.graphics.Typeface
import org.json.JSONObject
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** O aplikaci: nazev, strucny popis, soukromi a verze jadra. */
class AboutActivity : SubScreen() {
    private var tally: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.sec_about)

        // Za nazvem je aktualni verze (mensim pismem v dimmed barve).
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (_: Throwable) {
            ""
        }
        val title = android.text.SpannableString(if (version.isEmpty()) getString(R.string.about_title) else getString(R.string.about_title) + "  v" + version)
        if (version.isNotEmpty()) {
            val from = getString(R.string.about_title).length
            title.setSpan(android.text.style.RelativeSizeSpan(0.42f), from, title.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            title.setSpan(android.text.style.ForegroundColorSpan(dim), from, title.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val name = label(title, 34f, accent)
        name.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        name.setPadding(dp(6f), dp(18f), 0, 0)
        container.addView(name, rowParams())
        val tag = label(getString(R.string.about_tagline), 14f, dim)
        tag.setPadding(dp(6f), 0, 0, 0)
        container.addView(tag, rowParams())

        val box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(22f) }
        for (id in intArrayOf(R.string.about_p1, R.string.about_p2, R.string.about_p3, R.string.about_p4)) {
            val p = label(getString(id), 15f)
            p.setLineSpacing(0f, 1.15f)
            p.setPadding(0, dp(10f), 0, dp(6f))
            box.addView(p, rowParams())
        }
        val privacy = label(getString(R.string.about_privacy), 14f)
        privacy.setPadding(0, dp(10f), 0, dp(10f))
        box.addView(privacy, rowParams())
        // Autori pisem klaves.
        val fonts = label(getString(R.string.about_fonts), 13f, dim)
        fonts.setLineSpacing(0f, 1.15f)
        fonts.setPadding(0, dp(4f), 0, dp(10f))
        box.addView(fonts, rowParams())
        // Svobodny software: zdroje dat, odkaz na zdrojovy kod teto verze a plne zneni licenci.
        val data = label(getString(R.string.about_data), 13f, dim)
        data.setLineSpacing(0f, 1.15f)
        data.setPadding(0, 0, 0, dp(10f))
        box.addView(data, rowParams())
        buttonRow(box, getString(R.string.about_source), accent) { openSource(version) }
        buttonRow(box, getString(R.string.about_licenses), accent) { showLicenses() }

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(6f), dp(18f), dp(6f), 0)
        val face = ImageView(this)
        face.setImageResource(R.drawable.guest)
        face.scaleType = ImageView.ScaleType.FIT_CENTER
        face.setOnClickListener { if (Lantern.face(this)) startActivity(Intent(this, AppearanceActivity::class.java)) }
        face.setOnLongClickListener {
            Tide.moon(this)
            true
        }
        row.addView(face, LinearLayout.LayoutParams(dp(28f), dp(28f)))
        val count = label(Tide.tally(this), 14f, dim)
        count.setPadding(dp(10f), 0, 0, 0)
        row.addView(count, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        tally = count
        container.addView(row, rowParams())

        val info = label(coreInfo(), 12f, dim)
        info.setPadding(dp(6f), dp(16f), dp(6f), 0)
        container.addView(info, rowParams())
        // Misto pod "?", aby neprekryvalo posledni radek.
        container.setPadding(dp(16f), dp(20f), dp(16f), dp(90f))
        addHelpButton(getString(R.string.support_open)) { showSupport() }
    }

    /** Stav jadra slozeny z JSON podle jazyka rozhrani. */
    private fun coreInfo(): String = try {
        val o = JSONObject(RustBridge.info())
        val list = o.getJSONArray("dicts")
        val dicts = (0 until list.length()).joinToString(", ") {
            val d = list.getJSONObject(it)
            getString(R.string.core_info_dict, d.getString("lang"), d.getInt("words"))
        }
        getString(
            R.string.core_info, o.getString("version"), dicts.ifEmpty { getString(R.string.core_info_no_dict) },
            o.getInt("user_words"), getString(if (o.getBoolean("db")) R.string.core_info_db_ok else R.string.core_info_db_missing),
        )
    } catch (_: Exception) {
        ""
    }

    override fun onResume() {
        super.onResume()
        tally?.text = Tide.tally(this)
    }

    /** Zdrojovy kod prave teto verze otevre prohlizec (aplikace sama internet nema). */
    private fun openSource(version: String) {
        val url = if (version.isEmpty()) SOURCE_URL else "$SOURCE_URL/tree/v$version"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (_: Throwable) {
            android.widget.Toast.makeText(this, url, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Plne zneni licenci ze souboru v aplikaci. */
    private fun showLicenses() {
        val body = try {
            assets.open("licenses.txt").bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            SOURCE_URL
        }
        val view = label(body, 11f, dim)
        view.setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.about_licenses)
            .setView(android.widget.ScrollView(this).apply { addView(view) })
            .setPositiveButton(R.string.notice_ok, null)
            .show()
    }

    private companion object {
        const val SOURCE_URL = "https://github.com/mrtwister99-png/REALLYFASTKEYBOARD"
    }
}
