# Plan: Tonada como app nativa de Android

> **Estado:** borrador para decidir. Al final están la recomendación y las preguntas que
> tienes que responder antes de empezar.
>
> **Revisión técnica (25 dic 2026):** versiones, arquitectura y datos reales del TECNO en
> `ARQUITECTURA-APP-NATIVA.md`.
>
> **Etapa 1 hecha (25 dic 2026):** la app mínima está en `android/` (cómo probarla, en
> `android/LEEME.md`), con las respuestas sugeridas a las preguntas. En el TECNO la música
> siguió con la pantalla apagada y el proceso aguantó horas en pausa; solo la cierra deslizarla
> en Recientes (HiOS la fuerza a parar, como a cualquier app). La Etapa 0 (la copia de
> seguridad) quedó para más tarde.
>
> **Etapa 2, parte 1 hecha (25 dic 2026):** la biblioteca de verdad (base Room, Inicio, Buscar,
> Biblioteca con sus pestañas, artista, álbum, carpeta y lista, carátulas, menú de cada canción
> y conteo de escuchas), probada en el TECNO con las 360 canciones.
>
> **Etapa 2, parte 2 hecha (25 dic 2026):** el reproductor grande (carátula, fondo del color de
> la carátula, barra para adelantar, aleatorio y repetir separados como en la web, ♥, ⋮ y bajar
> el dedo para cerrar), la cola (en el orden en que van a sonar, aun en aleatorio; quitar una,
> vaciar, tocar una para que suene) y el apagado programado (15, 30, 45, 60 y 90 min bajando el
> volumen despacio, o al terminar la canción). Probado en el TECNO.
>
> **Etapa 2, parte 3 hecha (25 dic 2026):** crear, renombrar y eliminar listas, agregarles
> canciones (con buscador) y quitarlas; cambiar nombre, artista o álbum de una canción (la cola y
> la notificación se ponen al día sin cortar); Ajustes con Oscuro, Modo sol y Automático y los
> seis colores de la web (contraste revisado con pruebas), el aviso de la batería, cuánta música
> hay y Acerca. Probado en el TECNO. No se pasó «Eliminar del celular», «Empezar de cero» ni
> «Instalar»: la app nueva no es dueña de los archivos. Con esto queda completa la Etapa 2; lo
> que dice la tabla para darla por buena es usarla un par de días como reproductor principal.
> La Etapa 3 (traer tus canciones) y la copia de la Etapa 0 **no hacen falta**: decidiste el
> 25 dic 2026 que las canciones ya están en el celular, sanas, y la app nueva las lee de ahí
> (ver la sección 5).
>
> **Etapa 4 hecha (25 dic 2026):** *Compartir → Tonada* y *Abrir con → Tonada*. Lo que llega
> se guarda en `Música/Tonada` (sin pedir permiso desde Android 10), se reconoce por sus
> primeros bytes y no por el nombre, de los videos se guarda solo el sonido (MP4 → `.m4a`,
> WebM → `.opus`, sin volver a codificar) y lo que ya estaba no se copia otra vez. Los avisos
> son los de la web («Agregada a tu música: «X»» con *Escuchar*, «Listo: 2 canciones nuevas · 1
> ya la tenías…»). Lo de `Música/Tonada` entra a la biblioteca aunque dure menos de 30 s (las
> notas de voz que compartes). Probado en el TECNO con archivos de prueba, también desde
> Archivos con 4 a la vez; falta la prueba de verdad: **compartir 3 audios de WhatsApp**.
> Sigue la Etapa 5 (Música libre), si la quieres, y después la 6 (Cambio final).

> **Logo, entrada y aviso de versión nueva (26 dic 2026):** el logo plano (las ondas, la nota
> y el sol con el play) ahora es un dibujo de la app y toma el color que eliges en Ajustes:
> está en la entrada, en el permiso de música y en Ajustes → Acerca. El ícono del celular sigue
> siendo el de colores. Al abrir, Android muestra el logo blanco y la app lo pinta de tu color
> mientras las ondas laten una vez; se va cuando la música está lista (≈1,1 s desde que tocas el
> ícono, medido en el TECNO con la versión firmada). Y al abrir con internet, Tonada le pregunta
> a GitHub si hay una versión más nueva y avisa «Hay una versión nueva de Tonada (X.Y).»
> con *Descargar*. Es lo único que usa internet: no manda nada del celular.

> **Etapa 5 pospuesta (26 dic 2026):** *Música libre* queda para después; por ahora no se
> descarga música en la app. Sigue en la página web.

> **Etapa 6, cambio final (26 dic 2026):** la app se llama «Tonada» y su ícono es el logo en
> negro sobre blanco. Toma el nombre de paquete de la TWA (`io.github.camilo13.tonada`) con la
> misma llave y un `versionCode` mayor, así que **se instala encima de la Tonada vieja como una
> actualización**: un solo ícono y nada que desinstalar (ver ARQUITECTURA, «Nombres»). Vuelven
> las etiquetas `vX.Y` y el nombre `Tonada.apk`: `apk.yml` ahora construye la app de `android/`,
> y se fueron `apk-nativa.yml` y el generador de la TWA (`.github/android`). La primera es la
> **v2.0** (las v1.x eran la TWA). README y el enlace de *Ajustes* de la página ya hablan de la
> app nueva. Lo de la página vieja (listas, Me gusta) no pasa: sigue en Chrome.

## En pocas palabras

- Hoy la APK de Tonada es **la página web abierta dentro de Chrome** (una *Trusted Web
  Activity*, TWA). Funciona, pero todo depende de Chrome: el sonido, la notificación,
  *Compartir* y hasta dónde se guardan las canciones.
- Una app **nativa** (hecha directamente para Android) puede encontrar la música del celular
  sola, sonar sin Chrome, poner sus propios botones en la notificación y recibir *Compartir*
  sin pasar por el navegador.
- **Recomendación:** hacerla en **Kotlin con Jetpack Compose**, por etapas, dejando la
  Tonada actual instalada al lado hasta que la nueva se gane la confianza.
- **Primer paso, sirva o no la app nativa:** agregar a la Tonada actual un botón de
  **copia de seguridad**. Hoy no existe, y es la única puerta para sacar tus ~352 canciones
  de Chrome.

---

## Palabras que vas a ver

- **TWA (Trusted Web Activity):** una APK que abre una página web dentro de Chrome, a
  pantalla completa. Es lo que hay hoy.
- **Kotlin:** el lenguaje oficial para hacer apps de Android.
- **Jetpack Compose:** la forma moderna de dibujar pantallas en Android con Kotlin.
- **Android Studio:** el programa de Google para hacer apps de Android en el computador.
- **Gradle:** la herramienta que arma la APK a partir del código.
- **MediaStore:** el índice de música, fotos y videos que Android mantiene de todo el
  celular.
- **Media3 / ExoPlayer:** la herramienta oficial de Google para reproducir audio y video.
- **Servicio en primer plano:** una parte de la app que sigue viva con la pantalla apagada,
  siempre con su notificación a la vista.
- **Room:** la base de datos de las apps de Android (por dentro es SQLite).
- **Capacitor:** una herramienta que mete una página web dentro de una app Android y le deja
  usar funciones nativas por medio de plugins.
- **WebView:** el motor web que traen las apps por dentro. No es la app Chrome.
- **Nombre de paquete:** el «número de cédula» de una app en Android, por ejemplo
  `io.github.camilo13.tonada`. Dos apps con el mismo nombre de paquete son la misma app.

---

## 1. Cómo funciona hoy (para entender lo demás)

```
APK Tonada (TWA) ──abre──▶ Chrome ──muestra──▶ la página de camilo13.github.io/tonada
                                                  │
                                                  └─ canciones, carátulas y listas guardadas
                                                     en IndexedDB, DENTRO de los datos de Chrome
```

Esto trae cuatro consecuencias:

1. **Las canciones son copias.** Cada canción que agregas se copia dentro de Chrome; el
   archivo original sigue en el celular, así que ocupa el doble de espacio.
2. **La música vive en los datos de Chrome.** Si se borran los datos de Chrome, se borra
   la música de Tonada.
3. **El reproductor es la página.** La cola, el aleatorio y el «pasar a la siguiente» los
   lleva el código de la página (`js/reproductor.js`). Si Chrome se cierra o se congela,
   la música para.
4. **Chrome decide lo que se puede.** La notificación la dibuja Chrome, y *Compartir*
   funciona porque Chrome lo permite para esta página.

---

## 2. Lo que una app nativa resuelve y la web no

### 2.1 Encontrar la música del celular sola, sin elegir carpeta

**Hoy:** hay que tocar *Elegir canciones* o *Agregar una carpeta*. Android no deja elegir la
carpeta *Descargas* entera ni la raíz de la memoria, y cuando bajas música nueva hay que
volver a elegir la carpeta.

**Con la app nativa:** Android mantiene un índice de todos los audios del celular, llamado
**MediaStore**. Es lo que usan todos los reproductores de música. Con el permiso
**`READ_MEDIA_AUDIO`** (en el celular aparece como *Música y audio*, se pide una sola vez),
Tonada ve todas las canciones del celular: WhatsApp, Bluetooth, Snaptube, Descargas y la
tarjeta SD. Además:

- **No copia nada:** suena desde el archivo que ya tienes, así que no ocupa el doble.
- **Ve sola la música nueva** cada vez que abres la app, sin volver a elegir carpetas.
- Título, artista, álbum y duración ya vienen en MediaStore. La carátula se lee del archivo
  con `MediaMetadataRetriever`.

**Ojo con tres cosas:**

- **Los mixes guardados como video (MP4)** están en el índice de *videos*, no en el de audio.
  Para que aparezcan solos hace falta también el permiso de videos (`READ_MEDIA_VIDEO`, que
  aparece como *Fotos y videos*); si no, esos se agregan a mano. *(Pregunta 4.)*
- **Las notas de voz y los audios cortos de WhatsApp** también son «audio». Se pueden dejar
  por fuera con el filtro de Android que separa la música (`IS_MUSIC`) y una duración mínima
  (por ejemplo, más de 1 minuto). Las carpetas que tienen un archivo `.nomedia` no aparecen
  en el índice.
- **Si borras el archivo original** desde otra app, la canción desaparece de Tonada. Así
  funcionan todos los reproductores. Las canciones que solo existen dentro de Tonada
  (*Música libre* y las que te compartieron) se guardan como archivos normales en la carpeta
  **`Música/Tonada`** (ver 2.5).

### 2.2 Sonar sin depender de Chrome

**Hoy:** el sonido sale de Chrome. Si el ahorro de batería de HiOS (el sistema de los TECNO)
cierra o congela Chrome, la música se corta o no pasa a la siguiente canción. Además, la APK
no funciona si el celular no tiene Chrome.

**Con la app nativa:**

- **Media3 / ExoPlayer**, la herramienta oficial de Google para reproducir audio, toca MP3,
  M4A, FLAC, OGG/Opus, WAV y el sonido de los MP4.
- El reproductor corre dentro de un **servicio en primer plano** (`MediaSessionService`).
  Es una parte de la app que sigue viva aunque cierres la pantalla de Tonada, siempre con su
  notificación a la vista. Así funcionan Spotify y todos los reproductores, y Android respeta
  mucho más un servicio así que una pestaña de navegador.
- **La cola, el aleatorio, repetir y el apagado programado (con la bajada suave de volumen)
  viven en el servicio**, no en una pantalla. Si Android cierra la ventana de Tonada, la
  música sigue y pasa sola a la siguiente.
- En Android 14 hay que declarar el servicio como de tipo `mediaPlayback` y pedir el permiso
  `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Ese permiso no te lo pregunta el celular: se concede
  solo. La notificación del reproductor tampoco necesita el permiso de notificaciones.
- También trae: pausa sola cuando entra una llamada o se desconectan los audífonos, y los
  botones de los audífonos Bluetooth funcionan aunque la pantalla esté apagada.

**Para ser honestos:** HiOS es de los ahorros de batería más agresivos, y ninguna app está
100 % a salvo. Para quedar tranquilos, en el celular hay que poner Tonada como *Sin
restricciones* en *Batería* y permitirle el *Inicio automático*. La app nativa puede traer
un botón que abra esa pantalla directamente. Esto se prueba en la Etapa 1, antes de invertir
más tiempo.

### 2.3 Botones propios en la notificación (Me gusta y modo)

**Hoy:** la notificación la dibuja Chrome y solo trae *anterior*, *play/pausa* y
*siguiente*. No deja agregar más.

**Con la app nativa:** Media3 deja que la app ponga sus propios botones en la notificación
(`CommandButton`, con `setMediaButtonPreferences`). Desde Android 13 caben cinco botones:
anterior, play/pausa y siguiente, más **dos propios**. Esos dos serían:

- **♥ Me gusta**, que marca o desmarca la canción que suena.
- **El botón de modo**, que pasa por *en orden → aleatorio → repetir esta*, igual que en
  el mini reproductor de hoy.

Los mismos botones salen en la pantalla de bloqueo. Hay que revisarlo en el TECNO: en la
vista pequeña de la notificación solo caben los tres primeros, y HiOS a veces dibuja su
propio panel de música.

### 2.4 Recibir «Compartir» directo

**Hoy:** *Compartir → Tonada* pasa por un camino largo. Chrome recibe el archivo, el service
worker (`sw.js`) lo deja en una bandeja (`entrantes`) y después la página lo procesa. Por eso
hoy hay avisos especiales y un diagnóstico para cuando «no llegó nada». Además, Android solo
acepta tipos de archivo bien escritos, y algunas apps mandan tipos raros.

**Con la app nativa:** Tonada se anota en Android como app que recibe audio y video
(`ACTION_SEND` y `ACTION_SEND_MULTIPLE`). El archivo llega directo a Tonada: la app lo
guarda en `Música/Tonada` y muestra «Guardé 3 canciones». De paso puede aparecer en
**«Abrir con → Tonada»** desde el administrador de archivos (`ACTION_VIEW`), y aceptar
archivos con tipo raro revisando qué traen por dentro.

### 2.5 Lo que viene de regalo

- **No necesita Chrome** en el celular.
- **La música queda a salvo.** Las canciones propias de Tonada son archivos normales en
  `Música/Tonada`: borrar los datos de Chrome no las toca, **desinstalar la app tampoco las
  borra**, y se pueden copiar al computador por cable. Esto quita la advertencia más grave
  del README de hoy.
- **Descargas de *Música libre* más firmes:** el administrador de descargas del propio
  Android (`DownloadManager`) sigue solo cuando vuelve la señal, aunque Tonada esté cerrada.
  Ya no hace falta la opción *Pantalla encendida*.

### 2.6 Lo que se pierde o cuesta más

- **Ya no se actualiza sola.** Hoy un `git push` cambia la app en un par de minutos. Con la
  nativa, cada cambio es una APK nueva que hay que instalar encima. La app puede avisar
  cuando haya una versión nueva en GitHub, si hay señal.
- **Solo Android.** La página web puede seguir existiendo para iPhone y computador
  *(pregunta 6)*.
- **Hay que rehacer las pantallas** (en el camino recomendado).

---

## 3. Qué se puede aprovechar del código actual

En el camino recomendado (Kotlin) no se copia el código tal cual, porque es otro lenguaje.
Pero **casi todas las decisiones ya están tomadas y probadas**, y eso es lo que más tiempo
ahorra: las reglas, los textos, los colores y el orden de las pantallas.

| Hoy | Qué se aprovecha en la app nativa |
| --- | --- |
| `js/db.js` (esquema IndexedDB) | Los 7 almacenes pasan a una base **Room** (SQLite, la base de datos de Android). `canciones` queda con **los mismos campos y los mismos `id`**, más uno nuevo: dónde está el archivo (`uri`). `listas` queda igual (su orden de canciones va en una tabla aparte) y `ajustes` también. `audios` y `caratulas` desaparecen porque ahora son archivos. `parciales` y `entrantes` ya no hacen falta (los reemplazan las descargas de Android y el *Compartir* directo). |
| `js/biblioteca.js` | Se traducen casi línea por línea: ordenar por título o artista, agrupar artistas y álbumes («Varios artistas»), favoritas, recientes, más escuchadas, búsqueda sin tildes y la regla de repetidas (mismo tamaño, título y artista). |
| `js/reproductor.js` | Se traducen sus reglas: el botón de 3 modos, «anterior» que vuelve al principio si van más de 3 s, contar la reproducción a los 30 s (o a la mitad), apagado con bajada de volumen en 5 s, saltar hasta 3 canciones dañadas y guardar dónde iba. La cola, el aleatorio y repetir ya vienen hechos en Media3. |
| `js/etiquetas.js` | El lector de etiquetas MP3/M4A/FLAC/OGG **ya no hace falta**: Android las lee solo. Se conserva `desdeNombre` («01 - Diomedes Díaz - La gota fría (Video Oficial).mp3» → artista y título) para los archivos que no traen datos. |
| `js/importar.js` | La lista de tipos de archivo y la reducción de carátulas a 160 y 640 px. |
| `js/archive.js` | Casi igual: son consultas a archive.org. Se mantienen las colecciones curadas (Jamendo, Free Music Archive, netlabels), la limpieza de nombres y correos y los nombres de licencia. |
| `js/descargas.js` | Lo reemplaza el administrador de descargas de Android. Se conserva la idea de «Ahorrar datos» (bajar la versión liviana). |
| `css/app.css` | Compose no usa CSS, pero de aquí salen **los colores** (oscuro `#0f1115`, modo sol `#f4f5f7`, los 6 acentos), los tamaños y los espacios. Todo eso se vuelve el tema de la app. |
| `js/vistas.js`, `componentes.js`, `ui.js`, `app.js` | Las pantallas se rehacen en Compose, copiando **los textos en español**, el orden de las pantallas y los avisos. |
| `js/iconos.js`, `icons/` | Los íconos son trazos SVG de 24 × 24: se pasan casi directo a íconos vectoriales de Android. `logo-1024.png` se vuelve el ícono adaptable. |

---

## 4. Tres caminos, comparados

### A. Kotlin + Jetpack Compose (app nativa de verdad)

**Qué es:** Kotlin es el lenguaje oficial de Android y Jetpack Compose es su forma moderna
de dibujar pantallas. Se usa Android Studio en el computador, y GitHub Actions para
construir la APK.

- **A favor:**
  - Resuelve los cuatro problemas por completo, con las herramientas oficiales de Google.
    Hay documentación y ejemplos para exactamente esto: un reproductor con Media3.
  - **Un solo lenguaje.** No hay un puente entre dos mundos donde se esconden los errores.
  - Es lo más firme a largo plazo: menos piezas de terceros que se puedan dañar.
  - Tu computador alcanza de sobra (30 GB de RAM y `adb` ya instalado) para Android Studio
    y para probar en el celular por cable.
- **En contra:**
  - **Hay que rehacer todas las pantallas.** Es el camino más largo al principio.
  - Lenguaje y herramientas nuevas. Los errores de Gradle (el sistema que arma la APK)
    confunden al comienzo.
  - Cada cambio hay que compilarlo e instalarlo. No es como la web, donde se recarga la
    página y listo.
- **Para ti:** es el que más cuesta arrancar, pero el que menos sorpresas da después. La
  app es pequeña (unas 8 pantallas y una base de datos), y eso lo hace abarcable.

### B. Capacitor: la web actual dentro de una app, con plugins nativos

**Qué es:** Capacitor (de la empresa Ionic) mete la página de hoy dentro de una app Android,
en un *WebView* (el motor web de Android, que no es la app Chrome). Lo que la web no puede
hacer se hace con **plugins** escritos en Kotlin o Java.

- **A favor:**
  - **Se reutiliza casi toda la interfaz:** HTML, CSS y pantallas.
  - Ya no necesita la app Chrome.
- **En contra:**
  - **La parte difícil hay que hacerla nativa de todas formas.** El servicio de
    reproducción, MediaStore, los botones de la notificación y *Compartir* son justo lo que
    la web no puede. Para eso habría que buscar plugins de terceros (de calidad dispareja,
    a veces abandonados, y ninguno hace exactamente «Me gusta» y «modo» en la notificación)
    o escribirlos en Kotlin.
  - **El `<audio>` de la página no sirve en segundo plano.** Android 14 congela las apps que
    no tienen un servicio en primer plano, así que habría que pasar el reproductor a nativo.
    `reproductor.js` se reescribe para mandarle órdenes, y la cola tiene que vivir del lado
    nativo, porque si no vuelve el problema de «no pasa a la siguiente».
  - **Dos lenguajes y un puente** entre ellos (JavaScript ↔ Kotlin). Los errores del puente
    son los más difíciles de encontrar para alguien que no es experto.
  - Tampoco puede leer la base de hoy: el WebView es otro «sitio» distinto de Chrome. La
    migración de la sección 5 se necesita igual. Además, guardar 2–3 GB de audio en un
    IndexedDB tampoco conviene, así que los archivos irían del lado nativo.
  - Rompe la regla de «sin librerías»: npm, Capacitor y sus plugins, que cambian de versión
    cada año.
- **Para ti:** parece más corto, pero ahorra la parte fácil (las pantallas) y deja la difícil
  para hacerla en dos mundos a la vez. *(Hay una variante sin Capacitor: una app Kotlin
  propia con un WebView y un puente hecho a mano. Tiene las mismas ventajas y problemas.)*

### C. Seguir con la TWA (la APK de hoy)

- **A favor:**
  - **Cero trabajo nuevo**, y ya funciona.
  - Un solo código para la web y la APK, y los cambios llegan solos con GitHub Pages.
  - Sirve también en iPhone y computador.
- **En contra:**
  - **No puede resolver ninguno de los cuatro problemas.** No puede leer MediaStore, no
    tiene servicio propio, Chrome dibuja la notificación y *Compartir* depende de Chrome.
  - La música sigue dentro de los datos de Chrome y ocupa el doble.
- **Lo que sí se puede mejorar sin salir de la TWA:**
  - La **copia de seguridad** (Etapa 0).
  - Poner **Chrome** como *Sin restricciones* en la batería de HiOS, porque es Chrome el que
    no se debe cerrar.
  - Seguir usando *Proteger mi música*.

### Comparación rápida

| | A. Kotlin + Compose | B. Capacitor | C. TWA de hoy |
| --- | --- | --- | --- |
| Encuentra la música sola (MediaStore) | Sí | Con plugin o Kotlin | No |
| Suena sin Chrome y aguanta mejor a HiOS | Sí | Solo si el reproductor pasa a nativo | No |
| Botones propios en la notificación | Sí | Escribiéndolos en Kotlin | No |
| *Compartir* directo | Sí | Sí, con plugin | A través de Chrome |
| Música a salvo si se borra Chrome | Sí | Sí, si los archivos van del lado nativo | No |
| Lo que se reutiliza | Reglas, textos, colores, íconos | La interfaz casi entera | Todo |
| Lenguajes a manejar | Kotlin | JavaScript + Kotlin + puente | JavaScript |
| Piezas de terceros que se pueden dañar | Pocas (todas de Google) | Muchas | Bubblewrap |
| Esfuerzo | Grande al principio | Mediano, con la parte difícil igual | Ninguno |

---

## 5. Pasar tus ~352 canciones sin perder ninguna

> **Decidido (25 dic 2026): no se hace.** Las canciones ya están en el celular sin ningún
> daño (WhatsApp, Descargas…) y la Tonada nueva las encuentra sola, así que no hacen falta
> copias ni importar. Lo que sí se queda en la Tonada vieja y no pasa a la nueva son sus
> listas, sus favoritas, los nombres que cambiaste a mano y las veces escuchadas. Esta sección
> queda solo como referencia.

**Lo primero que hay que saber:** la base de datos de hoy vive dentro de Chrome, y **ninguna
otra app puede leerla**: ni la nativa, ni Capacitor, ni nada. La única puerta es que la
Tonada actual exporte su música. Y la regla de oro: **no se borra nada en la Tonada vieja
hasta que la nueva muestre las mismas cifras.**

### Paso 0 — Antes de exportar

- Deja terminar las descargas pendientes. Las descargas a medias no se pasan.
- Anota las cifras de hoy: cuántas canciones, cuántas listas y cuántas favoritas (la copia
  de seguridad también las mostrará).
- Revisa el espacio libre en *Ajustes → Espacio en el celular*.

### Paso 1 — Copia de seguridad en la Tonada actual (cambio pequeño en la web)

Un botón nuevo en *Ajustes → Copia de seguridad → Guardar copia* que deja en *Descargas*:

- **`tonada-copia-AAAA-MM-DD.json`, «la ficha»** (pesa menos de 1 MB). Lleva:
  - Todas las canciones con todos sus datos: `id`, título, artista, álbum, pista, duración,
    tipo, tamaño, **nombre del archivo original**, origen, fuente, página y licencia, fecha
    en que se agregó, favorita (y desde cuándo), reproducciones y última vez.
  - Las listas con su orden.
  - Los ajustes: tema, color, ahorrar datos y dónde iba la reproducción.
- **`tonada-copia-AAAA-MM-DD-parte-1.zip`, `-parte-2.zip`…, los audios con su carátula**
  (`audios/<id>-<nombre>` y `caratulas/<id>.jpg`), en paquetes de hasta 1 GB.
  - Son ZIP sin compresión, porque el audio no se comprime más. Se escriben a mano en
    JavaScript, sin librerías. Cada archivo necesita su código de control (CRC-32), así que
    la app lee cada canción una vez: toma unos minutos.
  - Cada paquete queda por debajo de 4 GB, el límite del ZIP sencillo.
  - Si el celular no aguanta paquetes de 1 GB, se bajan a 300 MB.

**Por qué ZIP:** se abre en cualquier computador, y ahí ves tus MP3 tal cual. Es una copia de
seguridad de verdad, no un formato raro que solo entiende Tonada.

**Esto vale la pena aunque nunca se haga la app nativa:** hoy, si se borran los datos de
Chrome, no hay de dónde recuperar la música. Opcionalmente se agrega también *Restaurar
copia* en la web.

**Espacio:** la copia ocupa más o menos lo mismo que tu biblioteca, pero solo por un tiempo.
Si no cabe todo, se hace por partes: exportar la parte 1, pasarla a la nueva app, borrar el
ZIP, y seguir con la parte 2.

### Paso 2 — Instalar la app nativa al lado

Con otro nombre de paquete (ver sección 6), así que **la Tonada de hoy sigue instalada y
funcionando**.

### Paso 3 — «Traer mi música de la Tonada anterior», en la app nativa

Eliges la ficha y los ZIP con el selector de archivos de Android. Para cada canción de la
ficha, la app hace esto:

1. **Busca el original en el celular** (en MediaStore): un archivo con el mismo tamaño y el
   mismo nombre. Esos dos datos ya están guardados hoy (`tamano` y `nombreArchivo`). Si lo
   encuentra, **lo enlaza sin copiar**, y así no ocupa el doble.
2. Si no lo encuentra (por ejemplo, la *Música libre*, o un original que borraste), **saca el
   audio del ZIP** y lo guarda en `Música/Tonada`.
3. **Conserva el mismo `id`.** Así las listas, las favoritas, los conteos de reproducciones y
   «dónde iba» quedan exactamente igual.
4. Pone la carátula que venía en el ZIP.

Ante la duda, la app **copia en vez de enlazar**: es más seguro gastar un poco de espacio que
enlazar el archivo equivocado. El proceso se puede repetir sin duplicar nada. Si se corta,
se vuelve a correr y sigue donde iba.

### Paso 4 — Comparar las cifras

La app nativa muestra algo como: *«352 de 352 canciones: 310 enlazadas a archivos de tu
celular y 42 guardadas en Música/Tonada. 12 listas, 57 favoritas.»* Se compara con lo anotado
en el Paso 0. Si una canción falla, aparece por su nombre. Después hay que escuchar unas
cuantas, sobre todo de *Música libre* y de las compartidas.

### Paso 5 — Convivir unas semanas

- Usa las dos apps de 2 a 4 semanas.
- **No toques *Borrar toda la música* en la vieja.**
- Copia los ZIP al computador como respaldo.
- Lo que agregues en la vieja después de exportar no está en la copia: desde ese momento
  agrega música solo en la nueva, o exporta otra vez (importar de nuevo no duplica nada).

### Paso 6 — Retirar la Tonada vieja (solo cuando estés conforme)

Desinstala la APK vieja. Si Chrome pregunta si quieres borrar los datos del sitio, la primera
vez di que **no**. Cuando ya estés seguro, puedes liberar ese espacio desde la
configuración de sitios de Chrome.

---

## 6. La APK en GitHub Actions

### Cómo es hoy

Con una etiqueta `vX.Y`, el flujo `.github/workflows/apk.yml` hace esto:

1. Bubblewrap genera un proyecto Android a partir del manifiesto web.
2. Gradle lo compila.
3. `zipalign` y `apksigner` firman la APK con los secretos `TONADA_LLAVE` y `TONADA_CLAVE`.
4. La APK se sube a *Releases* como `Tonada.apk`.

### Cómo sería con la nativa

- **El proyecto Android vive en el repo**, en una carpeta `android/` (Kotlin y Gradle). Ya no
  hace falta Bubblewrap.
- **Un flujo nuevo, `.github/workflows/apk-nativa.yml`, mientras dure la prueba:**
  1. *checkout* y Java (la versión que pida el plugin de Android, hoy la 17 o más nueva).
  2. `./gradlew assembleRelease`, que arma la APK **sin firmar**, como hoy.
  3. **El mismo paso «Firmar» de hoy, copiado sin cambios:** alias `tonada`, formato PKCS12,
     la llave se decodifica en `$RUNNER_TEMP` y se borra al terminar.
  4. Se sube como artefacto y a *Releases*.
- **La llave de firma se usa igual que hoy y con las mismas reglas:**
  - Vive solo en los secretos `TONADA_LLAVE` y `TONADA_CLAVE` (y en tu copia de
    `~/Escritorio/Tonada-firma`).
  - **Nunca** va en `build.gradle` (nada de `signingConfigs` con contraseñas), **nunca** se
    sube al repo, **nunca** se imprime en los registros (ni `echo` de la clave ni `set -x` en
    ese paso) y **nunca** se sube como artefacto.
- **Etiquetas y Releases:**
  - Durante la prueba, etiquetas `nativa-v0.1`, `nativa-v0.2`… publicadas como
    **pre-release** con el nombre `TonadaNueva.apk`. Así el enlace del README
    (`releases/latest/download/Tonada.apk`) sigue apuntando a la APK de hoy.
  - Cuando la nativa reemplace a la vieja, vuelve a las etiquetas `vX.Y` y al nombre
    `Tonada.apk`. También hay que actualizar el enlace de *Ajustes* y el README.
- **Número de versión (`versionCode`):** hoy es el número de corrida de `apk.yml`. La nativa
  usaría `10000 + número de corrida`, para quedar siempre por encima de cualquier APK vieja.
- **Nombre de paquete:** el de hoy es `io.github.camilo13.tonada`. Se recomienda que la
  nativa use otro, por ejemplo `io.github.camilo13.tonada.nativa`, para que **las dos
  convivan** durante la prueba. La firma sería la misma llave. Ese nombre no se ve en el
  celular. Lo que se ve es la etiqueta: «Tonada (nueva)» durante la prueba y «Tonada»
  después, y esa sí se puede cambiar con una actualización. *(Pregunta 3.)*
- **`/.well-known/assetlinks.json`** (en el repo `Camilo13.github.io`) solo lo necesita la
  TWA. Se deja mientras la TWA exista. La nativa no lo usa.
- **Probar rápido:** una compilación en Actions toma unos minutos. Para ir más rápido,
  Android Studio en tu computador instala la app en el celular por cable con `adb`.

---

## 7. Riesgos y cosas a vigilar

- **Verificación de desarrolladores de Google.** Google anunció que Android va a exigir que
  las apps instaladas por fuera de Play Store vengan de un desarrollador verificado. Esto
  afecta **igual a la APK de hoy y a la nativa**. Según su anuncio de marzo de 2026, habrá:
  - una **cuenta gratuita de distribución limitada** para estudiantes y aficionados (hasta
    20 dispositivos, sin documento ni pago);
  - un **«flujo avanzado»** para que un usuario pueda instalar apps no verificadas.

  Hay que revisar qué aplica en Colombia antes de empezar:
  [anuncio de Google](https://android-developers.googleblog.com/2026/03/android-developer-verification.html).
  *(Pregunta 7.)*
- **HiOS puede seguir siendo bravo.** Por eso la Etapa 1 es una prueba de aguante, antes de
  invertir en las pantallas.
- **Permisos:** *Música y audio* (obligatorio) y, si decides, *Fotos y videos* para los
  mixes en MP4. Si los niegas, la app debe seguir sirviendo con *Elegir canciones*.
- **Play Protect** seguirá diciendo «app desconocida», igual que hoy.
- **MediaStore puede cambiar el número interno de un archivo** (por ejemplo, al sacar y
  meter la tarjeta SD). Para no perder el enlace, la app guarda también la carpeta, el
  nombre y el tamaño, y vuelve a encontrar el archivo con eso.
- **Versiones de Gradle y del plugin de Android:** quedan fijas en el proyecto y se suben a
  propósito, de vez en cuando, nunca solas.

---

## 8. Recomendación

**Camino A: Kotlin + Jetpack Compose, por etapas, con la Tonada actual instalada al lado
hasta que la nueva demuestre que es mejor.**

Por qué:

- Los cuatro problemas (encontrar la música, sonar sin Chrome, botones propios y
  *Compartir*) son **problemas nativos**. La TWA no puede resolverlos, y Capacitor ahorra
  solo la parte fácil (las pantallas): la difícil habría que hacerla en Kotlin igual, y
  además con un puente entre dos lenguajes.
- La app es pequeña y sus reglas ya están decididas y probadas en el código de hoy.
- Tu computador alcanza de sobra, y la construcción y la firma en GitHub Actions ya existen
  y se reutilizan.
- La Etapa 1 es una prueba corta: si el TECNO no la deja sonar mejor que hoy, se para ahí y
  se pierde poco.

**Y pase lo que pase, la Etapa 0 primero:** la copia de seguridad en la Tonada de hoy protege
tus 352 canciones desde ya.

## 9. Orden de los pasos

Cada etapa termina en una APK que instalas y pruebas en el celular. El tamaño es a ojo.

| Etapa | Qué se hace | Tamaño | Cómo se sabe que salió bien |
| --- | --- | --- | --- |
| **0. Copia de seguridad** *(no hace falta, decidido el 25 dic 2026)* | En la Tonada web: *Guardar copia* (la ficha + ZIP por partes) y, si quieres, *Restaurar copia*. Se publica como siempre. | Pequeña | Abres los ZIP en el computador y ves tus canciones; la ficha dice 352. |
| **1. ¿Aguanta el TECNO?** | App nativa mínima, sin diseño: lista lo que encuentra MediaStore, lo toca con Media3 en el servicio en primer plano, con ♥ y modo en la notificación. Flujo `apk-nativa.yml` con la misma firma, como pre-release. | Mediana | **1 hora sonando con la pantalla apagada** sin cortarse; cambiar de canción y usar ♥ desde la notificación; audífonos Bluetooth. **Aquí decides si se sigue.** |
| **2. La biblioteca** | Base Room, canciones, artistas, álbumes, buscar, favoritas, listas, cola, botón de 3 modos, apagado programado con bajada suave, temas (oscuro, sol, automático) y los 6 colores. | Grande | Usarla un par de días como reproductor principal, con la música que encuentra sola. |
| **3. Traer tus canciones** *(no hace falta, decidido el 25 dic 2026)* | Importar la ficha y los ZIP: enlazar o copiar, mismos `id`, cifras al final. | Mediana | 352 de 352, mismas listas y mismas favoritas. |
| **4. Compartir y Abrir con** | Recibir audio y video de WhatsApp y del administrador de archivos. | Pequeña | Compartir 3 audios de WhatsApp y que lleguen los 3. |
| **5. Música libre** *(pospuesta, decidido el 26 dic 2026)* | Búsqueda en archive.org y descargas con el administrador de Android. | Mediana | Una descarga que se corta sin señal y sigue sola al volver. |
| **6. Cambio final** *(preparada el 26 dic 2026: falta publicar la v2.0)* | Convivir de 2 a 4 semanas, retirar la TWA, actualizar el README y el enlace de *Ajustes*, y volver a las etiquetas `vX.Y`. | Pequeña | Ya no abres la vieja. |

---

## 10. Lo que tienes que decidir

1. **¿Qué camino?** A. Kotlin + Compose (recomendado), B. Capacitor, o C. seguir con la TWA.
2. **¿Hago primero la copia de seguridad en la Tonada de hoy (Etapa 0)?** Se recomienda que
   sí, sea cual sea el camino. **Respondida (25 dic 2026): no hace falta**, las canciones ya
   están sanas en el celular.
3. **¿Las dos apps al tiempo durante la prueba (nombre de paquete nuevo, recomendado), o que
   la nativa reemplace a la de hoy de una vez?** Reemplazarla de una vez no deja volver atrás
   fácilmente.
4. **¿Qué cuenta como canción?**
   - ¿Pedir también el permiso de *Fotos y videos* para que los mixes en MP4 aparezcan
     solos, o agregarlos a mano?
   - ¿Dejar por fuera las notas de voz y los audios de menos de 1 minuto?
5. **¿Enlazar o copiar?** Con enlazar, si borras un archivo desde otra app, sale de Tonada.
   Es lo normal en un reproductor y no ocupa el doble (recomendado). Con copiar, Tonada
   guarda su propia copia de todo, como hoy, y ocupa el doble.
6. **¿Mantener la página web** (GitHub Pages) para iPhone y computador, o la nativa reemplaza
   todo?
7. **Verificación de Google:** cuando aplique en Colombia, ¿te registras en la cuenta
   gratuita de distribución limitada (hasta 20 celulares), o usas el «flujo avanzado» en tu
   celular?
8. **¿Solo para tu TECNO (Android 14), o también para pasársela a otros con celulares viejos
   (Android 8 en adelante)?** Por defecto sería Android 8 en adelante.
