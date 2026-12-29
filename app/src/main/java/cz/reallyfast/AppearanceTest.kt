package cz.reallyfast

import android.os.SystemClock
import android.view.View
import android.view.animation.AccelerateInterpolator
import cz.reallyfast.AppearanceActivity.Companion.CAT_COLORS
import cz.reallyfast.AppearanceActivity.Companion.CAT_WAITING
import cz.reallyfast.AppearanceActivity.Companion.CAT_KEYS
import cz.reallyfast.AppearanceActivity.Companion.CAT_SWIPE
import cz.reallyfast.AppearanceActivity.Companion.CAT_TAP
import cz.reallyfast.AppearanceActivity.Companion.TEST_WORDS
import cz.reallyfast.AppearanceActivity.Companion.USER_IDLE_MS
import kotlin.math.max
import kotlin.random.Random

// Zkusebni psani v nahledu a opakovana ukazka animaci.

/** Za jak dlouho se znovu prehraje animace uspesneho slova (i s nejdelsi z nich). */
private const val WORD_LOOP_MS = 2600L
/** Nejdelsi vydrz a zmizeni uspesneho slova; o ni se smycka natahne, kdyz je doba barev delsi. */
private const val WORD_FADE_MS = 1100L
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/** Klepnuti na klavesu v nahledu: pri nastavovani polohy ji zamkne, v Konfiguraci klavesnice (mimo test) upravi. */
internal fun AppearanceActivity.applyPickMode() {
    preview.onKeyPick = when {
        adjusting && !adjRows -> { key -> toggleLock(key) }
        expandedCat == CAT_KEYS && !testMode && !adjusting -> { key -> onPick(key) }
        else -> null
    }
}

internal fun AppearanceActivity.applyTestButton() {
    // Pri vyberu klavesy potrebuje misto v radku vyzva.
    testButton.visibility = if (adjusting || pendingSrc >= 0 || pendingMacro != null) View.GONE else View.VISIBLE
}

/**
 * Mimo Konfiguraci klavesnice je nahled v zkusebnim rezimu (jde na nem psat), dokud ho uzivatel tlacitkem TEST
 * nevypne; v Konfiguraci klavesnice se klepnutim upravuji klavesy a TEST se zapina rucne.
 */
internal fun AppearanceActivity.autoTestIfNeeded() {
    if (leaving || adjusting || editor != null) return
    if (expandedCat != CAT_KEYS) {
        if (!testMode && !testOff) startTest()
        autoTest = testMode
    } else if (autoTest && testMode) {
        stopTest()
    }
    applyPickMode()
    applyEditBar()
    applyTestButton()
    restartLoop(900L)
}

/** Klepnuti na TEST. */
internal fun AppearanceActivity.toggleTest() {
    val on = !testMode
    if (expandedCat == CAT_KEYS) {
        if (on) {
            testOff = false
            // Otevreny editor klavesy by zkusebnimu psani prekazel.
            closeEditor()
            startTest()
        } else {
            stopTest()
        }
    } else {
        testOff = !on
        if (on) {
            startTest()
            autoTest = testMode
        } else {
            stopTest()
        }
    }
    applyEditBar()
    restartLoop(900L)
}

internal fun AppearanceActivity.explicitTest() = testMode && !autoTest

internal fun AppearanceActivity.userTouched() {
    lastTouchAt = SystemClock.uptimeMillis()
    ui.removeCallbacks(loopRun)
    // Pri vlastnim psani se ukazuje vsechno, ne jen cast z ukazky.
    demoOnly(0)
    // Po dopsani (3 s bez doteku) se ukazka znovu rozbehne.
    restartLoop(USER_IDLE_MS)
}

/** Ukazka bezi dokola jen v kategoriich animaci, kdyz je nahled otevreny a nic jineho se nedeje. */
internal fun AppearanceActivity.loopWanted(): Boolean =
    (expandedCat == CAT_TAP || expandedCat == CAT_SWIPE || expandedCat == CAT_COLORS || (expandedCat == CAT_WAITING && waitingState > 0)) && previewOpen && !leaving && !adjusting && editor == null && !testOff && !explicitTest() && !imeVisible &&
        pickerKey != "popup_color" && pickerKey != "alts_color"

/** Dve slova za sebou dokola: TOM a ahoj (98 %), jednou za cas NEČUM (2 %). */
internal fun AppearanceActivity.loopWord(): String {
    if (Random.nextInt(100) < 2) return "NE\u010cUM"
    return if (loopIdx++ % 2 == 0) "TOM" else getString(R.string.preview_word)
}

/** Slovo ukazky swipu: ahoj, jednou ze sta (1 %) NECUM. */
internal fun AppearanceActivity.swipeWord(): String = if (Random.nextInt(100) < 1) "NE\u010cUM" else getString(R.string.preview_word)

/** Ukazky klepani a swipe bezi jen na pismenech: kdyz je v nahledu rucne zvolena klavesnice cisel nebo symbolu, vrati se na pismena. */
internal fun AppearanceActivity.ensureLettersForDemo() {
    if (shownMode == MODE_LETTERS) return
    shownMode = MODE_LETTERS
    preview.setMode(MODE_LETTERS)
    paintPills()
}

internal fun AppearanceActivity.runLoopStep() {
    if (!loopWanted()) return
    ensureLettersForDemo()
    val idle = SystemClock.uptimeMillis() - lastTouchAt
    if (idle < USER_IDLE_MS) {
        ui.postDelayed(loopRun, USER_IDLE_MS - idle + 50L)
        return
    }
    // Dalsi kolo az po dobehnuti vsech animaci.
    val again = { restartLoop(200L) }
    if (expandedCat != CAT_COLORS && expandedCat != CAT_WAITING) {
        demoOnly(0)
        if (expandedCat == CAT_TAP) preview.demoFingerTap(loopWord(), again) else preview.demoFingerSwipe(swipeWord(), again)
        return
    }
    when (if (expandedCat == CAT_WAITING) waitingState else colorState) {
        // Zaklad: nejdriv klepani, potom tah.
        0 -> {
            demoOnly(0)
            if (loopIdx % 2 == 0) preview.demoFingerTap(loopWord(), again) else {
                loopIdx++
                preview.demoFingerSwipe(swipeWord(), again)
            }
        }
        1 -> {
            demoOnly(0)
            preview.demoFingerTap(loopWord(), again)
        }
        // Na stope: tah, u ktereho je videt jen stopa.
        2 -> {
            demoOnly(ONLY_TRACE)
            preview.demoFingerSwipe(swipeWord(), again)
        }
        // Uspesne slovo: jen jeho animace, bez prstu.
        else -> {
            demoOnly(0)
            preview.glowWord(swipeWord())
            restartLoop(WORD_LOOP_MS + (WORD_FADE_MS * max(0f, preview.doneTime - 1f)).toLong())
        }
    }
}

/** Nahled predvadi jen jednu cast tahu (0 = vsechno podle nastaveni). */
internal fun AppearanceActivity.demoOnly(part: Int) {
    if (preview.sampleOnly == part) return
    preview.sampleOnly = part
    preview.applyAppearance()
    preview.invalidate()
}

/** Prepnuti stavu v Barvach: rozehrana ukazka skonci a hned zacne ta pro novy stav. */
internal fun AppearanceActivity.showColorState(state: Int) {
    colorState = state
    if (expandedCat == CAT_COLORS) replayState()
}

/** Totez ve Waiting; zaklad jen zastavi ukazku, aby byly klavesy videt v klidu. */
internal fun AppearanceActivity.showWaitingState(state: Int) {
    waitingState = state
    if (expandedCat == CAT_WAITING) replayState()
}

private fun AppearanceActivity.replayState() {
    preview.stopDemos()
    demoOnly(0)
    // Obarveni z klepani by zustalo i v dalsim stavu.
    preview.paintIdx.fill(-1)
    loopIdx = 0
    lastTouchAt = 0L
    restartLoop(200L)
}

internal fun AppearanceActivity.startTest() {
    if (adjusting) return
    currentBubble?.hide(immediate = true)
    cancelSwap()
    testMode = true
    clearTestRow()
    // Swipe se dekoduje jen v pismenech.
    if (shownMode != MODE_LETTERS) {
        shownMode = MODE_LETTERS
        preview.setMode(MODE_LETTERS)
    }
    preview.listener = testListener
    applyImeLayout()
    preview.swipeAllowed = true
    // Zapne zkusebni rezim a zaregistruje geometrii nahledu pro swipe decoder.
    preview.previewTouch = true
    applyPickMode()
    paintPills()
}

internal fun AppearanceActivity.stopTest() {
    testMode = false
    autoTest = false
    applyImeLayout()
    preview.previewTouch = false
    preview.swipeAllowed = false
    preview.listener = null
    preview.shiftState = SHIFT_OFF
    clearTestRow()
    applyPickMode()
    paintPills()
}

/** Pridani textu do zkusebniho pole (poslednich ~300 znaku). */
internal fun AppearanceActivity.testAppend(t: String) {
    // Predchozi tri slova uz odjizdeji: nove pismeno zacina na prazdnem radku.
    if (testLeaving) clearTestRow()
    testTyped.append(t)
    if (testTyped.length > 300) testTyped.delete(0, testTyped.length - 300)
    testView.text = testTyped.toString()
    // Po dokonceni tretiho slova (nasleduje mezera) vsechna odjedou doprava za okraj.
    if (testTyped.endsWith(" ") && testTyped.trim().split(Regex("\\s+")).size >= TEST_WORDS) {
        testLeaving = true
        testView.animate().translationX(captionRow.width.toFloat()).alpha(0f)
            .setStartDelay(350L).setDuration(450L).setInterpolator(AccelerateInterpolator())
            .withEndAction { clearTestRow() }.start()
    }
}

/** Vyprazdni radek zkusebniho psani a vrati ho na misto. */
internal fun AppearanceActivity.clearTestRow() {
    testLeaving = false
    testView.animate().setListener(null)
    testView.animate().cancel()
    testView.translationX = 0f
    testView.alpha = 1f
    testTyped.setLength(0)
    testView.text = ""
}
