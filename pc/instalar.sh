#!/bin/sh
# Instala Tonada en este Linux, solo para la persona que lo corre: sin contraseña y sin tocar el
# sistema. Volver a correrlo con una versión nueva la reemplaza. Para quitarla: ./instalar.sh quitar
# (la música, los ♥ y las listas no se borran).
set -eu
aqui=$(cd "$(dirname "$0")" && pwd)
programas="${XDG_DATA_HOME:-$HOME/.local/share}"
destino="$HOME/.local/opt/tonada"
acceso="$programas/applications/tonada.desktop"

rm -rf "$destino"
if [ "${1:-}" = quitar ]; then
  rm -f "$acceso"
  echo "Listo: Tonada ya no está instalada. Tus ♥ y tus listas siguen guardados."
  exit 0
fi

mkdir -p "$(dirname "$destino")" "$(dirname "$acceso")"
cp -r "$aqui/Tonada" "$destino"
cat > "$acceso" <<FIN
[Desktop Entry]
Type=Application
Name=Tonada
Comment=Tu música, siempre contigo
Exec="$destino/bin/Tonada" %F
Icon=$destino/lib/Tonada.png
Categories=AudioVideo;Audio;Player;
MimeType=audio/mpeg;audio/mp4;audio/x-m4a;audio/aac;audio/ogg;audio/opus;audio/x-opus+ogg;audio/x-vorbis+ogg;audio/flac;audio/x-flac;audio/wav;audio/x-wav;audio/vnd.wave;audio/x-ms-wma;
Terminal=false
FIN
echo "Listo: busca Tonada en el menú de aplicaciones."
