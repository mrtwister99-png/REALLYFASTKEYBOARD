package cz.reallyfast

import android.content.Context
import android.view.View
import android.view.ViewGroup
import cz.reallyfast.AppearanceActivity.Companion.KEY_CHOSEN_SLOT
import cz.reallyfast.AppearanceActivity.Companion.STYLE_SLOTS
import cz.reallyfast.AppearanceActivity.Companion.UI_PREFS

// Prepinani profilu spolecne pro obrazovku Vzhled a pro uvod.

internal fun Context.rememberSlot(i: Int) {
    getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_CHOSEN_SLOT, i).apply()
}

/**
 * Prepnuti z profilu `chosen` pres `switch`. Ma-li soucasny styl neulozene zmeny, zepta se, zda ho opravdu zmenit
 * bez ulozeni (Ano = prepnout, Ne = zustat).
 */
internal fun SettingsScreen.askProfileSwitch(chosen: Int, switch: () -> Unit) {
    val unsaved = if (chosen in 0 until STYLE_SLOTS) !slotMatches(chosen) else (0 until STYLE_SLOTS).none { slotMatches(it) }
    if (unsaved) {
        confirmDialog(getString(R.string.style_switch_unsaved), getString(R.string.yes), getString(R.string.no), false) { switch() }
    } else {
        switch()
    }
}

internal fun SettingsScreen.loadSlot(i: Int) {
    RustBridge.loadStyle(i)
    notice(getString(R.string.style_loaded, i + 1))
}

/** Duhove konfety z tlacitka `from` do vsech stran (pridaji se na celou obrazovku a po skonceni zmizi). */
internal fun SettingsScreen.confetti(from: View) {
    val decor = window.decorView as? ViewGroup ?: return
    val loc = IntArray(2)
    from.getLocationInWindow(loc)
    val v = ConfettiView(this, loc[0] + from.width / 2f, loc[1] + from.height / 2f)
    decor.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    v.start { decor.post { decor.removeView(v) } }
}
