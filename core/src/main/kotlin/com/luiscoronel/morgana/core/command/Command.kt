package com.luiscoronel.morgana.core.command

/** Orden reconocida en lo que dijo el usuario después de la palabra clave. */
sealed interface Command {
    /** "Pausa": libera el micrófono hasta que se reanude (R3). */
    data object Pause : Command

    /** "Es todo por hoy": despedida y cierre del servicio (R3). */
    data object Stop : Command

    /** No es una orden que Morgana conozca (R9). */
    data object Unknown : Command
}
