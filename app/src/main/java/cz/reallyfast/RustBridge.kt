package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tenky JNI wrapper nad Rust jadrem (crates/keyboard-core).
 *
 * Veskera logika (rozlozeni, swipe decode, predikce, autocorrect, uceni, nastaveni, schranka,
 * emoji, gesta) je v Rustu. Retezce se predavaji jako UTF-8 ByteArray, aby se neposkodila emoji.
 * Kdyz se nativni knihovna nepodari nacist, vsechny funkce vraci prazdny vysledek (zadny crash).
 */
object RustBridge {
    // Kody operaci - musi odpovidat konstantam OP_* v crates/keyboard-core/src/lib.rs.
    private const val OP_INIT = 1
    private const val OP_LOAD_DICT = 2
    private const val OP_GET_SETTINGS = 3
    private const val OP_SET_SETTINGS = 4
    private const val OP_LAYOUT = 5
    private const val OP_SUGGEST = 6
    private const val OP_LEARN = 7
    private const val OP_USER_WORDS = 8
    private const val OP_USER_DELETE = 9
    private const val OP_USER_EXPORT = 10
    private const val OP_USER_IMPORT = 11
    private const val OP_USER_CLEAR = 12
    private const val OP_CLIP_ADD = 13
    private const val OP_CLIP_LIST = 14
    private const val OP_CLIP_PIN = 15
    private const val OP_CLIP_DELETE = 16
    private const val OP_CLIP_CLEAR = 17
    private const val OP_EMOJI_CATEGORY = 18
    private const val OP_EMOJI_SEARCH = 19
    private const val OP_EMOJI_USED = 20
    private const val OP_GESTURE = 21
    private const val OP_DELETE_WORD_LEN = 22
    private const val OP_WORD_JUMP_LEN = 23
    private const val OP_SHOULD_CAPITALIZE = 24
    private const val OP_DOUBLE_SPACE = 25
    private const val OP_GHOST = 67
    private const val OP_TAP_LEARN = 68
    private const val OP_TAP_OFFSETS = 69
    private const val OP_TAP_RESET = 70
    private const val OP_LEARN_TEXT = 71
    private const val OP_USER_CLEANUP = 72
    private const val OP_CYCLE_LANGUAGE = 28
    private const val OP_SHIFT_TAP = 29
    private const val OP_LAST_WORD = 30
    private const val OP_CURSOR_STEPS = 31
    private const val OP_INFO = 32
    private const val OP_USER_ADD = 33
    private const val OP_MACRO_LIST = 34
    private const val OP_MACRO_SAVE = 35
    private const val OP_MACRO_DELETE = 36
    private const val OP_SHORTCUT = 37
    private const val OP_CORRECTION = 38
    private const val OP_CALIBRATION_RESET = 39
    private const val OP_SWIPE_LOG_EXPORT = 40
    private const val OP_SWIPE_LOG_CLEAR = 41
    private const val OP_SWIPE_LOG_COUNT = 42
    private const val OP_BACKUP_EXPORT = 43
    private const val OP_BACKUP_IMPORT = 44
    private const val OP_VOICE_LIST = 45
    private const val OP_VOICE_SAVE = 46
    private const val OP_VOICE_DELETE = 47
    private const val OP_VOICE_SPLIT = 48
    private const val OP_STYLE_SAVE = 49
    private const val OP_STYLE_LOAD = 50
    private const val OP_STYLE_DEFAULT = 55
    private const val OP_SHARE_EXPORT = 56
    private const val OP_SHARE_IMPORT = 57
    private const val OP_SWIPE_LOG_IMPORT = 58
    private const val OP_SLOTS_USED = 59
    private const val OP_AUTO_REPLACE = 60
    private const val OP_CALC = 61
    private const val OP_VARIANTS = 62
    private const val OP_SWIPE_CONTEXT = 63
    private const val OP_BACKUP_KEY = 65
    private const val OP_BACKUP_REPLACE = 66
    private const val OP_AUTO_ACCENT = 51
    private const val OP_BACKUP_SLOTS = 52

    const val FLAG_CAPITALIZE = 1
    const val FLAG_PREVIEW = 2
    const val FLAG_FROM_SWIPE = 4
    const val FLAG_MORE = 8
    const val FLAG_CONFIRMED = 16
    const val FLAG_RETYPED = 32

    // Akce gest (gestures.rs)
    const val ACTION_NONE = 0
    const val ACTION_DELETE_WORD = 1
    const val ACTION_CAPS_ON = 2
    const val ACTION_HIDE_KEYBOARD = 3
    const val ACTION_CURSOR_WORD_LEFT = 4
    const val ACTION_CURSOR_WORD_RIGHT = 5

    private const val PREFS = "reallyfast_backup"
    private const val PREF_SETTINGS = "settings_json"
    private const val PREF_DICT_STAMP = "dictionary_stamp"
    /** Uzivatel uz vi, ze databaze nejde otevrit. */
    private const val PREF_DB_TOLD = "database_told"
    private const val DICT_ASSET = "dictionary.bin"

    @Volatile
    private var loaded = false
    @Volatile
    private var initialized = false
    @Volatile
    private var dictLoading = false
    private var appContext: Context? = null
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** Aktualni nastaveni (kopie stavu v Rustu). */
    @Volatile
    var settings: Settings = Settings(JSONObject())
        private set

    /** Volano na hlavnim vlakne po kazde zmene nastaveni a po nacteni slovniku. */
    val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Suppress("KotlinJniMissingFunction")
    @JvmStatic
    private external fun nativeCall(op: Int, a: ByteArray?, b: ByteArray?, num: Long): ByteArray?

    @Suppress("KotlinJniMissingFunction")
    @JvmStatic
    private external fun nativeSwipe(points: FloatArray, count: Int, flags: Int): ByteArray?

    /** Nacte nativni knihovnu. `hostLibPath` se pouziva jen v JVM testech na pocitaci. */
    @Synchronized
    @SuppressLint("UnsafeDynamicallyLoadedCode") // System.load jen pro JVM test na pocitaci
    fun load(hostLibPath: String? = null): Boolean {
        if (loaded) return true
        loaded = try {
            if (hostLibPath != null) System.load(hostLibPath) else System.loadLibrary("keyboard_core")
            true
        } catch (e: Throwable) {
            logFail("jadro: nacteni", e)
            false
        }
        return loaded
    }

    val isLoaded: Boolean get() = loaded

    private fun call(op: Int, a: String? = null, b: String? = null, num: Long = 0): String {
        if (!loaded) return ""
        return try {
            nativeCall(op, a?.toByteArray(Charsets.UTF_8), b?.toByteArray(Charsets.UTF_8), num)
                ?.toString(Charsets.UTF_8) ?: ""
        } catch (e: Throwable) {
            logFail("jadro: volani", e)
            ""
        }
    }

    private fun lines(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split('\n')

    // ------------------------------------------------------------------ inicializace

    /** Inicializace jadra v adresari `filesDir`. Vraci true, kdyz settings.json uz existoval. */
    fun initCore(filesDir: String): Boolean {
        val existed = call(OP_INIT, filesDir) == "1"
        refreshSettings()
        return existed
    }

    /**
     * Idempotentni start: nacte knihovnu, inicializuje jadro, obnovi nastaveni ze zalohy
     * v SharedPreferences (kdyz settings.json chybi) a na pozadi nacte slovnik.
     */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        appContext = app
        Perf.init(app.applicationInfo)
        if (!load()) return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existed = initCore(app.filesDir.absolutePath)
        if (!existed) {
            prefs.getString(PREF_SETTINGS, null)?.let { call(OP_SET_SETTINGS, it) }
            refreshSettings()
        }
        prefs.edit().putString(PREF_SETTINGS, settings.json.toString()).apply()
        initialized = true
        warnAboutDatabase(app, prefs)
        loadDictionaryAsync(app)
    }

    /** Poskozena databaze (jadro zalozilo novou) nebo nedostupna: rekne se to jednou, ne pri kazdem startu. */
    private fun warnAboutDatabase(app: Context, prefs: android.content.SharedPreferences) {
        val state = try {
            JSONObject(info())
        } catch (_: Throwable) {
            return
        }
        val works = state.optBoolean("db", true)
        val told = prefs.getBoolean(PREF_DB_TOLD, false)
        if (works == told) prefs.edit().putBoolean(PREF_DB_TOLD, !works).apply()
        val message = when {
            state.optBoolean("db_reset") -> R.string.db_reset
            !works && !told -> R.string.db_missing
            else -> return
        }
        mainHandler.post { app.notice(UiLang.wrap(app).getText(message), long = true) }
    }

    /** Slovnik se kopiruje z assets a nacita mimo UI vlakno - psani funguje hned. */
    private fun loadDictionaryAsync(app: Context) {
        if (dictLoading) return
        dictLoading = true
        Thread({
            try {
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val target = File(app.filesDir, DICT_ASSET)
                val stamp = try {
                    app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime.toString()
                } catch (_: Throwable) {
                    "0"
                }
                if (!target.isFile || prefs.getString(PREF_DICT_STAMP, null) != stamp) {
                    val tmp = File(app.filesDir, "$DICT_ASSET.tmp")
                    app.assets.open(DICT_ASSET).use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output, 1 shl 16) }
                    }
                    if (target.exists()) target.delete()
                    tmp.renameTo(target)
                    prefs.edit().putString(PREF_DICT_STAMP, stamp).apply()
                }
                loadDictionary(target.absolutePath)
            } catch (_: Throwable) {
                // Bez slovniku funguje tap psani, jen bez navrhu a swipe.
            } finally {
                dictLoading = false
                mainHandler.post { notifyListeners() }
            }
        }, "tomovnice-dictionary").start()
    }

    fun loadDictionary(path: String): Boolean = call(OP_LOAD_DICT, path) == "1"

    private fun notifyListeners() {
        for (l in listeners) l()
    }

    // ------------------------------------------------------------------ nastaveni

    private fun refreshSettings() {
        val json = call(OP_GET_SETTINGS)
        settings = Settings(try {
            JSONObject(json)
        } catch (_: Throwable) {
            JSONObject()
        })
    }

    private fun settingsChanged(json: String) {
        if (json.isEmpty()) return
        val prev = settings
        settings = Settings(try {
            JSONObject(json)
        } catch (_: Throwable) {
            return
        })
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putString(PREF_SETTINGS, json)?.apply()
        appContext?.let { Lantern.moved(it, prev.json, settings.json) }
        if (Looper.myLooper() == Looper.getMainLooper()) notifyListeners() else mainHandler.post { notifyListeners() }
    }

    /** Zapise nastaveni do settings.json (pres Rust, vcetne validace) + zaloha do SharedPreferences. */
    fun setSettings(json: JSONObject) {
        val t0 = Perf.now()
        val r = call(OP_SET_SETTINGS, json.toString())
        Perf.end("setSettings-rust", t0)
        settingsChanged(r)
        Perf.end("setSettings-celkem", t0)
    }

    fun cycleLanguage() = settingsChanged(call(OP_CYCLE_LANGUAGE))


    /** Ulozi soucasny vzhled do slotu stylu 0..4 (Rust drzi sloty v nastaveni, takze jsou i v zaloze). */
    fun saveStyle(slot: Int) = settingsChanged(call(OP_STYLE_SAVE, null, null, slot.toLong()))

    /** Nacte vzhled ze slotu stylu 0..4; ostatni nastaveni zustane. */
    fun loadStyle(slot: Int) = settingsChanged(call(OP_STYLE_LOAD, null, null, slot.toLong()))

    /** Nacte VYCHOZI vzhled slotu 0..4 (ulozeny slot se nemeni); ostatni nastaveni zustane. */
    fun loadDefaultStyle(slot: Int) = settingsChanged(call(OP_STYLE_DEFAULT, null, null, slot.toLong()))

    /** Vzhled ke sdileni kamaradovi jako JSON (barvy, rozmery, animace, swipe, "Rychle"; zadna makra, povely ani slovnik). */
    fun shareExport(): String = call(OP_SHARE_EXPORT)

    /** Ktere ze 5 slotu stylu uz maji vlastni styl (jiny nez vychozi): retezec "10100". */
    fun slotsUsed(): String = call(OP_SLOTS_USED)

    /** Pouzije cizi vzhled (JSON) a ulozi ho do slotu stylu `slot` (0..4); Rust ho zvaliduje a orizne. false = nic pouzitelneho, nastaveni zustalo. */
    fun shareImport(json: String, slot: Int): Boolean {
        val r = call(OP_SHARE_IMPORT, json, null, slot.toLong())
        if (r.isEmpty()) return false
        settingsChanged(r)
        return true
    }

    // ------------------------------------------------------------------ rozlozeni a psani

    /** Geometrie klaves jako JSON. `preview` = nahled v nastaveni (neovlivni swipe decoder). */
    fun layout(width: Int, height: Int, mode: Int, preview: Boolean = false, rowOffsets: FloatArray? = null): String {
        val t0 = Perf.now()
        // Posuny radku z editoru (5 cisel od spodni rady) se pripisou za rozmery; bez nich plati ulozene.
        val extra = if (rowOffsets != null && rowOffsets.size == 5) "," + rowOffsets.joinToString(",") else ""
        val r = call(OP_LAYOUT, "$width,$height,$mode$extra", null, if (preview) 1 else 0)
        Perf.end("layout-rust", t0)
        return r
    }

    /** Swipe decode: `points` = trojice (x, y, t), `count` = pocet platnych floatu. Prazdne = tap. */
    fun swipe(points: FloatArray, count: Int, capitalize: Boolean, preview: Boolean = false): List<String> {
        if (!loaded) return emptyList()
        val t0 = Perf.now()
        return try {
            lines(nativeSwipe(points, count, (if (capitalize) FLAG_CAPITALIZE else 0) or (if (preview) FLAG_PREVIEW else 0))?.toString(Charsets.UTF_8) ?: "")
        } catch (_: Throwable) {
            emptyList()
        } finally {
            Perf.end("swipe", t0)
        }
    }

    /** Text pred kurzorem pro nasledujici tah: kandidati se radi i podle predchozich dvou slov. */
    fun swipeContext(textBefore: String) {
        call(OP_SWIPE_CONTEXT, textBefore)
    }

    /** Podoby slova lisici se jen diakritikou (vcetne neho); prazdne, kdyz zadna jina neni. */
    fun variants(word: String): List<String> = lines(call(OP_VARIANTS, word))

    /**
     * Navrhy: pro rozepsane slovo doplneni/opravy, pro prazdne `composing` predikce dalsiho slova.
     * `textBefore` = text pred kurzorem (bez rozepsaneho slova); Rust z nej vezme kontext dvou slov.
     */
    /** Stejne navrhy, ale o dva delsi seznam (pro slova ukazana po podrzeni navrhu v liste). */
    fun suggestMore(composing: String, textBefore: String, capitalize: Boolean): List<String> =
        lines(call(OP_SUGGEST, composing, textBefore, FLAG_MORE.toLong() or (if (capitalize) FLAG_CAPITALIZE.toLong() else 0)))

    fun suggest(composing: String, textBefore: String, capitalize: Boolean): List<String> {
        val t0 = Perf.now()
        val r = lines(call(OP_SUGGEST, composing, textBefore, if (capitalize) FLAG_CAPITALIZE.toLong() else 0))
        Perf.end("suggest", t0)
        return r
    }

    /**
     * Nauci se potvrzene slovo. `textBefore` = text pred slovem (kontext pro bigramy a trigramy),
     * `fromSwipe` = slovo vzniklo poslednim swipem (pouzije se k prizpusobeni swipe),
     * `confirmed` = uzivatel psane slovo vyslovne potvrdil (plati hned za zname).
     */
    fun learn(word: String, textBefore: String, fromSwipe: Boolean, confirmed: Boolean = false): Boolean {
        val t0 = Perf.now()
        val flags = (if (fromSwipe) FLAG_FROM_SWIPE else 0) or (if (confirmed) FLAG_CONFIRMED else 0)
        val r = call(OP_LEARN, word, textBefore, flags.toLong()) == "1"
        Perf.end("learn", t0)
        return r
    }

    /** Uceni z oprav: po swipe bylo `bad` nahrazeno slovem `good`, nebo smazano (`good` prazdne). */
    fun correction(bad: String, good: String) {
        call(OP_CORRECTION, bad, good)
    }

    /** Slovo `bad` bylo smazano a napsano jako `good`; jestli je to oprava, rozhodne jadro. */
    fun retyped(bad: String, good: String) {
        call(OP_CORRECTION, bad, good, FLAG_RETYPED.toLong())
    }

    /** Posuny klaves pro klepani: "dx,dy;" pro a az z (prazdne = bez prizpusobeni). */
    fun tapOffsets(): String = call(OP_TAP_OFFSETS)

    /** Klepnuti napsaneho slova ("pismeno,dx,dy;..."); vraci nove posuny, nebo prazdny retezec. */
    fun tapLearn(word: String, samples: String): String = call(OP_TAP_LEARN, word, samples)

    fun resetTapAdapt() {
        call(OP_TAP_RESET)
    }

    /** Nauci se slova z vlozeneho textu; vraci (pocet slov, z toho novych). */
    fun learnText(text: String): Pair<Int, Int> {
        val p = call(OP_LEARN_TEXT, text).split(';')
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) to (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /** Zapomene prizpusobeni swipe (posuny stredu klaves). */
    fun resetCalibration() {
        call(OP_CALIBRATION_RESET)
    }

    // ------------------------------------------------------------------ makra

    data class Macro(val id: Long, val name: String, val text: String, val shortcut: String)

    fun macros(): List<Macro> = try {
        val arr = JSONArray(call(OP_MACRO_LIST))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Macro(o.getLong("id"), o.getString("name"), o.getString("text"), o.getString("shortcut"))
        }
    } catch (_: Throwable) {
        emptyList()
    }

    /** Ulozi makro (id 0 = nove). Vraci id ulozeneho makra, nebo 0, kdyz je text prazdny nebo je maker prilis mnoho. */
    fun saveMacro(id: Long, name: String, text: String, shortcut: String): Long {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("text", text)
        o.put("shortcut", shortcut)
        val saved = call(OP_MACRO_SAVE, o.toString()).toLongOrNull() ?: 0L
        return saved
    }

    /**
     * Smaze makro, jeho prirazeni klavesam (`key_macros`, `key_macros_hold`) i jeho obrazek (`macro_faces`),
     * aby na klavese nezustal obrazek bez funkce.
     */
    fun deleteMacro(id: Long) {
        call(OP_MACRO_DELETE, null, null, id)
        val j = settings.edit()
        var changed = j.optJSONObject("macro_faces")?.remove(id.toString()) != null
        for (name in arrayOf("key_macros", "key_macros_hold")) {
            val o = j.optJSONObject(name) ?: continue
            val drop = o.keys().asSequence().filter { o.optLong(it) == id }.toList()
            for (k in drop) o.remove(k)
            if (drop.isNotEmpty()) changed = true
        }
        if (changed) setSettings(j)
    }

    /** Zapise obrazek makra (0..3, viz `macro_faces`). */
    fun setMacroFace(id: Long, face: Int) {
        val j = settings.edit()
        val o = j.optJSONObject("macro_faces") ?: JSONObject().also { j.put("macro_faces", it) }
        o.put(id.toString(), face)
        setSettings(j)
    }

    /** Text makra pro napsanou zkratku; prazdny retezec, kdyz zadna nesedi. */
    fun expandShortcut(token: String): String = call(OP_SHORTCUT, token)

    /** Slovo s doplnenou diakritikou (kdyz -> když), nebo prazdny retezec, kdyz se nema menit. */
    fun autoAccent(word: String): String = call(OP_AUTO_ACCENT, word)

    /** Samocinna oprava neznameho slova (preklep s jednoznacnou opravou), nebo prazdny retezec, kdyz se nema menit. */
    fun autoReplace(word: String): String = call(OP_AUTO_REPLACE, word)

    /** Nabidka vysledku vyrazu u kurzoru (viz `calc.rs`): co ukazat, co vlozit a klic pro overeni pri klepnuti. */
    data class CalcHit(val result: String, val insert: String, val key: String)

    fun calc(before: String, decimalComma: Boolean): CalcHit? {
        val parts = call(OP_CALC, before, null, if (decimalComma) 1 else 0).split('	')
        return if (parts.size == 3) CalcHit(parts[0], parts[1], parts[2]) else null
    }

    // ------------------------------------------------------------------ hlasove povely

    data class VoiceCommand(val id: Long, val phrase: String, val action: String, val text: String)

    /** Usek nadiktovaneho textu: `action` prazdna = obycejny text, jinak povel. */
    data class VoiceSegment(val action: String, val text: String)

    fun voiceCommands(): List<VoiceCommand> = try {
        val arr = JSONArray(call(OP_VOICE_LIST))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            VoiceCommand(o.getLong("id"), o.getString("phrase"), o.getString("action"), o.getString("text"))
        }
    } catch (_: Throwable) {
        emptyList()
    }

    /** Ulozi povel (id 0 = novy). Vraci false pri neplatne fraze / akci nebo prilis mnoha povelech. */
    fun saveVoiceCommand(id: Long, phrase: String, action: String, text: String): Boolean {
        val o = JSONObject()
        o.put("id", id)
        o.put("phrase", phrase)
        o.put("action", action)
        o.put("text", text)
        return call(OP_VOICE_SAVE, o.toString()) == "1"
    }

    fun deleteVoiceCommand(id: Long) {
        call(OP_VOICE_DELETE, null, null, id)
    }

    /** Rozdeli nadiktovany text na obycejne useky a povely; pri selhani vrati cely text jako jeden usek. */
    fun voiceSplit(spoken: String): List<VoiceSegment> = try {
        val arr = JSONArray(call(OP_VOICE_SPLIT, spoken))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            VoiceSegment(o.getString("action"), o.getString("text"))
        }
    } catch (_: Throwable) {
        listOf(VoiceSegment("", spoken))
    }

    fun gesture(startKind: Int, dx: Float, dy: Float, dtMs: Float, keyW: Float, keyH: Float): Int =
        call(OP_GESTURE, "$startKind,$dx,$dy,$dtMs,$keyW,$keyH").toIntOrNull() ?: ACTION_NONE

    fun cursorSteps(dx: Float, keyW: Float): Int = call(OP_CURSOR_STEPS, "$dx,$keyW").toIntOrNull() ?: 0

    fun deleteWordLen(before: String): Int = call(OP_DELETE_WORD_LEN, before).toIntOrNull() ?: 0

    fun wordJumpLen(text: String, forward: Boolean): Int =
        call(OP_WORD_JUMP_LEN, text, null, if (forward) 1 else 0).toIntOrNull() ?: 0

    fun shouldCapitalize(before: String): Boolean = call(OP_SHOULD_CAPITALIZE, before) == "1"

    fun doubleSpacePeriod(before: String): Boolean = call(OP_DOUBLE_SPACE, before) == "1"

    fun shiftTap(state: Int, sinceLastTapMs: Long): Int =
        call(OP_SHIFT_TAP, state.toString(), null, sinceLastTapMs).toIntOrNull() ?: 0

    fun lastWord(before: String): String = call(OP_LAST_WORD, before)

    // ------------------------------------------------------------------ osobni slovnik

    data class UserWord(val word: String, val count: Int)

    fun userWords(): List<UserWord> = try {
        val arr = JSONArray(call(OP_USER_WORDS))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            UserWord(o.getString("word"), o.getInt("count"))
        }
    } catch (_: Throwable) {
        emptyList()
    }

    /** Rucni pridani slova do osobniho slovniku. */
    fun addUserWord(word: String): Boolean = call(OP_USER_ADD, word) == "1"

    /** Ulozena slova, ktera vypadaji jako preklepy: (slovo, podobne zname slovo). */
    fun cleanupSuggestions(): List<Pair<String, String>> = try {
        val arr = JSONArray(call(OP_USER_CLEANUP))
        List(arr.length()) { i -> arr.getJSONObject(i).let { it.getString("word") to it.getString("similar") } }
    } catch (_: Throwable) {
        emptyList()
    }

    fun deleteUserWord(word: String) {
        call(OP_USER_DELETE, word)
    }

    fun exportUserDictionary(): String = call(OP_USER_EXPORT)

    /** Vraci pocet importovanych slov, -1 pri neplatnem souboru. */
    fun importUserDictionary(json: String): Int = call(OP_USER_IMPORT, json).toIntOrNull() ?: -1

    fun clearUserDictionary() {
        call(OP_USER_CLEAR)
    }

    // ------------------------------------------------------------------ zaloha a zaznam tahu

    /** Uplna zaloha (nastaveni, slovnik, opravy, makra, hlasove povely, prizpusobeni swipe) jako JSON text. */
    fun exportBackup(): String = call(OP_BACKUP_EXPORT)

    /**
     * Obnova ze zalohy. Vraci pocet prijatych slov slovniku, -1 pri neplatnem souboru.
     * Po uspechu se zmena nastaveni oznami stejne jako po setSettings.
     */
    fun importBackup(json: String): Int {
        val n = call(OP_BACKUP_IMPORT, json).toIntOrNull() ?: -1
        if (n >= 0) settingsChanged(call(OP_GET_SETTINGS))
        return n
    }

    /** Vrati stav presne podle snimku porizeneho pred importem; -1 pri neplatnem snimku (nic se nemeni). */
    fun replaceBackup(json: String): Int {
        val n = call(OP_BACKUP_REPLACE, json).toIntOrNull() ?: -1
        if (n >= 0) settingsChanged(call(OP_GET_SETTINGS))
        return n
    }

    /**
     * Klic z hesla zalohy (Argon2id). Pocita se dlouho (stovky ms), volat mimo UI vlakno; psani neblokuje.
     * Heslo jde do jadra jako bajty, zadny String z nej nevznika. Null = neplatne parametry nebo chybi knihovna.
     */
    fun backupKey(password: ByteArray, salt: ByteArray, memoryKib: Int, passes: Int): ByteArray? {
        if (!loaded || passes !in 1..255) return null
        val key = try {
            nativeCall(OP_BACKUP_KEY, password, salt, memoryKib.toLong() * 256 + passes)
        } catch (_: Throwable) {
            null
        }
        return key?.takeIf { it.size == 32 }
    }

    /** Profily 1-5 ze zalohy (overene v jadru); null = zaloha zadne nema. Nic nemeni. */
    fun backupSlots(json: String): JSONArray? = try {
        JSONArray(call(OP_BACKUP_SLOTS, json))
    } catch (_: Throwable) {
        null
    }

    /** Zaznamenane tahy (jen kdyz je zapnuty swipe_log) jako JSON pro nastroj tune. */
    fun exportSwipeLog(): String = call(OP_SWIPE_LOG_EXPORT)

    fun clearSwipeLog() {
        call(OP_SWIPE_LOG_CLEAR)
    }

    /** Import zaznamu tahu ze souboru exportu; slouci se s tim, co uz je. Vraci pocet pridanych tahu, -1 = neplatny soubor. */
    fun importSwipeLog(json: String): Int = call(OP_SWIPE_LOG_IMPORT, json).toIntOrNull() ?: -1

    fun swipeLogCount(): Int = call(OP_SWIPE_LOG_COUNT).toIntOrNull() ?: 0

    // ------------------------------------------------------------------ schranka

    data class ClipItem(val id: Long, val text: String, val created: Long, val pinned: Boolean)

    /** Vraci false, kdyz se text neulozil (vypada jako heslo, je prazdny, historie je vypnuta). */
    fun clipAdd(text: String): Boolean = call(OP_CLIP_ADD, text) == "1"

    fun clipList(): List<ClipItem> = try {
        val arr = JSONArray(call(OP_CLIP_LIST))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            ClipItem(o.getLong("id"), o.getString("text"), o.getLong("created"), o.getBoolean("pinned"))
        }
    } catch (_: Throwable) {
        emptyList()
    }

    /** Pripne / odepne polozku; false, kdyz je uz pripnutych 100. */
    /** Zavola se po pripnuti, smazani polozky a smazani historie (obrazovka se seznamem pripnutych). */
    var onClipsChanged: (() -> Unit)? = null

    fun clipPin(id: Long, pinned: Boolean): Boolean {
        val ok = call(OP_CLIP_PIN, if (pinned) "1" else "0", null, id) == "1"
        onClipsChanged?.invoke()
        return ok
    }

    fun clipDelete(id: Long) {
        call(OP_CLIP_DELETE, null, null, id)
        onClipsChanged?.invoke()
    }

    fun clipClear() {
        call(OP_CLIP_CLEAR)
        onClipsChanged?.invoke()
    }

    // ------------------------------------------------------------------ emoji

    /** Kategorie: 0 nedavne, 1 smajlici, 2 zvirata, 3 jidlo, 4 aktivity, 5 symboly. */
    fun emojiCategory(category: Int): List<String> = lines(call(OP_EMOJI_CATEGORY, null, null, category.toLong()))

    fun emojiSearch(query: String): List<String> = lines(call(OP_EMOJI_SEARCH, query))

    fun emojiUsed(emoji: String) {
        call(OP_EMOJI_USED, emoji)
    }

    /** Stav jadra: verze, nactene slovniky, pocet osobnich slov a zda bezi databaze. */
    /** Ghost mode v jadru: nic se neuci ani neuklada (viz Ghost.kt). */
    fun setGhost(on: Boolean) {
        call(OP_GHOST, null, null, if (on) 1L else 0L)
    }

    fun info(): String = call(OP_INFO)
}
