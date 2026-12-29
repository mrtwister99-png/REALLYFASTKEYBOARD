package cz.reallyfast

import android.view.View
import android.widget.LinearLayout
import cz.reallyfast.AppearanceActivity.Companion.CAT_COLORS
import cz.reallyfast.AppearanceActivity.Companion.CAT_KEYS
import cz.reallyfast.AppearanceActivity.Companion.CAT_SHAPE
import cz.reallyfast.AppearanceActivity.Companion.CAT_STYLES
import cz.reallyfast.AppearanceActivity.Companion.CAT_SWIPE
import cz.reallyfast.AppearanceActivity.Companion.CAT_TAP
import cz.reallyfast.AppearanceActivity.Companion.CAT_WAITING
import cz.reallyfast.AppearanceActivity.Companion.TEST_HALO

// Zalozky obrazovky Vzhled a prepinani jejich obsahu.
// Presunuto z Appearance.kt, kde zustava stav obrazovky.

/** Jedna zalozka (u efektu dve): builder obsahu a jestli je zamcena. */
internal class CatDef(
    val levels: List<(LinearLayout) -> Unit>,
    var locked: Boolean = false,
    /** Casti obsahu (vybrana je vzdy jedna); `levels` pak jdou po castech. */
    val parts: List<Int> = emptyList(),
)

internal fun AppearanceActivity.buildTabs(): View {
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.clipChildren = false
    tabsBox = column
    val block = NeonTabs(this, tabCats.size)
    tabNeon = block
    val blockParams = rowParams()
    blockParams.setMargins(dp(16f), dp(2f), dp(16f), dp(6f))
    column.addView(block, blockParams)
    // Dve rady po trech, at je kazda zalozka videt bez posouvani.
    var bar = LinearLayout(this)
    val names = intArrayOf(R.string.tab_styles, R.string.tab_shape, R.string.tab_colors, R.string.tab_effects, R.string.tab_keys, R.string.cat_waiting)
    for ((i, res) in names.withIndex()) {
        if (i % 3 == 0) {
            bar = LinearLayout(this)
            val rowLp = rowParams()
            if (i > 0) rowLp.topMargin = dp(6f)
            block.addView(bar, rowLp)
        }
        val p = tabPill(getString(res))
        p.setPadding(dp(4f), 0, dp(4f), 0)
        p.maxLines = 1
        if (res == R.string.cat_waiting) waitingTitle = p
        p.setOnClickListener {
            val cat = tabCats[i]
            if (catDefs[cat].locked) notice(R.string.tab_locked) else {
                val old = tabCats.indexOf(if (expandedCat == CAT_SWIPE) CAT_TAP else expandedCat)
                if (old != i) UiSounds.tap(i > old)
                switchCat(cat)
            }
        }
        tabPills.add(p)
        block.register(p)
        val lp = LinearLayout.LayoutParams(0, dp(36f), 1f)
        if (i % 3 > 0) lp.leftMargin = dp(8f)
        bar.addView(p, lp)
    }
    // Efekty maji dve casti: po klepnuti a pri tahu.
    fxBar = StateBar(this, listOf(getString(R.string.cat_tap_anim), getString(R.string.fx_sub_swipe))) { switchCat(if (it == 0) CAT_TAP else CAT_SWIPE) }
    fxBar.visibility = View.GONE
    val fxParams = rowParams()
    fxParams.height = dp(42f)
    fxParams.setMargins(dp(16f), dp(2f), dp(16f), dp(4f))
    column.addView(fxBar, fxParams)
    return column
}

/** Tah do strany: sousedni zalozka (Efekty maji dve casti po sobe); zamcena se preskoci tim, ze se nic nestane. */
internal fun AppearanceActivity.stepCat(by: Int) {
    val order = intArrayOf(CAT_STYLES, CAT_SHAPE, CAT_COLORS, CAT_TAP, CAT_SWIPE, CAT_KEYS, CAT_WAITING)
    val cat = order.getOrNull(order.indexOf(expandedCat) + by) ?: return
    if (catDefs[cat].locked) return
    UiSounds.tap(by > 0)
    switchCat(cat)
}

/** Presune svetlo zalozky na obsah `cat` (obe casti Efektu maji jednu zalozku). */
internal fun AppearanceActivity.lightTab(cat: Int) = tabNeon.select(tabCats.indexOf(if (cat == CAT_SWIPE) CAT_TAP else cat))

internal fun AppearanceActivity.paintTabs() {
    for ((i, p) in tabPills.withIndex()) {
        p.alpha = if (catDefs.getOrNull(tabCats[i])?.locked == true) 0.45f else 1f
    }
    lightTab(expandedCat)
    val effects = expandedCat == CAT_TAP || expandedCat == CAT_SWIPE
    if (effects) fxBar.select(if (expandedCat == CAT_TAP) 0 else 1)
    fxBar.visibility = if (effects) View.VISIBLE else View.GONE
}

/** Obsah jedne zalozky (sklada se az pri prvnim zobrazeni). */
internal fun AppearanceActivity.buildCategory(container: LinearLayout, def: CatDef) {
    val index = catBodies.size
    val body = LinearLayout(this)
    body.orientation = LinearLayout.VERTICAL
    body.visibility = View.GONE
    var partBar: StateBar? = null
    if (def.parts.isNotEmpty()) {
        partBar = StateBar(this, def.parts.map { getString(it) }) { catPart[index] = it; showLevel(index) }
        val lp = rowParams()
        lp.height = dp(44f)
        lp.bottomMargin = dp(8f)
        body.addView(partBar, lp)
    }
    val boxes = ArrayList<LinearLayout>()
    repeat(def.levels.size) {
        val lb = LinearLayout(this)
        lb.orientation = LinearLayout.VERTICAL
        lb.visibility = View.GONE
        body.addView(lb, rowParams())
        boxes.add(lb)
    }
    container.addView(body, rowParams())
    catBodies.add(body)
    catLevelBoxes.add(boxes)
    catPartBars.add(partBar)
}

/** Otevre vyber efektu a nastavi ten zadany (`druh:hodnota`, treba `tail:neon`), hned bezi v nahledu. */
internal fun AppearanceActivity.openEffect(which: String) {
    val value = which.substringAfter(':')
    val kind = which.substringBefore(':')
    if (kind == "tap") {
        expandCat(CAT_TAP)
        updateAll("key_glow" to true, "tap_effect" to value)
        return
    }
    expandCat(CAT_SWIPE)
    catPart[CAT_SWIPE] = when (kind) { "tail" -> 0; "trace" -> 1; else -> 2 }
    showLevel(CAT_SWIPE)
    when (kind) {
        "tail" -> updateAll("swipe_trail" to true, "trail_style" to value)
        "trace" -> updateAll("trail_extra" to value, "trail_lift" to false)
        else -> updateAll("swipe_glow" to true, "glow_style" to value)
    }
}

/** Zobrazi obsah `index` (postavi se pri prvnim zobrazeni). */
internal fun AppearanceActivity.showLevel(index: Int) {
    val def = catDefs[index]
    val shown = if (def.parts.isEmpty()) 0 else catPart[index]
    for ((j, b) in catLevelBoxes[index].withIndex()) {
        b.visibility = if (j == shown) View.VISIBLE else View.GONE
        if (j == shown && b.childCount == 0) def.levels[j](b)
    }
    paintPills()
}

internal fun AppearanceActivity.expandCat(index: Int) {
    currentBubble?.hide(immediate = true)
    for ((i, b) in catBodies.withIndex()) if (i != index) b.visibility = View.GONE
    expandedCat = index
    // Ukazky v Po klepnuti a Swipe maji bezet na klavesnici s pismeny, ne na cislech ci symbolech.
    if (index == CAT_TAP || index == CAT_SWIPE || index == CAT_COLORS || (index == CAT_WAITING && waitingState > 0)) ensureLettersForDemo()
    // Ukazka z predchozi zalozky skonci, nahled zase predvadi vsechno.
    if (hasPreview) {
        preview.stopDemos()
        demoOnly(0)
    }
    catBodies[index].visibility = View.VISIBLE
    catPart[index] = 0
    showLevel(index)
    paintTabs()
    // Konfigurace klaves: test zhasne, klepnuti na klavesu ji upravuje.
    if (index == CAT_KEYS && testMode) stopTest()
    autoTestIfNeeded()
    applyImeLayout()
    tabScroll.scrollTo(0, 0)
}

internal fun AppearanceActivity.paintPills() {
    val a = accent
    modeBar?.select(when (shownMode) { MODE_SYMBOLS -> 1; MODE_SYMBOLS2 -> 2; else -> 0 })
    for ((i, bar) in catPartBars.withIndex()) bar?.select(catPart[i])
    // Tlacitko TEST: zapnuty test sviti zlute (vypln a mekka zare), vypnuty je zhasnuty (jen tlumeny obrys).
    testButton.background = if (testMode) {
        rounded(ChevronView.YELLOW, dp(18f).toFloat()).apply { setStroke(dp(3f), TEST_HALO) }
    } else {
        rounded(0, dp(18f).toFloat()).apply { setStroke(dp(1.5f), dim) }
    }
    testButton.setTextColor(if (testMode) 0xFF111113.toInt() else dim)
    testButton.isSelected = testMode
    hintAdjustButton?.setTextColor(a)
    labelAdjustButton?.setTextColor(a)
}
