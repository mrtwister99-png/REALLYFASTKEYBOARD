package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key

// Efekt po klepnuti "Duch": dva pulzy po sobe.

/** Duch: kazda ze ctyr vln dostane nahodne jednu ze dvou barev (bez druhe barvy vsechny barvu efektu). */
internal fun KeyboardView.startGhost(k: Key, at: Long) {
    val main = mainNeon()
    k.neonCol = main
    k.ghostCol2 = otherNeon(main)
    k.ghostMask = if (k.ghostCol2 == main) 0 else random.nextInt(4)
    k.ghostAt = at
}

/** Dozvuky Ducha pres uz nakreslene klavesy. */
internal fun KeyboardView.drawGhosts(canvas: Canvas, now: Long, radius: Float) {
    // Duch: dozvuky se kresli az po vsech klavesach, aby prosly pres sousedni klavesy na obe strany (doleva i doprava).
    val gfx2 = ghostFx
    if (gfx2 != null) {
        val gpad = 18f * density
        for (gi in keys.indices) {
            val k = keys[gi]
            if (k.ghostAt == 0L) continue
            val gt = tapClock(now - k.ghostAt)
            if (gt >= GHOST_SECOND_MS + GHOST_MS) {
                k.ghostAt = 0L
                continue
            }
            frameAnimating = true
            if (gt < 0L) continue
            val gcx = k.vx + k.vw / 2f
            applyRainbow(gcx)
            val gcy = k.y + k.h / 2f
            val ghw = k.vw / 2f - padX
            val ghh = k.h / 2f - padY
            val gn = if (k.neonCol != 0) k.neonCol else neon
            val gc2 = if (k.ghostCol2 != 0) k.ghostCol2 else gn
            // Vzdy bezi jen jeden pulz; mezi prvnim a druhym je kratka mezera.
            val second = gt >= GHOST_SECOND_MS
            val pt = if (second) gt - GHOST_SECOND_MS else gt
            if (pt < GHOST_MS) {
                val colored = (k.ghostMask shr (if (second) 1 else 0)) and 1 == 1
                gfx2.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, pt / GHOST_MS.toFloat(), if (colored) gc2 else gn, density)
            }
        }
    }
}
