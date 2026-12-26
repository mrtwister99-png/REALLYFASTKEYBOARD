package cz.reallyfast

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

/**
 * Prostrednik pro odkazy na sdileny design (https://.../k#KOD nebo tomovnice://k/KOD). Samostatna aktivita,
 * protoze primo na hlavni obrazovce se opakovany stejny odkaz jen vynesl do popredi a nic se nestalo.
 * Nic nezobrazuje (Theme.NoDisplay), proto musi skoncit uz v onCreate.
 */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openSharedLink(intent)
        finish()
    }

    /** Otevre hlavni obrazovku a nad platnym kodem jeste Vzhled, ktery se zepta na potvrzeni. */
    private fun openSharedLink(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW) return
        // Stejny zamer jako z plochy: pouzije se uz bezici uloha aplikace a nevznikne druha.
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(this, SettingsActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val code = i.data?.toString()?.let { ShareCode.fromAddress(it) }
        if (code != null && ShareCode.decode(code) != null) {
            val look = Intent(this, AppearanceActivity::class.java).putExtra(AppearanceActivity.EXTRA_SHARE_CODE, code)
            startActivities(arrayOf(home, look))
            return
        }
        if (code != null) applicationContext.notice(R.string.share_incoming_bad)
        startActivity(home)
    }
}
