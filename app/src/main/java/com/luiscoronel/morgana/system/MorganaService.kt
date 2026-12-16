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
import com.luiscoronel.morgana.VoiceResources
import com.luiscoronel.morgana.audio.AndroidSpeaker
import com.luiscoronel.morgana.audio.BeepPlayer
import com.luiscoronel.morgana.audio.SpeakerUnavailableException
import com.luiscoronel.morgana.core.assistant.Assistant
import com.luiscoronel.morgana.core.assistant.Stages
import com.luiscoronel.morgana.core.pipeline.SpottingWakeWordDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Foreground service de tipo micrófono (R1, R2): la parte de Android de Morgana.
 *
 * El bucle (saludo, palabra clave, orden, respuesta, R9) lo corre [Assistant], de `:core`. El
 * servicio lo arranca, le pasa Pausar y Reanudar desde la notificación, mantiene la notificación y
 * [ServiceStatus] para la pantalla, y publica la fase del orquestador en el contenedor (la pantalla
 * la muestra en debug).
 *
 * Pausar no detiene el servicio: lo deja vivo y suelta el micrófono, porque Android 14+ restringe
 * arrancar un servicio de micrófono desde segundo plano.
 *
 * TTS y modelo los toma de [AppContainer.voice] y los devuelve en [onDestroy], cuando terminó el
 * orquestador (el motor de la palabra clave no es thread-safe). Ante un error fatal avisa con una
 * notificación y por voz ("Error, me apago") y se detiene.
 */
class MorganaService : Service() {
    private val container: AppContainer
        get() = (application as MorganaApplication).container

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var assistant: Assistant? = null
    private var running: Job? = null

    /** Lo que tomó la preparación; se devuelve o se cierra en [onDestroy]. */
    private var voice: VoiceResources? = null
    private var beep: BeepPlayer? = null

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
        val lastRun = running
        val acquired = voice
        val lastBeep = beep
        scope.cancel()
        // El motor no es thread-safe: se devuelve recién cuando terminó el orquestador (run() no termina
        // hasta que terminan sus trabajos). Si la preparación todavía esperaba, acquire() lo cuenta como
        // devuelto al cancelarse.
        CoroutineScope(Dispatchers.Main).launch {
            lastRun?.join()
            lastBeep?.close()
            if (acquired != null) container.voice.release()
            Log.d(TAG, "Pipeline cerrado")
        }
        container.updateAssistantPhase(null)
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
        container.updateServiceStatus(ServiceStatus.ACTIVE)
        Log.d(TAG, "Servicio en primer plano")
        val created =
            Assistant(
                prepare = ::prepareStages,
                handler = EchoCommandHandler(this),
                texts = AndroidAssistantTexts(this),
                log = LogcatLogger,
                detectionContext = Dispatchers.Default,
            )
        assistant = created
        running =
            scope.launch {
                launch { created.state.collect { container.updateAssistantPhase(it.phase) } }
                try {
                    created.run()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // ModelUnavailableException, SpeakerUnavailableException, MicrophoneUnavailableException
                    // o algo inesperado del código nativo.
                    fail(e, voice?.speaker)
                }
            }
    }

    /** Toma el TTS y el modelo ya preparados (si no lo están, espera la preparación) y arma el pipeline. */
    private suspend fun prepareStages(): Stages {
        val resources = container.voice.acquire()
        voice = resources
        val beepPlayer = container.createBeepPlayer()
        beep = beepPlayer
        return Stages(
            detector = SpottingWakeWordDetector(container.createAudioSource(), resources.spotter),
            speechToText = container.createSpeechToText(),
            speaker = resources.speaker,
            beeper = beepPlayer,
        )
    }

    private fun pause() {
        assistant?.pause()
        setStatus(ServiceStatus.PAUSED)
    }

    private fun resume() {
        assistant?.resume()
        setStatus(ServiceStatus.ACTIVE)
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
