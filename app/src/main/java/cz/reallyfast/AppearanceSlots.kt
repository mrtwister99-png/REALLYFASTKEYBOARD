package cz.reallyfast

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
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
    for (k in slot.keys()) if (!sameValue(cur.opt(k), slot.opt(k))) return false
    return true
}

/** Stejna hodnota nastaveni; cisla se smi lisit zaokrouhlenim (0.356 a 0.35600000619888306), jinak by se profil tvaril jako neulozeny. */
internal fun sameValue(a: Any?, b: Any?): Boolean = when {
    a is Number && b is Number -> kotlin.math.abs(a.toDouble() - b.toDouble()) < 1e-5
    a is org.json.JSONObject && b is org.json.JSONObject -> a.length() == b.length() && a.keys().asSequence().all { b.has(it) && sameValue(a.opt(it), b.opt(it)) }
    a is org.json.JSONArray && b is org.json.JSONArray -> a.length() == b.length() && (0 until a.length()).all { sameValue(a.opt(it), b.opt(it)) }
    else -> a?.toString() == b?.toString()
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

/** Po navratu na obrazovku: mezitim mohl byt vybran jiny profil, prevezme se (nic se do nej neuklada). */
internal fun AppearanceActivity.adoptChosenSlot() {
    val i = getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getInt(KEY_CHOSEN_SLOT, -1)
    if (i !in 0 until STYLE_SLOTS) return
    if (i == chosenSlot) {
        // Do stejneho profilu mohl mezitim zapsat uvod (nahodny styl, vlozeny kod).
        paintSlots()
        updateActions()
        return
    }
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

/** Klepnuti na slot: rovnou prepne a nacte styl (s neulozenymi zmenami se nejdriv zepta). */
internal fun AppearanceActivity.pickSlot(i: Int) {
    flushAutosave()
    askProfileSwitch(chosenSlot) {
        slotLight.go(i)
        swapBoard(i)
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
internal fun SettingsScreen.sendDesign(copyOnly: Boolean) {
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
internal fun SettingsScreen.renderShareImage(): android.net.Uri? = try {
    renderKeyboardBitmap(true)?.let { cacheImage(it, "tomovnice-design.png") }
} catch (_: Throwable) {
    null
}

/** Ulozi obrazek do cache pro sdileni, uvolni ho a vrati jeho content:// adresu. */
private fun SettingsScreen.cacheImage(bmp: Bitmap, name: String): android.net.Uri {
    val f = java.io.File(ShareProvider.dir(this), name)
    java.io.FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
    return ShareProvider.uriFor(f.name)
}

/** Nahled klavesnice s aktualnim vzhledem jako obrazek, s popiskem pod klavesnici nebo bez nej; null = nepovedlo se. */
internal fun SettingsScreen.renderKeyboardBitmap(caption: Boolean): Bitmap? = try {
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
    val captionH = if (caption) dp(44f) else 0
    val bmp = Bitmap.createBitmap(kw + 2 * margin, kh + 2 * margin + captionH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(theme.background)
    canvas.save()
    canvas.translate(margin.toFloat(), margin.toFloat())
    kv.draw(canvas)
    canvas.restore()
    if (caption) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = theme.text
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = dp(18f).toFloat()
        p.textAlign = Paint.Align.CENTER
        canvas.drawText(getString(R.string.share_caption), bmp.width / 2f, (kh + 2 * margin + captionH * 0.62f), p)
    }
    bmp
} catch (_: Throwable) {
    null
}

/** Limit obrazku v galerii vzhledu (2 MB). */
private const val SNAPSHOT_MAX_BYTES = 2_000_000
private const val SNAPSHOT_WIDTH = 1080

/** PNG pod limitem galerie: vyjde-li vetsi, zmensi se na sirku 1080 px (a kdyby ani to nestacilo, dal po petine). */
private fun snapshotPng(src: Bitmap): ByteArray {
    var bmp = src
    var width = SNAPSHOT_WIDTH
    while (true) {
        val out = java.io.ByteArrayOutputStream()
        check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
        if (bmp !== src) bmp.recycle()
        if (out.size() < SNAPSHOT_MAX_BYTES || width < 200) return out.toByteArray()
        if (width >= src.width) width = src.width * 4 / 5
        bmp = Bitmap.createScaledBitmap(src, width, maxOf(1, src.height * width / src.width), true)
        width = width * 4 / 5
    }
}

/** Snimek klavesnice bez popisku jako PNG pro galerii; vyjimka = nepovedlo se. */
private fun SettingsScreen.snapshotBytes(): ByteArray {
    val bmp = renderKeyboardBitmap(false) ?: throw IllegalStateException()
    val png = snapshotPng(bmp)
    bmp.recycle()
    return png
}

/** Zapise PNG do Pictures/Tomovnice pres MediaStore (bez opravneni, od API 29); vyjimka = nepovedlo se. */
private fun SettingsScreen.storeInPictures(png: ByteArray) {
    val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
    val name = "tomovnice-$stamp.png"
    val values = ContentValues()
    values.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
    values.put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
    values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Tomovnice")
    values.put(MediaStore.MediaColumns.IS_PENDING, 1)
    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException()
    try {
        (contentResolver.openOutputStream(uri) ?: throw IllegalStateException()).use { it.write(png) }
        val done = ContentValues()
        done.put(MediaStore.MediaColumns.IS_PENDING, 0)
        check(contentResolver.update(uri, done, null, null) > 0)
    } catch (e: Throwable) {
        contentResolver.delete(uri, null, null)
        throw e
    }
}

/**
 * Snimek klavesnice do obrazku v telefonu; na starsich nez API 29 se misto toho nabidne systemove sdileni
 * samotneho obrazku.
 */
internal fun SettingsScreen.saveSnapshot() {
    try {
        val png = snapshotBytes()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            shareSnapshot(png)
            return
        }
        storeInPictures(png)
        notice(R.string.share_snapshot_saved, long = true)
    } catch (_: Throwable) {
        notice(R.string.share_snapshot_failed, long = true)
    }
}

/**
 * Pridani do galerie: snimek do telefonu (jen od API 29) a v prohlizeci stranka pro pridani s kodem za #.
 * Nic se neodesila, formular vyplni a potvrdi clovek.
 */
internal fun SettingsScreen.addToGallery() {
    val font = RustBridge.settings.keyFont
    if (!KeyFonts.isUser(font)) return openGalleryForm()
    // Vlastni pismo: snimek ho verejne ukaze, licenci musi posoudit clovek.
    confirmDialog(getString(R.string.gallery_font_warning, KeyFonts.title(font)), getString(R.string.backup_continue), getString(R.string.cancel), false) { openGalleryForm() }
}

private fun SettingsScreen.openGalleryForm() {
    val code = ShareCode.encode(RustBridge.shareExport())
    if (code.isEmpty()) {
        notice(R.string.share_failed)
        return
    }
    val saved = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && try {
        storeInPictures(snapshotBytes())
        true
    } catch (_: Throwable) {
        false
    }
    try {
        openWebCard(ShareCode.addLink(code))
    } catch (_: Throwable) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.share_design), code))
        notice(getString(R.string.gallery_add_no_browser, ShareCode.GALLERY_URL), long = true)
        return
    }
    var message = getString(R.string.gallery_add_opened)
    if (saved) message += " " + getString(R.string.gallery_add_snapshot)
    if (KeyFonts.isUser(RustBridge.settings.keyFont)) message += " " + getString(R.string.gallery_add_own_font)
    notice(message, long = true)
}

/** Starsi Android (pod API 29): obrazek se jen nabidne k odeslani pres ShareProvider. */
private fun SettingsScreen.shareSnapshot(png: ByteArray) {
    val f = java.io.File(ShareProvider.dir(this), "tomovnice-snimek.png")
    f.writeBytes(png)
    val uri = ShareProvider.uriFor(f.name)
    val send = Intent(Intent.ACTION_SEND)
    send.type = "image/png"
    send.putExtra(Intent.EXTRA_STREAM, uri)
    send.clipData = android.content.ClipData.newRawUri("", uri)
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, getString(R.string.share_choice_save)))
}
