package cz.reallyfast

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Zaloha a obnoveni: export a import nastaveni klavesnice do souboru, ktery si uzivatel sam ulozi, kam chce. */
class BackupActivity : SubScreen() {
    private companion object {
        const val REQ_EXPORT = 10
        const val REQ_IMPORT = 11
        const val REQ_SWIPE_LOG = 12
        const val REQ_SWIPE_LOG_IMPORT = 13
        const val MAX_IMPORT_BYTES = 15 * 1024 * 1024
    }

    private var swipeLogButton: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.backup_open)
        val box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        buttonRow(box, getString(R.string.backup_export), accent) {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, getString(R.string.file_backup))
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_EXPORT)
        }
        buttonRow(box, getString(R.string.backup_import), accent) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_IMPORT)
        }

        // Zaznam tahu (ladeni): export a smazani; zapina se v Psani u swipe.
        val log = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        swipeLogButton = buttonRow(log, getString(R.string.swipe_log_export, RustBridge.swipeLogCount()), accent) {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, getString(R.string.file_swipe_log))
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_SWIPE_LOG)
        }
        buttonRow(log, getString(R.string.swipe_log_import), accent) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_SWIPE_LOG_IMPORT)
        }
        buttonRow(log, getString(R.string.swipe_log_clear), danger) {
            confirmDanger(getString(R.string.swipe_log_clear_confirm), getString(R.string.delete)) {
                RustBridge.clearSwipeLog()
                swipeLogButton?.text = getString(R.string.swipe_log_export, RustBridge.swipeLogCount())
                Toast.makeText(this, R.string.swipe_log_cleared, Toast.LENGTH_SHORT).show()
            }
        }

        // Zadat kod: vzhled od kamarada (barvy, tvary, animace, swipe, "Rychle"); makra, povely a slovnik se nemeni.
        val code = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        val codeTitle = label(getString(R.string.share_code_title), 16f)
        codeTitle.setPadding(0, dp(10f), 0, dp(4f))
        code.addView(codeTitle, rowParams())
        hintText(code, getString(R.string.share_code_info))
        val codeInput = input(getString(R.string.share_code_hint))
        val cip = rowParams()
        cip.topMargin = dp(8f)
        code.addView(codeInput, cip)
        buttonRow(code, getString(R.string.share_code_apply), accent) {
            val json = ShareCode.decode(codeInput.text.toString())
            if (json == null) {
                Toast.makeText(this, R.string.share_code_invalid, Toast.LENGTH_SHORT).show()
            } else {
                pickSlotForCode(json) { codeInput.setText("") }
            }
        }

        val info = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        for (id in intArrayOf(R.string.backup_how, R.string.backup_privacy)) {
            val p = label(getString(id), 14f)
            p.setLineSpacing(0f, 1.15f)
            p.setPadding(0, dp(10f), 0, dp(10f))
            info.addView(p, rowParams())
        }
    }

    private fun readLimitedJson(uri: android.net.Uri): String? {
        var result: String? = null
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                var exceeded = false
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_IMPORT_BYTES) { exceeded = true; break }
                    out.write(buf, 0, n)
                }
                if (!exceeded) result = String(out.toByteArray(), Charsets.UTF_8)
            }
        } catch (_: Throwable) {
            return null
        }
        return result
    }

    @Suppress("DEPRECATION") // bez AndroidX neni jina cesta k vysledku aktivity
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        try {
            when (requestCode) {
                REQ_EXPORT -> {
                    val plain = RustBridge.exportBackup()
                    if (SealedBackup.hasSealable(plain)) askSeal(uri, plain) else writeBackup(uri, plain)
                }
                REQ_SWIPE_LOG -> {
                    contentResolver.openOutputStream(uri, "wt")!!.use {
                        it.write(RustBridge.exportSwipeLog().toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(this, R.string.swipe_log_exported, Toast.LENGTH_SHORT).show()
                }
                REQ_SWIPE_LOG_IMPORT -> {
                    val json = readLimitedJson(uri)
                    if (json == null) {
                        Toast.makeText(this, R.string.swipe_log_import_failed, Toast.LENGTH_SHORT).show()
                    } else {
                        val n = RustBridge.importSwipeLog(json)
                        swipeLogButton?.text = getString(R.string.swipe_log_export, RustBridge.swipeLogCount())
                        if (n >= 0) Toast.makeText(this, getString(R.string.swipe_log_imported, n), Toast.LENGTH_SHORT).show()
                        else Toast.makeText(this, R.string.swipe_log_import_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                REQ_IMPORT -> {
                    val json = readLimitedJson(uri)
                    if (json == null) {
                        Toast.makeText(this, R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
                    } else if (SealedBackup.hasSealed(json)) {
                        askUnlock(json)
                    } else {
                        confirmRestore(json)
                    }
                }
            }
        } catch (_: Throwable) {
            val msg = if (requestCode == REQ_IMPORT) R.string.backup_restore_failed else R.string.backup_export_failed
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun writeBackup(uri: android.net.Uri, text: String) {
        try {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            Toast.makeText(this, R.string.backup_exported, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** Zruseny export: prazdny soubor, ktery uz vytvoril vyber ulozeni, se smaze. */
    private fun discardExportFile(uri: android.net.Uri) {
        try {
            android.provider.DocumentsContract.deleteDocument(contentResolver, uri)
        } catch (_: Throwable) {
            // soubor zustane prazdny; nevadi
        }
    }

    private fun passwordField(hint: String): android.widget.EditText = input(hint).apply {
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()
    }

    private fun dialogColumn(vararg views: android.view.View): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20f), dp(8f), dp(20f), 0)
        for (v in views) col.addView(v, rowParams().also { it.topMargin = dp(8f) })
        return col
    }

    /**
     * Citlive casti zalohy (viz SealedBackup): nabidne zasifrovani heslem (dvakrat, kvuli preklepu), nebo ulozeni bez sifrovani.
     * Zrusenim se nic neulozi.
     */
    private fun askSeal(uri: android.net.Uri, plain: String) {
        val p1 = passwordField(getString(R.string.backup_password))
        val p2 = passwordField(getString(R.string.backup_password2))
        val dlg = AlertDialog.Builder(this)
            .setTitle(R.string.backup_seal_title)
            .setMessage(R.string.backup_seal_info)
            .setView(dialogColumn(p1, p2))
            .setPositiveButton(R.string.backup_seal_yes, null)
            .setNegativeButton(R.string.backup_seal_no) { _, _ -> writeBackup(uri, plain) }
            .setNeutralButton(R.string.cancel) { _, _ -> discardExportFile(uri) }
            .setOnCancelListener { discardExportFile(uri) }
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val a = p1.text.toString().toCharArray()
                val b = p2.text.toString().toCharArray()
                when {
                    a.size < SealedBackup.MIN_PASSWORD ->
                        Toast.makeText(this, getString(R.string.backup_password_short, SealedBackup.MIN_PASSWORD), Toast.LENGTH_SHORT).show()
                    !a.contentEquals(b) -> Toast.makeText(this, R.string.backup_password_mismatch, Toast.LENGTH_SHORT).show()
                    else -> {
                        val sealed = try {
                            SealedBackup.seal(plain, a)
                        } catch (_: Throwable) {
                            null
                        }
                        a.fill(' ')
                        b.fill(' ')
                        dlg.dismiss()
                        if (sealed == null) Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_SHORT).show()
                        else writeBackup(uri, sealed)
                    }
                }
            }
        }
        dlg.show()
    }

    /** Zaloha ma sifrovanou cast: zadat heslo, nebo obnovit bez nich. */
    private fun askUnlock(json: String) {
        val pw = passwordField(getString(R.string.backup_password))
        val dlg = AlertDialog.Builder(this)
            .setTitle(R.string.backup_unlock_title)
            .setMessage(R.string.backup_unlock_info)
            .setView(dialogColumn(pw))
            .setPositiveButton(R.string.backup_unlock, null)
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.backup_unlock_skip) { _, _ ->
                val rest = SealedBackup.strip(json)
                if (rest == null) Toast.makeText(this, R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
                else confirmRestore(rest)
            }
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val a = pw.text.toString().toCharArray()
                val opened = SealedBackup.open(json, a)
                a.fill(' ')
                if (opened == null) {
                    Toast.makeText(this, R.string.backup_wrong_password, Toast.LENGTH_SHORT).show()
                } else {
                    dlg.dismiss()
                    confirmRestore(opened)
                }
            }
        }
        dlg.show()
    }

    /**
     * Zadany kod: nabidne 5 ctvercu (profilu 1-5), kam se design ulozi. Je-li profil uz zabrany vlastnim stylem, zepta se
     * "Opravdu prepsat?" (Ano / Ne); vybrany profil se hned pouzije.
     */
    private fun pickSlotForCode(json: String, done: () -> Unit) {
        val used = RustBridge.slotsUsed()
        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20f), dp(20f), dp(20f), dp(16f))
        root.background = rounded(card, dp(16f).toFloat())
        root.addView(label(getString(R.string.share_code_pick), 16f), rowParams())
        val row = LinearLayout(this)
        row.gravity = android.view.Gravity.CENTER
        row.setPadding(0, dp(16f), 0, dp(6f))
        for (i in 0 until 5) {
            val taken = used.getOrNull(i) == '1'
            val sq = label((i + 1).toString(), 18f, if (taken) accent else text)
            sq.gravity = android.view.Gravity.CENTER
            sq.typeface = android.graphics.Typeface.DEFAULT_BOLD
            sq.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(field)
                cornerRadius = dp(10f).toFloat()
                setStroke(dp(if (taken) 2f else 1f), if (taken) accent else dim)
            }
            sq.setOnClickListener {
                dialog.dismiss()
                if (taken) {
                    confirmDialog(getString(R.string.share_code_overwrite, i + 1), getString(R.string.yes), getString(R.string.no), true) {
                        applyCode(json, i, done)
                    }
                } else {
                    applyCode(json, i, done)
                }
            }
            val lp = LinearLayout.LayoutParams(dp(48f), dp(48f))
            if (i > 0) lp.leftMargin = dp(10f)
            row.addView(sq, lp)
        }
        root.addView(row, rowParams())
        val cancel = label(getString(R.string.cancel), 15f, accent)
        cancel.gravity = android.view.Gravity.CENTER
        cancel.setPadding(dp(16f), dp(12f), dp(16f), dp(6f))
        cancel.setOnClickListener { dialog.dismiss() }
        root.addView(cancel, rowParams())
        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
        dialog.show()
    }

    private fun applyCode(json: String, slot: Int, done: () -> Unit) {
        if (RustBridge.shareImport(json, slot)) {
            SaveSound.play(this)
            done()
            Toast.makeText(this, getString(R.string.share_code_applied_slot, slot + 1), Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, R.string.share_code_invalid, Toast.LENGTH_SHORT).show()
        }
    }

    /** Obnova prepise nastaveni, proto se pred ni zeptame. */
    private fun confirmRestore(json: String) {
        AlertDialog.Builder(this)
            .setMessage(R.string.backup_restore_confirm)
            .setPositiveButton(R.string.backup_restore) { _, _ ->
                val n = RustBridge.importBackup(json)
                if (n >= 0) {
                    Toast.makeText(this, getString(R.string.backup_restored, n), Toast.LENGTH_SHORT).show()
                    askPendingStyles()
                } else {
                    Toast.makeText(this, R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Po obnove se vrati uvodni obrazovka postavena znovu (aby ukazovala obnovene nastaveni). */
    private fun finishRestore() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    /**
     * Styly ze zalohy, pro ktere nezbylo misto (vsech 5 slotu je obsazeno): zepta se, ktery slot smazat a nahradit.
     * Kazdy cekajici styl se vyridi zvlast.
     */
    private fun askPendingStyles() {
        if (RustBridge.pendingStyleCount() == 0) {
            finishRestore()
            return
        }
        var picked = 0
        val names = Array(5) { getString(R.string.style_slot_n, it + 1) }
        AlertDialog.Builder(this)
            // Dotaz je v nadpisu: zprava (setMessage) by seznam slotu schovala.
            .setCustomTitle(TextView(this).apply {
                setText(R.string.style_import_full)
                setTextColor(this@BackupActivity.text)
                textSize = 15f
                setPadding(dp(24f), dp(20f), dp(24f), dp(8f))
            })
            .setSingleChoiceItems(names, 0) { _, which -> picked = which }
            .setPositiveButton(R.string.style_import_replace) { _, _ ->
                RustBridge.placePendingStyle(picked)
                askPendingStyles()
            }
            .setNegativeButton(R.string.style_import_skip) { _, _ ->
                RustBridge.discardPendingStyles()
                finishRestore()
            }
            .setOnCancelListener {
                RustBridge.discardPendingStyles()
                finishRestore()
            }
            .show()
    }
}
