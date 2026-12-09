package cz.reallyfast

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.util.Log
import java.io.File
import java.util.zip.ZipInputStream
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService

/**
 * Offline diktovani cestiny knihovnou Vosk: zvuk se zpracuje primo v telefonu, nic neodchazi. Vysledky hlasi stejnemu
 * posluchaci jako systemove rozpoznavani. Model je v APK jako ZIP, pri prvnim pouziti se rozbali do pameti aplikace.
 * Vsechny metody se volaji z hlavniho vlakna.
 */
class VoskDictation(context: Context, private val listener: RecognitionListener) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var loading = false
    private var wanted = false
    private var service: SpeechService? = null
    private var recognizer: Recognizer? = null
    private var closed = false

    /** Uz dokoncene useky promluvy; Vosk je deli i na kratkych pauzach. */
    private val heard = StringBuilder()
    private var lastPartial = ""
    private var silenceMs = 0L
    private var waiting = false

    /** Dost dlouhe ticho: konec poslechu, zbytek doda onFinalResult. */
    private val silent = Runnable { stop() }

    /** Poradi poslechu: vysledky zruseneho poslechu se zahazuji. */
    private var round = 0

    /** Zacne poslouchat; model se pripadne nejdriv nacte na pozadi. */
    fun start(silenceMillis: Long) {
        cancel()
        silenceMs = silenceMillis
        wanted = true
        if (model != null) {
            listen()
            return
        }
        if (loading) return
        loading = true
        Thread {
            val loaded = try {
                Model(unpack().absolutePath)
            } catch (t: Throwable) {
                Log.w("fAZT", "model reci se nenacetl", t)
                null
            }
            main.post {
                loading = false
                if (closed) {
                    loaded?.close()
                    return@post
                }
                model = loaded
                if (!wanted) return@post
                if (loaded == null) listener.onError(SpeechRecognizer.ERROR_CLIENT) else listen()
            }
        }.start()
    }

    /** Ukonci poslech a doda posledni vysledek. */
    fun stop() {
        val s = service
        if (s != null) {
            s.stop()
        } else if (wanted) {
            wanted = false
            deliver("")
        }
    }

    /** Ukonci poslech bez vysledku. */
    fun cancel() {
        wanted = false
        round++
        main.removeCallbacks(silent)
        waiting = false
        heard.setLength(0)
        lastPartial = ""
        try {
            service?.cancel()
            service?.shutdown()
        } catch (_: Throwable) {
            // mikrofon uz je uvolneny
        }
        service = null
        recognizer?.close()
        recognizer = null
    }

    fun release() {
        cancel()
        closed = true
        model?.close()
        model = null
    }

    private fun listen() {
        val m = model ?: return
        val mine = ++round
        try {
            val rec = Recognizer(m, RATE)
            val s = SpeechService(rec, RATE)
            recognizer = rec
            service = s
            s.startListening(object : org.vosk.android.RecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    if (mine != round) return
                    val text = text(hypothesis, "partial")
                    // Stejny prubezny text chodi i behem ticha; odpocet obnovi jen zmena.
                    if (text.isEmpty() || text == lastPartial) return
                    lastPartial = text
                    waitForSilence()
                    listener.onPartialResults(bundle(joined(text)))
                }

                // Kratka pauza v reci: usek se schova a posloucha se dal, dokud neubehne nastavene ticho.
                override fun onResult(hypothesis: String?) {
                    if (mine != round) return
                    val text = text(hypothesis, "text")
                    if (text.isEmpty()) return
                    append(text)
                    lastPartial = ""
                    // Bezici odpocet pocita ticho od posledni zmeny, proto se tu neobnovuje.
                    if (!waiting) waitForSilence()
                    listener.onPartialResults(bundle(heard.toString()))
                }

                override fun onFinalResult(hypothesis: String?) {
                    if (mine == round) finish(joined(text(hypothesis, "text")))
                }

                override fun onError(exception: Exception?) {
                    if (mine != round) return
                    cancel()
                    listener.onError(SpeechRecognizer.ERROR_CLIENT)
                }

                override fun onTimeout() {
                    if (mine == round) finish(heard.toString())
                }
            })
            listener.onReadyForSpeech(null)
        } catch (t: Throwable) {
            Log.w("fAZT", "poslech pres Vosk nezacal", t)
            cancel()
            listener.onError(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    private fun waitForSilence() {
        main.removeCallbacks(silent)
        waiting = true
        main.postDelayed(silent, silenceMs)
    }

    private fun append(text: String) {
        if (text.isEmpty()) return
        if (heard.isNotEmpty()) heard.append(' ')
        heard.append(text)
    }

    private fun joined(tail: String): String = when {
        heard.isEmpty() -> tail
        tail.isEmpty() -> heard.toString()
        else -> "$heard $tail"
    }

    private fun finish(text: String) {
        // Uklid az po navratu z volani sluzby, ktera vysledek hlasi.
        val mine = ++round
        main.post {
            if (!wanted || mine != round) return@post
            cancel()
            deliver(text)
        }
    }

    private fun deliver(text: String) = listener.onResults(bundle(text))

    private fun bundle(text: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }

    private fun text(json: String?, key: String): String = try {
        JSONObject(json ?: "{}").optString(key).trim()
    } catch (_: Throwable) {
        ""
    }

    /** Rozbali ZIP s modelem (jen jednou); prvni slozka v archivu se vynecha. */
    private fun unpack(): File {
        val target = File(app.filesDir, DIR)
        if (target.isDirectory) return target
        val temp = File(app.filesDir, "$DIR.tmp")
        temp.deleteRecursively()
        val root = temp.canonicalPath + File.separator
        ZipInputStream(app.assets.open(ASSET)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.substringAfter('/')
                if (entry.isDirectory || name.isEmpty()) continue
                val out = File(temp, name)
                check(out.canonicalPath.startsWith(root)) { "neplatna cesta v modelu" }
                out.parentFile?.mkdirs()
                out.outputStream().use { zip.copyTo(it) }
            }
        }
        check(temp.renameTo(target)) { "model se nepodarilo ulozit" }
        return target
    }

    companion object {
        private const val ASSET = "vosk/model-cs.zip"
        private const val DIR = "vosk-cs-0.4"
        private const val RATE = 16000f

        /** Je model soucasti teto APK? */
        fun bundled(c: Context): Boolean = try {
            c.assets.list("vosk")?.contains("model-cs.zip") == true
        } catch (_: Throwable) {
            false
        }
    }
}
