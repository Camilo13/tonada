#!/bin/sh
# Arma la app de iPhone sin firmar, en iphone/build/Tonada-iPhone.ipa. Necesita un Mac con Xcode.
# Uso: iphone/armar-ipa.sh <versión, solo números y puntos> <número de armado>
set -eu
cd "$(dirname "$0")"
xcodebuild build -project Tonada.xcodeproj -scheme Tonada -configuration Release -destination 'generic/platform=iOS' -derivedDataPath build/xcode \
  CODE_SIGNING_ALLOWED=NO MARKETING_VERSION="$1" CURRENT_PROJECT_VERSION="$2"
mkdir -p build/Payload
cp -R build/xcode/Build/Products/Release-iphoneos/Tonada.app build/Payload/
cd build
zip -qry Tonada-iPhone.ipa Payload
ls -lh Tonada-iPhone.ipa
