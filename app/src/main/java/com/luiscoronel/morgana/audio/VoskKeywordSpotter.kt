package com.luiscoronel.morgana.audio

import android.util.Log
import com.luiscoronel.morgana.core.pipeline.KeywordSpotter
import org.vosk.Model
import org.vosk.Recognizer
import java.io.IOException

/**
 * [KeywordSpotter] con Vosk y una gramática restringida: la palabra clave ([KEYWORDS]), unas
 * distractoras ([DISTRACTORS]) y `[unk]` (configuración D2 del spike, ver `docs/spike-wake-word.md`).
 *
 * Con una gramática restringida, Vosk solo puede devolver palabras de la lista. Si la lista tuviera
 * solo "morgana", cualquier sonido parecido terminaría en "morgana". Las distractoras son palabras
 * parecidas que no disparan nada ("morgan", "mañana", "morena"…): las frases cercanas se quedan con
 * ellas. Se eligieron según lo que Vosk confundió con la clave en las mediciones. `[unk]` absorbe
 * todo lo demás. Detecta sobre el resultado parcial (menos latencia) y también sobre el final, si
 * el parcial no la mostró.
 *
 * Los logs solo pueden traer palabras de la lista o `[unk]`, nunca la frase entera. Aun así, el log
 * `Vosk final` muestra las distractoras que se oyeron cerca del teléfono: revisarlo antes de un
 * release (NF4).
 *
 * Es dueño del [Model]: [close] cierra el reconocedor y el modelo. No es thread-safe: [accept],
 * [reset] y [close] no pueden correr a la vez.
 */
class VoskKeywordSpotter private constructor(
    private val model: Model,
    private val recognizer: Recognizer,
) : KeywordSpotter {
    private val timer = BlockTimer()

    override fun accept(samples: ShortArray): String? {
        val startedAt = System.nanoTime()
        val keyword =
            if (recognizer.acceptWaveForm(samples, samples.size)) {
                val text = VoskResultParser.text(recognizer.result)
                if (text.isNotEmpty()) Log.i(TAG, "Vosk final: \"$text\"")
                VoskResultParser.findKeyword(text, KEYWORDS)
            } else {
                VoskResultParser.findKeyword(VoskResultParser.text(recognizer.partialResult), KEYWORDS)
            }
        timer.record(System.nanoTime() - startedAt)?.let {
            Log.i(TAG, "Vosk: bloque prom ${it.averageMs} ms, máx ${it.maxMs} ms")
        }
        return keyword
    }

    override fun reset() {
        recognizer.reset()
    }

    override fun close() {
        recognizer.close()
        model.close()
    }

    companion object {
        private const val TAG = "Morgana"

        val KEYWORDS = listOf("morgana")
        private val DISTRACTORS =
            listOf(
                "morgan",
                "mañana",
                "gana",
                "ganas",
                "ganamos",
                "amor",
                "órgano",
                "órganos",
                "organizamos",
                "margarita",
                "morena",
                "moreno",
            )
        private val GRAMMAR = (KEYWORDS + DISTRACTORS + "[unk]").joinToString(",", "[", "]") { "\"$it\"" }

        /** Crea el reconocedor sobre [model]. Si falla, cierra el modelo y lanza [ModelUnavailableException]. */
        fun create(
            model: Model,
            sampleRate: Int,
        ): VoskKeywordSpotter =
            try {
                VoskKeywordSpotter(model, Recognizer(model, sampleRate.toFloat(), GRAMMAR))
            } catch (e: IOException) {
                model.close()
                throw ModelUnavailableException("No se pudo crear el reconocedor de Vosk", e)
            }
    }
}
