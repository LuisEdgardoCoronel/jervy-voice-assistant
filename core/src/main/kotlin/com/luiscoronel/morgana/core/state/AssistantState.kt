package com.luiscoronel.morgana.core.state

/** Fase de Morgana. Entre paréntesis, el nombre en la spec (Arquitectura → Máquina de estados). */
enum class Phase {
    /** (PREPARANDO) Espera la voz y el modelo de la palabra clave. */
    PREPARING,

    /** (SALUDANDO) Saludo de la activación, una sola vez por activación. */
    GREETING,

    /** (ESPERANDO_PALABRA) El detector escucha la palabra clave. */
    WAITING_FOR_WAKE_WORD,

    /** (ESCUCHANDO_ORDEN) El reconocedor escucha la orden. */
    LISTENING_FOR_COMMAND,

    /** (PROCESANDO) Se interpreta la orden y se ejecuta la acción. */
    PROCESSING,

    /** (HABLANDO) Morgana responde. El micrófono nunca escucha mientras habla. */
    SPEAKING,

    /** (PAUSADO) Micrófono liberado hasta que se reanude. */
    PAUSED,
}

/**
 * Estado completo: la [phase] y lo que hace falta para decidir a dónde se vuelve.
 *
 * @property prepared la voz y el modelo ya están listos (Reanudar no vuelve a PREPARING).
 * @property greetingPending el saludo todavía no empezó en esta activación.
 * @property attempt intento de la orden en curso: 1, o 2 en el reintento del R9; 0 fuera de una orden.
 * @property listenAgain en SPEAKING: al terminar de hablar se vuelve a escuchar la orden (R9).
 */
data class AssistantState(
    val phase: Phase,
    val prepared: Boolean,
    val greetingPending: Boolean,
    val attempt: Int,
    val listenAgain: Boolean,
) {
    companion object {
        /** Al activar: preparando, sin saludar. */
        val INITIAL =
            AssistantState(
                phase = Phase.PREPARING,
                prepared = false,
                greetingPending = true,
                attempt = 0,
                listenAgain = false,
            )
    }
}

/** Lo que le pasa a Morgana. Cada uno vale solo en algunas fases (ver [AssistantStateMachine]). */
sealed interface AssistantEvent {
    /** La voz y el modelo quedaron listos. */
    data object Prepared : AssistantEvent

    /** Terminó el saludo (o falló: el micrófono se abre igual). */
    data object GreetingDone : AssistantEvent

    data object WakeWordDetected : AssistantEvent

    /** Terminó la escucha de la orden, con cualquier resultado (texto, nada o error). */
    data object ListeningDone : AssistantEvent

    /** La orden se entendió: la respuesta cierra la interacción. */
    data object CommandUnderstood : AssistantEvent

    /** La orden no se entendió, no se escuchó nada o falló el reconocedor (R9). */
    data object CommandNotUnderstood : AssistantEvent

    /** La orden no se puede atender y reintentar no sirve (sin red, R9): responde y vuelve a esperar la palabra clave. */
    data object CommandFailed : AssistantEvent

    /** Terminó de hablar (o falló el TTS). */
    data object SpeechDone : AssistantEvent

    data object Pause : AssistantEvent

    data object Resume : AssistantEvent
}

/** Resultado de aplicar un evento. */
sealed interface Transition {
    val state: AssistantState

    data class Accepted(
        override val state: AssistantState,
    ) : Transition

    /** El evento no corresponde a la fase: el estado no cambia y quien lo usa lo avisa en el log. */
    data class Rejected(
        override val state: AssistantState,
        val event: AssistantEvent,
    ) : Transition
}
