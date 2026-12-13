package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Path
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
import cz.reallyfast.KeyboardView.Companion.SPOT_SIDES_X
import cz.reallyfast.KeyboardView.Companion.SPOT_CORNERS
import cz.reallyfast.KeyboardView.Companion.SPOT_GAPS
import cz.reallyfast.KeyboardView.Companion.SPOT_ROWGAPS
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

/** Zablikne prazdnymi misty mezi klavesami v radach (mezera mezi klavesami). */
fun KeyboardView.spotGaps(ms: Long = SPOT_MS) {
    spotMode = SPOT_GAPS
    spotPick = null
    spotCount = fillGapRects()
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Zablikne prazdnymi misty mezi radami (mezera mezi radami). */
fun KeyboardView.spotRowGaps(ms: Long = SPOT_MS) {
    spotMode = SPOT_ROWGAPS
    spotPick = null
    spotCount = fillRowGapRects()
    spotAt = SystemClock.uptimeMillis()
    spotUntil = spotAt + ms
    invalidate()
}

/** Obdelniky mezi sousednimi klavesami jedne rady (aspon 3 dp siroke, aby byly videt i pri nulove mezere). */
internal fun KeyboardView.fillGapRects(): Int {
    var n = 0
    val min = 3f * density
    for (i in 0 until keys.size - 1) {
        val a = keys[i]
        val b = keys[i + 1]
        if (n >= SPOT_MAX || b.y != a.y || b.vx < a.vx) continue
        var l = a.vx + a.vw - padX
        var r = b.vx + padX
        if (r - l < min) {
            val c = (l + r) / 2f
            l = c - min / 2f
            r = c + min / 2f
        }
        spotRects[n * 4] = l
        spotRects[n * 4 + 1] = a.y + padY
        spotRects[n * 4 + 2] = r
        spotRects[n * 4 + 3] = a.y + a.h - padY
        n++
    }
    return n
}

/** Vodorovne pruhy mezi radami klaves (aspon 3 dp vysoke) pres celou sirku klavesnice. */
internal fun KeyboardView.fillRowGapRects(): Int {
    var rows = 0
    for (k in keys) {
        var known = false
        for (i in 0 until rows) if (spotRowYs[i] == k.y) known = true
        if (!known && rows < spotRowYs.size) spotRowYs[rows++] = k.y
    }
    // Razeni vkladanim shora dolu.
    for (i in 1 until rows) {
        val v = spotRowYs[i]
        var j = i - 1
        while (j >= 0 && spotRowYs[j] > v) {
            spotRowYs[j + 1] = spotRowYs[j]
            j--
        }
        spotRowYs[j + 1] = v
    }
    var n = 0
    val min = 3f * density
    for (i in 0 until rows - 1) {
        var top = spotRowYs[i] + rowH - padY
        var bottom = spotRowYs[i + 1] + padY
        if (bottom - top < min) {
            val c = (top + bottom) / 2f
            top = c - min / 2f
            bottom = c + min / 2f
        }
        spotRects[n * 4] = 0f
        spotRects[n * 4 + 1] = top
        spotRects[n * 4 + 2] = width.toFloat()
        spotRects[n * 4 + 3] = bottom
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
        if (spotMode == SPOT_GAPS || spotMode == SPOT_ROWGAPS) {
            canvas.drawRect(rect, fill)
            continue
        }
        if (spotMode == SPOT_SIDES_X) {
            canvas.drawLine(rect.left, rect.top, rect.right, rect.top, ghostPaint)
            canvas.drawLine(rect.left, rect.bottom, rect.right, rect.bottom, ghostPaint)
            continue
        }
        if (spotMode == SPOT_CORNERS) {
            // Jen ctyri rohy: zaobleny roh a 10 % hrany od nej (orez okolo rohu).
            val cw = min(rect.width() / 2f, r + 0.1f * rect.width())
            val ch = min(rect.height() / 2f, r + 0.1f * rect.height())
            path.reset()
            path.addRect(rect.left, rect.top, rect.left + cw, rect.top + ch, Path.Direction.CW)
            path.addRect(rect.right - cw, rect.top, rect.right, rect.top + ch, Path.Direction.CW)
            path.addRect(rect.left, rect.bottom - ch, rect.left + cw, rect.bottom, Path.Direction.CW)
            path.addRect(rect.right - cw, rect.bottom - ch, rect.right, rect.bottom, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(path)
            canvas.drawRoundRect(rect, r, r, ghostPaint)
            canvas.restore()
            continue
        }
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
    stopFinger() // jinak by zrusena ukazka s bodem vypadala, ze porad bezi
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
    stopFinger()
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
        samples[i * 3 + 2] = DEMO_SWIPE_MS * i / (DEMO_TRAIL_POINTS - 1f)
    }
    sampleCount = 0
    touchMode = T_NONE
    trailHeld = true
    trailCount = 2
    val start = SystemClock.uptimeMillis()
    downTime = start
    for (step in 1..DEMO_SWIPE_STEPS) {
        val n = max(2, DEMO_TRAIL_POINTS * step / DEMO_SWIPE_STEPS)
        handler.postAtTime({
            trailCount = n
            motionAt(samples[(n - 1) * 3], samples[(n - 1) * 3 + 1])
            if (traceOn) {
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

/**
 * Tah ridi ukazka sama, bod po bodu jako skutecny prst: `demoStrokeStart` na prvni klavese, `demoStrokeTo` pri pohybu
 * (a pri cekani na miste), `demoStrokeEnd` pri zvednuti.
 */
internal fun KeyboardView.demoStrokeStart(x: Float, y: Float) {
    handler.removeCallbacksAndMessages(demoToken)
    for (k in keys) { k.passed = false; k.liftAt = 0L }
    motionStart()
    touchMode = T_NONE
    trailCount = 0
    trailHeld = true
    downTime = SystemClock.uptimeMillis()
    sampleCount = 0
    demoStrokeTo(x, y)
}

internal fun KeyboardView.demoStrokeTo(x: Float, y: Float) {
    if (!trailHeld) return
    addSample(x, y, SystemClock.uptimeMillis())
    trailCount = sampleCount
    motionAt(x, y)
    if (traceOn) keyAt(x, y)?.let { if (it.isLetter && !it.passed) { startRipple(it, x, y); markPassed(it) } }
    invalidate()
}

internal fun KeyboardView.demoStrokeEnd() {
    if (!trailHeld) return
    trailHeld = false
    val endAt = SystemClock.uptimeMillis()
    trailEndedAt = endAt
    startBurst(endAt)
    motionEnd()
    for (k in keys) {
        if (k.passed) k.passedFadeAt = endAt
        k.passed = false
    }
    sampleCount = 0
    invalidate()
}

private const val FINGER_FRAME_MS = 16L
private const val APPROACH_MS = 600L
private const val CLICK_MS = 250L
private const val DRAG_MS = 450L
private const val ROW_DRAG_MS = 220L
private const val PECK_STEP_MS = 1500L
private const val PECK_PRESS_MS = 650L
private const val PECK_RELEASE_MS = 820L
private const val PECK_HIDE_MS = 1050L
private const val PECK_PULSE_MS = 400f
private const val TAP_DOWN_MS = 160L
private const val TAP_STEP_MS = 650L
private const val AFTER_MIN_MS = 900L
private const val AFTER_MAX_MS = 11000L
private const val AFTER_PAUSE_MS = 500L

/** Bezi jeste nejaka animace po klepnuti nebo po tahu? */
private fun KeyboardView.demoBusy(): Boolean =
    glowCount > 0 || flyCount > 0 || burstAt != 0L || (drawTrailEnabled && trailCount > 0) || (paintEffect && paintIdx.any { it >= 0 }) ||
        keys.any {
            it.flipAt != 0L || it.liftAt != 0L || it.neonAt != 0L || it.tapAt != 0L || it.popAt != 0L || it.cutAt != 0L ||
                it.orbitAt != 0L || it.plasmaAt != 0L || it.ringAt != 0L || it.passedFadeAt != 0L
        }

/** Spousti `step` (cas od zacatku v ms) po snimcich, dokud vraci true; pak zavola `onDone`. */
private fun KeyboardView.runFinger(step: (Long) -> Boolean, onDone: () -> Unit) {
    fingerRunning = true
    val start = SystemClock.uptimeMillis()
    val tick = object : Runnable {
        override fun run() {
            val more = step(SystemClock.uptimeMillis() - start)
            invalidate()
            if (more) {
                handler.postAtTime(this, demoToken, SystemClock.uptimeMillis() + FINGER_FRAME_MS)
            } else {
                fingerRunning = false
                onDone()
            }
        }
    }
    handler.postAtTime(tick, demoToken, start)
}

/** Po prstu: pocka, az animace dobehnou, a jeste chvilku; vraci false = konec ukazky. */
private fun KeyboardView.waitAfter(sinceUp: Long, idleSince: LongArray): Boolean {
    if (idleSince[0] < 0L && sinceUp >= AFTER_MIN_MS && (!demoBusy() || sinceUp >= AFTER_MAX_MS)) idleSince[0] = sinceUp
    return idleSince[0] < 0L || sinceUp - idleSince[0] < AFTER_PAUSE_MS
}

/** Bod prijede zleva na klavesu (`t` od zacatku). */
private fun KeyboardView.approach(k: Key, t: Long) {
    val q = (t.toFloat() / APPROACH_MS).coerceIn(0f, 1f)
    val e = q * q * (3f - 2f * q)
    val cx = k.vx + k.vw / 2f
    val fromX = max(8f * density * fingerScale, cx - 1.3f * k.vw)
    fingerX = fromX + (cx - fromX) * e
    fingerY = k.y + k.h / 2f
    fingerShown = true
}

/**
 * Ukazka tahu s bodem: prijede kousek zleva na prvni pismeno, klepne, drzi a jede pres slovo, pusti a zmizi;
 * pak se prehraje animace po uspesnem slove. `onDone` az vsechno dobehne.
 */
internal fun KeyboardView.demoFingerSwipe(word: String, onDone: () -> Unit) {
    if (touchMode != T_NONE) return
    stopFinger()
    val letters = word.filter { demoKeyFor(it) != null }
    if (letters.length < 2) return
    // V ukazkove rade se pismena opakuji: bere se klavesa podle poradi; tah po rade je rychlejsi.
    val keyOf = { i: Int -> if (sampleRow.isNotEmpty()) keys.getOrNull(i) else demoKeyFor(letters[i]) }
    val segment = if (sampleRow.isNotEmpty()) ROW_DRAG_MS else DRAG_MS
    val dragFrom = APPROACH_MS + CLICK_MS
    val up = dragFrom + (letters.length - 1) * segment
    var down = false
    var lifted = false
    val idleSince = longArrayOf(-1L)
    runFinger({ t ->
        if (t < APPROACH_MS) {
            keyOf(0)?.let { approach(it, t) }
            fingerHeld = false
            fingerTap = 0f
            true
        } else if (t < up) {
            val moving = (t - dragFrom).coerceAtLeast(0L)
            val seg = (moving / segment).toInt().coerceAtMost(letters.length - 2)
            val q = ((moving - seg * segment).toFloat() / segment).coerceIn(0f, 1f)
            val e = q * q * (3f - 2f * q)
            val a = keyOf(seg)
            val b = keyOf(seg + 1)
            if (a != null && b != null) {
                fingerX = a.vx + a.vw / 2f + (b.vx + b.vw / 2f - a.vx - a.vw / 2f) * e
                fingerY = a.y + a.h / 2f + (b.y + b.h / 2f - a.y - a.h / 2f) * e
                if (!down) {
                    down = true
                    demoStrokeStart(fingerX, fingerY)
                    // demoStrokeStart rusi naplanovane ukazky; dalsi snimek se planuje az po tomto kroku.
                } else {
                    demoStrokeTo(fingerX, fingerY)
                }
            }
            fingerShown = true
            fingerHeld = t >= dragFrom
            fingerTap = if (t < dragFrom) (t - APPROACH_MS).toFloat() / CLICK_MS else 0f
            true
        } else {
            if (!lifted) {
                lifted = true
                demoStrokeEnd()
                fingerShown = false
                fingerHeld = false
                glowWord(word)
            }
            waitAfter(t - up, idleSince)
        }
    }, onDone)
}

/** Ukazka klepani s bodem: prijede zleva na prvni pismeno, klepne, jede na dalsi... a po poslednim zmizi. */
internal fun KeyboardView.demoFingerTap(word: String, onDone: () -> Unit) {
    if (touchMode != T_NONE) return
    stopFinger()
    val letters = word.filter { demoKeyFor(it) != null }
    if (letters.isEmpty()) return
    val up = APPROACH_MS + (letters.length - 1) * TAP_STEP_MS + CLICK_MS
    var clicked = -1
    var held: Key? = null
    val idleSince = longArrayOf(-1L)
    runFinger({ t ->
        val since = t - APPROACH_MS
        val i = if (since < 0L) -1 else (since / TAP_STEP_MS).toInt().coerceAtMost(letters.length - 1)
        val inStep = since - i.coerceAtLeast(0) * TAP_STEP_MS
        if (held != null && (i != clicked || inStep >= TAP_DOWN_MS)) {
            press(held, false)
            held = null
        }
        if (i >= 0 && i != clicked) {
            clicked = i
            held = demoKeyFor(letters[i])
            press(held, true)
        }
        if (since < 0L) {
            demoKeyFor(letters[0])?.let { approach(it, t) }
            fingerTap = 0f
        } else if (t < up) {
            val a = demoKeyFor(letters[i])
            val b = demoKeyFor(letters[(i + 1).coerceAtMost(letters.length - 1)])
            if (a != null && b != null) {
                val q = ((inStep - CLICK_MS).toFloat() / (TAP_STEP_MS - CLICK_MS)).coerceIn(0f, 1f)
                val e = q * q * (3f - 2f * q)
                fingerX = a.vx + a.vw / 2f + (b.vx + b.vw / 2f - a.vx - a.vw / 2f) * e
                fingerY = a.y + a.h / 2f + (b.y + b.h / 2f - a.y - a.h / 2f) * e
            }
            fingerShown = true
            fingerTap = if (inStep < CLICK_MS) inStep.toFloat() / CLICK_MS else 0f
        } else {
            fingerShown = false
        }
        fingerHeld = false
        t < up || waitAfter(t - up, idleSince)
    }, onDone)
}

/**
 * Klepani na prvnich `count` klaves: bod prijede zleva na klavesu, klepne a zmizi, objevi se znovu vlevo a jede na
 * dalsi. `onDone` az po dobehnuti animaci.
 */
internal fun KeyboardView.demoFingerPeck(count: Int, onDone: () -> Unit) {
    if (touchMode != T_NONE) return
    stopFinger()
    if (keys.size < count) return
    var pressedKey: Key? = null
    var clicked = -1
    val end = count * PECK_STEP_MS
    val idleSince = longArrayOf(-1L)
    runFinger({ t ->
        val i = (t / PECK_STEP_MS).toInt()
        val u = t % PECK_STEP_MS
        if (pressedKey != null && (i != clicked || u >= PECK_RELEASE_MS)) {
            press(pressedKey, false)
            pressedKey = null
        }
        val k = if (i < count) keys.getOrNull(i) else null
        if (k != null && u >= PECK_PRESS_MS && clicked != i) {
            clicked = i
            pressedKey = k
            press(k, true)
        }
        if (k != null && u < PECK_HIDE_MS) {
            val q = (u.toFloat() / PECK_PRESS_MS).coerceIn(0f, 1f)
            val from = 10f * density
            fingerX = from + (k.vx + k.vw / 2f - from) * q * q * (3f - 2f * q)
            fingerY = k.y + k.h / 2f
            fingerTap = if (u >= PECK_PRESS_MS) ((u - PECK_PRESS_MS) / PECK_PULSE_MS).coerceAtMost(1f) else 0f
            fingerShown = true
        } else {
            fingerShown = false
        }
        fingerHeld = false
        t < end || waitAfter(t - end, idleSince)
    }, onDone)
}

/** Prerusi ukazku s bodem (kdyz zadna nebezi, nic nedela). */
internal fun KeyboardView.stopFinger() {
    if (fingerRunning) stopDemos()
}

/** Uzivatel se dotkl nahledu: zastavit rozehranou ukazku. */
fun KeyboardView.stopDemos() {
    demoStretchEnd()
    handler.removeCallbacksAndMessages(demoToken)
    fingerRunning = false
    fingerShown = false
    fingerHeld = false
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
    hideWordOverlay()
    spotUntil = 0L
    savedBannerStart = 0L
    savedGlowStart = 0L
    previewKey = null
    hideAltsDemo()
    invalidate()
}

/** Ukazka stisku (nahled v nastaveni): za sebou se stisknou a pusti 4 klavesy. */
fun KeyboardView.demoPress(word: String = "ahoj") {
    if (touchMode != T_NONE) return
    stopFinger()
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
    // Carka a tecka ve spodni rade oteviraji nabidku svisle nahoru, stejne jako pri skutecnem podrzeni.
    if (key.kind == KIND_CHAR && (key.src == ','.code || key.src == '.'.code) && isBottomRow(key)) {
        val shown = altsDemo && popupVertical && popupKey === key
        val since = popupStart
        openStackPopup(key, alts)
        // Pri psani do pole Podrz se uz otevrena nabidka znovu nenatahuje.
        if (shown) popupStart = since
    } else {
        openPopup(key, alts)
    }
    popupSel = 0
    altsDemo = true
    previewKey = null
    invalidate()
}

/** Ukazka listy znaku pri podrzeni (nahled v nastaveni): na ~0,9 s se ukaze nad klavesou s variantami. */
fun KeyboardView.demoAlts() {
    if (touchMode != T_NONE) return
    val k = demoLetter('a')?.takeIf { it.alts.isNotEmpty() } ?: keys.firstOrNull { it.kind == KIND_CHAR && it.alts.isNotEmpty() } ?: return
    stopFinger()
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
    stopFinger()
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
    if (tapTextCol != 0 || outlineTapCol != 0 || tapHintCol != 0) for (c in word) demoKeyFor(c)?.tapAt = now
    if (plainTap != 0) {
        for (c in word) demoKeyFor(c)?.let { it.neonCol = nextPlain(); it.neonAt = now }
    }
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
