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

## 2a (parte 2 del 1.2b.2b), release con R8 firmado con la clave de debug (2026-12-09)

Cambios: `signingConfig` de debug en `release` (temporal hasta la etapa 8); R8 completo, sin `packageScope`; reglas `-keep` de JNA (FAQ oficial, "JNA on Android", con `-dontwarn java.awt.*`) y de Vosk (`org.vosk.**`) en `app/src/main/keepRules/rules.keep`. Se instala con `adb install -r` encima del debug (mismo certificado `CN=Android Debug`).

**Primer intento (Motorola, 21:41), con el `packageScope` del template** (`androidx.**`, `kotlin.**`, `kotlinx.**`): la app crasheaba al arrancar, antes de nuestro código, en `EmojiCompatInitializer`:
`IllegalAccessError: Class kotlin.collections.f extended by class ya is inaccessible`. Según el mapping, R8 (9.5.29) movió al paquete raíz parte de la cadena de herencia interna de `CollectionsKt` (`CollectionsKt__IteratorsJVMKt` → `ya`) y dejó en `kotlin.collections` otra parte (`CollectionsKt__CollectionsKt` → `kotlin.collections.f`), que es package-private. Se reinstaló el debug antes del segundo intento.

**Segundo intento, R8 completo.** APK release 51,8 MB (debug 84,7 MB; dex 1,7 MB contra más de 32 MB). En el mapping, de JNA y Vosk solo se renombraron lambdas sintéticas, `com.sun.jna.internal.Cleaner` y `ReflectionUtils`; la API que usa el código nativo quedó intacta. Paquete instalado sin `DEBUGGABLE`.

| Prueba | Samsung A34 (22:28) | Motorola G22 (22:00) |
|---|---|---|
| Arranque de la app | sin crash | sin crash |
| "Simular detección" (solo debug) | no aparece | no aparece |
| Carga del modelo de Vosk (JNA) | bien: copiado/verificado en 12 ms, cargado en 875 ms | bien: copiado/verificado en 17 ms, cargado en 2145 ms |
| Detección de "Morgana" | 5/5, sin falsas (un `Vosk final: "morgan"` a las 22:28:23, que no activó) | 6/6, sin falsas |
| Pausar → micrófono liberado | 169 ms | 91 ms (pausa en ESPERANDO_PALABRA); pausa durante el "hola": se cortó la respuesta |
| Reanudar → micrófono abierto | no se probó (pausa y después cierre) | 61 ms |
| Cerrar | servicio destruido y pipeline cerrado (40 ms después) | servicio destruido y pipeline cerrado (146 ms después) |
| Audio | 0 desbordes; atraso 136–163 ms, pendiente HW máx 22 de 200 ms | 0 desbordes; atraso 70–91 ms, pendiente HW máx 20 de 200 ms |
| Primera apertura del micrófono | normal: 27 ms en abrir, 28 ms hasta `logInputInfo()` | normal: 24 ms en abrir, 61 ms hasta `logInputInfo()` |
| TTS inicializado | 838 ms (en paralelo con el modelo) | 1646 ms (en paralelo con el modelo) |
| TTS, primera respuesta | 220 ms hasta empezar a hablar; después 5–8 ms | 2650 ms hasta empezar a hablar (en frío); después 9–17 ms |
| Respuesta terminada tras la detección | 1296 ms la primera; después 1041–1107 ms | 3655 ms la primera; después 1012–1080 ms |
| Beep terminado tras la detección | 359–399 ms | 302–335 ms |

Observaciones:
- Los tiempos en release son parecidos a los del debug en el 6.1b (Motorola: beep 309–374 ms, TTS frío 2791 ms; Samsung: beep 366–406 ms, TTS frío 207 ms): el build debuggable no explicaba ni el beep ni el TTS frío. Son la base para el 2b y el 2c.
- En todas las detecciones, `Micrófono liberado` se loguea antes de `Palabra clave detectada`: coincide con la hipótesis de que `first()` espera que se suelte el micrófono (se mide en el 2c).
- En el Samsung no se probó reanudar: se pausó y se cerró. Reanudar es el mismo código que en el Motorola, donde anduvo.

## 2b-0 (parte 2 del 1.2b.2b), saludo al activar y primera apertura del micrófono (2026-12-10)

Cambios: al quedar listos el TTS y el modelo, Morgana saluda según la hora (`DayPeriod` en `:core`, con test) y abre el micrófono al terminar; una sola vez por activación. Se sacó `logInputInfo()` de `AudioRecordSource`, que corría entre `startRecording()` y la primera lectura. Release (R8, firmado con la clave de debug), instalado en el Motorola a las 18:00:28. Entre prueba y prueba se mató el proceso con `am force-stop` (autorizado solo para estas tres) para que cada una fuera la primera apertura del proceso. 46 tests sin fallos; lint sin avisos nuevos.

Motorola G22, desde el START:

| | Prueba 1 (18:04) | Prueba 2 (18:49) | Prueba 3 (18:52) |
|---|---|---|---|
| TTS inicializado (en paralelo con el modelo) | 1128 ms | 869 ms | 804 ms |
| Modelo de Vosk cargado | 2111 ms | 2105 ms | 1760 ms |
| Primera frase del TTS (saludo), de pedirla a que suene | 4966 ms | 4693 ms | 4413 ms |
| De Activar a que empieza el saludo | 7,2 s | 6,9 s | 6,2 s |
| De Activar al micrófono abierto | 9,6 s | 9,2 s | 8,6 s |
| Primera apertura: atraso / pendiente HW máx | 104–107 ms / 24 de 200 ms | 94–97 ms / 24 de 200 ms | 71–74 ms / 4 de 200 ms |
| Desborde | no | no | no |
| Primera respuesta a "Morgana" (TTS empieza / respuesta terminada) | 245 / 1232 ms | 215 / 1219 ms | 275 / 1307 ms |
| Beep terminado tras la detección | 306 ms | 326 ms | 359 ms |

Observaciones:
- Primera apertura del micrófono: sin desborde en las tres (antes ~900 ms de atraso con `DESBORDE`, 2026-12-09). La hipótesis de `logInputInfo()` se confirma; el pendiente queda cerrado.
- El saludo calienta el TTS: la primera respuesta a "Morgana" pasó de 3655 ms (2a) a ~1,2–1,3 s. Todavía no del todo caliente: 215–275 ms hasta empezar a hablar, contra 9–17 ms después.
- **Problema:** el silencio entre Activar y el saludo es de 6–7 s, peor que antes (el primer sonido era el beep a ~2,3 s). Casi todo es la primera frase del TTS en frío (4,4–5 s; en el 2a, 2650 ms en la primera respuesta). Se ataca en el 2b-2 (preparar TTS y modelo al abrir la app).
- No se probaron pausar o cerrar durante el saludo ni pausar durante la carga, ni nada en el Samsung: el flujo del saludo cambia en el 2b-2 y esas pruebas se hacen ahí.

## 2b-2 (parte 2 del 1.2b.2b), voz y modelo preparados al abrir la app (2026-12-10)

Cambios: TTS (calentado con una frase a volumen 0) y modelo de Vosk se preparan en paralelo al abrir la pantalla, en el `AppContainer` (`Prepared` en `:core`, 11 tests), compartidos con el servicio; Activar deshabilitado con animación y "Preparando la voz…" hasta que están listos; si falla, error y "Reintentar". Al activar: saludo "… Hablame después del bip." → bip → micrófono. La pantalla reserva los recursos a nombre del servicio antes de arrancarlo (atrás justo después de Activar). 57 tests sin fallos; lint sin avisos nuevos. Release instalado en el Motorola a las 21:22:44 (el Samsung no estaba conectado).

Motorola G22 (21:59–22:15):

| | Primera apertura en frío (21:59) | Reapertura tras liberar (22:15) |
|---|---|---|
| TTS inicializado | 2635 ms | 987 ms |
| Modelo de Vosk cargado | 3907 ms | 2185 ms |
| Frase de calentamiento (volumen 0): empieza a sonar | 8525 ms | 5420 ms |
| TTS y modelo preparados (lo que dura la animación) | 12 230 ms | 7328 ms |
| Saludo: de START a que empieza a hablar | 292 ms | 252 ms |
| Saludo terminado / micrófono abierto, desde START | 3297 / ~3,6 s | 3251 / ~3,5 s |
| Primera respuesta a "Morgana" (TTS empieza / respuesta terminada) | — | 7 / 986 ms |

Observaciones:
- El silencio después de Activar desapareció: el saludo empieza a 250–300 ms (en el 2b-0, 6–7 s). La primera respuesta a "Morgana" sale con el TTS caliente del todo (7 ms, 986 ms en total). El usuario confirma que se puede hablar apenas termina el mensaje y que detecta al instante.
- La espera pasó a la pantalla de preparación: 12,2 s en la primera apertura en frío y 7,3 s en la reapertura. En frío, TTS y modelo tardan más que por separado (TTS 2635 contra ~900 ms y modelo 3907 contra ~2100 ms en el 2b-0): compiten por la CPU con la frase de calentamiento.
- Cerrar desde la notificación con la app abierta (22:00:03): no liberó los recursos; la activación siguiente (22:00:05) saludó a 5 ms, sin preparar.
- Cerrar con la pantalla cerrada (22:00:15): `TTS y modelo liberados` a las 22:00:17.113, 1,47 s después de `Servicio destruido` (en el 2a, el cierre completo del pipeline tardaba 40–146 ms). Queda en Pendientes.
- Pausa con el micrófono abierto: micrófono liberado en 68–165 ms.
- El usuario probó la lista completa (atrás sin activar, inicio, atrás justo después de Activar, pausa y cierre durante el saludo) y anduvo bien, pero el log no alcanza para separar cada caso: no hay una pausa durante el saludo ni una liberación por atrás sin activar distinguibles. Esos casos y el Samsung se vuelven a probar en el 2b-3, que cambia la activación.
