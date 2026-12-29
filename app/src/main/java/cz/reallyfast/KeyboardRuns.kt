package cz.reallyfast

import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Shader
import cz.reallyfast.KeyboardView.Key
import kotlin.math.max
import kotlin.math.min

// Animace po tahu, ktere bezi vedle sebe: novy tah starou neprerusi, ta dobehne ve svem miste.
// Mista jsou pripravena predem, za behu se nic nealokuje. Kdyz dojdou, uvolni se nejstarsi.

/** Dojizdejici ocas predchoziho tahu (kopie jeho drahy). */
internal class TailRun {
    val pts = FloatArray(3 * TAIL_MAX)
    var count = 0
    var downTime = 0L
    var endedAt = 0L
    /** Hlava dohani prst po navazani na dalsi tah (TailChase): od kdy (0 = ne), o kolik px a jak byl ohen dohorely. */
    var lagAt = 0L
    var lag = 0f
    var burn = 0f
}

/** Cara "Kresleni": draha, odjezd (trasa pres Smazat za okraj, jeji mereni, delka cary, doba jizdy) a stav v tomto snimku. */
internal class DrawnLine {
    val path = Path()
    /** Cast jedouci cary, ktera uz prejela konec nakreslene drahy: ta jedina lezi nad klavesami. */
    val over = Path()
    val route = Path()
    val measure = PathMeasure()
    var length = 0f
    var rideMs = 0L
    /** Cara prstu je jeste ziva; po zvednuti od kdy (ms) dobiha jeji vydrz (0 = nic). */
    var live = false
    var endAt = 0L
    /** Tah, ke kteremu cara patri (jeho downTime). */
    var stroke = 0L
    var shown = false
    var riding = false

    fun clear() {
        live = false
        endAt = 0L
        rideMs = 0L
        shown = false
        riding = false
    }
}

/** Rozprsknuti cary: 32 bodu podel cary (v souradnicich ohraniceni), cas zacatku (0 = nic) a ohraniceni. */
internal class BurstRun {
    val pts = FloatArray(TRAIL_BURST_N * 2)
    var at = 0L
    var left = 0f
    var top = 0f
    var seed = 0f
}

/** Rozsviceni klaves jednoho uspesneho slova: klavesy v poradi pismen, strany vyplne a postup v tomto snimku. */
internal class GlowRun {
    val seq = IntArray(GLOW_MAX_LETTERS)
    var count = 0
    /** Strana vybarveni (nebo velikost ctverecku) pro kazdou klavesu; -1 = klavesa neni ve slove. */
    var side = IntArray(0)
    var start = 0L
    var seed = 1
    var progress = 0f
    var alpha = 0f
    var time = 0f
}

/** Slovo, jehoz pismena leti z klaves nad klavesnici (vse predpocitano v startFly). */
internal class FlyRun {
    val chars = CharArray(GLOW_MAX_LETTERS)
    val key = IntArray(GLOW_MAX_LETTERS)
    val fromX = FloatArray(GLOW_MAX_LETTERS)
    val fromY = FloatArray(GLOW_MAX_LETTERS)
    val toX = FloatArray(GLOW_MAX_LETTERS)
    var count = 0
    var start = 0L
    /** Kdy zacne slovo mizet; kdyz doleti dalsi, posune se driv, aby se dve slova neprekryvala. */
    var fadeAt = 0L
    var startSize = 0f
    var endSize = 0f
    var popScale = FLY_POP_SCALE
    var flash = FLY_FLASH
    var centerX = 0f
    var targetY = 0f
    var shader: Shader? = null
    var seed = 1
}

/** Ulozi drahu predchoziho tahu, aby jeho ocas dojel, a uvolni zasobnik vzorku pro novy tah. */
internal fun KeyboardView.keepTail() {
    if (trailCount >= 2 && drawTrailEnabled && animate && !trailHeld) {
        var slot = tailRuns[0]
        for (r in tailRuns) {
            if (r.count == 0) { slot = r; break }
            if (r.endedAt < slot.endedAt) slot = r
        }
        val join = tailJoin
        System.arraycopy(join.pts, 0, slot.pts, 0, join.count * 3)
        System.arraycopy(samples, 0, slot.pts, join.count * 3, trailCount * 3)
        slot.count = join.count + trailCount
        slot.downTime = downTime
        slot.endedAt = trailEndedAt
        slot.lagAt = if (join.count > 0) join.lagAt else 0L
        slot.lag = join.lag
    }
    dropTrail()
}

/** Ocas za prstem skoncil, i s casti navazanou z predchoziho tahu. */
internal fun KeyboardView.dropTrail() {
    trailCount = 0
    tailJoin.count = 0
}

/** Zahodi vsechny dobihajici animace (zmena rozlozeni, konec ukazky). */
internal fun KeyboardView.clearRuns() {
    dropTrail()
    lineFx.clear()
    for (r in tailRuns) r.count = 0
    for (r in glowRuns) r.count = 0
    for (r in flyRuns) r.count = 0
}

internal fun KeyboardView.glowRunning(): Boolean {
    for (r in glowRuns) if (r.count > 0) return true
    return false
}

internal fun KeyboardView.flying(): Boolean {
    for (r in flyRuns) if (r.count > 0) return true
    return false
}

internal fun KeyboardView.bursting(): Boolean {
    for (r in burstRuns) if (r.at != 0L) return true
    return false
}

/** Misto pro dalsi slovo: volne, jinak nejstarsi. */
internal fun KeyboardView.nextGlow(): GlowRun {
    var slot = glowRuns[0]
    for (r in glowRuns) {
        if (r.count == 0) return r
        if (r.start < slot.start) slot = r
    }
    return slot
}

/** Pripravi strany vyplne pro `n` klaves (pri nacteni rozlozeni). */
internal fun KeyboardView.sizeGlow(n: Int) {
    for (r in glowRuns) if (r.side.size != n) r.side = IntArray(n) { -1 }
}

// --- otoceni pismene: kdyz se jeste toci z minuleho slova, dalsi otoceni pocka, az dojede

/** Jak dlouho trva otoceni pismene na klavese. */
private fun KeyboardView.flipLength(k: Key): Long =
    if (glowTurnStyle) LetterTurn.total(doneTime) else (kotlin.math.abs(k.flipTarget) / 10f * FLIP_STEP_MS * (1f + doneTime) + FLIP_HOLD_MS * doneTime).toLong()

internal fun KeyboardView.startFlip(k: Key, at: Long, target: Float, mix: Float, idx: Int, now: Long) {
    val busyTo = if (k.flipAt == 0L) 0L else k.flipAt + flipLength(k)
    if (animate && busyTo > now) {
        k.flipNextAt = max(at, busyTo)
        k.flipNextTarget = target
        k.flipNextMix = mix
        k.flipNextIdx = idx
        k.flipNextSeed = doneSeed
        return
    }
    k.flipAt = at
    k.flipTarget = target
    k.flipMix = mix
    k.flipIdx = idx
    k.flipSeed = doneSeed
    k.flipNextAt = 0L
}

/** Otoceni skoncilo: zacne to, ktere cekalo. */
internal fun nextFlip(k: Key) {
    k.flipAt = k.flipNextAt
    if (k.flipNextAt == 0L) return
    k.flipTarget = k.flipNextTarget
    k.flipMix = k.flipNextMix
    k.flipIdx = k.flipNextIdx
    k.flipSeed = k.flipNextSeed
    k.flipNextAt = 0L
}

// --- vlna pri prejeti klavesy

/** Nova vlna na klavese; predchozi, ktera jeste bezi, se presune na druhe misto a dobehne. */
internal fun startRing(k: Key, now: Long, bad: Boolean, x: Float, y: Float) {
    if (k.ringAt != 0L) {
        k.ringAt2 = k.ringAt
        k.ringBad2 = k.ringBad
        k.ringX2 = k.ringX
        k.ringY2 = k.ringY
    }
    k.ringAt = now
    k.ringBad = bad
    k.ringX = x
    k.ringY = y
}

// --- "Kresleni"

/** Tah skoncil: cara jeste chvili stoji, pak odjede. */
internal fun endDrawn(line: DrawnLine, now: Long) {
    line.live = false
    line.endAt = now
}

/** Misto pro caru noveho tahu. Stojici stare cary se rovnou rozjedou pryc a dojedou vedle nove. */
internal fun KeyboardView.nextDrawn(now: Long): DrawnLine {
    var slot = 0
    var free = false
    for (i in drawnLines.indices) {
        val l = drawnLines[i]
        if (l.endAt == 0L) {
            if (!free) slot = i
            free = true
        } else {
            if (!free && l.endAt < drawnLines[slot].endAt) slot = i
            if (l.rideMs == 0L) l.endAt = min(l.endAt, now - drawnHold())
        }
    }
    drawnNow = slot
    val line = drawnLines[slot]
    line.clear()
    line.live = true
    line.stroke = downTime
    return line
}

/** Ukazka zacina znovu uprostred tahu: nedokoncena cara se zahodi. */
internal fun KeyboardView.dropLiveDrawn() {
    if (trailHeld && drawnLines[drawnNow].live) drawnLines[drawnNow].clear()
}

/** Predchozi slovo uvolni misto dalsimu: doleti, problikne a hned zacne mizet. */
internal fun KeyboardView.nextFly(now: Long): FlyRun {
    var slot = flyRuns[0]
    var free = false
    for (r in flyRuns) {
        if (r.count == 0) {
            if (!free) slot = r
            free = true
        } else {
            if (!free && r.start < slot.start) slot = r
            r.fadeAt = min(r.fadeAt, max(now, r.start + FLY_MS + FLY_POP_MS))
        }
    }
    return slot
}

/** Pruhlednost znaku na klavese `ki`, jejiz pismeno prave leti (1 = zustava na klavese). */
internal fun KeyboardView.flyLabel(ki: Int, now: Long): Float {
    var a = 1f
    for (r in flyRuns) for (j in 0 until r.count) if (r.key[j] == ki) {
        a = min(a, ((now - r.fadeAt) / (FLY_FADE_MS * doneTime)).coerceIn(0f, 1f))
    }
    return a
}

/** Klavesa po ukazce v klidu: zadny pohyb, otoceni ani kour. */
internal fun Key.stopMotion() {
    liftAt = 0L
    liftNextAt = 0L
    clearSmoke()
}
