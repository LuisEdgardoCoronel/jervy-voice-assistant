#!/usr/bin/env bash
# Busca cortes del servicio en un log de Morgana (formato `adb logcat -v time -s Morgana`).
# Uso: bash tools/cortes.sh <log> [umbral_s]
#
# Con el micrófono abierto, AudioRecordSource loguea "Mic: …" cada 5 s y Vosk "Vosk: bloque …" cada 10 s.
# Informa:
#   HUECO          más de [umbral_s] (15 por defecto) sin logs con el micrófono abierto: el proceso se
#                  congeló, se lo mató o dejó de llegar audio.
#   PROCESO NUEVO  la app volvió a arrancar con otro PID: el proceso anterior murió.
#   MIC SUELTO     el micrófono se liberó sin una detección justo antes: pausa, cierre o error.
#   SILENCIO       un período con RMS en el piso digital (−90,3 dBFS): Android entregó ceros.
#   DESBORDE       se perdió audio en el búfer.
#   ERROR          avisos y errores del servicio.
#   FIN ABIERTO    el log termina (o llega la marca SESIÓN FIN) con el micrófono abierto y sin logs
#                  recientes: el corte fue al final.
# Las líneas que no son de la app (marcas de tools/sesion.sh o tools/ronda.sh) se muestran como MARCA.
# Al final resume detecciones y finales "morgan". Solo lee el archivo.
set -u
LOG=${1:?log de Morgana}
UMBRAL=${2:-15}

awk -v umbral="$UMBRAL" '
function segundos(fecha, hora,    f, h) {
  split(fecha, f, "-"); split(hora, h, ":")
  return ((f[1] * 31 + f[2]) * 86400) + h[1] * 3600 + h[2] * 60 + h[3]
}
function hhmmss(hora) { return substr(hora, 1, 8) }
/^[0-9][0-9]-[0-9][0-9] / {
  fecha = $1; hora = $2
  t = segundos(fecha, hora)
  pid = $0; sub(/^[^(]*\( */, "", pid); sub(/\).*/, "", pid)
  msg = $0; sub(/^[^)]*\): /, "", msg)
  app = (msg ~ /^(Mic|Micrófono|Vosk|TTS|Modelo|Palabra clave|Beep|Saludo|Respuesta|Error|No se pudo|El aviso)/)
  if (!app) {
    print "  MARCA          " hhmmss(hora) "  " msg
    if (msg ~ /^SESIÓN FIN/ && abierto && t - ultimo > umbral) {
      printf "  FIN ABIERTO    %s  sin logs desde %s (%d s) con el micrófono abierto\n", hhmmss(hora), hhmmss(ultimaHora), t - ultimo
      cortes++; avisadoFin = 1
    }
    next
  }
  if (pidApp != "" && pid != pidApp) {
    printf "  PROCESO NUEVO  %s  PID %s (antes %s; último log del anterior a las %s)\n", hhmmss(hora), pid, pidApp, hhmmss(ultimaHora)
    cortes++; abierto = 0
  }
  pidApp = pid
  if (abierto && t - ultimo > umbral) {
    printf "  HUECO          %s → %s  %d s sin logs con el micrófono abierto\n", hhmmss(ultimaHora), hhmmss(hora), t - ultimo
    cortes++
  }
  if (msg ~ /^Micrófono abierto/) abierto = 1
  if (msg ~ /^Palabra clave detectada/) { detecciones++; ultimaDeteccion = t }
  if (msg ~ /^Vosk final: "morgan"$/) morgan++
  if (msg ~ /^Micrófono liberado/) {
    if (ultimaDeteccion == "" || t - ultimaDeteccion > 2) print "  MIC SUELTO     " hhmmss(hora) "  micrófono liberado sin detección (pausa, cierre o error)"
    abierto = 0
  }
  if (msg ~ /RMS prom -90\.3 dBFS/) { print "  SILENCIO       " hhmmss(hora) "  " msg; cortes++ }
  if (msg ~ /DESBORDE/) { print "  DESBORDE       " hhmmss(hora) "  " msg; cortes++ }
  if (msg ~ /^(Error|No se pudo|El aviso)/) print "  ERROR          " hhmmss(hora) "  " msg
  ultimo = t; ultimaHora = hora
}
END {
  if (abierto && !avisadoFin) print "  FIN ABIERTO?   el log termina con el micrófono abierto (último log " hhmmss(ultimaHora) "); compará con la hora de fin de la sesión"
  print ""
  printf "Detecciones: %d · finales \"morgan\": %d · problemas: %d (umbral %d s)\n", detecciones, morgan, cortes, umbral
  if (cortes == 0) print "Sin cortes detectados."
}
' "$LOG"
