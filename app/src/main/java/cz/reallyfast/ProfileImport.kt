package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject

// Obnova zalohy s profily vzhledu: ktere svoje si nechat, prohlidka profilu ze souboru a ktery z nich vynechat.

private const val SLOTS = AppearanceActivity.STYLE_SLOTS

/** Nastaveni, jak by vypadalo s profilem `slot` (soucasne nastaveni s vymenenym vzhledem). */
private fun lookOf(slot: JSONObject): Settings {
    val o = JSONObject(RustBridge.settings.json.toString())
    for (k in slot.keys()) o.put(k, slot.get(k))
    return Settings(o)
}

private fun sameSlots(a: JSONArray, b: JSONArray?): Boolean {
    if (b == null || a.length() != b.length()) return false
    return (0 until a.length()).all { i ->
        val x = a.optJSONObject(i) ?: return@all false
        val y = b.optJSONObject(i) ?: return@all false
        x.length() == y.length() && x.keys().asSequence().all { x.opt(it)?.toString() == y.opt(it)?.toString() }
    }
}

/**
 * Kdyz zaloha nese jine profily nez telefon, zepta se, co s nimi, a vrati zalohu s vyslednymi profily.
 * `done(json, kept)`: `kept` = null, kdyz se profily neresily.
 */
internal fun BackupActivity.chooseProfiles(json: String, done: (String, Set<Int>?) -> Unit) =
    inBackground({ RustBridge.backupSlots(json) }) { chooseProfiles(json, it, done) }

private fun BackupActivity.chooseProfiles(json: String, theirs: JSONArray?, done: (String, Set<Int>?) -> Unit) {
    val mine = RustBridge.settings.json.optJSONArray("style_slots")
    if (theirs == null || mine == null || theirs.length() < SLOTS || mine.length() < SLOTS || sameSlots(theirs, mine)) {
        done(json, null)
        return
    }
    val kept = sortedSetOf<Int>()
    // Poradi vyberu: kdyz je vynechanych moc, nejstarsi volba vypadne.
    val skipped = LinkedHashSet<Int>()

    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(16f), dp(4f), dp(16f), 0)
    fun note(text: CharSequence, color: Int): android.widget.TextView {
        val v = label(text, 14f, color)
        v.setPadding(0, dp(10f), 0, dp(6f))
        column.addView(v, rowParams())
        return v
    }

    class Cell(val square: StyleSlotView, val check: CheckBox)

    fun cells(source: JSONArray, description: Int): List<Cell> {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER
        val list = (0 until SLOTS).map { i ->
            val square = StyleSlotView(this, (i + 1).toString())
            square.faint = dim
            square.look = source.optJSONObject(i)?.let { Settings(it) }
            square.ring = accent
            square.contentDescription = getString(description, i + 1)
            val check = CheckBox(this)
            check.buttonTintList = ColorStateList.valueOf(accent)
            check.contentDescription = getString(description, i + 1)
            check.minWidth = 0
            check.minimumWidth = 0
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.addView(square, LinearLayout.LayoutParams(dp(50f), dp(57f)))
            cell.addView(check, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            Cell(square, check)
        }
        column.addView(row, rowParams())
        return list
    }

    note(getString(R.string.profiles_info), text)
    val own = cells(mine, R.string.profiles_keep_n)
    val ownTitle = note("", dim)
    val ownHolder = FrameLayout(this)
    column.addView(ownHolder, rowParams())
    note(getString(R.string.profiles_theirs), text)
    val other = cells(theirs, R.string.profiles_skip_n)
    val holder = FrameLayout(this)
    column.addView(holder, rowParams())
    val need = note("", accent)
    val result = note("", dim)

    var shownMine = -1
    var shown = -1
    var refreshing = false
    fun refresh() {
        refreshing = true
        for (i in 0 until SLOTS) {
            own[i].square.chosen = i == shownMine
            own[i].check.isChecked = i in kept
            other[i].square.chosen = i == shown
            other[i].check.isChecked = i in skipped
            other[i].check.visibility = if (kept.isEmpty()) View.INVISIBLE else View.VISIBLE
        }
        need.visibility = if (kept.isEmpty()) View.GONE else View.VISIBLE
        need.text = getString(R.string.profiles_need, kept.size, skipped.size)
        val plan = ProfilePlan.plan(SLOTS, kept, skipped)
        result.text = if (plan == null) "" else getString(R.string.profiles_result) + "\n" + plan.indices.joinToString("\n") {
            if (plan[it] == ProfilePlan.MINE) getString(R.string.profiles_result_mine, it + 1)
            else getString(R.string.profiles_result_theirs, it + 1, plan[it] + 1)
        }
        refreshing = false
    }
    fun keep(i: Int, on: Boolean) {
        if (on) {
            kept.add(i)
            // Nabidne vynechat profil se stejnym cislem; uzivatel si muze vybrat jiny.
            val offer = if (i !in skipped) i else (0 until SLOTS).firstOrNull { it !in skipped }
            if (offer != null) skipped.add(offer)
        } else {
            kept.remove(i)
            if (!skipped.remove(i)) skipped.lastOrNull()?.let { skipped.remove(it) }
        }
        refresh()
    }
    fun lookMine(i: Int) {
        val slot = mine.optJSONObject(i) ?: return
        shownMine = i
        ownTitle.text = getString(R.string.profiles_preview_mine, i + 1)
        ownHolder.removeAllViews()
        ownHolder.addView(profilePreview(this, lookOf(slot)))
        refresh()
    }
    fun look(i: Int) {
        val slot = theirs.optJSONObject(i) ?: return
        shown = i
        holder.removeAllViews()
        holder.addView(profilePreview(this, lookOf(slot)))
        refresh()
    }
    for (i in 0 until SLOTS) {
        own[i].square.setOnClickListener { lookMine(i) }
        own[i].check.setOnCheckedChangeListener { _, on -> if (!refreshing) keep(i, on) }
        other[i].square.setOnClickListener { look(i) }
        other[i].check.setOnCheckedChangeListener { _, on ->
            if (refreshing) return@setOnCheckedChangeListener
            if (on) {
                skipped.add(i)
                while (skipped.size > kept.size) skipped.remove(skipped.first())
            } else {
                skipped.remove(i)
            }
            refresh()
        }
    }
    refresh()
    lookMine(0)
    look(0)

    val scroll = ScrollView(this)
    scroll.addView(column)
    AlertDialog.Builder(this)
        .setTitle(R.string.profiles_title)
        .setView(scroll)
        .setPositiveButton(R.string.backup_continue, null)
        .setNegativeButton(R.string.cancel, null)
        .showChecked(secure = false) { dialog ->
            val plan = ProfilePlan.plan(SLOTS, kept, skipped)
            if (plan == null) {
                notice(getString(R.string.profiles_need, kept.size, skipped.size))
                return@showChecked
            }
            val slots = JSONArray()
            for (i in 0 until SLOTS) slots.put(if (plan[i] == ProfilePlan.MINE) mine.get(i) else theirs.get(plan[i]))
            dialog.dismiss()
            inBackground({ JSONObject(json).also { it.getJSONObject("settings").put("style_slots", slots) }.toString() }) { out ->
                if (out == null) notice(R.string.backup_restore_failed)
                else done(out, kept.toSet())
            }
        }
}

/** Klavesnice se vzhledem profilu, jen na prohlednuti (dotyky nic nedelaji). */
@SuppressLint("ClickableViewAccessibility")
private fun profilePreview(activity: BackupActivity, s: Settings): View {
    val kv = KeyboardView(activity as Context)
    kv.preview = true
    kv.swipeAllowed = false
    kv.voiceAllowed = false
    kv.look = s
    kv.theme = Theme.from(s)
    val res = activity.resources
    kv.desiredHeight = minOf(
        keyboardKeysHeight(res, s, activity.dp(s.barHeightDp.toFloat())),
        (res.displayMetrics.heightPixels * 0.2f).toInt(),
    )
    kv.setOnTouchListener { _, _ -> true }
    return kv
}

/**
 * Po obnove s profily: kdyz soucasny vzhled neodpovida zadnemu profilu, prvni uprava vzhledu by ho ulozila do
 * drive vybraneho - treba do ponechaneho. Proto se vybere a nacte prvni profil ze zalohy.
 */
internal fun BackupActivity.settleProfile(kept: Set<Int>) {
    if (!RustBridge.settings.autosaveStyle || (0 until SLOTS).any { slotMatches(it) }) return
    val target = (0 until SLOTS).firstOrNull { it !in kept } ?: 0
    RustBridge.loadStyle(target)
    getSharedPreferences(AppearanceActivity.UI_PREFS, Context.MODE_PRIVATE).edit()
        .putInt(AppearanceActivity.KEY_CHOSEN_SLOT, target).apply()
}
