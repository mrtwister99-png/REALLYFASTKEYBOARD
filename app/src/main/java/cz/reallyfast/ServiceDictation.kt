package cz.reallyfast

import android.content.ComponentName
import android.content.Intent
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.Toast
import cz.reallyfast.KeyboardService.Companion.BACKEND_DEFAULT
import cz.reallyfast.KeyboardService.Companion.BACKEND_GOOGLE
import cz.reallyfast.KeyboardService.Companion.BACKEND_ON_DEVICE
import cz.reallyfast.KeyboardService.Companion.BACKEND_OFFLINE
import cz.reallyfast.KeyboardService.Companion.GOOGLE_APP
import cz.reallyfast.KeyboardService.Companion.GOOGLE_RECOGNIZER

// Diktovani: sluzby rozpoznavani, relace a vkladani textu.

/**
 * Podle volby v nastaveni Hlas: "offline" jen model v telefonu, "off" nic, "system" sluzby telefonu v poradi:
 * 1) rozpoznavani primo v zarizeni, 2) sluzba aplikace Google, 3) vychozi sluzba systemu.
 * Kdyz jedna selze (napr. nema stazenou cestinu), zkusi se dalsi. Sluzby 2 a 3 mohou posilat zvuk na server.
 * Z offline volby se nikdy neprechazi na sluzbu, ktera by mohla pouzit internet.
 */
internal fun KeyboardService.voiceBackends(): List<Int> {
    if (settings.voiceEngine == "offline") return listOf(BACKEND_OFFLINE)
    if (settings.voiceEngine != "system") return emptyList()
    val list = ArrayList<Int>(3)
    if (onDeviceAvailable()) list.add(BACKEND_ON_DEVICE)
    try {
        packageManager.getPackageInfo(GOOGLE_APP, 0)
        list.add(BACKEND_GOOGLE)
    } catch (_: Throwable) {
        // aplikace Google neni nainstalovana
    }
    if (SpeechRecognizer.isRecognitionAvailable(this)) list.add(BACKEND_DEFAULT)
    return list
}

/** Vrati rozpoznavac pro zvolenou sluzbu; pri zmene sluzby stary zrusi. */
internal fun KeyboardService.useRecognizer(backend: Int): SpeechRecognizer {
    recognizer?.let { if (recognizerBackend == backend) return it }
    try {
        recognizer?.destroy()
    } catch (_: Throwable) {
        // stara sluzba uz nemusi existovat
    }
    recognizer = null
    val r = when (backend) {
        BACKEND_ON_DEVICE -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            else SpeechRecognizer.createSpeechRecognizer(this)
        BACKEND_GOOGLE -> SpeechRecognizer.createSpeechRecognizer(this, ComponentName(GOOGLE_APP, GOOGLE_RECOGNIZER))
        else -> SpeechRecognizer.createSpeechRecognizer(this)
    }
    r.setRecognitionListener(recognitionListener)
    recognizer = r
    recognizerBackend = backend
    return r
}

internal fun KeyboardService.onDeviceAvailable(): Boolean = try {
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
} catch (_: Throwable) {
    false // nektere systemy tu vyhazuji vyjimku - povazovat za nedostupne
}

/** Otevre nastaveni Hlas v aplikaci a kratce rekne proc. */
internal fun KeyboardService.openVoiceScreen(message: Int) {
    try {
        startActivity(Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        requestHideSelf(0)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    } catch (_: Throwable) {
        showVoiceStatus(getString(message), 3000)
    }
}

/** Otevre nastaveni hlasoveho zadavani v telefonu (kde se stahuje offline rec); nejde-li, aspon hlavni nastaveni. */
internal fun KeyboardService.openVoiceSettings() {
    val ok = try {
        startActivity(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Throwable) {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Throwable) {
            false
        }
    }
    if (ok) {
        requestHideSelf(0)
        Toast.makeText(this, R.string.voice_open_settings, Toast.LENGTH_LONG).show()
    } else {
        showVoiceStatus(getString(R.string.voice_error_language), 3500)
    }
}

/**
 * Offline model reci chybi: telefon se zepta, jestli ho umi stahnout (systemova sluzba, aplikace sama nic nestahuje
 * a internet nepouziva). Kdyz ano, stahovani se spusti; kdyz ne (nebo to nejde zjistit), otevre se nastaveni
 * hlasoveho zadavani, kde se model stahuje rucne.
 */
internal fun KeyboardService.offerSpeechModel() {
    val tag = if (settings.language.startsWith("cs")) "cs-CZ" else "en-US"
    val lang = tag.substring(0, 2)
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
    try {
        val rec = if (onDeviceAvailable()) useRecognizer(BACKEND_ON_DEVICE) else null
        // Zjisteni a stazeni jazyka rozpoznavace umi az Android 13.
        if (rec == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
            openVoiceSettings()
            return
        }
        rec.checkRecognitionSupport(intent, mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                val has = { l: List<String> -> l.any { it.startsWith(lang, ignoreCase = true) } }
                when {
                    has(support.installedOnDeviceLanguages) -> showVoiceStatus(getString(R.string.voice_try_again), 3000)
                    has(support.pendingOnDeviceLanguages) -> showVoiceStatus(getString(R.string.voice_model_downloading), 4000)
                    has(support.supportedOnDeviceLanguages) -> {
                        try {
                            rec.triggerModelDownload(intent)
                            showVoiceStatus(getString(R.string.voice_model_downloading), 4000)
                        } catch (_: Throwable) {
                            openVoiceSettings()
                        }
                    }
                    else -> openVoiceSettings()
                }
            }

            override fun onError(error: Int) {
                openVoiceSettings()
            }
        })
    } catch (_: Throwable) {
        openVoiceSettings()
    }
}

/** Rezim offline diktovani: ulozena volba, jinak podle jazyka klavesnice. */
internal fun KeyboardService.currentDictMode(): Int =
    DictationMode.resolve(voicePrefs.getInt("dict_mode", -1), settings.language)

internal fun KeyboardService.dictModeLabel(mode: Int): String = getString(
    when (mode) {
        DictationMode.EN_EN -> R.string.voice_mode_en_en
        DictationMode.CS_EN -> R.string.voice_mode_cs_en
        else -> R.string.voice_mode_cs_cs
    }
)

/** Klepnuti na popisek nad mikrofonem: dalsi rezim; poslech se spusti znovu, aby ho uz pouzil. */
internal fun KeyboardService.handleVoiceMode() {
    if (!dictating || settings.voiceEngine != "offline") return
    val mode = DictationMode.next(currentDictMode())
    voicePrefs.edit().putInt("dict_mode", mode).apply()
    keyboard?.voiceModeLabel = dictModeLabel(mode)
    // Pauza, zpracovani nebo jednorazovy poslech: novy rezim se pouzije az pri dalsim poslechu.
    if (voicePaused || !voiceSession) return
    continueSession()
}

internal fun KeyboardService.showVoiceStatus(text: String, holdMs: Long = 0) {
    if (searchMode) return // pole hledani / opravy ma prednost, stav by se ukazal jen v neviditelne radce
    voiceStatus = true
    handler.removeCallbacks(suggestionUpdate)
    bar?.setStatus(text)
    keyboard?.voiceLabel = text
    if (holdMs > 0) handler.postDelayed(suggestionUpdate, holdMs)
}

internal fun KeyboardService.startListening(): Boolean {
    val backends = voiceBackends()
    if (backends.isEmpty()) return false
    if (backendIndex < 0) backendIndex = voicePrefs.getInt("backend", 0)
    if (backendIndex !in backends.indices) backendIndex = 0
    val backend = backends[backendIndex]
    return try {
        if (backend == BACKEND_OFFLINE) {
            val offline = offlineVoice ?: WhisperDictation(this, recognitionListener) {
                keyboard?.voiceLevel = 0f
                showVoiceStatus(getString(R.string.voice_processing))
            }.also { offlineVoice = it }
            val mode = currentDictMode()
            offline.start(settings.voiceSilenceMs, DictationMode.spoken(mode), DictationMode.translate(mode))
            return true
        }
        val rec = useRecognizer(backend)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (settings.language.startsWith("cs")) "cs-CZ" else "en-US")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        if (backend == BACKEND_ON_DEVICE) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        // Ticho pred koncem promluvy; nektere sluzby tyhle hodnoty ignoruji.
        val silenceMs = settings.voiceSilenceMs
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
        rec.startListening(intent)
        true
    } catch (_: Throwable) {
        false
    }
}

/** Spoustec povelu je nadiktovany: ukonci poslech a otevre panel s vyberem akce. */
internal fun KeyboardService.finishLearn(raw: String) {
    learningPhrase = false
    voiceSession = false
    try {
        recognizer?.cancel()
        offlineVoice?.cancel()
    } catch (_: Throwable) {
        // ignorovat
    }
    endDictation(false)
    voiceStatus = false
    // Spoustec smi mit nejvyse 4 slova a 40 znaku (jinak by ho Rust odmitl a povel by se tise neulozil).
    val phrase = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(4).joinToString(" ").take(40).trim()
    if (phrase.isEmpty()) {
        showVoiceStatus(getString(R.string.voice_nothing), 1500)
        return
    }
    val content = content ?: return
    cmdPanel?.let { content.removeView(it) }
    val panel = CommandPanel(this, theme, phrase, this)
    cmdPanel = panel
    content.addView(panel, panelParams())
    keyboard?.visibility = View.GONE
    emojiPanel?.visibility = View.GONE
    clipPanel?.visibility = View.GONE
    panel.visibility = View.VISIBLE
    scheduleSuggestions()
}

/** Promluva skoncila: panel zustane otevreny, poslech se nespousti sam (zadne dalsi pipnuti), ceka na Play. */
internal fun KeyboardService.pauseSession() {
    handler.removeCallbacks(voiceTimeout)
    dictationText = ""
    voicePaused = true
    keyboard?.voiceLevel = 0f
    keyboard?.voicePaused = true
    showVoiceStatus(getString(R.string.voice_paused))
}

/** Spusti poslech znovu (po Play, po zahozeni prepisu tlacitkem smazani nebo po jednorazovem BUSY). */
internal fun KeyboardService.continueSession() {
    val ic = currentInputConnection
    dictationText = ""
    if (ic != null) refreshDictationContext(ic)
    keyboard?.voiceLevel = 0f
    showVoiceStatus(getString(R.string.voice_preparing))
    if (!startListening()) {
        voiceSession = false
        endDictation()
        showVoiceStatus(getString(R.string.voice_unavailable), 3000)
    }
}

/** Mezera pred diktovanym textem a velke pocatecni pismeno podle textu pred kurzorem. */
internal fun KeyboardService.refreshDictationContext(ic: InputConnection) {
    val before = ic.textBefore(48)
    dictationPrefix = if (needsSpaceBefore(ic)) " " else ""
    dictationCapitalize = settings.autoCapitalize && RustBridge.shouldCapitalize(before)
}

/**
 * Vlozi nadiktovany text; hlasove povely v nem provede (smazat, novy radek, vlozit text...).
 * Vraci true, kdyz zazel povel "ukoncit diktovani".
 */
internal fun KeyboardService.commitDictation(ic: InputConnection, text: String): Boolean {
    val segments = RustBridge.voiceSplit(text)
    if (segments.size <= 1 && segments.firstOrNull()?.action.isNullOrEmpty()) {
        val out = dictated(text) + " "
        ic.commitText(out, 1) // nahradi prubezny prepis
        lastDictated = out
        autoSpace = true
        return false
    }
    var stop = false
    var spaceAfter = false
    ic.beginBatchEdit()
    ic.commitText("", 1) // odstrani rozepsany prubezny prepis
    lastSwipe = null
    for (s in segments) {
        refreshDictationContext(ic)
        spaceAfter = false
        when (s.action) {
            "" -> {
                val out = dictated(s.text) + " "
                ic.commitText(out, 1)
                lastDictated = out
                spaceAfter = true
            }
            "delete_word" -> deleteWordBeforeCursor(ic)
            "delete_last" -> {
                val n = lastDictated.length
                if (n > 0 && ic.endsWithBefore(lastDictated)) {
                    ic.deleteSurroundingText(n, 0)
                    lastDictated = ""
                } else {
                    deleteWordBeforeCursor(ic)
                }
            }
            "newline" -> {
                if (ic.endsWithBefore(" ")) ic.deleteSurroundingText(1, 0)
                ic.commitText("\n", 1)
            }
            "enter" -> enter()
            "text" -> {
                val t = s.text
                var out = t
                if (t.isNotEmpty() && t[0] in ".,!?:;)") {
                    if (ic.endsWithBefore(" ")) ic.deleteSurroundingText(1, 0)
                } else if (needsSpaceBefore(ic)) {
                    out = " $t"
                }
                ic.commitText("$out ", 1)
                spaceAfter = true
            }
            "stop" -> stop = true
        }
    }
    ic.endBatchEdit()
    autoSpace = spaceAfter
    return stop
}

internal fun KeyboardService.dictated(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return ""
    val cased = if (dictationCapitalize) t.replaceFirstChar { it.uppercase() } else t
    return dictationPrefix + cased
}

internal fun KeyboardService.endDictation(allowSend: Boolean = true) {
    handler.removeCallbacks(voiceTimeout)
    learnTip?.visibility = View.GONE
    dictating = false
    voicePaused = false
    keyboard?.voicePaused = false
    keyboard?.dictating = false
    keyboard?.voiceLevel = 0f
    val send = sendAfterVoice && allowSend
    sendAfterVoice = false
    if (send) enter()
}

/** Okamzite ukonceni bez vysledku (psani, schovani klavesnice). Rozepsany prepis zustane v textu. */
internal fun KeyboardService.cancelDictation() {
    learningPhrase = false
    if (!dictating) return
    voiceSession = false
    try {
        recognizer?.cancel()
        offlineVoice?.cancel()
    } catch (_: Throwable) {
        // ignorovat
    }
    currentInputConnection?.finishComposingText()
    endDictation(false)
    voiceStatus = false
    scheduleSuggestions()
}

internal fun KeyboardService.voiceErrorText(error: Int): String = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> getString(R.string.voice_nothing)
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> getString(R.string.voice_permission)
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> getString(R.string.voice_error_network)
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> getString(R.string.voice_error_language)
    else -> getString(R.string.voice_failed, error)
}
