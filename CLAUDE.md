# CLAUDE.md — Morgana

## Forma de trabajo (leer antes de cualquier cambio)

1. **La spec de abajo manda.** Si algo que te pido contradice la spec, o la spec es ambigua, avisame y preguntá antes de seguir. No completes huecos de la spec por tu cuenta.
2. **Antes de cada paso, un plan.** Antes de escribir o modificar código, presentá un plan corto:
   - qué vas a hacer y por qué (qué requisito R# cubre)
   - qué archivos vas a crear o tocar
   - cómo lo vamos a verificar (tests, comando, prueba en el teléfono)
   - riesgos o decisiones abiertas
   Esperá mi OK explícito. Sin OK no se edita nada.
3. **Pasos chicos.** Un paso = un cambio coherente que se pueda revisar y commitear solo. Si un paso crece, partilo y volvé a planear.
4. **Revisión al terminar cada paso.** Cuando termines:
   - resumí qué cambió (archivos y motivo)
   - corré `./gradlew test` y `./gradlew lint ktlintCheck` y mostrá el resultado
   - decime qué tengo que probar a mano en el teléfono y en cuál (Samsung / Motorola)
   - señalá lo que no te convence o quedó pendiente
   - proponé un mensaje de commit (Conventional Commits)
   Al cerrar cada paso, actualizá "Estado actual" y registrá en docs/ los resultados de las pruebas.
   Después frená y esperá. No arranques el paso siguiente.
5. **Los commits los hago yo.** Nunca ejecutes `git commit`, `git push`, `git rebase`, `git reset`, `git merge` ni nada que modifique el historial. Podés usar `git status` y `git diff`.
6. **Nada de scope creep.** No refactorices, renombres ni "mejores" cosas fuera del paso aprobado. Si ves algo, anotalo en "Pendientes" y avisame.
7. **Dependencias nuevas: preguntar siempre.** No agregues librerías sin que lo apruebe en el plan.
8. **Vengo de React Native.** Cuando introduzcas un concepto de Android nativo por primera vez (Service, Intent, permisos en runtime, ciclo de vida, coroutines/Flow, etc.), explicalo en 2-3 líneas y, si aplica, comparalo con su equivalente en RN. No hace falta repetirlo después.
9. **Si la spec cambia** por una decisión que tomamos, proponé la edición a este archivo como parte del plan y registrala en "Decisiones tomadas".
10. **Dispositivos de prueba.** Podés usar adb para instalar, leer logs y consultar información (getprop, dumpsys). Para interactuar con la pantalla, conceder o revocar permisos, cambiar propiedades o configuración del sistema, o borrar datos, primero preguntame. Las pruebas a mano las hago yo.

## Estado actual

El asistente se llama **Morgana** (antes Halley y Jervy, ver Decisiones). Lo interno (clases, paquete y applicationId `com.luiscoronel.morgana`, tag de log, IDs de canal) pasó a Morgana en el 6.1b.

- **Spike de palabra clave: cerrado (2026-12-03).** El motor es Vosk D2: `vosk-model-small-es-0.42`, gramática restringida con "morgana" y 12 distractoras, detección sobre el parcial. Motorola 20/20, trampas 2/40, radio fuerte 0 falsas en 20 min, sin pérdida de audio; Samsung 19/19, trampas 1/40. sherpa-onnx quedó descartado. Conclusión, rondas y límites en `docs/spike-wake-word.md`; logs en `docs/spike-logs/`; herramientas (`tools/ronda.sh`, `tools/SymTab.java`) en "Herramientas del spike" del mismo doc.
- **1.3 en pausa, no cerrado (2026-12-15).** Cambio de prioridades del usuario. Hechos: 1.3-0 y 1.3-1. Quedan pendientes los pasos 1.3-2 a 1.3-6 y el arreglo de `tools/cortes.sh` (que un `PROCESO NUEVO` después de un Apagar no cuente como problema). Se hacen en paralelo, cuando el usuario se sienta cómodo, cada uno con su plan y su OK.
- **Etapa 2 en curso.** Pasos: 2.1 voz a texto (hecho); 2.2 máquina de estados, en tres pasos: 2.2a máquina pura en `:core` (hecho), 2.2b orquestador en `:core` (hecho), 2.2c el servicio usa el orquestador (hecho); 2.3 parser v1 en `:core` (hecho); 2.4 acciones (`PauseAction`, `StopAction`) y "No entendí" con un reintento (R9); 2.5 ducking (NF6) y micrófono Bluetooth o del auto para la orden; 2.6 prueba en la calle. 2.2 y 2.3 son independientes entre sí.
- **Último paso: 2.2c, el servicio usa el orquestador (2026-12-15).** `MorganaService` corre `Assistant` y queda como la parte de Android (notificación, Pausar/Reanudar, errores fatales, liberar voz y modelo cuando termina `run()`). R9 activo en el teléfono ("No entendí, ¿podés repetir?", "No te entendí", "No tengo conexión"); la orden reconocida sigue respondiendo "Entendí: …" (`EchoCommandHandler`, hasta el 2.4). En debug, la pantalla muestra la fase. Motorola debug: las 9 pruebas bien (pausa en cada fase, pausar y reanudar rápido, sin red, Apagar escuchando), sin crashes ni eventos rechazados; NF1 0,1–0,8 s. Motorola release (R8): arranca y responde bien. Samsung sin probar: pasa al 2.4. Se cerraron por diseño los pendientes de "Simular detección" y de pausar mientras carga el modelo. 116 tests sin fallos. Resultados en `docs/pruebas.md` y logs en `docs/logs/`.
- **2.2b, orquestador en `:core` (2026-12-15).** `Assistant` corre preparar → saludar → palabra clave con beep → orden → `CommandHandler` → respuesta, con la máquina del 2.2a; expone el estado como `StateFlow`; `pause()`/`resume()` desde cualquier hilo. R9 completo, incluido "No tengo conexión" sin reintento (`SpeechResult.NoConnection`, evento `CommandFailed`). Interfaces nuevas en `:core`: `Beeper`, `Logger`, `CommandHandler`/`Outcome`, `AssistantTexts`. En la app solo cambió el mapeo de errores de red a `NoConnection` (el servicio sigue diciendo "No te escuché" hasta el 2.2c). Nadie usa el orquestador todavía (2.2c). 116 tests sin fallos. Sin pruebas en el teléfono.
- **2.2a, máquina de estados en `:core` (2026-12-15).** `AssistantStateMachine.next(estado, evento)`, función pura: fases `PREPARING`, `GREETING`, `WAITING_FOR_WAKE_WORD`, `LISTENING_FOR_COMMAND`, `PROCESSING`, `SPEAKING` y `PAUSED`; el estado lleva además `prepared`, `greetingPending`, `attempt` y `listenAgain`. Incluye el reintento del R9 (`CommandNotUnderstood`) y la pausa desde cualquier fase. Un evento fuera de lugar da `Transition.Rejected`. Nadie la usa todavía (2.2b y 2.2c). 18 tests nuevos, 96 en total sin fallos. Sin pruebas en el teléfono.
- **2.3, parser v1 (2026-12-15).** En `:core`: `TextNormalizer`, `Command` (`Pause`, `Stop`, `Unknown`), `CommandParser` (`suspend`) y `RuleBasedCommandParser` (frase completa, después de sacar "morgana" y muletillas). Corpus `core/src/test/resources/frases.txt` revisado por el usuario: 58 frases, todas bien, con `CommandCorpusTest`. El servicio todavía no lo usa (2.4). 78 tests sin fallos. Sin pruebas en el teléfono.
- **2.1, voz a texto después de la palabra clave (2026-12-15).** `SpeechToText` en `:core`; `AndroidSpeechToText` con el `SpeechRecognizer` por defecto (Google, es-AR y es-ES de respaldo), un reconocedor por escucha. Después del beep escucha la orden y responde "Entendí: …" o "No te escuché" (temporal, hasta el 2.4). Funciona en los dos teléfonos con la pantalla encendida y con la pantalla apagada y bloqueada; pausar después del beep cancela bien. De terminar de hablar a la respuesta, 0,1–0,5 s (NF1). Hueco del beep (de la detección a "listo para escuchar"): 258–545 ms. El reconocedor pide el foco de audio mientras escucha. Sin red, el Motorola no reconoce (`NETWORK`); el Samsung ofrece reconocimiento en el teléfono. 66 tests sin fallos. Resultados en `docs/pruebas.md` y logs en `docs/logs/`.
- **1.3-1, línea de base en la mesa (2026-12-15).** 20 "Morgana" por tanda, sin música: Motorola 19/20 a 30 cm y 18/20 a 2 m; Samsung 19/20 y 16/20. Todos los fallos son distractoras que le ganaron a la clave ("morgan" en los dos teléfonos a 2 m). El Samsung, sin control automático de ganancia, recibe la voz ~5 dB más baja a 2 m. Sin cortes ni desbordes. La preparación del Motorola tardó 10,7–11,6 s después de ~15–25 min sin abrir la app. El buffer de logcat del Samsung cubre ~20 min: para el 1.3-2 se agranda a 16 MiB (autorizado). Resultados en `docs/pruebas.md`.
- **1.3-0, herramientas de medición para el uso real (2026-12-15).** Sin cambios en la app. `tools/sesion.sh <serial> inicio|fin <etiqueta>` guarda el estado del teléfono (batería, ahorro de energía, standby bucket, exclusión de batería, Doze, appops, servicio, audio) y, al final, el log de Morgana desde la marca de inicio, los eventos del sistema de la app (`am_kill`, `am_proc_start`, …) y los cortes. `tools/cortes.sh <log>` detecta si el servicio se cortó y cuándo (huecos de más de 15 s con el micrófono abierto, PID nuevo, micrófono suelto sin detección, silencio digital, desbordes). Plan del 1.3, método y plantilla en `docs/pruebas.md`.
- **2c-2 (parte 2 del 1.2b.2b), beep al detectar (2026-12-15). Con él se cierra el 1.2 (tag `v0.2-escucha`).** El beep arranca apenas se detecta la palabra clave, en paralelo con la liberación del micrófono (`awaitDetectionWithBeep` en `MorganaService`); el "Hola" espera a las dos cosas. Beep terminado a 168 ms (Motorola) y 226 ms (Samsung) de la detección, contra 311 y 407 ms (medianas); la respuesta también se adelantó ~120–210 ms. Pausar durante el "Hola" y reanudar, bien (Motorola). Se sacaron los logs de medición de `first()` y `startTone`; `Micrófono liberado: stop/release` queda en Info. Resultados en `docs/pruebas.md` y logs en `docs/logs/`.
- **2c-1 (2026-12-15), medición del retraso del beep.** El beep esperaba a que `first()` soltara el micrófono (125 y 186 ms; casi todo `AudioRecord.stop()`); `startTone()` suma 38 y 67 ms.
- **2b-3 (2026-12-11), activación automática y botón "Apagar".** Al terminar la preparación, con permisos y la pantalla visible, Morgana se activa sola (`shouldAutoActivate` en `:core`); sin botón Activar, con "Apagar"; Cerrar en la notificación también cierra la pantalla. Saludo "… Te escucho." sin bip después. La liberación de la voz y el modelo corre fuera del hilo principal. La preparación queda en paralelo (~7,2 s contra ~8,9 s en secuencia, Motorola). Atrás se comporta igual que inicio (Android 12+). Probado en los dos teléfonos (Motorola, lista completa; Samsung, 6 pruebas): todo bien. En el Samsung la preparación tarda 3,1–4,0 s. 62 tests sin fallos; lint sin avisos nuevos. Resultados en `docs/pruebas.md` y logs en `docs/logs/`.
- **2b-2 (2026-12-10):** TTS (calentado a volumen 0) y modelo preparados al abrir la app, en el `AppContainer` (`Prepared` en `:core`), compartidos con el servicio. El saludo empieza a 250–300 ms de activar y la primera respuesta sale caliente.
- **2b-0 (2026-12-10):** saludo al activar según la hora (`DayPeriod`) y arreglo de la primera apertura del micrófono (se sacó `logInputInfo()`; sin desbordes en 3 pruebas en frío).
- **2a (2026-12-09):** release con R8 completo firmado con la clave de debug; APK de 51,8 MB. Detalle en `docs/pruebas.md` y en Decisiones.
- **Pasos anteriores: 6.1b (renombre interno a Morgana, 2026-12-09), 6.1a (renombre visible, 2026-12-09) y 6.2 (limpieza y pase a `main`, 2026-12-09).** 6.1b: package y applicationId `com.luiscoronel.morgana`, clases, tag de log, acciones, canales, Gradle y `tools/ronda.sh`. 6.2: se borraron sherpa-onnx, el selector `-PwakeEngine` y `VoskResultParser.words()`; merge `--no-ff` en `main` (`98b44f0`); el APK debug pasó de 122,2 MB a 84,7 MB. Detalle en "Pase a main (paso 6.2)" del doc del spike. Tag `v0.1-wake-word` puesto.
- **Pendiente en paralelo (1.3 en pausa), cada paso con su plan y el OK del usuario:**
  1. 1.3: uso real, en pasos (detalle en "1.3, uso real" de `docs/pruebas.md`): 1.3-0 herramientas (hecho); 1.3-1 línea de base en la mesa (hecho); arreglo de `tools/cortes.sh` (`PROCESO NUEVO` después de un Apagar); 1.3-2 una hora con pantalla apagada, música y Bluetooth, y TTS frío (Motorola), y dos pruebas cortas de batería, con ahorro de energía y con "Apps en suspensión profunda" (Samsung); 1.3-3 bolsillo caminando (Motorola); 1.3-4 auto con la radio (Motorola); 1.3-5 cierre y decisiones (`AudioLevel`/`AudioDrift`, TTS frío, tasa del Motorola y plan B "Oye Morgana", batería para el R10); 1.3-6 aplicar las decisiones, si tocan código.
- **Mediciones que quedan en el código:** `AudioDrift` (log `Mic: audio … de reloj, atraso …, pendiente HW …`) y `AudioLevel`. Se decide al cerrar el 1.3 (ver Pendientes).

### Acordado para el 1.2b.2b
**Parte 2:**
- **2b, idea a planear (2026-12-09), reemplaza el precalentamiento silencioso (utterance con volumen 0):** al activar, cuando el modelo y el TTS estén listos, Morgana saluda según la hora: "Buen día / Buenas tardes / Buenas noches, te escucho". El micrófono se abre recién cuando termina de hablar. Así calienta el TTS y además avisa cuándo empieza a escuchar. Solo al activar, no al reanudar. El TTS frío después de mucho tiempo en espera se sigue midiendo en el 1.3 antes de decidir.
- Desborde en la primera apertura del micrófono del Motorola (ver Pendientes): el arreglo sigue igual. Va en el 2b, junto con el saludo: los dos son problemas del primer uso después de activar.
- Investigar por qué el beep termina a ~370 ms de la detección si dura 150 ms (hipótesis: `first()` espera el `stop()`/`release()` del `AudioRecord`).
- Release firmado con la clave de debug, temporal hasta el APK firmado de la etapa 8; `assembleRelease` con R8 y reglas `-keep` para Vosk/JNA si hacen falta.

**Pruebas:** el borrado del modelo para la prueba de error lo hace el usuario.

## Spec

### Objetivo
Morgana es un asistente de voz para Android, manos libres, pensado para usar mientras manejás o hacés actividad física (con auriculares). Se abre, queda corriendo en segundo plano con una notificación fija, espera la palabra clave "Morgana" y ejecuta órdenes habladas, respondiendo por voz.

Es un proyecto de portfolio y de uso personal (compartible con amigos vía APK). **No se publica en Play Store.** Prioridad: pocos comandos que funcionen de forma sólida, buena arquitectura, tests y una demo real.

### Alcance
- **Incluye (v1):** los requisitos R1–R7.
- **No incluye (por ahora):** iOS, publicación en Play Store, AccessibilityService / simulación de toques, LLM, llamadas por WhatsApp, integración con apps de delivery/viajes, UI elaborada.

### Requisitos funcionales
1. **R1 — Servicio en segundo plano.** Al abrir la app se preparan la voz y el modelo de la palabra clave (animación y "Preparando la voz…"); la primera vez se piden también los permisos. Cuando todo está listo y los permisos concedidos, Morgana se activa sola: arranca un foreground service de tipo micrófono con notificación fija ("Morgana está escuchando"), saluda según la hora ("Buen día" de 5 a 12:59, "Buenas tardes" de 13 a 19:59, "Buenas noches" de 20 a 4:59, seguido de "Te escucho.") y el micrófono se abre cuando termina de hablar. Si la app pasa a segundo plano antes de terminar, se activa al volver a abrirla (Android no deja tomar el micrófono desde segundo plano). Si al abrir la app Morgana ya estaba activa o en pausa, no vuelve a preparar ni a saludar. Si la preparación falla, la pantalla muestra el error y "Reintentar"; si faltan permisos, el aviso y "Dar permisos". La pantalla tiene un botón "Apagar" que detiene el servicio, libera la voz y el modelo y cierra la pantalla. La notificación tiene acciones Pausar/Reanudar y Cerrar (igual que Apagar: también cierra la pantalla si está abierta). Saluda una sola vez por activación: si se pausa antes de que empiece el saludo, saluda al reanudar; si ya saludó o se pausó durante el saludo, al reanudar no repite.
2. **R2 — Palabra clave local.** Detección de "Morgana" 100% en el dispositivo (sin red). Recién al detectarla se escucha la orden. Señal sonora corta al activarse.
3. **R3 — Pausa y cierre.**
   - "Morgana, pausa" → libera el micrófono (detector apagado, consumo mínimo). Se reanuda desde la notificación o la app.
   - "Morgana, es todo por hoy" → responde una despedida, detiene el servicio y quita la notificación.
4. **R4 — Notificaciones.** "Morgana, ¿tengo notificaciones?" → dice cuántas hay y de qué apps; si se pide ("leelas"), lee remitente y texto. Usa NotificationListenerService. Ignora notificaciones propias, persistentes y de sistema.
5. **R5 — WhatsApp.** "Morgana, mandale un mensaje a mamá que diga llegaré tarde" →
   - resuelve el contacto (ver R7)
   - **siempre confirma por voz**: "¿Le mando a Mamá: 'llegaré tarde'? Decí sí o no."
   - si hay una notificación reciente de WhatsApp de ese contacto con acción de respuesta → responde por ahí (RemoteInput), funciona con pantalla bloqueada
   - si no → abre el chat con el texto precargado vía intent y avisa que hay que tocar enviar (v1 no automatiza el toque)
6. **R6 — Llamadas.** "Morgana, llamá a mamá" → resuelve contacto (R7), confirma por voz y llama con `ACTION_CALL` (permiso CALL_PHONE). Solo llamadas telefónicas normales.
7. **R7 — Resolución de contactos.** Búsqueda por nombre en Contactos, tolerante a mayúsculas y acentos. Si hay más de una coincidencia, pregunta cuál ("Tengo Mamá y Mamá Trabajo, ¿cuál?"). Si no hay ninguna, lo dice. Contactos con varios números: usa el principal o el móvil.
8. **R8 — Música.** "Morgana, poné la lista rock nacional en YouTube Music" → intent de reproducción por búsqueda (`MEDIA_PLAY_FROM_SEARCH`) dirigido a YouTube Music. Controles: pausa, seguí, siguiente, anterior → vía MediaSession / MediaController de la sesión activa. Para pausar, la música siempre se nombra ("pausá la música", "pará la música"): "pausa" sola es la pausa de Morgana (R3). Si la búsqueda no encuentra la lista exacta, se acepta lo que la app reproduzca y Morgana dice qué está sonando.
9. **R9 — Respuesta ante lo que no entiende.** "No entendí, ¿podés repetir?" — máximo un reintento. Si falla de nuevo, dice "No te entendí" y vuelve a esperar la palabra clave. Si el reconocedor falla por falta de red, dice "No tengo conexión" y vuelve a esperar la palabra clave, sin reintento (repetir no sirve); los demás fallos del reconocedor siguen el camino del reintento.
10. **R10 — Onboarding de permisos.** Pantalla que guía paso a paso: micrófono, notificaciones, acceso a notificaciones, contactos, teléfono, exclusión de optimización de batería, y el aviso de "configuración restringida" para APKs instalados a mano (Android 13+). Muestra qué está concedido y qué falta.

### Requisitos no funcionales
- **NF1 — Latencia:** < 2 s desde que el usuario termina de hablar hasta que Morgana empieza a responder (objetivo). Loguear tiempos por etapa.
- **NF2 — Estabilidad:** el servicio sobrevive ≥ 1 h con pantalla apagada, música sonando y auriculares Bluetooth en ambos teléfonos de prueba.
- **NF3 — Datos:** en espera de palabra clave, 0 tráfico de red.
- **NF4 — Privacidad:** nunca se guarda audio. Los logs no incluyen contenido de mensajes ni de notificaciones en builds release.
- **NF5 — Seguridad:** toda acción que envía algo o contacta a alguien (R5, R6) requiere confirmación verbal. El contenido de notificaciones es **dato**, nunca se interpreta como orden.
- **NF6 — Audio:** cuando Morgana habla, la música baja de volumen (ducking) y vuelve después. Debe funcionar con micrófono de auriculares Bluetooth y del auto.
- **NF7 — Manos libres:** ningún flujo de R1–R9 requiere mirar o tocar la pantalla, salvo el fallback de R5 y la reanudación de R3.

### Dispositivos de prueba
| Equipo | Android | Notas |
|---|---|---|
| Samsung A34 | 16 (One UI 8.5) | Principal. Gestión de batería agresiva ("apps en suspensión profunda"). Aplica configuración restringida. |
| Motorola G22 | 12 | Gama baja: referencia de performance y versión mínima. |

### Stack y restricciones técnicas
- **Lenguaje:** Kotlin. **UI:** Jetpack Compose (mínima: activar/pausar, estado, onboarding, logs de debug).
- **Asincronía:** Coroutines + Flow / StateFlow.
- **minSdk 31** (Android 12) — **targetSdk 36** (Android 16) — **compileSdk 37.1**.
- **Build:** Gradle Kotlin DSL + version catalog (`libs.versions.toml`).
- **Java 17** (bytecode; definida una sola vez en `libs.versions.toml` como `java`).
- **IDE:** Android Studio Rabbit 2 (2026.2.2) o superior. La versión de AGP no puede superar la que soporta la última versión estable de Android Studio; el sync del IDE forma parte de la verificación de cualquier cambio de toolchain.
- **Inyección de dependencias:** manual (un `AppContainer` simple). Sin Hilt en v1.
- **Voz a texto:** `SpeechRecognizer` de Android (es-AR, fallback es-ES).
- **Texto a voz:** `TextToSpeech` de Android (es-AR si está disponible), voz femenina.
- **Palabra clave:** Vosk (`vosk-model-small-es-0.42`, `com.alphacephei:vosk-android`) con gramática restringida: la clave "morgana", 12 distractoras y `[unk]`; detección sobre el resultado parcial (configuración D2). Decidido en el spike de la etapa 1 (ver Decisiones, 2026-12-03, y "Conclusión del spike" en `docs/spike-wake-word.md`).
- **Modelos:** se descargan al compilar con una tarea de Gradle (URL y SHA-256 fijados en `libs.versions.toml`, caché en `~/.gradle/jervy-models/`) y se empaquetan como assets. No se versionan en git.
- **Intérprete de órdenes v1:** gramática / reglas propias en Kotlin, sin red. Detrás de una interfaz para poder reemplazarlo por un LLM en v2.
- **Dependencias permitidas:** solo las aprobadas en un plan.

### Arquitectura
Pipeline con una interfaz por etapa:

```
WakeWordDetector → SpeechToText → CommandParser → Action → Speaker
```

- `:core` — **módulo Gradle Kotlin/JVM puro (sin dependencia del SDK de Android)**: interfaces de las etapas del pipeline (con `kotlinx-coroutines-core`), modelos de comando (`Command` sealed class), `CommandParser`, máquina de estados, normalización de texto. Totalmente testeable con JUnit y preparado para Kotlin Multiplatform a futuro. El resto (`audio/`, `actions/`, `system/`, `ui/`) son paquetes dentro del módulo `:app`, que depende de `:core`.
- `audio/` — implementaciones de wake word, STT, TTS, audio focus, routing Bluetooth.
- `actions/` — un archivo por comando (`ReadNotificationsAction`, `SendWhatsAppAction`, `CallContactAction`, `PlayMusicAction`, `MediaControlAction`, `StopAction`, `PauseAction`). Sumar un comando no toca el núcleo.
- `system/` — `MorganaService` (foreground service), `MorganaNotificationListener`, repositorio de contactos, permisos.
- `ui/` — pantallas Compose.

**Máquina de estados** (en `core/`, explícita):
`PREPARANDO → SALUDANDO → ESPERANDO_PALABRA → ESCUCHANDO_ORDEN → PROCESANDO → (CONFIRMANDO) → HABLANDO → ESPERANDO_PALABRA`
- PAUSADO se alcanza desde cualquier estado y descarta la orden en curso. Reanudar vuelve a PREPARANDO (si no terminó de preparar), a SALUDANDO (si el saludo no había empezado) o a ESPERANDO_PALABRA.
- R9: si la orden no se entiende, no se escuchó nada o falla el reconocedor, después de HABLANDO vuelve a ESCUCHANDO_ORDEN una sola vez; si falla de nuevo, dice "No te entendí" y vuelve a ESPERANDO_PALABRA. Sin red, dice "No tengo conexión" y vuelve a ESPERANDO_PALABRA sin reintento.
- CONFIRMANDO entra en la etapa 5 (R6).
- Un evento que no corresponde al estado se ignora, con aviso en el log.

El micrófono nunca escucha órdenes mientras Morgana habla.

### Convenciones
- **Estilo:** ktlint (oficial de Kotlin) + Android Lint. Sin warnings nuevos.
- **Naming:** clases en PascalCase, funciones/variables en camelCase, recursos en snake_case. Textos de usuario en `strings.xml` (español).
- **Tests:**
  - `core/` con JUnit + kotlinx-coroutines-test; cobertura alta del parser y la máquina de estados.
  - **Corpus de frases:** `core/src/test/resources/frases.txt` con frases reales en español rioplatense ("mandale", "poneme", "che Morgana fijate si…") y el comando esperado. Es la suite de regresión del parser; se amplía con cada frase que falle en la calle.
  - Lo que depende de Android se prueba a mano en el teléfono, con checklist en la revisión de cada paso.
- **Commits:** Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).
- **Logs:** tag `Morgana`, con tiempos por etapa del pipeline (NF1) en nivel Info: algunos teléfonos (el Motorola) ocultan Debug.

### Comandos
```bash
./gradlew assembleDebug        # compilar
./gradlew installDebug         # instalar en el teléfono conectado
./gradlew test                 # tests unitarios
./gradlew lint ktlintCheck     # lint
adb logcat -s Morgana          # ver logs
```

## Roadmap v1 (cada etapa = 1 a 3 pasos; cerrar con prueba en la calle)
0. **Scaffolding:** el proyecto base lo crea el usuario con el asistente de Android Studio (Empty Activity, Compose, Kotlin DSL, minSdk 31). Claude Code completa: módulo `:core` y paquetes de la Arquitectura vacíos, ktlint configurado, revisión del `.gitignore` (`local.properties` y `.idea/` fuera del repo), targetSdk 36. Criterio de éxito: `./gradlew assembleDebug`, `./gradlew test` y `./gradlew installDebug` funcionan desde la terminal y la app abre en el Samsung.
1. **Spike de riesgo:** foreground service + notificación + palabra clave + "hola" por TTS, sobreviviendo 1 h con música y Bluetooth en ambos teléfonos. Decidir motor de wake word. (R1, R2, NF2, NF3)
2. **Pipeline completo + máquina de estados + parser v1** con "pausa" y "es todo por hoy". (R3, R9, NF6)
3. **Onboarding de permisos.** (R10)
4. **Notificaciones.** (R4)
5. **Contactos + llamadas.** (R7, R6)
6. **WhatsApp.** (R5)
7. **Música.** (R8)
8. **Pulido para portfolio:** README con arquitectura y decisiones, video demo, APK firmado.

## Decisiones tomadas
- 2026-11-23 — Solo Android; iOS a futuro y reducido. — iOS no permite escucha continua, leer notificaciones ajenas ni automatizar otras apps.
- 2026-11-23 — Sin Play Store, distribución por APK. — Proyecto de portfolio/personal.
- 2026-11-23 — Kotlin nativo, no React Native. — Services, notificaciones y audio son nativos; con RN igual habría que escribirlos en Kotlin.
- 2026-11-23 — Sin AccessibilityService en v1. — Frágil y difícil de distribuir; se priorizan APIs oficiales.
- 2026-11-23 — Parser por reglas en v1, LLM en v2. — Más simple, offline y testeable; el LLM entra detrás de la misma interfaz.
- 2026-11-23 — targetSdk 36 con compileSdk 37.1. — Se compila contra las APIs nuevas sin adoptar todavía los cambios de comportamiento de Android 17, que no están probados. Se usa 37.1 (versión menor) porque Compose 1.13 (BOM 2026.11.01) lo exige. La regla de lint `OldTargetApi` queda desactivada; revisarla al probar en Android 17.
- 2026-11-23 — core/ como módulo Gradle JVM puro (`:core`), no como paquete de app. — El compilador impide imports de Android y deja el camino listo para KMP.
- 2026-11-23 — Gradle 9.9.2 con AGP 9.5.2. — AGP documenta 9.6.0 como mínimo (no lista 9.9 como probada); verificado con el build completo (assemble, test, lint, ktlintCheck), instalación en ambos teléfonos y sync de Android Studio.
- 2026-11-24 — Porcupine descartado como motor de palabra clave. — Según Picovoice, las keys del plan gratuito dejaron de funcionar el 30/06/2026, no hay plan no comercial y valida la AccessKey por red (choca con NF3).
- 2026-11-24 — Modelos descargados por Gradle con SHA-256 fijado y caché local en `~/.gradle/jervy-models/` (fuera de `caches/` para que la limpieza automática de Gradle no la borre). — Repo liviano, build reproducible y offline con la caché llena; la app no necesita permiso INTERNET.
- 2026-11-24 — Interfaces de las etapas del pipeline en `:core`, implementaciones en `audio/` (y demás paquetes de `:app`). `:core` suma `kotlinx-coroutines-core`. — Mantiene `:core` testeable en JVM y listo para KMP.
- 2026-11-24 — **Riesgo aceptado:** modelo KWS de sherpa-onnx con licencia de datos de entrenamiento no aclarada (GigaSpeech / zh-en). Aceptado solo para uso personal y de portfolio. — **Revisar antes de cualquier publicación o distribución más amplia.**
- 2026-11-25 — Logs de tiempos en nivel Info, no Debug. — El Motorola filtra Debug (`log.tag=I`) y obligaba a cambiar una propiedad del sistema en cada prueba.
- 2026-11-25 — "Simular detección" queda como herramienta de debug (solo builds debuggable), como decorador (`TriggerableKeywordSpotter`) sobre el motor real. — Permite probar el pipeline sin hablar; el motor real sigue recibiendo todo el audio. En release no existe.
- 2026-11-25 — Solo ABI `arm64-v8a` (los dos teléfonos de prueba). Regla de lint `ChromeOsAbiSupport` desactivada. — Ahorra ~30 MB de librerías nativas de Vosk/JNA. Consecuencia: la app no corre en emuladores x86_64.
- 2026-11-25 — Renombre interno completo a Halley, incluido el applicationId (`com.luiscoronel.halley`). — Es el momento más barato: después del onboarding (etapa 3) y con APKs compartidos, cambiar el ID obliga a reinstalar y reconfigurar todo. El caché del modelo conserva el nombre `jervy-models` para no volver a descargarlo.
- 2026-11-25 — El asistente se llama Halley (pronunciado "jeili", voz femenina); antes Jervy. — "jer vi" en Vosk daba activaciones falsas con frases comunes ("ayer vi"): una palabra clave armada con dos palabras cortas y frecuentes es frágil. El TTS en español lee "Halley" como "alei": cuando Halley diga su nombre, el texto hablado se escribe "Jeili".

- 2026-11-26 — Vosk con gramática restringida descartado para "Halley"/"jeili": 17 activaciones falsas en 40 frases trampa (~43 %). Vosk sin gramática tampoco: transcribiría y loguearía todo lo que se dice (NF4), y en el Motorola no alcanzaría la CPU. — Se prueba sherpa-onnx en inglés ("HAILEY"); plan B "Oye Halley".
- 2026-11-27 — "HEY HAILEY" con sherpa descartado. — Dio 0/10 con el umbral en 0.15 (y 1/10 con 0.25) con la pronunciación natural del usuario. Con la voz en inglés del Traductor sí detecta: la integración funciona, pero el modelo en inglés no reconoce la pronunciación rioplatense, y el usuario no le va a hablar en inglés. Sherpa sigue solo con MORGANA, que se pronuncia parecido en los dos idiomas.
- 2026-11-27 — Criterio de tiempo por bloque: "sin pérdida de audio (0 desbordes y la base del atraso estable) y promedio < 50 ms", en lugar de "máximo < 100 ms". — En el Motorola, bloques de hasta 125 ms dejaron como máximo 56 ms pendientes en un búfer de 200 ms, sin perder audio: un pico aislado se recupera en las lecturas siguientes. Lo que importa es no perder audio, no el pico.
- 2026-11-26 — El AAR de sherpa-onnx se baja de los releases de GitHub con una tarea de Gradle (URL y SHA-256 fijados en `libs.versions.toml`, caché `~/.gradle/jervy-models/`) y entra como `files(...)`. — No hay un artefacto Maven verificado y no se commitean 52 MB. Consecuencia: Android Studio no ve las clases de sherpa hasta el primer build.
- 2026-12-01 — El plan B ante activaciones falsas es "Oye Morgana" (antes "Oye Halley"). — Sigue al cambio de palabra clave candidata a "Morgana". La decisión del 2026-11-26 queda como estaba, como registro de lo que se decidió entonces.
- 2026-12-03 — Ronda D2, última de ajuste de Vosk. Las distractoras se eligen según lo que Vosk confunde con la clave en las mediciones. Pueden salir de trampas ya medidas: así entran "morena" y "moreno", y "morgan" se queda porque en las rondas limpias absorbió 7 trampas y ningún acierto. La validación se hace con 8 frases trampa nuevas, que nunca se usaron para ajustar. Reemplaza la regla del 2026-12-01 ("no se ajusta la gramática a medida de las frases nuevas"). Si D2 no cumple, se decide entre B y C sin más cambios de gramática.
- 2026-12-03 — Motor de palabra clave: Vosk (`vosk-model-small-es-0.42`) con gramática restringida, "morgana" y 12 distractoras, detección sobre el parcial (D2). sherpa-onnx queda descartado. — D2 cumplió todos los criterios en la medición final (Motorola 20/20, Samsung 19/19, radio fuerte 0 en 20 min, sin pérdida de audio). Sherpa no reconoce la pronunciación rioplatense. Detalle en "Conclusión del spike" de `docs/spike-wake-word.md`.
- 2026-12-09 — El asistente se llama Morgana (antes Halley), igual que la palabra clave que salió del spike. Se eligió la opción C, el renombre interno completo: clases, tag de log, IDs de canal, package y applicationId `com.luiscoronel.morgana`, frente a cambiar solo lo visible o no cambiar el ID. Cambiar el applicationId es barato ahora, antes del onboarding y de compartir el APK. Va en dos commits: lo visible y la Spec (6.1a), lo interno (6.1b). La regla de escribir "Jeili" para el TTS queda sin efecto.
- 2026-12-09 — El build release se firma con la clave de debug, de forma temporal hasta el APK firmado de la etapa 8. — Permite instalar el release encima del debug (misma firma, sin perder datos ni permisos) y medir latencias en un build no debuggable.
- 2026-12-09 — R8 completo en release: sin `packageScope` (se optimiza todo) y con reglas `-keep` para Vosk (`org.vosk.**`) y JNA (las del FAQ oficial de JNA, "JNA on Android", con `-dontwarn java.awt.*`) en `app/src/main/keepRules/rules.keep`. Reemplaza la decisión de dejar el `packageScope` del template (`androidx.**`, `kotlin.**`, `kotlinx.**`) sin reglas. — Con el alcance parcial, R8 sacó de `kotlin.collections` algunas clases internas de `CollectionsKt` y dejó otras: la app crasheaba al arrancar con `IllegalAccessError` (Motorola, 21:41). Si R8 completo sigue fallando después de un par de intentos, el release queda sin R8 (`enable = false`) y R8 vuelve a la etapa 8.
- 2026-12-10 — Saludo al activar (R1) en lugar del precalentamiento silencioso del TTS (utterance con volumen 0): saluda según la hora y abre el micrófono al terminar. Calienta el TTS y además avisa cuándo empieza a escuchar. — Una sola vez por activación; si se pausa antes de que empiece, se dice al reanudar. La franja horaria (`DayPeriod`) vive en `:core` y se testea en JVM.
- 2026-12-10 — Se saca `logInputInfo()` de `AudioRecordSource` (consulta de `routedDevice` y de los `isAvailable()` de AGC, NS y AEC). — Corría entre `startRecording()` y la primera lectura y en la primera apertura del Motorola tardó 902 ms (desborde). El diagnóstico del micrófono está cerrado y, sin SCO, el micrófono siempre es el del teléfono, así que no aporta para el 1.3.
- 2026-12-10 — El TTS y el modelo se preparan al abrir la app (el TTS calentado en silencio, con una frase a volumen 0) en el `AppContainer`, compartidos con el servicio (`Prepared` en `:core`); el botón Activar se habilita cuando están listos. Se liberan cuando no los usan ni la pantalla ni el servicio: al cerrar la pantalla con atrás sin activar, o al cerrar el servicio con la pantalla cerrada. Con el botón de inicio se conservan mientras viva el proceso. El saludo pasa a "… Hablame después del bip." y el bip suena antes de abrir el micrófono. Sin "iniciando…" en la notificación; si la preparación falla, no se puede activar. Reemplaza al saludo después de cargar el modelo (2b-0) y al 2b-1 (saludo sin esperar al modelo). — En el 2b-0 (Motorola, release) la primera frase fría tardó 4,4–5 s y el saludo empezaba a 6–7 s de tocar Activar.
- 2026-12-10 — Activación automática (2b-3): al terminar la preparación, con los permisos concedidos y la pantalla visible, Morgana se activa sola, una vez por apertura de la pantalla (`shouldAutoActivate` en `:core`). Sin botón Activar: la pantalla tiene "Apagar" (detiene el servicio, libera y cierra la pantalla); Pausar/Reanudar quedan solo en la notificación y Cerrar se comporta como Apagar. El saludo pasa a "… Te escucho." y ya no suena el bip después: el micrófono se abre al terminar de hablar (el bip después de la palabra clave sigue). La liberación de la voz y el modelo corre fuera del hilo principal. — Abrir la app ya expresa la intención de usarla; sin botón Activar, si Cerrar dejara la pantalla abierta no habría cómo volver a activar.
- 2026-12-11 — La preparación del TTS y del modelo queda en paralelo; se descarta prepararlos en secuencia (primero el modelo, después el TTS y su calentamiento). Los logs de mediciones fuera del spike van en `docs/logs/` (`docs/spike-logs/` queda para el spike). — Medido en el Motorola (release, 3 aperturas en frío cada uno): en paralelo ~7,2 s, en secuencia ~8,9 s. La espera es la primera frase del TTS (~5,3 s aunque corra sola), no la competencia por la CPU: en paralelo la carga del modelo (~2 s) queda tapada.
- 2026-12-11 — Atrás se comporta igual que inicio: manda la pantalla al fondo, conserva la voz y el modelo y, si estaba preparando, Morgana se activa al volver. No se intercepta atrás. Corrige la decisión del 2026-12-10 (preparar al abrir la app), que decía que atrás sin activar los liberaba: para liberar está "Apagar". — Desde Android 12 (minSdk 31) atrás en la pantalla raíz no la cierra: hace `moveTaskToBack` (visto en el Motorola, 2026-12-11). Es el comportamiento que esperan los usuarios, y al volver no hay que esperar otra preparación.
- 2026-12-15 — En el 1.3 se mide solo con el micrófono del teléfono (sin SCO), también en el bolsillo y en el auto. Si el micrófono Bluetooth o del auto se usa para la orden (NF6) se decide en la etapa 2, con el STT. La exclusión de la optimización de batería y los ajustes de batería del Samsung los cambia el usuario a mano; pedirla desde la app sigue en el R10 (etapa 3). El ducking (NF6) sigue en la etapa 2: en el 1.3, Morgana habla sobre la música. — Escuchar la palabra clave por SCO pasaría la música a mono de llamada.
- 2026-12-15 — Voz a texto (2.1): `SpeechRecognizer` con el reconocedor por defecto del teléfono, que puede usar red; no se fuerza el reconocimiento en el teléfono. NF3 (0 tráfico) aplica solo a la espera de la palabra clave. — Es lo que pide el Stack; si hace falta reconocer sin red se decide aparte (ver Pendientes).
- 2026-12-15 — El texto de la orden se loguea solo en builds debuggable; en release, solo su largo y los tiempos (NF4). — Una orden puede incluir el texto de un mensaje (R5).
- 2026-12-15 — Primero el beep y después la orden: el usuario espera el beep para hablar. Decir la orden de corrido queda como posible mejora (Pendientes). — Lo que se dice antes de que el reconocedor esté listo (258–545 ms después de la detección) se pierde.
- 2026-12-15 — "Pausa" sola es siempre la pausa de Morgana (R3); para pausar la música se la nombra ("pausá la música", "pará la música"), y esas frases son `Unknown` hasta la etapa 7 (R8). — La spec usaba "pausa" para las dos cosas (R3 y R8).
- 2026-12-15 — Parser v1 (2.3): se compara la frase completa, no se busca si la contiene, después de normalizar (sin tildes, con ñ) y de sacar "morgana" del principio y las muletillas del principio y del final (che, bueno, listo, dale, eh, por favor, porfa, gracias, a ver, ya). "Morgana" al final no se saca: "pausa Morgana" es `Unknown`, porque la orden siempre va después del nombre y del beep. `CommandParser.parse` es `suspend`, para poder reemplazarlo por un LLM en la v2. "Cortá" es `Stop`. — Con la frase completa, el contenido de un mensaje ("…que diga pausa") o una negación no se toman como orden (NF5); las variantes nuevas se suman al corpus.
- 2026-12-15 — El 2.2 se parte en tres pasos: 2.2a máquina de estados pura en `:core`; 2.2b orquestador en `:core` que corre el bucle con la máquina y las interfaces del pipeline; 2.2c el servicio usa el orquestador. La máquina suma PREPARANDO y SALUDANDO (antes eran banderas sueltas en el servicio) y el camino del R9 (un reintento). CONFIRMANDO entra recién en la etapa 5. Los eventos que no corresponden a la fase se ignoran con aviso en el log, en lugar de tirar una excepción. — Pausar y "Simular detección" pueden llegar en cualquier momento; la máquina como función pura se prueba entera en la JVM.
- 2026-12-15 — En el segundo fallo del R9, Morgana dice "No te entendí" y vuelve a esperar la palabra clave. — Decisión del usuario; la spec decía solo "después vuelve a esperar la palabra clave".
- 2026-12-15 — R9 sin red: si el reconocedor falla por falta de red (`ERROR_NETWORK` o `ERROR_NETWORK_TIMEOUT` → `SpeechResult.NoConnection`), Morgana dice "No tengo conexión" y vuelve a esperar la palabra clave, sin reintento. En la máquina es el evento `CommandFailed`. — Decisión del usuario: repetir no sirve sin red.
- 2026-12-15 — Orquestador (2.2b): `Assistant` en `:core` corre el bucle con la máquina de estados. Todos los eventos (Pausar, Reanudar, fin de cada trabajo) pasan por una sola cola y se atienden de a uno. Cada trabajo lleva un número de tanda y los eventos de tandas viejas se descartan sin aviso. Cada trabajo nuevo espera a que el anterior termine de cancelarse antes de abrir nada. Solo el texto reconocido va al `CommandHandler`; silencio, fallo y falta de red los resuelve el orquestador (R9). Un TTS que falla no es fatal; la preparación, el detector, el reconocedor o el handler que fallan, sí. — Con Pausar y Reanudar rápidos, sin la espera habría dos micrófonos abiertos, o dos colecciones del motor de Vosk, que no es thread-safe (lo mostró un test; el servicio ya lo evitaba con `previous?.join()`).
- 2026-12-15 — Para el 2.4: una acción que falla no apaga a Morgana; dice "No pude hacerlo" y vuelve a esperar la palabra clave. Solo es fatal lo esencial: el micrófono, el modelo y el TTS al preparar. — Decisión del usuario. Hoy (2.2b) un `CommandHandler` que falla corta `Assistant.run()`; se cambia en el 2.4, con las acciones reales.
- 2026-12-15 — Se cierran por diseño dos pendientes, con las pruebas del 2.2c (Motorola): "Simular detección" fuera de ESPERANDO_PALABRA (una detección solo se toma en esa fase y el disparador se borra al abrir la escucha; el toque de las 21:53:01 cayó ~150–250 ms después de terminar la respuesta, ya esperando la palabra clave, según el bloque de audio en que se detectó) y pausar mientras carga el modelo (desde el 2b-3 el servicio arranca con la preparación terminada; pausar durante el saludo, 21:53:22, corta el saludo y al reanudar no lo repite).
- 2026-12-15 — Las pruebas largas del 1.3 (1 h, bolsillo, auto) van solo en el Motorola. En el Samsung, la línea de base en la mesa y dos pruebas cortas de batería (15–20 min). — El Samsung es el teléfono de uso diario del usuario.

## Pendientes
- v2: LLM con tool calling para lenguaje natural (con defensa contra inyección de prompts desde notificaciones; API key fuera del APK o configurada por el usuario).
- v2: AccessibilityService como fallback (tocar "enviar" en WhatsApp, abrir listas en YouTube Music).
- Llamadas por WhatsApp.
- Atender / rechazar llamadas entrantes por voz (útil manejando).
- "Morgana, ¿qué está sonando?" y control de volumen.
- Registrarse en Android developer verification antes de que llegue a Argentina (expansión global prevista para 2027) para poder seguir compartiendo el APK.
- Explorar el caso repartidores/conductores (validar con usuarios reales; no automatizar apps de terceros por sus términos de uso).
- iOS reducido (Siri Shortcuts / App Intents) reutilizando `:core` con Kotlin Multiplatform.
- Limpiar warnings de lint heredados del template: `UnusedResources` (7) y `RedundantLabel` (1).
- Convention plugin (`build-logic/`) para la configuración compartida entre módulos (Java, ktlint), cuando haya más módulos que `:app` y `:core`.
- `ktlintCheck` imprime `WARNING: sun.misc.Unsafe::objectFieldOffset has been called…`: viene del compilador de Kotlin que trae ktlint 1.8.0 corriendo sobre JDK 25 (daemon). No rompe nada; revisar al actualizar ktlint.
- Etapa 8: renombrar el repo en GitHub (`jervy-voice-assistant`; GitHub redirige la URL vieja) y la carpeta local; actualizar el remote si hace falta y volver a abrir el proyecto en Android Studio. La memoria de Claude Code está guardada por la ruta de la carpeta: la de la ruta vieja queda huérfana.
- Lint avisa versiones nuevas (2026-12-09): Gradle 9.9.3, Compose BOM 2026.12.00 y Kotlin 2.5.0. Desde el 6.1b también el plugin de ktlint 15.0.0 (usamos 14.2.0). Evaluarlas en un paso aparte, con el mismo criterio de toolchain (ver Stack).
- Lint `AndroidGradlePluginVersion`: hay AGP 9.5.3 (usamos 9.5.2). Antes de actualizar, verificar que la última versión estable de Android Studio la soporte (ver Stack) y hacer el sync del IDE.
- Si falla un "Hola" no se avisa: si el TTS falla siempre, Morgana queda sin voz y sin aviso. Revisar en la etapa 2.
- Al cerrar el 1.3: revisar `AudioLevel` y sus logs de nivel (cada 5 s y al soltar el micrófono). Se dejaron para medir bolsillo y auto en el 1.3; decidir si quedan (¿solo en debug?) o se sacan.
- Etapa 8: el build avisa `Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so, libjnidispatch.so, libvosk.so`. Probablemente falta el NDK: AGP lo usa para sacar los símbolos de debug de las `.so`. Revisar antes del APK firmado: con el strip, el APK podría pesar menos (si las `.so` traen símbolos).
- Etapa 8: revisar las reglas `-keep` de R8. Las de JNA vienen del FAQ oficial, que las da para JNA 4.4.0 (usamos 5.18.1): cubren `com.sun.jna.*` y no los subpaquetes (`com.sun.jna.ptr`, `com.sun.jna.internal`, etc.). La de Vosk conserva todo `org.vosk.**`; se podría acotar. Con R8 completo el APK release pesa 51,8 MB (52,0 MB con el alcance parcial): casi todo es el modelo y `libvosk.so`.
- `tools/ronda.sh` con el conjunto `audio`: en el tramo fuerte (Motorola, 2026-12-02) marcó `MÚSICA` (16:54:08) y `PODCAST` (16:54:10) seguidos, antes de que se abriera el micrófono, y no escribió `RADIO` ni `FIN`. El tramo se tomó de la apertura del micrófono a la pausa. Revisar si el script avanza de tramo con un solo Enter o si se cortó antes de terminar.
- Antes de la etapa 8: verificar en la fuente (repo de Vosk y página de modelos de alphacephei) la licencia de Vosk y la de `vosk-model-small-es-0.42`. El doc del spike dice "Apache 2.0" para los dos, sin la fuente citada.
- Etapa 3 (onboarding): detectar si el micrófono quedó concedido como "Solo esta vez" y explicar que hay que elegir "Mientras la app está en uso"; con "Solo esta vez" Android lo revoca cuando la app queda en segundo plano sin el servicio. Pasó en los dos teléfonos en la prueba del 6.1b. Verificar qué API lo permite: `checkSelfPermission()` da "concedido" igual, así que puede que solo se pueda explicar la opción, no detectarla.
- Etapa 8, antes de compartir el APK: sacar o proteger en release el log `Vosk final` (`VoskKeywordSpotter`, nivel Info). Escribe lo que Vosk oyó cerca del teléfono, palabras de la gramática incluidas (NF4).
- 1.3: la preparación tarda ~11 s (TTS inicializado en ~2,1 s, primera frase ~8 s) cuando el TTS estuvo un rato largo sin usarse, contra ~7,2 s en aperturas seguidas (Motorola, 2026-12-11: pasó a las 17:58, 18:36 y 20:31). Medirlo junto con el TTS frío después de mucho tiempo en espera. Se repitió en el 1.3-1: 11,6 s y 10,7 s después de ~15–25 min sin abrir la app (Motorola, 2026-12-15, 16:38 y 17:28).
- Etapa 3 (onboarding, R10): decidir si las notificaciones (Android 13+) son obligatorias para activar a Morgana. Hoy `MainActivity` exige micrófono y notificaciones: si se rechazan las notificaciones, no se activa y muestra "Dar permisos". Además, después de dos rechazos Android deja de mostrar el diálogo y "Dar permisos" no hace nada: hay que mandar a los ajustes.
- 1.3: tasa de detección. En la medición del 2c-1 (sin música, cerca del teléfono) el Motorola detectó 8 de 10 "Morgana", con tres `Vosk final: "morgan"` que no activaron (2026-12-11, 21:26); en el spike había dado 20/20. En el 2c-2 dio 10 detecciones, con un "morgan" que el usuario atribuye a una mala pronunciación (2026-12-15, 15:31:17); el Samsung dio 11/11 en el 2c-1 y 10/10 en el 2c-2. Medirlo en el 1.3. En el 1.3-1 (mesa, 20 intentos): Motorola 19/20 a 30 cm y 18/20 a 2 m (los dos fallos, "morgan"); Samsung 19/20 y 16/20. Sigue en el 1.3-2 a 1.3-4.
- Posible mejora (decidido en el 2.1, 2026-12-15): decir la orden de corrido ("Morgana pausa"), sin esperar el beep. Hoy primero suena el beep y después se dice la orden; lo que se dice antes de que el reconocedor esté listo se pierde.
- Reconocimiento de la orden sin red (2.1, 2026-12-15): el reconocedor por defecto del Motorola no reconoce sin datos (`NETWORK` a los 5 s, "No te escuché") y el teléfono no ofrece reconocimiento local (`isOnDeviceRecognitionAvailable=false`). El Samsung sí lo ofrece (`true`; probablemente `com.google.android.as`), sin probar. Manejando puede no haber señal: decidir si hace falta reconocimiento local (y con qué motor) o si alcanza con avisar que no hay conexión (R9, paso 2.4).
- KMP: `TextNormalizer` (`:core`, 2.3) usa `java.text.Normalizer` para sacar las tildes, que solo existe en la JVM. Reemplazarlo cuando `:core` pase a Kotlin Multiplatform.
- `PreparedTest` usa `runCurrent()` (API experimental de `kotlinx-coroutines-test`) sin `@OptIn(ExperimentalCoroutinesApi::class)`: el compilador da avisos de opt-in en cada uso (visto en el 2.2b, que sí lo pone en `AssistantTest`).
- 2.4: probar en el Samsung lo del 2.2c (orden con pantalla encendida, apagada y bloqueada, silencio dos veces, Apagar escuchando la orden), junto con las acciones. El 2.2c se cerró solo con el Motorola: no tocó nada que dependa de la versión de Android.
- 2.4: "Morgana" sola en el reintento del R9. Después de "¿podés repetir?" al usuario le sale natural volver a decir "Morgana" (2.2c, Motorola, 21:37); con el parser da `Unknown` y terminaría en "No te entendí". Propuesta: si en el reintento el texto es solo "Morgana", volver a escuchar la orden sin gastar el intento. "Morgana" seguida de la orden ya funciona (el parser la saca del principio).
- Evaluar el pre-commit hook de ktlint (`./gradlew addKtlintCheckGitPreCommitHook`) para revisar el formato antes de cada commit.
