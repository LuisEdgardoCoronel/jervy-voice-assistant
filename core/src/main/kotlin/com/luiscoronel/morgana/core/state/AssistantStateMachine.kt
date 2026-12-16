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

/**
 * Máquina de estados de Morgana: `(estado, evento) → estado nuevo`, sin efectos. Quien la usa hace
 * lo que corresponde a la fase nueva (abrir el micrófono, hablar, …).
 *
 * ```
 * PREPARING → GREETING → WAITING_FOR_WAKE_WORD → LISTENING_FOR_COMMAND → PROCESSING → SPEAKING
 *                              ↑                          ↑                              │
 *                              └──────────────────────────┴──────────────────────────────┘
 * ```
 * - De SPEAKING vuelve a LISTENING_FOR_COMMAND solo en el reintento del R9: si la orden no se
 *   entendió y todavía no se reintentó. Si falla de nuevo, vuelve a WAITING_FOR_WAKE_WORD.
 *   [AssistantEvent.CommandFailed] (sin red) no tiene reintento: después de hablar vuelve a esperar.
 * - Pause lleva a PAUSED desde cualquier fase y descarta la orden en curso. Resume vuelve a
 *   PREPARING (si no se terminó de preparar), a GREETING (si el saludo no había empezado) o a
 *   WAITING_FOR_WAKE_WORD.
 * - El saludo se consume al empezar: pausar durante el saludo no lo repite al reanudar.
 * - Un evento que no corresponde a la fase da [Transition.Rejected] y no cambia nada.
 */
object AssistantStateMachine {
    /** Intentos de escuchar una orden: el primero y un reintento (R9). */
    const val MAX_COMMAND_ATTEMPTS = 2

    fun next(
        state: AssistantState,
        event: AssistantEvent,
    ): Transition {
        val next =
            when (event) {
                Prepared -> onPrepared(state)
                GreetingDone -> state.onlyIn(GREETING) { copy(phase = WAITING_FOR_WAKE_WORD) }
                WakeWordDetected -> state.onlyIn(WAITING_FOR_WAKE_WORD) { listening(attempt = 1) }
                ListeningDone -> state.onlyIn(LISTENING_FOR_COMMAND) { copy(phase = PROCESSING) }
                CommandUnderstood -> state.onlyIn(PROCESSING) { copy(phase = SPEAKING, listenAgain = false) }
                CommandNotUnderstood -> state.onlyIn(PROCESSING) { notUnderstood() }
                CommandFailed -> state.onlyIn(PROCESSING) { copy(phase = SPEAKING, listenAgain = false) }
                SpeechDone -> state.onlyIn(SPEAKING) { if (listenAgain) listening(attempt + 1) else waiting() }
                Pause -> state.takeIf { it.phase != PAUSED }?.copy(phase = PAUSED, attempt = 0, listenAgain = false)
                Resume -> state.onlyIn(PAUSED) { resumed() }
            }
        return if (next != null) Transition.Accepted(next) else Transition.Rejected(state, event)
    }

    private fun onPrepared(state: AssistantState): AssistantState? =
        when {
            state.phase == PREPARING -> state.copy(prepared = true).afterPreparation()

            // Se terminó de preparar durante la pausa: se anota y sigue en pausa.
            state.phase == PAUSED && !state.prepared -> state.copy(prepared = true)

            else -> null
        }

    private fun AssistantState.afterPreparation(): AssistantState =
        if (greetingPending) copy(phase = GREETING, greetingPending = false) else waiting()

    /** R9: habla y, si todavía queda el reintento, después vuelve a escuchar la orden. */
    private fun AssistantState.notUnderstood() = copy(phase = SPEAKING, listenAgain = attempt < MAX_COMMAND_ATTEMPTS)

    private fun AssistantState.resumed(): AssistantState = if (prepared) afterPreparation() else copy(phase = PREPARING)

    private fun AssistantState.listening(attempt: Int) = copy(phase = LISTENING_FOR_COMMAND, attempt = attempt, listenAgain = false)

    private fun AssistantState.waiting() = copy(phase = WAITING_FOR_WAKE_WORD, attempt = 0, listenAgain = false)

    private inline fun AssistantState.onlyIn(
        phase: Phase,
        transition: AssistantState.() -> AssistantState,
    ): AssistantState? = if (this.phase == phase) transition() else null
}
