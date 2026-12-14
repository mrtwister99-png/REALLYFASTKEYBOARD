package cz.reallyfast

import android.os.SystemClock
import android.os.VibrationEffect

// Ghost mode: pet minut se z psani nic nezaznamenava (uceni, opravy, zaznam tahu, historie schranky, nedavna emoji,
// pocitadlo tahu). Zapina i vypina se dvojklepem na tlacitko maker; stav zije jen v pameti.

internal object Ghost {
    const val DURATION_MS = 5 * 60_000L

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
}

/** Dvojklep na tlacitko maker: ghost mode zapne, bezici vypne. */
internal fun KeyboardService.toggleGhost() {
    if (Ghost.active) {
        endGhost()
        return
    }
    settlePending()
    Ghost.endAt = SystemClock.elapsedRealtime() + Ghost.DURATION_MS
    RustBridge.setGhost(true)
    ghostEndPending = false
    buzzThree()
    keyboard?.showGhost(Ghost.clock(Ghost.DURATION_MS))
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
}
