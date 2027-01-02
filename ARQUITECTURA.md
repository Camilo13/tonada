# Arquitectura de Tonada

Cómo está armada Tonada para funcionar en Android, PC (Linux y Windows) y iPhone, y las reglas para
que siga siendo fácil de cambiar. Cómo funciona por dentro cada parte de la app de Android está en
[android/LEEME.md](android/LEEME.md), y la cuenta, en [CUENTA.md](CUENTA.md).

## La idea

Tonada se escribe una sola vez, y cada aparato le pone solo lo que es distinto en él.

| Carpeta | Qué lleva | Estado |
| --- | --- | --- |
| `compartido/` | Lo que es igual en todos: reglas, biblioteca, cuenta, sincronización y pantallas | Las reglas, la biblioteca, la cuenta, lo de internet, la cola, el reproductor del PC y del iPhone, y las piezas de las pantallas |
| `android/` | Lo propio de Android: Media3, MediaStore, permisos, avisos | La app de hoy |
| `pc/` | Lo propio de Linux y Windows: la ventana, el sonido y leer una carpeta | Suena sin internet, y busca, oye y guarda de YouTube y Spotify; se explica en [pc/LEEME.md](pc/LEEME.md) |
| `iphone/` | Lo propio del iPhone: su sonido, sus archivos, la pantalla bloqueada y la app de Xcode | Suena sin internet, tiene cuenta, y busca, oye y guarda de YouTube y Spotify; faltan las mezclas y Explorar. Se explica en [iphone/LEEME.md](iphone/LEEME.md) |

`compartido/` no conoce a las demás. Cuando necesita algo que cada aparato hace a su manera, define un
contrato (una `interface`) y el aparato lo cumple. Los que se ven venir:

| Contrato | Para qué | Quién lo cumple |
| --- | --- | --- |
| Almacén (`Almacen`) | Subir, bajar y quitar canciones de la cuenta | Google Drive (`GoogleDrive`); un servidor propio después |
| Lo del aparato para la cuenta (`ArchivosDelAparato`, `Caja`, `Puerta`) | Dónde quedan los archivos, dónde se guarda la llave y cómo se abre el navegador | `CuentaEnAndroid.kt`, `CuentaEnPc.kt` y, en el iPhone, `Carpeta`, `Llavero` y `PuertaDeIphone` |
| Hacer sonar (`Sonido`) | Abrir, pausar, adelantar. La cola y lo demás están en `Reproductor`, compartido | FFmpeg en PC (`SonidoDePc`), y AVAudioPlayer y AVPlayer en iPhone (`SonidoDeIphone`). Android usa Media3, que ya trae su cola |
| Música del aparato (`MusicaDelAparato`) | Encontrar los audios que hay | MediaStore en Android; una carpeta en PC y en iPhone |
| Guardar lo de internet (`GuardarDeInternet`) | Sacar el audio del video, armar la carátula y dejar el archivo en la música | `DesdeYouTube` con `GuardarEnAndroid` o `GuardarEnPc` (FFmpeg), y `GuardarEnIphone` |

Se escriben cuando haga falta el primero, no antes.

## Las reglas

1. **`compartido/src/commonMain` no usa nada de Android ni de Java.** Lo revisa el compilador:
   también se compila para iPhone, que no tiene ninguno de los dos.
2. **La canción y su archivo van separados.** La canción es una sola en todos los aparatos; cada uno
   sabe si la tiene descargada y dónde. En la base son dos tablas: `canciones` y `archivos`.
3. **La base de datos nunca se borra para actualizar.** Cada cambio lleva su migración, probada: ahí
   están los ♥, las listas y los conteos.
4. **Sincronizar dos veces da lo mismo que una.** Si se corta a la mitad, se repite sin duplicar.
5. **Borrar deja una marca.** Sin ella, lo que se quita de la cuenta reaparece desde otro aparato.
6. **Las claves y los permisos no van al repositorio**, y en el aparato se guardan donde
   nadie más las lea: cifradas en Android y en el llavero del iPhone; en el PC, en un archivo solo del usuario.
7. **Las pantallas dibujan y avisan qué se tocó.** Lo que se decide va en piezas aparte, con pruebas.
8. **Un contrato solo donde hay dos versiones de verdad.** Una clase sola no necesita `interface`.
9. **Las dependencias se arman en un solo lugar**, a mano (`TonadaApp` en Android, `TonadaPc` en PC, `TonadaIphone` en iPhone).

## Cómo se pasa lo que ya hay

De a poco, y sin que cambie nada en el celular: se mueve una pieza con sus pruebas, conservando su
paquete, y la app la sigue usando igual. Cada tanda es una rama hacia `develop`.

1. **Las reglas**, con sus pruebas. Hecho. Lo poco que cada aparato hace distinto está en
   `Plataforma.kt`: quitar tildes y ordenar en español.
2. **La biblioteca** y su base de datos, con la canción separada de su archivo. Hecho.
3. **Lo de internet** (YouTube y Spotify), en `jvmComunMain`: usa Java, así que sirve igual en
   Android y en PC. Hecho: buscar, leer los enlaces, cuidarse de la comprobación de robot de YouTube
   (`Guardia`) y guardar (`DesdeYouTube`). En el iPhone, que no tiene Java, leer YouTube es aparte
   (`iphone/…/internet`). Lo que no depende de Java está en `commonMain`: armar las mezclas del Inicio y
   Explorar es igual en los tres (`inicio/`), y cada lector de YouTube es un `Descubridor`.
4. **Las pantallas**. Los colores, los íconos, el logo y las piezas (filas, tarjetas, botones, hojas) son
   compartidos. Con ellos el celular y el computador arman cada uno las suyas, porque se usan distinto;
   las del iPhone siguen a las de Android.

Las de PC y iPhone ya hacen lo mismo que la de Android, y la cuenta con Google Drive está en los tres. Sigue
el servidor propio.

## Pruebas

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :compartido:jvmTest :app:testDebugUnitTest :pc:test :iphone:jvmTest
```

Lo compartido se prueba en `compartido/src/commonTest` con `kotlin.test`. GitHub corre todo en cada
pull request (`.github/workflows/pruebas.yml`), también en el simulador del iPhone, en un Mac suyo
(`.github/workflows/iphone.yml`, que además arma la app y le toma fotos).

## Las carpetas de `compartido/src`

| Carpeta | Dónde corre |
| --- | --- |
| `commonMain` | En todos. Sin Android ni Java |
| `jvmComunMain` | En Android y en PC, que sí tienen Java |
| `iosMain` | Solo en el iPhone |
