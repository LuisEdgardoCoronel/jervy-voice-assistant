package com.luiscoronel.morgana.core.pipeline

/** Segunda etapa del pipeline: escucha la orden después de la palabra clave y la pasa a texto. */
fun interface SpeechToText {
    /**
     * Abre el micrófono, escucha una orden y vuelve cuando el reconocedor terminó. El micrófono queda
     * libre al volver y también si se cancela. El audio nunca se guarda (NF4).
     */
    suspend fun listen(): SpeechResult
}

/** Lo que dio una escucha de la orden. */
sealed interface SpeechResult {
    /** Se reconoció una frase. */
    data class Heard(
        val text: String,
    ) : SpeechResult

    /** No se dijo nada, o no se reconoció ninguna palabra. */
    data object NoSpeech : SpeechResult

    /** El reconocedor necesita red y no hay conexión: reintentar no sirve (R9). */
    data object NoConnection : SpeechResult

    /** El reconocedor falló por otra causa (sin reconocedor, ocupado, …). [reason] es para los logs. */
    data class Failed(
        val reason: String,
    ) : SpeechResult
}
