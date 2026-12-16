package com.luiscoronel.morgana.core.assistant

/**
 * Atiende una orden reconocida: interpreta el texto, ejecuta la acción y dice qué responder.
 * En la etapa 2 lo implementan el parser y las acciones (2.4).
 */
fun interface CommandHandler {
    suspend fun handle(text: String): Outcome
}

/** Resultado de atender una orden. Sealed para poder sumar casos (pausar o cerrar después de hablar, 2.4). */
sealed interface Outcome {
    /** Se entendió: Morgana dice [reply] y vuelve a esperar la palabra clave. */
    data class Understood(
        val reply: String,
    ) : Outcome

    /** No se entendió: sigue el camino del R9 (pide repetir una vez). */
    data object NotUnderstood : Outcome
}
