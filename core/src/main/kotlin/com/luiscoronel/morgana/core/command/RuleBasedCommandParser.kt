package com.luiscoronel.morgana.core.command

import com.luiscoronel.morgana.core.text.TextNormalizer

/**
 * [CommandParser] por reglas (v1), sin red.
 *
 * Normaliza el texto ([TextNormalizer]), saca "morgana" y muletillas del principio y muletillas del
 * final, y compara **la frase completa** con las de cada comando. No busca si la contiene: así
 * "mandale a mamá que diga pausa" no pausa (NF5) y "no es todo por hoy" no cierra. Una variante
 * nueva se suma a la lista y al corpus (`core/src/test/resources/frases.txt`).
 *
 * "Pausa" sola es siempre la pausa de Morgana; la música se nombra ("pausá la música", R8).
 */
class RuleBasedCommandParser : CommandParser {
    override suspend fun parse(text: String): Command {
        val phrase = stripFillers(TextNormalizer.words(text)).joinToString(" ")
        return when (phrase) {
            in PAUSE_PHRASES -> Command.Pause
            in STOP_PHRASES -> Command.Stop
            else -> Command.Unknown
        }
    }

    private fun stripFillers(words: List<String>): List<String> {
        var rest = words
        while (true) {
            val leading = (FILLERS + listOf(WAKE_WORD)).firstOrNull { rest.startsWith(it) }
            val trailing = FILLERS.firstOrNull { rest.endsWith(it) }
            rest =
                when {
                    leading != null -> rest.drop(leading.size)
                    trailing != null -> rest.dropLast(trailing.size)
                    else -> return rest
                }
        }
    }

    private fun List<String>.startsWith(prefix: List<String>) = size >= prefix.size && subList(0, prefix.size) == prefix

    private fun List<String>.endsWith(suffix: List<String>) = size >= suffix.size && subList(size - suffix.size, size) == suffix

    private companion object {
        val WAKE_WORD = listOf("morgana")

        /** Muletillas que se sacan del principio y del final (ya normalizadas). */
        val FILLERS =
            listOf("che", "bueno", "listo", "dale", "eh", "por favor", "porfa", "gracias", "a ver", "ya")
                .map { it.split(' ') }

        /** Frases completas, normalizadas (sin tildes): "hacé" → "hace", "dejá" → "deja". */
        val PAUSE_PHRASES = setOf("pausa", "pausate", "hace una pausa", "deja de escuchar")

        val STOP_PHRASES =
            setOf(
                "es todo por hoy",
                "eso es todo por hoy",
                "por hoy es todo",
                "es todo",
                "terminamos por hoy",
                "apagate",
                "corta",
            )
    }
}
