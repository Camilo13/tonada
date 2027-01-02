<p align="center"><img src="icons/portada.png" alt="Tonada: tu música, también sin internet y sin publicidad" width="720"></p>

Tonada es una app de música para Android, Linux, Windows y iPhone: suena sin internet, sin
publicidad y sin tener que crear una cuenta. Pone las canciones que ya tienes y, cuando hay señal,
te ayuda a encontrar y guardar más. Sin cuenta, ninguna canción tuya sale del aparato.

| | Cómo va | Descargarla |
| --- | --- | --- |
| **Android** 8 o más nuevo | Lista | [Tonada.apk](https://github.com/Camilo13/tonada/releases/latest/download/Tonada.apk) |
| **Linux** de 64 bits | Lista | [Tonada-Linux.tar.gz](https://github.com/Camilo13/tonada/releases/latest/download/Tonada-Linux.tar.gz) |
| **Windows** 10 u 11 | En prueba: pasó las pruebas automáticas, pero nadie la ha usado | [Tonada-Windows.msi](https://github.com/Camilo13/tonada/releases/latest/download/Tonada-Windows.msi) |
| **iPhone** con iOS 15 o más nuevo | En prueba: nadie la ha usado | [La guía](iphone/LEEME.md#instalarla) |

**Página:** https://camilo13.github.io/tonada/ (para descargarla).

## Qué hace en Android

- **Suena sin señal.** Las canciones de WhatsApp, Bluetooth, Snaptube, Descargas o la tarjeta
  aparecen solas, sin copiarlas. Sigue sonando con la pantalla apagada, con los controles en la
  notificación, y sigue donde iba al abrirla otra vez.
- **Biblioteca** por recientes, canciones, artistas, álbumes y listas, con búsqueda, «Me gusta»,
  cola, aleatorio, repetir y apagado programado (la música baja despacio).
- **Con internet, trae más:** *Buscar* trae canciones de YouTube Music para escucharlas antes y
  guardarlas con ⬇ en buena calidad. El *Inicio* arma *Tus mezclas* con lo que más escuchas, y
  *Explorar* tiene géneros, momentos, artistas y *Sorpréndeme*.
- **Compartir → Tonada:**
  - Desde **YouTube** o **YouTube Music**, una canción se guarda en Opus (o en M4A si el video solo
    trae AAC), con el nombre, el artista y la imagen del video como carátula (ver *Cuidado*).
  - Una **lista o un álbum** de YouTube abre su página en Tonada: suena desde ahí, marca las que ya
    tienes y *Las que no tengo* las guarda y arma una lista con el mismo nombre y orden (se ven las
    primeras 300). Las listas privadas no se ven: hay que ponerlas «No listada» o «Pública».
  - Desde **Spotify**, una canción se busca en YouTube Music (la que se llama igual y dura lo
    mismo) y se guarda con el nombre y el artista de Spotify. Un álbum o una lista abre su página,
    igual que las de YouTube, y marca *Tienes otra versión* si tienes la misma canción del mismo
    artista en otra grabación. Spotify muestra hasta 100 canciones de cada lista.
  - Desde WhatsApp o el administrador de archivos, el audio que compartes.
- *Detalles* de cada canción (cuándo la agregaste, de dónde vino y si tienes otra copia),
  *Eliminar* con 7 días para recuperarla, y avisos de lo que baja y de las versiones nuevas.
- **Modo sol** (colores claros de alto contraste para el aire libre), letra más grande y el
  color que quieras: azul, naranja, verde, morado, rosa o turquesa.

Las otras hacen casi lo mismo. Lo de cada una está en [pc/LEEME.md](pc/LEEME.md) y en [iphone/LEEME.md](iphone/LEEME.md). Con
tu cuenta de Google la música es la misma en todos los aparatos y queda en tu propio Drive:
[CUENTA.md](CUENTA.md) explica cómo, y [la página de privacidad](https://camilo13.github.io/tonada/privacidad.html),
qué hace Tonada con tus datos.

## Instalarla en Android

1. En el celular, descarga
   **[Tonada.apk](https://github.com/Camilo13/tonada/releases/latest/download/Tonada.apk)**
   (pesa unos 4 MB; sirve en Android 8 o más nuevo).
2. Ábrela y toca **Instalar**. Si Android pregunta, permite instalar apps desde Chrome o desde
   *Archivos* (solo esa vez). Como no viene de Play Store, Play Protect puede decir que es una app
   desconocida: toca *Más detalles → Instalar de todas formas*.
3. Ábrela y dale permiso de *Música y audio*: aparecen las canciones que ya tienes.

Cuando sale una versión nueva, Tonada la baja sola con Wi-Fi y avisa: basta tocar *Instalar*
(Android pregunta antes). Si tenías la Tonada de antes (la 1.x, que abría la página dentro de
Chrome), la nueva se instala encima como una actualización.

En el computador sale un botón, *Actualizar*, encima de Ajustes: la baja mientras la música sigue, comprueba
que sea la que se publicó y, al cerrarse Tonada, la instala y la abre otra vez.

## Instalarla en el computador

- **Linux:** descomprime `Tonada-Linux.tar.gz`, abre la carpeta en la terminal y escribe
  `./instalar.sh`. Queda en el menú, sin contraseña. Para quitarla, `./instalar.sh quitar`: la música no
  se borra.
- **Windows:** abre `Tonada-Windows.msi`. Como no está firmada (el certificado se paga), Windows
  avisa que no la conoce: *Más información → Ejecutar de todas formas*. Si ya tienes la 3.0 o la 3.1,
  antes [guarda tus ♥ y tus listas](https://github.com/Camilo13/tonada/releases/tag/v3.2): esas dos
  versiones los borran al cambiarlas.

## Cuidado

- **YouTube:** Tonada guarda la canción de un video que compartas o busques, pero las reglas de
  YouTube no permiten bajar sus videos: úsalo solo con lo que tengas derecho a guardar. Cuando
  YouTube cambia algo por dentro, bajar deja de funcionar hasta que salga una versión nueva.
- **Spotify:** de Spotify no se baja nada (cifra sus canciones). Tonada lee la página pública de lo
  que compartes, sin cuenta: el nombre, los artistas, la duración y la carátula. Después busca en
  YouTube Music el artista y el nombre de cada una, solo cuando la vas a escuchar o guardar, y
  recuerda cuál encontró. A Spotify no le llega nada tuyo fuera del enlace que compartiste.
- **Inicio con internet:** para armar *Tus mezclas*, Tonada busca en YouTube Music, sin cuenta, el
  artista y el nombre de algunas de tus canciones (las que más escuchas, tus ♥ y alguna nueva) y de
  tus artistas. No manda nada más: ni tus archivos ni tus listas. Lo que trae se guarda en el
  celular y se renueva con Wi-Fi cada 12 horas. Se apaga en *Ajustes → Internet → Mezclas y
  Explorar en el Inicio*.

## Actualizar la app

Los cambios van primero a la rama `develop`, cada uno con su rama y su PR. `main` es lo que
publica GitHub Pages y de donde salen las versiones: recibe `develop` solo cuando sale una
versión nueva, no por cada cambio.

1. **La app** está en `android/` y se explica en `android/LEEME.md`. Para sacar una versión nueva,
   deja listas sus notas en `android/notas.md` y crea una etiqueta con el número:

   ```bash
   git tag v3.0 && git push --tags
   ```

   GitHub Actions (`.github/workflows/apk.yml`) las prueba, las construye y las publica juntas en
   *Releases*; la de iPhone llega de última, porque necesita un Mac. Los enlaces de descarga siempre
   apuntan a la última, y la app le avisa a quien la tenga.
2. **La página** (`index.html`, `pagina.css`, `pagina.js` y las capturas de `capturas/`) es para descargarla:
   no guarda nada en el aparato. Al llegar a `main`, GitHub Pages la publica en un par de minutos.
   El `sw.js` de la raíz solo limpia lo que dejó en los celulares la versión web que hubo hasta
   la 1.4.5, y se quita solo.

**La llave de firma** está en `~/Escritorio/Tonada-firma` (y en GitHub como secretos
`TONADA_LLAVE` y `TONADA_CLAVE`). Guárdala en otro lado también: sin ella no se puede actualizar
la APK ya instalada.

## Ver la página en el computador

```bash
cd ~/Escritorio/Reproductor1.1 && python3 -m http.server 8090
```

Y abre `http://localhost:8090` en el navegador.

## Archivos

| Archivo | Para qué |
| --- | --- |
| `ARQUITECTURA.md` | Cómo se está armando Tonada para Android, PC y iPhone, y sus reglas |
| `compartido/` | Lo que se escribe una sola vez para todos los aparatos |
| `pc/` | La app de Linux y Windows; se explica en `pc/LEEME.md` |
| `iphone/` | La app de iPhone; se explica en `iphone/LEEME.md` |
| `android/` | La app (Kotlin + Jetpack Compose); se explica en `android/LEEME.md` |
| `index.html`, `pagina.css`, `pagina.js` | La página para descargarla, sin librerías ni servicios de afuera (`pagina.js` solo cambia la captura del celular mientras se lee) |
| `capturas/` | Las capturas de la app que muestra la página (con canciones de muestra) |
| `sw.js` | Limpia la versión web vieja de los celulares que la tenían |
| `icons/` | `logo.svg`, el logo de la app (los mismos trazos de `ui/Logo.kt`); `letras.svg`, el nombre «Tonada» en trazo (letra Cantarell ExtraBold); y el favicon, el ícono para iPhone y la portada en PNG, hechos de esos dos con `rsvg-convert` |
| `.github/workflows/apk.yml` | Probar, construir, firmar y publicar la app (no se puede renombrar: lo explica adentro) |
| `.github/workflows/pruebas.yml` | Probar cada cambio antes de unirlo |
| `.github/workflows/iphone.yml` | Probar la app de iPhone, tomarle fotos y armar el archivo para instalarla |
| `LICENSE` | La licencia: GNU GPL versión 3 |

## Licencia

Tonada es software libre: puedes usarla, estudiarla, cambiarla y compartirla según la
**GNU GPL, versión 3 o (si prefieres) cualquier versión posterior** (el texto está en `LICENSE`).
Usa [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), que también es GPL-3.0,
para leer lo que le compartes o buscas en YouTube.
