package cz.reallyfast

import android.app.Activity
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
    }

    /** Pripraveny obsah zalohy, ktery ceka na vybrani souboru. */
    private var pendingOutput: String? = null
    private var pendingSealed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.backup_open)
        val box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        buttonRow(box, getString(R.string.backup_export), accent) { askProtection() }.leadingIcon(R.drawable.ic_ulozit_export)
        val load = buttonRow(box, getString(R.string.backup_import), accent) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_IMPORT)
        }
        load.leadingIcon(R.drawable.ic_obnovit_import)
        container.setPadding(dp(16f), dp(20f), dp(16f), dp(90f))
        // Snimek z minuleho nahrani uz neni k cemu pouzit (vraceni se nabizi jen hned po nahrani).
        if (savedInstanceState == null) snapshotFile().delete()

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
        buttonRow(code, getString(R.string.gallery_open)) { openGallery() }

        val info = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        for (id in intArrayOf(R.string.backup_how, R.string.backup_privacy)) {
            val p = label(getString(id), 14f)
            p.setLineSpacing(0f, 1.15f)
            p.setPadding(0, dp(10f), 0, dp(10f))
            info.addView(p, rowParams())
        }
        addHelpButton(getString(R.string.backup_help)) { showBackupHelp() }
    }

    /** Webova galerie vzhledu v prohlizeci; bez prohlizece aspon ukaze adresu. */
    private fun openGallery() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ShareCode.GALLERY_URL)))
        } catch (_: Throwable) {
            Toast.makeText(this, ShareCode.GALLERY_URL, Toast.LENGTH_LONG).show()
        }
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
                    val output = pendingOutput
                    pendingOutput = null
                    if (output == null) {
                        discardExportFile(uri)
                        Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_SHORT).show()
                    } else {
                        writeBackup(uri, output)
                    }
                }
                REQ_IMPORT -> {
                    val json = readLimitedJson(uri)
                    if (json == null) {
                        Toast.makeText(this, R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
                    } else if (SealedBackup.hasSealed(json)) {
                        askUnlock(json, false)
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

    /** Ikona na levem kraji tlacitka v barve jeho textu. */
    private fun TextView.leadingIcon(res: Int) {
        val picture = getDrawable(res)!!.mutate()
        picture.setTint(accent)
        picture.setBounds(0, 0, dp(32f), dp(32f))
        setCompoundDrawablesRelative(picture, null, null, null)
    }

    private fun writeBackup(uri: android.net.Uri, text: String) {
        try {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            AlertDialog.Builder(this)
                .setTitle(R.string.backup_exported)
                .setMessage(if (pendingSealed) R.string.backup_done_sealed else R.string.backup_done_plain)
                .setPositiveButton(R.string.notice_ok, null)
                .show()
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

    /** Pole s heslem a vpravo oko: heslo je citelne jen po dobu, kdy ho prst drzi. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun withEye(field: android.widget.EditText): LinearLayout {
        val row = LinearLayout(this)
        row.gravity = android.view.Gravity.CENTER_VERTICAL
        row.addView(field, LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val eye = label("\uD83D\uDC41", 20f)
        eye.gravity = android.view.Gravity.CENTER
        eye.contentDescription = getString(R.string.pw_show)
        eye.setOnTouchListener { v, e ->
            val shown = when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> true
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> false
                else -> return@setOnTouchListener true
            }
            field.transformationMethod = if (shown) null else android.text.method.PasswordTransformationMethod.getInstance()
            field.setSelection(field.text.length)
            v.alpha = if (shown) 0.5f else 1f
            true
        }
        row.addView(eye, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        return row
    }

    private fun dialogColumn(vararg views: android.view.View): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20f), dp(8f), dp(20f), 0)
        for (v in views) col.addView(v, rowParams().also { it.topMargin = dp(8f) })
        return col
    }

    /** Pole, do ktereho se klavesnice nic neuci a nenabizi navrhy. */
    private fun quietField(hint: String): android.widget.EditText = input(hint, multiLine = true).apply {
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }

    /** Dlouha prace (odvozeni klice) mimo UI vlakno; mezitim okno "pracuji". */
    private fun <T> inBackground(work: () -> T?, done: (T?) -> Unit) {
        val wait = AlertDialog.Builder(this).setMessage(R.string.backup_working).setCancelable(false).show()
        Thread {
            val result = try {
                work()
            } catch (_: Throwable) {
                null
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                wait.dismiss()
                done(result)
            }
        }.start()
    }

    // ------------------------------------------------------------------ export

    /** Zaloha z jadra doplnena o to, co drzi jen Kotlin: jazyk aplikace. */
    private fun fullBackup(): String {
        val json = RustBridge.exportBackup()
        return try {
            org.json.JSONObject(json).put("ui_language", UiLang.get(this)).put("lantern", Lantern.lit(this)).toString()
        } catch (_: Throwable) {
            json
        }
    }

    /** Stav ze zalohy; null, kdyz ho soubor nenese (starsi zaloha). */
    private fun lanternIn(json: String): Boolean? = try {
        val o = org.json.JSONObject(json)
        if (o.has("lantern")) o.getBoolean("lantern") else null
    } catch (_: Throwable) {
        null
    }

    /** Jazyk aplikace ze zalohy; kdyz ho soubor nema (starsi zaloha), zustane soucasny. */
    private fun applyUiLang(json: String) {
        val lang = try {
            org.json.JSONObject(json).optString("ui_language")
        } catch (_: Throwable) {
            ""
        }
        if (lang == UiLang.CS || lang == UiLang.EN) UiLang.set(this, lang)
    }

    /** Postup: bez hesla / s heslem, vse / jednotlive, pak (s heslem: heslo, 12 slov, kontrola) a vyber mista. */
    private fun askProtection() {
        AlertDialog.Builder(this)
            .setTitle(R.string.backup_protection)
            .setPositiveButton(R.string.backup_with_password) { _, _ -> askScope(protect = true) }
            .setNegativeButton(R.string.backup_without_password) { _, _ -> askScope(protect = false) }
            .setNeutralButton(R.string.cancel, null)
            .show()
    }

    private fun askScope(protect: Boolean) {
        AlertDialog.Builder(this)
            .setTitle(R.string.backup_choose)
            .setPositiveButton(R.string.backup_scope_all) { _, _ -> prepareExport(SealedBackup.PARTS.keys, protect) }
            .setNegativeButton(R.string.backup_scope_some) { _, _ -> chooseParts(protect) }
            .setNeutralButton(R.string.cancel, null)
            .show()
    }

    private fun chooseParts(protect: Boolean) {
        val parts = SealedBackup.PARTS.keys.toList()
        val names = intArrayOf(
            R.string.part_settings, R.string.part_dictionary, R.string.part_swipes, R.string.part_clips, R.string.part_voice, R.string.part_macros,
        ).map { getString(it) as CharSequence }.toTypedArray()
        val checked = BooleanArray(parts.size)
        AlertDialog.Builder(this)
            .setTitle(R.string.backup_choose)
            .setMultiChoiceItems(names, checked) { _, which, on -> checked[which] = on }
            .setPositiveButton(R.string.backup_continue) { _, _ -> prepareExport(parts.filterIndexed { i, _ -> checked[i] }.toSet(), protect) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun prepareExport(parts: Set<String>, protect: Boolean) {
        if (parts.isEmpty()) {
            Toast.makeText(this, R.string.backup_nothing, Toast.LENGTH_SHORT).show()
            return
        }
        val selected = SealedBackup.select(fullBackup(), parts)
        val sensitive = SealedBackup.hasSealable(selected)
        when {
            protect && sensitive -> sealAndSave(selected)
            // Neni co sifrovat (nastaveni se nesifruje).
            protect -> {
                Toast.makeText(this, R.string.backup_nothing_to_protect, Toast.LENGTH_LONG).show()
                saveTo(selected, sealed = false)
            }
            sensitive -> confirmDanger(getString(R.string.backup_plain_warning), getString(R.string.backup_plain_go)) { saveTo(selected, sealed = false) }
            else -> saveTo(selected, sealed = false)
        }
    }

    private fun sealAndSave(selected: String) {
        askPassword { password ->
            val stored = WordsVault.load(this)
            showWords(stored ?: newEntropy(), known = stored != null) { words ->
                inBackground({
                    try {
                        SealedBackup.seal(selected, password, words, RustBridge::backupKey)
                    } finally {
                        password.fill(' ')
                    }
                }) { sealed ->
                    if (sealed == null) Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_SHORT).show()
                    else saveTo(sealed, sealed = true)
                }
            }
        }
    }

    private fun saveTo(output: String, sealed: Boolean) {
        pendingOutput = output
        pendingSealed = sealed
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/json"
        i.putExtra(Intent.EXTRA_TITLE, getString(R.string.file_backup))
        @Suppress("DEPRECATION") startActivityForResult(i, REQ_EXPORT)
    }

    /** Heslo dvakrat, s ukazatelem sily; slabe se neprijme. */
    private fun askPassword(done: (CharArray) -> Unit) {
        val p1 = passwordField(getString(R.string.backup_password))
        val p2 = passwordField(getString(R.string.backup_password2))
        val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 4
        val verdict = label(getString(R.string.pw_short, PasswordStrength.MIN_LENGTH), 12f, dim)
        p1.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val level = PasswordStrength.rate(s ?: "")
                val (steps, color, res) = when (level) {
                    PasswordStrength.Level.SHORT -> Triple(0, dim, R.string.pw_short)
                    PasswordStrength.Level.COMMON -> Triple(1, danger, R.string.pw_common)
                    PasswordStrength.Level.WEAK -> Triple(2, 0xFFFF9F1C.toInt(), R.string.pw_weak)
                    PasswordStrength.Level.OK -> Triple(3, 0xFFFFD60A.toInt(), R.string.pw_ok)
                    PasswordStrength.Level.STRONG -> Triple(4, 0xFF22C55E.toInt(), R.string.pw_strong)
                }
                bar.progress = steps
                bar.progressTintList = android.content.res.ColorStateList.valueOf(color)
                verdict.text = getString(res, PasswordStrength.MIN_LENGTH)
                verdict.setTextColor(color)
            }
        })
        AlertDialog.Builder(this)
            .setTitle(R.string.backup_seal_title)
            .setMessage(R.string.backup_seal_info)
            .setView(dialogColumn(withEye(p1), bar, verdict, withEye(p2)))
            .setPositiveButton(R.string.backup_seal_yes, null)
            .setNegativeButton(R.string.cancel, null)
            .showChecked(secure = true) { dlg ->
                val a = p1.text.toString().toCharArray()
                val b = p2.text.toString().toCharArray()
                when {
                    !PasswordStrength.accepted(PasswordStrength.rate(String(a))) -> Toast.makeText(this, R.string.pw_refused, Toast.LENGTH_SHORT).show()
                    !a.contentEquals(b) -> Toast.makeText(this, R.string.backup_password_mismatch, Toast.LENGTH_SHORT).show()
                    else -> {
                        b.fill(' ')
                        dlg.dismiss()
                        done(a)
                    }
                }
            }
    }

    // ------------------------------------------------------------------ 12 slov

    private fun newEntropy(): ByteArray = ByteArray(RecoveryWords.ENTROPY_BYTES).also { java.security.SecureRandom().nextBytes(it) }

    private fun numbered(words: List<String>): TextView {
        val view = label(words.mapIndexed { i, w -> "${i + 1}.  $w" }.joinToString("\n"), 17f)
        view.typeface = android.graphics.Typeface.MONOSPACE
        view.setTextIsSelectable(false)
        return view
    }

    private fun scrollOf(view: android.view.View): android.widget.ScrollView = android.widget.ScrollView(this).apply { addView(view) }

    /** Ukaze 12 slov (`known` = telefon uz je ma, pri minulych zalohach stejna) a pak si je overi. */
    private fun showWords(entropy: ByteArray, known: Boolean, next: (ByteArray) -> Unit) {
        val words = RecoveryWords.encode(entropy, RecoveryWords.load(this))
        val info = label(getString(if (known) R.string.words_info_again else R.string.words_info), 14f, dim)
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.words_title)
            .setView(scrollOf(dialogColumn(info, numbered(words))))
            .setPositiveButton(R.string.words_written) { _, _ -> checkWords(entropy, words, known, next) }
            .setNegativeButton(R.string.cancel, null)
            .setCancelable(false)
        if (known) {
            builder.setNeutralButton(R.string.words_new) { _, _ ->
                confirmDanger(getString(R.string.words_new_confirm), getString(R.string.words_new)) { showWords(newEntropy(), known = false, next = next) }
            }
        }
        builder.showSecure()
    }

    /** Overeni, ze jsou slova opravdu opsana: tri nahodne vybrana. */
    private fun checkWords(entropy: ByteArray, words: List<String>, known: Boolean, next: (ByteArray) -> Unit) {
        val asked = words.indices.shuffled(java.security.SecureRandom()).take(3).sorted()
        val fields = asked.map { quietField(getString(R.string.words_number, it + 1)) }
        AlertDialog.Builder(this)
            .setTitle(R.string.words_check)
            .setView(dialogColumn(*fields.toTypedArray()))
            .setPositiveButton(R.string.backup_continue, null)
            .setNeutralButton(R.string.words_back) { _, _ -> showWords(entropy, known, next) }
            .setNegativeButton(R.string.cancel, null)
            .setCancelable(false)
            .showChecked(secure = true) { dlg ->
                val right = asked.indices.all { RecoveryWords.split(fields[it].text.toString()) == listOf(words[asked[it]]) }
                if (!right) {
                    Toast.makeText(this, R.string.words_wrong, Toast.LENGTH_SHORT).show()
                } else if (!WordsVault.save(this, entropy)) {
                    Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_SHORT).show()
                } else {
                    dlg.dismiss()
                    next(entropy)
                }
            }
    }

    // ------------------------------------------------------------------ obnova

    /** Zaloha ma sifrovanou cast: heslo, 12 slov, nebo jen ctiva cast. */
    private fun askUnlock(json: String, byWords: Boolean) {
        val entry = if (byWords) quietField(getString(R.string.words_enter)) else passwordField(getString(R.string.backup_password))
        val canUseWords = SealedBackup.version(json) >= SealedBackup.VERSION
        val column = dialogColumn(if (byWords) entry else withEye(entry))
        val dlg = AlertDialog.Builder(this)
            .setTitle(R.string.backup_unlock_title)
            .setMessage(R.string.backup_unlock_info)
            .setView(column)
            .setPositiveButton(R.string.backup_unlock, null)
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.backup_unlock_skip) { _, _ ->
                val rest = SealedBackup.strip(json)
                if (rest == null) Toast.makeText(this, R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
                else confirmRestore(rest)
            }
            .showChecked(secure = true) { dlg ->
                if (byWords) {
                    val entropy = RecoveryWords.decode(RecoveryWords.split(entry.text.toString()), RecoveryWords.load(this))
                    if (entropy == null) {
                        Toast.makeText(this, R.string.words_invalid, Toast.LENGTH_LONG).show()
                    } else {
                        opened(dlg, SealedBackup.openWithWords(json, entropy), entropy)
                    }
                } else {
                    val password = entry.text.toString().toCharArray()
                    inBackground({
                        try {
                            SealedBackup.openWithPassword(json, password, RustBridge::backupKey)
                        } finally {
                            password.fill(' ')
                        }
                    }) { opened(dlg, it ?: SealedBackup.Opened.Damaged, null) }
                }
            }
        if (canUseWords) {
            val other = label(getString(if (byWords) R.string.unlock_by_password else R.string.unlock_by_words), 14f, accent)
            other.setPadding(0, dp(10f), 0, dp(6f))
            other.setOnClickListener {
                dlg.dismiss()
                askUnlock(json, !byWords)
            }
            column.addView(other, rowParams())
        }
    }

    private fun opened(dlg: AlertDialog, result: SealedBackup.Opened, entropy: ByteArray?) {
        when (result) {
            is SealedBackup.Opened.Ok -> {
                dlg.dismiss()
                // Na novem telefonu zustane v platnosti stejny papirek.
                if (entropy != null && !WordsVault.has(this) && WordsVault.save(this, entropy)) {
                    Toast.makeText(this, R.string.words_kept, Toast.LENGTH_LONG).show()
                }
                confirmRestore(result.json)
            }
            SealedBackup.Opened.WrongKey -> Toast.makeText(this, R.string.backup_wrong_password, Toast.LENGTH_SHORT).show()
            SealedBackup.Opened.Damaged -> Toast.makeText(this, R.string.backup_damaged, Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------------ vraceni importu

    private fun snapshotFile() = java.io.File(filesDir, "before-import.json")

    /** Hned po nahrani: potvrzeni a moznost vratit stav pred nim. */
    private fun imported() {
        AlertDialog.Builder(this)
            .setTitle(R.string.backup_loaded)
            .setPositiveButton(R.string.notice_ok) { _, _ ->
                snapshotFile().delete()
                finishRestore()
            }
            .setNegativeButton(R.string.backup_undo) { _, _ -> undoImport() }
            .setCancelable(false)
            .show()
    }

    private fun undoImport() {
        val json = try {
            snapshotFile().readText()
        } catch (_: Throwable) {
            ""
        }
        val undone = RustBridge.replaceBackup(json) >= 0
        if (undone) {
            applyUiLang(json)
            lanternIn(json)?.let { Lantern.set(this, it) }
        }
        snapshotFile().delete()
        Toast.makeText(this, if (undone) R.string.backup_undone else R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
        finishRestore()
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

    /** Pred obnovou se ukaze, co soubor prinese; soucasny stav se ulozi, aby sel import vratit. */
    private fun confirmRestore(json: String) = chooseProfiles(json, ::showRestore)

    private fun showRestore(json: String, kept: Set<Int>?) {
        val preview = importPreview(this, json)
        if (preview == null) {
            Toast.makeText(this, R.string.backup_restore_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val view = label(preview, 13f)
        view.setPadding(dp(22f), dp(6f), dp(22f), dp(6f))
        AlertDialog.Builder(this)
            .setTitle(R.string.preview_title)
            .setView(scrollOf(view))
            .setPositiveButton(R.string.backup_restore) { _, _ ->
                val saved = try {
                    snapshotFile().writeText(fullBackup())
                    true
                } catch (_: Throwable) {
                    false
                }
                // Bez snimku by import nesel vratit.
                val n = if (saved) RustBridge.importBackup(json) else -1
                if (n >= 0) {
                    applyUiLang(json)
                    // Zaloha jen pridava: co uz tu sviti, nezhasne.
                    if (lanternIn(json) == true) Lantern.set(this, true)
                    Toast.makeText(this, getString(R.string.backup_restored, n), Toast.LENGTH_SHORT).show()
                    if (kept != null) settleProfile(kept)
                    imported()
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
}

private const val MAX_IMPORT_BYTES = 15 * 1024 * 1024

/** Obsah souboru jako text; null pri chybe nebo prilis velkem souboru. */
internal fun Activity.readLimitedJson(uri: android.net.Uri): String? {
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
