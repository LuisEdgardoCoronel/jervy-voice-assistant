package com.luiscoronel.morgana.core.state

import com.luiscoronel.morgana.core.state.AssistantEvent.CommandFailed
import com.luiscoronel.morgana.core.state.AssistantEvent.CommandNotUnderstood
import com.luiscoronel.morgana.core.state.AssistantEvent.CommandUnderstood
import com.luiscoronel.morgana.core.state.AssistantEvent.GreetingDone
import com.luiscoronel.morgana.core.state.AssistantEvent.ListeningDone
import com.luiscoronel.morgana.core.state.AssistantEvent.Pause
import com.luiscoronel.morgana.core.state.AssistantEvent.Prepared
import com.luiscoronel.morgana.core.state.AssistantEvent.Resume
import com.luiscoronel.morgana.core.state.AssistantEvent.SpeechDone
import com.luiscoronel.morgana.core.state.AssistantEvent.WakeWordDetected
import com.luiscoronel.morgana.core.state.Phase.GREETING
import com.luiscoronel.morgana.core.state.Phase.LISTENING_FOR_COMMAND
import com.luiscoronel.morgana.core.state.Phase.PAUSED
import com.luiscoronel.morgana.core.state.Phase.PREPARING
import com.luiscoronel.morgana.core.state.Phase.PROCESSING
import com.luiscoronel.morgana.core.state.Phase.SPEAKING
import com.luiscoronel.morgana.core.state.Phase.WAITING_FOR_WAKE_WORD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantStateMachineTest {
    /** Aplica los eventos en orden desde [from]; todos tienen que ser aceptados. */
    private fun run(
        vararg events: AssistantEvent,
        from: AssistantState = AssistantState.INITIAL,
    ): AssistantState =
        events.fold(from) { state, event ->
            when (val transition = AssistantStateMachine.next(state, event)) {
                is Transition.Accepted -> transition.state
                is Transition.Rejected -> throw AssertionError("$event rechazado en ${state.phase}")
            }
        }

    private fun assertRejected(
        state: AssistantState,
        event: AssistantEvent,
    ) {
        val transition = AssistantStateMachine.next(state, event)
        assertEquals("$event en ${state.phase}", Transition.Rejected(state, event), transition)
    }

    private val waiting = run(Prepared, GreetingDone)

    // --- Camino normal -------------------------------------------------------------------------

    @Test
    fun `arranca preparando y sin saludar`() {
        assertEquals(PREPARING, AssistantState.INITIAL.phase)
        assertTrue(AssistantState.INITIAL.greetingPending)
        assertFalse(AssistantState.INITIAL.prepared)
    }

    @Test
    fun `al prepararse saluda y despues espera la palabra clave`() {
        val greeting = run(Prepared)
        assertEquals(GREETING, greeting.phase)
        assertTrue(greeting.prepared)
        assertFalse(greeting.greetingPending)
        assertEquals(WAITING_FOR_WAKE_WORD, run(GreetingDone, from = greeting).phase)
    }

    @Test
    fun `una orden entendida recorre el pipeline y vuelve a esperar la palabra clave`() {
        val listening = run(WakeWordDetected, from = waiting)
        assertEquals(LISTENING_FOR_COMMAND, listening.phase)
        assertEquals(1, listening.attempt)
        assertEquals(PROCESSING, run(ListeningDone, from = listening).phase)
        val speaking = run(ListeningDone, CommandUnderstood, from = listening)
        assertEquals(SPEAKING, speaking.phase)
        assertFalse(speaking.listenAgain)
        val back = run(SpeechDone, from = speaking)
        assertEquals(WAITING_FOR_WAKE_WORD, back.phase)
        assertEquals(0, back.attempt)
    }

    // --- R9: un reintento ------------------------------------------------------------------------

    @Test
    fun `si no entiende, despues de hablar vuelve a escuchar la orden`() {
        val speaking = run(WakeWordDetected, ListeningDone, CommandNotUnderstood, from = waiting)
        assertEquals(SPEAKING, speaking.phase)
        assertTrue(speaking.listenAgain)
        val retry = run(SpeechDone, from = speaking)
        assertEquals(LISTENING_FOR_COMMAND, retry.phase)
        assertEquals(2, retry.attempt)
        assertFalse(retry.listenAgain)
    }

    @Test
    fun `si falla de nuevo en el reintento, vuelve a esperar la palabra clave`() {
        val speaking =
            run(
                WakeWordDetected,
                ListeningDone,
                CommandNotUnderstood,
                SpeechDone,
                ListeningDone,
                CommandNotUnderstood,
                from = waiting,
            )
        assertEquals(SPEAKING, speaking.phase)
        assertFalse(speaking.listenAgain)
        val back = run(SpeechDone, from = speaking)
        assertEquals(WAITING_FOR_WAKE_WORD, back.phase)
        assertEquals(0, back.attempt)
    }

    @Test
    fun `si en el reintento entiende, vuelve a esperar la palabra clave`() {
        val back =
            run(
                WakeWordDetected,
                ListeningDone,
                CommandNotUnderstood,
                SpeechDone,
                ListeningDone,
                CommandUnderstood,
                SpeechDone,
                from = waiting,
            )
        assertEquals(WAITING_FOR_WAKE_WORD, back.phase)
    }

    @Test
    fun `sin red no hay reintento, ni en el primer intento ni en el reintento`() {
        val first = run(WakeWordDetected, ListeningDone, CommandFailed, from = waiting)
        assertEquals(SPEAKING, first.phase)
        assertFalse(first.listenAgain)
        assertEquals(WAITING_FOR_WAKE_WORD, run(SpeechDone, from = first).phase)

        val onRetry =
            run(WakeWordDetected, ListeningDone, CommandNotUnderstood, SpeechDone, ListeningDone, CommandFailed, SpeechDone, from = waiting)
        assertEquals(WAITING_FOR_WAKE_WORD, onRetry.phase)
        assertEquals(0, onRetry.attempt)
    }

    @Test
    fun `cada palabra clave nueva tiene su propio reintento`() {
        val afterFailedInteraction =
            run(
                WakeWordDetected,
                ListeningDone,
                CommandNotUnderstood,
                SpeechDone,
                ListeningDone,
                CommandNotUnderstood,
                SpeechDone,
                from = waiting,
            )
        val speaking = run(WakeWordDetected, ListeningDone, CommandNotUnderstood, from = afterFailedInteraction)
        assertTrue(speaking.listenAgain)
    }

    // --- Pausa y reanudación ---------------------------------------------------------------------

    @Test
    fun `se puede pausar desde cualquier fase`() {
        val states =
            listOf(
                AssistantState.INITIAL,
                run(Prepared),
                waiting,
                run(WakeWordDetected, from = waiting),
                run(WakeWordDetected, ListeningDone, from = waiting),
                run(WakeWordDetected, ListeningDone, CommandUnderstood, from = waiting),
            )
        assertEquals(Phase.entries.toSet() - PAUSED, states.map { it.phase }.toSet())
        for (state in states) {
            val paused = run(Pause, from = state)
            assertEquals(PAUSED, paused.phase)
            assertEquals(0, paused.attempt)
            assertFalse(paused.listenAgain)
        }
    }

    @Test
    fun `pausar durante la orden descarta el reintento`() {
        val speaking = run(WakeWordDetected, ListeningDone, CommandNotUnderstood, from = waiting)
        val resumed = run(Pause, Resume, from = speaking)
        assertEquals(WAITING_FOR_WAKE_WORD, resumed.phase)
        assertEquals(0, resumed.attempt)
    }

    @Test
    fun `pausar antes de prepararse y reanudar vuelve a preparar`() {
        assertEquals(PREPARING, run(Pause, Resume).phase)
    }

    @Test
    fun `si se prepara durante la pausa, sigue en pausa y al reanudar saluda`() {
        val paused = run(Pause, Prepared)
        assertEquals(PAUSED, paused.phase)
        assertTrue(paused.prepared)
        assertEquals(GREETING, run(Resume, from = paused).phase)
    }

    @Test
    fun `pausar antes del saludo lo deja pendiente para la reanudacion`() {
        val resumed = run(Pause, Prepared, Resume)
        assertEquals(GREETING, resumed.phase)
        assertFalse(resumed.greetingPending)
    }

    @Test
    fun `pausar durante el saludo no lo repite al reanudar`() {
        assertEquals(WAITING_FOR_WAKE_WORD, run(Prepared, Pause, Resume).phase)
    }

    @Test
    fun `despues de saludar, reanudar vuelve a esperar la palabra clave`() {
        assertEquals(WAITING_FOR_WAKE_WORD, run(Pause, Resume, from = waiting).phase)
    }

    // --- Eventos que no corresponden -------------------------------------------------------------

    @Test
    fun `la palabra clave fuera de la espera se rechaza`() {
        // P. ej. "Simular detección" en pausa o mientras habla.
        assertRejected(run(Pause, from = waiting), WakeWordDetected)
        assertRejected(run(WakeWordDetected, ListeningDone, CommandUnderstood, from = waiting), WakeWordDetected)
        assertRejected(run(WakeWordDetected, from = waiting), WakeWordDetected)
    }

    @Test
    fun `pausar en pausa y reanudar sin pausa se rechazan`() {
        assertRejected(run(Pause, from = waiting), Pause)
        assertRejected(waiting, Resume)
    }

    @Test
    fun `prepararse dos veces se rechaza`() {
        assertRejected(run(Prepared), Prepared)
        assertRejected(run(Pause, Prepared), Prepared)
    }

    @Test
    fun `cada evento del pipeline solo vale en su fase`() {
        assertRejected(waiting, GreetingDone)
        assertRejected(waiting, ListeningDone)
        assertRejected(waiting, CommandUnderstood)
        assertRejected(waiting, CommandNotUnderstood)
        assertRejected(waiting, CommandFailed)
        assertRejected(waiting, SpeechDone)
        assertRejected(run(WakeWordDetected, from = waiting), CommandUnderstood)
        assertRejected(run(WakeWordDetected, ListeningDone, from = waiting), SpeechDone)
    }
}
