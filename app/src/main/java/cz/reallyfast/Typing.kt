package cz.reallyfast

import android.media.AudioManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.Toast
import java.util.Locale

/** Psani: opravy a navrhy, swipe, odezva (vibrace, zvuk, dlouhy stisk) a gesta. */
class TypingActivity : SettingsScreen() {
    private var clickPreview: KeyClicks? = null

    override fun onDestroy() {
        clickPreview?.release()
        clickPreview = null
        super.onDestroy()
    }


    override fun onSettingUpdated(key: String, value: Any) {
        // Vyber zvuku: hned ho ukazat.
        if (key == "sound_style") {
            if (value == "2") {
                try {
                    (clickPreview ?: KeyClicks(this).also { clickPreview = it }).play(KeyboardView.KIND_CHAR)
                } catch (_: Throwable) {
                    // zvuk neni dulezity
                }
            } else {
                (getSystemService(AUDIO_SERVICE) as? AudioManager)?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.6f)
            }
        }
        // Zapnuti zvuku pri ztlumenem telefonu: rict hned, proc nebude slyset.
        if (key == "sound_enabled" && value == true) {
            val am = getSystemService(AUDIO_SERVICE) as? AudioManager
            if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                Toast.makeText(this, R.string.sound_muted, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        scroll.fitsSystemWindows = true
        val container = contentColumn()
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)
        title(container, getString(R.string.typing_open))

        // Psani
        var box = section(container, getString(R.string.sec_typing))
        switchRow(box, R.string.autocorrect, "autocorrect")
        switchRow(box, R.string.auto_replace, "auto_replace", hintRes = R.string.auto_replace_hint)
        switchRow(box, R.string.auto_diacritics, "auto_diacritics", hintRes = R.string.auto_diacritics_hint)
        switchRow(box, R.string.predictions, "predictions")
        switchRow(box, R.string.show_suggestions, "show_suggestions")
        switchRow(box, R.string.auto_capitalize, "auto_capitalize")
        switchRow(box, R.string.double_space_to_period, "double_space_to_period")
        switchRow(box, R.string.learn_from_typing, "learn_from_typing")

        // Swipe
        box = section(container, getString(R.string.sec_swipe))
        switchRow(box, R.string.swipe_enabled, "swipe_enabled")
        sliderRow(box, R.string.swipe_sensitivity, "swipe_sensitivity", 50, 150, 100) { String.format(Locale.getDefault(), "%.2f", it / 100f) }
        switchRow(box, R.string.swipe_adapt, "swipe_adapt")
        // Ladeni: jen prepinac, export a smazani zaznamu jsou v Zaloze a obnove.
        switchRow(box, R.string.swipe_log, "swipe_log", R.string.swipe_log_hint, 10000)
        buttonRow(box, getString(R.string.swipe_adapt_reset), danger) {
            confirmDanger(getString(R.string.swipe_adapt_reset_confirm), getString(R.string.swipe_adapt_reset_do)) {
                RustBridge.resetCalibration()
                Toast.makeText(this, R.string.swipe_adapt_reset_done, Toast.LENGTH_SHORT).show()
            }
        }

        // Odezva
        box = section(container, getString(R.string.sec_feedback))
        sliderRow(box, R.string.vibration, "vibration_ms", 0, 50, 1) {
            if (it == 0) getString(R.string.unit_off) else getString(R.string.unit_ms, it)
        }
        switchRow(box, R.string.sound_enabled, "sound_enabled", hintRes = R.string.sound_enabled_hint)
        // Vyber druhu zvuku rovnou zvuk zapne: jinak by ukazka hrala, ale klavesnice mlcela.
        choiceRow(box, R.string.sound_style, listOf("1", "2"), listOf(getString(R.string.sound_style_1), getString(R.string.sound_style_2)),
            { RustBridge.settings.json.optString("sound_style", "1") }, { updateAll("sound_enabled" to true, "sound_style" to it) }, "sound_style")
        sliderRow(box, R.string.long_press_delay, "long_press_delay_ms", 150, 500, 1) { getString(R.string.unit_ms, it) }

        // Gesta
        box = section(container, getString(R.string.sec_gestures))
        switchRow(box, R.string.gesture_delete_word, "gesture_delete_word")
        switchRow(box, R.string.gesture_space_cursor, "gesture_space_cursor")
        switchRow(box, R.string.gesture_swipe_up_caps, "gesture_swipe_up_caps")
        switchRow(box, R.string.gesture_swipe_down_hide, "gesture_swipe_down_hide")
        switchRow(box, R.string.gesture_pinch_resize, "gesture_pinch_resize")

        // Schranka (drive na hlavni obrazovce)
        box = section(container, getString(R.string.sec_clipboard))
        switchRow(box, R.string.clipboard_enabled, "clipboard_enabled", R.string.clipboard_help, 5000)
        sliderRow(box, R.string.clipboard_ttl, "clipboard_ttl_minutes", 5, 240, 1) { getString(R.string.unit_minutes, it) }
        buttonRow(box, getString(R.string.clipboard_clear), danger) {
            confirmDanger(getString(R.string.clipboard_clear_confirm), getString(R.string.delete)) {
                RustBridge.clipClear()
                Toast.makeText(this, R.string.clipboard_cleared, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
