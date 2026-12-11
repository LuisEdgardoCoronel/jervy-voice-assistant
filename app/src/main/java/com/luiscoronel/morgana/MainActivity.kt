package com.luiscoronel.morgana

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.luiscoronel.morgana.system.MorganaService
import com.luiscoronel.morgana.ui.MainScreen
import com.luiscoronel.morgana.ui.theme.MorganaTheme

class MainActivity : ComponentActivity() {
    /** Mínimo para arrancar el servicio. El onboarding completo de permisos es R10 (etapa 3). */
    private val requiredPermissions: Array<String> =
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MorganaApplication).container
        // TTS y modelo se preparan al abrir la pantalla; si el proceso ya los tenía listos, no hace nada.
        container.voice.screenOpened()
        setContent {
            MorganaTheme {
                val status by container.serviceStatus.collectAsState()
                val voiceState by container.voice.state.collectAsState()
                var permissionsMissing by remember { mutableStateOf(false) }
                val permissionLauncher =
                    rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions(),
                    ) { results ->
                        permissionsMissing = !results.values.all { it }
                        if (!permissionsMissing) startMorganaService()
                    }
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MainScreen(
                        status = status,
                        voiceState = voiceState,
                        permissionsMissing = permissionsMissing,
                        onActivate = {
                            if (hasRequiredPermissions()) {
                                permissionsMissing = false
                                startMorganaService()
                            } else {
                                permissionLauncher.launch(requiredPermissions)
                            }
                        },
                        onRetry = container.voice::prepare,
                        onPause = { sendServiceAction(MorganaService.ACTION_PAUSE) },
                        onResume = { sendServiceAction(MorganaService.ACTION_RESUME) },
                        modifier = Modifier.padding(innerPadding),
                        onSimulateDetection = if (isDebuggable()) container::simulateDetection else null,
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        // Solo si se cerró de verdad (atrás), no si se recrea (rotación): libera TTS y modelo si el
        // servicio no los está usando.
        if (isFinishing) (application as MorganaApplication).container.voice.screenClosed()
        super.onDestroy()
    }

    private fun hasRequiredPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun isDebuggable(): Boolean = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun startMorganaService() {
        // Reservados a nombre del servicio antes de arrancarlo: si se cierra la pantalla enseguida
        // (atrás justo después de Activar), TTS y modelo no se liberan antes de que el servicio los tome.
        val voice = (application as MorganaApplication).container.voice
        voice.reserveForService()
        try {
            ContextCompat.startForegroundService(this, serviceIntent(MorganaService.ACTION_START))
        } catch (e: RuntimeException) {
            voice.release()
            throw e
        }
    }

    private fun sendServiceAction(action: String) {
        startService(serviceIntent(action))
    }

    private fun serviceIntent(action: String) = Intent(this, MorganaService::class.java).setAction(action)
}
