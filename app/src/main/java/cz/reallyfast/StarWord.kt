package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Uspesne slovo "All Stars": klavesy slova se po rade zmeni na hvezdicky, trochu povyrostou a kolem proleti jiskry.
// Tvar kresli drawBox (Shapes.STAR), tady je prubeh a jiskry. Kresleni nealokuje.

/** Cista logika (test StarWordTest). */
internal object StarWord {
    const val STEP_MS = 120L
    private const val IN_MS = 340L
    private const val HOLD_MS = 1000L
    private const val OUT_MS = 650L
    const val KEY_MS = IN_MS + HOLD_MS + OUT_MS
    const val SPARKS = 8
    private const val SPARK_FROM_MS = 90L
    private const val SPARK_MS = 1400L
    const val GROW = 0.14f

    fun total(count: Int, by: Float = 1f): Long = (count - 1) * STEP_MS + keyMs(by)

    /** Delka na jedne klavese, kdyz hvezda drzi a mizi `by`krat dele. */
    fun keyMs(by: Float): Long = IN_MS + (HOLD_MS + OUT_MS).stretch(by)

    /** Promena klavesy 0 (klavesa) .. 1 (hvezda, s malym presahem) `t` ms po jejim zacatku. */
    fun shape(t: Long, by: Float = 1f): Float {
        if (t !in 1L until keyMs(by)) return 0f
        val hold = IN_MS + HOLD_MS.stretch(by)
        if (t >= hold) {
            val q = min(1f, (t - hold) / (OUT_MS * by))
            return 1f - q * q * (3f - 2f * q)
        }
        val x = min(1f, t / IN_MS.toFloat()) - 1f
        return 1f + 2.70158f * x * x * x + 1.70158f * x * x
    }

    /** Prubeh letu jiskry `i` 0..1; mimo let -1. */
    fun spark(t: Long, i: Int): Float {
        val q = (t - SPARK_FROM_MS - i * 22L) / (SPARK_MS - SPARKS * 22L).toFloat()
        return if (q <= 0f || q >= 1f) -1f else q
    }
}

/** Promena klavesy v tomto snimku podle slova, ktere vybral glowAmount. */
internal fun KeyboardView.starShape(now: Long): Float =
    if (glowHit < 0) 0f else StarWord.shape(now - glowPicked.start - glowHit * StarWord.STEP_MS, doneTime)

/** Jiskry kolem hvezd: kazda obleti kus klavesy, vzdaluje se a hasne. */
internal fun KeyboardView.drawStarSparks(canvas: Canvas, now: Long) {
    fill.style = Paint.Style.FILL
    for (run in glowRuns) for (j in 0 until run.count) {
        val t = now - run.start - j * StarWord.STEP_MS
        if (t !in 1L until StarWord.keyMs(min(1f, doneTime))) continue
        val k = keys.getOrNull(run.seq[j]) ?: continue
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        applyRainbow(cx)
        val base = swipeGlowCol(1f, -1, cx)
        val size = min(k.vw, k.h) / 2f
        val seed = run.seed + j * 31
        for (i in 0 until StarWord.SPARKS) {
            // Pri kratsi dobe barev jiskry proleti rychleji, aby dobehly s hvezdou.
            val q = StarWord.spark(if (doneTime < 1f) (t / doneTime).toLong() else t, i)
            if (q < 0f) continue
            val turn = if (i % 2 == 0) 1f else -1f
            val a = 2f * PI.toFloat() * (i + sparkRand(seed, i, 41)) / StarWord.SPARKS + turn * 1.1f * q
            val far = size * (0.9f + (0.8f + 0.7f * sparkRand(seed, i, 42)) * (1f - (1f - q) * (1f - q)))
            val s = size * (0.13f + 0.11f * sparkRand(seed, i, 43)) * min(1f, q * 6f) * (1f - q * q * 0.6f)
            val c = Theme.blend(base, WHITE, 0.25f + 0.55f * sparkRand(seed, i, 44))
            fill.color = (c and 0x00FFFFFF) or ((255f * min(1f, 2.2f * (1f - q))).toInt().coerceIn(0, 255) shl 24)
            canvas.save()
            canvas.translate(cx + far * cos(a), cy + far * sin(a))
            canvas.rotate(turn * 200f * q)
            canvas.scale(max(0.01f, s), max(0.01f, s))
            canvas.drawPath(starPath, fill)
            canvas.restore()
        }
    }
}

/** Mala hvezdicka kolem nuly pro jiskry (vytvori se jednou). */
internal fun makeStarPath(): Path = Path().apply {
    val pts = Shapes.unit[Shapes.STAR]
    for (i in 0 until Shapes.POINTS) if (i == 0) moveTo(pts[0], pts[1]) else lineTo(pts[i * 2], pts[i * 2 + 1])
    close()
}
