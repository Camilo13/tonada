<p align="center"><img src="icons/portada.png" alt="Tonada: tu música sin internet, sin cuentas y sin publicidad" width="720"></p>

Tu música en el celular: suena sin internet, sin cuentas, sin claves y sin publicidad.
En Android es una app de verdad (la APK, en `android/`); en iPhone y en el computador, una app
web instalable (PWA). Ninguna manda tus canciones a ningún servidor.

**Dirección:** https://camilo13.github.io/tonada/ (la página de la app de Android, para
descargarla). La versión web está en https://camilo13.github.io/tonada/web/.

## Qué hace

- **Suena sin señal.** Lo que agregas queda guardado en el celular; la app abre y
  reproduce aunque no haya internet, también con la pantalla bloqueada (con controles
  en la notificación).
- **Cuatro formas de agregar música:**
  1. *Elegir canciones* o *Agregar una carpeta*: las que ya tienes en el celular (WhatsApp,
     Bluetooth, Snaptube, memoria). Con la carpeta, Tonada agrega todas las canciones que
     tenga y se salta las que ya tienes; vuelve a elegirla cuando bajes música nueva
     (necesita Chrome 143 o más nuevo). Android no deja elegir la carpeta *Descargas* entera
     ni la raíz de la memoria, pero sí las carpetas que hay adentro.
  2. *Compartir → Tonada*: desde WhatsApp o el administrador de archivos (con la app instalada).
  En la APK también desde la **app de YouTube** o de **YouTube Music**: se guarda la canción del
  video en calidad alta (Opus; si el video solo trae AAC, en M4A), con el nombre, el artista y la
  imagen del video como carátula (ver *Cuidado*). Una **lista o un álbum** de YouTube abre su
  página en Tonada: suena desde ahí, marca las que ya tienes y *Las que no tengo* las guarda y
  arma una lista con el mismo nombre y orden (se ven las primeras 300). Las listas privadas no se
  ven: hay que ponerlas «No listada» o «Pública». Los mixes guardados como video (MP4) también
  entran: se escucha solo el sonido, pero ocupan lo mismo que el video.
  Y desde la **app de Spotify**: una canción se busca en YouTube Music (la que se llama igual y
  dura lo mismo) y se guarda con el nombre y el artista de Spotify; si ya la tienes, te avisa
  sin buscar nada. Un álbum o una lista abre su página en Tonada: suena desde ahí (cada canción
  se busca cuando le toca), marca las que ya tienes (*Tienes otra versión* si tienes la misma
  canción del mismo artista, pero otra grabación) y *Las que no tengo* las guarda todas y arma
  una lista con el mismo nombre y orden. Spotify muestra hasta 100 canciones de cada lista; los «Me gusta» no se
  comparten, pero la página explica cómo pasarlos a una lista.
  3. *Desde un enlace* directo a un archivo de audio.
  4. *Música libre*: busca y descarga música que los mismos artistas regalan
     (Jamendo, Free Music Archive y sellos netlabel, guardados en archive.org).
- **Descargas que aguantan la mala señal**: si se cae el internet, la descarga
  queda en pausa y sigue sola donde iba cuando vuelve.
- **Mini reproductor** sencillo: anterior, play y siguiente. La notificación y la pantalla
  bloqueada traen lo mismo: esas las dibuja Chrome y no deja poner más botones (ni «Me gusta»
  ni una ✕). Al cambiar de canción, un silencio corto evita que la notificación se cierre y
  vuelva a abrir.
- **Biblioteca** por recientes, canciones (con una barra de letras a la derecha para
  saltar deslizando el dedo), artistas, álbumes, listas y **carpetas**: las canciones
  agregadas con *Agregar una carpeta* quedan agrupadas por la carpeta del celular de donde
  vienen. Las que se agregaron antes se ordenan volviendo a elegir esa carpeta (no se repiten).
- Aleatorio, repetir toda la cola y repetir esta canción van de a uno: prender uno apaga
  los otros. El aleatorio no se acaba: al terminar, vuelve a mezclar. El botón de mezclar de
  cada artista, álbum, lista o carpeta se ve prendido cuando el aleatorio está prendido.
- Listas, «Me gusta», cola, apagado programado (con la música
  bajando despacio), búsqueda, lectura de nombre, artista y carátula de MP3, M4A,
  FLAC, OGG y Opus.
- **Modo sol**: colores claros de alto contraste para ver la pantalla al aire libre.
- **Color a tu gusto** (*Ajustes → Color*): azul, naranja, verde, morado, rosa o turquesa.
- **En la APK, además:** *Detalles* de cada canción (cuándo la agregaste, de dónde vino y si
  tienes otra copia), *Eliminar* con 7 días para recuperarla, y avisos en el celular de lo que
  baja de YouTube y de las versiones nuevas. Y **Video**, en el reproductor grande: pausa la
  música y abre el video en la app de YouTube, en el mismo segundo si es el mismo audio. Si la
  canción es de YouTube Music (solo audio), busca el video oficial; si no lo encuentra, abre la
  búsqueda en YouTube.

## Instalarla en el celular (Android)

**Opción A — la APK** (la recomendada en Android, y la más rápida para pasársela a alguien):

1. En el celular, descarga
   **[Tonada.apk](https://github.com/Camilo13/tonada/releases/latest/download/Tonada.apk)**
   (pesa unos 4 MB).
2. Ábrela y toca **Instalar**. Si Android pregunta, permite instalar apps desde Chrome o
   desde *Archivos* (solo esa vez). Como no viene de Play Store, Play Protect puede decir
   que es una app desconocida: toca *Más detalles → Instalar de todas formas*.
3. Ábrela y dale permiso de *Música y audio*: aparecen solas las canciones que ya tienes en el
   celular (WhatsApp, Bluetooth, Descargas, la tarjeta), sin copiarlas.

Desde la versión 2.0 la APK es una app nativa (Kotlin): no necesita Chrome y sigue sonando
con la pantalla apagada. Si tenías la de antes (la 1.x, que abría la página dentro de
Chrome), la nueva se instala encima como una actualización; las listas y favoritas de la
página no pasan, siguen en Chrome. Cuando sale una versión nueva, la app avisa al abrirla
con internet; desde la 2.3 la baja sola con Wi-Fi y basta tocar *Instalar* en el aviso
(Android pregunta antes de instalarla). *Música libre* y las descargas, por ahora, solo están
en la página; *Compartir → Tonada* desde la app de YouTube, solo en la APK. Desde la 2.4,
con internet, *Buscar* de la APK también trae canciones de YouTube Music para guardarlas con ⬇. Desde la 2.7,
con internet, el *Inicio* de la APK trae *Tus mezclas* (hechas con lo que más escuchas), canciones
y artistas que no tienes, y *Explorar*: géneros, momentos, artistas y *Sorpréndeme*.

**Opción B — la versión web, desde Chrome:** abre https://camilo13.github.io/tonada/web/ en
Chrome y toca **Instalar** en la pantalla de Inicio de Tonada (o en el menú ⋮, «Instalar
aplicación»).

Con cualquiera de las dos, en *Ajustes* toca **Proteger mi música** para que el celular no
la borre si se queda sin espacio.

En iPhone también funciona (Safari → Compartir → «Agregar a inicio»), pero allá no hay APK
ni aparece en el menú *Compartir* de otras apps.

## En el campo

- Descarga cuando tengas señal. En *Agregar → Para descargar mejor* puedes activar
  **Ahorrar datos** (archivos hasta 3 veces más livianos) y **Pantalla encendida**
  (para que la descarga no se corte mientras esperas).
- Sin señal, todo lo que ya está guardado suena igual.

## Cuidado

- **En la página: si borras los datos de Chrome, se borra la música guardada en ella.**
  Conserva los archivos originales en otra parte. (La APK no guarda copias: suena desde
  los archivos del celular. Solo las que eliminas se guardan 7 días, para poder recuperarlas.)
- **YouTube:** la APK guarda la canción de un video que compartas desde la app de YouTube, pero
  las reglas de YouTube no permiten bajar sus videos: úsalo solo con lo que tengas derecho a
  guardar. Cuando YouTube cambia algo por dentro deja de funcionar hasta que salga una versión
  nueva de Tonada.
- **Spotify (APK):** de Spotify no se baja nada (cifra sus canciones). Lo que compartes de ahí
  lo lee Tonada en la página pública de Spotify, sin cuenta: el nombre, los artistas y la duración
  de cada canción, y la carátula. Después busca en YouTube Music el artista y el nombre de cada
  una, solo cuando la vas a escuchar o guardar, y recuerda cuál encontró para no buscarla otra
  vez. A Spotify no le llega nada tuyo fuera del enlace que compartiste.
- **Video (APK):** para saber si la canción tiene video, Tonada le pregunta a YouTube, sin cuenta,
  de qué canal es (si es un canal «Topic» de YouTube Music, solo trae el audio). Entonces busca
  en YouTube el artista y el nombre. No manda nada más.
- **Inicio con internet (APK):** para armar *Tus mezclas*, Tonada busca en YouTube Music, sin
  cuenta, el artista y el nombre de algunas de tus canciones (las que más escuchas, tus ♥ y alguna
  nueva) y de tus artistas. No manda nada más: ni tus archivos ni tus listas. Lo que trae se guarda
  en el celular y se renueva con Wi-Fi cada 12 horas. Se apaga en *Ajustes → Internet → Mezclas y
  Explorar en el Inicio*.
- Los artistas famosos no salen en *Música libre*: su música tiene dueño y no es libre.
- *Música libre* busca solo donde los artistas publican su propia música. La
  sección de Internet Archive donde cualquiera sube cosas queda fuera a propósito:
  ahí hay discos comerciales marcados falsamente como libres. Cada álbum muestra su
  licencia; casi todas permiten escuchar y compartir, pero no vender.

## Actualizar la app

Los cambios van primero a la rama `develop` (cada uno con su rama y su PR). `main` es lo que
publica GitHub Pages y de donde salen las versiones: recibe `develop` solo cuando sale una
versión nueva, no por cada cambio.

1. **La página de la app** (`index.html`, `pagina.css`, `pagina.js`, en la raíz) es para
   descargar la APK: no se instala ni guarda nada. El `sw.js` de la raíz es el que reemplaza al
   de la versión web de antes (la que vivía en la raíz hasta la 1.4.5): borra lo que guardó, y
   recibe lo que se comparte a la web instalada hasta que Chrome lea el manifest nuevo; lo deja
   en la bandeja de la web y abre `/web/`. Si cambia el esquema de `web/js/db.js`, cambia también
   su copia en este archivo.
2. **La versión web** está en `web/`. Al cambiarla, sube `VERSION` en `web/sw.js` (por ejemplo
   a `tonada-web-v13`). Si cambia el número que muestra *Ajustes*, cámbialo en
   `web/js/vistas.js` («Versión 1.5»). Al llegar a `main`, GitHub Pages la publica en un par
   de minutos y la web avisa «Hay una versión nueva».
3. La APK es otra cosa: la app de Android de `android/`, con su propio número de versión
   (ver `android/LEEME.md`). Para sacar una nueva, crea una etiqueta con la versión:

   ```bash
   git tag v2.1 && git push --tags
   ```

   GitHub Actions (`.github/workflows/apk.yml`) la prueba, la construye, la firma y la publica
   en *Releases* como `Tonada.apk`; el enlace de descarga de arriba siempre apunta a la última
   y la app avisa a quien la tenga.

**La llave de firma** está en `~/Escritorio/Tonada-firma` (y en GitHub como secretos
`TONADA_LLAVE` y `TONADA_CLAVE`). Guárdala en otro lado también: sin ella no se puede
actualizar la APK ya instalada. El archivo `/.well-known/assetlinks.json` del repositorio
`Camilo13.github.io` solo lo usaba la APK vieja (la 1.x); la nueva no lo necesita.

## Probarla en el computador

```bash
cd ~/Escritorio/Reproductor1.1 && python3 -m http.server 8090
```

Y abre en Chrome `http://localhost:8090` (la página de la app) o `http://localhost:8090/web/`
(la versión web).

## Archivos

| Archivo | Para qué |
| --- | --- |
| `index.html`, `pagina.css`, `pagina.js` | La página de la app de Android (para descargarla) |
| `sw.js` | Reemplaza el service worker de la web de antes (que vivía en la raíz) y pasa a `/web/` lo que se le comparte |
| `web/index.html`, `web/css/app.css` | La versión web y su diseño |
| `web/js/app.js`, `web/js/vistas.js`, `web/js/componentes.js`, `web/js/ui.js` | Pantallas y navegación |
| `web/js/reproductor.js` | El reproductor, la cola y el apagado programado |
| `web/js/biblioteca.js`, `web/js/db.js` | Canciones y listas guardadas en el celular (IndexedDB) |
| `web/js/importar.js`, `web/js/etiquetas.js` | Agregar archivos y leer nombre, artista y carátula |
| `web/js/descargas.js`, `web/js/archive.js` | Descargas reanudables y música libre |
| `web/sw.js`, `manifest.webmanifest` | Que la versión web funcione sin internet y se instale |
| `icons/` | `logo.svg`, el logo plano de la app de Android (los mismos trazos de `ui/Logo.kt`); `letras.svg`, el nombre «Tonada» en trazo (letra Cantarell ExtraBold); y los íconos y la portada en PNG, hechos de esos dos con `rsvg-convert`: negro sobre blanco, como el ícono de la app |
| `android/` | La app de Android (Kotlin + Jetpack Compose); se explica en `android/LEEME.md` |
| `.github/workflows/apk.yml` | Probar, construir y firmar la APK en GitHub |
| `LICENSE` | La licencia: GNU GPL versión 3 |

Ni la página ni la versión web usan librerías ni servicios externos: solo archivos estáticos.

## Licencia

Tonada es software libre: puedes usarla, estudiarla, cambiarla y compartirla según la
**GNU GPL, versión 3 o (si prefieres) cualquier versión posterior** (el texto está en `LICENSE`).
La APK usa [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), que también es
GPL-3.0, para leer los videos que le compartes desde YouTube.
