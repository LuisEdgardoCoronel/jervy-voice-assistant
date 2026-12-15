package com.luiscoronel.morgana.audio

import android.speech.SpeechRecognizer
import com.luiscoronel.morgana.core.pipeline.SpeechResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechErrorsTest {
    @Test
    fun `silencio y nada reconocido son NoSpeech`() {
        assertEquals(SpeechResult.NoSpeech, speechResultForError(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(SpeechResult.NoSpeech, speechResultForError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }

    @Test
    fun `los demas errores son Failed con su nombre`() {
        assertEquals(SpeechResult.Failed("NETWORK"), speechResultForError(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(
            SpeechResult.Failed("RECOGNIZER_BUSY"),
            speechResultForError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY),
        )
    }

    @Test
    fun `un codigo desconocido sale como numero`() {
        assertEquals(SpeechResult.Failed("ERROR_99"), speechResultForError(99))
    }

    @Test
    fun `los errores de idioma se reconocen`() {
        assertTrue(isLanguageError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED))
        assertTrue(isLanguageError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
        assertFalse(isLanguageError(SpeechRecognizer.ERROR_NETWORK))
    }
}
