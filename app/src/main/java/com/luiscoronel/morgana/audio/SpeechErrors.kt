package com.luiscoronel.morgana.audio

import android.speech.SpeechRecognizer
import com.luiscoronel.morgana.core.pipeline.SpeechResult

/**
 * Traduce un error de [SpeechRecognizer] a [SpeechResult]: silencio o nada reconocido es
 * [SpeechResult.NoSpeech]; sin red (sin conexión o sin respuesta de la red), [SpeechResult.NoConnection].
 */
fun speechResultForError(code: Int): SpeechResult =
    when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechResult.NoSpeech
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> SpeechResult.NoConnection
        else -> SpeechResult.Failed(speechErrorName(code))
    }

/** El idioma pedido no está: se reintenta con el siguiente (es-AR → es-ES). */
fun isLanguageError(code: Int): Boolean =
    code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

/** Nombre legible para los logs. Los códigos de APIs posteriores a la 31 salen como número. */
fun speechErrorName(code: Int): String =
    when (code) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "NETWORK_TIMEOUT"
        SpeechRecognizer.ERROR_NETWORK -> "NETWORK"
        SpeechRecognizer.ERROR_AUDIO -> "AUDIO"
        SpeechRecognizer.ERROR_SERVER -> "SERVER"
        SpeechRecognizer.ERROR_CLIENT -> "CLIENT"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT"
        SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "RECOGNIZER_BUSY"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "INSUFFICIENT_PERMISSIONS"
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "TOO_MANY_REQUESTS"
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "SERVER_DISCONNECTED"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "LANGUAGE_NOT_SUPPORTED"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "LANGUAGE_UNAVAILABLE"
        else -> "ERROR_$code"
    }
