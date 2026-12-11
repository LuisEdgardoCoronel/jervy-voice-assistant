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
import com.luiscoronel.morgana.system.ServiceStatus
import com.luiscoronel.morgana.system.errorMessageFor
import com.luiscoronel.morgana.ui.theme.MorganaTheme

@Composable
fun MainScreen(
    status: ServiceStatus,
    voiceState: Prepared.State,
    permissionsMissing: Boolean,
    onActivate: () -> Unit,
    onRetry: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    // Solo en builds de debug (1.2b.2a): null oculta el botón.
    onSimulateDetection: (() -> Unit)? = null,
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
        when (status) {
            ServiceStatus.STOPPED -> ActivateControls(voiceState, onActivate, onRetry)
            ServiceStatus.ACTIVE -> Button(onClick = onPause) { Text(stringResource(R.string.action_pause)) }
            ServiceStatus.PAUSED -> Button(onClick = onResume) { Text(stringResource(R.string.action_resume)) }
        }
        if (onSimulateDetection != null && status == ServiceStatus.ACTIVE) {
            OutlinedButton(onClick = onSimulateDetection) {
                Text(stringResource(R.string.action_simulate_detection))
            }
        }
        if (permissionsMissing) {
            Text(
                text = stringResource(R.string.permissions_missing),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Activar se habilita recién con el TTS y el modelo preparados (R1). */
@Composable
private fun ActivateControls(
    voiceState: Prepared.State,
    onActivate: () -> Unit,
    onRetry: () -> Unit,
) {
    Button(onClick = onActivate, enabled = voiceState == Prepared.State.Ready) {
        Text(stringResource(R.string.action_activate))
    }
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

        Prepared.State.Ready -> {
            Unit
        }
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
            onActivate = {},
            onRetry = {},
            onPause = {},
            onResume = {},
        )
    }
}
