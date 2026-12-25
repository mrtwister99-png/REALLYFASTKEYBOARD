package cz.reallyfast

import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

private const val SAMPLE_TIMES = 5
private const val SAMPLE_GAP_MS = 260L

/** Rozcestnik Soukromi a system: ghost mode, zaloha, zvuk a veci kolem aplikace. */
class PrivacyActivity : HubScreen() {
    override val titleRes = R.string.hub_privacy
    override val descRes = R.string.hub_privacy_desc
    override val tabs = listOf(R.string.tab_privacy, R.string.tab_backup, R.string.tab_sound, R.string.tab_app)

    private var clickPreview: KeyClicks? = null

    private val soundHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Vybrany zvuk zahraje petkrat za sebou s kratkou pauzou (nove klepnuti zacne znovu). */
    private fun playSamples(times: Int) {
        soundHandler.removeCallbacksAndMessages(null)
        for (i in 0 until times) soundHandler.postDelayed({ playSample() }, i * SAMPLE_GAP_MS)
    }

    private fun playSample() {
        val s = RustBridge.settings
        val volume = s.soundVolume / 100f
        try {
            if (s.soundStyle == "2") (clickPreview ?: KeyClicks(this).also { clickPreview = it }).play(KIND_CHAR, volume)
            else (getSystemService(AUDIO_SERVICE) as? AudioManager)?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.6f * volume)
        } catch (_: Throwable) {
            // zvuk neni dulezity
        }
    }

    override fun onStop() {
        soundHandler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    override fun onDestroy() {
        soundHandler.removeCallbacksAndMessages(null)
        clickPreview?.release()
        clickPreview = null
        super.onDestroy()
    }

    override fun onSettingUpdated(key: String, value: Any) {
        // Vyber zvuku: hned ho ukazat; po zmene hlasitosti staci jednou.
        if (key == "sound_style") playSamples(SAMPLE_TIMES)
        if (key == "sound_volume") playSamples(1)
        // Zapnuti zvuku pri ztlumenem telefonu: rict hned, proc nebude slyset.
        if (key == "sound_enabled" && value == true) {
            val am = getSystemService(AUDIO_SERVICE) as? AudioManager
            if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) notice(R.string.sound_muted, long = true)
        }
    }

    private var statusHint: TextView? = null

    /** Po vyberu klavesnice v systemovem dialogu se stav prepise. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) statusHint?.setText(setupStatus())
    }

    /** Stav klavesnice v systemu: aktivni, jen povolena, nebo vypnuta. */
    private fun setupStatus(): Int {
        val current = SystemSettings.Secure.getString(contentResolver, SystemSettings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        if (current.startsWith("$packageName/")) return R.string.setup_status_active
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        return if (imm.enabledInputMethodList.any { it.packageName == packageName }) R.string.setup_status_enabled else R.string.setup_status_disabled
    }

    override fun buildTab(tab: Int, box: LinearLayout) {
        when (tab) {
            0 -> {
                var s = section(box, getString(R.string.privacy_ghost_title))
                s.addView(label(getString(R.string.privacy_ghost_text), 14f).also { it.setPadding(0, dp(8f), 0, dp(8f)) }, rowParams())
                s = section(box, getString(R.string.tab_privacy))
                switchRow(s, R.string.learn_from_typing, "learn_from_typing")
                hintText(s, getString(R.string.privacy_sensitive))
                buttonRow(s, getString(R.string.about_privacy_policy), accent) { startActivity(Intent(this, AboutActivity::class.java)) }
            }
            1 -> {
                val s = section(box, getString(R.string.tab_backup))
                hintText(s, getString(R.string.backup_privacy))
                buttonRow(s, getString(R.string.backup_open), accent) { startActivity(Intent(this, BackupActivity::class.java)) }
                buttonRow(s, getString(R.string.share_design), accent) {
                    startActivity(Intent(this, AppearanceActivity::class.java).putExtra(AppearanceActivity.EXTRA_ACTION, AppearanceActivity.ACTION_SHARE))
                }
            }
            2 -> {
                val s = section(box, getString(R.string.sec_feedback))
                sliderRow(s, R.string.vibration, "vibration_ms", 0, 50, 1) {
                    if (it == 0) getString(R.string.unit_off) else getString(R.string.unit_ms, it)
                }
                switchRow(s, R.string.sound_enabled, "sound_enabled", hintRes = R.string.sound_enabled_hint)
                sliderRow(s, R.string.sound_volume, "sound_volume", 10, 100, 1, 10) { getString(R.string.unit_percent, it) }
                // Vyber druhu zvuku rovnou zvuk zapne: jinak by ukazka hrala, ale klavesnice mlcela.
                choiceRow(s, R.string.sound_style, listOf("1", "2"), listOf(getString(R.string.sound_style_1), getString(R.string.sound_style_2)),
                    { RustBridge.settings.json.optString("sound_style", "1") }, { updateAll("sound_enabled" to true, "sound_style" to it) }, "sound_style")
            }
            else -> {
                var s = section(box, getString(R.string.sec_setup))
                statusHint = hintText(s, getString(setupStatus()))
                buttonRow(s, getString(R.string.setup_enable), accent) { startActivity(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS)) }
                buttonRow(s, getString(R.string.setup_select), accent) { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
                uiLanguageRow(s)
                s = section(box, getString(R.string.sec_about))
                buttonRow(s, getString(R.string.sec_about), accent) { startActivity(Intent(this, AboutActivity::class.java)) }
            }
        }
    }
}
