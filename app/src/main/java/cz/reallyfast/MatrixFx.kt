package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.ceil

/**
 * Vypln z padajicich znaku: pri plneni jedou sloupce shora dolu s jasnym znakem v cele, pri mizeni za sebou sloupce
 * smazou. Kresli se obycejnym textem, takze funguje na vsech verzich Androidu. Pri kresleni nic nealokuje.
 */
class MatrixFx {
    private val ground = Paint()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }
    private val clip = Path()
    private val box = RectF()

    /** Polovicni katakana, pokud ji pismo telefonu ma, jinak jen cislice a pismena. */
    private val glyphs = ((if (ink.hasGlyph("\uFF71")) String(CharArray(44) { '\uFF71' + it }) else "ABCDEFHKLMNRTXYZ") + "0123456789").toCharArray()

    /** `v` = kolik je zaplneno (0..1), `leaving` = prave mizi, `time` = cas stridani znaku v sekundach. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, seed: Int, v: Float, leaving: Boolean, time: Float) {
        if (w <= 0f || h <= 0f || v <= 0f) return
        val cols = ceil(w / (7.5f * density)).toInt()
        val rows = ceil(h / (8.5f * density)).toInt()
        val cw = w / cols
        val ch = h / rows
        ink.textSize = ch
        box.set(left, top, left + w, top + h)
        clip.rewind()
        clip.addRoundRect(box, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        ground.color = GROUND
        val p = if (leaving) 1f - v else v
        for (c in 0 until cols) {
            // Celo sloupce v radcich; kazdy sloupec vyrazi jindy.
            val head = (p * (1f + SPREAD) - sparkRand(seed, c, 31) * SPREAD) * (rows + TAIL)
            for (r in 0 until rows) {
                val behind = head - r
                if (leaving && behind > 1f || !leaving && behind <= 0f) continue
                val x = left + c * cw
                val y = top + r * ch
                if (!leaving || behind <= 0f) canvas.drawRect(x, y, x + cw + 0.5f, y + ch + 0.5f, ground)
                val lead = behind > 0f && behind <= 1f
                val glow = if (leaving) REST + 0.2f else (1f - behind / TAIL).coerceIn(REST, 1f)
                val at = r * cols + c
                val swap = (time * (4f + 7f * sparkRand(seed, at, 32)) + 9f * sparkRand(seed, at, 33)).toInt()
                ink.color = if (lead) LEAD else GREEN
                ink.alpha = if (lead) 255 else (255f * glow * (0.55f + 0.45f * sparkRand(seed, at, 34))).toInt()
                val g = (sparkRand(seed + swap * 17, at, 35) * glyphs.size).toInt().coerceAtMost(glyphs.size - 1)
                canvas.drawText(glyphs, g, 1, x + cw / 2f, y + ch * 0.86f, ink)
            }
        }
        canvas.restore()
    }

    companion object {
        const val GREEN = 0xFF2BFF6A.toInt()
        private const val LEAD = 0xFFE9FFF0.toInt()
        private const val GROUND = 0xFF03190B.toInt()
        private const val SPREAD = 0.6f
        private const val TAIL = 5f
        /** Jas znaku v klidu: nizky, aby byl popisek dobre citelny. */
        private const val REST = 0.42f
    }
}
