#!/usr/bin/env bash
# Mide si la música aguanta en el celular con la pantalla apagada (Etapa 1 del plan).
#
#   ./medir-aguante.sh empezar [paquete] [cada_segundos]
#       Copia el muestreador al celular y lo deja corriendo. Después: desconecta el cable,
#       pon música, apaga la pantalla y usa el celular normal (o déjalo quieto).
#   ./medir-aguante.sh ver
#       Con el cable puesto otra vez: las últimas filas, sin parar la medición.
#   ./medir-aguante.sh terminar
#       Para la medición, trae el CSV a herramientas/mediciones/ y muestra el resumen.
#
# Paquetes útiles:
#   io.github.camilo13.tonada.nativa.debug   «Tonada (prueba)», la que se instala por cable
#   io.github.camilo13.tonada                «Tonada», la firmada de GitHub (desde la 2.0)
#   com.android.chrome                       la Tonada vieja (1.x): la música suena dentro de Chrome
#
# Con varios celulares conectados: ANDROID_SERIAL=<serie> ./medir-aguante.sh …

set -euo pipefail

AQUI="$(cd "$(dirname "$0")" && pwd)"
EN_CELULAR=/data/local/tmp/tonada-medir
MEDICIONES="$AQUI/mediciones"

adb_() { adb ${ANDROID_SERIAL:+-s "$ANDROID_SERIAL"} "$@"; }

corriendo() {
  local pid
  pid=$(adb_ shell "cat $EN_CELULAR/pid 2>/dev/null" | tr -d '\r')
  [ -n "$pid" ] && adb_ shell "kill -0 $pid 2>/dev/null" && echo "$pid"
}

empezar() {
  local paquete="${1:-io.github.camilo13.tonada.nativa.debug}" cada="${2:-30}"
  if [ -n "$(corriendo || true)" ]; then
    echo "Ya hay una medición corriendo. Mírala con «ver» o párala con «terminar»." >&2
    exit 1
  fi
  if ! adb_ shell pm path "$paquete" > /dev/null 2>&1; then
    echo "El celular no tiene instalado $paquete." >&2
    exit 1
  fi
  adb_ shell "rm -rf $EN_CELULAR && mkdir -p $EN_CELULAR"
  adb_ push -q "$AQUI/muestreador.sh" "$EN_CELULAR/muestreador.sh"
  echo "$paquete" | adb_ shell "cat > $EN_CELULAR/paquete"
  # setsid lo separa de la conexión USB y el exec suelta la salida de adb: así adb vuelve
  # enseguida y el muestreador sigue corriendo al desconectar el cable. Él mismo anota su pid.
  adb_ shell "cd $EN_CELULAR && exec > salida.txt 2>&1 < /dev/null && \
    setsid sh muestreador.sh '$paquete' '$cada' '$EN_CELULAR' &"
  sleep 2
  if [ -z "$(corriendo || true)" ]; then
    echo "El muestreador no arrancó:" >&2
    adb_ shell "cat $EN_CELULAR/error.txt $EN_CELULAR/salida.txt 2>/dev/null" >&2
    exit 1
  fi
  cat <<FIN
Midiendo $paquete cada $cada s.
Ahora:
  1. Desconecta el cable (con el cable el celular carga y no cierra apps como de verdad).
  2. Pon música en la app y apaga la pantalla.
  3. Para probar lo peor: desliza la app fuera de Recientes antes de apagar la pantalla.
Cuando vuelvas, conecta el cable y corre: $0 terminar
FIN
}

ver() {
  local pid
  pid=$(corriendo || true)
  [ -n "$pid" ] && echo "Midiendo (muestreador $pid)." || echo "No hay medición corriendo."
  adb_ shell "tail -n ${1:-8} $EN_CELULAR/medicion.csv 2>/dev/null" | tr -d '\r' | column -s, -t
}

terminar() {
  local pid paquete destino
  pid=$(corriendo || true)
  [ -n "$pid" ] && adb_ shell "kill $pid"
  paquete=$(adb_ shell "cat $EN_CELULAR/paquete 2>/dev/null" | tr -d '\r')
  mkdir -p "$MEDICIONES"
  destino="$MEDICIONES/$(date +%Y%m%d-%H%M)-${paquete:-desconocido}.csv"
  if ! adb_ pull -q "$EN_CELULAR/medicion.csv" "$destino" 2> /dev/null; then
    echo "No había ninguna medición en el celular." >&2
    exit 1
  fi
  adb_ shell "rm -rf $EN_CELULAR"
  echo "Guardada en $destino"
  resumir "$destino"
}

# El resumen en palabras: cuánto duró, cuánto sonó y si Android cerró la app.
resumir() {
  awk -F, '
    NR == 1 { next }
    {
      n++
      if (n == 1) { desde = $1; s0 = $2; b0 = $5 }
      hasta = $1; s1 = $2; b1 = $5
      if ($6 == "no") sinCable++
      if ($3 != "Awake") apagada++
      if ($9 == 3) sesionSuena++
      if ($11 > 0) suena++
      if ($11 > 0 && $3 != "Awake") suenaApagada++
      if (n > 1 && $2 - previo > 3 * cada && cada > 0) huecos++
      if (n == 2) cada = $2 - previo
      if ($7 != pidPrevio && n > 1) { if ($7 == "") muertes++; else if (pidPrevio == "") revivio++; else cambios++ }
      if ($12 != "") salidas = salidas "\n    " $1 "  " $12
      previo = $2; pidPrevio = $7
    }
    END {
      if (n == 0) { print "La medición quedó vacía."; exit }
      printf "Desde %s hasta %s: %d min, %d muestras.\n", desde, hasta, (s1 - s0) / 60, n
      printf "Sin cable: %d%% del tiempo. Pantalla apagada: %d%%.\n", 100 * sinCable / n, 100 * apagada / n
      printf "Sonando de verdad (audio saliendo): %d%% de las muestras", 100 * suena / n
      if (apagada > 0) printf "; con la pantalla apagada: %d%%", 100 * suenaApagada / apagada
      printf ".\n"
      printf "La sesión decía «sonando»: %d%%.\n", 100 * sesionSuena / n
      printf "Batería: %s%% → %s%%.\n", b0, b1
      printf "Proceso cerrado: %d veces; volvió a abrir: %d; cambió de proceso: %d.\n", muertes + 0, revivio + 0, cambios + 0
      if (huecos > 0) printf "Huecos sin muestras (el celular se durmió del todo): %d.\n", huecos
      if (salidas != "") printf "Lo que Android anotó al cerrarla:%s\n", salidas
    }' "$1"
}

case "${1:-}" in
  empezar) shift; empezar "$@" ;;
  ver) shift; ver "$@" ;;
  terminar) terminar ;;
  resumir) resumir "$2" ;;
  *) sed -n '2,19p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
