package com.luiscoronel.morgana.core.pipeline

/** Señal sonora corta al detectar la palabra clave (R2). */
fun interface Beeper {
    /** Suena el beep y vuelve cuando terminó, para que no se superponga con la voz ni con la escucha. */
    suspend fun beep()
}
