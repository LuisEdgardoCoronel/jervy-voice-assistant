package com.luiscoronel.morgana.core.assistant

import com.luiscoronel.morgana.core.assistant.FakeTexts.ASK_AGAIN
import com.luiscoronel.morgana.core.assistant.FakeTexts.GAVE_UP
import com.luiscoronel.morgana.core.assistant.FakeTexts.GREETING
import com.luiscoronel.morgana.core.assistant.FakeTexts.NO_CONNECTION
import com.luiscoronel.morgana.core.pipeline.SpeechResult
import com.luiscoronel.morgana.core.state.Phase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

// advanceUntilIdle() y runCurrent() son API experimental de kotlinx-coroutines-test.
@OptIn(ExperimentalCoroutinesApi::class)
class AssistantTest {
    private val audio = Audio()
    private val detector = FakeDetector(audio)
    private val stt = FakeSpeechToText(audio)
    private val speaker = FakeSpeaker(audio)
    private val beeper = FakeBeeper(audio)
    private val log = FakeLogger()
    private val stages = Stages(detector, stt, speaker, beeper)

    private fun assistant(prepare: suspend () -> Stages = { stages }) =
        Assistant(prepare, FakeHandler, FakeTexts, log, detectionContext = EmptyCoroutineContext)

    private val running = mutableListOf<Job>()

    /**
     * runTest que al final cancela los `run()` lanzados. No se usa backgroundScope: advanceUntilIdle()
     * no espera su trabajo (kotlinx-coroutines-test 1.7+).
     */
    private fun assistantTest(body: suspend TestScope.() -> Unit) =
        runTest {
            try {
                body()
            } finally {
                running.forEach { it.cancel() }
            }
        }

    /** Arranca [assistant] (se cancela al terminar el test) y lo deja esperando la palabra clave. */
    private fun TestScope.started(assistant: Assistant = assistant()): Assistant {
        running += launch { assistant.run() }
        advanceUntilIdle()
        return assistant
    }

    private fun TestScope.command(result: SpeechResult) {
        detector.say()
        advanceUntilIdle()
        stt.hears(result)
        advanceUntilIdle()
    }

    /** Ningún test puede hablar con un micrófono abierto ni abrir el reconocedor antes de tiempo. */
    @After
    fun checkAudioRules() {
        assertEquals(emptyList<String>(), audio.violations)
    }

    // --- Camino normal ---------------------------------------------------------------------------

    @Test
    fun `saluda y espera la palabra clave`() =
        assistantTest {
            val assistant = started()
            assertEquals(listOf(GREETING), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertTrue(audio.detectorOpen)
        }

    @Test
    fun `una orden entendida responde y vuelve a esperar la palabra clave`() =
        assistantTest {
            val assistant = started()
            detector.say()
            advanceUntilIdle()
            assertEquals(Phase.LISTENING_FOR_COMMAND, assistant.state.value.phase)
            assertEquals(1, beeper.beeps)
            assertTrue(audio.sttOpen)
            stt.hears(SpeechResult.Heard("qué hora es"))
            advanceUntilIdle()
            assertEquals(listOf(GREETING, "Entendí: qué hora es"), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertEquals(2, detector.opened)
        }

    @Test
    fun `loguea cada transicion`() =
        assistantTest {
            started()
            assertTrue(log.infos.contains("Estado: PREPARING → GREETING (Prepared)"))
            assertTrue(log.infos.contains("Estado: GREETING → WAITING_FOR_WAKE_WORD (GreetingDone)"))
        }

    // --- R9 --------------------------------------------------------------------------------------

    @Test
    fun `si no escucha nada pide repetir y despues se rinde`() =
        assistantTest {
            val assistant = started()
            command(SpeechResult.NoSpeech)
            assertEquals(Phase.LISTENING_FOR_COMMAND, assistant.state.value.phase)
            stt.hears(SpeechResult.NoSpeech)
            advanceUntilIdle()
            assertEquals(listOf(GREETING, ASK_AGAIN, GAVE_UP), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertEquals(2, stt.opened)
        }

    @Test
    fun `si en el reintento entiende, responde`() =
        assistantTest {
            started()
            command(SpeechResult.NoSpeech)
            stt.hears(SpeechResult.Heard("pausa"))
            advanceUntilIdle()
            assertEquals(listOf(GREETING, ASK_AGAIN, "Entendí: pausa"), speaker.spoken)
        }

    @Test
    fun `una orden que no entiende y un fallo del reconocedor siguen el R9`() =
        assistantTest {
            started()
            command(SpeechResult.Heard(FakeHandler.NOT_UNDERSTOOD))
            stt.hears(SpeechResult.Failed("RECOGNIZER_BUSY"))
            advanceUntilIdle()
            assertEquals(listOf(GREETING, ASK_AGAIN, GAVE_UP), speaker.spoken)
            assertTrue(log.warns.contains("STT falló: RECOGNIZER_BUSY"))
        }

    @Test
    fun `sin red avisa y vuelve a esperar la palabra clave, sin reintento`() =
        assistantTest {
            val assistant = started()
            command(SpeechResult.NoConnection)
            assertEquals(listOf(GREETING, NO_CONNECTION), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertEquals(1, stt.opened)
        }

    @Test
    fun `sin red en el reintento tambien avisa y vuelve a esperar`() =
        assistantTest {
            val assistant = started()
            command(SpeechResult.NoSpeech)
            stt.hears(SpeechResult.NoConnection)
            advanceUntilIdle()
            assertEquals(listOf(GREETING, ASK_AGAIN, NO_CONNECTION), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
        }

    // --- Pausa -----------------------------------------------------------------------------------

    @Test
    fun `pausar durante el saludo corta la voz y no lo repite al reanudar`() =
        assistantTest {
            val assistant = assistant()
            running += launch { assistant.run() }
            runCurrent()
            assertTrue(audio.speaking)
            assistant.pause()
            runCurrent()
            assertEquals(Phase.PAUSED, assistant.state.value.phase)
            assertFalse(audio.speaking)
            assistant.resume()
            advanceUntilIdle()
            assertEquals(listOf(GREETING), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
        }

    @Test
    fun `pausar mientras espera la palabra clave suelta el microfono`() =
        assistantTest {
            val assistant = started()
            assistant.pause()
            runCurrent()
            assertFalse(audio.detectorOpen)
            assistant.resume()
            runCurrent()
            assertTrue(audio.detectorOpen)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
        }

    @Test
    fun `pausar mientras escucha la orden suelta el reconocedor y descarta la orden`() =
        assistantTest {
            val assistant = started()
            detector.say()
            advanceUntilIdle()
            assistant.pause()
            runCurrent()
            assertFalse(audio.sttOpen)
            assistant.resume()
            advanceUntilIdle()
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertTrue(audio.detectorOpen)
        }

    @Test
    fun `pausar mientras responde corta la voz`() =
        assistantTest {
            val assistant = started()
            detector.say()
            advanceUntilIdle()
            stt.hears(SpeechResult.Heard("hola"))
            runCurrent()
            assertTrue(audio.speaking)
            assistant.pause()
            runCurrent()
            assertFalse(audio.speaking)
            assertEquals(Phase.PAUSED, assistant.state.value.phase)
        }

    @Test
    fun `si termina de preparar en pausa, saluda recien al reanudar`() =
        assistantTest {
            val ready = CompletableDeferred<Unit>()
            val assistant =
                assistant {
                    ready.await()
                    stages
                }
            running += launch { assistant.run() }
            runCurrent()
            assistant.pause()
            runCurrent()
            ready.complete(Unit)
            advanceUntilIdle()
            assertEquals(Phase.PAUSED, assistant.state.value.phase)
            assertTrue(assistant.state.value.prepared)
            assertEquals(emptyList<String>(), speaker.spoken)
            assertEquals(0, detector.opened)
            assistant.resume()
            advanceUntilIdle()
            assertEquals(listOf(GREETING), speaker.spoken)
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
        }

    @Test
    fun `al reanudar espera que se suelte el microfono y descarta el evento viejo sin aviso`() =
        assistantTest {
            val late = CompletableDeferred<SpeechResult>()
            stt.stubborn = late
            val assistant = started()
            detector.say()
            advanceUntilIdle()
            assistant.pause()
            assistant.resume()
            advanceUntilIdle()
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            // El detector espera a que la escucha cancelada suelte el micrófono.
            assertTrue(audio.sttOpen)
            assertFalse(audio.detectorOpen)
            // La escucha cancelada termina recién ahora: su ListeningDone es de una tanda vieja.
            late.complete(SpeechResult.Heard("pausa"))
            advanceUntilIdle()
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertTrue(audio.detectorOpen)
            assertEquals(emptyList<String>(), log.warns)
            assertEquals(listOf(GREETING), speaker.spoken)
        }

    // --- Errores y eventos fuera de lugar --------------------------------------------------------

    @Test
    fun `un TTS que falla no corta el bucle`() =
        assistantTest {
            speaker.fails = true
            val assistant = started()
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertTrue(log.warns.contains("No se pudo decir el saludo"))
            command(SpeechResult.Heard("hola"))
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
        }

    @Test
    fun `si falla el detector, run falla con ese error`() =
        assistantTest {
            detector.failWith = IllegalStateException("sin micrófono")
            val assistant = assistant()
            val failure = async { runCatching { assistant.run() }.exceptionOrNull() }
            advanceUntilIdle()
            assertEquals("sin micrófono", failure.await()?.message)
        }

    @Test
    fun `si falla la preparacion, run falla con ese error`() =
        assistantTest {
            val assistant = assistant { throw IllegalStateException("sin modelo") }
            val failure = async { runCatching { assistant.run() }.exceptionOrNull() }
            advanceUntilIdle()
            assertEquals("sin modelo", failure.await()?.message)
            assertEquals(emptyList<String>(), speaker.spoken)
        }

    @Test
    fun `reanudar sin pausa se ignora con aviso`() =
        assistantTest {
            val assistant = started()
            assistant.resume()
            runCurrent()
            assertEquals(Phase.WAITING_FOR_WAKE_WORD, assistant.state.value.phase)
            assertEquals(listOf("Evento Resume ignorado en WAITING_FOR_WAKE_WORD"), log.warns)
        }
}
