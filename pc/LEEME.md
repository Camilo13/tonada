# Tonada para computador

La misma Tonada en Linux y Windows, con una ventana hecha para el computador. Usa las reglas, la
biblioteca, los colores y los íconos de `compartido/`; aquí está solo lo propio del PC.

Lo que ya hace: mostrar la música de una carpeta (y enterarse sola cuando cambia), buscar, artistas,
álbumes, carpetas, ♥, listas, la cola, el reproductor grande, aleatorio y repetir, apagarse sola,
volumen, editar cómo se ven los nombres, eliminar canciones (una semana en la papelera), y seguir
donde iba al abrirla. Todo sin internet. Con internet: el Inicio con mezclas, canciones que no
tienes, artistas y Explorar; buscar en YouTube Music, oír sin guardar, guardar en la música, y abrir
enlaces de YouTube y de Spotify (canciones, álbumes y listas) pegándolos en Buscar. Y, con una
cuenta, tener la misma música que en el celular ([CUENTA.md](../CUENTA.md)).

Con el resto del computador: responde a las teclas de música aunque la ventana esté atrás, sale en
los controles de música del escritorio de Linux, abre archivos con «Abrir con Tonada» (suenan sin
guardarse), guarda los que se arrastran a la ventana, y se actualiza con un toque cuando hay una versión nueva.

## Correrla

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :pc:run
```

Guarda sus cosas en `~/.local/share/tonada` (Linux) o `%LOCALAPPDATA%\Tonada` (Windows). El programa queda en
otra parte: `~/.local/opt/tonada` o `%LOCALAPPDATA%\Programs\Tonada`, que se borra entera al actualizar. Con
`-Dtonada.datos=/otra/carpeta` usa otra, para probar sin tocar la de verdad.

## Cómo está hecha

| Archivo | Qué hace |
| --- | --- |
| `Main.kt`, `TonadaPc.kt` | Abre la ventana y arma las piezas: la base, la biblioteca y el reproductor |
| `CarpetaDeMusica.kt` | Lee la carpeta, con las etiquetas de cada archivo, y vigila los cambios |
| `CuentaEnPc.kt` | Lo del PC para la cuenta: la carpeta «Tonada», la llave y el navegador |
| `CarpetaTonada.kt` | La carpeta «Tonada» de la música, donde queda lo que baja |
| `internet/MusicaDeInternet.kt` | De dónde sale lo de internet. En las pruebas se cambia por uno de mentira |
| `internet/AudiosEnLinea.kt`, `internet/AudioEnLinea.kt` | Lo que se oye sin guardarlo: llega mientras suena |
| `internet/Bajadas.kt`, `internet/GuardarEnPc.kt` | La fila de lo que se guarda, y cómo queda en el disco |
| `Papelera.kt` | Lo que se elimina, una semana, y cómo vuelve a su sitio |
| `DeAfuera.kt` | Los archivos que se abren con Tonada o se arrastran a la ventana |
| `actualizar/Actualizador.kt`, `actualizar/Bajar.kt` | La versión nueva: la baja por partes, comprueba que sea la publicada y la deja lista |
| `actualizar/Instalador.kt` | Cómo se cambia una versión por otra en cada sistema, cuando Tonada ya se cerró |
| `sistema/EnElSistema.kt` | Une las tres de abajo y el aviso de versión nueva con la app |
| `sistema/BusDeLinux.kt`, `sistema/Mpris.kt` | Los controles de música del escritorio de Linux, por D-Bus |
| `sistema/TeclasDeWindows.kt` | Las teclas de música en Windows |
| `sistema/Puerta.kt` | Una segunda Tonada le pasa a la abierta lo que le pidieron abrir |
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

**Lo de internet** usa las mismas piezas que Android (`compartido/`): el buscador, el lector de
YouTube, el de Spotify y el que guarda. Lo propio del PC:

- **Oír sin guardar.** Un hilo baja el audio a un archivo de paso, siempre unos MB por delante de lo
  que suena, y FFmpeg lee de ahí. Al adelantar, baja desde ese punto. Lo que llegó entero queda en
  `en-linea/`, hasta 300 MB: repetirlo, o guardarlo con ⬇, no lo baja otra vez. A los 5 segundos de
  una canción se deja listo el comienzo de la que sigue.
- **YouTube no se lee de más.** Con la app en pausa, o recién abierta, no se le pide nada; y si pide
  comprobar que no es un robot, Tonada espera y dice hasta qué hora.
- **La fila** se guarda: si se cierra Tonada a mitad de una bajada, sigue al abrirla.
- **Spotify** solo dice qué canciones son: el audio es el de YouTube Music, buscado por nombre,
  artista y duración, como en Android.

## Probarla

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :pc:test
```

No suena nada ni se abre ninguna ventana. Las pruebas del sonido usan tonos de 2 segundos en cada
formato (`src/test/resources/sonidos`), y `VentanaTest` deja una foto de cada página en
`build/capturas`. Con `-Ptonada.musica=~/Música` las dibuja con esa música.

Lo de internet se prueba con un YouTube de mentira (`InternetDeMentira`) que da audio de verdad, así
que no gasta internet ni molesta a YouTube.

`Tonada --comprobar` arranca la app ya armada sin ventana y dice si le falta algo: GitHub lo corre en
Linux y en Windows.

## Los instaladores

Los arma GitHub (`../.github/workflows/apk.yml`) con cada versión:

- **Linux**: `Tonada-Linux.tar.gz`. Se descomprime y se corre `./instalar.sh`, que la pone en el menú
  sin pedir contraseña. Sale en «Abrir con» de los audios, pero se siguen abriendo con el programa de
  siempre. `./instalar.sh quitar` la quita.
- **Windows**: `Tonada-Windows.msi`. Como no está firmado (el certificado se paga), Windows muestra
  «Windows protegió su PC»: *Más información → Ejecutar de todas formas*. No se asocia con los audios:
  Windows la dejaría como la que los abre, sin preguntar.
