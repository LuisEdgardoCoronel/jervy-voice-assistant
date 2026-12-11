package com.luiscoronel.morgana.core.lifecycle

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoActivationTest {
    private fun activate(
        serviceStopped: Boolean = true,
        voiceReady: Boolean = true,
        permissionsGranted: Boolean = true,
        alreadyActivated: Boolean = false,
    ) = shouldAutoActivate(serviceStopped, voiceReady, permissionsGranted, alreadyActivated)

    @Test
    fun `apagada, lista y con permisos se activa`() {
        assertTrue(activate())
    }

    @Test
    fun `si el servicio ya corre no vuelve a activar`() {
        assertFalse(activate(serviceStopped = false))
    }

    @Test
    fun `mientras prepara o si fallo la preparacion no se activa`() {
        assertFalse(activate(voiceReady = false))
    }

    @Test
    fun `sin permisos no se activa`() {
        assertFalse(activate(permissionsGranted = false))
    }

    @Test
    fun `se activa una sola vez por apertura de la pantalla`() {
        assertFalse(activate(alreadyActivated = true))
    }
}
