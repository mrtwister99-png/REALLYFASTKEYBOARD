package cz.reallyfast

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.AnimationUtils
import kotlin.math.abs

/**
 * Posuvne tlacitko ze zele: pri jizde za prstem vlaje vrskem pozadu a protahne se, po zastaveni se klepe, stisk ho zmackne.
 * Pohyb pocitaji dve pruziny primo pri kresleni; kdyz se ustali, prekreslovani skonci. Kresleni nealokuje.
 */
class JellyThumb(private val sizePx: Int, color: Int, private val host: View) : Drawable(), HoldThumb {
    private val d = host.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * d
        this.color = color
    }
    private val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.2f * d
        this.color = 0x8CFFFFFF.toInt()
    }
    private val path = Path()
    private var held = false
    private var lastX = Float.NaN
    private var lastMs = 0L

    // Pruziny: `lean` = o kolik je vrsek pozadu (px), `squash` = zmacknuti (kladne = nizsi a sirsi).
    private var lean = 0f
    private var leanV = 0f
    private var squash = 0f
    private var squashV = 0f

    /** Prst drzi posuvnik: zele je pruhledne, aby neprekryvalo linku. */
    override fun setHeld(h: Boolean) {
        if (held == h) return
        held = h
        if (RustBridge.settings.animations) squashV += if (h) 5f else -6.5f
        invalidateSelf()
        host.invalidate()
    }

    private fun step(dt: Float) {
        leanV += (-520f * lean - 11f * leanV) * dt
        lean += leanV * dt
        squashV += (-640f * squash - 11f * squashV) * dt
        squash += squashV * dt
    }

    override fun draw(canvas: Canvas) {
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val now = AnimationUtils.currentAnimationTimeMillis()
        val moved = if (lastX.isNaN()) 0f else cx - lastX
        lastX = cx
        if (!RustBridge.settings.animations) {
            lean = 0f; leanV = 0f; squash = 0f; squashV = 0f
        } else {
            val most = 13f * d
            lean = (lean - moved).coerceIn(-most, most)
            // Po klidu se zacina od jednoho snimku, dlouha pauza by pruziny rozhodila.
            var left = (now - lastMs).coerceIn(0L, 32L) / 1000f
            while (left > 0f) {
                step(minOf(left, 0.004f))
                left -= 0.004f
            }
            lean = lean.coerceIn(-most, most)
            squash = squash.coerceIn(-0.3f, 0.3f)
        }
        lastMs = now

        // Pohyb zele zaroven protahne do strany a trochu snizi.
        val pull = abs(lean) / sizePx
        val hw = sizePx / 2f * (1f + squash * 0.8f + pull * 0.3f)
        val hh = sizePx / 2f * (1f - squash - pull * 0.22f)
        val base = cy + sizePx / 2f
        val top = base - 2f * hh
        val tx = cx + lean
        val bx = cx + lean * 0.15f
        val mid = (top + base) / 2f
        val belly = hw * (1.04f + squash * 0.35f)
        val r = minOf(hw, hh) * 0.5f
        path.rewind()
        path.moveTo(tx - hw + r, top)
        path.lineTo(tx + hw - r, top)
        path.quadTo(tx + hw, top, tx + hw + (bx - tx) * 0.2f, top + r)
        path.quadTo((tx + bx) / 2f + belly, mid, bx + hw + (tx - bx) * 0.2f, base - r)
        path.quadTo(bx + hw, base, bx + hw - r, base)
        path.lineTo(bx - hw + r, base)
        path.quadTo(bx - hw, base, bx - hw + (tx - bx) * 0.2f, base - r)
        path.quadTo((tx + bx) / 2f - belly, mid, tx - hw + (bx - tx) * 0.2f, top + r)
        path.quadTo(tx - hw, top, tx - hw + r, top)
        path.close()
        fill.alpha = if (held) 110 else 235
        canvas.drawPath(path, fill)
        canvas.drawPath(path, line)
        // Odlesk po levem hornim rohu.
        path.rewind()
        path.moveTo(tx - hw * 0.66f, top + hh * 0.78f)
        path.quadTo(tx - hw * 0.66f, top + hh * 0.34f, tx - hw * 0.12f, top + hh * 0.34f)
        canvas.drawPath(path, gloss)

        val alive = abs(lean) > 0.3f || abs(leanV) > 6f || abs(squash) > 0.006f || abs(squashV) > 0.12f
        if (alive) host.postInvalidateOnAnimation() else { lean = 0f; leanV = 0f; squash = 0f; squashV = 0f }
    }

    override fun getIntrinsicWidth() = sizePx
    override fun getIntrinsicHeight() = sizePx
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Posuvne tlacitko, ktere vi, ze ho drzi prst. */
interface HoldThumb {
    fun setHeld(h: Boolean)
}
