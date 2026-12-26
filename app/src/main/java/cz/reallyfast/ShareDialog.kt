package cz.reallyfast

import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import cz.reallyfast.AppearanceActivity.Companion.STYLE_SLOTS

// Okno sdileni (Vzhled a rozlozeni, uvod, Zaloha): Vlozit klavesnici (import kodu) a Sdilet klavesnici (odeslat / jen kod).

/** Prazdne okno v barvach aplikace: nadpis a zaoblena karta; tlacitka se pridavaji do vraceneho sloupce. */
private fun SettingsScreen.shareDialogShell(title: CharSequence): Pair<Dialog, LinearLayout> {
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val root = LinearLayout(this)
    root.orientation = LinearLayout.VERTICAL
    root.setPadding(dp(20f), dp(20f), dp(20f), dp(14f))
    root.background = rounded(card, dp(16f).toFloat())
    val head = label(title, 18f)
    head.typeface = Typeface.DEFAULT_BOLD
    head.setPadding(0, 0, 0, dp(10f))
    root.addView(head, rowParams())
    dialog.setContentView(root)
    dialog.window?.let { w ->
        w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
        w.setLayout(minOf(resources.displayMetrics.widthPixels - dp(48f), dp(420f)), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    return dialog to root
}

private fun SettingsScreen.dialogCancel(dialog: Dialog, root: LinearLayout) {
    val cancel = label(getString(R.string.cancel), 15f, dim)
    cancel.gravity = Gravity.CENTER
    cancel.setPadding(dp(16f), dp(12f), dp(16f), dp(6f))
    cancel.setOnClickListener { dialog.dismiss() }
    root.addView(cancel, rowParams())
}

/** Hlavni okno sdileni: Vlozit klavesnici, Sdilet klavesnici. */
internal fun SettingsScreen.shareDesign() {
    val (dialog, root) = shareDialogShell(getString(R.string.share_menu_title))
    val lp = { rowParams().also { it.topMargin = dp(5f); it.bottomMargin = dp(5f) } }
    root.addView(buttonView(getString(R.string.share_menu_import), accent) {
        dialog.dismiss()
        importDesignDialog()
    }, lp())
    root.addView(buttonView(getString(R.string.share_menu_share), accent) {
        dialog.dismiss()
        shareChoiceDialog()
    }, lp())
    dialogCancel(dialog, root)
    dialog.show()
}

/** Volba, jak klavesnici sdilet: odeslat kamaradovi (zprava s obrazkem), jen zkopirovat kod, ulozit snimek, nebo QR. */
private fun SettingsScreen.shareChoiceDialog() {
    val (dialog, root) = shareDialogShell(getString(R.string.share_menu_share))
    val hint = label(getString(R.string.share_choice_info), 14f, dim)
    hint.setLineSpacing(0f, 1.15f)
    root.addView(hint, rowParams())
    val lp = { rowParams().also { it.topMargin = dp(5f); it.bottomMargin = dp(5f) } }
    root.addView(buttonView(getString(R.string.share_choice_gallery), accent) {
        dialog.dismiss()
        addToGallery()
    }, lp().also { it.topMargin = dp(12f) })
    root.addView(buttonView(getString(R.string.share_choice_send), accent) {
        dialog.dismiss()
        sendDesign(false)
    }, lp())
    root.addView(buttonView(getString(R.string.share_choice_copy), accent) {
        dialog.dismiss()
        sendDesign(true)
    }, lp())
    root.addView(buttonView(getString(R.string.share_choice_save), accent) {
        dialog.dismiss()
        saveSnapshot()
    }, lp())
    root.addView(buttonView(getString(R.string.share_choice_qr), accent) {
        dialog.dismiss()
        qrDialog()
    }, lp())
    dialogCancel(dialog, root)
    dialog.show()
}

/** Okno pro vlozeni kodu: pole je predvyplnene kodem ze schranky, je-li tam platny. */
internal fun SettingsScreen.importDesignDialog() {
    val (dialog, root) = shareDialogShell(getString(R.string.share_menu_import))
    val hint = label(getString(R.string.share_import_info), 14f, dim)
    hint.setLineSpacing(0f, 1.15f)
    root.addView(hint, rowParams())
    val box = EditText(this)
    box.hint = getString(R.string.share_code_hint)
    box.setHintTextColor(dim)
    box.setTextColor(text)
    box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    box.background = rounded(field, dp(12f).toFloat())
    box.setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
    box.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    box.minLines = 2
    box.maxLines = 4
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = try {
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
    } catch (_: Throwable) {
        ""
    }
    if (ShareCode.decode(clip) != null) box.setText(clip)
    root.addView(box, rowParams().also { it.topMargin = dp(12f) })
    root.addView(buttonView(getString(R.string.share_code_apply), accent) {
        val json = ShareCode.decode(box.text.toString())
        if (json == null) {
            notice(R.string.share_code_invalid)
        } else {
            dialog.dismiss()
            applyDesignCode(json)
        }
    }, rowParams().also { it.topMargin = dp(12f); it.bottomMargin = dp(5f) })
    dialogCancel(dialog, root)
    dialog.show()
}

/**
 * Kod se ulozi do profilu, ktery uzivatel vybere (5 ctvercu; obsazeny profil se pred prepsanim potvrdi).
 * Vybrany profil se hned pouzije a obrazovka si obnovi, co ukazuje.
 */
private fun SettingsScreen.applyDesignCode(json: String) {
    val used = RustBridge.slotsUsed()
    val (dialog, root) = shareDialogShell(getString(R.string.share_code_pick))
    val row = LinearLayout(this)
    row.gravity = Gravity.CENTER
    row.setPadding(0, dp(8f), 0, dp(6f))
    for (i in 0 until STYLE_SLOTS) {
        val taken = used.getOrNull(i) == '1'
        val sq = StyleSlotView(this, (i + 1).toString())
        sq.look = slotJson(i)?.let { Settings(it) }
        sq.ring = accent
        sq.faint = dim
        // Obsazeny profil (pred prepsanim se ptame) ma cislo v barve akcentu.
        if (taken) sq.faint = accent
        sq.contentDescription = getString(R.string.style_slot_n, i + 1)
        sq.setOnClickListener {
            dialog.dismiss()
            if (taken) {
                confirmDialog(getString(R.string.share_code_overwrite, i + 1), getString(R.string.yes), getString(R.string.no), true) { storeDesign(json, i) }
            } else {
                storeDesign(json, i)
            }
        }
        val lp = LinearLayout.LayoutParams(0, dp(62f), 1f)
        if (i > 0) lp.leftMargin = dp(6f)
        row.addView(sq, lp)
    }
    root.addView(row, rowParams())
    dialogCancel(dialog, root)
    dialog.show()
}

private fun SettingsScreen.storeDesign(json: String, slot: Int) {
    beforeDesignStore()
    if (RustBridge.shareImport(json, slot)) {
        SaveSound.play(this)
        rememberSlot(slot)
        notice(getString(R.string.share_code_applied_slot, slot + 1), long = true)
        afterDesignStore()
    } else {
        notice(R.string.share_code_invalid)
    }
}

/** Design z odkazu nebo QR: nabidne vyber profilu, kam se ulozi (zavreni okna = nic se nezmeni). */
internal fun AppearanceActivity.askIncomingDesign(code: String) {
    intent?.removeExtra(AppearanceActivity.EXTRA_SHARE_CODE)
    val json = ShareCode.decode(code)
    if (json == null) {
        notice(R.string.share_incoming_bad)
        return
    }
    // Vyber profilu je zaroven potvrzeni: kdo zavre okno, nic se nezmeni.
    applyDesignCode(json)
}

/** QR kod s odkazem na design (kamarad ho nacte fotoaparatem); obrazek jde i odeslat dal. */
private fun SettingsScreen.qrDialog() {
    val code = ShareCode.encode(RustBridge.shareExport())
    if (code.isEmpty()) {
        notice(R.string.share_failed)
        return
    }
    val link = ShareCode.link(code)
    val qr = QrCode.encode(link.toByteArray(Charsets.US_ASCII))
    if (qr == null) {
        notice(R.string.share_qr_too_long, long = true)
        return
    }
    val (dialog, root) = shareDialogShell(getString(R.string.share_choice_qr))
    // Odesilateli staci odkaz, ktery preposle; QR je jen malinka ukazka (kamarad ho muze nacist fotoaparatem).
    val bmp = qrBitmap(qr, dp(150f))
    val img = android.widget.ImageView(this)
    img.setImageBitmap(bmp)
    img.setPadding(0, dp(4f), 0, dp(8f))
    val ilp = LinearLayout.LayoutParams(bmp.width, bmp.height + dp(12f))
    ilp.gravity = Gravity.CENTER_HORIZONTAL
    root.addView(img, ilp)
    val hint = label(getString(R.string.share_qr_info), 14f, dim)
    hint.setLineSpacing(0f, 1.15f)
    root.addView(hint, rowParams())
    root.addView(buttonView(getString(R.string.share_qr_link), accent) {
        dialog.dismiss()
        sendLink(link)
    }, rowParams().also { it.topMargin = dp(10f); it.bottomMargin = dp(5f) })
    root.addView(buttonView(getString(R.string.share_qr_send), accent) {
        val uri = saveQrImage(bmp)
        if (uri == null) {
            notice(R.string.share_failed)
        } else {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            send.type = "image/png"
            send.putExtra(android.content.Intent.EXTRA_STREAM, uri)
            send.putExtra(android.content.Intent.EXTRA_TEXT, link)
            send.clipData = android.content.ClipData.newRawUri("", uri)
            send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                startActivity(android.content.Intent.createChooser(send, getString(R.string.share_choice_qr)))
            } catch (_: Throwable) {
                notice(R.string.share_failed)
            }
        }
    }, rowParams().also { it.topMargin = dp(5f); it.bottomMargin = dp(5f) })
    dialogCancel(dialog, root)
    dialog.show()
}

/** Posle jen odkaz (otevre aplikaci, nebo ukaze web s odkazem do obchodu). */
private fun SettingsScreen.sendLink(link: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
    send.type = "text/plain"
    send.putExtra(android.content.Intent.EXTRA_TEXT, getString(R.string.share_link_message, link, ShareCode.STORE_URL))
    try {
        startActivity(android.content.Intent.createChooser(send, getString(R.string.share_choice_qr)))
    } catch (_: Throwable) {
        notice(R.string.share_failed)
    }
}

/** Cernobile QR s tichou zonou, cele nasobky modulu (ostre hrany); `target` je pozadovana strana v px. */
private fun qrBitmap(qr: QrMatrix, target: Int): android.graphics.Bitmap {
    val quiet = 4
    val n = qr.size + 2 * quiet
    val scale = maxOf(1, target / n)
    val side = n * scale
    val px = IntArray(side * side) { -1 }
    for (y in 0 until qr.size) for (x in 0 until qr.size) {
        if (!qr.get(x, y)) continue
        for (dy in 0 until scale) {
            val row = ((y + quiet) * scale + dy) * side + (x + quiet) * scale
            for (dx in 0 until scale) px[row + dx] = 0xFF000000.toInt()
        }
    }
    return android.graphics.Bitmap.createBitmap(px, side, side, android.graphics.Bitmap.Config.ARGB_8888)
}

private fun SettingsScreen.saveQrImage(bmp: android.graphics.Bitmap): android.net.Uri? = try {
    val f = java.io.File(ShareProvider.dir(this), "tomovnice-qr.png")
    java.io.FileOutputStream(f).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    ShareProvider.uriFor(f.name)
} catch (_: Throwable) {
    null
}
