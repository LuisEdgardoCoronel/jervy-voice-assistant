package com.luiscoronel.morgana.core.text

import java.text.Normalizer

/**
 * Normaliza texto hablado para compararlo: minúsculas, sin tildes ni diéresis (pero con la ñ), sin
 * signos y con un solo espacio entre palabras. "¿Pausá, Morgana?" → "pausa morgana".
 */
object TextNormalizer {
    fun normalize(text: String): String {
        val plain = StringBuilder(text.length)
        for (char in text.lowercase()) {
            // Signos, comas, guiones: separan palabras.
            when {
                char == 'ñ' -> plain.append(char)
                char.isLetterOrDigit() -> plain.append(withoutMarks(char))
                else -> plain.append(' ')
            }
        }
        return plain.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun words(text: String): List<String> = normalize(text).split(' ').filter { it.isNotEmpty() }

    /** "á" → "a", "ü" → "u": descompone y saca las marcas (tildes, diéresis). */
    private fun withoutMarks(char: Char): String =
        Normalizer
            .normalize(char.toString(), Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
}
