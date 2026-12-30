# Tonada para computador

La misma Tonada en Linux y Windows, con una ventana hecha para el computador. Usa las reglas, la
biblioteca, los colores y los íconos de `compartido/`; aquí está solo lo propio del PC.

Lo que ya hace: mostrar la música de una carpeta (y enterarse sola cuando cambia), buscar, artistas,
álbumes, carpetas, ♥, listas, la cola, aleatorio y repetir, apagarse sola, volumen, editar cómo se
ven los nombres, y seguir donde iba al abrirla. Todo sin internet. Y, con una cuenta, tener la misma
música que en el celular ([CUENTA.md](../CUENTA.md)).

Lo que falta: YouTube, Spotify, borrar archivos, y responder a las teclas de música cuando la ventana no está al frente.

## Correrla

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :pc:run
```

Guarda sus cosas en `~/.local/share/tonada` (Linux) o `%LOCALAPPDATA%\Tonada` (Windows). Con
`-Dtonada.datos=/otra/carpeta` usa otra, para probar sin tocar la de verdad.

## Cómo está hecha

| Archivo | Qué hace |
| --- | --- |
| `Main.kt`, `TonadaPc.kt` | Abre la ventana y arma las piezas: la base, la biblioteca y el reproductor |
| `CarpetaDeMusica.kt` | Lee la carpeta, con las etiquetas de cada archivo, y vigila los cambios |
| `CuentaEnPc.kt` | Lo del PC para la cuenta: la carpeta «Tonada», la llave y el navegador |
| `LoYaLeido.kt` | Recuerda lo que decía cada archivo, para no abrirlos todos cada vez |
| `Reproductor.kt` | La cola, los modos, el apagado y los conteos, con las reglas de `compartido/` |
| `audio/Motor.kt` | El hilo que hace sonar una canción a la vez |
| `audio/Decodificador.kt`, `audio/AudioAbierto.kt` | FFmpeg: abre el archivo, lo vuelve sonido y lee etiquetas y carátula |
| `audio/Salida.kt` | Los parlantes. En las pruebas se cambia por unos de mentira |
| `ui/` | La ventana |

**El sonido** lo abre [FFmpeg](https://ffmpeg.org), que va adentro de la app (con
[JavaCPP](https://github.com/bytedeco/javacpp-presets)): así suenan todos los formatos, también los
`.opus` que baja Tonada, sin instalar nada. Es la versión LGPL, que se lleva bien con la GPL de
Tonada.

## Probarla

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :pc:test
```

No suena nada ni se abre ninguna ventana. Las pruebas del sonido usan tonos de 2 segundos en cada
formato (`src/test/resources/sonidos`), y `VentanaTest` deja una foto de cada página en
`build/capturas`. Con `-Ptonada.musica=~/Música` las dibuja con esa música.

`Tonada --comprobar` arranca la app ya armada sin ventana y dice si le falta algo: GitHub lo corre en
Linux y en Windows.

## Los instaladores

Los arma GitHub (`../.github/workflows/apk.yml`) con cada versión:

- **Linux**: `Tonada-Linux.tar.gz`. Se descomprime y se corre `./instalar.sh`, que la pone en el menú
  sin pedir contraseña. `./instalar.sh quitar` la quita.
- **Windows**: `Tonada-Windows.msi`. Como no está firmado (el certificado se paga), Windows muestra
  «Windows protegió su PC»: *Más información → Ejecutar de todas formas*.
