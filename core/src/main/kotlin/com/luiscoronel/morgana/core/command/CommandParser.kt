package com.luiscoronel.morgana.core.command

/**
 * Intérprete de órdenes: del texto reconocido a un [Command].
 *
 * Es `suspend` para que la v2 pueda reemplazar las reglas por un LLM (con red) sin cambiar a quien
 * lo usa. El texto es lo que dijo el usuario; nunca contenido de notificaciones (NF5).
 */
fun interface CommandParser {
    suspend fun parse(text: String): Command
}
