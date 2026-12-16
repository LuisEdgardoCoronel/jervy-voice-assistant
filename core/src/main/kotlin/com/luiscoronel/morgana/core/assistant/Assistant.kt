package com.luiscoronel.morgana.core.assistant

import com.luiscoronel.morgana.core.logging.Logger
import com.luiscoronel.morgana.core.pipeline.Beeper
import com.luiscoronel.morgana.core.pipeline.Speaker
import com.luiscoronel.morgana.core.pipeline.SpeechResult
import com.luiscoronel.morgana.core.pipeline.SpeechToText
import com.luiscoronel.morgana.core.pipeline.WakeWordDetection
import com.luiscoronel.morgana.core.pipeline.WakeWordDetector
import com.luiscoronel.morgana.core.state.AssistantEvent
import com.luiscoronel.morgana.core.state.AssistantEvent.CommandFailed
import com.luiscoronel.morgana.core.state.AssistantEvent.CommandNotUnderstood
import com.luiscoronel.morgana.core.state.AssistantEvent.CommandUnderstood
import com.luiscoronel.morgana.core.state.AssistantEvent.GreetingDone
import com.luiscoronel.morgana.core.state.AssistantEvent.ListeningDone
import com.luiscoronel.morgana.core.state.AssistantEvent.Prepared
import com.luiscoronel.morgana.core.state.AssistantEvent.SpeechDone
import com.luiscoronel.morgana.core.state.AssistantEvent.WakeWordDetected
import com.luiscoronel.morgana.core.state.AssistantState
import com.luiscoronel.morgana.core.state.AssistantStateMachine
import com.luiscoronel.morgana.core.state.Phase
import com.luiscoronel.morgana.core.state.Transition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

/** Las etapas del pipeline, listas para usar. Las entrega `prepare` cuando la voz y el modelo están listos. */
data class Stages(
    val detector: WakeWordDetector,
    val speechToText: SpeechToText,
    val speaker: Speaker,
    val beeper: Beeper,
)

/**
 * Orquestador: corre el bucle de Morgana siguiendo [AssistantStateMachine].
 *
 * preparar → saludar → palabra clave (con beep) → escuchar la orden → atenderla → responder → …
 *
 * - Cada fase lanza su trabajo; al terminar, el trabajo manda el evento siguiente. Todo llega por una
 *   sola cola ([Channel]) y se atiende de a uno, en la corrutina de [run]: sin carreras.
 * - Al cambiar de fase se cancela el trabajo anterior: pausar suelta el micrófono o corta la voz. La
 *   preparación no se cancela. Cada trabajo nuevo espera a que el anterior termine de cancelarse
 *   antes de empezar: así nunca hay dos micrófonos abiertos ni dos colecciones del motor de la
 *   palabra clave (no es thread-safe), aunque se pause y se reanude rápido.
 * - Cada trabajo lleva un número de tanda: un evento de un trabajo ya cancelado se descarta sin aviso.
 *   Un evento que no corresponde a la fase (p. ej. Reanudar sin pausa) se avisa en el log.
 * - El micrófono nunca escucha mientras Morgana habla: cada fase usa una sola etapa a la vez, y la
 *   escucha de la orden empieza cuando terminaron el beep y la liberación del micrófono del detector.
 * - R9: si la orden no se entiende, no se escuchó nada o falla el reconocedor, pide repetir una vez
 *   ([AssistantTexts.askAgain]); si falla de nuevo dice [AssistantTexts.gaveUp]. Sin red dice
 *   [AssistantTexts.noConnection] y vuelve a esperar la palabra clave, sin reintento.
 * - Errores: si fallan `prepare`, el detector, el reconocedor o el [handler], [run] falla con esa
 *   excepción (fatal). Si falla el TTS, se sigue como si hubiera terminado de hablar.
 *
 * @param detectionContext dónde corre la detección: el motor de la palabra clave no va en el hilo principal.
 */
class Assistant(
    private val prepare: suspend () -> Stages,
    private val handler: CommandHandler,
    private val texts: AssistantTexts,
    private val log: Logger,
    private val detectionContext: CoroutineContext = Dispatchers.Default,
) {
    private val mutableState = MutableStateFlow(AssistantState.INITIAL)
    val state: StateFlow<AssistantState> = mutableState.asStateFlow()

    private val inputs = Channel<Input>(Channel.UNLIMITED)

    private sealed interface Input {
        data class Ready(
            val stages: Stages,
        ) : Input

        data class External(
            val event: AssistantEvent,
        ) : Input

        /** Terminó el trabajo de la tanda [generation]. Lleva lo que necesita la fase siguiente. */
        data class WorkDone(
            val generation: Int,
            val event: AssistantEvent,
            val detection: WakeWordDetection? = null,
            val result: SpeechResult? = null,
            val reply: String? = null,
        ) : Input
    }

    /** Se puede llamar desde cualquier hilo. */
    fun pause() {
        inputs.trySend(Input.External(AssistantEvent.Pause))
    }

    /** Se puede llamar desde cualquier hilo. */
    fun resume() {
        inputs.trySend(Input.External(AssistantEvent.Resume))
    }

    /** Corre hasta que lo cancelen o falle algo fatal. Llamarlo una sola vez. */
    suspend fun run(): Unit =
        coroutineScope {
            val session = Session(this)
            launch { inputs.send(Input.Ready(prepare())) }
            for (input in inputs) session.handle(input)
        }

    /**
     * Lo que vive mientras corre [run]. Sus campos solo se tocan desde [handle], en la corrutina de
     * [run]: los trabajos reciben lo que necesitan antes de lanzarse y devuelven lo suyo por la cola.
     */
    private inner class Session(
        private val scope: CoroutineScope,
    ) {
        private val startedAt = TimeSource.Monotonic.markNow()
        private var stages: Stages? = null
        private var generation = 0

        /** El último trabajo lanzado (puede estar cancelado y todavía soltando el micrófono). */
        private var work: Job? = null
        private var detection: WakeWordDetection? = null
        private var result: SpeechResult? = null

        /** Lo que hay que decir en SPEAKING; null en el R9 (el texto depende de si queda el reintento). */
        private var reply: String? = null

        fun handle(input: Input) {
            val event =
                when (input) {
                    is Input.Ready -> {
                        stages = input.stages
                        Prepared
                    }

                    is Input.External -> {
                        input.event
                    }

                    is Input.WorkDone -> {
                        if (input.generation != generation) return
                        keepPayload(input)
                        input.event
                    }
                }
            val before = mutableState.value
            when (val transition = AssistantStateMachine.next(before, event)) {
                is Transition.Rejected -> {
                    log.warn("Evento $event ignorado en ${before.phase}")
                }

                is Transition.Accepted -> {
                    val after = transition.state
                    mutableState.value = after
                    log.info("Estado: ${before.phase} → ${after.phase} ($event)")
                    if (after.phase != before.phase) {
                        val previous = work
                        previous?.cancel()
                        generation++
                        start(after, previous)?.let { work = it }
                    }
                }
            }
        }

        private fun keepPayload(input: Input.WorkDone) {
            when (input.event) {
                WakeWordDetected -> detection = input.detection
                ListeningDone -> result = input.result
                CommandUnderstood, CommandNotUnderstood, CommandFailed -> reply = input.reply
                else -> Unit
            }
        }

        /** Lanza el trabajo de la fase, que espera a que termine [previous]. Null si la fase no tiene trabajo. */
        private fun start(
            state: AssistantState,
            previous: Job?,
        ): Job? {
            val ownGeneration = generation
            val ready = stages

            fun done(
                event: AssistantEvent,
                detection: WakeWordDetection? = null,
                result: SpeechResult? = null,
                reply: String? = null,
            ) {
                // trySend: no suspende, así el evento sale aunque justo se haya cancelado el trabajo
                // (la tanda lo descarta en handle()).
                inputs.trySend(Input.WorkDone(ownGeneration, event, detection, result, reply))
            }

            return when (state.phase) {
                Phase.PREPARING, Phase.PAUSED -> {
                    null
                }

                Phase.GREETING -> {
                    val speaker = checkNotNull(ready).speaker
                    launchAfter(previous) {
                        if (speakSafely(speaker, texts.greeting(), "el saludo")) {
                            log.info("Saludo terminado a ${startedAt.elapsedNow().inWholeMilliseconds} ms del arranque")
                        }
                        done(GreetingDone)
                    }
                }

                Phase.WAITING_FOR_WAKE_WORD -> {
                    val pipeline = checkNotNull(ready)
                    launchAfter(previous) { done(WakeWordDetected, detection = detectWithBeep(pipeline)) }
                }

                Phase.LISTENING_FOR_COMMAND -> {
                    val speechToText = checkNotNull(ready).speechToText
                    val detectedAt = detection?.detectedAt
                    launchAfter(previous) {
                        val since = detectedAt?.elapsedNow()?.inWholeMilliseconds
                        log.info("Escucha de la orden (intento ${state.attempt}): empieza a $since ms de la detección")
                        done(ListeningDone, result = speechToText.listen())
                    }
                }

                Phase.PROCESSING -> {
                    val heard = checkNotNull(result)
                    launchAfter(previous) {
                        val (event, text) = process(heard)
                        done(event, reply = text)
                    }
                }

                Phase.SPEAKING -> {
                    val speaker = checkNotNull(ready).speaker
                    val text = reply ?: if (state.listenAgain) texts.askAgain() else texts.gaveUp()
                    val detectedAt = detection?.detectedAt
                    launchAfter(previous) {
                        if (speakSafely(speaker, text, "la respuesta")) {
                            val since = detectedAt?.elapsedNow()?.inWholeMilliseconds
                            log.info("Respuesta terminada a $since ms de la detección")
                        }
                        done(SpeechDone)
                    }
                }
            }
        }

        private fun launchAfter(
            previous: Job?,
            body: suspend () -> Unit,
        ): Job =
            scope.launch {
                previous?.join()
                body()
            }

        /** El evento de la fase siguiente y el texto a decir (null: el del R9). */
        private suspend fun process(heard: SpeechResult): Pair<AssistantEvent, String?> =
            when (heard) {
                is SpeechResult.Heard -> {
                    when (val outcome = handler.handle(heard.text)) {
                        is Outcome.Understood -> CommandUnderstood to outcome.reply
                        Outcome.NotUnderstood -> CommandNotUnderstood to null
                    }
                }

                SpeechResult.NoSpeech -> {
                    CommandNotUnderstood to null
                }

                is SpeechResult.Failed -> {
                    log.warn("STT falló: ${heard.reason}")
                    CommandNotUnderstood to null
                }

                SpeechResult.NoConnection -> {
                    log.warn("STT falló: sin conexión")
                    CommandFailed to texts.noConnection()
                }
            }

        /**
         * Espera la palabra clave y hace sonar el beep apenas se detecta, en paralelo con la liberación
         * del micrófono (100–200 ms, casi todo `AudioRecord.stop()`). Vuelve cuando terminaron las dos.
         */
        private suspend fun detectWithBeep(pipeline: Stages): WakeWordDetection =
            coroutineScope {
                // El beep va en este scope, no en el de withContext: withContext vuelve en cuanto first()
                // soltó el micrófono, sin esperar al beep, y lo espera el join() de abajo.
                val detectionScope = this
                var beeping: Job? = null
                val detected =
                    withContext(detectionContext) {
                        pipeline.detector
                            .detections()
                            .onEach { detected ->
                                log.info("Palabra clave detectada: ${detected.keyword}")
                                beeping =
                                    detectionScope.launch(detectionContext) {
                                        pipeline.beeper.beep()
                                        val elapsed = detected.detectedAt.elapsedNow().inWholeMilliseconds
                                        log.info("Beep terminado a $elapsed ms de la detección")
                                    }
                            }.first()
                    }
                beeping?.join()
                detected
            }

        /** Un TTS que falla no es fatal: se avisa y se sigue. Devuelve si terminó de hablar. */
        private suspend fun speakSafely(
            speaker: Speaker,
            text: String,
            what: String,
        ): Boolean =
            try {
                speaker.speak(text)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("No se pudo decir $what", e)
                false
            }
    }
}
