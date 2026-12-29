package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Offline diktovani modelem Whisper: nahraje promluvu, pocka na ticho a pak ji cely prepise primo v telefonu.
 * Prubezny text neni. Vysledky hlasi stejnemu posluchaci jako systemove rozpoznavani.
 * Verejne metody se volaji z hlavniho vlakna.
 */
class WhisperDictation(
    context: Context,
    private val listener: RecognitionListener,
    private val onProcessing: () -> Unit,
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    /** Model se nacita, pouziva a uvolnuje jen na tomhle vlakne. */
    private val worker = Executors.newSingleThreadExecutor()
    private var handle = 0L
    private var loadedStamp = 0L

    /** Poradi poslechu: vysledky zruseneho poslechu se zahazuji. */
    @Volatile private var round = 0
    @Volatile private var finishRequested = false
    private var recording: Thread? = null

    /** Model zabira stovky MB, po chvili necinnosti se uvolni. */
    private val unload = Runnable { worker.execute { free() } }

    @SuppressLint("MissingPermission") // opravneni overuje KeyboardService pred spustenim
    fun start(silenceMillis: Long, language: String, translate: Boolean) {
        cancel()
        main.removeCallbacks(unload)
        val mine = round
        finishRequested = false
        val recorder = try {
            val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, max(minimum, CHUNK * 8),
            ).also {
                if (it.state != AudioRecord.STATE_INITIALIZED) {
                    it.release()
                    error("mikrofon neni dostupny")
                }
                it.startRecording()
            }
        } catch (t: Throwable) {
            Log.w("tomovnice", "nahravani nezacalo", t)
            main.post { if (mine == round) listener.onError(SpeechRecognizer.ERROR_AUDIO) }
            return
        }
        worker.execute { load() } // nacita se uz behem mluveni
        recording = Thread { record(recorder, mine, silenceMillis, language, translate) }.also { it.start() }
        listener.onReadyForSpeech(null)
    }

    /** Ukonci nahravani; prepis se doda posluchaci. */
    fun stop() {
        finishRequested = true
    }

    /** Ukonci nahravani i prepis bez vysledku. */
    fun cancel() {
        round++
        if (WhisperNative.available) WhisperNative.nativeAbort(true)
        recording = null
        main.removeCallbacks(unload)
        main.postDelayed(unload, IDLE_MS)
    }

    fun release() {
        cancel()
        main.removeCallbacks(unload)
        worker.execute { free() }
        worker.shutdown()
    }

    private fun record(recorder: AudioRecord, mine: Int, silenceMillis: Long, language: String, translate: Boolean) {
        val audio = ShortArray(RATE * MAX_SECONDS)
        var size = 0
        var floor = 0.004f
        var speechStart = -1
        var speechEnd = 0
        try {
            while (mine == round && !finishRequested && size < audio.size) {
                val n = recorder.read(audio, size, min(CHUNK, audio.size - size))
                if (n <= 0) break
                var sum = 0.0
                for (i in size until size + n) {
                    val v = audio[i] / 32768.0
                    sum += v * v
                }
                val level = sqrt(sum / n).toFloat()
                size += n
                // Hladina sumu klesa hned a roste pomalu; rec musi byt zretelne nad ni.
                floor = min(level, floor * 1.02f + 0.00005f)
                if (level > max(floor * 3f, MIN_SPEECH)) {
                    if (speechStart < 0) speechStart = size - n
                    speechEnd = size
                }
                val shown = ((20f * log10(max(level, 0.00001f)) + 50f) / 40f).coerceIn(0f, 1f)
                main.post { if (mine == round) listener.onRmsChanged(shown * 12f - 2f) }
                val quiet = (size - if (speechStart < 0) 0 else speechEnd) * 1000L / RATE
                if (speechStart >= 0 && quiet >= silenceMillis) break
                if (speechStart < 0 && quiet >= NO_SPEECH_MS) break
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Throwable) {
                // uz zastaveny
            }
            recorder.release()
        }
        if (mine != round) return
        // Bez reci se neprepisuje: Whisper by si z ticha neco vymyslel.
        if (speechStart < 0) {
            main.post { if (mine == round) deliver("") }
            return
        }
        val from = max(0, speechStart - RATE / 2)
        val to = min(size, speechEnd + RATE / 2)
        // Kratsi nez vterinu knihovna neprepise, doplni se tichem.
        val samples = FloatArray(max(to - from, RATE * 11 / 10))
        for (i in from until to) samples[i - from] = audio[i] / 32768f
        main.post { if (mine == round) onProcessing() }
        worker.execute { transcribe(samples, mine, language, translate) }
    }

    private fun transcribe(samples: FloatArray, mine: Int, language: String, translate: Boolean) {
        if (mine != round) return
        val text = try {
            load()
            if (handle == 0L) {
                null
            } else {
                WhisperNative.nativeAbort(false)
                if (mine != round) return
                val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)
                WhisperNative.nativeTranscribe(handle, samples, language, translate, threads)?.let { String(it, Charsets.UTF_8).trim() }
            }
        } catch (t: Throwable) {
            Log.w("tomovnice", "prepis selhal", t)
            null
        }
        main.post {
            if (mine != round) return@post
            main.removeCallbacks(unload)
            main.postDelayed(unload, IDLE_MS)
            if (text == null) listener.onError(SpeechRecognizer.ERROR_CLIENT) else deliver(text)
        }
    }

    private fun load() {
        if (!WhisperNative.available) return
        val file = SpeechModel.file(app)
        val stamp = file.lastModified()
        if (handle != 0L && stamp == loadedStamp) return
        free()
        if (!file.isFile) return
        handle = WhisperNative.nativeLoad(file.absolutePath)
        loadedStamp = stamp
    }

    private fun free() {
        if (handle != 0L) WhisperNative.nativeFree(handle)
        handle = 0L
    }

    private fun deliver(text: String) = listener.onResults(
        Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }
    )

    private companion object {
        const val RATE = 16000
        const val CHUNK = RATE / 10
        const val MAX_SECONDS = 60
        const val NO_SPEECH_MS = 8000L
        const val IDLE_MS = 90_000L
        const val MIN_SPEECH = 0.008f
    }
}
