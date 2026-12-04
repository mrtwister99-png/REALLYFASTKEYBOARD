package cz.reallyfast

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.VibratorManager
import org.json.JSONObject

/** Lucerna. */
object Lantern {
    private const val OIL = "lantern_oil"
    private const val WICK = "w2"
    private const val FLAME = "f"
    private const val ASH = "a"
    private const val SMOKE = "s"

    private val breath = longArrayOf(0, 40, 90, 40, 90, 40)

    private fun jar(c: Context) = c.applicationContext.getSharedPreferences(OIL, Context.MODE_PRIVATE)

    fun lit(c: Context): Boolean = jar(c).getBoolean(FLAME, false)

    /** Posluchac pro otevrenou obrazovku: zavola se (na hlavnim vlakne) po dokonceni postupu. */
    var onLit: (() -> Unit)? = null

    /** Ceka na obrazovku zprava, kterou jeste neukazala? Precteni ji zhasne. */
    fun smoke(c: Context): Boolean {
        val waiting = jar(c).getBoolean(SMOKE, false)
        if (waiting) jar(c).edit().remove(SMOKE).apply()
        return waiting
    }

    /** Ulozeni stavu knotu v SharedPreferences. */
    private class Jar(private val c: Context) : Store {
        override var rank: Int
            get() = jar(c).getInt(WICK, 0)
            set(v) {
                jar(c).edit().putInt(WICK, v).apply()
            }
        override var lit: Boolean
            get() = jar(c).getBoolean(FLAME, false)
            set(v) {
                jar(c).edit().putBoolean(FLAME, v).apply()
            }
        override var ash: String
            get() = jar(c).getString(ASH, "") ?: ""
            set(v) {
                jar(c).edit().putString(ASH, v).apply()
            }
    }

    private var wick: Walk? = null

    private fun walk(c: Context): Walk {
        val w = wick
        if (w != null) return w
        val app = c.applicationContext
        val n = Walk(Jar(app)) { finish(app) }
        wick = n
        return n
    }

    fun moved(c: Context, prev: JSONObject, now: JSONObject) = walk(c).moved(prev, now)

    fun face(c: Context) = walk(c).face()

    fun jotted(c: Context, name: String, text: String, shortcut: String) = walk(c).jotted(name, text, shortcut)

    /** `tail` = text tesne pred kurzorem po vlozeni zkratky; true = prave se rozsvitilo. */
    fun echoed(c: Context, tail: String): Boolean = walk(c).echoed(tail)

    /** Po dokonceni: vsechno, co postup menil, se vrati do puvodniho stavu a obrazovka dostane zpravu. */
    private fun finish(c: Context) {
        pulse(c)
        jar(c).edit().putBoolean(SMOKE, true).apply()
        val j = RustBridge.settings.edit()
        Walk.restore(j, Jar(c).ash)
        Jar(c).ash = ""
        RustBridge.setSettings(j)
        RustBridge.macros().filter { Walk.isNote(it.name, it.text, it.shortcut) }.forEach { RustBridge.deleteMacro(it.id) }
        Handler(Looper.getMainLooper()).post { onLit?.invoke() }
    }

    private fun pulse(c: Context) {
        try {
            val v = (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator ?: return
            v.vibrate(VibrationEffect.createWaveform(breath, -1))
        } catch (_: Throwable) {
            // ticho
        }
    }

    /** Uloziste stavu (v testech pamet). */
    internal interface Store {
        var rank: Int
        var lit: Boolean
        var ash: String
    }

    /**
     * Postup krok za krokem; kazda udalost posune knot nejvyse o jeden stupen a jen z predchoziho.
     * Zmeni-li se drive splnena hodnota, postup zacina znovu. `done` se zavola jednou, kdyz je postup dokoncen.
     */
    internal class Walk(private val st: Store, private val done: () -> Unit) {

        companion object {
            const val STEPS = 7

            private val marks = longArrayOf(
        4625197496857020196L,
        979691927700806448L,
        3947098778541630925L,
        -4050027156941146697L,
        -2650280061410147661L,
        -803486367221618770L,
        6545414883198236947L
            )

            private fun seal(s: String): Long {
                var h = -3750763034362895579L
                for (b in s.lowercase().toByteArray(Charsets.UTF_8)) h = (h xor (b.toLong() and 0xff)) * 1099511628211L
                return h
            }

            /** Klic nastaveni (nebo polozka vnoreneho objektu), jehoz hodnota odpovida otisku; null = zadny. */
            private fun find(j: JSONObject, mark: Long): String? {
                for (k in j.keys()) {
                    val v = j.opt(k)
                    if (v is JSONObject) {
                        for (i in v.keys()) if (seal("$k.$i=${v.optString(i)}") == mark) return k
                    } else if (seal("$k=$v") == mark) {
                        return k
                    }
                }
                return null
            }

            fun isNote(name: String, text: String, shortcut: String): Boolean =
                seal("${name.trim()}|${text.trim()}|${shortcut.trim()}") == marks[5]

            /** Vrati puvodni hodnoty vseho, co postup menil. */
            fun restore(j: JSONObject, ash: String) {
                val kept = if (ash.isEmpty()) return else JSONObject(ash)
                for (k in kept.keys()) {
                    val v = kept.get(k)
                    if (v == JSONObject.NULL) j.remove(k) else j.put(k, v)
                }
            }
        }

        /** Otisky, ktere musi v nastaveni po splneni daneho poctu kroku trvale platit. */
        private fun holds(rank: Int, j: JSONObject): Boolean =
            (rank < 1 || (find(j, marks[0]) != null && find(j, marks[1]) != null)) &&
                (rank < 2 || find(j, marks[2]) != null) &&
                (rank < 4 || find(j, marks[3]) != null) &&
                (rank < 5 || find(j, marks[4]) != null)

        fun moved(prev: JSONObject, now: JSONObject) {
            if (st.lit) return
            if (st.rank > 0 && !holds(st.rank, now)) st.rank = 0
            when (st.rank) {
                0 -> if (find(prev, marks[0]) == null && find(now, marks[1]) != null) keep(prev, find(now, marks[0]), true)
                1 -> if (find(prev, marks[2]) == null) keep(prev, find(now, marks[2]), false)
                3 -> if (find(prev, marks[3]) == null) keep(prev, find(now, marks[3]), false)
                4 -> if (find(prev, marks[4]) == null) keep(prev, find(now, marks[4]), false)
            }
        }

        /** Zapamatuje si puvodni hodnotu klice a posune postup. */
        private fun keep(prev: JSONObject, key: String?, first: Boolean) {
            if (key == null) return
            val kept = if (first || st.ash.isEmpty()) JSONObject() else JSONObject(st.ash)
            kept.put(key, prev.opt(key) ?: JSONObject.NULL)
            st.ash = kept.toString()
            step()
        }

        fun face() {
            if (!st.lit && st.rank == 2) step()
        }

        fun jotted(name: String, text: String, shortcut: String) {
            if (!st.lit && st.rank == 5 && isNote(name, text, shortcut)) step()
        }

        fun echoed(tail: String): Boolean {
            if (st.lit || st.rank != 6 || seal(tail.trim()) != marks[6]) return false
            step()
            return true
        }

        private fun step() {
            st.rank++
            if (st.rank >= STEPS) {
                st.lit = true
                st.rank = 0
                done()
            }
        }
    }
}
