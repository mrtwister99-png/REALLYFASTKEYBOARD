package cz.reallyfast

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.view.View

// Diktovani: spusteni, ovladani a prijem vysledku.
// Presunuto z KeyboardService.kt (rozsireni tridy).

/**
 * Podrzeny Enter: prepis reci na text pres sluzbu rozpoznavani reci v telefonu.
 * Aplikace sama nema pristup k internetu; zvuk zpracovava zvolena sluzba systemu.
 */
internal fun KeyboardService.handleVoiceStart() {
    if (dictating || searchMode || passwordField || !settings.voiceInput) return
    // Vypnute diktovani nebo chybejici model: otevre se nastaveni Hlas, kde se vse vybere.
    val engine = settings.voiceEngine
    if (engine == "off" || (engine == "offline" && !SpeechModel.installed(this))) {
        openVoiceScreen(if (engine == "off") R.string.voice_choose else R.string.voice_model_missing)
        return
    }
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        // Sluzba klavesnice o opravneni pozadat nemuze - otevre nastaveni, ktere se zepta.
        try {
            startActivity(
                Intent(this, SettingsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(EXTRA_REQUEST_MIC, true)
            )
        } catch (_: Throwable) {
            showVoiceStatus(getString(R.string.voice_permission), 2500)
        }
        return
    }
    val ic = currentInputConnection ?: return
    calmShoal()
    flushSwipeLearning()
    commitComposing(ic)
    closeSearch(false)
    showKeyboard()
    refreshDictationContext(ic)
    dictationText = ""
    backendAttempts = 0
    busyRetried = false
    voicePaused = false
    voiceSession = true
    dictating = true
    keyboard?.voiceLevel = 0f
    keyboard?.voiceModeLabel = if (settings.voiceEngine == "offline") dictModeLabel(currentDictMode()) else ""
    keyboard?.dictating = true
    showVoiceStatus(getString(R.string.voice_preparing))
    if (!startListening()) {
        endDictation()
        showVoiceStatus(getString(R.string.voice_unavailable), 3000)
        // Telefon nema zadnou sluzbu rozpoznavani: nabidne se nastaveni, kde se zapina / stahuje.
        if (voiceBackends().isEmpty()) handler.postDelayed(openSettingsLater, 1200)
    }
}

/** Podrzeni mikrofonu: jednorazove nadiktovani spoustece noveho povelu, pak vyber, co udela. */
internal fun KeyboardService.handleVoiceLearn() {
    if (dictating || searchMode || passwordField || !settings.voiceInput) return
    learningPhrase = true
    onVoiceStart()
    if (!dictating) {
        learningPhrase = false
        return
    }
    voiceSession = false // jedna promluva, zadne Play / pauza
    learnTip?.visibility = View.VISIBLE
}

internal fun KeyboardService.handleCommandSaved(ok: Boolean) {
    showKeyboard()
    showVoiceStatus(getString(if (ok) R.string.voice_learn_saved else R.string.voice_command_save_failed), 1800)
}

internal fun KeyboardService.handleVoiceStop() {
    voiceSession = false
    if (!dictating) return
    if (voicePaused) {
        // Poslech nebezi, neni na co cekat: rovnou ukoncit.
        endDictation()
        voiceStatus = false
        updateShift()
        scheduleSuggestions()
        return
    }
    try {
        recognizer?.stopListening()
        offlineVoice?.stop()
    } catch (_: Throwable) {
        cancelDictation()
        return
    }
    showVoiceStatus(getString(R.string.voice_processing))
    // Kdyby sluzba neodpovedela, nenechat klavesnici viset v rezimu diktovani. Prepis modelem v telefonu trva dele.
    handler.removeCallbacks(voiceTimeout)
    handler.postDelayed(voiceTimeout, if (settings.voiceEngine == "offline") 180_000L else 7000L)
}

/** Velke tlacitko "Odeslat": dokonci rozpracovany prepis a pak stiskne Enter (odeslani zpravy). */
internal fun KeyboardService.handleVoiceSend() {
    if (!dictating) return
    sendAfterVoice = true
    onVoiceStop()
}

/** Klepnuti na Play: znovu spusti poslech ve stejne relaci. */
internal fun KeyboardService.handleVoiceResume() {
    if (!dictating || !voicePaused) return
    voicePaused = false
    keyboard?.voicePaused = false
    continueSession()
}

/**
 * Tlacitko smazani na obrazovce diktovani: je-li videt prubezny prepis, zahodi ho a poslech
 * zacne znovu; jinak smaze posledni slovo pred kurzorem.
 */
internal fun KeyboardService.handleVoiceDelete() {
    if (!dictating) return
    onPressFeedback(keyboardBackspaceKey)
    val ic = currentInputConnection ?: return
    if (dictationText.isNotBlank()) {
        try {
            recognizer?.cancel()
            offlineVoice?.cancel()
        } catch (_: Throwable) {
            // ignorovat
        }
        ic.setComposingText("", 1)
        ic.finishComposingText()
        continueSession()
        return
    }
    lastSwipe = null
    deleteWordBeforeCursor(ic)
    autoSpace = false
    refreshDictationContext(ic)
}

internal fun KeyboardService.buildRecognitionListener(): RecognitionListener = object : RecognitionListener {
    override fun onReadyForSpeech(params: Bundle?) {
        if (dictating) showVoiceStatus(getString(R.string.voice_listening))
    }

    override fun onBeginningOfSpeech() {}

    override fun onRmsChanged(rmsdB: Float) {
        // Hlasitost (cca -2 az 10 dB) -> 0..1; ridi velikost mikrofonu na klavesnici.
        keyboard?.voiceLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
    }

    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onPartialResults(partialResults: Bundle?) {
        if (!dictating || voicePaused) return
        val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
        if (text.isBlank()) return
        dictationText = text
        if (learningPhrase) {
            showVoiceStatus(text) // spoustec povelu se do textu nevklada
            return
        }
        currentInputConnection?.setComposingText(dictated(text), 1)
    }

    override fun onResults(results: Bundle?) {
        if (!dictating || voicePaused) return
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            ?.takeIf { it.isNotBlank() } ?: dictationText
        val ic = currentInputConnection
        busyRetried = false
        if (learningPhrase) {
            finishLearn(text)
            return
        }
        if (text.isBlank() || ic == null) {
            ic?.finishComposingText()
            if (voiceSession && ic != null) {
                pauseSession()
                return
            }
            voiceSession = false
            endDictation()
            showVoiceStatus(getString(R.string.voice_nothing), 1500)
            return
        }
        voicePrefs.edit().putInt("backend", backendIndex).apply() // tahle sluzba funguje
        if (commitDictation(ic, text)) voiceSession = false
        if (voiceSession) {
            pauseSession()
            return
        }
        endDictation()
        voiceStatus = false
        updateShift()
        scheduleSuggestions()
    }

    override fun onError(error: Int) {
        if (!dictating || voicePaused) return
        if (learningPhrase) {
            if (dictationText.isNotBlank()) {
                finishLearn(dictationText)
                return
            }
            learningPhrase = false
        }
        val ic = currentInputConnection
        if (dictationText.isNotBlank() && ic != null) {
            // Castecny prepis nezahazovat.
            if (commitDictation(ic, dictationText)) voiceSession = false
            if (voiceSession) {
                pauseSession()
                return
            }
            endDictation()
            voiceStatus = false
            updateShift()
            scheduleSuggestions()
            return
        }
        val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        if (quiet && voiceSession) {
            ic?.finishComposingText()
            pauseSession()
            return
        }
        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && voiceSession && !busyRetried) {
            busyRetried = true
            handler.postDelayed({ if (dictating && voiceSession && !voicePaused) continueSession() }, 300)
            return
        }
        val permission = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
        val backends = voiceBackends().size
        backendAttempts++
        if (!quiet && !permission && backendAttempts < backends) {
            // Tahle sluzba nefunguje (napr. nema cestinu): zkusit dalsi.
            backendIndex = (backendIndex + 1) % backends
            if (voiceSession) {
                showVoiceStatus(getString(R.string.voice_preparing))
                if (startListening()) return
            } else {
                ic?.finishComposingText()
                endDictation(allowSend = false)
                showVoiceStatus(getString(R.string.voice_retry), 3000)
                return
            }
        }
        voiceSession = false
        ic?.finishComposingText()
        // Po chybe se nic samo neodesle (posledni veta by chybela).
        endDictation(allowSend = quiet)
        if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
            // Chybi offline model jazyka: zkusi se stahnout, nebo se otevre nastaveni telefonu.
            showVoiceStatus(voiceErrorText(error), 2500)
            offerSpeechModel()
            return
        }
        showVoiceStatus(voiceErrorText(error), 3500)
    }
}
