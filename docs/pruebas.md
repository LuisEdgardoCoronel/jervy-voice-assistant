# Pruebas a mano por paso

Registro de las pruebas en los teléfonos después del spike. Las del spike (etapa 1 y paso 6.2) están en `spike-wake-word.md`.

## 6.1a, renombre visible a Morgana (2026-12-09)

Cambios: textos de `strings.xml` (nombre de la app, canal y notificación, estados en femenino, título del error) y la Spec. Lo interno sigue como Halley hasta el 6.1b.

Control: `./gradlew test` con 41 tests y 0 fallos; `lint ktlintCheck` con 0 errores y 13 avisos, todos ya anotados en Pendientes.

| Prueba | Samsung A34 | Motorola G22 |
|---|---|---|
| Nombre en el lanzador | Morgana | Morgana |
| Estados en la app (apagada / activa / en pausa) | bien | bien |
| Notificación fija (escuchando / en pausa) | bien | bien |
| Canal en Ajustes ("Servicio de Morgana", sin reinstalar) | bien | bien |
| Detección de "Morgana" | 5/5 | bien |

En el Samsung, un intento mal pronunciado salió como "órgano" (distractora) y no activó, que es lo correcto.
