package cz.reallyfast

import android.graphics.Canvas
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.DEMO_ALTS_MS
import cz.reallyfast.KeyboardView.Companion.DEMO_FONT_MS
import cz.reallyfast.KeyboardView.Companion.DEMO_POPUP_MS
import cz.reallyfast.KeyboardView.Companion.DEMO_PRESS_STEP_MS
import cz.reallyfast.KeyboardView.Companion.DEMO_SWIPE_MS
import cz.reallyfast.KeyboardView.Companion.DEMO_SWIPE_STEPS
import cz.reallyfast.KeyboardView.Companion.DEMO_TRAIL_POINTS
import cz.reallyfast.KeyboardView.Companion.KIND_CHAR
import cz.reallyfast.KeyboardView.Companion.SPOT_BG
import cz.reallyfast.KeyboardView.Companion.SPOT_FILL
import cz.reallyfast.KeyboardView.Companion.SPOT_HINT
import cz.reallyfast.KeyboardView.Companion.SPOT_LINE
import cz.reallyfast.KeyboardView.Companion.SPOT_MAX
import cz.reallyfast.KeyboardView.Companion.SPOT_MS
import cz.reallyfast.KeyboardView.Companion.SPOT_SHADOW
import cz.reallyfast.KeyboardView.Companion.T_NONE
import cz.reallyfast.KeyboardView.Companion.baseCode
import cz.reallyfast.KeyboardView.Companion.SPOT_SIDES
import cz.reallyfast.KeyboardView.Companion.SPOT_TEXT
import cz.reallyfast.KeyboardView.Key
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

// Ukazky a zvyrazneni pro nahled v nastaveni.

internal fun KeyboardView.demoLetter(c: Char): Key? = keys.firstOrNull { it.isLetter && it.code == c.code }

/** Klavesa pismene `ch` (diakritika se prevede na zaklad); pro ukazky slov. */
internal fun KeyboardView.demoKeyFor(ch: Char): Key? = demoLetter(baseCode(ch).toChar())

/**
 * Zablikne v barve akcentu klavesami, pro ktere `pick` vrati true; ostatni klavesy se na dobu `ms` ztlumi.
 * Poloha se zapamatuje hned (i kdyz se klavesy potom z rozlozeni ztrati, napr. vypnuta rada cislic).
 */
fun KeyboardView.spotKeys(ms: Long = SPOT_MS, mode: Int = SPOT_FILL, pick: (Key) -> Boolean) {
    spotMode = mode
    spotPick = pick
    spotCount = fillSpotRects(pick)
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Zapise obdelniky klaves vybranych `pick` z aktualniho rozlozeni; vraci jejich pocet. */
internal fun KeyboardView.fillSpotRects(pick: (Key) -> Boolean): Int {
    var n = 0
    for (i in keys.indices) {
        val k = keys[i]
        if (n >= SPOT_MAX || !pick(k)) continue
        spotRects[n * 4] = k.vx + padX
        spotRects[n * 4 + 1] = k.y + padY
        spotRects[n * 4 + 2] = k.vx + k.vw - padX
        spotRects[n * 4 + 3] = k.y + k.h - padY
        n++
    }
    return n
}

/** Zablikne jen malymi napovedami na klavesach vybranych `pick` (klavesy se neztlumi). */
fun KeyboardView.spotHints(ms: Long = SPOT_MS, pick: (Key) -> Boolean) {
    spotMode = SPOT_HINT
    spotPick = pick
    spotCount = 0
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Zablikne oddelovac mezi radou cislic a pismeny (tenky pruh pres celou sirku). */
fun KeyboardView.spotDivider(ms: Long = SPOT_MS) {
    spotMode = SPOT_LINE
    spotPick = null
    spotRects[0] = 0f
    spotRects[1] = dividerY() - 1.5f * density
    spotRects[2] = width.toFloat()
    spotRects[3] = dividerY() + 1.5f * density
    spotCount = 1
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Zablikne jen stinem kláves (zvetsi se a zabarvi). */
fun KeyboardView.spotShadow(ms: Long = SPOT_MS) {
    spotMode = SPOT_SHADOW
    spotPick = null
    spotCount = 0
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Zablikne jen pozadim (klavesy zustanou). */
fun KeyboardView.spotBackground(ms: Long = SPOT_MS) {
    spotMode = SPOT_BG
    spotPick = null
    spotCount = 0
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Pulz ukazky 0..1 (dvakrat zabliknout, na konci utlumit). */
internal fun KeyboardView.spotAlpha(now: Long): Float {
    val span = max(1L, spotUntil - spotAt).toFloat()
    val q = ((now - spotAt) / span).coerceIn(0f, 1f)
    val pulse = 0.5f - 0.5f * cos(q * 4f * PI.toFloat())
    return pulse * min(1f, (1f - q) / 0.15f)
}

internal fun KeyboardView.inSpot(x: Float, y: Float): Boolean {
    for (i in 0 until spotCount) {
        if (x >= spotRects[i * 4] && x <= spotRects[i * 4 + 2] && y >= spotRects[i * 4 + 1] && y <= spotRects[i * 4 + 3]) return true
    }
    return false
}

internal fun KeyboardView.drawSpot(canvas: Canvas, now: Long, radius: Float) {
    if (spotMode == SPOT_SHADOW || spotMode == SPOT_BG || spotMode == SPOT_TEXT || spotMode == SPOT_HINT) return
    val a = spotAlpha(now)
    if (a <= 0f) return
    val col = theme.accent and 0x00FFFFFF
    val r = if (spotMode == SPOT_LINE) 1.5f * density else radius
    fill.color = col or ((120f * a).toInt().coerceIn(0, 255) shl 24)
    ghostPaint.color = col or ((255f * a).toInt().coerceIn(0, 255) shl 24)
    ghostPaint.strokeWidth = 2.5f * density
    for (i in 0 until spotCount) {
        rect.set(spotRects[i * 4], spotRects[i * 4 + 1], spotRects[i * 4 + 2], spotRects[i * 4 + 3])
        if (spotMode == SPOT_SIDES) {
            canvas.drawLine(rect.left, rect.top, rect.left, rect.bottom, ghostPaint)
            canvas.drawLine(rect.right, rect.top, rect.right, rect.bottom, ghostPaint)
            continue
        }
        if (spotMode == SPOT_FILL || spotMode == SPOT_LINE) canvas.drawRoundRect(rect, r, r, fill)
        if (spotMode != SPOT_LINE) canvas.drawRoundRect(rect, r, r, ghostPaint)
    }
}

/** Ukazka bubliny nad klavesou (nahled v nastaveni): na ~0,7 s se objevi nad pismenem. */
fun KeyboardView.demoPopup() {
    if (touchMode != T_NONE) return
    val k = demoLetter('g') ?: keys.firstOrNull { it.kind == KIND_CHAR } ?: return
    handler.removeCallbacksAndMessages(demoToken)
    previewKey = null
    startPreview(k)
    if (!popupHeld) handler.postAtTime({ endPreview() }, demoToken, SystemClock.uptimeMillis() + DEMO_POPUP_MS)
    invalidate()
}

fun KeyboardView.holdPopup(on: Boolean) {
    popupHeld = on
    if (on) demoPopup() else endPreview()
}

/**
 * Ukazka tahu slova "ahoj" (a - h - o - j; nahled v nastaveni): cara za prstem, prejete klavesy
 * (barva pruchodu, obrys, znak) a po konci jejich doznivani; kazde spusteni tah zopakuje.
 */
fun KeyboardView.demoSwipe(word: String = "ahoj") {
    if (touchMode != T_NONE) return
    val pts = ArrayList<Key>()
    for (c in word) demoKeyFor(c)?.let { pts.add(it) }
    runDemoPath(pts)
}

/** Lomena cara pres klavesy `pts`; postupne se oznacuji prejete klavesy a po konci doznivaji. */
internal fun KeyboardView.runDemoPath(pts: List<Key>) {
    if (pts.size < 2) return
    handler.removeCallbacksAndMessages(demoToken)
    for (k in keys) { k.passed = false; k.liftAt = 0L }
    motionStart()
    // Lomena cara pres klavesy slova do bufferu vzorku (stejny jako u skutecneho tahu).
    val segs = pts.size - 1
    for (i in 0 until DEMO_TRAIL_POINTS) {
        val f = i * segs / (DEMO_TRAIL_POINTS - 1f)
        val si = min(segs - 1, f.toInt())
        val t = f - si
        val from = pts[si]
        val to = pts[si + 1]
        val fx = from.vx + from.vw / 2f
        val fy = from.y + from.h / 2f
        samples[i * 3] = fx + (to.vx + to.vw / 2f - fx) * t
        samples[i * 3 + 1] = fy + (to.y + to.h / 2f - fy) * t
        samples[i * 3 + 2] = 0f
    }
    sampleCount = 0
    touchMode = T_NONE
    trailHeld = true
    trailCount = 2
    val start = SystemClock.uptimeMillis()
    for (step in 1..DEMO_SWIPE_STEPS) {
        val n = max(2, DEMO_TRAIL_POINTS * step / DEMO_SWIPE_STEPS)
        handler.postAtTime({
            trailCount = n
            motionAt(samples[(n - 1) * 3], samples[(n - 1) * 3 + 1])
            if (glowEnabled) {
                // Klavesa pod hlavou cary je pod prstem, vsechny pred ni jsou prejete.
                val head = min(pts.size - 1, ((n - 1f) / (DEMO_TRAIL_POINTS - 1f) * (pts.size - 1) + 0.5f).toInt())
                for (i in 0..head) {
                    val k = pts[i]
                    if (!k.passed) { startRipple(k, k.vx + k.vw / 2f, k.y + k.h / 2f); markPassed(k) }
                }
            }
            invalidate()
        }, demoToken, start + DEMO_SWIPE_MS * step / DEMO_SWIPE_STEPS)
    }
    handler.postAtTime({
        trailHeld = false
        val endAt = SystemClock.uptimeMillis()
        trailEndedAt = endAt
        startBurst(endAt)
        motionEnd()
        // Po konci tahu prejete klavesy doznivaji, stejne jako po skutecnem tahu.
        for (k in pts) {
            if (k.passed) k.passedFadeAt = endAt
            k.passed = false
        }
        invalidate()
    }, demoToken, start + DEMO_SWIPE_MS + 1L)
    invalidate()
}

/** Uzivatel se dotkl nahledu: zastavit rozehranou ukazku. */
fun KeyboardView.stopDemos() {
    handler.removeCallbacksAndMessages(demoToken)
    if (touchMode == T_NONE) {
        for (k in keys) {
            if (k.pressed) press(k, false)
            k.passed = false
            k.flipAt = 0L
            k.liftAt = 0L
        }
    }
    trailHeld = false
    trailCount = 0
    glowCount = 0
    flyCount = 0
    spotUntil = 0L
    previewKey = null
    hideAltsDemo()
    invalidate()
}

/** Ukazka stisku (nahled v nastaveni): za sebou se stisknou a pusti 4 klavesy. */
fun KeyboardView.demoPress(word: String = "ahoj") {
    if (touchMode != T_NONE) return
    handler.removeCallbacksAndMessages(demoToken)
    for (k in keys) press(k, false)
    var step = 0
    for (c in word) {
        val k = demoKeyFor(c) ?: continue
        val at = SystemClock.uptimeMillis() + step * DEMO_PRESS_STEP_MS
        handler.postAtTime({ press(k, true) }, demoToken, at)
        handler.postAtTime({ press(k, false) }, demoToken, at + DEMO_PRESS_STEP_MS * 3 / 5)
        step++
    }
}

/**
 * Ukaze nad klavesou nabidku variant presne jako pri dlouhem stisku (staticky, vybrana prvni).
 * Prazdne `alts` nabidku skryje.
 */
fun KeyboardView.showAltsDemo(key: Key, alts: String) {
    if (alts.isEmpty()) {
        hideAltsDemo()
        return
    }
    openPopup(key, alts)
    popupSel = 0
    altsDemo = true
    previewKey = null
    invalidate()
}

/** Ukazka listy znaku pri podrzeni (nahled v nastaveni): na ~0,9 s se ukaze nad klavesou s variantami. */
fun KeyboardView.demoAlts() {
    if (touchMode != T_NONE) return
    val k = demoLetter('a')?.takeIf { it.alts.isNotEmpty() } ?: keys.firstOrNull { it.kind == KIND_CHAR && it.alts.isNotEmpty() } ?: return
    handler.removeCallbacksAndMessages(demoToken)
    showAltsDemo(k, k.alts)
    if (!altsHeld) handler.postAtTime({ hideAltsDemo() }, demoToken, SystemClock.uptimeMillis() + DEMO_ALTS_MS)
}

fun KeyboardView.holdAlts(on: Boolean) {
    altsHeld = on
    if (on) demoAlts() else hideAltsDemo()
}

/**
 * Ukazka pisma (nahled v nastaveni): zaroven bublina nad jednou klavesou a lista variant nad klavesou
 * s napovedou, aby bylo videt pismo klaves, napovedy, bubliny i listy.
 */
fun KeyboardView.demoFont() {
    if (touchMode != T_NONE) return
    val ka = demoLetter('a')?.takeIf { it.alts.isNotEmpty() } ?: keys.firstOrNull { it.kind == KIND_CHAR && it.alts.isNotEmpty() }
    val kb = demoLetter('g') ?: keys.firstOrNull { it.kind == KIND_CHAR && it !== ka }
    handler.removeCallbacksAndMessages(demoToken)
    previewKey = null
    if (ka != null) showAltsDemo(ka, ka.alts)
    if (kb != null) startPreview(kb)
    val end = SystemClock.uptimeMillis() + DEMO_FONT_MS
    handler.postAtTime({ hideAltsDemo(); endPreview() }, demoToken, end)
    invalidate()
}

fun KeyboardView.hideAltsDemo() {
    if (!altsDemo) return
    altsDemo = false
    popupKey = null
    invalidate()
}

/** Ukazka neonu po klepnuti (nahled v nastaveni): par pismenovych klaves se rozsviti a doznivaji. */
fun KeyboardView.demoNeon(word: String = "ahoj") {
    val now = SystemClock.uptimeMillis()
    if (tapTextCol != 0 || outlineTapCol != 0) for (c in word) demoKeyFor(c)?.tapAt = now
    if (neonEnabled) {
        if (paintEffect) {
            demoPaint(word)
        } else {
            var n = 0
            for (ch in word) {
                val k = demoKeyFor(ch)
                if (k != null && n < 6) {
                    if (glitchEffect) startGlitch(k, now + n * 140L) else if (ghostEffect) { startGhost(k, now + n * 140L) } else if (orbitEffect) { k.neonCol = nextNeon(); k.orbitStart = random.nextFloat(); k.orbitAt = now + n * 140L } else if (popEffect) { k.neonCol = nextNeon(); k.popSeed = random.nextFloat() * 2f * PI.toFloat(); k.popAt = now + n * 140L } else if (plasmaEffect) { k.neonCol = nextNeon(); k.plasmaX = 0.5f; k.plasmaY = 0.5f; k.plasmaAt = now + n * 140L } else if (cutEffect) { k.neonCol = nextNeon(); k.cutTilt = (random.nextFloat() - 0.5f) * 50f; k.cutAt = now + n * 140L } else { k.neonCol = nextNeon(); k.neonAt = now }
                    n++
                }
            }
        }
    }
    invalidate()
}

/** Ukazka efektu "barvy" (nahled v nastaveni): par pismenovych klaves se obarvi za sebou. */
fun KeyboardView.demoPaint(word: String = "ahoj") {
    if (!paintEffect || (preview && previewTouch)) return
    java.util.Arrays.fill(paintIdx, -1)
    paintNext = 0
    val now = SystemClock.uptimeMillis()
    for (c in word) demoKeyFor(c)?.let { paintKey(it, now) }
    paintUndoSlot = -1
    invalidate()
}
