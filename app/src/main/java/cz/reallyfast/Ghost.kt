package cz.reallyfast

import android.os.SystemClock
import android.os.VibrationEffect

// Ghost mode: po zvolenou dobu (nastaveni 5, 10 nebo 15 minut) se z psani nic nezaznamenava (uceni, opravy, zaznam tahu, historie schranky, nedavna emoji,
// pocitadlo tahu). Zapina i vypina se dvojklepem na tlacitko maker; stav zije jen v pameti.

internal object Ghost {
    fun durationMs(minutes: Int): Long = minutes * 60_000L

    /** Zacatek v case `SystemClock.elapsedRealtime` a delka beziciho odpoctu v minutach. */
    var startedAt = 0L
    var minutes = 0

    /** Konec v case `SystemClock.elapsedRealtime` (0 = vypnuto). */
    var endAt = 0L

    /** Posledni text schranky videny v ghost modu: ani po jeho konci se uz neulozi do historie. */
    var seenStamp = 0L
    var seenText = ""

    val active: Boolean get() = endAt != 0L

    /** Zbyvajici cas jako `m:ss`, zaokrouhleny nahoru na cele sekundy. */
    fun clock(leftMs: Long): String {
        val s = (leftMs.coerceAtLeast(0L) + 999L) / 1000L
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
}

/** Tri kratka zabrneni na zacatku a na konci (plati i pri vypnute vibraci klaves). */
private fun KeyboardService.buzzThree() {
    try {
        val v = vibrator ?: deviceVibrator(this) ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 90, 60, 90, 60), intArrayOf(0, 255, 0, 255, 0, 255), -1))
    } catch (_: Throwable) {
        // bez vibrace
    }
}

/** Potvrdi rozepsane a cekajici slovo jeste v puvodnim rezimu, aby se nic nepreneslo pres hranici. */
private fun KeyboardService.settlePending() {
    flushSwipeLearning()
    currentInputConnection?.let { commitComposing(it) }
    lastFix = null
    pendingFix = null
    accentFix = null
}

/** Dvojklep na tlacitko maker: ghost mode zapne, bezici vypne. */
internal fun KeyboardService.toggleGhost() {
    if (Ghost.active) {
        endGhost()
        return
    }
    settlePending()
    Ghost.startedAt = SystemClock.elapsedRealtime()
    Ghost.minutes = settings.ghostMinutes
    Ghost.endAt = Ghost.startedAt + Ghost.durationMs(Ghost.minutes)
    RustBridge.setGhost(true)
    ghostEndPending = false
    buzzThree()
    keyboard?.showGhost(Ghost.clock(Ghost.durationMs(Ghost.minutes)))
    syncGhost()
}

private fun KeyboardService.endGhost() {
    settlePending()
    // Slovo ze swipe cekajici na potvrzeni se z ghost modu ven neprenese.
    lastSwipe = null
    RustBridge.setGhost(false)
    Ghost.endAt = 0L
    handler.removeCallbacks(ghostTick)
    buzzThree()
    // Klavesnice neni videt: konec se ukaze pri pristim zobrazeni.
    if (isInputViewShown) keyboard?.hideGhost() else ghostEndPending = true
    bar?.setGhost(false)
}

/** Zmena delky v nastaveni za behu: konec se pocita znovu od puvodniho zacatku; uz uplynuly ghost mode skonci. */
internal fun KeyboardService.retimeGhost() {
    val minutes = settings.ghostMinutes
    if (!Ghost.active || minutes == Ghost.minutes) return
    Ghost.minutes = minutes
    Ghost.endAt = Ghost.startedAt + Ghost.durationMs(minutes)
    syncGhost()
}

/** Posune odpocet, pripadne ghost mode ukonci; vola se kazdou sekundu a pri kazdem zobrazeni klavesnice. */
internal fun KeyboardService.syncGhost() {
    handler.removeCallbacks(ghostTick)
    if (Ghost.active) {
        val left = Ghost.endAt - SystemClock.elapsedRealtime()
        if (left <= 0L) {
            endGhost()
        } else {
            keyboard?.setGhostClock(Ghost.clock(left))
            handler.postDelayed(ghostTick, (left - 1L) % 1000L + 1L)
        }
    } else if (ghostEndPending && isInputViewShown) {
        ghostEndPending = false
        keyboard?.hideGhost()
    }
    bar?.setGhost(Ghost.active)
}
