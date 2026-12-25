#!/system/bin/sh
# Corre DENTRO del celular (lo copia y lo arranca medir-aguante.sh). Cada pocos segundos anota
# en un CSV si la música sigue sonando, si Android cerró la app y en qué estado está el
# celular. Va por dentro para poder desconectar el cable: con el cable puesto el celular está
# cargando, y cargando ni Android ni HiOS cierran apps como lo hacen de verdad.
#
#   sh muestreador.sh <paquete> <cada_segundos> <carpeta>

PAQUETE="$1"
CADA="${2:-30}"
DIR="${3:-/data/local/tmp/tonada-medir}"
CSV="$DIR/medicion.csv"

echo $$ > "$DIR/pid"

# «package:<paquete> uid:10115». El filtro busca por prefijo: se toma solo el exacto.
UID_APP=$(pm list packages -U "$PAQUETE" | grep -m1 "^package:$PAQUETE uid:" | cut -d: -f3)
[ -n "$UID_APP" ] || { echo "No está instalado: $PAQUETE" > "$DIR/error.txt"; exit 1; }

# La última vez que Android cerró el proceso principal: «fecha|motivo descripción».
ultima_salida() {
  dumpsys activity exit-info "$PAQUETE" | awk -v p="$PAQUETE" '
    /^ *timestamp=/ { ts = substr($1, 11) " " $2 }
    /^ *process=/ {
      n = $1; sub(/^process=/, "", n)
      if (n != p) next
      r = ""; if (match($0, /reason=[0-9]+ \([^)]*\)/)) r = substr($0, RSTART + 7, RLENGTH - 7)
      getline; d = $0; sub(/.*description=/, "", d); sub(/ state=.*/, "", d)
      if (ts > mejor) { mejor = ts; info = r " " d }
    }
    END { if (mejor != "") print mejor "|" info }'
}

# Estado de la sesión de música de la app: «estado,segundo_actual,canción».
# El estado es el de Android: 3 suena, 2 en pausa, 1 parada, 6 cargando, 7 error.
sesion() {
  ahora=$(awk '{ printf "%d", $1 * 1000 }' /proc/uptime)
  dumpsys media_session | awk -v p="$PAQUETE" -v ahora="$ahora" '
    /^ *package=/ { pk = $0; sub(/^ *package=/, "", pk); dentro = (pk == p) && !hecho }
    dentro && /state=PlaybackState/ {
      s = ""; if (match($0, /\{state=[^,]*/)) { s = substr($0, RSTART + 7, RLENGTH - 7); gsub(/[^0-9]/, "", s) }
      pos = 0; if (match($0, /, position=-?[0-9]+/)) pos = substr($0, RSTART + 11, RLENGTH - 11)
      vel = 0; if (match($0, /speed=[0-9.]+/)) vel = substr($0, RSTART + 6, RLENGTH - 6)
      upd = 0; if (match($0, /updated=[0-9]+/)) upd = substr($0, RSTART + 8, RLENGTH - 8)
      if (s == 3 && upd > 0) pos = pos + vel * (ahora - upd)
      estado = s; segundo = int(pos / 1000)
    }
    dentro && /metadata:/ {
      c = $0; sub(/.*description=/, "", c); gsub(/[",]/, " ", c); cancion = c
      hecho = 1; dentro = 0
    }
    END { print estado "," segundo "," cancion }'
}

# Cuántos reproductores de audio de la app están sonando de verdad (lo que sale por el parlante).
audio() {
  dumpsys audio | awk -v u="u/pid:$UID_APP/" '
    /^  players:/ { f = 1; next }
    f && /^ *$/ { f = 0 }
    f && index($0, u) && /state:started/ { n++ }
    END { print n + 0 }'
}

echo "hora,segundos,pantalla,doze,bateria,cable,pid,cubeta,sesion,segundo_cancion,audio,salida,cancion" > "$CSV"
vista=$(ultima_salida)
inicio=$(awk '{ printf "%d", $1 }' /proc/uptime)

while :; do
  hora=$(date '+%Y-%m-%d %H:%M:%S')
  seg=$(( $(awk '{ printf "%d", $1 }' /proc/uptime) - inicio ))
  # Sin «grep -m1» ni «grep -q»: cortan la lectura y dumpsys se queja de «Broken pipe».
  pantalla=$(dumpsys power | sed -n 's/.*mWakefulness=\([A-Za-z]*\).*/\1/p' | sed -n 1p)
  doze=$(dumpsys deviceidle get deep)
  bat=$(dumpsys battery | awk '/ level:/ { l = $2 } /(AC|USB|Wireless) powered: true/ { c = "si" } END { print l "," (c ? c : "no") }')
  bateria=${bat%,*}; cable=${bat#*,}
  pid=$(pidof "$PAQUETE")
  cubeta=$(am get-standby-bucket "$PAQUETE" 2>/dev/null)
  ses=$(sesion)
  aud=$(audio)
  ahora=$(ultima_salida)
  salida=""
  if [ -n "$ahora" ] && [ "$ahora" != "$vista" ]; then
    salida=$(echo "${ahora#*|}" | tr ',' ' ')
    vista="$ahora"
  fi
  estado=${ses%%,*}; resto=${ses#*,}; segundo=${resto%%,*}; cancion=${resto#*,}
  echo "$hora,$seg,$pantalla,$doze,$bateria,$cable,$pid,$cubeta,$estado,$segundo,$aud,$salida,$cancion" >> "$CSV"
  sleep "$CADA"
done
