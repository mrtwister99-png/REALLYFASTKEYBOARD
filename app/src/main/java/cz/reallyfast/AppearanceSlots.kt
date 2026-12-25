package cz.reallyfast

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.view.ViewGroup
import cz.reallyfast.AppearanceActivity.Companion.AUTOSAVE_MS
import cz.reallyfast.AppearanceActivity.Companion.KEY_CHOSEN_SLOT
import cz.reallyfast.AppearanceActivity.Companion.STYLE_SLOTS
import cz.reallyfast.AppearanceActivity.Companion.UI_PREFS
import org.json.JSONObject

// Profily vzhledu 1-5, ukladani a sdileni.

internal fun slotJson(i: Int): JSONObject? = RustBridge.settings.json.optJSONArray("style_slots")?.optJSONObject(i)

/** Soucasny vzhled je ulozeny ve slotu `i` (vsechny klice slotu maji stejnou hodnotu). */
internal fun slotMatches(i: Int): Boolean {
    val slot = slotJson(i) ?: return false
    val cur = RustBridge.settings.json
    for (k in slot.keys()) if (cur.opt(k)?.toString() != slot.opt(k)?.toString()) return false
    return true
}

/** Pozna, ze se nastaveni od posledne zmenilo (rozsviti Ulozit). */
internal fun AppearanceActivity.trackChange() {
    val cur = RustBridge.settings.json.toString()
    if (cur == lastSnap) return
    changedSinceSave = true // i zmena mimo vzhled profilu (jazyk, rozlozeni...) rozsviti Ulozit
    lastSnap = cur
}

/** Ulozit svici, kdyz se vzhled lisi od vybraneho stylu (bez vybraneho stylu po jakekoli zmene). */
internal fun AppearanceActivity.saveEnabled() = if (chosenSlot in 0 until STYLE_SLOTS) (!slotMatches(chosenSlot) || changedSinceSave) else changedSinceSave

/** Duhove konfety z tlacitka `from` do vsech stran (pridaji se na celou obrazovku a po skonceni zmizi). */
internal fun AppearanceActivity.confetti(from: View) {
    val decor = window.decorView as? ViewGroup ?: return
    val loc = IntArray(2)
    from.getLocationInWindow(loc)
    val v = ConfettiView(this, loc[0] + from.width / 2f, loc[1] + from.height / 2f)
    decor.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    v.start { decor.post { decor.removeView(v) } }
}

internal fun AppearanceActivity.updateActions() {
    val a = accent
    val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    val canSave = saveEnabled()
    // Sdilet a Obnovit: jen obrys kolecka a ikona ve vlastni barve, vzdy bila, nebo cerna, kdyz je pozadi svetle.
    val ringCol = if (Theme.luminance(bg) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    val ringBg = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0)
        setStroke(dp(1.5f), ringCol)
    }
    restoreIcon.color = ringCol
    restoreBtn.background = ringBg
    shareIcon.setColorFilter(ringCol, PorterDuff.Mode.SRC_IN)
    shareBtn.background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL

        setColor(0)
        setStroke(dp(1.5f), ringCol)
    }
    randomBtn.background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0)
        setStroke(dp(1.5f), ringCol)
    }
    // Obnovit jde vzdy: vrati vychozi vzhled vybraneho profilu.
    restoreBtn.isEnabled = true
    restoreBtn.alpha = 1f
    saveBtn.isEnabled = canSave
    saveBtn.alpha = if (canSave) 1f else 0.4f
    val disk = getDrawable(R.drawable.ic_ulozit_export)!!.mutate()
    disk.setTint(if (canSave) onA else text)
    saveBtn.foreground = InsetDrawable(disk, dp(9f))
    saveBtn.background = rounded(if (canSave) a else field, dp(21f).toFloat()).apply { setStroke(dp(1.5f), ringCol) }
}

internal fun AppearanceActivity.rememberSlot(i: Int) {
    getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_CHOSEN_SLOT, i).apply()
}

/** Po navratu na obrazovku: mezitim mohl byt vybran jiny profil, prevezme se (nic se do nej neuklada). */
internal fun AppearanceActivity.adoptChosenSlot() {
    val i = getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getInt(KEY_CHOSEN_SLOT, -1)
    if (i !in 0 until STYLE_SLOTS || i == chosenSlot) return
    ui.removeCallbacks(autosaveRun)
    chosenSlot = i
    changedSinceSave = false
    holdAutosave = false
    lastSnap = RustBridge.settings.json.toString()
    paintSlots()
    updateActions()
}

internal fun AppearanceActivity.paintSlots() {
    for ((i, v) in slotViews.withIndex()) {
        v.look = slotJson(i)?.let { Settings(it) }
        v.ring = accent
        v.chosen = i == chosenSlot
    }
}

/**
 * Klepnuti na slot: rovnou prepne a nacte styl. Ma-li soucasny styl neulozene zmeny, zepta se, zda
 * ho opravdu zmenit bez ulozeni (Ano = prepnout, Ne = zustat).
 */
internal fun AppearanceActivity.pickSlot(i: Int) {
    flushAutosave()
    val unsaved = if (chosenSlot in 0 until STYLE_SLOTS) !slotMatches(chosenSlot) else (0 until STYLE_SLOTS).none { slotMatches(it) }
    if (unsaved) {
        confirmDialog(getString(R.string.style_switch_unsaved), getString(R.string.yes), getString(R.string.no), false) { switchTo(i) }
    } else {
        switchTo(i)
    }
}

internal fun AppearanceActivity.switchTo(i: Int) {
    chosenSlot = i
    rememberSlot(i)
    paintSlots()
    if (!slotMatches(i)) loadSlot(i)
    changedSinceSave = false
    updateActions()
}

internal fun AppearanceActivity.loadSlot(i: Int) {
    RustBridge.loadStyle(i)
    notice(getString(R.string.style_loaded, i + 1))
}

/** Obnova vybraneho profilu: po potvrzeni nacte vychozi vzhled; ulozi se az pozdeji. */
internal fun AppearanceActivity.askRestoreSlot() {
    val i = chosenSlot
    if (i !in 0 until STYLE_SLOTS) return
    confirmDialog(getString(R.string.style_restore_confirm), getString(R.string.yes), getString(R.string.no), false) {
        RustBridge.loadDefaultStyle(i)
        notice(getString(R.string.style_restored_default, i + 1))
        changedSinceSave = true
        // Ulozeny profil se meni az tlacitkem Ulozit nebo dalsi upravou, jak slibuje dotaz.
        ui.removeCallbacks(autosaveRun)
        holdAutosave = true
        paintSlots()
        updateActions()
        restoreIcon.spin()
    }
}

/**
 * Automaticke ukladani: po zmene (vzhled i rozlozeni) se po chvilce klidu aktualni vzhled ulozi do vybraneho profilu.
 * Nepise se, kdyz je vypnute v nastaveni, kdyz se prave nastavuje napoveda (ta se uklada az potvrzenim)
 * ani kdyz neni co ukladat. Odchod z obrazovky a prepnuti profilu ulozeni dokonci hned.
 */
internal fun AppearanceActivity.scheduleAutosave() {
    ui.removeCallbacks(autosaveRun)
    if (!RustBridge.settings.autosaveStyle || adjusting || holdAutosave || !changedSinceSave) return
    ui.postDelayed(autosaveRun, AUTOSAVE_MS)
}

internal fun AppearanceActivity.flushAutosave() {
    ui.removeCallbacks(autosaveRun)
    if (holdAutosave) return
    autosaveNow()
}

internal fun AppearanceActivity.autosaveNow() {
    val i = chosenSlot
    if (i !in 0 until STYLE_SLOTS || adjusting || autosaving || !RustBridge.settings.autosaveStyle) return
    // Uklada se jen to, co se zmenilo na teto obrazovce; pouhy nesouhlas s profilem k prepsani nestaci.
    if (!changedSinceSave) return
    autosaving = true
    try {
        RustBridge.saveStyle(i)
    } finally {
        autosaving = false
    }
    lastSnap = RustBridge.settings.json.toString()
    changedSinceSave = false
    paintSlots()
    updateActions()
}

/** Ulozi aktualni vzhled do vybraneho profilu; vraci true, kdyz se ulozilo. */
internal fun AppearanceActivity.saveSlot(): Boolean {
    val i = chosenSlot
    if (i !in 0 until STYLE_SLOTS) {
        notice(R.string.style_pick_first)
        return false
    }
    RustBridge.saveStyle(i)
    SaveSound.play(this)
    changedSinceSave = false
    paintSlots()
    notice(getString(R.string.style_saved, i + 1))
    return true
}

/**
 * Sdileni designu: kod se zkopiruje do schranky a otevre se systemova nabidka sdileni. Do zpravy jde text s kodem a obrazek
 * nahledu klavesnice (kdyz se povedl vykreslit); kamarad kod zada v Zaloze a obnove.
 */
internal fun AppearanceActivity.sendDesign(copyOnly: Boolean) {
    val code = ShareCode.encode(RustBridge.shareExport())
    if (code.isEmpty()) {
        notice(R.string.share_failed)
        return
    }
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.share_design), code))
    // Vlastni pismo v kodu neni: prijemce dostane systemove.
    val ownFont = KeyFonts.isUser(RustBridge.settings.keyFont)
    fun tell(res: Int, long: Boolean) {
        if (ownFont) notice(getString(res) + " " + getString(R.string.share_font_not_included), long = true) else notice(res, long = long)
    }
    // Jen kod: zustane ve schrance, nic se neodesila.
    if (copyOnly) {
        tell(R.string.share_code_copied_only, long = true)
        return
    }
    val message = getString(R.string.share_message, code, ShareCode.link(code), ShareCode.STORE_URL)
    val uri = renderShareImage()
    val send = Intent(Intent.ACTION_SEND)
    send.putExtra(Intent.EXTRA_TEXT, message)
    if (uri != null) {
        send.type = "image/png"
        send.putExtra(Intent.EXTRA_STREAM, uri)
        send.clipData = android.content.ClipData.newRawUri("", uri)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else {
        send.type = "text/plain"
    }
    try {
        startActivity(Intent.createChooser(send, getString(R.string.share_design)))
        tell(R.string.share_copied, long = false)
    } catch (_: Throwable) {
        tell(R.string.share_copied, long = true)
    }
}

/** Vykresli nahled klavesnice s aktualnim vzhledem do PNG v cache a vrati jeho content:// adresu; null = nepovedlo se. */
internal fun AppearanceActivity.renderShareImage(): android.net.Uri? = try {
    val s = RustBridge.settings
    val theme = Theme.from(s)
    val kw = resources.displayMetrics.widthPixels
    val kh = keyboardKeysHeight(resources, s, dp(s.barHeightDp.toFloat()))
    val kv = KeyboardView(this)
    kv.preview = true
    kv.swipeAllowed = false
    kv.voiceAllowed = false
    kv.theme = theme
    kv.desiredHeight = kh
    kv.measure(View.MeasureSpec.makeMeasureSpec(kw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(kh, View.MeasureSpec.EXACTLY))
    kv.layout(0, 0, kw, kh)
    kv.reloadLayout()
    val margin = dp(16f)
    val captionH = dp(44f)
    val bmp = android.graphics.Bitmap.createBitmap(kw + 2 * margin, kh + 2 * margin + captionH, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(theme.background)
    canvas.save()
    canvas.translate(margin.toFloat(), margin.toFloat())
    kv.draw(canvas)
    canvas.restore()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = theme.text
    p.typeface = Typeface.DEFAULT_BOLD
    p.textSize = dp(18f).toFloat()
    p.textAlign = Paint.Align.CENTER
    canvas.drawText(getString(R.string.share_caption), bmp.width / 2f, (kh + 2 * margin + captionH * 0.62f), p)
    val f = java.io.File(ShareProvider.dir(this), "tomovnice-design.png")
    java.io.FileOutputStream(f).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
    ShareProvider.uriFor(f.name)
} catch (_: Throwable) {
    null
}
