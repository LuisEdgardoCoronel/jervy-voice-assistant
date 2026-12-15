package com.luiscoronel.morgana.core.command

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Suite de regresión del parser: cada frase de `frases.txt` tiene que dar su comando esperado.
 * Si fallan varias, las informa todas juntas.
 */
class CommandCorpusTest {
    private data class Case(
        val line: Int,
        val phrase: String,
        val expected: Command,
    )

    @Test
    fun `cada frase del corpus da su comando`() =
        runTest {
            val parser = RuleBasedCommandParser()
            val cases = loadCorpus()
            assertTrue("El corpus está vacío", cases.isNotEmpty())
            val failures =
                cases.mapNotNull { case ->
                    val actual = parser.parse(case.phrase)
                    if (actual == case.expected) {
                        null
                    } else {
                        "  línea ${case.line}: \"${case.phrase}\" esperaba ${case.expected}, dio $actual"
                    }
                }
            if (failures.isNotEmpty()) {
                fail("${failures.size} de ${cases.size} frases fallaron:\n${failures.joinToString("\n")}")
            }
        }

    private fun loadCorpus(): List<Case> {
        val text =
            checkNotNull(javaClass.getResource(CORPUS)) { "No se encontró $CORPUS" }
                .readText(Charsets.UTF_8)
        return text.lines().mapIndexedNotNull { index, raw ->
            val content = raw.substringBefore('#').trim()
            if (content.isEmpty()) return@mapIndexedNotNull null
            val parts = content.split('|')
            require(parts.size == 2) { "$CORPUS línea ${index + 1}: se esperaba \"frase | Comando\"" }
            Case(index + 1, parts[0].trim(), commandNamed(parts[1].trim(), index + 1))
        }
    }

    private fun commandNamed(
        name: String,
        line: Int,
    ): Command = COMMANDS[name] ?: throw IllegalArgumentException("$CORPUS línea $line: comando desconocido \"$name\"")

    private companion object {
        const val CORPUS = "/frases.txt"
        val COMMANDS = listOf(Command.Pause, Command.Stop, Command.Unknown).associateBy { it.toString() }
    }
}
