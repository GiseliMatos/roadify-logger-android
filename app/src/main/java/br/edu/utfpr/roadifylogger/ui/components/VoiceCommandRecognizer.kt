package br.edu.utfpr.roadifylogger.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.text.Normalizer
import java.util.Locale

enum class VoiceCommand {
    START,
    STOP,
    PHOTO,
    MARK,
}

/** Listens for short Portuguese commands while voice control is armed. */
class VoiceCommandRecognizer(
    context: Context,
    private val onCommand: (VoiceCommand) -> Unit,
    private val onUnavailable: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val toneHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var toneGenerator: ToneGenerator? = null
    private var toneReleaseRunnable: Runnable? = null
    private var active = false
    private var awaitingCommandUntilMs = 0L
    private var lastCommand: VoiceCommand? = null
    private var lastCommandAtMs = 0L

    private val restartListening = Runnable { beginListening() }

    fun start() {
        if (active) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onUnavailable()
            return
        }

        active = true
        recognizer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
        } catch (exception: Exception) {
            Log.w(TAG, "Could not create speech recognizer", exception)
            active = false
            onUnavailable()
            return
        }

        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (!active) return
                val delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 500L
                scheduleRestart(delayMs)
            }

            override fun onResults(results: android.os.Bundle?) {
                if (!active) return
                val phrases = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                phrases.firstOrNull { handlePhrase(it) }
                scheduleRestart(RESTART_DELAY_MS)
            }

            override fun onPartialResults(partialResults: android.os.Bundle?) {
                if (!active) return
                val phrases = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                phrases.firstOrNull { handlePhrase(it) }
            }
            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
        })
        beginListening()
    }

    fun stop() {
        active = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun beginListening() {
        if (!active) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        try {
            recognizer?.startListening(intent)
        } catch (exception: Exception) {
            Log.w(TAG, "Could not start speech recognition", exception)
            scheduleRestart(RETRY_DELAY_MS)
        }
    }

    private fun handlePhrase(phrase: String): Boolean {
        val normalized = normalize(phrase)
        val hasKeyword = hasWord(normalized, KEYWORD)
        val hasPendingKeyword = System.currentTimeMillis() <= awaitingCommandUntilMs

        if (hasKeyword) {
            val command = detectCommand(normalized)
            if (command != null) {
                awaitingCommandUntilMs = 0L
                dispatch(command)
                return true
            } else {
                awaitingCommandUntilMs = System.currentTimeMillis() + COMMAND_WINDOW_MS
            }
        } else if (hasPendingKeyword) {
            val command = detectCommand(normalized)
            awaitingCommandUntilMs = 0L
            if (command != null) {
                dispatch(command)
                return true
            }
        }
        return false
    }

    private fun dispatch(command: VoiceCommand) {
        val now = System.currentTimeMillis()
        if (lastCommand == command && now - lastCommandAtMs < COMMAND_DEBOUNCE_MS) return
        lastCommand = command
        lastCommandAtMs = now
        playConfirmationBeep()
        onCommand(command)
    }

    private fun playConfirmationBeep() {
        runCatching {
            toneReleaseRunnable?.let { toneHandler.removeCallbacks(it) }
            toneGenerator?.release()
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            toneGenerator = generator
            generator.startTone(ToneGenerator.TONE_PROP_ACK, BEEP_DURATION_MS.toInt())
            val release = Runnable {
                if (toneGenerator === generator) {
                    generator.release()
                    toneGenerator = null
                    toneReleaseRunnable = null
                }
            }
            toneReleaseRunnable = release
            toneHandler.postDelayed(release, BEEP_RELEASE_DELAY_MS)
        }.onFailure { exception ->
            Log.w(TAG, "Could not play command confirmation beep", exception)
        }
    }

    private fun detectCommand(phrase: String): VoiceCommand? = when {
        hasWord(phrase, "parar") || hasWord(phrase, "pare") ||
            hasWord(phrase, "encerrar") || hasWord(phrase, "finalizar") -> VoiceCommand.STOP
        hasWord(phrase, "iniciar") || hasWord(phrase, "comecar") ||
            hasWord(phrase, "comeca") || hasWord(phrase, "inicia") -> VoiceCommand.START
        hasWord(phrase, "foto") || hasWord(phrase, "fotografia") || hasWord(phrase, "fotografar") ->
            VoiceCommand.PHOTO
        hasWord(phrase, "marcar") || hasWord(phrase, "marcacao") ||
            hasWord(phrase, "marcador") || hasWord(phrase, "nota") -> VoiceCommand.MARK
        else -> null
    }

    private fun scheduleRestart(delayMs: Long) {
        handler.removeCallbacks(restartListening)
        handler.postDelayed(restartListening, delayMs)
    }

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}\\s]+"), " ")

    private fun hasWord(phrase: String, word: String): Boolean =
        Regex("(?:^|\\s)${Regex.escape(word)}(?:$|\\s)").containsMatchIn(phrase)

    private companion object {
        const val TAG = "VoiceCommandRecognizer"
        const val KEYWORD = "rota"
        const val COMMAND_WINDOW_MS = 5000L
        const val COMMAND_DEBOUNCE_MS = 1500L
        const val RESTART_DELAY_MS = 250L
        const val RETRY_DELAY_MS = 1000L
        const val BEEP_DURATION_MS = 110L
        const val BEEP_RELEASE_DELAY_MS = 250L
    }
}
