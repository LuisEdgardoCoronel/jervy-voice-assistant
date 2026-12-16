package com.luiscoronel.morgana.system

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.luiscoronel.morgana.AppContainer
import com.luiscoronel.morgana.MorganaApplication
import com.luiscoronel.morgana.R
import com.luiscoronel.morgana.audio.AndroidSpeaker
import com.luiscoronel.morgana.audio.BeepPlayer
import com.luiscoronel.morgana.audio.SpeakerUnavailableException
import com.luiscoronel.morgana.core.greeting.DayPeriod
import com.luiscoronel.morgana.core.pipeline.SpeechResult
import com.luiscoronel.morgana.core.pipeline.SpeechToText
import com.luiscoronel.morgana.core.pipeline.SpottingWakeWordDetector
import com.luiscoronel.morgana.core.pipeline.WakeWordDetection
import com.luiscoronel.morgana.core.pipeline.WakeWordDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.LocalTime
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Foreground service de tipo micrófono (R1, R2).
 *
 * TTS y modelo ya vienen preparados desde la pantalla ([AppContainer.voice]): al activar saluda
 * según la hora y el micrófono se abre cuando termina de hablar. El saludo se dice una sola vez por
 * activación (si se pausa antes de que empiece, se dice al reanudar). Con estado ACTIVE corre el
 * bucle: esperar la palabra clave → beep → escuchar la orden → responder → volver a esperar.
 * Por ahora (paso 2.1, sin parser) la respuesta repite lo que entendió.
 * El micrófono de la palabra clave se libera al detectar, antes de escuchar la orden; ninguno de los
 * dos escucha mientras Morgana habla. Al pausar se sueltan los dos.
 *
 * Pausar no detiene el servicio: lo deja vivo y suelta el micrófono, porque Android 14+
 * restringe arrancar un servicio de micrófono desde segundo plano.
 *
 * TTS y modelo los toma de [AppContainer.voice] y los devuelve en [onDestroy] (los cierra el contenedor
 * si la pantalla tampoco está abierta); el resto del pipeline lo cierra él. Ante un error fatal avisa
 * con una notificación y por voz ("Error, me apago") y se detiene.
 */
class MorganaService : Service() {
    private val container: AppContainer
        get() = (application as MorganaApplication).container

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var pipeline: Pipeline? = null
    private var listeningJob: Job? = null
    private var startedAt: TimeMark? = null

    /** El saludo todavía no empezó desde que se activó. Se consume al empezar a decirlo. */
    private var greetingPending = true

    private class Pipeline(
        val detector: WakeWordDetector,
        val speechToText: SpeechToText,
        val speaker: AndroidSpeaker,
        val beep: BeepPlayer,
    ) : AutoCloseable {
        /** El TTS y el motor no: son del contenedor. */
        override fun close() {
            beep.close()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand action=$action")
        when (action) {
            ACTION_START -> start()
            ACTION_PAUSE -> ifStarted { pause() }
            ACTION_RESUME -> ifStarted { resume() }
            ACTION_REPOST -> ifStarted { MorganaNotification.update(this, container.serviceStatus.value) }
            ACTION_STOP -> stop()
            else -> ifStarted {}
        }
        // Sin reinicio automático: un reinicio desde segundo plano no puede volver a tomar el micrófono
        // en Android 14+. La estrategia de supervivencia se define en el paso 1.3.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val lastListening = listeningJob
        val lastPipeline = pipeline
        pipeline = null
        scope.cancel()
        // El motor no es thread-safe: se devuelve recién cuando terminó el último bloque en proceso.
        // Si el servicio todavía esperaba la preparación, acquire() lo cuenta como devuelto al cancelarse.
        if (lastPipeline != null) {
            CoroutineScope(Dispatchers.Main).launch {
                lastListening?.join()
                lastPipeline.close()
                container.voice.release()
                Log.d(TAG, "Pipeline cerrado")
            }
        }
        container.updateServiceStatus(ServiceStatus.STOPPED)
        Log.d(TAG, "Servicio destruido")
        super.onDestroy()
    }

    private fun start() {
        if (started) return
        MorganaNotification.createChannels(this)
        ServiceCompat.startForeground(
            this,
            MorganaNotification.NOTIFICATION_ID,
            MorganaNotification.build(this, ServiceStatus.ACTIVE),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        started = true
        startedAt = TimeSource.Monotonic.markNow()
        container.updateServiceStatus(ServiceStatus.ACTIVE)
        Log.d(TAG, "Servicio en primer plano")
        scope.launch { setUpPipeline() }
    }

    /** Toma el TTS y el modelo ya preparados (si no lo están, espera la preparación). */
    private suspend fun setUpPipeline() {
        val voice =
            try {
                container.voice.acquire()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // ModelUnavailableException, SpeakerUnavailableException o algo inesperado del código nativo.
                fail(e, speaker = null)
                return
            }
        pipeline =
            Pipeline(
                detector = SpottingWakeWordDetector(container.createAudioSource(), voice.spotter),
                speechToText = container.createSpeechToText(),
                speaker = voice.speaker,
                beep = container.createBeepPlayer(),
            )
        if (container.serviceStatus.value == ServiceStatus.ACTIVE) startListening()
    }

    private fun startListening() {
        // Si el pipeline todavía se está preparando, setUpPipeline() arranca la escucha al terminar.
        val current = pipeline ?: return
        if (listeningJob?.isActive == true) return
        val previous = listeningJob
        listeningJob =
            scope.launch {
                // Pausar y reanudar rápido: esperar a que la escucha anterior suelte el motor.
                previous?.join()
                try {
                    if (greetingPending) {
                        // Se consume antes de hablar: pausar durante el saludo no lo repite al reanudar.
                        greetingPending = false
                        greet(current.speaker)
                    }
                    listenLoop(current)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fail(e, current.speaker)
                }
            }
    }

    /** Saluda según la hora. Si el TTS falla no es fatal: el micrófono se abre igual. */
    private suspend fun greet(speaker: AndroidSpeaker) {
        val text =
            when (DayPeriod.forHour(LocalTime.now().hour)) {
                DayPeriod.MORNING -> getString(R.string.tts_greeting_morning)
                DayPeriod.AFTERNOON -> getString(R.string.tts_greeting_afternoon)
                DayPeriod.NIGHT -> getString(R.string.tts_greeting_night)
            }
        try {
            speaker.speak(text)
            Log.i(TAG, "Saludo terminado a ${startedAt?.elapsedNow()?.inWholeMilliseconds} ms del arranque")
        } catch (e: SpeakerUnavailableException) {
            Log.w(TAG, "No se pudo decir el saludo", e)
        }
    }

    private suspend fun listenLoop(pipeline: Pipeline) {
        while (true) {
            val detection = awaitDetectionWithBeep(pipeline)
            Log.i(TAG, "Escucha de la orden: empieza a ${detection.detectedAt.elapsedNow().inWholeMilliseconds} ms de la detección")
            val result = pipeline.speechToText.listen()
            if (result is SpeechResult.Failed) Log.w(TAG, "STT falló: ${result.reason}")
            if (result is SpeechResult.NoConnection) Log.w(TAG, "STT falló: sin conexión")
            // Temporal (2.1, hasta el 2.2c): un fallo del reconocedor también responde "No te escuché".
            val reply =
                when (result) {
                    is SpeechResult.Heard -> getString(R.string.tts_heard, result.text)
                    SpeechResult.NoSpeech, SpeechResult.NoConnection, is SpeechResult.Failed -> getString(R.string.tts_not_heard)
                }
            try {
                pipeline.speaker.speak(reply)
                Log.i(TAG, "Respuesta terminada a ${detection.detectedAt.elapsedNow().inWholeMilliseconds} ms de la detección")
            } catch (e: SpeakerUnavailableException) {
                // Una respuesta que falla no es fatal: se vuelve a escuchar.
                Log.w(TAG, "No se pudo decir la respuesta", e)
            }
        }
    }

    /**
     * Espera la palabra clave y hace sonar el beep apenas se detecta, en paralelo con la liberación
     * del micrófono (que tarda 100–200 ms, casi todo `AudioRecord.stop()`). Vuelve cuando terminaron
     * las dos cosas: el micrófono nunca escucha mientras Morgana habla.
     */
    private suspend fun awaitDetectionWithBeep(pipeline: Pipeline): WakeWordDetection =
        coroutineScope {
            // El beep se lanza en este scope, no en el de withContext: así withContext vuelve en cuanto
            // first() soltó el micrófono, sin esperar al beep, y lo espera el join() de abajo.
            val detectionScope = this
            var beeping: Job? = null
            // first() corta la colección justo después de la detección y espera a que se suelte el
            // micrófono. Default: el motor no corre en el hilo principal.
            val detection =
                withContext(Dispatchers.Default) {
                    pipeline.detector
                        .detections()
                        .onEach { detected ->
                            Log.i(TAG, "Palabra clave detectada: ${detected.keyword}")
                            beeping =
                                detectionScope.launch(Dispatchers.Default) {
                                    pipeline.beep.beep()
                                    val elapsed = detected.detectedAt.elapsedNow().inWholeMilliseconds
                                    Log.i(TAG, "Beep terminado a $elapsed ms de la detección")
                                }
                        }.first()
                }
            // Acá el micrófono ya está liberado; falta que termine el beep para que hable el TTS.
            beeping?.join()
            detection
        }

    private fun pause() {
        listeningJob?.cancel()
        setStatus(ServiceStatus.PAUSED)
    }

    private fun resume() {
        setStatus(ServiceStatus.ACTIVE)
        startListening()
    }

    /** Error fatal: avisa con una notificación y por voz (si el TTS anda) y detiene el servicio. */
    private suspend fun fail(
        error: Throwable,
        speaker: AndroidSpeaker?,
    ) {
        Log.e(TAG, "Error fatal, me apago", error)
        MorganaNotification.showError(this, getString(errorMessageFor(error)))
        if (speaker != null) {
            try {
                withTimeout(ERROR_SPEECH_TIMEOUT_MS) { speaker.speak(getString(R.string.tts_error)) }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "El aviso de error por voz no terminó a tiempo", e)
            } catch (e: SpeakerUnavailableException) {
                Log.w(TAG, "No se pudo avisar el error por voz", e)
            }
        }
        stop()
    }

    private fun setStatus(status: ServiceStatus) {
        container.updateServiceStatus(status)
        MorganaNotification.update(this, status)
        Log.d(TAG, "Estado: $status")
    }

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Una acción que llega sin que el servicio esté en primer plano (p. ej. el proceso murió) lo cierra. */
    private inline fun ifStarted(block: () -> Unit) {
        if (started) block() else stopSelf()
    }

    companion object {
        private const val TAG = "Morgana"
        private const val ERROR_SPEECH_TIMEOUT_MS = 5_000L
        const val ACTION_START = "com.luiscoronel.morgana.action.START"
        const val ACTION_PAUSE = "com.luiscoronel.morgana.action.PAUSE"
        const val ACTION_RESUME = "com.luiscoronel.morgana.action.RESUME"
        const val ACTION_STOP = "com.luiscoronel.morgana.action.STOP"
        const val ACTION_REPOST = "com.luiscoronel.morgana.action.REPOST"
    }
}
