package com.luiscoronel.morgana.core.command

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleBasedCommandParserTest {
    private val parser = RuleBasedCommandParser()

    private suspend fun parse(text: String) = parser.parse(text)

    @Test
    fun `reconoce pausa y cierre`() =
        runTest {
            assertEquals(Command.Pause, parse("Pausa."))
            assertEquals(Command.Stop, parse("Es todo por hoy."))
        }

    @Test
    fun `saca la palabra clave y las muletillas del principio`() =
        runTest {
            assertEquals(Command.Pause, parse("Che, Morgana, pausa"))
            assertEquals(Command.Stop, parse("A ver, ya, es todo por hoy"))
        }

    @Test
    fun `saca las muletillas del final pero no la palabra clave`() =
        runTest {
            assertEquals(Command.Pause, parse("pausa, por favor"))
            assertEquals(Command.Stop, parse("es todo por hoy, gracias"))
            assertEquals(Command.Unknown, parse("pausa Morgana"))
        }

    @Test
    fun `el contenido de un mensaje es dato, no una orden`() =
        runTest {
            assertEquals(Command.Unknown, parse("mandale un mensaje a mamá que diga pausa"))
            assertEquals(Command.Unknown, parse("decile a Juan que es todo por hoy"))
        }

    @Test
    fun `la musica nombrada no es la pausa de Morgana`() =
        runTest {
            assertEquals(Command.Unknown, parse("pausá la música"))
            assertEquals(Command.Unknown, parse("pará la música"))
        }

    @Test
    fun `vacio o solo muletillas es Unknown`() =
        runTest {
            assertEquals(Command.Unknown, parse(""))
            assertEquals(Command.Unknown, parse("Morgana"))
            assertEquals(Command.Unknown, parse("bueno, gracias"))
        }
}
