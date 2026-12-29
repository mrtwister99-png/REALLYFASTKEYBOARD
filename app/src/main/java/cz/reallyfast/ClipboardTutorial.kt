package cz.reallyfast

// Ukazky ve Schrance ("?"): I. kopirovani, II. vkladani tahem ze schranky, III. panel schranky a co umi.

private const val COPY_WORD_MS = 350L

/** Texty ukazky kopirovani (stejne v obou jazycich). */
private const val COPY_PHONE = "+420 666 222 888"
private const val COPY_MAIL = "tomovnice@klavesnice.cz"
private const val COPY_WEB = "www.totujestenebylo.cz"

internal fun ToolsActivity.showClipboardHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val view = DemoStageView(
        this, colors,
        listOf(getString(R.string.typing_help_intro3), getString(R.string.typing_help_intro_paste), getString(R.string.clip_help_intro)),
        {
            when (it) {
                0 -> "$COPY_PHONE\n$COPY_MAIL\n$COPY_WEB"
                1 -> getString(R.string.typing_help_paste_text)
                else -> ""
            }
        },
    ) { s, demo ->
        when (demo) {
            0 -> buildCopy(s)
            1 -> buildPaste(s)
            else -> buildPanel(s)
        }
    }
    showDemoDialog(
        view, listOf(R.string.typing_name_2, R.string.typing_name_5, R.string.clip_name_3),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space),
    )
}

/**
 * I.: klepne se za text, drzenym mezernikem doleva se oznaci a tlacitkem schranky zkopiruje; lista pak nabidne rychlou
 * akci (telefon do kontaktu, e-mail napsat, odkaz sdilet), ktera zablika.
 */
private fun SettingsScreen.buildCopy(s: DemoStageView) {
    val space = { s.keyOfKind(KIND_SPACE) }
    val d = resources.displayMetrics.density
    val items = listOf(COPY_PHONE to R.string.typing_help_copy_phone, COPY_MAIL to R.string.typing_help_copy_mail, COPY_WEB to R.string.typing_help_copy_web)
    s.at(0L) { s.moveDot(s.centerPos(), 0L, 1L, jump = true) }
    var t = 600L
    var from = 0
    for ((value, offered) in items) {
        val start = from
        val end = start + value.length
        val moveAt = t
        val tapAt = moveAt + 1000L
        s.at(moveAt) {
            s.caption.text = getString(R.string.typing_help_copy_tap)
            s.moveDot(s.fieldPosAt(end), moveAt, 850L)
        }
        s.at(tapAt) {
            s.tapDot(tapAt)
            s.field.cursor = end
        }
        val toSpace = tapAt + 500L
        s.at(toSpace) { s.posOf(space())?.let { s.moveDot(it, toSpace, 800L) } }
        val holdAt = toSpace + 1000L
        s.at(holdAt) {
            s.tapDot(holdAt)
            s.pressKey(space(), hold = true)
            s.caption.text = getString(R.string.typing_help_copy_select)
        }
        // Oznacuje se po slovech odzadu.
        val words = value.indices.filter { it == 0 || value[it - 1] == ' ' }.asReversed()
        val dragAt = holdAt + 700L
        val dragMs = maxOf(900L, words.size * COPY_WORD_MS)
        s.at(dragAt) { s.posOf(space())?.let { s.moveDot((it.first - 110f * d) to it.second, dragAt, dragMs) } }
        for ((i, word) in words.withIndex()) s.at(dragAt + (i + 1) * dragMs / words.size) {
            s.field.selStart = start + word
            s.field.selEnd = end
        }
        val releaseAt = dragAt + dragMs + 500L
        s.at(releaseAt) { s.releaseKey(space()) }
        val toClip = releaseAt + 400L
        s.at(toClip) {
            s.caption.text = getString(R.string.typing_help_copy_button)
            s.moveDot(s.clipPos(), toClip, 900L)
        }
        val copyAt = toClip + 1100L
        s.at(copyAt) {
            s.tapDot(copyAt)
            s.keyboard.showCopiedNotice()
            s.field.selStart = 0
            s.field.selEnd = 0
            s.bar.setOffer(value)
            s.bar.setSuggestions(listOf("", "", ""))
        }
        s.at(copyAt + 600L) {
            s.caption.text = getString(offered)
            s.flashSlot(3)
        }
        t = copyAt + 3200L
        from = end + 1
    }
    s.endAt = t + 600L
}

/** II.: oznacit a zkopirovat, novy radek, a zkopirovany text dvakrat pretahnout prstem z ikony schranky na misto. */
private fun SettingsScreen.buildPaste(s: DemoStageView) {
    val value = getString(R.string.typing_help_paste_text)
    val space = { s.keyOfKind(KIND_SPACE) }
    val enter = { s.keyOfKind(KIND_ENTER) }
    val d = resources.displayMetrics.density
    s.at(0L) {
        s.caption.text = getString(R.string.typing_help_paste_select)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(600L) { s.moveDot(s.fieldPosAt(value.length), 600L, 800L) }
    s.at(1500L) {
        s.tapDot(1500L)
        s.field.cursor = value.length
    }
    s.at(2000L) { s.posOf(space())?.let { s.moveDot(it, 2000L, 800L) } }
    s.at(2900L) { s.pressKey(space(), hold = true) }
    s.at(3500L) { s.posOf(space())?.let { s.moveDot((it.first - 110f * d) to it.second, 3500L, 1000L) } }
    val words = value.indices.filter { it == 0 || value[it - 1] == ' ' }.asReversed()
    for ((i, word) in words.withIndex()) s.at(3500L + (i + 1) * 1000L / words.size) {
        s.field.selStart = word
        s.field.selEnd = value.length
    }
    s.at(4900L) { s.releaseKey(space()) }
    s.at(5200L) { s.moveDot(s.clipPos(), 5200L, 800L) }
    s.at(6100L) {
        s.tapDot(6100L)
        s.keyboard.showCopiedNotice()
        s.field.selStart = 0
        s.field.selEnd = 0
        s.bar.setSuggestions(listOf("", "", ""))
    }
    // Za zkopirovany text a Enter na dalsi radek.
    s.at(7000L) { s.moveDot(s.fieldPosAt(value.length), 7000L, 700L) }
    s.at(7800L) {
        s.tapDot(7800L)
        s.field.cursor = value.length
    }
    s.at(8200L) { s.posOf(enter())?.let { s.moveDot(it, 8200L, 700L) } }
    s.at(9000L) {
        s.tapDot(9000L)
        s.pressKey(enter())
        s.field.text = "$value\n"
        s.field.cursor = value.length + 1
    }

    /** Drzet ikonu schranky, pretahnout na misto `at` a pustit. */
    fun drag(from: Long, at: () -> Pair<Float, Float>, result: String) {
        s.at(from) {
            s.caption.text = getString(R.string.typing_help_paste_drag)
            s.moveDot(s.clipPos(), from, 700L)
        }
        s.at(from + 800L) { s.holdDot(true) }
        s.at(from + 1400L) {
            s.dragText(value)
            s.moveDot(at(), from + 1400L, 1400L)
        }
        s.at(from + 3100L) {
            s.holdDot(false)
            s.dragText(null)
            s.field.text = result
            s.field.cursor = result.length
        }
    }
    drag(9700L, { s.fieldPosAt(value.length + 1) }, "$value\n$value")
    drag(13400L, { s.fieldPosAt(value.length * 2 + 1) }, "$value\n$value $value")
    s.at(16900L) { s.caption.text = getString(R.string.typing_help_paste_done) }
    s.endAt = 18500L
}

/** III.: skutecny panel schranky s vymyslenymi polozkami: posledni, pripnute, odkazy, e-maily a telefony. */
private fun SettingsScreen.buildPanel(s: DemoStageView) {
    val panel = ClipboardPanel(this, s.theme, object : ClipboardPanel.Callbacks {
        override fun onClipPaste(text: String) {}
        override fun onPanelBack() {}
    })
    // Pripnute polozky jsou nahore, jako ve skutecne schrance.
    panel.sample = listOf(getString(R.string.clip_help_pinned_item), getString(R.string.clip_help_message), COPY_WEB, COPY_MAIL, COPY_PHONE)
        .mapIndexed { i, it -> RustBridge.ClipItem(i.toLong(), it, 0L, i == 0) }
    s.at(0L) {
        s.caption.text = getString(R.string.clip_help_open)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(500L) { s.moveDot(s.clipPos(), 500L, 900L) }
    s.at(1500L) {
        s.tapDot(1500L)
        panel.openTab(ClipboardPanel.TAB_RECENT)
        s.showOver(panel)
    }
    s.at(1900L) { s.caption.text = getString(R.string.clip_help_history) }
    // Zalozky jedna po druhe: radek se k dalsi plynule posune, bod na ni dojede a klepne.
    val tour = listOf(
        ClipboardPanel.TAB_PINNED to R.string.clip_help_pinned, ClipboardPanel.TAB_LINKS to R.string.clip_help_links,
        ClipboardPanel.TAB_EMAILS to R.string.clip_help_emails, ClipboardPanel.TAB_PHONES to R.string.clip_help_phones,
    )
    var t = 4600L
    for ((tab, note) in tour) {
        val from = t
        s.at(from) { panel.revealTab(tab) }
        s.at(from + 500L) { panel.tabView(tab)?.let { s.moveDot(s.posIn(it), from + 500L, 800L) } }
        s.at(from + 1500L) {
            s.tapDot(from + 1500L)
            panel.openTab(tab)
            s.caption.text = getString(note)
        }
        t = from + 4000L
    }
    s.endAt = t + 300L
}
