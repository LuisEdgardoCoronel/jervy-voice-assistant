package com.luiscoronel.morgana.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {
    @Test
    fun `pasa a minusculas y saca tildes y signos`() {
        assertEquals("pausa morgana", TextNormalizer.normalize("¿Pausá, Morgana?"))
        assertEquals("llama a mi mama", TextNormalizer.normalize("Llama a mi mamá."))
    }

    @Test
    fun `conserva la enie y saca la dieresis`() {
        assertEquals("mañana", TextNormalizer.normalize("Mañana"))
        assertEquals("pinguino", TextNormalizer.normalize("pingüino"))
    }

    @Test
    fun `deja un solo espacio entre palabras`() {
        assertEquals("es todo por hoy", TextNormalizer.normalize("  Es   todo,  por hoy!! "))
    }

    @Test
    fun `texto vacio o solo signos queda vacio`() {
        assertEquals("", TextNormalizer.normalize(""))
        assertEquals("", TextNormalizer.normalize(" ¿?¡! "))
        assertEquals(emptyList<String>(), TextNormalizer.words("..."))
    }

    @Test
    fun `separa en palabras`() {
        assertEquals(listOf("che", "pausa"), TextNormalizer.words("Che, pausa."))
    }
}
