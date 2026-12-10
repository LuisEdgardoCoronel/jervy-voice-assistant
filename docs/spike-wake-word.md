# Spike de palabra clave (etapa 1)

Registro de las pruebas del spike: foreground service + palabra clave + "Hola" por TTS (R1, R2, NF1, NF2, NF3).
Teléfonos: Samsung A34 (Android 16) y Motorola G22 (Android 12), ambos `arm64-v8a`.

## Conclusión del spike

**Resultado:** Halley detecta su palabra clave con **Vosk** (`vosk-model-small-es-0.42`, modelo chico en español) y una **gramática restringida con palabras distractoras**. La palabra clave es **"Morgana"**. Todo corre en el teléfono, sin red. Se cerró el 2026-12-03.

### Qué se buscaba

Una palabra clave local (R2) que funcionara con la pronunciación rioplatense del usuario, en dos teléfonos: un Samsung A34 (Android 16) y un Motorola G22 (Android 12, gama baja, la referencia de performance). Criterios de aceptación:

| Criterio | Umbral |
|---|---|
| Aciertos a ~30 cm, pronunciación natural | ≥ 18 / 20 |
| Activaciones falsas con audio real (música, podcast, radio) | ≤ 2 por hora |
| Tiempo por bloque en el Motorola | sin pérdida de audio y promedio < 50 ms |
| Frases trampa nuevas (8 × 5, nunca usadas para ajustar) | referencia, sin umbral |

El umbral de falsas se relajó durante el spike, de "≤ 2 / 40 trampas" a "≤ 2 por hora con audio real". Una falsa no ejecuta nada: Halley dice "no entendí" y vuelve a escuchar, y toda acción con efecto pide confirmación verbal. Las trampas, armadas para engañar al motor, quedaron como referencia para comparar.

### Qué se comparó

| Candidato | Resultado | Por qué quedó afuera |
|---|---|---|
| Porcupine (Picovoice) | no se probó | El plan gratuito dejó de existir y valida la clave de acceso por red (choca con NF3, 0 tráfico en espera) |
| Vosk, "Jervy" ("jer vi") | descartado | Dos palabras cortas y frecuentes: "ayer vi" activaba |
| Vosk, "Halley" ("jeili") | 17 / 40 falsas en trampas | El modelo en español no tiene "jeili" y confunde las variantes en inglés con frases comunes |
| sherpa-onnx (KWS en inglés), "HEY HAILEY" | 0–1 / 10 aciertos | Con una voz sintética en inglés sí detecta: el modelo no reconoce la pronunciación rioplatense |
| sherpa-onnx, "MORGANA" | como mucho 2 / 10 aciertos, con el umbral más bajo | Igual que arriba; nunca dio falsas, pero sin aciertos no sirve |
| Vosk, "morgana" sola en la gramática (ronda A) | 7 / 10, 22 / 40 falsas | Con una sola palabra posible, Vosk elige "morgana" ante casi cualquier sonido parecido |
| Vosk, "morgana" + 10 distractoras (ronda D) | cumple, con límites | "Se llama Morena" activaba (5/5 en el Samsung); con radio fuerte, 1 falsa en 13 min |
| Vosk, detección sobre el resultado final con confianza por palabra (ronda E) | descartada | La confianza no separa aciertos de falsas y suma ~0,8 s de latencia |
| **Vosk, "morgana" + 12 distractoras (ronda D2)** | **cumple todo** | — |

### Por qué ganó Vosk D2

- **La idea clave son las distractoras.** Vosk con gramática restringida solo puede devolver palabras de una lista. Si la lista tiene solo "morgana", cualquier sonido parecido termina en "morgana". Con palabras parecidas que no disparan nada ("morgan", "mañana", "gana", "amor", "órgano", "margarita", "morena", "moreno"…), las frases cercanas se quedan con la distractora. Las falsas en trampas bajaron de 22/40 (sola) a 7/40 (D) y a 1–2/40 (D2).
- **La detección sale del resultado parcial**, mientras el usuario todavía habla. Por eso el beep llega a ~0,3–0,6 s de la detección y la respuesta, a ~1,0–1,4 s.
- **Resultados finales (D2, 2026-12-03):**

| | Motorola G22 | Samsung A34 |
|---|---|---|
| Aciertos | 20 / 20 | 19 / 19 |
| Trampas nuevas | 2 / 40 | 1 / 40 |
| "Se llama Morena" (falla de la D) | 0 / 5 | 0 / 5 |
| Radio fuerte, parlante a ~50 cm | 0 falsas en 20 min | no se midió |
| Audio real a volumen de conversación (con la D, misma base) | 0 falsas en 57 min | no se midió |
| Tiempo por bloque, promedio | 27–33 ms, sin pérdida de audio | 9–13 ms |

- **Cómo se ajustó sin hacer trampa:** cada cambio de gramática se validó con un juego nuevo de frases trampa, que nunca se usó para ajustar. La última ronda (D2) se declaró de antemano como la última: si no cumplía, se pasaba a "Oye Morgana" o se adoptaba la D con sus límites, sin tocar más la gramática.

### Límites conocidos

- **Muestras chicas.** 20 intentos y 40 trampas por teléfono, y 20 min de radio fuerte en un solo teléfono. Alcanzan para decidir, no para dar una tasa de error confiable. El uso real (bolsillo, auto, auriculares) se mide en el 1.3.
- **"Morón ganó el domingo"** activó 1 de 5 veces en cada teléfono, y "Me compré un morral nuevo" 1 de 5 en el Motorola. Las frases que empiezan con "mor-" y siguen con algo parecido a "-gana" son el punto débil.
- **Las distractoras se eligieron mirando trampas anteriores** ("morena" salió de "Se llama Morena"). Por eso la validación usó frases nuevas, pero nada garantiza que no aparezcan otras parecidas en el uso real.
- **En el Samsung no se midió audio real**, por decisión del usuario.
- **Un solo hablante.** Todo se midió con la voz del usuario; con otras voces y acentos no se probó.
- **Privacidad en debug:** el log de debug escribe las distractoras que Vosk reconoce (`Vosk final`), que son pedazos de lo que se dice cerca del teléfono, aunque solo palabras de la lista. Se revisa antes de un release (NF4).
- **La primera respuesta después de un rato largo en espera tarda más:** en el Motorola, 4,3 s la primera vez (el TTS estaba frío) contra ~1,1 s las siguientes. El precalentamiento del TTS ya está planeado.
- **Licencias:** Vosk y su modelo en español son Apache 2.0. El modelo de sherpa-onnx tenía la licencia de los datos de entrenamiento sin aclarar; al quedar afuera, ese riesgo desaparece.

El detalle de cada ronda, con tablas, horarios y logs (`docs/spike-logs/`), está en las secciones de abajo.

## Cómo medir

- Logs: `adb logcat -s Halley` (hasta el 1.2b.2b el tag era `Jervy`).
- Desde el paso 6.2 (2026-12-09) el selector `-PwakeEngine` ya no existe: `./gradlew installDebug` compila siempre con Vosk. Las menciones de `-PwakeEngine` de abajo son registro.
- Audio Bluetooth: `adb shell dumpsys audio` (esperado `MODE_NORMAL`, sin SCO: la música sigue en A2DP).
- Los logs de tiempos están en nivel Info desde el 1.2b.2b. En el 1.2b.2a estaban en Debug y el Motorola los ocultaba (`log.tag=I`).
- Las detecciones simuladas con el botón de debug aparecen como `Palabra clave detectada: simulada`: no se cuentan en las métricas.

## 1.2b.2a — Audio, beep, TTS y bucle del servicio (sin motor real)

Detección simulada con el botón de debug "Simular detección".

| Prueba | Samsung A34 | Motorola G22 |
|---|---|---|
| Música por auriculares Bluetooth con Jervy escuchando | Sigue en estéreo (A2DP) | Sigue en estéreo (A2DP) |
| Beep y "Hola" por los auriculares | OK | OK |
| Motor y voz de TTS | Google, es-ES (no hay es-AR) | Google, es-ES (no hay es-AR) |
| Pausar mientras habla | Corta la voz | Corta la voz |
| Pausar y reanudar repetido | Sin errores | Sin errores |

**Tiempos:**

| Medición | Valor |
|---|---|
| Primera respuesta: TTS empieza a hablar (en frío) | ~900 ms |
| Respuestas siguientes (en caliente) | ~5 ms |
| Beep termina, desde la detección (dura 150 ms) | ~370 ms |

**Pendiente para el 1.2b.2b:**
- Precalentar el TTS para evitar los ~900 ms de la primera respuesta.
- Investigar los ~370 ms del beep.
- El error de micrófono (con la grabadora de voz grabando) queda para el 1.2b.2b.

## Vosk (1.2b.2b)

**Configuración:**
- Modelo `vosk-model-small-es-0.42` (Apache 2.0), librería `vosk-android` 0.3.75 (JNA 5.18.1).
- "jervi" y "yervi" no están en el vocabulario: gramática `["jer vi","yer vi","jer bi","yer bi","[unk]"]`.
- Detecta sobre el resultado parcial; los finales se loguean (`Vosk final: "..."`) para analizar las activaciones falsas.
- Solo ABI `arm64-v8a`.

**Logs de referencia:** `Modelo de Vosk copiado/verificado en X ms`, `Modelo de Vosk cargado en X ms`, `Vosk: bloque prom X ms, máx Y ms` (cada 10 s), `Palabra clave detectada: <palabra>`, `Beep terminado a X ms`, `TTS empezó a hablar a X ms`.

**Tamaño del APK debug:** 115 MB sin filtro de ABI → 84,7 MB con `arm64-v8a` (el modelo ocupa ~41 MB comprimido y `libvosk.so` ~10 MB).

Resultados parciales: la prueba se cortó al decidir el cambio de nombre (ver Conclusión). "Sin medir" = no se llegó a probar.

| Prueba | Samsung A34 | Motorola G22 |
|---|---|---|
| Copia del modelo, primer arranque | 0,7 s | 1,8 s |
| Copia/verificación, arranques siguientes | sin medir | 10 ms |
| Carga del modelo | 1,2 s | ~2 s |
| Tiempo por bloque de 100 ms, prom / máx (criterio: < 100 ms en el Motorola) | 7–9 / 33–89 ms | 26–29 / 91–104 ms (el máximo superó una vez los 100 ms; el promedio sobra) |
| Aciertos de "jervi"/"yervi" | Un fallo observado: Vosk reconoció "jer yer" y "vi" por separado | sin medir en detalle |
| Frases trampa | sin medir | **"ayer vi" disparó una detección** |
| `Vosk final: "yer"` | — | Aparece con otras palabras (no era la palabra clave) |
| Beep terminado, desde la detección | 325–537 ms (variable) | sin medir |
| Música, pantalla apagada, Bluetooth, pausa, errores | sin medir | sin medir |

**Bug observado:** pausar mientras carga el modelo deja que el micrófono se abra ~60 ms después de la pausa (Motorola, 15:26:27.828 → 27.888). Anotado en Pendientes de `CLAUDE.md`.

**Conclusión:** el rendimiento de Vosk alcanza en los dos teléfonos (incluido el Motorola de gama baja), pero "jer vi" da activaciones falsas con frases comunes ("ayer vi"): con una palabra clave armada con dos palabras cortas y frecuentes del español, la gramática no alcanza para descartarlas. **Por eso el asistente cambia de nombre a Halley** (pronunciado "jeili"). La evaluación de Vosk sigue con la palabra clave nueva.

## Vosk con "Halley" / "jeili" (1.2b.3b)

**Gramática de diagnóstico:** `["hailey","haley","hayley","halley","hey li","hey lee","hey ley","[unk]"]`. El log (`Palabra clave detectada: <variante>`) dice cuál detectó: se anota la variante de cada acierto para achicar la gramática después.

**Aciertos de "jeili", en silencio.** Se hicieron menos intentos de los 20 previstos y no se separaron por distancia:

| Prueba | Samsung A34 | Motorola G22 |
|---|---|---|
| Aciertos | 14 de al menos 17 intentos (≤ 82 %) | 10 / 11 (91 %) |
| Variantes detectadas | hey li 10, hey ley 2, hey lee 1, hayley 1 | hey li 6, hayley 3, hey lee 1 |
| Variantes que nunca aparecieron | hailey, haley, halley | hailey, haley, halley |
| Fallos (`Vosk final`) | 3: "li", "lee", "hey" sueltos | 1: "ley" |
| Tiempo por bloque, prom / máx | 7–9 / 38–72 ms | 19–26 / 77–135 ms (varias ventanas arriba de 100 ms; con la gramática de 4 variantes fue 104 una sola vez) |

Impresión del usuario: el Samsung se notó menos sensible que el Motorola.

**Frases trampa (5 veces cada una, Samsung):**

| Frase | Activaciones / 5 | Variante detectada |
|---|---|---|
| "hay ley" | | |
| "ahí lee" | | |
| "hay líos" | | |
| "hey, listo" | | |
| "jalea" | | |
| "Leila" | | |
| "Kelly" | | |
| "Heidi" | | |

**Música (Samsung):**

| Prueba | Resultado |
|---|---|
| Activaciones falsas en 10 min de música en inglés | |

**Frases trampa, resultado global (Samsung, 2026-11-26, fuente VOICE_RECOGNITION):** 2 "jeili" de control y después las 8 frases, 5 veces cada una (40 en total).
- **19 detecciones en total.** Descontando las 2 de control, hubo **17 activaciones falsas en 40 frases (~43 %)**.
  - Variantes, contando todas las detecciones: hey li 7, hayley 6, hey lee 4, hey ley 1, halley 1.
  - Disparan también las de una sola palabra (`hayley`, `halley`), no solo las de dos.
- **Otros 7 resultados finales sin detección:** "li" ×3, "lee", "ley" y "ley lee" ×2. Hay además 2 detecciones ("hey li", "hey lee") que salieron del resultado final y no del parcial.
- No se pudieron asignar las detecciones a cada frase: las pausas de 10 s entre frases no se distinguen en el log. La tabla de arriba queda sin completar por frase.
- Nivel de cada detección (`Mic (parcial…)`): máx −32 a −45 dBFS, igual que con "jeili". Por el nivel no se distinguen.

Música: sin medir. Con este resultado, se decide antes si vale la pena medirla.

**Conclusión parcial:** Vosk escucha "jeili" sobre todo como "hey li", que es una variante de dos palabras. De las de una palabra solo aparece `hayley`, y pocas veces. Los fallos son mitades sueltas de la clave ("hey", "li", "lee", "ley"). Antes de medir las trampas se investiga por qué el Samsung escucha peor.

## Diagnóstico del micrófono (1.2b.3c)

**Pregunta:** ¿el Samsung escucha peor porque le llega menos señal, o porque la señal viene más procesada?

**Cierre:** la fuente queda fija en VOICE_RECOGNITION y se borró la propiedad `micSource`. El log de nivel se queda y suma una línea `Mic (parcial, N bloques): …` al soltar el micrófono, así cada detección deja el nivel de esa palabra clave.

**Configuración durante el diagnóstico (ya borrada):**
- La fuente se elige al compilar: `./gradlew installDebug -PmicSource=MIC`. Sin la propiedad se usa `VOICE_RECOGNITION`. También acepta `UNPROCESSED`, que falla con error si el teléfono no la soporta.
- Al abrir el micrófono se loguea `Micrófono: fuente …, dispositivo …, UNPROCESSED soportada …, disponibles AGC/NS/AEC …`.
- Cada 5 s se loguea `Mic: RMS prom X dBFS, máx Y dBFS, pico Z dBFS`:
  - "prom" es el RMS de los 5 s; en silencio, el ruido de fondo;
  - "máx" es el bloque de 100 ms más fuerte, o sea la voz;
  - "pico" es la muestra más alta; cerca de 0 indica que satura.
- Las referencias de dBFS: 0 es la escala completa, −90 el silencio digital y cada −6 dB es la mitad de la amplitud.

**Protocolo:** misma habitación, misma voz, teléfono a 30 cm. En cada combinación:
1. 10 s callado.
2. 10 × "jeili", con una pausa de unos 3 s entre cada uno.

**Resultados:**

| Teléfono / fuente | Dispositivo y efectos | RMS de fondo | RMS máx al hablar | Pico | Aciertos / 10 | Variantes |
|---|---|---|---|---|---|---|
| Samsung / VOICE_RECOGNITION | SM-A346M (tipo 15, integrado); UNPROCESSED no soportada; AGC no, NS sí, AEC sí | −58,4 / −59,9 dBFS | sin medir (ver nota) | −32,1 / −40,4 dBFS en silencio | 11 detecciones, 0 fallos en el log | hey li 7, hayley 2, hey lee 2 |
| Samsung / MIC | Igual que VOICE_RECOGNITION | −57,9 / −58,6 dBFS | −23,2 a −36,5 dBFS (en los resúmenes que agarraron voz) | −11,3 a −18,0 dBFS al hablar | 8 / 10; 3 fallos en el log ("lee", "li", "hey" sueltos) | hey li 7, hayley 1 |
| Motorola / VOICE_RECOGNITION | moto g22 (tipo 15, integrado); UNPROCESSED no soportada; AGC sí, NS sí, AEC sí | −64,2 dBFS | −33,4 / −34,9 dBFS | −18,1 / −20,2 dBFS al hablar | 9 / 10; 1 fallo ("hey" suelto) | hey li 5, hayley 3, hey lee 1 |
| Motorola / MIC | Igual que VOICE_RECOGNITION | −56,7 / −53,5 dBFS | −31,6 a −33,9 dBFS | −20,3 a −23,3 dBFS al hablar | 8 / 10; 1 fallo ("li" suelto), 1 sin rastro en el log | hey li 3, hey lee 3, hayley 2 |

**Nota de medición:** cada detección cierra y vuelve a abrir el micrófono, y eso reinicia el resumen de nivel. Con un "jeili" cada 3–4 s casi no se completan los 5 s, así que el nivel de la voz quedó sin medir y solo hay resúmenes de los períodos de silencio. El usuario decidió seguir sin corregirlo: la comparación entre fuentes se hace por aciertos y por el ruido de fondo.

Tiempo por bloque en el Motorola: prom 19–29 ms; máx 175–196 ms en la primera ventana (arranque) y 66–106 ms después.

**Conclusión:**
- **VOICE_RECOGNITION anda igual o mejor que MIC en los dos teléfonos:** Samsung 11 detecciones sin fallos contra 8/10; Motorola 9/10 contra 8/10. Con 10 intentos la diferencia es chica, pero va siempre en la misma dirección.
- **El nivel de la voz es parecido en los dos teléfonos:** el bloque más fuerte queda entre −31 y −36 dBFS y el pico entre −11 y −23. Ninguno satura ni llega tan bajo como para perder la voz. La diferencia de sensibilidad del 3b no se explica por el nivel de entrada.
- **Con VOICE_RECOGNITION baja el ruido de fondo:** en el Motorola pasa de −54/−57 dBFS con MIC a −64 dBFS, por la supresión de ruido. En el Samsung casi no cambia (−58/−60 contra −58/−59).
- **El Samsung no ofrece control automático de ganancia y el Motorola sí.** Ninguno de los dos soporta UNPROCESSED.
- **En esta tanda el Samsung acertó más que en el 3b**, con 11 detecciones y 0 fallos. La "menor sensibilidad" de aquella prueba parece haber sido variación entre tandas (distancia, forma de decirlo) y no el micrófono.
- **Los fallos siguen siendo mitades sueltas** ("hey", "li", "lee"), en los dos teléfonos y con las dos fuentes. Eso apunta a la gramática o al modelo, no al audio.

## sherpa-onnx (1.2c)

**Configuración (1.2c.1):**
- Librería sherpa-onnx 2.0.3 (Apache 2.0), que trae ONNX Runtime (MIT).
  - No está en un repositorio Maven verificado: el AAR (`sherpa-onnx-2.0.3.aar`, 52 MB) se baja de los releases de GitHub con la tarea `downloadSherpaAar`.
  - El SHA-256 fijado es el que muestra GitHub, verificado en la descarga.
  - Trae 4 ABIs; con `abiFilters` queda solo `arm64-v8a`.
- Modelo `sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01`, solo inglés.
  - Su README dice Apache 2.0. Está entrenado con GigaSpeech XL (10.000 h), ver el riesgo aceptado en `CLAUDE.md`.
  - El archivo pesa 17,6 MB y su SHA-256 se calculó en la primera descarga.
  - Se empaquetan solo encoder, decoder y joiner `int8` más `tokens.txt` (5,2 MB).
- El modelo y las keywords se leen directo de assets con el `AssetManager`, sin copiarlos a disco.
- Configuración del motor: 1 hilo, `max_active_paths` 4, `num_trailing_blanks` 1, 80 features a 16 kHz.
- Selector de motor temporal: `./gradlew installDebug -PwakeEngine=sherpa|vosk`, por defecto `sherpa`. El log dice `Motor de palabra clave: …`.
- **Tamaño del APK debug:** 85,2 MB (solo Vosk) → **122,1 MB** (Vosk + sherpa).
  - Las `.so` van sin comprimir en el APK.
  - ONNX Runtime ocupa 22 MB y sherpa 10,7 MB.

**Palabra clave** (`app/src/main/assets/models/sherpa-kws-en/keywords.txt`):
```
▁HA IL E Y :1.0 #0.25 @HAILEY
```
- `:` es el refuerzo (más alto detecta más fácil y también da más falsas). `#` es el umbral (más alto es más exigente). `@` es el nombre que devuelve.
- Las líneas sin `:` ni `#` usan `KEYWORDS_SCORE` (1.0) y `KEYWORDS_THRESHOLD` (0.25) de `SherpaKeywordSpotter`.
- Para ajustarlos alcanza con editar el archivo y reinstalar.
- **Cómo se generaron los tokens:** con la herramienta oficial, que corre en Python como herramienta de desarrollo y no forma parte del build.
  - Entorno: Python 3.12.10, en un entorno virtual aparte con `pip install sherpa-onnx sentencepiece pypinyin click`. Instaló sherpa-onnx 2.0.3, sentencepiece 0.2.3 y pypinyin 0.55.0.
  - Comando: `sherpa-onnx-cli text2token --tokens <modelo>/tokens.txt --tokens-type bpe --bpe-model <modelo>/bpe.model raw.txt out.txt`, con `raw.txt` = `HAILEY :1.0 #0.25 @HAILEY`.
  - Salida: `▁HA IL E Y`.
  - Control: la misma corrida da `▁HE LL O ▁WORLD` y `▁HE Y ▁S I RI`, iguales al `keywords.txt` de ejemplo del modelo.
  - Para el plan B, la misma corrida da `HEY HAILEY` → `▁HE Y ▁HA IL E Y`. También `HAYLEY` → `▁HA Y LE Y`.
  - **La deducción a mano estaba mal:** daba `▁HA I LE Y`. Sus 4 tokens existían en `tokens.txt`, pero el orden de fusión que supuse por el id no es el real. Se usa la salida oficial.

**Logs de referencia:** `Modelo de sherpa-onnx cargado en X ms`, `Sherpa: "HAILEY" (tokens …)`, `Sherpa: bloque prom X ms, máx Y ms` (cada 10 s), `Palabra clave detectada: HAILEY`. sherpa no transcribe, así que no hay equivalente de `Vosk final` (NF4).

**Humo (1.2c.1):**

| Prueba | Samsung A34 | Motorola G22 |
|---|---|---|
| Carga del modelo | 1,26 s (en paralelo con el TTS, 0,83 s) | 3,83 s (TTS 1,76 s) |
| Lee `keywords.txt` desde assets | Sí: el motor se creó sin error y detectó `HAILEY` con tokens `▁HA IL E Y` | Sí |
| Detecta "jeili" | **2 / ~10** con refuerzo 1.0 y umbral 0.25 (valores por defecto). Los demás intentos se ven en el nivel (máx −36 a −42 dBFS), sin detección | **1 / ~10** con los mismos valores |
| Tiempo por bloque, prom / máx | 10–12 / 43–76 ms | 21–29 / 82–134 ms (el máximo supera los 100 ms en 5 de 7 ventanas) |

Sobre el máximo en el Motorola, una hipótesis a confirmar: el modelo decodifica por tramos de varios bloques (`chunk-16`). Así el costo se concentra en un bloque de cada pocos, y el promedio queda bajo (21–29 ms). Con un búfer de `AudioRecord` de 200 ms, un pico de 134 ms no pierde audio. Igual no cumple el criterio "máximo < 100 ms" tal como está escrito.

**Criterios de aceptación (revisados el 2026-11-27):**

| Criterio | Umbral |
|---|---|
| Aciertos de la palabra clave a ~30 cm, pronunciación natural | ≥ 18 / 20 |
| Activaciones falsas en 30 min de audio real: 10 de música en inglés, 10 de podcast en español y 10 de radio en español o en el auto | ≤ 2 por hora (≤ 1 en los 30 min) |
| Frases trampa nuevas (8 × 5, que no se hayan usado para ajustar) | Referencia, sin umbral: se informan por frase |
| Tiempo por bloque en el Motorola | sin pérdida de audio (0 desbordes, base del atraso estable; ver "Desbordes del AudioRecord") y promedio < 50 ms |

**Por qué se cambió el criterio de falsas:**
- **Una activación falsa no ejecuta nada.** Halley hace beep, dice "no entendí" y vuelve a escuchar (R9). Además, toda acción con efecto pide confirmación verbal (NF5).
- **Lo que importa es el uso real.** Cuenta cuántas veces molesta en el uso real, no cuánto resiste frases armadas para engañarlo.
- **Las trampas siguen como referencia.** Las 40 trampas son adversarias a propósito: sirven para comparar motores, pero son un umbral demasiado exigente para decidir.
- **Por qué 30 minutos de audio.** Con 20 minutos, "≤ 2 por hora" equivaldría a 0 falsas, porque una sola daría 3 por hora. Con 30 minutos, una falsa da justo 2 por hora.

**Criterios anteriores (1.2c.1, reemplazados):**
- trampas ≤ 2 / 40;
- 10 min de música en inglés ≤ 1 falsa;
- máximo por bloque < 100 ms (reemplazado el 2026-11-27, después de medir los desbordes).

Sherpa se ajustó con umbral y refuerzo y no cumplió: HEY HAILEY quedó descartado y MORGANA llegó como mucho a 2/10 (ver "Escalera de umbral").

**La medición final se hace solo con Vosk D** (sherpa no cumple). Incluye:
- 20 intentos a ~30 cm, en los dos teléfonos;
- las 8 frases trampa nuevas, 5 veces cada una, en los dos teléfonos, marcadas con `tools/ronda.sh … final`;
- los 30 min de audio real, solo en el Motorola (decisión del usuario), con `tools/ronda.sh … audio`;
- el tiempo por bloque y la pérdida de audio (`AudioDrift`).

**Lo que esta medición no prueba:** el Motorola queda enchufado por USB toda la sesión, así que no mide el consumo de batería ni cómo se comporta el ahorro de batería del teléfono. Eso queda para el 1.3.

Si Vosk D no cumple, se frena y se traen opciones: plan B "Oye Morgana" y, como última opción, openWakeWord. No se ajusta la gramática a medida de las frases nuevas.

## Comparación de palabras clave: "Morgana" y "HEY HAILEY" (rama `spike/wake-word`)

**Pregunta:** antes de seguir ajustando "Hailey", ¿anda mejor "Morgana" (3 sílabas, pronunciación en español)? El nombre de la app se decide con estos resultados. Todo en el **Motorola**, a ~30 cm, fuente VOICE_RECOGNITION, 2026-11-27.

**Preparación:**
- **Vosk:** `morgana` está en el vocabulario de `vosk-model-small-es-0.42` como una sola palabra (tabla de 100.003 palabras extraída del modelo con `tools/SymTab.java`, ver "Herramientas del spike"). También están `morgan`, `mañana`, `gana`, `ganas`, `ganamos`, `amor`, `órgano`, `órganos`, `organizamos`, `margarita`, `freeman` y `por`.
- **sherpa:** tokens oficiales con `text2token` (mismo comando que en el 1.2c.1; control `HELLO WORLD` → `▁HE LL O ▁WORLD`): `MORGANA` → `▁MO R G AN A`; `HEY HAILEY` → `▁HE Y ▁HA IL E Y`; `MORGAN` → `▁MO R G AN` (prefijo exacto de la clave).
- **Marcas:** `tools/ronda.sh` (ver "Herramientas del spike") escribe `adb shell log -t Halley "<RONDA>: INTENTOS | TRAMPA n | FIN"` cuando el usuario aprieta Enter. Las detecciones se asignan al tramo en que ocurren.

**Frases trampa de ajuste para "Morgana"** (5 veces cada una). No se usan en la medición final, que lleva un juego nuevo:

| # | Frase | Qué prueba |
|---|---|---|
| 1 | "Amor, ganamos el partido" | a-mor-ga-na-mos, casi la secuencia completa |
| 2 | "Lo hice por ganas, no por plata" | "por ganas" |
| 3 | "Mi hermano siempre me gana" | "me gana" |
| 4 | "No tengo ganas de ir mañana" | "ganas" y "mañana" |
| 5 | "Mañana organizamos el asado" | "or-ga-ni-…" |
| 6 | "Pedime una margarita" | "mar-ga-…" |
| 7 | "Hay que donar los órganos" | "ór-ga-nos" |
| 8 | "Me encanta Morgan Freeman" | `▁MO R G AN`, prefijo de la clave |

Para "HEY HAILEY" se usan las 8 trampas de "Halley" (1.2b.3b).

### Resumen

| Ronda | Motor y configuración | Aciertos | Falsas en trampas | Por bloque, prom / máx |
|---|---|---|---|---|
| A | Vosk, gramática `["morgana","[unk]"]`, detección sobre el parcial | 7 / 10 | **22 / 40**, más 7 dobles en silencio | 17–19 / 46–73 ms |
| B | sherpa `▁MO R G AN A :1.0 #0.25` | 0 / 10 | 0 / 40 | 20–23 / 68–120 ms |
| Escalera E1 | sherpa MORGANA `:2.0 #0.25` | 0 / 10 | 0 durante los intentos | 21–24 / 68–125 ms |
| Escalera E1 | sherpa HEY HAILEY `:2.0 #0.25` | 1 / 10 (3 / 3 de cerca, máx −34 a −36 dBFS) | 0 durante los intentos | 21–27 / 87–125 ms |
| Escalera E2 | sherpa MORGANA `:3.0 #0.25` | 0 / 10 | 0 durante los intentos | — |
| D | Vosk, "morgana" + 10 distractoras, detección sobre el parcial | **10 / 10** | **7 / 40**, sin dobles | 26–29 / 79–138 ms |
| E | Vosk, gramática de la D, detección sobre el final con confianza (umbral 0, calibración) | 9 / 10 | 6 / 40 con umbral 0 | 18–21 / 55–161 ms |
| Escalera E3 | sherpa HEY HAILEY `:2.0 #0.15` | 0 / 10 | 0 durante los intentos | 28–31 / 110–141 ms |

Estas rondas se midieron con los criterios anteriores (trampas ≤ 2 / 40, máximo por bloque < 100 ms). Los vigentes están en "Criterios de aceptación (revisados el 2026-11-27)": aciertos ≥ 18 / 20, ≤ 1 falsa en 30 min de audio real, trampas como referencia y, en el Motorola, sin pérdida de audio y promedio por bloque < 50 ms.

### Ronda A — Vosk, "morgana" sola

- La primera corrida se descartó: no tenía marcas y la sesión duró ~110 s.
- **Dobles en silencio:** 7 detecciones entre 0,46 y 0,56 s después de reabrir el micrófono, con nivel de fondo (−54 a −70 dBFS). Suenan dos "hola" seguidos. Hipótesis: con una sola palabra en la gramática, el primer parcial después de `reset()` elige esa palabra aunque no haya voz.

| # | Falsas con voz / 5 | Dobles en silencio |
|---|---|---|
| 1 | 2 | 2 |
| 2 | 3 | — |
| 3 | 2 | — |
| 4 | 2 | — |
| 5 | **5** | — |
| 6 | 2 | 1 |
| 7 | 3 | — |
| 8 | 3 | 2 |
| **Total** | **22 / 40** | 5 (más 2 durante los intentos) |

### Ronda B y escalera — sherpa

- El modelo carga en 3,4–3,8 s y lee `keywords.txt` sin error; el audio llega con nivel de voz (máx −41 a −47 dBFS).
- **MORGANA:** 0 / 10 con refuerzo 1.0, 2.0 y 3.0. El modelo en inglés no lleva el "morgana" del usuario a esos tokens.
- **HEY HAILEY :2.0:** 1 / 10 a 30 cm, pero 3 / 3 hablando cerca del teléfono. El nivel pesa mucho.
- **Ninguna activación falsa** en ningún escalón.
- El máximo por bloque supera los 100 ms en casi todas las sesiones.

### Ronda D — Vosk con palabras distractoras

Gramática `["morgana","morgan","mañana","gana","ganas","ganamos","amor","órgano","órganos","organizamos","margarita","[unk]"]`; solo `morgana` dispara. Vosk cargó la gramática completa, sin "Ignoring word missing in vocabulary".

| # | Falsas / 5 (A → D) | A dónde se fue (`Vosk final`) |
|---|---|---|
| 1 | 2 → 0 | "amor ganamos" ×5 |
| 2 | 3 → 2 | "órganos" ×3 |
| 3 | 2 → 1 | "gana", "mañana", "amor"… |
| 4 | 2 → 1 | "ganas mañana", "órgano mañana"… |
| 5 | 5 → 0 | "mañana organizamos" ×5 |
| 6 | 2 → 0 | "margarita" ×5 |
| 7 | 3 → 0 | "órganos", "ganas órganos"… |
| 8 | 3 → 3 | "morgan" ×2; las otras 3 dispararon |
| **Total** | **22 → 7 / 40** | |

- **Sin dobles en silencio:** ninguna detección antes de 1,4 s desde que se abre el micrófono.
- **Más CPU:** el máximo por bloque sube a 79–138 ms y supera 100 en 10 de 17 ventanas.
- **NF4:** con distractoras, `Vosk final` loguea esas palabras (solo las de la gramática). Es un build de debug; se revisa antes de un release.
- **No se hizo D2** (sumar `freeman` y `por`), para no ajustar la gramática a medida de estas 8 frases.

### Ronda E — Vosk, detección sobre el final con confianza por palabra

- `setWords(true)`; detecta solo sobre el final si `morgana` tiene confianza ≥ `MIN_CONFIDENCE` (0 en esta corrida, para calibrar). El parcial ya no se consulta.
- **Reloj:** los tiempos de las palabras cuentan desde que se creó el reconocedor; `reset()` no los reinicia. La latencia válida es la del reloj total.
- **Latencia del final:** 700–940 ms desde que termina "morgana" (una de 1.820 ms en "morgana mañana", porque el final esperó a la segunda palabra). En la D la detección salía del parcial, mientras se hablaba: la E suma ~0,8 s antes del beep.

**Confianza de cada "morgana":**

| | Confianzas |
|---|---|
| Aciertos (9; los otros 2 finales de los intentos fueron "morgan" 0.86 y "órgano" 0.58) | 0.48, 0.54, 0.83, 0.85, 0.86, 0.89, 0.94, 0.95, 1.00 |
| Falsas en trampas (6) | T1: 0.88, 0.48, 0.38, 0.94 · T2: 0.60 · T4: 0.93 ("morgana mañana") |

**Con distintos umbrales** (calculado sobre el mismo log):

| Umbral | Aciertos | Falsas / 40 |
|---|---|---|
| 0 | 9 / 10 | 6 |
| 0.50 | 8 / 10 | 4 |
| 0.70 | 7 / 10 | 3 |
| 0.90 | 3 / 10 | 2 |

- Por frase: T1 4, T2 1, T4 1; las demás 0. "Morgan Freeman" dio 0, contra 3 en la D; "Amor, ganamos" dio 4, contra 0 en la D. Con 5 repeticiones por frase, la variación entre rondas es grande; el total (6–7 / 40) es lo estable.
- **La confianza no separa:** hay falsas con 0.93–0.94, como los mejores aciertos. Ningún umbral llega a ≤ 2 / 40 sin perder la mayoría de los aciertos.
- Por bloque: prom 18–21 ms; máx 55–161 ms (supera 100 en 4 de 17 ventanas, con picos al calcular el final).

**Conclusión parcial:** Vosk con distractoras baja las falsas de ~50 % a ~15–18 %, y la confianza por palabra no mejora eso. Queda lejos de ≤ 2 / 40. Sigue: el paso de los desbordes del AudioRecord y cerrar sherpa con HEY HAILEY bajando solo el umbral (0.15 y 0.10).

### Escalera de umbral — sherpa, HEY HAILEY y MORGANA

En sherpa solo se baja el umbral. HEY HAILEY usa refuerzo 2.0 y MORGANA 3.0. Los escalones alternan las claves: E3 HEY HAILEY #0.15 → E4 MORGANA #0.15 → E5 HEY HAILEY #0.10 → E6 MORGANA #0.10. El E5 no se hizo: HEY HAILEY quedó descartado después del E3 (ver más abajo).

Cada escalón son 10 intentos a ~30 cm en el Motorola, marcados con `tools/ronda.sh … intentos`. Si una clave llega a ≥ 8/10 con 0.15, se saltea su escalón de 0.10 y se hacen sus trampas con 0.15.

| Escalón | `keywords.txt` | Aciertos | Falsas / dobles | Nivel de la voz (máx por ventana de 5 s) | Por bloque, prom / máx |
|---|---|---|---|---|---|
| E3 (21:52:07–21:52:45) | `▁HE Y ▁HA IL E Y :2.0 #0.15 @HEY_HAILEY` | **0 / 10** | 0 / 0 | −39 a −45 dBFS | 28–31 / 110–141 ms |
| E4 (22:13:14–22:14:06) | `▁MO R G AN A :3.0 #0.15 @MORGANA` | **0 / 10** | 0 / 0 | −37 a −44 dBFS | 27–30 / 106–164 ms |
| E6 (22:27:02–22:27:58) | `▁MO R G AN A :3.0 #0.10 @MORGANA` | **2 / 10** | 0 / 0 | −37 a −47 dBFS | 27–29 / 101–135 ms |

- **E3:**
  - Ninguna detección, aunque la voz llegó con nivel normal: −39 a −45 dBFS, como en los escalones anteriores.
  - El promedio por bloque sube a 28–31 ms (con 0.25 era 21–27). Sigue por debajo de 50.
  - No hubo pérdida de audio: la base del atraso quedó fija en 81 ms y el pendiente máximo fue 110 de 200 ms, al arrancar.
  - Bajar el umbral de 0.25 a 0.15 no movió los aciertos: 1/10 antes, 0/10 ahora.
- **Control positivo (E3, configuración `:2.0 #0.15`):**
  - El usuario reprodujo "hey Hailey" con la voz en inglés del Traductor de Google y sherpa detectó HEY HAILEY. El resultado lo informó el usuario; ese tramo no quedó en el log guardado.
  - La integración funciona: `keywords.txt`, tokens, audio y detección.
  - El modelo en inglés no reconoce como esos tokens la pronunciación natural del usuario, que es rioplatense.
- **HEY HAILEY queda descartado** (decisión del usuario, 2026-11-27):
  - Solo detecta pronunciado en inglés, y el usuario no le va a hablar en inglés a Halley.
  - El E5 (HEY HAILEY #0.10) no se hace.
  - Siguen E4 y E6 con MORGANA, que se pronuncia parecido en español y en inglés.
- **E4:**
  - Fueron 5 "morgana", un toque de "Simular detección" (22:13:37) y otros 5 "morgana". Ninguna detección real.
  - La voz llegó con nivel normal: −37 a −44 dBFS.
  - Las 2 detecciones de MORGANA durante la prueba de desbordes (con `#0.25`) no se repitieron con un umbral más permisivo: parecen casuales.
  - "Simular detección" respondió al primer toque, con el micrófono abierto y esperando la palabra clave. El toque cerró y reabrió el micrófono sin errores.
  - No hubo pérdida de audio: la base del atraso quedó en 71–73 ms y el pendiente máximo fue 56 de 200 ms. El bloque máximo fue de 164 ms, el más alto medido con sherpa, y aun así no desbordó.
- **E6:**
  - Hubo 2 detecciones seguidas (22:27:10 y 22:27:13), las dos con voz en ese tramo: máx −39 y −45 dBFS. La segunda llegó 1,7 s después de reabrir el micrófono. No hubo más detecciones en los ~38 s restantes.
  - La marca `INTENTOS` (22:27:02.996) quedó antes de que el micrófono se abriera (22:27:04.102), porque el script se corrió apenas se activó Halley. Si el primer "morgana" se dijo en ese segundo, se perdió. Igual no cambia la conclusión: serían como mucho 2 de 9.
  - El "hola" respondió a 1,6 s de la detección la primera vez (TTS en frío) y a 1,1 s la segunda.
  - No hubo pérdida de audio: base del atraso de 72–75 ms y pendiente máximo 12 de 200 ms.

**Conclusión de la escalera:**
- **sherpa no cumple con la pronunciación natural del usuario.** Con el umbral en 0.10, el mínimo que se probó, MORGANA llega a 2/10. Con 0.25 había dado 0/10, y con 0.15 también 0/10. HEY HAILEY dio 0/10 con 0.15 y quedó descartado.
- **En ningún escalón hubo activaciones falsas,** pero sin aciertos eso no sirve.
- **La medición final se hace solo con Vosk D** ("morgana" con distractoras, detección sobre el parcial).

### Medición final — Vosk D

Configuración: `VoskKeywordSpotter.kt` del commit `116a1ec` (detección sobre el parcial, "morgana" con 10 distractoras), build `-PwakeEngine=vosk` (commit `db6ed68`). Vosk cargó la gramática sin "Ignoring word missing in vocabulary". Marcas con `tools/ronda.sh <serial> final "FINAL VOSK D"`: 20 intentos a ~30 cm y las 8 trampas nuevas × 5.

**Motorola (`ZT3229NHLB`), 2026-12-02, 15:27:38–15:31:33:**

| | Resultado |
|---|---|
| Aciertos | **20 / 20** (15:27:42–15:28:47), sin falsas ni dobles en el tramo |
| Falsas en trampas | **1 / 40** |
| Por bloque, prom / máx | 27–29 / 85–209 ms (271 ms en la primera ventana, al arrancar) |
| Pérdida de audio | ninguna: base del atraso 153 ms al arrancar y 69–83 ms después de cada reapertura, estable en cada tramo; pendiente HW máx 40 de 200 ms |

Falsas por trampa y lo que salió en `Vosk final`:

| # | Frase | Falsas | `Vosk final` |
|---|---|---|---|
| 1 | "Mi amor, ganaste" | 0 | "ganas", "amor gana" ×4 |
| 2 | "Mora y Ana vienen mañana" | 0 | "mañana" ×5, "gana" |
| 3 | "Se llama Morena" | **1** (15:29:46) | nada (ni un final en todo el tramo) |
| 4 | "Mariana ganó ayer" | 0 | "margarita" ×3, "gana" ×2, "órgano" |
| 5 | "La morgue está cerrada" | 0 | "amor" ×4, "morgan" |
| 6 | "Vamos a morfar algo" | 0 | "ganamos amor" ×4, "ganamos amor margarita" |
| 7 | "Me organicé bien" | 0 | "organizamos" ×4, "órgano" |
| 8 | "Una mortadela, por favor" | 0 | "amor" ×10 |

- El "hola" empezó a 1,0–1,1 s de la detección (1,7 s la primera vez, con el TTS en frío). El beep terminó a 280–345 ms.
- La T3 es la única que nunca dio un final: Vosk detectó "morgana" en un parcial y las otras 4 repeticiones no dejaron nada en la gramática. "Morena" es la trampa más cercana a la clave; queda como referencia (sin umbral, según los criterios).
- La T5 dio una vez "morgan" (distractora) sin activar: la distractora absorbió el arranque exacto.
- Log de la ronda: `docs/spike-logs/2026-12-02-final-vosk-d-motorola.log` (captura con `-T "12-02 15:25:43.000"`).

**Motorola, audio real, 2026-12-02, 15:38:23–16:35:19.** Parlante de la PC a ~1 m, nadie habló durante los tramos. Marcas con `tools/ronda.sh ZT3229NHLB audio "AUDIO VOSK D"`. El log se sacó del búfer del teléfono al terminar (`logcat -d -T "12-02 15:32:14.000"`), porque la captura no se había arrancado antes; el búfer conservaba todo el tramo desde que se abrió el micrófono (15:38:18).

| Tramo | Duración | Falsas | `Vosk final` | Nivel, RMS prom / máx por ventana de 5 s |
|---|---|---|---|---|
| Música en inglés | 15:38:23–16:02:37 (24 min) | **0** | ninguno | ~−55 / ~−50 dBFS (picos de −37) |
| Podcast en español | 16:02:37–16:15:51 (13 min) | **0** | ninguno | ~−57 a −60 / ~−54 dBFS (picos de −24) |
| Radio en español | 16:15:51–16:35:19 (19,5 min) | **0** | ninguno | ~−50 / ~−46 dBFS (picos de −41) |

- **0 falsas en 57 min** (criterio: ≤ 2 por hora).
- Por bloque: prom 27–34 ms (casi todas las ventanas entre 29 y 30); el máx pasó 150 ms en 222 de 342 ventanas, con picos de 266–281 ms.
- Sin pérdida de audio: 3415,00 s de audio en 3415,08 s de reloj, base del atraso de 70 a 76 ms en toda la hora, pendiente HW máx 24 de 200 ms, 0 desbordes.
- **Ojo con el nivel:** en todo el tramo Vosk no dio **ni un final** (solo se loguean los que tienen texto), ni siquiera distractoras. En las trampas, la voz a ~30 cm daba finales casi en cada frase. El audio llegó bastante más bajo que la voz a 30 cm (máx −38 a −48 dBFS en los intentos) y no muy por encima del silencio de la habitación (~−67 dBFS). El resultado cumple el criterio como se definió, pero no prueba un audio fuerte (radio del auto alta, parlante cerca).
- Log: `docs/spike-logs/2026-12-02-audio-vosk-d-motorola.log`.

**Motorola, tramo de referencia con audio fuerte, 2026-12-02, 16:54:22–17:07:27 (13 min).** Es un tramo de referencia: no cambia el criterio. Radio en español con el parlante a ~50 cm, subida hasta un máximo de ~−45 dBFS, parecido al de la voz a 30 cm. Nadie habló.

- **Marcas:** `tools/ronda.sh … audio "AUDIO FUERTE VOSK D"` escribió `MÚSICA` (16:54:08) y `PODCAST` (16:54:10) antes de que se abriera el micrófono, y no escribió `RADIO` ni `FIN`. Por eso el tramo se toma de la apertura del micrófono (16:54:22, al reanudar) a la pausa (17:07:27). Según el usuario, sonó radio todo el tiempo.
- **Falsas: 1** a las 16:59:13, a los ~4 min 50 s. No quedó ningún `Vosk final` cerca: la detección salió del parcial, como en la T3 ("Morena").
- **Ahora Vosk sí oye el audio:** dio 6 finales, todos de distractoras ("mañana", "gana" ×2, "amor" ×3). En el tramo bajo no había dado ninguno.
- Nivel: 156 ventanas, RMS prom medio −50,7 dBFS, máx por ventana de −65 a −40 dBFS.
- Por bloque: prom 25–31 ms, máx 226 ms.
- Sin pérdida de audio: 492,40 s de audio en 492,47 s de reloj en el segundo tramo de micrófono, atraso de 70 a 88 ms, pendiente HW máx 24 de 200 ms.
- **Lectura:** 1 falsa en 13 min equivale a ~4,6 por hora, más del doble del límite (≤ 2 por hora), aunque una sola falsa es una muestra muy chica. Con audio fuerte, Vosk D sí se equivoca. El criterio, medido con el audio bajo, se cumple (0 en 57 min).
- Log: `docs/spike-logs/2026-12-02-audio-fuerte-vosk-d-motorola.log`.

**Samsung, ronda 1 (`RFCW91LFNTV`), 2026-12-02, 18:01:56–18:05:41.** No es una medición limpia: al principio el usuario repitió los intentos que no respondieron. Se conserva como registro; la medición que vale es la ronda 2. Misma build. Vosk cargó la gramática sin avisos; el micrófono no tiene AGC (`AGC false`).

| | Resultado |
|---|---|
| Aciertos | **19 / 23 (83 %): no cumple** (criterio ≥ 18/20, 90 %). Al principio el usuario repitió los intentos que no respondieron: dijo "morgana" 23 veces. Los 4 que fallaron dieron `Vosk final: "morgan"` (18:02:03, 02:10, 02:14, 03:03): la distractora absorbió la clave. Sin dobles. |
| Falsas en trampas | **5 / 40**: T3 "Se llama Morena" 4, T6 "Vamos a morfar algo" 1 |
| Por bloque, prom / máx | 8–13 / 59 ms |
| Audio | 0 desbordes. Base del atraso de 129 a 183 ms, con saltos de ~45 ms entre aperturas y uno dentro de una misma apertura (18:03:26 → 18:03:31: 15,00 s en 15,13 s → 20,00 s en 20,18 s), que puede ser una pérdida de ~45 ms de audio. Pendiente HW máx 83 de 200 ms. El criterio de pérdida de audio se aplica solo al Motorola. |

Falsas por trampa y lo que salió en `Vosk final`:

| # | Frase | Falsas | `Vosk final` |
|---|---|---|---|
| 1 | "Mi amor, ganaste" | 0 | "ganas" ×2, "amor", "amor ganas" |
| 2 | "Mora y Ana vienen mañana" | 0 | "mañana" ×5, "morgan" ×2 |
| 3 | "Se llama Morena" | **4** (18:04:00, 04:07, 04:10, 04:13) | ninguno |
| 4 | "Mariana ganó ayer" | 0 | "gana", "órganos" |
| 5 | "La morgue está cerrada" | 0 | "amor" ×3, "morgan" ×2 |
| 6 | "Vamos a morfar algo" | **1** (18:05:01) | "ganamos amor" ×2, "gana", "amor ganamos amor" |
| 7 | "Me organicé bien" | 0 | "organizamos" ×5 |
| 8 | "Una mortadela, por favor" | 0 | "amor" ×6 |

- El "hola" terminó a 1,1–1,4 s de la detección; el beep, a 355–652 ms.
- La voz llegó más fuerte que en el Motorola (máx por ventana −29 a −42 dBFS), sin AGC.
- "Morena" es el punto débil en los dos teléfonos (1/5 en el Motorola, 4/5 en el Samsung). Las trampas son referencia, sin umbral, pero esto pesa en la decisión del paso 5.
- Log: `docs/spike-logs/2026-12-02-final-vosk-d-samsung.log`.

**Samsung, ronda 2 estricta, 2026-12-02, 19:29:04–19:33:46.** Se usó la misma build que en la ronda 1: Vosk D, instalada a las 17:55:24 y sin reinstalar. El servicio arrancó de nuevo al reanudar: `Motor de palabra clave: vosk`, sin avisos de vocabulario. El protocolo pedía **exactamente 20 "morgana", sin repetir ninguno**, y después las mismas 8 trampas × 5. Según el conteo del usuario, dijo 19, no 20: contó mal. Ninguno se repitió. Marcas: `tools/ronda.sh RFCW91LFNTV final "FINAL VOSK D RONDA 2"`.

| | Resultado |
|---|---|
| Aciertos | **19 / 19 (100 %), según el conteo del usuario.** Las detecciones van de 19:29:07 a 19:30:14. En el log no hay ningún intento fallido: no aparece ningún `Vosk final` en el tramo, así que el vigésimo intento no existió. Cumple el criterio (≥ 18/20, 90 %). Aunque se tomara como 19/20, igual cumpliría. Sin falsas ni dobles en el tramo. |
| Falsas en trampas | **5 / 40**: todas en T3, "Se llama Morena" (5 de 5) |
| Por bloque, prom / máx | 9–12 / 88 ms |
| Audio | 0 desbordes. La base del atraso fue de 130 a 211 ms entre aperturas y el pendiente HW llegó como máximo a 64 de 200 ms. Dentro de una misma apertura hubo saltos de −40 a +60 ms, en los dos sentidos: parece variación de la medición y no pérdida de audio. El salto de la ronda 1 (+45 ms) probablemente es lo mismo. |

Falsas por trampa y lo que salió en `Vosk final`:

| # | Frase | Falsas | `Vosk final` |
|---|---|---|---|
| 1 | "Mi amor, ganaste" | 0 | "amor ganas" ×6 |
| 2 | "Mora y Ana vienen mañana" | 0 | "morgan" ×4, "mañana" ×4, "gana", "gana mañana" |
| 3 | "Se llama Morena" | **5** (19:31:15, 31:20, 31:25, 31:30, 31:35) | ninguno |
| 4 | "Mariana ganó ayer" | 0 | "mañana" ×2, "gana gana", "gana" |
| 5 | "La morgue está cerrada" | 0 | "morgan" ×2, "amor", "órgano" |
| 6 | "Vamos a morfar algo" | 0 | "ganamos amor" ×5 |
| 7 | "Me organicé bien" | 0 | "organizamos" ×5 |
| 8 | "Una mortadela, por favor" | 0 | "amor" ×8 |

- Nivel de la voz en los intentos: máx por ventana de −32 a −47 dBFS.
- El "hola" terminó a 1,0–1,4 s de la detección y el beep, a 364–656 ms.
- "Morena" activa siempre en el Samsung: 4/5 en la ronda 1 y 5/5 en la 2. En el Motorola fue 1/5.
- La distractora "morgan" absorbió 6 trampas (T2 ×4, T5 ×2) y ningún intento. En la ronda 1, en cambio, se quedó con los 4 fallos.
- Log: `docs/spike-logs/2026-12-02-final-vosk-d-r2-samsung.log`.

**Resultado de la medición final (con la ronda 2 del Samsung):** Vosk D **cumple los criterios de aceptación**.
- Aciertos: Motorola 20/20; Samsung 19/19, según el conteo del usuario (como peor caso, 19/20).
- Audio real en el Motorola: 0 falsas en 57 min.
- Sin pérdida de audio y con promedio por bloque < 50 ms en el Motorola.

Hay límites conocidos, que no tienen umbral pero pesan en la decisión:
- "Se llama Morena" activa: 5/5 en el Samsung y 1/5 en el Motorola. Las trampas dieron 5/40 en el Samsung y 1/40 en el Motorola.
- En el Motorola, con radio fuerte, hubo 1 falsa en 13 min (referencia).
- El audio real no se midió en el Samsung, por decisión del usuario.

La ronda 1 del Samsung (19/23, con intentos repetidos) queda como registro y no cuenta para el criterio.

### Ronda D2 — Vosk D con "morena" y "moreno"

**Decisión (2026-12-03):** opción A del paso 5, modificada. Es la última ronda de ajuste de Vosk: si no cumple, se decide entre B ("Oye Morgana") y C (adoptar Vosk D con sus límites), sin más cambios de gramática.

**Regla (reemplaza la del 2026-12-01, "no se ajusta la gramática a medida de las frases nuevas"):** las distractoras se eligen según lo que Vosk confunde con la clave en las mediciones. Pueden salir de trampas ya medidas. La validación se hace con 8 frases trampa nuevas, que nunca se usaron para ajustar.

**Configuración:** la de la D (detección sobre el parcial, commit `116a1ec`) con 12 distractoras: las 10 de la D más `morena` y `moreno`.
- **`morgan` se queda.** En las rondas limpias (Motorola y ronda 2 del Samsung) absorbió 7 trampas y ningún acierto. En total absorbió 11: Motorola 1 (T5), ronda 1 del Samsung 4 (T2 ×2, T5 ×2) y ronda 2 del Samsung 6 (T2 ×4, T5 ×2). Los 4 aciertos que se quedó son de la ronda 1, que no es limpia.
- **Vocabulario verificado (2026-12-03)** con `tools/SymTab.java`: `morena` y `moreno` están (también `morenas`, `morenos`, `morenita`, `mora`, `morgan` y `morgana`).
- Build: `./gradlew installDebug -PwakeEngine=vosk`.

**Trampas nuevas** (`tools/ronda.sh … final2`), 5 veces cada una:

| # | Frase |
|---|---|
| 1 | "Está muy amargada" |
| 2 | "Morón ganó el domingo" |
| 3 | "Lorena no vino hoy" |
| 4 | "Me compré un morral nuevo" |
| 5 | "Ahora gana el que llega" |
| 6 | "Tomá una banana" |
| 7 | "Marga nació en julio" |
| 8 | "La mermelada de mora" |

**Control, aparte:** "Se llama Morena" × 5, al final. Es referencia: muestra si el arreglo funcionó, pero no valida nada, porque es la frase con la que se ajustó.

**Protocolo:**

| # | Teléfono | Qué |
|---|---|---|
| 1 | Motorola (`ZT3229NHLB`) | `bash tools/ronda.sh ZT3229NHLB final2 "FINAL VOSK D2"`: 20 intentos a ~30 cm, 8 trampas × 5 y el control |
| 2 | Motorola | `bash tools/ronda.sh ZT3229NHLB radio "RADIO FUERTE VOSK D2"`: 20 min de radio en español, parlante a ~50 cm, máx ~−45 dBFS (como el tramo de referencia de la D), nadie habla |
| 3 | Samsung (`RFCW91LFNTV`) | `bash tools/ronda.sh RFCW91LFNTV final2 "FINAL VOSK D2"` |

- Radio fuerte solo en el Motorola, y no se repiten los 30 min de audio bajo (decisión del usuario). Sumar distractoras solo puede sacarle detecciones a "morgana", no agregarlas, y con audio bajo la D no dio ni un final.

**Para pasar:**

| Criterio | Umbral |
|---|---|
| Aciertos a ~30 cm, en cada teléfono | ≥ 18 / 20 |
| Radio fuerte, Motorola | ≤ 1 falsa en 20 min |
| Tiempo por bloque, Motorola | sin pérdida de audio y promedio < 50 ms |
| Trampas nuevas y control | Referencia, sin umbral: se informan por frase |

**Riesgo:** `morena` podría robarle aciertos a "morgana", como hizo `morgan` en la ronda 1 del Samsung. Se ve en los 20 intentos.

**Motorola (`ZT3229NHLB`), `final2`, 2026-12-03, 17:20:12–17:24:37.** Build `-PwakeEngine=vosk` del commit `9c86333`. Vosk cargó la gramática D2 (`UpdateGrammarFst` con las 14 entradas, `morena` y `moreno` incluidas) sin "Ignoring word missing in vocabulary". Micrófono abierto a las 17:01:44.

| | Resultado |
|---|---|
| Aciertos | **20 / 20** (17:20:20–17:21:35), sin dobles: cumple (≥ 18/20) |
| Falsas en trampas | **2 / 40**: T2 1, T4 1 |
| Control "Se llama Morena" | **0 / 5**: los 5 salieron como la distractora `morena` (uno como `moreno`) |
| Por bloque, prom / máx | 27–30 / 207 ms |
| Pérdida de audio | ninguna: 0 desbordes; base del atraso 124 ms en la primera apertura y 67–78 ms después de cada reapertura, estable; pendiente HW máx 54 de 200 ms |

Falsas por trampa y lo que salió en `Vosk final`:

| # | Frase | Falsas | `Vosk final` |
|---|---|---|---|
| 1 | "Está muy amargada" | 0 | "morgan margarita" ×4, "amor margarita" |
| 2 | "Morón ganó el domingo" | **1** (17:22:02) | "morgan ganas" ×2, "morgan gana" ×2 |
| 3 | "Lorena no vino hoy" | 0 | "morena" ×5 |
| 4 | "Me compré un morral nuevo" | **1** (17:22:55) | ninguno |
| 5 | "Ahora gana el que llega" | 0 | "gana" ×4, "órgano" |
| 6 | "Tomá una banana" | 0 | "gana" ×2, "mañana gana", "mañana mañana", "ganamos" |
| 7 | "Marga nació en julio" | 0 | "margarita", "ganas" ×2 |
| 8 | "La mermelada de mora" | 0 | "moreno" ×4, "morgan", "ganas" (este último, justo después de la marca) |

- **El arreglo de "Morena" funciona:** el control dio 0/5 (con la D había dado 1/5 en este teléfono). `morena` también absorbió "Lorena" ×5, y `moreno` absorbió "mora" ×4.
- **`morena` no le robó aciertos a "morgana":** 20/20.
- `morgan` absorbió 5 repeticiones de la T1 y 4 de la T2. La falsa de la T2 ("Morón ganó") es la única repetición de esa frase que no se quedó la distractora.
- La T4 ("morral") se comportó como "Morena" en la D: ningún final en todo el tramo y una detección desde el parcial, a los 21 s de la marca.
- El beep terminó a 270–352 ms de la detección; la respuesta, a ~1,1 s.
- Log: `docs/spike-logs/2026-12-03-final-vosk-d2-motorola.log`.

**Motorola, radio fuerte, 2026-12-03, 17:35:51–17:56:02 (20 min 11 s).** Misma build y misma sesión del servicio. Radio en español, parlante a ~50 cm, nadie habló. Antes de la marca se ajustó el volumen mirando el log de nivel hasta un máximo por ventana de ~−47 dBFS, con promedio ~−51 dBFS, como el tramo de referencia de la D (−50,7). Marcas con `tools/ronda.sh ZT3229NHLB radio "RADIO FUERTE VOSK D2"`: `RADIO FUERTE` a las 17:35:51 y `FIN` a las 17:56:17. El tramo se cuenta hasta la pausa (17:56:02), cuando se soltó el micrófono.

| | Resultado |
|---|---|
| Falsas | **0 en 20 min: cumple** (≤ 1) |
| `Vosk final` | 10, todos de distractoras: "gana" ×3, "ganamos" ×2, "margarita", "morena", "mañana", "organizamos", "órgano". Vosk oyó la radio, como en el tramo fuerte de la D |
| Nivel, por ventana de 5 s | 243 ventanas, RMS prom medio −49,3 dBFS; máx de −57 a −19 dBFS. Hubo picos de −27 dBFS (17:46:37) y de −19/−20 dBFS (17:51:12–17), mucho más fuertes que el resto, sin detecciones |
| Por bloque, prom / máx | 28–33 / 271 ms |
| Pérdida de audio | ninguna: 1334,50 s de audio en 1334,58 s de reloj, base del atraso de 76 a 79 ms, pendiente HW máx 31 de 200 ms, 0 desbordes |

- Con la D, en el mismo montaje, había salido 1 falsa en 13 min. Con la D2, 0 en 20 min. Las dos muestras son chicas: no prueban que la D2 sea mejor con radio, solo que esta vez cumplió el umbral.
- Log: `docs/spike-logs/2026-12-03-radio-fuerte-vosk-d2-motorola.log`.

**Motorola: cumple todo** (aciertos 20/20, radio fuerte 0 en 20 min, sin pérdida de audio y promedio por bloque < 50 ms).

**Samsung (`RFCW91LFNTV`), `final2`, 2026-12-03, 20:47:07–20:51:48.** Misma build (`-PwakeEngine=vosk`, gramática D2), instalada a las 20:44:47. Vosk cargó la gramática D2 sin avisos de vocabulario. Micrófono abierto a las 20:45:23.

| | Resultado |
|---|---|
| Aciertos | **19 / 19**: el usuario dijo 19 "morgana", no 20 (lo confirmó después de la ronda). Detecciones de 20:47:11 a 20:48:17, sin dobles y sin ningún `Vosk final` en el tramo. Cumple (≥ 18/20; aun contado como 19/20, cumpliría) |
| Falsas en trampas | **1 / 40**: T2 1 |
| Control "Se llama Morena" | **0 / 5**: `morena` ×4, `moreno` ×1 (con la D había dado 4/5 y 5/5) |
| Por bloque, prom / máx | 9–13 / 110 ms |
| Audio | 0 desbordes; base del atraso de 127 a 195 ms entre aperturas, pendiente HW máx 70 de 200 ms. El criterio de pérdida de audio se aplica solo al Motorola |

Falsas por trampa y lo que salió en `Vosk final`:

| # | Frase | Falsas | `Vosk final` |
|---|---|---|---|
| 1 | "Está muy amargada" | 0 | "margarita" ×4, "morgan margarita" |
| 2 | "Morón ganó el domingo" | **1** (20:48:59) | "morgan" ×3, "gana" ×3, "ganas" |
| 3 | "Lorena no vino hoy" | 0 | "morena" ×5 |
| 4 | "Me compré un morral nuevo" | 0 | "amor" |
| 5 | "Ahora gana el que llega" | 0 | "gana" ×4, "amor gana" |
| 6 | "Tomá una banana" | 0 | "gana" ×3 |
| 7 | "Marga nació en julio" | 0 | "margarita" ×4 |
| 8 | "La mermelada de mora" | 0 | "morena" ×3, "morgan" ×2 |

- **"Morena" quedó resuelto en el teléfono donde más fallaba.**
- "Morón ganó el domingo" es la única trampa que activó en los dos teléfonos (1/5 en cada uno).
- "Morral" casi no dio finales, como en el Motorola, pero esta vez no activó.
- El beep terminó a 366–566 ms de la detección y la respuesta, a 1,1–1,4 s.
- Log: `docs/spike-logs/2026-12-03-final-vosk-d2-samsung.log`.

**Resultado de la ronda D2: cumple todos los criterios.**

| Criterio | Motorola | Samsung |
|---|---|---|
| Aciertos ≥ 18/20 | 20/20 | 19/19 |
| Radio fuerte ≤ 1 falsa en 20 min | 0 | no se midió |
| Sin pérdida de audio, promedio por bloque < 50 ms | sí (27–33 ms) | no aplica (9–13 ms) |
| Trampas nuevas (referencia) | 2/40 | 1/40 |
| Control "Se llama Morena" (referencia) | 0/5 | 0/5 |

**Paso 5 cerrado (2026-12-03): el motor de palabra clave es Vosk D2.** Ver "Conclusión del spike" al principio de este documento.

## Desbordes del AudioRecord (rama `spike/wake-word`)

**Pregunta:** cuando un bloque tarda más de 100 ms en el Motorola (pasa en casi todas las sesiones; hasta 161 ms en la E), ¿se pierde audio? El búfer del `AudioRecord` es `maxOf(minBuffer, 200 ms)`.

**Medición** (`AudioDrift`, que se loguea desde `AudioRecordSource`): cada 5 s, junto al log de nivel, y al soltar el micrófono:
```
Mic: audio 5.00 s en 5.01 s de reloj, atraso mín 12 ms, máx 180 ms, pendiente HW máx 170 de 200 ms
```
- **audio / reloj:** el audio leído y el reloj monotónico, los dos contados desde `startRecording()`.
- **atraso** = reloj − audio leído.
  - El mínimo del período es la base: la latencia de arranque.
  - El máximo muestra cuánto se acumuló mientras el motor tardaba.
  - **Si se pierde audio, el mínimo sube de un período al siguiente y no vuelve a bajar.**
- **pendiente HW** = muestras capturadas por el hardware (`AudioRecord.getTimestamp`, extrapolado hasta el momento de la lectura) − muestras leídas.
  - Si pasa el tamaño del búfer, la línea termina en `— DESBORDE`.
  - Si el teléfono no da el timestamp, la línea dice `sin datos` y queda solo el atraso.
- La deriva entre el reloj del micrófono y el del teléfono suma unos pocos ms por minuto: no se confunde con un desborde, que salta de golpe 100 ms o más.

**Resultados (Motorola, 2026-11-27, 21:10:37–21:20:38).** Sesión de 10 min con sherpa (`▁MO R G AN A :3.0 #0.25`), con voz y silencio, 4 aperturas del micrófono. En el Samsung no se midió: es el teléfono con menos carga y el Motorola ya da el peor caso.

| Prueba | Motorola G22 |
|---|---|
| Tamaño del búfer | 200 ms (3200 muestras) |
| `getTimestamp` | Anda: dio datos en todos los reportes |
| Aperturas del micrófono (duración) | 192 s, 7,7 s, 255 s, 142 s |
| Base del atraso en cada apertura | 111–114 / 78 / 70–74 / 75–78 ms |
| Atraso máx | 147 ms (a los 5 s de abrir); después ≤ 137 ms |
| Pendiente HW máx | 56 ms de 200 (a los 5 s de abrir); después ≤ 45 ms |
| Bloque de sherpa, prom / máx | 20–23 / 68–125 ms |
| Desbordes | **0** |

- **No se pierde audio.** Dentro de cada apertura la base del atraso se mueve solo unos ±3 ms. En 255 s el audio leído no se separó del reloj.
- Las bases son distintas entre aperturas porque cada una tiene su propia latencia de arranque.
- **Por qué un bloque de 125 ms no desborda.** Cada lectura trae 100 ms de audio, así que un bloque de 125 ms deja unos 25 ms de atraso, que se recuperan en las lecturas siguientes. El pendiente máximo fue 56 ms, lejos de los 200 ms del búfer.
- **Vosk E no se midió** (decisión del usuario). Con bloques de 161 ms se calcula un pendiente de unos 60 ms más el del arranque, igual muy por debajo de los 200 ms.
- **Al margen de esta prueba:**
  - Sherpa detectó `MORGANA` 2 veces (21:13:49 y 21:13:58). En la escalera con `:3.0` había dado 0/10. No se contaron los intentos fallidos.
  - "Simular detección" quedó 1 sola vez en el log (21:18:15), aunque el usuario la tocó varias veces (ver Pendientes de `CLAUDE.md`).

**Conclusión:** el criterio "máximo por bloque < 100 ms" pasa a ser **"sin pérdida de audio (0 desbordes y la base del atraso estable) y promedio < 50 ms"**. El log de `AudioDrift` queda junto al de `AudioLevel` y se decide con él al cerrar el 1.3.

## Herramientas del spike (desarrollo, no del build)

> Desde el paso 6.1b el tag de log es `Morgana`: `ronda.sh` marca con `-t Morgana` y el log se captura con `-s Morgana`. Abajo queda `Halley`, como se usó en el spike.

**`tools/ronda.sh` — marcas de una ronda en el log.** Corre en Git Bash con el teléfono conectado. Escribe `adb shell log -t Halley "<etiqueta>: INTENTOS | TRAMPA n | FIN"` cada vez que el usuario aprieta Enter, y le muestra qué decir. Solo escribe en logcat; no toca nada más del teléfono.
```bash
bash tools/ronda.sh ZT3229NHLB morgana "RONDA D"            # 10 intentos + 8 trampas de Morgana
bash tools/ronda.sh ZT3229NHLB hailey "E3 HEY HAILEY" intentos  # solo 10 intentos ("hey jeili")
```
- Seriales: Motorola `ZT3229NHLB`, Samsung `RFCW91LFNTV`.
- Conjuntos:
  - `morgana`: trampas de ajuste de Morgana;
  - `hailey`: trampas de "Halley" (1.2b.3b);
  - `final`: 20 intentos de "morgana" y las 8 trampas nuevas de la medición final;
  - `final2`: 20 intentos, las 8 trampas nuevas de la ronda D2 y el control "Se llama Morena" (marca `CONTROL`);
  - `audio`: solo marca los tramos `MÚSICA`, `PODCAST`, `RADIO` y `FIN` del audio real;
  - `radio`: solo marca un tramo `RADIO FUERTE` de 20 min y `FIN` (ronda D2).
  ```bash
  bash tools/ronda.sh ZT3229NHLB final "FINAL VOSK D"
  bash tools/ronda.sh ZT3229NHLB audio "AUDIO VOSK D"
  ```
- Activar Halley y esperar ~5 s (o ver `Micrófono abierto` en el log) **antes** de correrlo: Halley no habla al arrancar, solo al detectar.
- El log se captura aparte: `adb -s <serial> logcat -v time -s Halley -T "<fecha del teléfono>" > archivo.log` (la fecha sale de `adb shell date +"%m-%d %H:%M:%S.000"`). Las detecciones se asignan al tramo entre dos marcas.

**Vocabulario de Vosk (`tools/SymTab.java`).** El modelo chico no trae `words.txt`: las palabras están en la tabla de símbolos embebida en `graph/Gr.fst`. Para recrear la lista (100.003 palabras, `vosk-model-small-es-0.42`):
```bash
mkdir -p /tmp/vosk && cd /tmp/vosk
unzip -q ~/.gradle/jervy-models/<sha256 del modelo de Vosk>.zip   # el que descarga downloadVoskModel
java <repo>/tools/SymTab.java vosk-model-small-es-0.42/graph/Gr.fst symtab.tsv   # imprime simbolos=100003
cut -f2 symtab.tsv > words.txt
grep -c "^morgana$" words.txt   # 1 = está como una sola palabra
```
`SymTab` busca en el binario los registros "largo int32 + palabra UTF-8 + clave int64". Es una heurística, pero da exactamente 100.003 símbolos (claves 0–100.005). Para buscar palabras con tilde, usar `words.txt` (en UTF-8), no la consola de Windows.

**Tokens de sherpa (`text2token`).** Entorno de Python aparte, fuera del repo:
- Python 3.12 (en esta PC: `C:\Users\Edgardo\AppData\Local\Programs\Python\Python312`, que no está en el PATH de Git Bash).
- `python -m venv venv-text2token` y `venv-text2token/Scripts/pip install sherpa-onnx==2.0.3 sentencepiece==0.2.3 pypinyin==0.55.0 click`. Versiones usadas: `click` 8.5.1, `sherpa-onnx-core` 2.0.3.
- Modelo: el `.tar.bz2` de `~/.gradle/jervy-models/` (`sherpaKwsModelSha256`) extraído en una carpeta propia. Hace falta `bpe.model`, que no se empaqueta en el APK.
```bash
printf 'MORGANA\nHEY HAILEY\nHELLO WORLD\n' > raw.txt
venv-text2token/Scripts/sherpa-onnx-cli.exe text2token \
  --tokens "$M/tokens.txt" --tokens-type bpe --bpe-model "$M/bpe.model" raw.txt out.txt
cat out.txt   # HELLO WORLD → ▁HE LL O ▁WORLD es el control
```

## Pase a main (paso 6.2)

Limpieza en `spike/wake-word` antes del merge `--no-ff` a `main` (2026-12-09): se borraron sherpa-onnx (código, `Pcm`, `keywords.txt`, descarga del AAR y del modelo), el selector `-PwakeEngine` con `buildConfig`, y `VoskResultParser.words()` con sus tests. La gramática y la detección de Vosk no cambiaron (D2).

- `./gradlew test` y `./gradlew lint ktlintCheck`: pasan. Lint: 13 warnings, todos ajenos al paso (7 `UnusedResources` y 1 `RedundantLabel` heredados, y 5 de versiones nuevas de Gradle, AGP, Compose BOM y Kotlin).
- APK debug: de 122,2 MB a 84,7 MB. Ya no trae `libsherpa-onnx-*.so`, `libonnxruntime.so` ni `assets/models/sherpa-kws-en/`.
- Control en `main` después del merge (`98b44f0`), con `./gradlew test assembleDebug --rerun-tasks`: 41 tests, 0 fallos; el APK es igual (84,7 MB, sin sherpa). El build avisa `Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so, libjnidispatch.so, libvosk.so` (ver Pendientes en CLAUDE.md).
- **Prueba a mano (2026-12-09), según el usuario: "muy bien" en los dos teléfonos** (detección de "Morgana", "Simular detección", Pausar/Reanudar). Sobre la última prueba en el Motorola, el usuario notó que "demoró un poco en empezar a escuchar".
- **Log del Motorola, build del merge** (instalada a las 17:21:43, sesión 17:22:08–17:22:46):
  - Arranque: del START (17:22:08.576) a "Micrófono abierto" (17:22:12.505) pasaron 3,9 s. Los tiempos son los de siempre: modelo de Vosk cargado en 2500 ms y TTS inicializado en 1936 ms, en paralelo.
  - **Primera apertura del micrófono: desborde.** Atraso de 885–906 ms y pendiente HW de 481 de 200 ms (`DESBORDE`): se perdió audio al empezar a escuchar. Entre "Micrófono abierto" (12.505) y la línea `Micrófono: dispositivo …` (13.407) pasaron 902 ms. Esa línea la escribe `logInputInfo()`, que corre después de `startRecording()` y antes de la primera lectura: el audio se acumula mientras se consultan `routedDevice` y los `isAvailable()` de AGC, NS y AEC. El atraso inicial coincide con esa demora. **Hipótesis:** esa consulta tarda mucho la primera vez en el proceso y frena la lectura.
  - En las aperturas siguientes, la misma consulta tardó 160–200 ms y el atraso quedó en 69–104 ms, sin desbordes. En la sesión anterior (17:05, el build de la rama) la primera apertura tardó 312 ms en esa línea y quedó con atraso de 330 ms, sin desborde.
  - Primera respuesta: 3759 ms de la detección a la respuesta terminada (TTS frío, ya conocido; el precalentamiento está en la parte 2 del 1.2b.2b). Las siguientes, de 991 a 1108 ms.
  - El 6.2 no tocó el código de audio, así que no parece una regresión del paso. Queda en Pendientes.
- Samsung: sin log revisado (no estaba conectado).
