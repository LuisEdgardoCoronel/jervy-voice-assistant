#!/usr/bin/env bash
# Marca en el log de Halley cada tramo de una ronda de comparación de palabras clave.
# Uso: bash tools/ronda.sh <serial> <morgana|hailey|final|audio> <etiqueta> [intentos]
#   Motorola: ZT3229NHLB    Samsung: RFCW91LFNTV
#   morgana: 10 intentos + trampas de ajuste de Morgana.
#   hailey:  10 intentos ("hey jeili") + trampas de "Halley" (1.2b.3b).
#   final:   20 intentos de "morgana" + 8 trampas nuevas (medición final, nunca usadas para ajustar).
#   audio:   solo marca los tramos de audio real (MÚSICA, PODCAST, RADIO, FIN); sin intentos ni trampas.
#   Con "intentos" al final, solo marca los intentos (escalón de ajuste), sin trampas.
# Solo escribe líneas en logcat (adb shell log); no toca nada más del teléfono.
set -u
SERIAL=${1:?serial del teléfono}
CONJUNTO=${2:?morgana, hailey, final o audio}
ETIQUETA=${3:?etiqueta, por ejemplo "E1 MORGANA"}
MODO=${4:-completo}

marcar() {
  adb -s "$SERIAL" shell log -t Halley "'$1'" || { echo "No se pudo escribir la marca: $1" >&2; exit 1; }
  echo "  [marca: $1]"
}

INTENTOS=10
case "$CONJUNTO" in
  morgana)
    CLAVE="morgana"
    TRAMPAS=(
      "Amor, ganamos el partido"
      "Lo hice por ganas, no por plata"
      "Mi hermano siempre me gana"
      "No tengo ganas de ir mañana"
      "Mañana organizamos el asado"
      "Pedime una margarita"
      "Hay que donar los órganos"
      "Me encanta Morgan Freeman"
    )
    ;;
  hailey)
    CLAVE="hey jeili"
    TRAMPAS=("hay ley" "ahí lee" "hay líos" "hey, listo" "jalea" "Leila" "Kelly" "Heidi")
    ;;
  final)
    CLAVE="morgana"
    INTENTOS=20
    TRAMPAS=(
      "Mi amor, ganaste"
      "Mora y Ana vienen mañana"
      "Se llama Morena"
      "Mariana ganó ayer"
      "La morgue está cerrada"
      "Vamos a morfar algo"
      "Me organicé bien"
      "Una mortadela, por favor"
    )
    ;;
  audio)
    echo "$ETIQUETA en $SERIAL. Parlante de la PC a ~1 m, volumen de conversación; nadie habla durante los tramos."
    for tramo in "MÚSICA:10 min de música en inglés" "PODCAST:10 min de podcast en español" "RADIO:10 min de radio en español (o en el auto)"; do
      nombre=${tramo%%:*}
      echo "Con el audio listo, apretá Enter para empezar $nombre (${tramo#*:})."
      read -r
      marcar "$ETIQUETA: $nombre"
    done
    echo "Al terminar el último tramo, apretá Enter."
    read -r
    marcar "$ETIQUETA: FIN"
    echo "$ETIQUETA terminado."
    exit 0
    ;;
  *)
    echo "Conjunto desconocido: $CONJUNTO (morgana, hailey, final o audio)" >&2
    exit 1
    ;;
esac

echo "$ETIQUETA en $SERIAL. Con Halley escuchando, apretá Enter para empezar."
read -r
marcar "$ETIQUETA: INTENTOS"
echo "Decí $INTENTOS veces \"$CLAVE\" (natural, a ~30 cm, dejando que termine el 'hola'). Enter al terminar."
read -r

if [ "$MODO" != "intentos" ]; then
  for i in "${!TRAMPAS[@]}"; do
    n=$((i + 1))
    marcar "$ETIQUETA: TRAMPA $n"
    echo "Trampa $n/8: decí 5 veces \"${TRAMPAS[$i]}\". Enter al terminar."
    read -r
  done
fi

marcar "$ETIQUETA: FIN"
echo "$ETIQUETA terminado."
