package cz.reallyfast

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import org.json.JSONObject

/** Lucerna. */
object Lantern {
    private const val OIL = "lantern_oil"
    private const val WICK = "w3"
    private const val FLAME = "f"
    private const val ASH = "a"
    private const val SMOKE = "s"
    private const val NOTE = "n"

    private val breath = longArrayOf(0, 40, 90, 40, 90, 40)

    private fun jar(c: Context) = c.applicationContext.getSharedPreferences(OIL, Context.MODE_PRIVATE)

    fun lit(c: Context): Boolean = jar(c).getBoolean(FLAME, false)

    /** Nastavi svetlo podle zalohy. */
    fun set(c: Context, on: Boolean) {
        if (on == lit(c)) return
        jar(c).edit().putBoolean(FLAME, on).remove(WICK).remove(ASH).remove(NOTE).remove(SMOKE).apply()
        wick = null
    }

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
        override var note: String
            get() = jar(c).getString(NOTE, "") ?: ""
            set(v) {
                jar(c).edit().putString(NOTE, v).apply()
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

    /** true = prave se rozsvitilo. */
    fun face(c: Context): Boolean = walk(c).face()

    fun chose(c: Context, name: String, prev: JSONObject, now: JSONObject) = walk(c).chose(name, prev, now)

    fun jotted(c: Context, word: String) = walk(c).jotted(word)

    /** Po dokonceni: vsechno, co postup menil, se vrati do puvodniho stavu a obrazovka dostane zpravu. */
    private fun finish(c: Context) {
        pulse(c)
        jar(c).edit().putBoolean(SMOKE, true).apply()
        val j = RustBridge.settings.edit()
        Walk.restore(j, Jar(c).ash)
        Jar(c).ash = ""
        RustBridge.setSettings(j)
        val note = Jar(c).note
        if (note.isNotEmpty()) RustBridge.deleteUserWord(note)
        Jar(c).note = ""
        Handler(Looper.getMainLooper()).post { onLit?.invoke() }
    }

    private fun pulse(c: Context) {
        try {
            val v = deviceVibrator(c) ?: return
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
        var note: String
    }

    /**
     * Postup krok za krokem; kazda udalost posune knot nejvyse o jeden stupen a jen z predchoziho.
     * Prvni krok zacina vzdy znovu. `done` se zavola jednou, kdyz je postup dokoncen.
     */
    internal class Walk(private val st: Store, private val done: () -> Unit) {

        companion object {
            const val STEPS = 8

            private val marks = longArrayOf(
                7295931186860154272L,
                6824454384297491737L,
                6174304784038189389L,
                -1414274634943996424L,
                -6455252765578396458L,
            )

            private fun seal(s: String): Long {
                var h = -3750763034362895579L
                for (b in s.lowercase().toByteArray(Charsets.UTF_8)) h = (h xor (b.toLong() and 0xff)) * 1099511628211L
                return h
            }

            /** Vrati puvodni hodnoty vseho, co postup menil. */
            fun restore(j: JSONObject, ash: String) {
                val kept = if (ash.isEmpty()) return else JSONObject(ash)
                for (k in kept.keys()) {
                    val v = kept.get(k)
                    if (v == JSONObject.NULL) j.remove(k) else j.put(k, v)
                }
            }
        }

        fun chose(name: String, prev: JSONObject, now: JSONObject) {
            if (st.lit || seal(name) != marks[0]) return
            st.ash = ""
            st.note = ""
            st.rank = 0
            // Cely vzhled, ktery se zmenil, i ulozene styly (zmena se do nich sama uklada).
            for (k in now.keys()) if ("${now.opt(k)}" != "${prev.opt(k)}") keep(prev, k)
            keep(prev, "style_slots")
            step()
        }

        fun moved(prev: JSONObject, now: JSONObject) {
            if (st.lit) return
            when (st.rank) {
                1 -> for (k in now.keys()) {
                    val value = "$k=${now.opt(k)}"
                    if (seal(value) == marks[1] && seal("$k=${prev.opt(k)}") != marks[1]) {
                        keep(prev, k)
                        step()
                        return
                    }
                }
                3 -> flipped(prev, now, marks[2])
                6 -> flipped(prev, now, marks[4])
            }
        }

        /** Prepinac s otiskem `mark` zmenil stav. */
        private fun flipped(prev: JSONObject, now: JSONObject, mark: Long) {
            for (k in now.keys()) {
                if (seal(k) != mark || now.optBoolean(k) == prev.optBoolean(k)) continue
                keep(prev, k)
                step()
                return
            }
        }

        /** Zapamatuje si puvodni hodnotu klice (jen prvni). */
        private fun keep(prev: JSONObject, key: String) {
            val kept = if (st.ash.isEmpty()) JSONObject() else JSONObject(st.ash)
            if (!kept.has(key)) kept.put(key, prev.opt(key) ?: JSONObject.NULL)
            st.ash = kept.toString()
        }

        fun face(): Boolean {
            if (st.lit || (st.rank != 2 && st.rank != 5 && st.rank != 7)) return false
            step()
            return st.lit
        }

        fun jotted(word: String) {
            if (st.lit || st.rank != 4 || seal(word.trim()) != marks[3]) return
            st.note = word.trim()
            step()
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
