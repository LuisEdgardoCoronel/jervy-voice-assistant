#!/usr/bin/env bash
# Inicio y fin de una sesión de prueba de uso real (1.3): estado del teléfono, log y cortes.
# Uso: bash tools/sesion.sh <serial> <inicio|fin> <etiqueta>
#   Motorola: ZT3229NHLB    Samsung: RFCW91LFNTV
#   Ejemplo: bash tools/sesion.sh ZT3229NHLB inicio "1.3-2 una hora"
#
# inicio: escribe la marca "SESIÓN INICIO <etiqueta>" en el log y guarda el estado del teléfono en
#         docs/logs/<fecha>-<etiqueta>-<teléfono>-estado.txt. Después se desenchufa el teléfono.
# fin:    (con el teléfono enchufado de nuevo) marca "SESIÓN FIN <etiqueta>", agrega el estado final y
#         los eventos del sistema de la app (am_kill, am_proc_start, …) al archivo de estado, guarda el
#         log de Morgana desde la marca de inicio en docs/logs/<fecha>-<etiqueta>-<teléfono>.log, avisa
#         si el buffer de logcat ya no llega al inicio y corre tools/cortes.sh sobre el log.
# Solo lee el estado del teléfono y escribe marcas en logcat (adb shell log); no cambia ajustes.
set -u
SERIAL=${1:?serial del teléfono}
FASE=${2:?inicio o fin}
ETIQUETA=${3:?etiqueta, por ejemplo "1.3-2 una hora"}
PAQUETE=com.luiscoronel.morgana
DIR=$(cd "$(dirname "$0")/.." && pwd)/docs/logs

case "$SERIAL" in
  ZT3229NHLB) TELEFONO=motorola ;;
  RFCW91LFNTV) TELEFONO=samsung ;;
  *) TELEFONO=$SERIAL ;;
esac
SLUG=$(echo "$ETIQUETA" | tr '[:upper:]' '[:lower:]' | sed 's/[^a-z0-9.]\{1,\}/-/g; s/^-//; s/-$//')

sh_() { adb -s "$SERIAL" shell "$@" | tr -d '\r'; }

marcar() {
  adb -s "$SERIAL" shell log -t Morgana "'$1'" || { echo "No se pudo escribir la marca: $1" >&2; exit 1; }
  echo "  [marca: $1]"
}

estado() {
  echo "== $1 — teléfono: $(sh_ "date '+%Y-%m-%d %H:%M:%S'")"
  echo "-- Batería"
  sh_ dumpsys battery | grep -E '^ *(AC powered|USB powered|level|temperature):'
  echo "  ahorro de energía (low_power): $(sh_ settings get global low_power)"
  echo "-- Restricciones de la app"
  echo "  standby bucket: $(sh_ am get-standby-bucket "$PAQUETE")  (10 activa, 20 de trabajo, 30 frecuente, 40 rara, 45 restringida)"
  echo "  exceptuada de la optimización de batería: $(sh_ dumpsys deviceidle whitelist | grep -q ",$PAQUETE," && echo sí || echo no)"
  sh_ dumpsys deviceidle | grep -E 'mState=|mScreenOn=|mCharging=' | sed 's/^ */  /'
  sh_ cmd appops get "$PAQUETE" | grep -E 'RUN_ANY_IN_BACKGROUND|RUN_IN_BACKGROUND|RECORD_AUDIO' | sed 's/^/  /'
  echo "-- Servicio y proceso"
  echo "  PID: $(sh_ pidof "$PAQUETE" || true)"
  servicio=$(sh_ dumpsys activity services "$PAQUETE" | grep -E 'ServiceRecord|isForeground=|foregroundServiceType=' | sed 's/^ */  /')
  echo "${servicio:-  (sin servicio)}"
  echo "-- Audio"
  sh_ dumpsys audio | grep -E 'Actual mode|mBluetoothName|mBtScoOnByApp|Active communication device' \
    | sed 's/addr:[^ ]*//; s/^ *-* */  /'
  echo "  últimas grabaciones de la app:"
  sh_ dumpsys audio | grep -E "rec .*pack:$PAQUETE" | tail -4 | sed 's/^/    /'
  echo
}

adb -s "$SERIAL" get-state >/dev/null 2>&1 || { echo "El teléfono $SERIAL no está conectado" >&2; exit 1; }
mkdir -p "$DIR"

case "$FASE" in
  inicio)
    BASE="$DIR/$(date +%Y-%m-%d)-$SLUG-$TELEFONO"
    if [ -e "$BASE-estado.txt" ]; then echo "Ya existe $BASE-estado.txt; usá otra etiqueta" >&2; exit 1; fi
    marcar "SESIÓN INICIO $ETIQUETA"
    { echo "Sesión: $ETIQUETA ($TELEFONO, $SERIAL)"; echo; estado INICIO; } > "$BASE-estado.txt"
    cat "$BASE-estado.txt"
    echo "Estado guardado en $BASE-estado.txt. Ya podés desenchufar el teléfono."
    ;;
  fin)
    ESTADO=$(ls -t "$DIR"/*-"$SLUG-$TELEFONO-estado.txt" 2>/dev/null | head -1)
    [ -n "$ESTADO" ] || { echo "No encuentro el estado de inicio de \"$ETIQUETA\" en $DIR" >&2; exit 1; }
    BASE=${ESTADO%-estado.txt}
    marcar "SESIÓN FIN $ETIQUETA"
    estado FIN | tee -a "$ESTADO"

    TODO=$(mktemp)
    adb -s "$SERIAL" logcat -d -v time -s Morgana | tr -d '\r' > "$TODO"
    if grep -q "SESIÓN INICIO $ETIQUETA\$" "$TODO"; then
      # Desde la última marca de inicio de esta etiqueta.
      awk -v m="SESIÓN INICIO $ETIQUETA" 'index($0, m) { n = NR } { l[NR] = $0 } END { for (i = n; i <= NR; i++) print l[i] }' \
        "$TODO" > "$BASE.log"
    else
      cp "$TODO" "$BASE.log"
      echo "AVISO: el buffer de logcat ya no tiene la marca de inicio: se perdió el principio de la sesión" \
        "(el log guardado empieza a las $(sed -n '2p' "$TODO" | cut -c1-18))." | tee -a "$ESTADO"
    fi
    rm -f "$TODO"

    {
      echo "-- Buffer de logcat (main): empieza a las $(adb -s "$SERIAL" logcat -d -b main -v time | sed -n '2p' | cut -c1-18)"
      echo "-- Eventos del sistema de la app (am_*), del buffer events"
      adb -s "$SERIAL" logcat -d -b events -v time | tr -d '\r' | grep "$PAQUETE" \
        | grep -E 'I/am_(kill|proc_died|proc_start|crash|anr|freeze|unfreeze|wtf|stop_idle_service|foreground_service)' \
        | awk -v desde="$(head -1 "$BASE.log" | cut -c1-18)" 'substr($0, 1, 18) >= desde' | sed 's/^/  /'
      echo
      echo "-- Cortes (tools/cortes.sh)"
      bash "$(dirname "$0")/cortes.sh" "$BASE.log"
    } | tee -a "$ESTADO"
    echo
    echo "Log en $BASE.log; estado, eventos y cortes en $ESTADO."
    ;;
  *)
    echo "Fase desconocida: $FASE (inicio o fin)" >&2
    exit 1
    ;;
esac
