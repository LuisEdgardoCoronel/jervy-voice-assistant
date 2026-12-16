package com.luiscoronel.morgana

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.luiscoronel.morgana.audio.AndroidSpeaker
import com.luiscoronel.morgana.audio.AndroidSpeechToText
import com.luiscoronel.morgana.audio.AudioRecordSource
import com.luiscoronel.morgana.audio.BeepPlayer
import com.luiscoronel.morgana.audio.VoskKeywordSpotter
import com.luiscoronel.morgana.audio.VoskModelLoader
import com.luiscoronel.morgana.core.lifecycle.Prepared
import com.luiscoronel.morgana.core.pipeline.AudioSource
import com.luiscoronel.morgana.core.pipeline.KeywordSpotter
import com.luiscoronel.morgana.core.pipeline.SpeechToText
import com.luiscoronel.morgana.core.pipeline.TriggerableKeywordSpotter
import com.luiscoronel.morgana.core.state.Phase
import com.luiscoronel.morgana.system.ServiceStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/** TTS (ya calentado) y motor de la palabra clave, listos para el servicio. Los cierra [AppContainer.voice]. */
class VoiceResources(
    val speaker: AndroidSpeaker,
    val spotter: KeywordSpotter,
) : AutoCloseable {
    /** Corre fuera del hilo principal (ver [AppContainer.voice]): cerrar Vosk y el TTS puede tardar. */
    override fun close() {
        val startedAt = TimeSource.Monotonic.markNow()
        speaker.close()
        val speakerMs = startedAt.elapsedNow().inWholeMilliseconds
        spotter.close()
        Log.i(
            TAG,
            "TTS y modelo liberados en ${startedAt.elapsedNow().inWholeMilliseconds} ms (TTS $speakerMs ms)",
        )
    }

    private companion object {
        const val TAG = "Morgana"
    }
}

/**
 * Inyección de dependencias manual: un único contenedor por proceso, creado en [MorganaApplication].
 *
 * Las fábricas crean piezas cuyo dueño es quien las pide (el servicio): él las cierra. La excepción es
 * [voice]: TTS y modelo se preparan al abrir la app y el contenedor es su dueño (ver [Prepared]).
 */
class AppContainer(
    private val context: Context,
) {
    private val mutableServiceStatus = MutableStateFlow(ServiceStatus.STOPPED)
    val serviceStatus: StateFlow<ServiceStatus> = mutableServiceStatus.asStateFlow()

    private val mutableAssistantPhase = MutableStateFlow<Phase?>(null)

    /** Fase del orquestador mientras corre el servicio; null si no corre. La pantalla la muestra en debug. */
    val assistantPhase: StateFlow<Phase?> = mutableAssistantPhase.asStateFlow()

    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Vive lo que el proceso: no se cancela. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** TTS y modelo, compartidos entre la pantalla y el servicio. Se cierran fuera del hilo principal. */
    val voice: Prepared<VoiceResources> = Prepared(scope, Dispatchers.IO) { createVoiceResources() }

    /** Motor preparado con el disparador de debug; null en release o si todavía no se preparó. */
    @Volatile
    private var triggerable: TriggerableKeywordSpotter? = null

    fun updateServiceStatus(status: ServiceStatus) {
        mutableServiceStatus.value = status
    }

    fun updateAssistantPhase(phase: Phase?) {
        mutableAssistantPhase.value = phase
    }

    /** Botón de debug "Simular detección". En release no hace nada. */
    fun simulateDetection() {
        triggerable?.trigger()
    }

    fun createAudioSource(): AudioSource = AudioRecordSource(context)

    /**
     * Crea el TTS (y lo calienta) y el motor de Vosk en paralelo. Si una de las dos falla, cierra la
     * otra y falla con su error (primero el del modelo). En paralelo termina antes que en secuencia
     * (medido en el 2b-3): el calentamiento del TTS tarda lo mismo y tapa la carga del modelo.
     */
    private suspend fun createVoiceResources(): VoiceResources =
        supervisorScope {
            val startedAt = TimeSource.Monotonic.markNow()
            val pendingSpeaker = async { createWarmSpeaker() }
            val pendingSpotter = async { createKeywordSpotter() }
            val spotter = attempt { pendingSpotter.await() }
            val speaker = attempt { pendingSpeaker.await() }
            val readySpotter = spotter.getOrNull()
            val readySpeaker = speaker.getOrNull()
            if (readySpotter != null && readySpeaker != null) {
                Log.i(TAG, "TTS y modelo preparados en ${startedAt.elapsedNow().inWholeMilliseconds} ms")
                return@supervisorScope VoiceResources(readySpeaker, readySpotter)
            }
            readySpotter?.close()
            readySpeaker?.close()
            throw checkNotNull(spotter.exceptionOrNull() ?: speaker.exceptionOrNull())
        }

    /** Como runCatching, pero solo con Exception y sin tragarse las cancelaciones. */
    private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun createWarmSpeaker(): AndroidSpeaker {
        val speaker = AndroidSpeaker.create(context)
        try {
            speaker.warmUp()
        } catch (e: Exception) {
            speaker.close()
            throw e
        }
        return speaker
    }

    /** Carga el modelo y crea el motor de Vosk. En builds debuggable lo envuelve con el disparador de debug. */
    private suspend fun createKeywordSpotter(): KeywordSpotter {
        // Cargar el modelo y crear el reconocedor es código nativo: fuera del hilo principal.
        val engine =
            withContext(Dispatchers.IO) {
                VoskKeywordSpotter.create(VoskModelLoader(context).load(), AudioRecordSource.SAMPLE_RATE)
            }
        if (!debuggable) return engine
        return TriggerableKeywordSpotter(engine).also { triggerable = it }
    }

    fun createBeepPlayer(): BeepPlayer = BeepPlayer()

    /** El texto de la orden se loguea solo en builds debuggable (NF4). */
    fun createSpeechToText(): SpeechToText = AndroidSpeechToText(context, logText = debuggable)

    private companion object {
        const val TAG = "Morgana"
    }
}
