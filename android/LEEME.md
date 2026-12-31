# Tonada (la app de Android)

La app hecha en Kotlin + Jetpack Compose. Aquí está cómo funciona por dentro, por partes, en el
orden en que se fue haciendo. La biblioteca, el reproductor y los avisos copian lo que hacía la
versión web que hubo hasta la 1.5 (ya no está en el repositorio: queda en su historia de git).

## Qué hay

**Etapa 1** (medida en el TECNO): la música sigue con la pantalla apagada, la notificación y la
pantalla bloqueada traen anterior, play, siguiente, ♥ y modo, y sigue donde iba al abrir otra
vez o con el play de los audífonos aunque la app esté cerrada.

**Etapa 2, parte 1** (la biblioteca de verdad, igual que la web):

- Una base Room con las canciones del celular (30 s o más), sus ♥, cuántas veces y cuándo se
  escucharon, y las listas. Se pone al día sola al abrir la app y cuando llega música nueva.
  Si Android le cambia el número a un archivo, la canción se reconoce por su carpeta, nombre y
  tamaño, y no pierde nada. Las que se borran quedan como «no encontradas», no se borran.
- Inicio (saludo, accesos, Agregadas hace poco, Tus artistas, Volver a escuchar), Buscar y
  Biblioteca con sus seis pestañas, más las pantallas de artista, álbum, carpeta y lista.
- Carátulas sacadas del propio archivo y, si no tiene, el cuadro de color de la web.
- El menú ⋮ de cada canción: que suene después, añadir a la cola, Me gusta, ver artista y álbum.
- Cuenta como escuchada a los 30 s de sonar (o a la mitad si es más corta), como la web.

**Etapa 2, parte 2** (el reproductor grande, igual que la web):

- Se abre tocando la canción de abajo y se cierra con la flecha, el botón atrás o bajando el
  dedo. El fondo toma el color de la carátula.
- Aleatorio y repetir son botones aparte pero hay un solo modo a la vez, con los mismos avisos
  de la web («Aleatorio. Repetir se apagó»…).
- La cola muestra lo que va a sonar en ese orden, también en aleatorio: tocar una la pone a
  sonar, el ⊖ la quita y «Vaciar» deja solo la actual.
- Apagar: en 15, 30, 45, 60 o 90 min (baja el volumen en 5 s y pausa) o al terminar la
  canción. Lo lleva el servicio, así que sigue aunque se cierre la app; el botón muestra los
  minutos que faltan.

**Etapa 2, parte 3** (listas, nombres, temas y ajustes, igual que la web):

- Listas propias: «Crear una lista» en Biblioteca → Listas y «Nueva lista» al agregar desde el ⋮
  de una canción. Dentro de la lista: «Agregar canciones» (hoja con buscador, ✓ para quitar),
  «Quitar de esta lista» en el ⋮ de cada una, y en el ⋮ de arriba cambiar el nombre o
  eliminarla («Solo se borra la lista. Las canciones siguen en el celular.»). No se repiten
  canciones y las nuevas van al final; los avisos son los de la web («Ya estaba en «X»»…).
- «Cambiar nombre o artista» en el ⋮ de cada canción (nombre, artista y álbum). Si está en la
  cola, el reproductor y la notificación se ponen al día sin cortar la canción ni contarla otra vez.
- Ajustes (la rueda de Inicio): Oscuro, Modo sol o Automático (como el celular) y los seis colores
  de la web (Azul, Naranja, Verde, Morado, Rosa, Turquesa), con los mismos tonos para cada modo.
  También dice si Tonada puede sonar con la pantalla apagada, cuánta música hay y qué es Tonada.
- A propósito **no** están «Empezar de cero» ni «Instalar la app»: ya es una app instalada.
  «Eliminar» sí está desde la 2.3, con su propia papelera de 7 días (ver *Detalles, Eliminar y
  avisos*), porque borra el archivo de verdad.

## La cuenta

Cómo funciona está en [CUENTA.md](../CUENTA.md). Lo propio de Android, en `cuenta/`:

- `CuentaEnAndroid.kt`: lo que sube solo es `Música/Tonada`, y ahí queda lo que baja (con la misma
  `guardarEnMusica` de Compartir). La llave se cifra con el Keystore y vive en `noBackupFilesDir`.
- `ServicioDeEntrada.kt`: mientras la persona entra en el navegador, una notificación mantiene viva a
  Tonada, que espera la respuesta en `127.0.0.1`. La página final trae «Volver a Tonada», que abre
  `<applicationId>://cuenta`; esa dirección no lleva nada: solo trae la app al frente.
- `AlDia.kt`: dos trabajos de `JobScheduler`, uno cada seis horas y otro un minuto después de salir de
  la app. Piden red sin medir (o cualquiera, si se eligió usar datos) y batería que no esté baja.

## Etapa 4: Compartir y Abrir con

- *Compartir → Tonada (prueba)* desde WhatsApp, Archivos o cualquier app: uno o varios audios, y
  videos (de esos se guarda solo el sonido: MP4 → `.m4a`, WebM → `.opus`, sin volver a codificar).
  Se guardan en `Música/Tonada`, quedan en Biblioteca → Carpetas → Tonada y en «Agregadas hace
  poco». Lo que ya estaba (mismo tamaño y nombre, o mismo título y artista) no se copia otra vez.
- *Abrir con → Tonada* desde Archivos: suena enseguida en el reproductor grande.
- Los avisos son los de la web: «Agregada a tu música: «X»» con *Escuchar*, ««X» ya estaba en tu
  música», «Listo: 2 canciones nuevas · 1 ya la tenías · 1 no era audio», «No queda espacio…».
- No se le cree al nombre ni al tipo que trae el archivo: se mira por dentro (un texto con
  nombre `.mp3` dice «Eso que compartiste no es un audio.»). Solo se aceptan direcciones
  `content://` de otras apps; nunca `file://` ni una de la propia Tonada.
- Lo de `Música/Tonada` entra a la biblioteca aunque dure menos de 30 s: son las notas de voz
  que compartiste a propósito.
- En Android 8 y 9 pide una vez el permiso de guardar archivos; desde el 10 no hace falta. Ese
  camino viejo no se pudo probar (el TECNO tiene Android 14).
- La prueba de verdad la haces tú: compartir 3 audios de WhatsApp y que lleguen los 3.

## Compartir desde YouTube

Lo de YouTube y Spotify que no es de Android vive en `compartido/src/jvmComunMain`, y sirve igual en el
PC: `youtube/` (menos el servicio, la red y la fuente de Media3) e `importar/DesdeYouTube.kt` con los
que escriben el archivo. `importar/GuardarEnAndroid.kt` le pone lo de aquí: `MediaExtractor`, la
carátula y MediaStore.

- En la app de YouTube: *Compartir → Tonada*. Llega el enlace como texto (`SEND` `text/plain`);
  `reglas/YouTube.kt` saca el id (youtu.be, `watch?v=`, shorts, live, embed) y descarta lo que
  no sea de YouTube con «Ese enlace no es de un video de YouTube.».
- `youtube/LectorDeYouTube.kt` le pregunta a YouTube con
  [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (por JitPack, ver
  `gradle/libs.versions.toml`) y elige el audio **Opus** de más calidad (casi siempre ~160 kbps).
  Lo baja por trozos de 1 MB con `youtube/ConexionHttp.kt` (solo https), y si se corta reintenta
  desde donde iba.
- `importar/DesdeYouTube.kt` guarda la canción: los paquetes del WebM salen con `MediaExtractor` y
  `importar/EscritorOpus.kt` los escribe en un `.opus` (Ogg) **sin volver a codificar**, con
  TITLE, ARTIST y la imagen del video como carátula (`METADATA_BLOCK_PICTURE`). Se escribe a mano
  porque el muxer de Android no guarda etiquetas ni carátula, y solo escribe Ogg desde Android 10.
  La carátula es la imagen grande de YouTube, cuadrada y de 720 como mucho; en las de 4:3 se
  quitan antes las franjas negras, si las hay.
- Si el video **solo trae AAC** (pasa con algunas canciones de YouTube Music, como «Destino
  Final»), `importar/EscritorM4a.kt` escribe un `.m4a` igual, sin volver a codificar: `ftyp`,
  `moov` con la tabla de tramas (`stsz`, `stts`, `co64`) y las etiquetas de iTunes (©nam, ©ART y
  `covr`), y `mdat`. `DesdeYouTube.pasarAM4a` lee el audio dos veces: la primera mide cada trama,
  la segunda la escribe. Hasta la 2.7 eso salía como «YouTube cambió algo».
- Una **lista o un álbum** compartido (`list=` sin `v=`, `listaDeYouTube` en `reglas/YouTube.kt`)
  no se baja: `Evento.AbrirListaDeYouTube` abre su página (`PantallaListaDeInternet` sin nombre),
  que lee `listaCompartida` en `youtube/Descubrir.kt` con `PlaylistInfo` (100 por página, hasta
  300). Los álbumes (`OLAK5uy_…`) se llaman como el disco y el artista sale del canal o del que
  más se repite. *Las que no tengo* usa `Importador.guardarEnLista`: las que ya tienes (o su otra
  versión) entran a la lista sin bajarse (`usar` en la fila, que ahora también se guarda para las
  de YouTube). Una privada responde `ContentNotAvailableException` y la página lo explica.
- El nombre: «Artista - Título.opus» en `Música/Tonada`. Se le quita al título «(Video
  Oficial)», «[Letra]» y lo parecido, y al canal «- Topic», «VEVO», «Oficial»
  (`nombreDeVideo`). Si ya la tienes, pregunta antes (ver abajo). El `.opus` lleva `PURL` con
  el enlace del video, para *Ver el video* en Detalles.
- Mientras baja: una tarjeta encima del reproductor con el avance y *Cancelar*, y el servicio
  `youtube/ServicioDeBajada.kt` (tipo `dataSync`) con su notificación, para que siga aunque
  salgan de Tonada.
- Si ya la tienes (`parecida` en `datos/Consultas.kt`: la duración con 2,5 s de margen y el
  título entero o uno de sus lados del « - », sin paréntesis ni tildes): la tarjeta «Ya tienes
  «X»» con dónde está, el formato y desde cuándo, y *No* o *Bajarla igual*. Si Tonada no está en
  pantalla, lo mismo llega como notificación con esos dos botones (`avisos/RespuestaDeAviso.kt`).
- Avisos: «Agregada a tu música» (con *Escuchar*), sin internet (con *Reintentar*), video privado o con edad, YouTube pidiendo comprobar que no es un
  robot, y «YouTube cambió algo»: ese último es el que sale cuando hay que **subir
  NewPipeExtractor** en `libs.versions.toml` y sacar una versión nueva.
- Pruebas: `reglas/YouTubeTest.kt`, `importar/EscritorOpusTest.kt` e `importar/EscritorM4aTest.kt`
  corren siempre (la de M4A también pasa lo escrito por `ffprobe` y `ffmpeg` si están).
  `youtube/YouTubeEnVivoTest.kt` habla con YouTube de verdad, solo si se pide:

  ```bash
  TONADA_EN_VIVO=1 ./gradlew :compartido:jvmTest --tests '*YouTubeEnVivoTest*'
  ```

- Para R8, `proguard-rules.pro` guarda Rhino (el que corre el JavaScript de YouTube) y lo que
  NewPipeExtractor busca por nombre.
- NewPipeExtractor es GPL-3.0: por eso Tonada también lo es (`LICENSE` en la raíz).

## Compartir desde Spotify

- De Spotify no se baja nada. `reglas/Spotify.kt` reconoce el enlace (`open.spotify.com/track`,
  `album`, `playlist`, y el corto `spotify.link`, que se sigue hasta el largo) y
  `youtube/Spotify.kt` (`LectorDeSpotify`) lee sin cuenta la página pública de Spotify: el
  nombre, los artistas, la duración y la carátula de cada canción (hasta 100 de una lista).
- Una canción: si ya la tienes avisa sin buscar; si no, `youtube/SpotifyEnYouTube.kt` busca
  «artista nombre» en YouTube Music y `laDeYouTube` se queda con la que se llama igual y dura lo
  mismo (±3 s). Se guarda con el nombre y el artista de Spotify. Lo encontrado se recuerda.
- Un álbum o una lista abre su página (`ui/PaginasEnInternet.kt`): cada canción se busca cuando le
  toca sonar; marca «Ya la tienes» o «Tienes otra versión» (`otraVersion`: el mismo nombre y
  artista aunque dure distinto, hasta 2 minutos, como la del video que bajó Snaptube); *Las que no tengo* guarda las demás y
  arma una lista con el mismo nombre y orden, donde las que tienes entran sin bajarse.
- Pruebas: `reglas/SpotifyTest.kt` y `youtube/SpotifyTest.kt` siempre; `youtube/SpotifyEnVivoTest.kt`
  con `TONADA_EN_VIVO=1`.

## Buscar en internet

Con internet, Buscar trae debajo de lo tuyo **En internet**: canciones de YouTube Music (las
*canciones*, no los videos: el audio oficial con su nombre y su artista) con ⬇ para guardarlas.

- `youtube/BuscadorEnLinea.kt` busca con NewPipeExtractor en `MUSIC_SONGS`, con «Ver más» por
  páginas. Guarda las últimas 12 búsquedas 30 minutos, para que volver atrás no gaste internet.
  Pregunta desde 2 letras y 0,6 s después de la última (`reglas/EnInternet.kt`).
- Sin conexión que sirva (`NET_CAPABILITY_VALIDATED`, `rememberHayInternet` en
  `ui/BuscarEnInternet.kt`) no se pregunta nada: sale la caja «Sin internet».
- Cada canción dice qué pasa con ella (`estadoEnInternet`): ⬇, «En fila», el anillo con el
  avance (tocarlo cancela), «Guardada» o «Ya la tienes» (la misma `parecida` de Compartir, con el
  nombre que le pondría Tonada). Tocar una que ya tienes la hace sonar; tocar otra la guarda.
- La **fila de bajadas** (`Importador.fila`) va una a la vez y se guarda con los ajustes
  (`fila_de_bajadas`): si HiOS cierra Tonada a la mitad, al abrirla sigue con lo que faltaba. Lo
  pedido desde Buscar no lleva a Inicio; la tarjeta dice «Después: «X» y 2 más», y el servicio
  de la notificación sigue entre una canción y la siguiente.
- Las carátulas de internet las baja `ui/ImagenesDeInternet.kt` con la misma conexión de
  YouTube, solo de `ytimg.com`, `googleusercontent.com` y `ggpht.com` por https, de 1 MB como
  mucho y sin guardarlas en el celular (solo en la memoria mientras la app está abierta).
- **Escuchar en línea** (Etapa B, en curso): tocar una canción de «En internet» pone a sonar
  esa lista desde ella, sin guardarla (las que ya tienes suenan del celular). En la cola van
  con el id `yt:` + el del video y la dirección `tonada-yt://ID` (`reglas/EnLinea.kt`), que solo
  abre `youtube/FuenteDeYouTube.kt`: al sonar pide a YouTube la dirección del audio
  (`DireccionesDeAudio`, guardada mientras sirve, unas 6 horas) y la lee por pedazos de 1 MB
  (`LecturaPorPedazos`); si vence a la mitad (403), pide otra y sigue. Sin internet, el
  reproductor reintenta solo y luego pasa a la siguiente.
- En los reproductores una canción en línea dice **«En línea»** (`ui/EnLineaEnElReproductor.kt`):
  un chip en el grande y «En línea · Artista» en el mini y en la cola, donde no cabe más. Y, donde las tuyas tienen el ♥, trae **⬇** para guardarla
  como desde Buscar (a la fila de bajadas; luego ✓). Lo que suena es un `Sonando` (`Tuya` o
  `EnLinea`, en `ui/Conexion.kt`); la carátula grande se pide de 544 px y el color del
  reproductor sale de ella. El reproductor grande no trae el menú ⋮ para las en línea, y la
  notificación no les pone ♥.
- **Videos y mixes** (`TipoDeBusqueda` en `youtube/BuscadorEnLinea.kt`): debajo de «En internet»,
  «Canciones» (YouTube Music, `MUSIC_SONGS`, lo de siempre) o «Videos y mixes» (videos de
  YouTube, `VIDEOS`, sin directos ni «shorts»). Los mixes de DJ casi nunca están en las canciones
  de YouTube Music. Cada tipo se guarda aparte en las búsquedas recientes. Suenan en línea y se
  guardan igual que una canción (un mix de 40 min son unos 40 MB). YouTube a veces responde sin nada a
  una búsqueda que sí tiene (pasó en el TECNO con «mix de cumbias» en canciones): se pregunta una vez
  más, lo vacío no se guarda en las recientes, y si en canciones no sale nada se ofrece «Buscar en
  videos y mixes».
- **Cargando** (`IconoPlayPausa` en `ui/Reproductor.kt`, `cargandoDe` en `ui/Conexion.kt`):
  con ▶ pedido y el reproductor en `STATE_BUFFERING` (`Estado.cargando`), el botón del mini y
  del grande da vueltas en vez del ⏸ (sale a los 500 ms, para no parpadear con las del celular)
  y tocarlo pausa.
- **Si se va el internet** (`paradaDe` en `youtube/FuenteDeYouTube.kt`): la canción en línea
  suena lo que alcanzó a cargar (Media3 reintenta mientras tanto) y, si no vuelve, se queda donde
  iba: un error de red (`ERROR_CODE_IO_NETWORK_CONNECTION_FAILED` o `_TIMEOUT`) en una en línea
  es `Parada.SIN_INTERNET`, que no salta a la siguiente ni cuenta como falla. La pantalla avisa
  «Se fue el internet…» con «Reintentar», que sigue donde iba. Las del celular no cambian.
  Si YouTube *responde* con un error, internet hay: `anteLaRespuesta` decide (403/410 renueva la
  dirección una vez, 416 desde la mitad es el final, 429/5xx se reintenta con
  `ERROR_CODE_IO_BAD_HTTP_STATUS`, lo demás no sale y pasa a la siguiente). Si YouTube pide
  comprobar que no es un robot (`ERROR_YOUTUBE_PIDE_COMPROBAR`), se queda y avisa. Si al renovar
  la dirección cambia el archivo (otro formato o tamaño), no sigue leyendo: revolvería el audio.
- **Con datos móviles** (`reglas/EnLinea.kt`, `youtube/Red.kt`): en *Ajustes → Internet*,
  «Escuchar en línea con datos móviles», prendido de entrada (`en_linea_con_datos`). La primera
  vez con datos, tocar una de «En internet» pregunta antes, con cuánto gasta (`aviso_de_datos`).
  Apagado y con datos, Buscar no la pone a sonar y avisa. `FuenteDeYouTube` revisa la red antes
  de cada pedido y lanza `SoloConWifi` (error `ERROR_SOLO_CON_WIFI`): no se reintenta, no salta
  a la siguiente, se queda parado donde alcanzó a cargar y la pantalla avisa con «Ajustes». Con
  Wi-Fi, ▶ sigue (y si la siguiente se intentó cargar con datos pero al tocarle ya hay Wi-Fi, sigue
  sola). Sin ninguna red (el Wi-Fi se fue y Android pasa a los datos) tampoco pide nada. Si una cola
  empezó con Wi-Fi y siguió con datos sin que saliera la pregunta, se avisa una vez sin pararla.
  «Datos» es lo que Android llama red medida (también un Wi-Fi compartido desde otro celular).
- El servicio acepta canciones en línea solo de la propia Tonada, y cualquier otra dirección de
  internet que le llegue no la abre. Las en línea no cuentan como escuchadas ni tienen ♥; con
  una en línea sonando, el Wi-Fi no se duerme (`WAKE_MODE_NETWORK`). Al cerrar Tonada se
  guardan su nombre y su imagen (`cola_en_linea`), y al volver la dirección se pide de nuevo.
- Pruebas: `reglas/EnInternetTest.kt`, `reglas/EnLineaTest.kt` y
  `youtube/LecturaPorPedazosTest.kt` siempre; la búsqueda y escuchar por pedazos de verdad están
  en `YouTubeEnVivoTest` (con `TONADA_EN_VIVO=1`).

## Detalles, Eliminar y avisos

- *Detalles* en el ⋮ (`ui/HojaDeDetalles.kt`): agregada (día y hora), escuchada, duración,
  formato y kbps, tamaño, álbum, carpeta y archivo; *Ver el video* si el `.opus` tiene `PURL`
  (`importar/LectorOpus.kt` lee las etiquetas del Ogg); y «También la tienes»: las otras copias
  (`copiasDe`, con la misma regla que «Ya tienes»), de la más vieja a la más nueva.
- *Eliminar* en el ⋮ (`ui/Eliminar.kt`, `datos/Papelera.kt`): pregunta antes, copia el archivo a
  `files/papelera/<id>/` con sus datos y después borra el original. Si es de Tonada lo borra
  directo; si es de otra app, Android 11 o más nuevo muestra su ventana de permiso
  (`createDeleteRequest`), el 10 la de `RecoverableSecurityException` y del 8 al 9 hace falta el
  permiso de guardar archivos. La canción queda en la base como no encontrada, con su ♥, sus
  escuchas y sus listas. El aviso trae *Deshacer* 10 s.
- La papelera es de Tonada y no la de Android, porque la de Android dura 30 días fijos y aquí son
  7 (`DIAS_EN_PAPELERA`). Biblioteca → Listas → Eliminadas las muestra con cuánto les queda;
  *Recuperar* la escribe en `Música/Tonada` y la vuelve a unir con su fila de la base. Lo vencido
  se borra al abrir la app y en la revisión diaria. Si no hay espacio para la copia, pregunta si
  eliminarla del todo.
- Avisos (`avisos/Avisos.kt`): el permiso se pide una sola vez al abrir (Android 13 o más nuevo)
  y Ajustes → Avisos lleva a los de Android. Canales: «Bajando de YouTube» (el avance),
  «YouTube» (lo que pasó, solo si Tonada no está en pantalla) y «Versiones nuevas».

## El logo, la entrada y el aviso de versión nueva

- El logo plano vive en `ui/Logo.kt` como caminos en una cuadrícula de 1024 (calcados del diseño)
  y se pinta de un solo color: el que eligieron en Ajustes. El mismo dibujo está en
  `res/drawable/logo_inicio.xml` (en blanco, para la pantalla con que abre Android) y en
  `res/drawable/logo_icono.xml` (en negro, el ícono del celular, sobre el fondo blanco de
  `mipmap-anydpi-v26/ic_launcher.xml`); si cambia el diseño, se cambian los tres.
- Al abrir: Android 12 o más nuevo pone su pantalla con el logo blanco (`values-v31/temas.xml`) y
  la de 8 a 11 lo tiene de fondo de la ventana (`drawable/fondo_inicio.xml`). Encima, `Entrada`
  sigue con el mismo logo en el mismo lugar, lo pinta del color elegido mientras las ondas y el
  sol laten, y se va cuando la música está lista (a los 2,5 s pase lo que pase). Al girar la
  pantalla no se repite. Espera a que la pantalla vaya fluida antes de animar, para no saltar.
- En «Tonada (prueba)» la entrada dura unos 4 s porque esa versión no está optimizada; la firmada
  (R8) tarda ≈1,1 s desde que se toca el ícono, sin cuadros perdidos (medido en el TECNO).
- Versión nueva: al abrir la app (a los 3 s) y una vez al día (`actualizar/RevisorDiario.kt`, un
  JobScheduler con red), `datos/Versiones.kt` pide `api.github.com/repos/Camilo13/tonada/releases`
  (sin nada del celular) y `reglas/Actualizacion.kt` elige la `vX.Y` más nueva que la instalada
  (de la 2.0 en adelante: las v1.x son la TWA). Con Wi-Fi, `actualizar/Actualizador.kt` baja su
  `Tonada.apk` a `cache/versiones` y revisa que sea el mismo paquete, con un `versionCode` mayor y
  la misma firma; entonces avisa «Tonada X está lista» con *Instalar*, que abre el instalador de
  Android (FileProvider). Si se corta, sigue donde iba (Range): HiOS congela las apps en segundo
  plano a los pocos segundos, así que a veces termina al abrir Tonada. Sin Wi-Fi el aviso trae
  *Descargar*, que abre en el navegador; solo se aceptan enlaces https de las Releases de este
  repositorio. Una APK que no sirve no se vuelve a bajar. Sin internet no pasa nada. Fuera de eso, internet (permiso INTERNET) solo se
  usa para buscar y bajar de YouTube lo que le compartes o buscas en Buscar (arriba); nada del
  celular sale.

| Carpeta | Qué tiene |
| --- | --- |
| `../compartido` | Lo que servirá también en PC y iPhone (ver [ARQUITECTURA.md](../ARQUITECTURA.md)): las reglas (`reglas/`: modos, orden, textos, enlaces, avisos) y la biblioteca con su base (`datos/`), en Kotlin y con pruebas. |
| `…/datos` | La base (Room), la lectura de MediaStore, las consultas de la biblioteca, dónde iba y si hay versión nueva. |
| `…/reproductor` | El servicio que suena aunque se cierre la pantalla (Media3), sus botones y el conteo. |
| `…/importar` | Lo que llega por Compartir y Abrir con: revisarlo, guardarlo en Música/Tonada y avisar. |
| `…/youtube` | Preguntarle a YouTube por un video (NewPipeExtractor), bajar su audio y la notificación mientras baja. |
| `…/avisos` | Las notificaciones: sus canales, el permiso y los botones (*Escuchar*, *Bajarla igual*, *Instalar*). |
| `…/actualizar` | Revisar una vez al día, bajar la versión nueva con Wi-Fi y abrir el instalador. |
| `…/ui` | Las pantallas (Compose + Navigation 3), las carátulas, los íconos y los colores. |
| `../compartido/schemas` | El esquema de cada versión de la base, para revisar y probar sus migraciones. |
| `herramientas` | El script que mide si aguanta. |

## Compilar e instalar por cable

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :app:assembleDebug :compartido:jvmTest :app:testDebugUnitTest
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

La versión de prueba se llama «Tonada (prueba)» y es otro paquete
(`io.github.camilo13.tonada.nativa.debug`): convive con «Tonada», la firmada de GitHub
(`io.github.camilo13.tonada`).

## Medir si aguanta

```bash
android/herramientas/medir-aguante.sh empezar
```

Desconecta el cable, pon música, apaga la pantalla y deja pasar el tiempo. Al volver:

```bash
android/herramientas/medir-aguante.sh terminar
```

El CSV queda en `herramientas/mediciones/` (no se sube a git) y el resumen dice cuánto tiempo
sonó de verdad y si Android cerró la app.

## Versión firmada

El workflow `../.github/workflows/apk.yml` la prueba, la compila y la firma con la llave de
siempre al subir una etiqueta `vX.Y` (`git tag v2.1 && git push --tags`), y la publica en
Releases como `Tonada.apk`, la última versión. El número de la etiqueta es el que ve la gente y
el que compara el aviso de versión nueva; el `versionCode` es 10000 + el número de corrida.
Usa el nombre de paquete de la Tonada vieja (la TWA, v1.2 a v1.4) y la misma llave, así que se
instala encima de ella como una actualización; el ícono se llama `.LauncherActivity`, como el
de la TWA, para que el acceso de la pantalla de inicio siga funcionando. La llave y su clave
solo existen como secretos de GitHub: nunca en este proyecto.
