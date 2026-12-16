package com.luiscoronel.morgana.core.assistant

import com.luiscoronel.morgana.core.logging.Logger
import com.luiscoronel.morgana.core.pipeline.Beeper
import com.luiscoronel.morgana.core.pipeline.Speaker
import com.luiscoronel.morgana.core.pipeline.SpeechResult
import com.luiscoronel.morgana.core.pipeline.SpeechToText
import com.luiscoronel.morgana.core.pipeline.WakeWordDetection
import com.luiscoronel.morgana.core.pipeline.WakeWordDetector
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/**
 * Qué está usando cada etapa en cada momento. Anota en [violations] si se rompe una regla:
 * nunca hablar con un micrófono abierto, y el reconocedor abre recién cuando terminaron el beep y el
 * detector.
 */
class Audio {
    var detectorOpen = false
    var sttOpen = false
    var speaking = false
    var beeping = false
    val violations = mutableListOf<String>()

    fun check(
        rule: Boolean,
        description: String,
    ) {
        if (!rule) violations += description
    }
}

class FakeDetector(
    private val audio: Audio,
) : WakeWordDetector {
    private val triggers = Channel<String>(Channel.UNLIMITED)
    var opened = 0
    var failWith: Exception? = null

    fun say(keyword: String = "morgana") {
        triggers.trySend(keyword)
    }

    override fun detections(): Flow<WakeWordDetection> =
        flow {
            audio.check(!audio.speaking, "detector abierto mientras habla")
            audio.check(!audio.sttOpen, "detector abierto con el reconocedor abierto")
            audio.detectorOpen = true
            opened++
            try {
                failWith?.let { throw it }
                for (keyword in triggers) emit(WakeWordDetection(keyword, TimeSource.Monotonic.markNow()))
            } finally {
                audio.detectorOpen = false
            }
        }
}

class FakeSpeechToText(
    private val audio: Audio,
) : SpeechToText {
    private val results = Channel<SpeechResult>(Channel.UNLIMITED)
    var opened = 0

    /** Si no es null, la escucha ignora la cancelación hasta que se complete (eventos viejos). */
    var stubborn: CompletableDeferred<SpeechResult>? = null

    fun hears(result: SpeechResult) {
        results.trySend(result)
    }

    override suspend fun listen(): SpeechResult {
        audio.check(!audio.beeping, "reconocedor abierto durante el beep")
        audio.check(!audio.detectorOpen, "reconocedor abierto con el detector abierto")
        audio.check(!audio.speaking, "reconocedor abierto mientras habla")
        audio.sttOpen = true
        opened++
        try {
            stubborn?.let { gate -> return withContext(NonCancellable) { gate.await() } }
            return results.receive()
        } finally {
            audio.sttOpen = false
        }
    }
}

class FakeSpeaker(
    private val audio: Audio,
) : Speaker {
    val spoken = mutableListOf<String>()
    var fails = false

    override suspend fun speak(text: String) {
        audio.check(!audio.detectorOpen && !audio.sttOpen, "habla con un micrófono abierto: \"$text\"")
        spoken += text
        audio.speaking = true
        try {
            if (fails) throw IllegalStateException("TTS roto")
            delay(SPEECH_MS)
        } finally {
            audio.speaking = false
        }
    }

    companion object {
        const val SPEECH_MS = 1_000L
    }
}

class FakeBeeper(
    private val audio: Audio,
) : Beeper {
    var beeps = 0

    override suspend fun beep() {
        audio.beeping = true
        beeps++
        try {
            delay(150)
        } finally {
            audio.beeping = false
        }
    }
}

class FakeLogger : Logger {
    val infos = mutableListOf<String>()
    val warns = mutableListOf<String>()

    override fun info(message: String) {
        infos += message
    }

    override fun warn(
        message: String,
        error: Throwable?,
    ) {
        warns += message
    }
}

object FakeTexts : AssistantTexts {
    const val GREETING = "Buenas tardes. Te escucho."
    const val ASK_AGAIN = "No entendí, ¿podés repetir?"
    const val GAVE_UP = "No te entendí"
    const val NO_CONNECTION = "No tengo conexión"

    override fun greeting() = GREETING

    override fun askAgain() = ASK_AGAIN

    override fun gaveUp() = GAVE_UP

    override fun noConnection() = NO_CONNECTION
}

/** Entiende todo menos "no sé", y responde "Entendí: …". */
object FakeHandler : CommandHandler {
    const val NOT_UNDERSTOOD = "no sé"

    override suspend fun handle(text: String): Outcome =
        if (text == NOT_UNDERSTOOD) Outcome.NotUnderstood else Outcome.Understood("Entendí: $text")
}
