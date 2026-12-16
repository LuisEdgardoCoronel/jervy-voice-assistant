package com.luiscoronel.morgana

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.luiscoronel.morgana.core.lifecycle.Prepared
import com.luiscoronel.morgana.core.lifecycle.shouldAutoActivate
import com.luiscoronel.morgana.system.MorganaService
import com.luiscoronel.morgana.system.ServiceStatus
import com.luiscoronel.morgana.ui.MainScreen
import com.luiscoronel.morgana.ui.theme.MorganaTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Al abrirse prepara la voz y el modelo, pide los permisos que falten y, con todo listo, activa a
 * Morgana sola (R1). "Apagar" detiene el servicio y cierra la pantalla; si el servicio se detiene por
 * otro lado (Cerrar en la notificación, error), la pantalla también se cierra.
 */
class MainActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as MorganaApplication).container

    /** Mínimo para arrancar el servicio. El onboarding completo de permisos es R10 (etapa 3). */
    private val requiredPermissions: Array<String> =
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

    private val permissionsGranted = MutableStateFlow(false)

    /** Se pidieron y no se concedieron: la pantalla muestra el aviso y "Dar permisos". */
    private val permissionsMissing = MutableStateFlow(false)

    /** Ya se activó sola en esta apertura de la pantalla. Sobrevive a la rotación. */
    private var autoActivated = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshPermissions(afterRequest = true)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        autoActivated = savedInstanceState?.getBoolean(KEY_AUTO_ACTIVATED) ?: false
        // TTS y modelo se preparan al abrir la pantalla; si el proceso ya los tenía listos, no hace nada.
        container.voice.screenOpened()
        refreshPermissions(afterRequest = false)
        // Se piden en paralelo con la preparación (el TTS y el modelo no los necesitan). Tras una
        // rotación no se vuelven a pedir: el resultado del pedido en curso llega igual.
        val stopped = container.serviceStatus.value == ServiceStatus.STOPPED
        if (stopped && !permissionsGranted.value && savedInstanceState == null) {
            permissionLauncher.launch(requiredPermissions)
        }
        activateWhenReady()
        closeWhenServiceStops()
        setContent {
            MorganaTheme {
                val status by container.serviceStatus.collectAsState()
                val voiceState by container.voice.state.collectAsState()
                val missing by permissionsMissing.collectAsState()
                val phase by container.assistantPhase.collectAsState()
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MainScreen(
                        status = status,
                        voiceState = voiceState,
                        permissionsMissing = missing,
                        onPowerOff = ::powerOff,
                        onRetry = container.voice::prepare,
                        onGrantPermissions = { permissionLauncher.launch(requiredPermissions) },
                        modifier = Modifier.padding(innerPadding),
                        onSimulateDetection = if (isDebuggable()) container::simulateDetection else null,
                        debugPhase = if (isDebuggable()) phase else null,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Pueden haberse concedido desde los ajustes mientras la pantalla no estaba visible.
        refreshPermissions(afterRequest = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AUTO_ACTIVATED, autoActivated)
    }

    override fun onDestroy() {
        // Solo si se cerró de verdad (Apagar, o el servicio se detuvo), no si se recrea (rotación):
        // libera TTS y modelo si el servicio no los está usando. Atrás no llega acá: desde Android 12
        // manda la pantalla al fondo, igual que inicio.
        if (isFinishing) container.voice.screenClosed()
        super.onDestroy()
    }

    /**
     * Activa a Morgana cuando se cumple [shouldAutoActivate], pero solo con la pantalla visible:
     * Android no deja arrancar el servicio de micrófono desde segundo plano. Si la app pasa a segundo
     * plano mientras prepara, se activa al volver.
     */
    private fun activateWhenReady() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(container.serviceStatus, container.voice.state, permissionsGranted) { status, voice, granted ->
                    shouldAutoActivate(
                        serviceStopped = status == ServiceStatus.STOPPED,
                        voiceReady = voice == Prepared.State.Ready,
                        permissionsGranted = granted,
                        alreadyActivated = autoActivated,
                    )
                }.first { it }
                activate()
            }
        }
    }

    /** Si el servicio corría y se detiene (Apagar, Cerrar en la notificación o un error), se cierra la pantalla. */
    private fun closeWhenServiceStops() {
        lifecycleScope.launch {
            var wasRunning = false
            container.serviceStatus.collect { status ->
                if (status != ServiceStatus.STOPPED) {
                    wasRunning = true
                } else if (wasRunning) {
                    finish()
                }
            }
        }
    }

    private fun activate() {
        autoActivated = true
        // Reservados a nombre del servicio antes de arrancarlo: si se cierra la pantalla enseguida,
        // TTS y modelo no se liberan antes de que el servicio los tome.
        val voice = container.voice
        voice.reserveForService()
        try {
            ContextCompat.startForegroundService(this, serviceIntent(MorganaService.ACTION_START))
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (Android 12+) si la app ya pasó a segundo plano.
            Log.w(TAG, "No se pudo activar; se reintenta al volver a la pantalla", e)
            voice.release()
            autoActivated = false
        }
    }

    private fun powerOff() {
        // Con autoActivated el arranque puede estar en camino aunque el estado todavía diga STOPPED.
        if (autoActivated || container.serviceStatus.value != ServiceStatus.STOPPED) {
            startService(serviceIntent(MorganaService.ACTION_STOP))
        }
        finish()
    }

    private fun refreshPermissions(afterRequest: Boolean) {
        val granted = hasRequiredPermissions()
        permissionsGranted.value = granted
        if (granted) {
            permissionsMissing.value = false
        } else if (afterRequest) {
            permissionsMissing.value = true
        }
    }

    private fun hasRequiredPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun isDebuggable(): Boolean = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun serviceIntent(action: String) = Intent(this, MorganaService::class.java).setAction(action)

    private companion object {
        const val TAG = "Morgana"
        const val KEY_AUTO_ACTIVATED = "autoActivated"
    }
}
