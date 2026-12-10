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

## 6.1b, renombre interno a Morgana (2026-12-09)

Cambios: package y applicationId `com.luiscoronel.morgana`, clases `Morgana*`, `Theme.Morgana`, tag de log `Morgana`, acciones de los Intent, canales `morgana_service` y `morgana_errors`, `rootProject.name` y grupo de tareas de Gradle, `tools/ronda.sh`. Los tests de `VoskResultParserTest` pasan a palabras de la gramática actual ("morgana", "oye morgana", "[unk] morena").

Control: `./gradlew clean` y después `assembleDebug test lint ktlintCheck`: 41 tests y 0 fallos; lint con 0 errores y 14 avisos. El aviso nuevo es `NewerVersionAvailable` del plugin de ktlint (15.0.0), una versión publicada afuera, anotada en Pendientes. En el APK solo hay clases `com/luiscoronel/morgana`. El usuario desinstaló `com.luiscoronel.halley` en los dos teléfonos antes de instalar.

| Prueba | Samsung A34 (20:37) | Motorola G22 (20:33) |
|---|---|---|
| Paquete instalado | solo `com.luiscoronel.morgana` | solo `com.luiscoronel.morgana` |
| Canales (`dumpsys notification`) | `morgana_service`, `morgana_errors` | `morgana_service`, `morgana_errors` |
| Detección de "Morgana" | 5/5, sin falsas | 5/5, sin falsas |
| Pausar → micrófono liberado | 102 ms | 149 ms |
| Reanudar → micrófono abierto | 23 ms | 27 ms |
| Cerrar | servicio destruido y pipeline cerrado | servicio destruido y pipeline cerrado |
| Audio | 0 desbordes; atraso 130–182 ms, pendiente HW máx 40 de 200 ms (igual que en el spike) | 0 desbordes; atraso 70–84 ms; tras reanudar, bloque de 140 ms y pendiente máx 48 de 200 ms, recuperado |
| Primera apertura del micrófono | normal | normal: 181 ms hasta `logInputInfo()`, sin el desborde del 6.2 |
| TTS, primera respuesta | 207 ms hasta empezar a hablar | 2791 ms (en frío); después 10–33 ms |
| Beep terminado tras la detección | 366–406 ms | 309–374 ms |

Observaciones:
- El TTS en frío pesa sobre todo en el Motorola; el beep tardío y el TTS en frío van en la parte 2 del 1.2b.2b.
- El desborde de la primera apertura no se repitió: no pasa siempre.
- En los dos teléfonos el micrófono había quedado concedido como "Solo esta vez" (`ONE_TIME` en `dumpsys package`). El usuario lo cambió a "Mientras la app está en uso". Queda en Pendientes para el onboarding.
- Sync de Android Studio (cambió `rootProject.name`): sin errores.
