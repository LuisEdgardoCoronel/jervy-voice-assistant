package com.luiscoronel.morgana.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoskResultParserTest {
    @Test
    fun `lee el resultado parcial con el formato de Vosk`() {
        assertEquals("morgana", VoskResultParser.text("{\n  \"partial\" : \"morgana\"\n}"))
    }

    @Test
    fun `lee el resultado final`() {
        assertEquals("[unk] morena", VoskResultParser.text("{\n  \"text\" : \"[unk] morena\"\n}"))
    }

    @Test
    fun `sin texto o con JSON inesperado devuelve vacio`() {
        assertEquals("", VoskResultParser.text("{\n  \"partial\" : \"\"\n}"))
        assertEquals("", VoskResultParser.text("{}"))
        assertEquals("", VoskResultParser.text(""))
    }

    @Test
    fun `encuentra la palabra clave de una palabra`() {
        assertEquals("morgana", VoskResultParser.findKeyword("morgana", KEYWORDS))
        assertEquals("morgana", VoskResultParser.findKeyword("[unk] morgana", KEYWORDS))
    }

    @Test
    fun `encuentra la palabra clave de dos palabras, tambien entre unk`() {
        assertEquals("oye morgana", VoskResultParser.findKeyword("oye morgana", TWO_WORD_KEYWORDS))
        assertEquals("oye morgana", VoskResultParser.findKeyword("[unk] oye [unk] morgana [unk]", TWO_WORD_KEYWORDS))
    }

    @Test
    fun `solo unk o vacio no es deteccion`() {
        assertNull(VoskResultParser.findKeyword("[unk] [unk]", KEYWORDS))
        assertNull(VoskResultParser.findKeyword("", KEYWORDS))
    }

    @Test
    fun `media palabra clave no es deteccion`() {
        assertNull(VoskResultParser.findKeyword("oye", TWO_WORD_KEYWORDS))
        assertNull(VoskResultParser.findKeyword("morgana oye", TWO_WORD_KEYWORDS))
    }

    @Test
    fun `no confunde palabras que contienen la clave`() {
        assertNull(VoskResultParser.findKeyword("morganas", KEYWORDS))
        assertNull(VoskResultParser.findKeyword("oye morganita", TWO_WORD_KEYWORDS))
    }

    private companion object {
        val KEYWORDS = listOf("morgana")

        // Clave de dos palabras: el plan B "Oye Morgana".
        val TWO_WORD_KEYWORDS = listOf("oye morgana")
    }
}
