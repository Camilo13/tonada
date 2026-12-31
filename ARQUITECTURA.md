# Arquitectura de Tonada

Cómo está armada Tonada para funcionar en Android, PC (Linux y Windows) y iPhone, y las reglas para
que siga siendo fácil de cambiar. Cómo funciona por dentro cada parte de la app de Android está en
[android/LEEME.md](android/LEEME.md), y la cuenta, en [CUENTA.md](CUENTA.md).

## La idea

Tonada se escribe una sola vez, y cada aparato le pone solo lo que es distinto en él.

| Carpeta | Qué lleva | Estado |
| --- | --- | --- |
| `compartido/` | Lo que es igual en todos: reglas, biblioteca, cuenta, sincronización y pantallas | Las reglas, la biblioteca, la cuenta, lo de internet, la cola, los colores y los íconos |
| `android/` | Lo propio de Android: Media3, MediaStore, permisos, avisos | La app de hoy |
| `pc/` | Lo propio de Linux y Windows: la ventana, el sonido y leer una carpeta | Suena sin internet, y busca, oye y guarda de YouTube y Spotify; se explica en [pc/LEEME.md](pc/LEEME.md) |
| `iphone/` | Lo propio del iPhone | Por hacer |

`compartido/` no conoce a las demás. Cuando necesita algo que cada aparato hace a su manera, define un
contrato (una `interface`) y el aparato lo cumple. Los que se ven venir:

| Contrato | Para qué | Quién lo cumple |
| --- | --- | --- |
| Almacén (`Almacen`) | Subir, bajar y quitar canciones de la cuenta | Google Drive (`GoogleDrive`); un servidor propio después |
| Lo del aparato para la cuenta (`ArchivosDelAparato`, `Caja`, `Puerta`) | Dónde quedan los archivos, dónde se guarda la llave y cómo se abre el navegador | `CuentaEnAndroid.kt` y `CuentaEnPc.kt` |
| Reproductor | Sonar, pausar, adelantar | Media3 en Android; FFmpeg en PC (`Motor`); por elegir en iPhone |
| Música del aparato (`MusicaDelAparato`) | Encontrar los audios que hay | MediaStore en Android; una carpeta en PC |
| Dónde guardar lo de internet (`DondeGuardar`) | Sacar el audio del video, armar la carátula y dejar el archivo en la música | `GuardarEnAndroid` (lo de Android) y `GuardarEnPc` (FFmpeg) |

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
   nadie más las lea: cifradas en Android; en el PC, en un archivo solo del usuario.
7. **Las pantallas dibujan y avisan qué se tocó.** Lo que se decide va en piezas aparte, con pruebas.
8. **Un contrato solo donde hay dos versiones de verdad.** Una clase sola no necesita `interface`.
9. **Las dependencias se arman en un solo lugar**, a mano (`TonadaApp` en Android, `TonadaPc` en PC).

## Cómo se pasa lo que ya hay

De a poco, y sin que cambie nada en el celular: se mueve una pieza con sus pruebas, conservando su
paquete, y la app la sigue usando igual. Cada tanda es una rama hacia `develop`.

1. **Las reglas**, con sus pruebas. Hecho. Lo poco que cada aparato hace distinto está en
   `Plataforma.kt`: quitar tildes y ordenar en español.
2. **La biblioteca** y su base de datos, con la canción separada de su archivo. Hecho.
3. **Lo de internet** (YouTube y Spotify), en `jvmComunMain`: usa Java, así que sirve igual en
   Android y en PC. Hecho: buscar, leer los enlaces, cuidarse de la comprobación de robot de YouTube
   (`Guardia`) y guardar (`DesdeYouTube`). Falta el Inicio con internet, que sigue solo en Android.
4. **Las pantallas**. Ya están los colores, los íconos y el logo. El celular y el computador tienen
   cada uno las suyas, porque se usan distinto; las del iPhone saldrán de las de Android.

La app de PC ya suena sin internet, ya tiene YouTube y Spotify, y la cuenta con Google Drive está en
Android y en PC. Siguen la app del iPhone y el servidor propio.

## Pruebas

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :compartido:jvmTest :app:testDebugUnitTest :pc:test
```

Lo compartido se prueba en `compartido/src/commonTest` con `kotlin.test`. GitHub corre todo en cada
pull request (`.github/workflows/pruebas.yml`), también en el simulador del iPhone, en un Mac suyo.

## Las carpetas de `compartido/src`

| Carpeta | Dónde corre |
| --- | --- |
| `commonMain` | En todos. Sin Android ni Java |
| `jvmComunMain` | En Android y en PC, que sí tienen Java |
| `iosMain` | Solo en el iPhone |
