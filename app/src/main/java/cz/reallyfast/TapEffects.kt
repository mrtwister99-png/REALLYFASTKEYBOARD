package cz.reallyfast

import cz.reallyfast.KeyboardView.Key
import kotlin.math.PI

// Ktery efekt se spusti po klepnuti na klavesu (stisk i ukazky v nastaveni).

/**
 * Spusti zvoleny efekt na klavese `k` od casu `at`. Skutecny stisk necha Neon svitit, dokud prst drzi;
 * ukazka (`demo`) ho rovnou nechava doznivat a Plazmu zacina uprostred klavesy.
 */
internal fun KeyboardView.startTapEffect(k: Key, at: Long, demo: Boolean = false) {
    when {
        paintEffect -> paintKey(k, at)
        glitchEffect -> startGlitch(k, at)
        ghostEffect -> startGhost(k, at)
        orbitEffect -> {
            k.neonCol = nextNeon()
            k.fxCol2 = secondNeon()
            k.orbitStart = random.nextFloat()
            k.orbitAt = at
        }
        popEffect -> {
            k.neonCol = nextNeon()
            k.popSeed = random.nextFloat() * 2f * PI.toFloat()
            k.popAt = at
        }
        plasmaEffect -> {
            k.neonCol = nextNeon()
            k.fxCol2 = secondNeon()
            k.plasmaX = if (demo) 0.5f else 0.15f + random.nextFloat() * 0.7f
            k.plasmaY = if (demo) 0.5f else 0.15f + random.nextFloat() * 0.7f
            k.plasmaAt = at
        }
        cutEffect -> {
            k.neonCol = nextNeon()
            // Rez muze prijit z libovolne strany.
            k.cutTilt = random.nextFloat() * 360f
            k.cutAt = at
        }
        else -> {
            k.neonCol = nextNeon()
            k.neonAt = if (demo) at else -1L
            // Guma: klavesa se pod prstem zmackne a po pusteni se rozkmita zpatky; barvi se jako Neon.
            if (rubberEffect && animate) {
                k.rubberAt = at
                k.rubberUp = if (demo) at + RUBBER_DEMO_MS else 0L
            }
            // Tvary: klavesa se pod prstem promeni v jiny tvar a po pusteni se vrati; barvi se jako Neon.
            if (shapeEffect && animate) startShape(k, at, demo)
        }
    }
}
