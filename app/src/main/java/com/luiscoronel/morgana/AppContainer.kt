package com.luiscoronel.morgana

import android.content.Context
import android.content.pm.ApplicationInfo
import com.luiscoronel.morgana.audio.AndroidSpeaker
import com.luiscoronel.morgana.audio.AudioRecordSource
import com.luiscoronel.morgana.audio.BeepPlayer
import com.luiscoronel.morgana.audio.VoskKeywordSpotter
import com.luiscoronel.morgana.audio.VoskModelLoader
import com.luiscoronel.morgana.core.pipeline.AudioSource
import com.luiscoronel.morgana.core.pipeline.KeywordSpotter
import com.luiscoronel.morgana.core.pipeline.TriggerableKeywordSpotter
import com.luiscoronel.morgana.system.ServiceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Inyección de dependencias manual: un único contenedor por proceso, creado en [MorganaApplication].
 *
 * Las fábricas crean piezas cuyo dueño es quien las pide (el servicio): él las cierra.
 */
class AppContainer(
    private val context: Context,
) {
    private val mutableServiceStatus = MutableStateFlow(ServiceStatus.STOPPED)
    val serviceStatus: StateFlow<ServiceStatus> = mutableServiceStatus.asStateFlow()

    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Motor en uso con el disparador de debug; null en release o si el servicio no arrancó. */
    @Volatile
    private var triggerable: TriggerableKeywordSpotter? = null

    fun updateServiceStatus(status: ServiceStatus) {
        mutableServiceStatus.value = status
    }

    /** Botón de debug "Simular detección". En release no hace nada. */
    fun simulateDetection() {
        triggerable?.trigger()
    }

    fun createAudioSource(): AudioSource = AudioRecordSource(context)

    /** Carga el modelo y crea el motor de Vosk. En builds debuggable lo envuelve con el disparador de debug. */
    suspend fun createKeywordSpotter(): KeywordSpotter {
        // Cargar el modelo y crear el reconocedor es código nativo: fuera del hilo principal.
        val engine =
            withContext(Dispatchers.IO) {
                VoskKeywordSpotter.create(VoskModelLoader(context).load(), AudioRecordSource.SAMPLE_RATE)
            }
        if (!debuggable) return engine
        return TriggerableKeywordSpotter(engine).also { triggerable = it }
    }

    suspend fun createSpeaker(): AndroidSpeaker = AndroidSpeaker.create(context)

    fun createBeepPlayer(): BeepPlayer = BeepPlayer()
}
