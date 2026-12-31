#!/bin/sh
# Instala Tonada en este Linux, solo para la persona que lo corre: sin contraseña y sin tocar el
# sistema. Volver a correrlo con una versión nueva la reemplaza. Para quitarla: ./instalar.sh quitar
# (la música, los ♥ y las listas no se borran).
set -eu
aqui=$(cd "$(dirname "$0")" && pwd)
programas="${XDG_DATA_HOME:-$HOME/.local/share}"
destino="$HOME/.local/opt/tonada"
acceso="$programas/applications/tonada.desktop"
tipos="audio/mpeg audio/mp4 audio/x-m4a audio/aac audio/ogg audio/opus audio/x-vorbis+ogg audio/flac audio/x-flac audio/wav audio/x-wav audio/vnd.wave audio/x-ms-wma"

# El menú y «Abrir con» se enteran del cambio.
avisar() { if command -v update-desktop-database >/dev/null; then update-desktop-database "$programas/applications" || true; fi; }

if [ "${1:-}" = quitar ]; then
  rm -rf "$destino"
  rm -f "$acceso"
  avisar
  echo "Listo: Tonada ya no está instalada. Tus ♥ y tus listas siguen guardados."
  exit 0
fi

# Con qué se abre hoy cada tipo de audio. Tonada sale en «Abrir con», pero no le quita el puesto a otro.
abre_con() { command -v xdg-mime >/dev/null && xdg-mime query default "$1" 2>/dev/null || true; }
antes=$(for t in $tipos; do echo "$t $(abre_con "$t")"; done)

mkdir -p "$(dirname "$destino")" "$(dirname "$acceso")"
# Primero se copia al lado y después se cambian: si algo falla, queda la que había.
trap 'rm -rf "$destino.nueva"' EXIT
rm -rf "$destino.nueva" "$destino.vieja"
cp -r "$aqui/Tonada" "$destino.nueva"
if [ -e "$destino" ]; then mv "$destino" "$destino.vieja"; fi
mv "$destino.nueva" "$destino"
rm -rf "$destino.vieja"
cat > "$acceso" <<FIN
[Desktop Entry]
Type=Application
Name=Tonada
Comment=Tu música, siempre contigo
Exec="$destino/bin/Tonada" %F
Icon=$destino/lib/Tonada.png
Categories=AudioVideo;Audio;Player;
MimeType=$(echo "$tipos" | tr " " ";");
Terminal=false
FIN
avisar
echo "$antes" | while read -r tipo con; do
  if [ -n "$con" ] && [ "$con" != "$(abre_con "$tipo")" ]; then xdg-mime default "$con" "$tipo" >/dev/null 2>&1 || true; fi
done
echo "Listo: busca Tonada en el menú de aplicaciones."
