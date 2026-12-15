package com.luiscoronel.morgana.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.luiscoronel.morgana.core.pipeline.SpeechResult
import com.luiscoronel.morgana.core.pipeline.SpeechToText
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * [SpeechToText] con el [SpeechRecognizer] de Android: usa el reconocedor por defecto del teléfono
 * (puede usar red), en es-AR y, si ese idioma no está, en es-ES.
 *
 * Crea un reconocedor por escucha y lo destruye al terminar (también si se cancela): así un
 * reconocedor trabado no arrastra el error a la escucha siguiente. Todo corre en el hilo principal,
 * como exige [SpeechRecognizer].
 *
 * Loguea en Info los tiempos de cada etapa (NF1). El texto reconocido solo se loguea con [logText]
 * (builds debuggable); si no, solo su largo (NF4).
 */
class AndroidSpeechToText(
    private val context: Context,
    private val logText: Boolean,
) : SpeechToText {
    private var availabilityLogged = false

    override suspend fun listen(): SpeechResult =
        withContext(Dispatchers.Main) {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                return@withContext SpeechResult.Failed("no hay reconocedor de voz")
            }
            logAvailabilityOnce()
            for ((index, language) in LANGUAGES.withIndex()) {
                val outcome =
                    withTimeoutOrNull(LISTEN_TIMEOUT_MS) { listenOnce(language) }
                        ?: return@withContext SpeechResult.Failed("sin respuesta en $LISTEN_TIMEOUT_MS ms")
                if (outcome is Outcome.Done) return@withContext outcome.result
                val code = (outcome as Outcome.LanguageError).code
                if (index == LANGUAGES.lastIndex) return@withContext SpeechResult.Failed(speechErrorName(code))
                Log.i(TAG, "STT: $language no disponible (${speechErrorName(code)}), pruebo el siguiente")
            }
            error("LANGUAGES no puede estar vacío")
        }

    private fun logAvailabilityOnce() {
        if (availabilityLogged) return
        availabilityLogged = true
        Log.i(TAG, "STT: reconocimiento en el teléfono disponible=${SpeechRecognizer.isOnDeviceRecognitionAvailable(context)}")
    }

    private sealed interface Outcome {
        data class Done(
            val result: SpeechResult,
        ) : Outcome

        data class LanguageError(
            val code: Int,
        ) : Outcome
    }

    private suspend fun listenOnce(language: String): Outcome {
        val startedAt = TimeSource.Monotonic.markNow()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        try {
            return suspendCancellableCoroutine { continuation ->
                recognizer.setRecognitionListener(Listener(continuation, startedAt))
                recognizer.startListening(recognizeIntent(language))
            }
        } finally {
            // Corre en el hilo principal también si se canceló (pausa): suelta el micrófono.
            recognizer.destroy()
        }
    }

    private fun recognizeIntent(language: String): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)

    /** Los callbacks llegan en el hilo principal: no hace falta sincronizar. */
    private inner class Listener(
        private val continuation: CancellableContinuation<Outcome>,
        private val startedAt: TimeMark,
    ) : RecognitionListener {
        private var endOfSpeechAt: TimeMark? = null

        private fun elapsed() = startedAt.elapsedNow().inWholeMilliseconds

        private fun finish(outcome: Outcome) {
            // Algunos reconocedores llaman onError después de onResults: solo vale el primero.
            if (continuation.isActive) continuation.resume(outcome)
        }

        override fun onReadyForSpeech(params: Bundle?) {
            Log.i(TAG, "STT: listo para escuchar a ${elapsed()} ms")
        }

        override fun onBeginningOfSpeech() {
            Log.i(TAG, "STT: empezó a hablar a ${elapsed()} ms")
        }

        override fun onEndOfSpeech() {
            endOfSpeechAt = TimeSource.Monotonic.markNow()
            Log.i(TAG, "STT: terminó de hablar a ${elapsed()} ms")
        }

        override fun onResults(results: Bundle?) {
            val text =
                results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
            val afterSpeech = endOfSpeechAt?.elapsedNow()?.inWholeMilliseconds
            val logged = if (logText) "\"$text\"" else "${text.length} caracteres"
            Log.i(TAG, "STT: resultado a ${elapsed()} ms ($afterSpeech ms después de terminar de hablar): $logged")
            finish(Outcome.Done(if (text.isEmpty()) SpeechResult.NoSpeech else SpeechResult.Heard(text)))
        }

        override fun onError(error: Int) {
            Log.i(TAG, "STT: error ${speechErrorName(error)} a ${elapsed()} ms")
            finish(if (isLanguageError(error)) Outcome.LanguageError(error) else Outcome.Done(speechResultForError(error)))
        }

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onPartialResults(partialResults: Bundle?) = Unit

        override fun onEvent(
            eventType: Int,
            params: Bundle?,
        ) = Unit
    }

    private companion object {
        const val TAG = "Morgana"

        /** Red de seguridad por si el reconocedor nunca llama a onResults ni a onError. */
        const val LISTEN_TIMEOUT_MS = 15_000L
        val LANGUAGES = listOf("es-AR", "es-ES")
    }
}
