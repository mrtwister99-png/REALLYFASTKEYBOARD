package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.ceil

/**
 * Vypln z padajicich znaku: pri plneni jedou sloupce shora dolu s jasnym znakem v cele, pri mizeni za sebou sloupce
 * smazou; v plnem dilu znaky padaji dal. Kresli se obycejnym textem, takze funguje na vsech verzich Androidu. Pri kresleni nic nealokuje.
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
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, seed: Int, v: Float, leaving: Boolean, time: Float, color: Int) {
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
        ground.color = Theme.blend(color, BLACK, 0.88f)
        val leadColor = Theme.blend(color, WHITE, 0.8f)
        val p = if (leaving) 1f - v else v
        for (c in 0 until cols) {
            // Celo sloupce v radcich; kazdy sloupec vyrazi jindy.
            val head = (p * (1f + SPREAD) - sparkRand(seed, c, 31) * SPREAD) * (rows + TAIL)
            // V plnem dilu padaji dalsi kapky porad dokola, kazdy sloupec svou rychlosti.
            val lap = (time * (0.28f + 0.3f * sparkRand(seed, c, 36)) + sparkRand(seed, c, 37)) % 1f
            val drop = lap * (rows + TAIL)
            for (r in 0 until rows) {
                val behind = head - r
                if (leaving && behind > 1f || !leaving && behind <= 0f) continue
                val x = left + c * cw
                val y = top + r * ch
                if (!leaving || behind <= 0f) canvas.drawRect(x, y, x + cw + 0.5f, y + ch + 0.5f, ground)
                val lead = behind > 0f && behind <= 1f
                val after = drop - r
                val rain = if (after > 0f) (1f - after / TAIL).coerceAtLeast(0f) * 0.85f else 0f
                val glow = if (leaving) REST + 0.2f else maxOf(1f - behind / TAIL, rain, REST)
                val at = r * cols + c
                val swap = (time * (4f + 7f * sparkRand(seed, at, 32)) + 9f * sparkRand(seed, at, 33)).toInt()
                val tip = !leaving && after > 0f && after <= 1f
                ink.color = if (lead || tip) leadColor else color
                ink.alpha = if (lead) 255 else if (tip) 235 else (255f * glow * (0.55f + 0.45f * sparkRand(seed, at, 34))).toInt()
                val g = (sparkRand(seed + swap * 17, at, 35) * glyphs.size).toInt().coerceAtMost(glyphs.size - 1)
                canvas.drawText(glyphs, g, 1, x + cw / 2f, y + ch * 0.86f, ink)
            }
        }
        canvas.restore()
    }

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val SPREAD = 0.6f
        const val TAIL = 5f
        /** Jas znaku v klidu: nizky, aby byl popisek dobre citelny. */
        const val REST = 0.3f
    }
}
