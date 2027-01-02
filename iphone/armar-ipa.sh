#!/bin/sh
# Arma la app de iPhone sin firmar, en iphone/build/Tonada-iPhone.ipa. Necesita un Mac con Xcode.
# Uso: iphone/armar-ipa.sh <versión, solo números y puntos> <número de armado>
# Con TONADA_GOOGLE_ID y TONADA_GOOGLE_SECRETO en el entorno, trae la cuenta (ver CUENTA.md).
set -eu
cd "$(dirname "$0")"
xcodebuild build -project Tonada.xcodeproj -scheme Tonada -configuration Release -destination 'generic/platform=iOS' -derivedDataPath build/xcode \
  CODE_SIGNING_ALLOWED=NO MARKETING_VERSION="$1" CURRENT_PROJECT_VERSION="$2"
mkdir -p build/Payload
cp -R build/xcode/Build/Products/Release-iphoneos/Tonada.app build/Payload/
# Lo que sale en «Compartir» de las otras apps va adentro.
test -d build/Payload/Tonada.app/PlugIns/TonadaCompartir.appex
# Aquí y no como ajuste de xcodebuild, que lo escribiría en el registro. Se puede porque va sin firmar.
if [ -n "${TONADA_GOOGLE_ID:-}" ] && [ -n "${TONADA_GOOGLE_SECRETO:-}" ]; then
  plutil -replace TonadaGoogleId -string "$TONADA_GOOGLE_ID" build/Payload/Tonada.app/Info.plist
  plutil -replace TonadaGoogleSecreto -string "$TONADA_GOOGLE_SECRETO" build/Payload/Tonada.app/Info.plist
  echo "Con la clave de Google."
else
  echo "Sin la clave de Google: no va a dejar usar una cuenta."
fi
cd build
zip -qry Tonada-iPhone.ipa Payload
ls -lh Tonada-iPhone.ipa
