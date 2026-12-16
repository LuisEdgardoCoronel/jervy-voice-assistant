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

## 2b-3 (parte 2 del 1.2b.2b), activación automática y botón "Apagar" (2026-12-11)

Cambios: al terminar la preparación, con los permisos concedidos y la pantalla visible, Morgana se activa sola (`shouldAutoActivate` en `:core`, 5 tests); sin botón Activar, con "Apagar" (detiene, libera y cierra la pantalla); Cerrar en la notificación también cierra la pantalla. Saludo "… Te escucho." sin bip después; el micrófono se abre al terminar de hablar. La liberación de la voz y el modelo corre fuera del hilo principal. Preparación en paralelo, medida contra en secuencia. 62 tests sin fallos; lint sin avisos nuevos.

Qué se probó en cada teléfono:

| Prueba | Motorola G22 (Android 12) | Samsung A34 (Android 16) |
|---|---|---|
| Paralelo contra secuencia | sí | no |
| Apertura en frío | sí | sí |
| Reabrir con Morgana activa | sí | no |
| Inicio durante la preparación | sí | sí |
| Atrás durante la preparación | sí (igual que inicio) | no |
| Apagar con Morgana activa | sí | sí |
| Apagar durante el saludo | sí | no |
| Apagar durante la preparación | sí | no |
| Cerrar desde la notificación con la app abierta | sí | sí |
| Pausar después del saludo | sí | no |
| Pausar durante el saludo | sí | sí |
| Primera vez sin permisos | sí (micrófono) | sí (micrófono y notificaciones) |
| Permisos denegados | sí | no |

Todas las pruebas hechas dieron bien.

### Preparación en paralelo contra en secuencia (2026-12-11)

Release (R8, firmado con la clave de debug) en el Motorola G22, con dos APK que solo difieren en la forma de preparar: en paralelo (TTS con su calentamiento y modelo a la vez, como en el 2b-2) y en secuencia (primero el modelo, después el TTS y su calentamiento). Tres aperturas en frío con cada uno, con `am force-stop` entre apertura y apertura (autorizado para esta prueba); en cada una el usuario solo abrió la app y esperó el saludo. Logs: `docs/logs/2026-12-11-2b3-preparacion-paralelo-motorola.log` y `docs/logs/2026-12-11-2b3-preparacion-secuencia-motorola.log`.

| | Paralelo 1 (17:58) | Paralelo 2 (17:59) | Paralelo 3 (18:01) | Secuencia 1 (18:02) | Secuencia 2 (18:03) | Secuencia 3 (18:04) |
|---|---|---|---|---|---|---|
| Modelo de Vosk cargado | 2569 ms | 2009 ms | 2011 ms | 1962 ms | 1927 ms | 1938 ms |
| TTS inicializado | 2218 ms | 940 ms | 909 ms | 824 ms | 795 ms | 795 ms |
| Frase de calentamiento: empieza a sonar | 8051 ms | 5313 ms | 5330 ms | 5354 ms | 5283 ms | 5257 ms |
| TTS calentado | 8936 ms | 6043 ms | 6060 ms | 6071 ms | 6013 ms | 5986 ms |
| **TTS y modelo preparados** | **11 333 ms** | **7185 ms** | **7158 ms** | **9052 ms** | **8926 ms** | **8909 ms** |
| Saludo: de START a que empieza a hablar | 302 ms | 272 ms | 278 ms | 277 ms | 281 ms | 266 ms |
| Saludo terminado, desde START | 2631 ms | 2617 ms | 2599 ms | 2596 ms | 2630 ms | 2603 ms |
| Micrófono abierto, después del saludo | 116 ms | 87 ms | 105 ms | 64 ms | 69 ms | 81 ms |

En secuencia, el TTS y el calentamiento se miden desde que termina el modelo.

Observaciones:
- **En paralelo termina antes:** ~7,2 s contra ~8,9 s. Queda en paralelo y se saca el camino en secuencia.
- La frase de calentamiento tarda ~5,3 s en empezar a sonar aunque no compita con nada (en secuencia corre sola). La competencia por la CPU no explica la espera: la explica la primera frase del TTS. En paralelo la carga del modelo (~2 s) queda tapada; en secuencia se suma.
- La apertura Paralelo 1 (11,3 s, TTS inicializado en 2218 ms) es la única lenta, y fue la primera del día. Secuencia 1, también recién instalado, no tuvo ese salto. Probablemente el motor de TTS de Google estaba frío; no se comprobó.
- Lo que pasa después es igual en las seis: sin bip después del saludo, micrófono abierto en 27–47 ms y sin desbordes (Paralelo 1: atraso 101–106 ms, pendiente HW máx 24 de 200 ms).

### Pruebas a mano en el Motorola (2026-12-11)

Release con la preparación en paralelo, instalado a las 18:16. Log de Morgana (nivel Info): `docs/logs/2026-12-11-2b3-pruebas-motorola.log`. Los eventos del servicio (`onStartCommand`, `Servicio destruido`, en Debug) y del sistema (cambios de foco, `moveTaskToBack`, diálogo de permisos, procesos terminados) se leyeron del logcat completo durante las pruebas; no quedaron guardados porque el Motorola se desconectó antes de copiarlos.

| Prueba | Hora | Resultado |
|---|---|---|
| Apertura en frío | 18:36:57 | Bien. Preparación 11 268 ms; se activó sola; saludo a 301 ms del START, terminado a 2634 ms, sin bip; micrófono abierto ~105 ms después. "Morgana": bip a 318 ms, TTS a 13 ms, respuesta terminada a 1034 ms. |
| Reabrir con Morgana activa | 18:39:30–18:39:50 | Bien. Inicio a las 18:39:41 (el servicio siguió); al volver, la misma pantalla sin "Preparando la voz…" ni saludo. |
| Apagar con Morgana activa | 18:37:15, 18:38:53, 18:48:36, 19:00:15, 19:00:54 | Bien. Servicio detenido, notificación y pantalla cerradas; micrófono liberado en ~0,1–0,2 s. |
| Inicio durante la preparación | 18:48:54–18:49:24 | Bien. La preparación terminó en segundo plano (18:49:01) sin arrancar el servicio; al volver se activó enseguida (saludo a 261 ms). |
| Cerrar desde la notificación con la app abierta | 18:50:17 | Bien. Servicio detenido y pantalla cerrada (al subir la notificación apareció el inicio); la apertura siguiente volvió a preparar. |
| Pausar después del saludo | 18:52:59 | Bien. Al reanudar (18:53:11) no saludó y el micrófono se abrió en 37 ms. |
| Pausar durante el saludo | 18:59:13 | Bien. Pausa a 1,8 s de empezar el saludo (sin `Saludo terminado`); al reanudar (18:59:19) no saludó y el micrófono se abrió en 53 ms. |
| Atrás durante la preparación | 19:00:27, 19:22:45 | Igual que inicio: `moveTaskToBack`, la pantalla no se cierra y la voz y el modelo no se liberan; no se activa en segundo plano y al volver se activa enseguida. Comportamiento de Android 12+, aceptado (ver Decisiones, 2026-12-11). |
| Apagar durante el saludo | 19:23:03 | Bien. Cortó el saludo, detuvo el servicio, cerró la pantalla y liberó en 1187 ms. |
| Apagar durante la preparación | 19:58:16 | Bien. Pantalla cerrada sin arrancar el servicio; al terminar la preparación (19:58:21) se liberaron la voz y el modelo (305 ms). Sin notificación ni saludo. |
| Primera vez sin permisos | 20:31:04 | Bien. El pedido del micrófono apareció mientras preparaba; concedido "Mientras la app está en uso" (20:31:08); se activó al terminar la preparación (20:31:15, 10 955 ms). |
| Permisos denegados | 20:32:24 | Bien. Con "No permitir" (20:32:42) no se activó aunque la preparación había terminado; "Dar permisos" volvió a mostrar el diálogo y al conceder (20:32:47) se activó al instante (saludo a 228 ms). |

Observaciones:
- Liberación de la voz y el modelo, ya fuera del hilo principal: 1079–1702 ms con Morgana activa (TTS 1–13 ms: casi todo es cerrar Vosk); 305 ms cuando el modelo no llegó a usarse.
- La preparación tardó ~11 s (TTS inicializado en ~2,1 s) en las tres aperturas que siguieron a un rato largo sin usar el TTS (17:58, 18:36 y 20:31) y ~7,2–7,6 s en las demás. Queda para el 1.3 (ver Pendientes).
- Después de Apagar, a veces Android termina el proceso a los pocos segundos (18:38:56, "remove task"); la apertura siguiente arranca de cero. Es lo esperado.
- El Samsung se probó después (sección siguiente).

### Pruebas a mano en el Samsung (2026-12-11)

Mismo release que en el Motorola, instalado a las 20:41. Log filtrado (Morgana en Info y Debug, inicios de la app, foco de ventanas, permisos y procesos): `docs/logs/2026-12-11-2b3-pruebas-samsung.log`.

| Prueba | Hora | Resultado |
|---|---|---|
| Apertura en frío | 20:42:21 | Bien. Preparación 4022 ms (TTS 1199 ms, modelo 1026 ms, frase de calentamiento empieza a sonar a 1766 ms); se activó sola; saludo a 71 ms del START, terminado a 2477 ms, sin bip; micrófono abierto ~105 ms después. "Morgana": bip terminado a 435 ms, TTS a 7 ms, respuesta terminada a 1131 ms. Sin desbordes (atraso 132–155 ms, pendiente HW máx 22 de 200 ms). |
| Apagar con Morgana activa | 20:43:06 | Bien. Servicio detenido, notificación y pantalla cerradas; liberación en 115 ms. |
| Inicio durante la preparación | 20:43:21–20:43:43 | Bien. Salió al inicio a 1,2 s de abrir; la preparación terminó en segundo plano (3064 ms) sin arrancar el servicio; al volver se activó al instante (saludo a 229 ms). |
| Cerrar desde la notificación con la app abierta | 20:44:24 | Bien. Servicio detenido, liberación en 122 ms; al subir la notificación apareció el inicio. |
| Pausar durante el saludo | 20:45:05 | Bien. Pausa a 1,8 s de empezar el saludo (sin `Saludo terminado`); al reanudar (20:45:11) no saludó y el micrófono se abrió en 17 ms. |
| Primera vez sin permisos | 20:47:29 | Bien. Pedido de micrófono y notificaciones mientras preparaba; la preparación terminó (4007 ms) antes de conceder las notificaciones y esperó; al concederlas (20:47:34.9) se activó al instante (saludo a 79 ms). |

Observaciones:
- En el Samsung la preparación tarda 3,1–4,0 s (Motorola ~7,2 s) y la liberación 115–122 ms (Motorola 1,1–1,7 s).
- Sin `ForegroundServiceStartNotAllowedException` ni errores de permisos en Android 16.
- Hoy Morgana exige micrófono y notificaciones para activarse. Si se rechazan las notificaciones (Android 13+), no se activa. No se probó: se decide en el onboarding (R10, ver Pendientes).
- Beep terminado a 435 ms de la detección (Motorola 2a: 302–399 ms): queda para el 2c.

## 2c-1 (parte 2 del 1.2b.2b), medición del retraso del beep (2026-12-11 y 2026-12-15)

Cambios: solo logs en nivel Info, sin cambiar el comportamiento. `Micrófono liberado: stop X ms, release Y ms` (`AudioRecordSource`, antes en Debug; queda en Info), `first() volvió a X ms de la detección` y el tiempo en `Palabra clave detectada` (`MorganaService`), y `startTone volvió en X ms` (`BeepPlayer`). Los de `first()` y `startTone` se sacan después del arreglo (2c-2). 62 tests sin fallos; lint con los 14 avisos de antes.

Release (R8, firmado con la clave de debug), mismo APK en los dos teléfonos. El usuario abrió la app, esperó el saludo, dijo "Morgana" 10 veces sin música ni Bluetooth y apagó. Logs: `docs/logs/2026-12-11-2c-medicion-beep-motorola.log` (instalado a las 21:08) y `docs/logs/2026-12-15-2c-medicion-beep-samsung.log` (instalado a las 15:12).

Tiempos desde la detección, en ms (mín / mediana / máx). "Antes del `finally`" es `first()` menos `stop` y `release`: la lectura en curso, que no se interrumpe al cancelar, más la cancelación.

| Etapa | Motorola G22 (8 detecciones) | Samsung A34 (11 detecciones) |
|---|---|---|
| Antes del `finally` (lectura en curso + cancelación) | 37 / 43 / 48 | 57 / 75 / 90 |
| `stop()` del `AudioRecord` | 59 / 79 / 81 | 94 / 108 / 343 |
| `release()` | 2 / 3,5 / 5 | 0 / 3 / 10 |
| **`first()` vuelve** | 103 / 125 / 129 | 154 / 186 / 435 |
| Vuelta al hilo principal | 1 / 1 / 1 | 0 / 0,5 / 1 |
| `startTone()` | 26 / 38 / 57 | 46 / 67 / 90 |
| `delay(150)` | 150 / 151 / 151 | 150 / 151 / 151 |
| **Beep terminado** | 289 / 311 / 338 | 374 / 407 / 657 |
| Respuesta terminada | 978 / 1028 / 1065 | 1072 / 1160 / 1411 |

Observaciones:
- **La hipótesis se confirma:** el beep espera a que `first()` suelte el micrófono (mediana 125 ms en el Motorola, 186 ms en el Samsung). Lo que más pesa es `stop()` (79 y 108 ms); la lectura en curso pesa menos (43 y 75 ms). En el Samsung `stop()` tuvo dos picos (220 y 343 ms, 15:13:58 y 15:14:01).
- `startTone()` tarda 38 ms (Motorola) y 67 ms (Samsung) en volver; el tono suena recién después, y esa latencia de salida no se ve en el log. La vuelta al hilo principal no pesa.
- Arrancar el beep al detectar, en paralelo con la liberación, dejaría el beep terminado en ~190 ms (Motorola) y ~220 ms (Samsung), contra 311 y 407 ms hoy. Ahí manda `startTone`, no el micrófono.
- **Detecciones:** en el Motorola hubo 8 detecciones en 10 intentos y tres `Vosk final: "morgan"` que no activaron (21:26:33, 21:26:44 y 21:26:47): Vosk entendió la distractora. En el Samsung, 11 detecciones en 11 intentos (el usuario dijo "Morgana" 11 veces; corregido el 2026-12-15), sin falsas. No es parte del 2c: lo del Motorola queda en Pendientes para el 1.3.
- Sin desbordes en ninguno de los dos.

## 2c-2 (parte 2 del 1.2b.2b), beep al detectar, en paralelo con la liberación del micrófono (2026-12-15)

Cambios: en `MorganaService`, `awaitDetectionWithBeep()` lanza el beep apenas se detecta la palabra clave (en un `onEach` antes de `first()`), en el `coroutineScope` de afuera y en `Dispatchers.Default`. `first()` sigue esperando que se suelte el micrófono y el `join()` espera al beep: el "Hola" empieza cuando terminaron las dos cosas. `Palabra clave detectada` se loguea al detectar y `Beep terminado`, dentro de la corrutina del beep. Se sacaron los logs `first() volvió…` y `startTone volvió…` del 2c-1; `Micrófono liberado: stop/release` queda en Info. 62 tests sin fallos; lint con los 14 avisos de antes.

Release (R8, firmado con la clave de debug), mismo APK en los dos teléfonos: Samsung instalado a las 15:22, Motorola a las 15:29. Misma tanda que en el 2c-1: abrir la app, esperar el saludo, 10 "Morgana" sin música ni Bluetooth y Apagar. Logs: `docs/logs/2026-12-15-2c2-beep-paralelo-samsung.log` y `docs/logs/2026-12-15-2c2-beep-paralelo-motorola.log` (las 10 detecciones y, desde las 15:34, la prueba de la pausa).

Tiempos desde la detección, en ms (mín / mediana / máx). "Micrófono liberado" sale de la hora del log (diferencia entre `Palabra clave detectada` y `Micrófono liberado`).

| | Motorola 2c-1 | Motorola 2c-2 | Samsung 2c-1 | Samsung 2c-2 |
|---|---|---|---|---|
| Detecciones | 8 en 10 intentos | 10 | 11 en 11 intentos | 10 en 10 intentos |
| **Beep terminado** | 289 / 311 / 338 | **163 / 168 / 176** | 374 / 407 / 657 | **199 / 226 / 240** |
| Micrófono liberado | 103 / 125 / 129 | 105 / 120 / 140 | 154 / 186 / 435 | 175 / 184 / 419 |
| **Respuesta terminada** | 978 / 1028 / 1065 | **869 / 907 / 946** | 1072 / 1160 / 1411 | **909 / 949 / 1123** |

| Prueba | Hora | Resultado |
|---|---|---|
| Beep de oído (Samsung) | 15:27–15:28 | Sonó entero, separado del "Hola" (lo informó el usuario). |
| Pausar durante el "Hola" (Motorola) | 15:34:21 | Bien. El beep terminó a 175 ms; la pausa cortó el "Hola" (sin `Respuesta terminada`). |
| Reanudar (Motorola) | 15:34:25 | Bien. Micrófono abierto en 51 ms, sin saludo; la "Morgana" siguiente (15:34:27) se detectó con el beep a 170 ms y la respuesta terminó a 898 ms. |
| Apagar (Motorola) | 15:34:30, 15:31:40 | Bien. Micrófono liberado, voz y modelo liberados en 1143–1174 ms. Sin crash ni ANR en el logcat. |

Observaciones:
- **El beep quedó en el piso de `startTone` + 150 ms:** −143 ms en el Motorola y −181 ms en el Samsung (medianas). Los picos de `stop()` ya no lo atrasan: en el Samsung (15:27:57) `stop()` tardó 341 ms y el beep terminó igual a 200 ms; esperó solo el "Hola" (respuesta a 1123 ms).
- La respuesta también se adelantó (~120 ms en el Motorola, ~210 ms en el Samsung): el beep ya no se suma después de la liberación, se superpone.
- Sin detecciones dobles ni desbordes. En el Motorola, una "Morgana" mal pronunciada (según el usuario) quedó como `Vosk final: "morgan"` (15:31:17) y no activó.
- No se probó pausar durante el beep (150 ms): la pausa cayó en el "Hola". El beep es hijo de la escucha, así que se cancela con ella; el tono ya pedido termina solo.

## 1.3, uso real: plan y cómo medir (2026-12-15)

**Pasos y teléfonos.** El Samsung es el teléfono de uso diario del usuario: las pruebas largas van solo en el Motorola. Todas con release (R8, firmado con la clave de debug) y el micrófono del teléfono (sin SCO).

| Paso | Prueba | Motorola | Samsung |
|---|---|---|---|
| 1.3-0 | Herramientas de medición (`tools/sesion.sh`, `tools/cortes.sh`) | — | — |
| 1.3-1 | Línea de base en la mesa: 20 "Morgana" a ~30 cm y 20 a ~2 m, sin música (`ronda.sh final2 … intentos`) | sí | sí |
| 1.3-2 | 1 h desenchufado, pantalla apagada, música por auriculares Bluetooth, "Morgana" cada ~15 min; TTS frío (primer intento después de ≥ 30 min sin hablar) | sí | — |
| 1.3-2 | Batería corta: 15–20 min, pantalla apagada, "Morgana" cada 5 min, una con el ahorro de energía y otra con Morgana en "Apps en suspensión profunda" (el usuario cambia los ajustes a mano) | — | sí |
| 1.3-3 | Bolsillo caminando, 15–20 min, con y sin música, 10 intentos | sí | — |
| 1.3-4 | Auto con la radio, ~20 min, teléfono en el soporte, 10 intentos | sí | — |
| 1.3-5 | Cierre y decisiones (`AudioLevel`/`AudioDrift`, TTS frío, tasa del Motorola, batería para el R10) | — | — |
| 1.3-6 | Aplicar las decisiones del 1.3-5, si tocan código | — | — |

**Cómo medir.** Cada prueba se encierra entre dos llamadas, con el teléfono enchufado por USB:

```bash
bash tools/sesion.sh ZT3229NHLB inicio "1.3-2 una hora"   # después se desenchufa
# … prueba …
bash tools/sesion.sh ZT3229NHLB fin "1.3-2 una hora"      # con el teléfono enchufado de nuevo
```

- `inicio` escribe la marca `SESIÓN INICIO <etiqueta>` y guarda el estado en `docs/logs/<fecha>-<etiqueta>-<teléfono>-estado.txt`: batería (nivel, temperatura, si está enchufado), ahorro de energía (`low_power`), standby bucket, si está exceptuada de la optimización de batería, Doze (`mState`), appops (`RUN_ANY_IN_BACKGROUND`, `RECORD_AUDIO`), PID y servicio, modo de audio y SCO, y las últimas grabaciones de la app según `dumpsys audio` (con `silenced` / `not silenced`).
- `fin` marca `SESIÓN FIN`, agrega el estado final, guarda el log de Morgana desde la marca de inicio en `docs/logs/<fecha>-<etiqueta>-<teléfono>.log`, agrega los eventos del sistema de la app (`am_kill`, `am_proc_start`, `am_proc_died`, `am_crash`, `am_anr`, `am_freeze`…) y corre `tools/cortes.sh`.
- El nivel de batería del inicio se toma enchufado: el consumo se calcula con el nivel al desenchufar, que es el mismo o uno más.
- Durante la prueba no hay cómo marcar en el log (sin cable, y una grabadora competiría por el micrófono): el usuario anota la hora de cada tanda de intentos y de lo que pase (activaciones falsas, cortes, qué sonaba).
- **Buffer de logcat:** el Motorola tiene 2 MiB en `main`, que el 2026-12-15 cubrían ~20 h de log; Morgana escucha agrega ~3 líneas cada 5 s. Si el buffer ya no llega a la marca de inicio, `fin` lo avisa. En ese caso la salida es agrandarlo (`adb logcat -G`), que cambia una propiedad del sistema y necesita el OK del usuario. El del Samsung se mide en el 1.3-1.

**Cómo detectar si el servicio se cortó y cuándo.** Con el micrófono abierto, la app loguea `Mic: …` (nivel y atraso) cada 5 s y `Vosk: bloque …` cada 10 s; mientras habla o en pausa no loguea nada, y eso es normal. `tools/cortes.sh <log> [umbral_s]` (también lo corre `fin`) recorre el log y marca:

| Señal | Qué indica | Cuándo |
|---|---|---|
| `HUECO` | Más de 15 s sin logs con el micrófono abierto: el proceso se congeló o se lo mató, o dejó de llegar audio | Entre el último log y el siguiente |
| `PROCESO NUEVO` | La app volvió a arrancar con otro PID: el proceso anterior murió | Último log del PID anterior |
| `FIN ABIERTO` | Llega `SESIÓN FIN` con el micrófono abierto y sin logs recientes: el corte fue al final y no se recuperó | Último log |
| `MIC SUELTO` | El micrófono se liberó sin una detección justo antes: pausa, Cerrar o error | Esa línea |
| `SILENCIO` | Período con RMS en −90,3 dBFS: Android entregó ceros (micrófono silenciado) | Esa línea |
| `DESBORDE` | Se perdió audio en el búfer | Esa línea |

Para saber **por qué**, se cruza con lo que guarda `fin`: `am_kill` trae el motivo (por ejemplo `permissions revoked` o `installPackageLI`), `am_freeze` indica que el sistema congeló el proceso, `silenced` en las grabaciones indica que el audio se silenció sin matar el proceso, y el estado final dice si el servicio seguía vivo (`(sin servicio)` o `isForeground=true`) y con qué PID. Si el usuario no pausó durante la prueba, cualquier `MIC SUELTO` es un corte.

**Datos de cada prueba** (una fila o una tabla por sesión):

| Campo | De dónde sale |
|---|---|
| Fecha, hora de inicio y fin, teléfono, build (release y commit) | a mano, `git` y el archivo de estado |
| Escenario: mesa, 1 h, batería corta, bolsillo o auto; música sí o no; volumen aproximado; ajustes de batería | a mano |
| Auriculares o auto (modelo) y ruta del audio: `MODE_NORMAL`, sin SCO | a mano y estado |
| Batería al desenchufar y al final (%), temperatura, ahorro de energía, standby bucket, exceptuada sí o no | estado |
| Si el servicio seguía vivo; cortes (señal, hora, motivo) | estado y `cortes.sh` |
| Intentos contra detecciones; finales `"morgan"` | notas y `cortes.sh` |
| Activaciones falsas: hora y qué sonaba | log y notas |
| Latencias: beep terminado y TTS empezó a hablar, frío contra caliente | log |
| `AudioLevel`: ruido de fondo (RMS prom) y voz (máx) | log |
| `AudioDrift`: desbordes y base del atraso estable | log |
| Archivos | `docs/logs/<fecha>-<etiqueta>-<teléfono>.log` y `-estado.txt` |

### 1.3-0, herramientas de medición (2026-12-15)

Sin cambios en la app. Scripts nuevos: `tools/sesion.sh` y `tools/cortes.sh`. Solo leen el estado del teléfono y escriben marcas en logcat, como `ronda.sh`.

| Prueba | Resultado |
|---|---|
| `sesion.sh inicio` y `fin` en el Motorola (servicio apagado), 16:04–16:05 | Bien: estado al inicio y al final, marcas en el log, buffer `main` desde 12-14 19:42 (~20 h), sin eventos `am_*` en la sesión, sin cortes. Los archivos de prueba se borraron. |
| `cortes.sh` sobre `2026-12-15-2c2-beep-paralelo-motorola.log` | 12 detecciones, 1 `"morgan"`, sin cortes; un `MIC SUELTO` a las 15:34:30, que es el Apagar de la prueba. |
| `cortes.sh` sobre `2026-12-11-2b3-pruebas-samsung.log` | Marca `PROCESO NUEVO` a las 20:47:29: es el proceso que el sistema mató por `permissions revoked` (20:46:17, "Solo esta vez"). |
| `cortes.sh` sobre un log armado a mano | Detecta un hueco de 300 s, un silencio digital, un proceso nuevo y el fin con el micrófono abierto. |

Pendiente: probar `sesion.sh` en el Samsung (no estaba conectado), en el 1.3-1.

### 1.3-1, línea de base en la mesa (2026-12-15)

Release (R8, firmado con la clave de debug), sin cambios desde el 2c-2: instalado a las 16:23 en el Motorola y a las 16:32 en el Samsung. Teléfonos enchufados por USB, en la mesa, sin música ni Bluetooth, en un ambiente callado. Tandas de 20 "Morgana" con `ronda.sh final2 … intentos`, a ~30 cm y a ~2 m. El Samsung, con el ahorro de energía desactivado durante las tandas.

| | Motorola 30 cm | Motorola 2 m | Samsung 30 cm | Samsung 2 m |
|---|---|---|---|---|
| **Aciertos al primer intento** | **19/20** | **18/20** | **19/20** | **16/20** |
| Los que no detectó (final de Vosk) | "órgano" | "morgan" ×2 (repetidos, y ahí detectó) | "gana", "morena" | "morgan" ×2, "órgano", "organizamos" |
| Beep terminado (mín / mediana / máx, ms) | 163 / 169 / 179 | 159 / 168 / 180 | 196 / 231 / 255 | 196 / 209 / 263 |
| Respuesta terminada (ms) | 873 / 944 / 968 | 882 / 932 / 988 | 877 / 949 / 970 | 868 / 900 / 984 |
| Voz al detectar (mediana del máx, dBFS) | −49 | −49 | −45 | −49 |
| Ruido de fondo (mediana del RMS prom, dBFS) | −62 | −58 | −56 | −56 |

- Sin desbordes, cortes ni detecciones fuera de las tandas.
- **El "morgan" del Motorola:** a 30 cm no apareció (19/20, el 8/10 del 2c-1 no se repitió), pero a 2 m dio los dos fallos. En el Samsung también aparece a 2 m. Todos los fallos son palabras de la gramática (distractoras) que le ganaron a la clave, no silencios: con la voz más débil, Vosk se queda con la distractora más parecida.
- **Distancia:** el Motorola tiene control automático de ganancia y el Samsung no (visto en el spike). La voz llega al Motorola a −49 dBFS a 30 cm y a 2 m; al Samsung le llega ~5 dB más baja a 2 m y baja la tasa (16/20). Dato para el auto (1.3-4), donde el teléfono queda a ~50 cm–1 m.
- **Preparación lenta en el Motorola:** 11,6 s a las 16:38 (TTS calentado en 9,2 s) y 10,7 s a las 17:28 (8,3 s), después de ~15–25 min sin abrir la app; 7,4 s a las 17:02, con la app abierta 20 min antes. Va al pendiente del TTS frío (1.3-2).
- **Tanda interrumpida:** la primera de 2 m del Motorola (17:02–17:03, 4 detecciones, "morgan" y "gana") se cortó por una llamada y se descartó. Morgana estaba apagada durante la llamada (Apagar a las 17:03:25).
- **Buffer de logcat del Samsung:** 5 MiB que cubren ~20 min (el sistema escribe mucho). Al `fin` ya no tenía la tanda de 30 cm; el log de la sesión se armó con una copia en vivo (`adb logcat -s Morgana` a un archivo) más lo que quedaba en el buffer. Para las pruebas de batería del 1.3-2 (desenchufado) el usuario autorizó `adb logcat -G 16M` en el Samsung.
- `cortes.sh` marcó un `PROCESO NUEVO` en el Samsung (16:59:37) que no es un corte: después del Apagar de las 16:38 el sistema congeló el proceso (`am_freeze` 16:39:42) y lo descartó (`am_proc_died` 16:50:50) ya sin servicio. Arreglo propuesto: no contarlo como problema si antes hubo un Apagar.

Logs: `docs/logs/2026-12-15-1.3-1-mesa-motorola.log` (30 cm), `docs/logs/2026-12-15-1.3-1-mesa-2m-motorola.log` (2 m, con la tanda interrumpida) y `docs/logs/2026-12-15-1.3-1-mesa-samsung.log` (las dos tandas), cada uno con su `-estado.txt`.

## 2.1, voz a texto después de la palabra clave (2026-12-15)

Cambios: interfaz `SpeechToText` en `:core` (`listen()` devuelve `Heard`, `NoSpeech` o `Failed`); `AndroidSpeechToText` con el `SpeechRecognizer` por defecto del teléfono (es-AR, es-ES si el idioma no está), un reconocedor por escucha, destruido al terminar o al pausar, y un tope de 15 s; `<queries>` para `RecognitionService` en el manifest. En el servicio, el "Hola" pasa a ser escuchar la orden y responder "Entendí: …" o "No te escuché" (temporal, hasta el 2.4; un fallo del reconocedor también dice "No te escuché"). El texto de la orden solo se loguea en builds debuggable; en release, su largo. 66 tests sin fallos; lint sin avisos nuevos.

### Motorola (debug, 2026-12-15, 18:14–18:20)

Reconocedor por defecto: `com.google.android.tts/…GoogleTTSRecognitionService` (Servicios de voz de Google). Sin reconocimiento en el teléfono (`isOnDeviceRecognitionAvailable=false`). Log: `docs/logs/2026-12-15-2.1-stt-motorola.log` (Morgana, el reconocedor, pantalla, red y foco de audio).

| Prueba | Hora | Resultado |
|---|---|---|
| Pantalla encendida | 18:17:57 | Bien: "Llama a mi mamá". |
| Pantalla apagada y bloqueada (apagada a las 18:18:23) | 18:18:25 | Bien: "Llama a mi mamá". El reconocedor de Google usa un contexto de atribución y no lo frena el bloqueo. |
| Silencio después del beep (pantalla apagada) | 18:18:41 | `NO_MATCH` a 5,3 s de abrir el micrófono → "No te escuché". |
| Sin datos ni wifi (red perdida a las 18:19:09) | 18:19:14 | `NETWORK` a 5,0 s (`ONLINE_NO_PROGRESS` en el log de Google) → "No te escuché". **Sin red no reconoce.** |
| Pausar justo después del beep | 18:19:48 | Bien: reconocedor cancelado a 0,44 s de abrir el micrófono, sin errores; reanudado a las 18:19:52, la escucha volvió a abrirse. |
| Sonidos propios del reconocedor | — | Ninguno (lo informó el usuario). |

Tiempos, en ms:

| | 18:17:57 | 18:18:25 | 18:18:41 | 18:19:14 | 18:19:48 |
|---|---|---|---|---|---|
| Detección → empieza la escucha | 197 | 229 | 185 | 165 | 178 |
| Empieza la escucha → listo para escuchar | 348 | 208 | 192 | 93 | 109 |
| Terminó de hablar → resultado | 132 | 142 | — | — | — |
| Resultado → TTS empieza a hablar | 368 | 14 | 389 | 11 | — |

Observaciones:
- **NF1:** de terminar de hablar a que Morgana empieza a responder, ~0,16–0,5 s.
- **Hueco del beep:** lo que se dice entre la detección y "listo para escuchar" (258–545 ms) se pierde. Por eso primero el beep y después la orden; decirla de corrido queda en Pendientes.
- **Foco de audio:** el reconocedor de Google pide `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` mientras escucha (visto a las 18:19:14 y 18:19:48): la música se pausa durante la orden. Dato para el ducking (NF6, paso 2.5).
- Las liberaciones del micrófono sin detección (18:14:52, 18:18:12, 18:20:25) fueron pausas del usuario.
- La preparación al abrir la app tardó 11,2 s (18:14, en frío): el pendiente del 1.3, sin cambios.

### Samsung (debug, 2026-12-15, 18:53–18:54)

Reconocedor por defecto: el mismo que en el Motorola (`com.google.android.tts/…GoogleTTSRecognitionService`). Instalados además `AiAiSpeechRecognitionService` (`com.google.android.as`) y el de la app de Claude. **Con reconocimiento en el teléfono** (`isOnDeviceRecognitionAvailable=true`), que Morgana todavía no usa. Sin la prueba sin red (no hacía falta repetirla). Log: `docs/logs/2026-12-15-2.1-stt-samsung.log` (sin los logs de nivel del micrófono).

| Prueba | Hora | Resultado |
|---|---|---|
| Pantalla encendida | 18:53:27 | Bien: "Llama a mi mamá". |
| Pantalla apagada y bloqueada (apagada a las 18:53:38) | 18:53:39 | Bien: "Llama a mi mamá". |
| Silencio después del beep | 18:53:51 | El usuario se quedó callado: el reconocedor tomó un ruido como voz (`empezó a hablar` a 2,2 s) y terminó en `NO_MATCH` a 3,9 s → "No te escuché". |
| Sonidos propios del reconocedor | — | Ninguno (lo informó el usuario). |
| Pausar justo después del beep | 18:54:11 | Bien: pausa a 0,24 s de abrir el micrófono; reconocedor cancelado y foco de audio devuelto en ~50 ms. Reanudar (18:54:20) abrió el micrófono en 23 ms; Apagar (18:54:25) liberó todo. |

Tiempos, en ms:

| | 18:53:27 | 18:53:39 | 18:53:51 | 18:54:11 |
|---|---|---|---|---|
| Detección → empieza la escucha | 197 | 227 | 234 | 229 |
| Empieza la escucha → listo para escuchar | 155 | 105 | 88 | 80 |
| Terminó de hablar → resultado | 68 | 99 | — | — |
| Resultado → TTS empieza a hablar | 118 | 5 | 98 | — |

Observaciones:
- **NF1:** de terminar de hablar a que Morgana empieza a responder, ~0,1–0,2 s.
- Hueco del beep: 310–352 ms desde la detección.
- El reconocedor pide el foco de audio igual que en el Motorola (`req=4`, transitorio exclusivo) y lo devuelve al terminar de escuchar.
- La preparación al abrir la app tardó 5,0 s (TTS calentado en 2,7 s).
- Un ruido puede abrir la escucha: con silencio, el reconocedor detectó "voz" y terminó en `NO_MATCH`. Para el R9 (2.4): ese caso cae en "No te escuché", no en "No entendí".

### Conclusión del 2.1

`SpeechRecognizer` con el reconocedor por defecto (Google) funciona desde el servicio en los dos teléfonos, también con la pantalla apagada y bloqueada, y cancela bien al pausar. La respuesta sale a 0,1–0,5 s de terminar de hablar (NF1, objetivo < 2 s). Sin red, el Motorola no reconoce (no tiene reconocimiento en el teléfono); el Samsung sí lo ofrece. Queda en Pendientes.

## 2.3, parser v1 (2026-12-15)

Solo `:core`, sin pruebas en el teléfono (el servicio todavía no usa el parser: va en el 2.4). `TextNormalizer` (minúsculas, sin tildes ni diéresis, con ñ, sin signos); `Command` (`Pause`, `Stop`, `Unknown`); `CommandParser` (`suspend`) y `RuleBasedCommandParser`: saca "morgana" y muletillas del principio, muletillas del final, y compara la frase completa con las de cada comando.

Corpus `core/src/test/resources/frases.txt`, revisado por el usuario: 58 frases (16 `Pause`, 17 `Stop`, 25 `Unknown`), todas bien. `CommandCorpusTest` informa juntas todas las frases que fallan: comprobado cambiando dos esperados a mano ("2 de 58 frases fallaron", con la línea de cada una) y restaurando el archivo. 78 tests sin fallos (12 nuevos en `:core`: 5 del normalizador, 6 del parser y el del corpus); lint sin avisos nuevos.

## 2.2a, máquina de estados en `:core` (2026-12-15)

Solo `:core`, sin pruebas en el teléfono (nadie la usa todavía: 2.2b y 2.2c). `AssistantStateMachine.next(estado, evento)` devuelve `Transition.Accepted` o `Transition.Rejected` (el evento no corresponde a la fase; el estado no cambia).

`AssistantStateMachineTest`, 18 tests, todos bien: camino normal (preparar → saludar → palabra clave → orden → hablar → esperar); R9 (no entendió → habla → reintento; falla de nuevo → espera la palabra clave; entiende en el reintento; cada palabra clave nueva tiene su reintento); pausa desde cada una de las seis fases, con la orden en curso descartada; Reanudar a PREPARING, GREETING o WAITING_FOR_WAKE_WORD; saludo una sola vez (pausa antes del saludo lo deja pendiente, pausa durante el saludo no lo repite); eventos rechazados (palabra clave en pausa, mientras habla o mientras escucha la orden; pausar en pausa; reanudar sin pausa; preparar dos veces; eventos del pipeline fuera de su fase). 96 tests sin fallos en total; lint sin avisos nuevos.

## 2.2b, orquestador en `:core` (2026-12-15)

Solo `:core` (más el mapeo de errores de red en la app), sin pruebas en el teléfono: nadie usa el orquestador todavía (2.2c). `Assistant` corre el bucle con `AssistantStateMachine`; las etapas son versiones falsas que anotan qué está abierto en cada momento y marcan como violación hablar con un micrófono abierto, abrir el reconocedor durante el beep o con el detector abierto, o abrir el detector con el reconocedor abierto (se revisa en cada test).

`AssistantTest`, 18 tests, todos bien: saludo y espera; orden entendida y vuelta a la espera (detector reabierto); log de cada transición; R9 (nada dos veces → "No entendí, ¿podés repetir?" y "No te entendí"; entiende en el reintento; orden no entendida y fallo del reconocedor; sin red → "No tengo conexión" sin reintento, también en el reintento); pausa durante el saludo (corta la voz, no lo repite), durante la espera (suelta el micrófono), durante la orden (suelta el reconocedor), durante la respuesta (corta la voz); preparación terminada en pausa (saluda recién al reanudar); al reanudar, espera que el trabajo cancelado suelte el micrófono y descarta su evento viejo sin aviso; TTS que falla sin cortar el bucle; detector y preparación que fallan cortan `run()`; Reanudar sin pausa se ignora con aviso.

El test de los eventos viejos encontró un problema del diseño inicial: al reanudar, el detector abría sin esperar a que la escucha cancelada soltara el reconocedor (dos micrófonos abiertos). Se corrigió haciendo que cada trabajo espere al anterior, como hacía el servicio con `previous?.join()`.

`AssistantStateMachineTest` suma un test (sin red no hay reintento, en el primer intento y en el reintento) y `SpeechErrorsTest` otro (`ERROR_NETWORK` y `ERROR_NETWORK_TIMEOUT` → `NoConnection`). 116 tests sin fallos en total; lint sin avisos nuevos; sin avisos nuevos del compilador.

## 2.2c, el servicio usa el orquestador (2026-12-15)

Cambios: `MorganaService` deja el bucle y corre `Assistant` (`:core`); quedan la notificación, Pausar/Reanudar, los errores fatales y la liberación de la voz y el modelo (después de que termina `run()`). `LogcatLogger`, `AndroidAssistantTexts` y `EchoCommandHandler` (temporal: "Entendí: …") en `system/`; `BeepPlayer` implementa `Beeper`. R9 activo: "No entendí, ¿podés repetir?", "No te entendí" y "No tengo conexión"; desaparece "No te escuché". En debug, la pantalla muestra la fase del orquestador. Cada transición se loguea en Info (`Estado: X → Y (evento)`). 116 tests sin fallos; lint y compilador sin avisos nuevos.

### Motorola, debug (21:37–21:53)

Log: `docs/logs/2026-12-15-2.2c-orquestador-motorola.log` (tres tandas). Sin crashes, ANR ni eventos rechazados en todo el log.

| # | Prueba | Hora | Resultado |
|---|---|---|---|
| 1 | Pantalla encendida | 21:37:12 | Bien: "Llama a mi mamá" → "Entendí: …". |
| 2 | Pantalla apagada y bloqueada | 21:37:22 | Bien. |
| 3 | Silencio dos veces | 21:48:30, 21:48:56 | Bien: "No entendí, ¿podés repetir?", reintento, "No te entendí", vuelve a esperar. En las dos primeras pruebas (21:37:35 y 21:37:54) el usuario dijo "Morgana" en el reintento, natural, y respondió "Entendí: Morgana" (ver Pendientes, 2.4). |
| 4 | Silencio y orden en el reintento | 21:52:28 | Bien: "Abre YouTube" en el intento 2. |
| 5 | Sin datos ni wifi | 21:49:38 | Bien: `NETWORK` → `CommandFailed` → "No tengo conexión", sin reintento. |
| 6 | Pausa durante el saludo | 21:53:22 | Bien: corta el saludo; al reanudar va a esperar la palabra clave sin repetirlo. |
| 6 | Pausa esperando la palabra clave | 21:38:34 | Bien: micrófono liberado en ~100 ms; al reanudar se vuelve a abrir. |
| 6 | Pausa después del beep (escuchando la orden) | 21:38:24, 21:38:40 | Bien: reconocedor cancelado en ~30 ms. |
| 6 | Pausa mientras responde | 21:50:16 | Bien: corta la respuesta. |
| 7 | Pausar y reanudar rápido | 21:50:16 → 17 (0,9 s) | Bien: un solo micrófono abierto al reanudar. |
| 8 | "Simular detección" mientras habla | 21:53:01 | La detección simulada salió en el segundo bloque de audio después de abrir el micrófono: el toque cayó ~150–250 ms después de terminar la respuesta, ya esperando la palabra clave. Un toque mientras habla se borra al abrir la escucha. Pendiente cerrado por diseño. |
| 9 | Apagar mientras escucha la orden | 21:50:36 | Bien: reconocedor cancelado; voz y modelo liberados 1,7 s después, sin errores. |

- **NF1:** de terminar de hablar a que empieza la respuesta, 0,1–0,8 s. Las transiciones del orquestador tardan 2–10 ms.
- Volver a abrir la app enseguida después de Apagar (21:53:10 → 21:53:12): la liberación de lo viejo y la preparación nueva se superpusieron sin errores.
- Preparación al abrir la app: 7,6–7,7 s.

### Motorola, release (22:10, R8)

Prueba de un minuto: abrir, saludo, "Morgana", una orden, Apagar. Arrancó sin crash (R8 rompió el arranque en el 2a). Saludo, detección, orden y respuesta bien; el texto de la orden sale como "12 caracteres" (NF4: en release no se loguea el texto). Log: `docs/logs/2026-12-15-2.2c-release-motorola.log`.

### Samsung

No se probó: el usuario cerró el paso con el Motorola, porque el 2.2c no tocó nada que dependa de la versión de Android. Las pruebas 1, 2, 3 y 9 pasan al 2.4, junto con las acciones.

