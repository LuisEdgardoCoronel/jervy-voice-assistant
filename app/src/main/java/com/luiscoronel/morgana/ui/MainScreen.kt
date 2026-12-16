package com.luiscoronel.morgana.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.luiscoronel.morgana.R
import com.luiscoronel.morgana.core.lifecycle.Prepared
import com.luiscoronel.morgana.core.state.Phase
import com.luiscoronel.morgana.system.ServiceStatus
import com.luiscoronel.morgana.system.errorMessageFor
import com.luiscoronel.morgana.ui.theme.MorganaTheme

/**
 * Pantalla principal (R1): Morgana se activa sola cuando la voz y el modelo están listos, así que no
 * hay botón para activar. Pausar y reanudar están en la notificación; acá solo "Apagar".
 */
@Composable
fun MainScreen(
    status: ServiceStatus,
    voiceState: Prepared.State,
    permissionsMissing: Boolean,
    onPowerOff: () -> Unit,
    onRetry: () -> Unit,
    onGrantPermissions: () -> Unit,
    modifier: Modifier = Modifier,
    // Solo en builds de debug (1.2b.2a): null oculta el botón.
    onSimulateDetection: (() -> Unit)? = null,
    // Solo en builds de debug (2.2c): la fase del orquestador; null la oculta.
    debugPhase: Phase? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text =
                stringResource(
                    when (status) {
                        ServiceStatus.STOPPED -> R.string.status_stopped
                        ServiceStatus.ACTIVE -> R.string.status_active
                        ServiceStatus.PAUSED -> R.string.status_paused
                    },
                ),
            style = MaterialTheme.typography.titleLarge,
        )
        if (debugPhase != null) {
            Text(
                text = stringResource(R.string.debug_phase, debugPhase.name),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (status == ServiceStatus.STOPPED) PreparationStatus(voiceState, onRetry)
        if (permissionsMissing) {
            Text(
                text = stringResource(R.string.permissions_missing),
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(onClick = onGrantPermissions) { Text(stringResource(R.string.action_grant_permissions)) }
        }
        if (onSimulateDetection != null && status == ServiceStatus.ACTIVE) {
            OutlinedButton(onClick = onSimulateDetection) {
                Text(stringResource(R.string.action_simulate_detection))
            }
        }
        Button(onClick = onPowerOff) { Text(stringResource(R.string.action_power_off)) }
    }
}

/** Mientras se preparan la voz y el modelo: animación; si falla, el error y "Reintentar". */
@Composable
private fun PreparationStatus(
    voiceState: Prepared.State,
    onRetry: () -> Unit,
) {
    when (voiceState) {
        Prepared.State.Idle, Prepared.State.Preparing -> {
            CircularProgressIndicator()
            Text(stringResource(R.string.status_preparing))
        }

        is Prepared.State.Failed -> {
            Text(
                text = stringResource(errorMessageFor(voiceState.error)),
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }

        // Listo: la pantalla activa a Morgana enseguida, no hay nada que mostrar.
        Prepared.State.Ready -> {}
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    MorganaTheme {
        MainScreen(
            status = ServiceStatus.STOPPED,
            voiceState = Prepared.State.Preparing,
            permissionsMissing = true,
            onPowerOff = {},
            onRetry = {},
            onGrantPermissions = {},
        )
    }
}
