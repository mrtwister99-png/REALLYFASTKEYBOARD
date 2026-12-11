package cz.reallyfast

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import cz.reallyfast.AppearanceActivity.Companion.KEY_CHOSEN_SLOT
import cz.reallyfast.AppearanceActivity.Companion.STYLE_SLOTS
import cz.reallyfast.AppearanceActivity.Companion.UI_PREFS

// Pevna hlavicka obrazovky: Zpet, Test, nahodny styl, sdileni, obnova, Ulozit a profily.
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/** Pevna hlavicka: Zpet (vlevo), Test a Ulozit (vpravo) a pod nimi posuvnik se styly 1-5 (nejvyse pul sirky). */
internal fun AppearanceActivity.buildHeader(): LinearLayout {
    val header = LinearLayout(this)
    header.orientation = LinearLayout.VERTICAL
    header.setBackgroundColor(bg)
    header.setPadding(dp(14f), dp(10f), dp(14f), dp(6f))
    // Zpet vlevo, Test / Obnovit / Ulozit vpravo (pevne ke krajum, ne pres pruznou mezeru).
    // Jeden vodorovny radek: Zpet vlevo, pruzna mezera, Test / Obnovit / Ulozit vpravo (nic se neprekryva).
    val top = LinearLayout(this)
    top.orientation = LinearLayout.HORIZONTAL
    top.gravity = Gravity.CENTER_VERTICAL
    val right = LinearLayout(this)
    right.gravity = Gravity.CENTER_VERTICAL
    // Zpetna sipka: tlacitko zustane stat, sipka z nej po klepnuti vystreli doleva.
    val back = FrameLayout(this)
    back.clipChildren = false
    val arrow = chevron(false, 42f, text, back = true)
    arrow.contentDescription = getString(R.string.back)
    back.addView(arrow, FrameLayout.LayoutParams(dp(48f), dp(42f)))
    back.setOnClickListener { if (arrow.isEnabled) playBack(arrow) { if (!onBackRequested()) finish() else arrow.returnHome() } }
    arrow.setOnClickListener { back.performClick() }
    backBtn = back
    backArrow = arrow
    top.clipChildren = false
    header.clipChildren = false
    top.addView(back, LinearLayout.LayoutParams(dp(48f), dp(42f)))
    top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    val test = label(getString(R.string.preview_test), 13f)
    test.typeface = Typeface.DEFAULT_BOLD
    test.letterSpacing = 0.08f
    test.gravity = Gravity.CENTER
    test.setPadding(dp(20f), 0, dp(20f), 0)
    test.setOnClickListener { if (testMode) stopTest() else startTest() }
    testButton = test
    val tlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f))
    tlp.rightMargin = dp(8f)
    right.addView(test, tlp)
    // R: uplne nahodny styl (barvy, tvary, efekty); vratit ho jde tlacitkem Obnovit nebo dalsim R.
    val rnd = label("", 17f)
    rnd.typeface = Typeface.DEFAULT_BOLD
    rnd.gravity = Gravity.CENTER
    rnd.contentDescription = getString(R.string.style_random)
    rnd.setOnClickListener {
        // Potvrzeni: nahodny styl prepise vsechny barvy aktualniho vzhledu, at to nikdo neudela omylem.
        confirmDialog(getString(R.string.style_random_confirm), getString(R.string.style_random_do), getString(R.string.cancel), false, accent) {
            // Nejdriv se vse tise vyrandomizuje (bez ztlumeni a bez ukazek), az pak se rozbehne animace.
            randomStyle()
            shakeIcon(randomIcon)
            rnd.postDelayed({
                confetti(rnd)
                afterRandomDemo()
            }, 150L)
        }
    }
    randomBtn = rnd
    val rndLp = LinearLayout.LayoutParams(dp(42f), dp(42f))
    rndLp.rightMargin = dp(8f)
    // Kolem R bezi duhovy obrys: nabehne dokola, odbehne do nuly a znovu.
    val rndHolder = FrameLayout(this)
    rndHolder.addView(rnd, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    // Ikona kostky (obrazek), barvi se podle motivu; klepnuti propusti na tlacitko pod ni.
    val rIcon = ImageView(this)
    rIcon.setImageResource(R.drawable.ic_random)
    rIcon.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
    rIcon.setColorFilter(text, PorterDuff.Mode.SRC_IN)
    randomIcon = rIcon
    rndHolder.addView(rIcon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    rndHolder.addView(RainbowRingView(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    right.addView(rndHolder, rndLp)
    // Sdilet: zkopiruje kod soucasneho designu (Rychle, rozlozeni a pismo, barvy, animace po kliknuti, swipe) do schranky.
    // Jen obrys kolecka (bez vyplne), stejne jako u Obnovit; barva obrysu se nastavuje v updateActions.
    val share = FrameLayout(this)
    share.contentDescription = getString(R.string.share_design)
    val sIcon = ImageView(this)
    sIcon.setImageResource(R.drawable.ic_share)
    sIcon.setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
    sIcon.setColorFilter(text, PorterDuff.Mode.SRC_IN)
    sIcon.translationX = -1f
    shareIcon = sIcon
    share.addView(sIcon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    share.setOnClickListener {
        // Ikona se nejdriv otoci o 360 stupnu, teprve pak se otevre sdileni.
        if (!sharing) {
            sharing = true
            val ic = shareIcon
            ic.animate().cancel()
            ic.rotation = 0f
            ic.animate().rotation(360f).setDuration(450L).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
                ic.rotation = 0f
                sharing = false
                shareDesign()
            }.start()
        }
    }
    shareBtn = share
    val shareLp = LinearLayout.LayoutParams(dp(42f), dp(42f))
    shareLp.rightMargin = dp(8f)
    right.addView(share, shareLp)
    // Obnova profilu: nedokonceny kruh se sipkou na konci; po zeptani nacte do vybraneho profilu vychozi vzhled.
    val restore = FrameLayout(this)
    val ricon = RestoreIconView(this, text)
    restore.contentDescription = getString(R.string.style_restore)
    restore.addView(ricon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    restore.setOnClickListener { askRestoreSlot() }
    restoreBtn = restore
    restoreIcon = ricon
    val rlp0 = LinearLayout.LayoutParams(dp(42f), dp(42f))
    rlp0.rightMargin = dp(8f)
    right.addView(restore, rlp0)
    val s = SaveButton(this)
    s.text = getString(R.string.save)
    s.setTextColor(text)
    s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    s.gravity = Gravity.CENTER
    s.typeface = Typeface.DEFAULT_BOLD
    s.setPadding(dp(24f), 0, dp(24f), 0)
    saveBtn = s
    // Po ulozeni se tlacitko zvetsi a barvy (zelena zleva, zluta zprava) ho zaplni jako vrchni vrstva.
    right.clipChildren = false
    s.setOnClickListener {
        if (saveSlot()) {
            // Tlacitko se zvetsi, zleva nabiha zelena a zprava zluta do stredu, pak se vrati do normalu.
            s.animate().cancel()
            s.animate().scaleX(1.3f).scaleY(1.3f).setDuration(200L).start()
            s.play(1000L) { s.animate().scaleX(1f).scaleY(1f).setDuration(260L).start() }
        }
    }
    right.addView(s, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f)))
    top.addView(right, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f)))
    header.addView(top, rowParams())

    val bar = LinearLayout(this)
    bar.gravity = Gravity.CENTER
    val size = dp(40f)
    for (i in 0 until STYLE_SLOTS) {
        val v = StyleSlotView(this, (i + 1).toString(), size)
        v.contentDescription = getString(R.string.style_slot_n, i + 1)
        v.setOnClickListener { pickSlot(i) }
        slotViews.add(v)
        val lp = LinearLayout.LayoutParams(size, size)
        if (i > 0) lp.leftMargin = dp(10f)
        bar.addView(v, lp)
    }
    val remembered = getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getInt(KEY_CHOSEN_SLOT, -1)
    // Vzdy je vybrany nejaky profil (vychozi prvni), aby bylo jasne, co se upravuje.
    chosenSlot = (0 until STYLE_SLOTS).firstOrNull { slotMatches(it) }
        ?: remembered.takeIf { it in 0 until STYLE_SLOTS } ?: 0
    val plp = rowParams()
    plp.topMargin = dp(6f)
    header.addView(bar, plp)
    paintSlots()
    updateActions()
    return header
}
