package cz.reallyfast

/**
 * Rozmisteni profilu pri obnove ze zalohy. `kept` = moje profily, ktere zustanou na svem miste, `skipped` = profily
 * ze zalohy, ktere se nenahraji (musi jich byt stejne). Vysledek pro kazde misto: index profilu ze zalohy, nebo
 * MINE. Kazdy profil ze zalohy zustane na svem cisle; jen ten, na jehoz miste zustava muj, obsadi misto po vynechanem.
 */
internal object ProfilePlan {
    const val MINE = -1

    fun plan(count: Int, kept: Set<Int>, skipped: Set<Int>): IntArray? {
        if (kept.size != skipped.size || (kept + skipped).any { it !in 0 until count }) return null
        val displaced = kept.filter { it !in skipped }.sorted().iterator()
        return IntArray(count) {
            when {
                it in kept -> MINE
                it in skipped -> displaced.next()
                else -> it
            }
        }
    }
}
