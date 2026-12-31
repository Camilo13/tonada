#!/usr/bin/env python3
"""Deja lista para instalar la app que armó GitHub: le pone la clave de Google de local.properties,
que no puede estar en el repositorio ni en un archivo que cualquiera descarga.

    python3 iphone/preparar-ipa.py Tonada-iPhone.ipa Tonada-lista.ipa

La que sale es solo para tus aparatos: no la publiques.
"""

import pathlib
import plistlib
import sys
import zipfile

RAIZ = pathlib.Path(__file__).resolve().parent.parent
INFO = "Payload/Tonada.app/Info.plist"


def claves() -> dict[str, str]:
    """Las dos de local.properties, con los nombres que espera la app."""
    archivo = RAIZ / "local.properties"
    lineas = archivo.read_text().splitlines() if archivo.exists() else []
    propias = dict(l.split("=", 1) for l in map(str.strip, lineas) if "=" in l and not l.startswith("#"))
    puestas = {en_la_app: propias.get(aqui, "").strip() for en_la_app, aqui in {"TonadaGoogleId": "google.id", "TonadaGoogleSecreto": "google.secreto"}.items()}
    if not all(puestas.values()):
        sys.exit("Faltan google.id y google.secreto en local.properties: ver CUENTA.md.")
    return puestas


def main() -> None:
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    de, a = sys.argv[1:]
    nuevas = claves()
    with zipfile.ZipFile(de) as antes, zipfile.ZipFile(a, "w", zipfile.ZIP_DEFLATED) as despues:
        for parte in antes.infolist():
            datos = antes.read(parte)
            if parte.filename == INFO:
                datos = plistlib.dumps(plistlib.loads(datos) | nuevas, fmt=plistlib.FMT_BINARY)
            # Con la misma ficha: guarda los permisos y los enlaces.
            despues.writestr(parte, datos)
    print(f"Lista: {a}")


main()
