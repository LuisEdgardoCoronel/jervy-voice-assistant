package com.luiscoronel.morgana.core.lifecycle

/**
 * Si la pantalla tiene que activar a Morgana sola (R1): con el servicio apagado, la voz y el modelo
 * listos, los permisos concedidos y una sola vez por apertura de la pantalla.
 *
 * Que la pantalla esté visible no entra acá: la pantalla solo lo evalúa mientras está visible,
 * porque Android no deja arrancar el servicio de micrófono desde segundo plano.
 */
fun shouldAutoActivate(
    serviceStopped: Boolean,
    voiceReady: Boolean,
    permissionsGranted: Boolean,
    alreadyActivated: Boolean,
): Boolean = serviceStopped && voiceReady && permissionsGranted && !alreadyActivated
