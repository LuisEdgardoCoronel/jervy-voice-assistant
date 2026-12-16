package com.luiscoronel.morgana.core.assistant

/** Lo que dice Morgana fuera de las respuestas a las órdenes. La app los saca de `strings.xml`. */
interface AssistantTexts {
    /** Saludo de la activación (R1), según la hora. */
    fun greeting(): String

    /** R9, primer fallo: "No entendí, ¿podés repetir?". */
    fun askAgain(): String

    /** R9, segundo fallo: "No te entendí". */
    fun gaveUp(): String

    /** R9, sin red: "No tengo conexión". */
    fun noConnection(): String
}
