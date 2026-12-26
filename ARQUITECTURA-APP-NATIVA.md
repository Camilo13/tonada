# Revisión técnica: cómo construir la Tonada nativa

> **Estado:** 25 de diciembre de 2026. Complementa a `PLAN-APP-NATIVA.md`: aquel dice *qué*
> y *por qué*; este dice *con qué* y *cómo*. Las versiones se revisaron hoy en el repositorio
> de Google, y los datos del celular se leyeron por cable USB, sin cambiar nada.

## En pocas palabras

- **El plan va bien encaminado y lo confirmo:** Kotlin + Jetpack Compose, por etapas, con la
  Tonada de hoy instalada al lado hasta que la nueva se gane la confianza.
- **Cuatro cambios al plan:**
  1. La **copia de seguridad (Etapa 0)** se puede hacer **por el cable**, sin programar ZIP
     en la web.
  2. **Room 3** en vez de Room 2: Google ya trata Room 2 como versión vieja.
  3. El reproductor como **`MediaLibraryService` con «reanudar»**, el mejor seguro contra HiOS.
  4. La prueba de aguante (Etapa 1) tiene que incluir **deslizar Tonada fuera de Recientes**,
     porque eso es justo lo que HiOS castiga, y medirse con cifras, comparada con la TWA de hoy.
- El computador ya tiene **JDK 21, las herramientas de Android de Google y 13 skills
  oficiales**. Para poder compilar falta un solo paso: aceptar la licencia del SDK de Android.

---

## 1. Lo que encontré en tu TECNO (por USB, solo lectura)

| Dato | Valor | Qué significa |
| --- | --- | --- |
| Celular | TECNO KJ7s, HiOS 13.6, Android 14 (API 34), MediaTek MT6789, 8 GB de RAM | Le sobra para una app nativa |
| Espacio libre | 168 GB de 229 GB | La migración no tiene problemas de espacio |
| Audios en el índice de Android (MediaStore) | 367: 365 marcados como música, **360 en `Snaptube/download`**, 3 de menos de 1 minuto | La app nativa encuentra casi toda tu música sola. Las notas de voz casi no estorban |
| Videos en el índice | 92 | Pedir el permiso de videos traería los 92, y no todos son mixes |
| Chrome | Versión 159, ya en *Sin restricciones* de batería | Ya hiciste la única mejora que la TWA permite |
| Otro reproductor instalado | Su notificación ya trae ♥ y ✕ | Prueba de que en este HiOS **los botones propios sí se ven** |
| Historial de cierres de Chrome (`exit-info`) | Varios cierres firmados por HiOS (`Hiber/syncBinder`). Al deslizar la app en Recientes (`SwipeUpClean`), HiOS cerró **todos** los procesos de Chrome | Confirma el problema 3 del plan: si HiOS cierra Chrome, la música para |
| La página de Tonada en segundo plano | No respondió ni a una lectura de su base de datos | Chrome la deja dormida mientras no está en pantalla |

---

## 2. Qué se mantiene y qué cambia del plan

**Se mantiene tal cual:** el camino A, las etapas, el nombre de paquete aparte para que
convivan, la firma en GitHub Actions (sin contraseñas en `build.gradle`), la regla de oro
(«no se borra nada en la vieja hasta que la nueva muestre las mismas cifras») y la idea de
enlazar los archivos sin copiarlos.

### 2.1 Etapa 0 por cable: más fácil y más segura

Con la depuración USB, el computador puede conectarse a la página de Tonada dentro de Chrome
(es lo mismo que usa `chrome://inspect`) y **leer la base de datos directamente**. Un script
en el computador:

- baja cada audio y cada carátula a una carpeta, por ejemplo `~/Escritorio/Tonada-copia/`,
  con su nombre original;
- escribe la ficha `tonada-copia.json` con todas las canciones, listas, favoritas, conteos y
  ajustes, con los mismos campos que propone el plan;
- al final compara las cifras: canciones, bytes, listas y favoritas.

**Comparado con el ZIP hecho en la web:** no hay que programar ZIP ni CRC-32, no ocupa
espacio doble en el celular, no hay que publicar una versión nueva de la web y la copia queda
de una vez en el computador. El script **solo lee**: no cambia nada en la Tonada vieja.
**Requisito:** Tonada abierta en pantalla mientras dura la copia, porque en segundo plano
Chrome la duerme.

La Etapa 3 importa esa misma carpeta. El botón *Guardar copia* en la web sigue siendo buena
idea para otras personas, pero ya no frena la migración.

### 2.2 Room 3

La documentación de Google ya llama a Room 2 «la versión vieja». Como el proyecto es nuevo,
se arranca directo en **Room 3** (`androidx.room3`): solo Kotlin, con KSP (el generador de
código), con corrutinas (`suspend`) y con el driver de SQLite incluido. No hay nada que
migrar, porque no existe una base Room anterior.

### 2.3 El reproductor: `MediaLibraryService` con «reanudar»

- **`MediaLibraryService`** en vez de `MediaSessionService`. Hace lo mismo y además da dos
  cosas:
  - **El carro:** Android Auto y algunos radios Bluetooth pueden recorrer tus listas.
  - **Reanudar (*playback resumption*):** si HiOS mata el servicio o el celular se reinicia,
    la tarjeta de música del panel de notificaciones puede volver a arrancar donde iba
    (`onPlaybackResumption` más `MediaButtonReceiver`). Contra HiOS es el mejor seguro que hay.
- **Los botones ♥ y modo** van con `setMediaButtonPreferences`. Desde Android 13, el sistema
  arma la notificación a partir de la sesión, y la documentación oficial pide no usar
  `MediaNotification.Provider` para eso.
- **Lo que Media3 ya trae hecho:**
  - la cola, el aleatorio y repetir;
  - «anterior vuelve al principio si van más de 3 s»: es lo que hace `seekToPrevious` por
    defecto (3000 ms);
  - pausar en una llamada (*audio focus*) y al desconectar los audífonos
    (`setHandleAudioBecomingNoisy`).
- **Lo que hay que escribir** (traducido de `js/reproductor.js`):
  - el botón de 3 modos, convertido a aleatorio y repetir;
  - el aleatorio sin fin, que vuelve a mezclar al terminar (ExoPlayer no lo hace solo);
  - contar la canción a los 30 s o a la mitad;
  - el apagado programado con la bajada de volumen;
  - saltar hasta 3 canciones dañadas (en `onPlayerError`);
  - guardar dónde iba.

### 2.4 Etapa 1: probar lo que HiOS castiga, y medirlo

Hay que agregar a la prueba de aguante:

1. **Deslizar Tonada fuera de Recientes mientras suena.** Es lo que activó `SwipeUpClean`.
   Media3 maneja ese caso (`onTaskRemoved`), pero HiOS puede matar el proceso de todos modos.
2. **El peor caso:** una hora con la pantalla apagada y con el ahorro de batería normal. Lo
   de *Sin restricciones* se prueba aparte.
3. **Medirlo por cable, no a ojo:** un script en el computador anota cada 30 s si la sesión
   sigue sonando y si la posición avanza (`dumpsys media_session`), y guarda los cierres que
   registre Android (`exit-info`).
4. **Medir primero la TWA de hoy** con el mismo script. Así se sabe con cifras si la nativa
   es mejor.

---

## 3. Tecnologías (versiones estables revisadas hoy)

| Pieza | Versión | Para qué |
| --- | --- | --- |
| Kotlin | 2.5.0 | El lenguaje. Viene integrado en el plugin de Android 9, sin plugin aparte |
| Android Gradle Plugin (AGP) | 9.5.3 | Arma la APK |
| Gradle | 9.9.4 | Queda fijo en el proyecto (`gradlew`) |
| JDK | 21 (Temurin 21.0.13) | Ya instalado |
| `compileSdk` / `targetSdk` | 37.2 / 37 (Android 17) | Compose de diciembre exige compilar con 37.1 o más: `compileSdk { version = release(37) { minorApiLevel = 2 } }`. `minSdk` 26 (ver la pregunta 8) |
| Compose BOM | 2026.12.00 (Material 3 1.5.0) | Las pantallas |
| Navigation 3 | 1.2.2 | Moverse entre pantallas |
| Lifecycle / Activity | 2.11.1 / 1.13.1 | `ViewModel` y estado que sobrevive a girar la pantalla |
| Media3 | 1.11.2 | ExoPlayer, la sesión y la barra de progreso en Compose |
| Room 3 + KSP | 3.0.3 + 2.3.16 | La base de datos |
| DataStore | 1.3.0 | Ajustes: tema, color, ahorrar datos |
| Corrutinas | 1.11.0 | Trabajo en segundo plano sin congelar la pantalla |
| `DownloadManager` (del sistema) | — | Descargas de *Música libre* que siguen solas |
| Coil | 3.7.0 | Carátulas. Es la única pieza opcional de terceros; la alternativa es `loadThumbnail` con una caché propia |

**Todo es de Google o de JetBrains** (los creadores de Kotlin), salvo Coil, que es opcional.
Se guarda la regla de «pocas piezas de terceros».

**Lo que no recomiendo, y por qué:**

- **Varios módulos de Gradle:** para unas 8 pantallas es complicarse. Un solo módulo `:app`
  con carpetas ordenadas alcanza.
- **Hilt** (inyección de dependencias): para arrancar alcanza un contenedor hecho a mano, de
  unas 30 líneas. Google lo acepta para apps sencillas. Si la app crece, pasar a Hilt es un
  cambio mecánico.
- **Flutter o React Native:** tienen el mismo problema que Capacitor. Lo difícil (MediaStore,
  el servicio, los botones de la notificación) queda en plugins de terceros, con un puente
  entre dos mundos.
- **Kotlin Multiplatform para iPhone:** solo si algún día el iPhone es una meta. Las reglas
  se escriben en Kotlin puro, así que se podrían reusar.
- **Retrofit** y demás librerías de red: para unas pocas consultas a archive.org alcanzan
  `HttpURLConnection` y `kotlinx.serialization` (de JetBrains).

---

## 4. Arquitectura

```
┌──────────────────────── App Tonada ─────────────────────────────────┐
│                                                                     │
│  PANTALLAS (Compose)                                                │
│    pantalla ──acción──▶ ViewModel ──estado (StateFlow)──▶ pantalla  │
│                            │                                        │
│                            ├──▶ CancionesRepositorio ──┬─▶ MediaStore│
│                            │                           └─▶ Room 3   │
│                            ├──▶ AjustesRepositorio ─────▶ DataStore │
│                            └──▶ MediaController ──┐                 │
│                                                   │ (Media3)        │
│  SERVICIO EN PRIMER PLANO                         ▼                 │
│    TonadaService (MediaLibraryService)                              │
│      ExoPlayer · cola · 3 modos · apagado · conteo · ♥ y modo       │
│      └─▶ usa los mismos repositorios (lee canciones, guarda ♥)      │
└─────────────────────────────────────────────────────────────────────┘
```

**Tres reglas:**

1. **La pantalla nunca toca el reproductor directamente.** Le habla al servicio por medio de
   `MediaController`. Si Android cierra la pantalla, el servicio sigue sonando. Es la
   arquitectura que recomienda Google para apps de audio.
2. **Cada dato vive en un solo lugar:**
   - los archivos y sus etiquetas, en MediaStore;
   - lo propio de Tonada (♥, conteos, listas y el `id` de la Tonada vieja), en Room;
   - los ajustes, en DataStore;
   - lo que está sonando, en el servicio, que lo guarda para poder reanudar.
3. **Las reglas van en Kotlin puro, sin Android:** ordenar, agrupar, buscar sin tildes, las
   repetidas, `desdeNombre` y los 3 modos. Así se prueban en el computador en milisegundos.

**Carpetas del proyecto** (dentro del repo, en `android/`, como dice el plan):

```
android/
  settings.gradle.kts · gradle/libs.versions.toml · gradlew
  app/src/main/kotlin/io/github/camilo13/tonada/
    TonadaApp.kt     contenedor de dependencias
    reglas/          Kotlin puro: lo de biblioteca.js, desdeNombre, los modos
    datos/           Room, MediaStore, DataStore, repositorios
    reproductor/     TonadaService, botones ♥ y modo, apagado programado
    ui/              tema (colores de app.css), componentes, una carpeta por pantalla
    importar/        Compartir, Abrir con, traer de la Tonada vieja
  app/src/test/      pruebas de las reglas
```

**Nombres:**

- `applicationId` = `io.github.camilo13.tonada`, el mismo de la TWA *(cambiado en la Etapa 6,
  26 dic 2026)*. Durante la prueba iba a ser `.nativa` para convivir, pero nunca se publicó
  una APK con ese nombre, así que nadie tenía datos ahí. Con el mismo nombre, la misma llave
  y un `versionCode` mayor, la APK nueva se instala encima de la TWA como una actualización.
  **Ya no se cambia:** cambiarlo la convertiría en otra app y se perderían sus datos.
- El código vive en el paquete `io.github.camilo13.tonada` (`namespace`).
- Las compilaciones de prueba por cable son `io.github.camilo13.tonada.nativa.debug`. Así no
  chocan con la APK firmada en GitHub.

---

## 5. La biblioteca: MediaStore + Room

**Tabla `canciones` (Room):**

- `id`: texto. Es el mismo de la Tonada vieja; las canciones nuevas reciben uno nuevo.
- `mediaStoreId`, `rutaRelativa`, `nombreArchivo` y `tamano`: con estos cuatro se vuelve a
  encontrar el archivo si Android le cambia el número interno.
- `titulo`, `artista`, `album`, `pista` y `duracion`: se copian de MediaStore. Si el archivo
  no trae datos, se usa `desdeNombre`.
- `favorita`, `favoritaEn`, `reproducciones`, `ultimaVez`, `agregada`, `origen`, la fuente y
  la licencia.

**Listas:** la tabla `listas` y una tabla aparte, `lista_canciones` (lista, posición,
canción), para guardar el orden.

**Cómo se mantiene al día:**

- Revisa MediaStore al abrir la app y, mientras está abierta, cuando Android avisa de un
  cambio (`ContentObserver`).
- En Android 11 o más nuevo revisa solo lo que cambió (`MediaStore.getGeneration`). En
  Android 8 a 10 revisa todo, que con unas 400 canciones es rápido.
- Si un archivo desaparece, la canción queda como «no encontrada», sin borrarse de una vez.
  Así no se pierden ♥ ni conteos si sacas la tarjeta SD un rato.

**Qué cuenta como canción:** música marcada por Android (`IS_MUSIC`) y de 30 s o más. Probado
con tu celular: entran 360 de 367. Quedan por fuera 2 tonos de llamada, una grabación de voz
y 4 archivos de respaldo de otro reproductor que Android confunde con audio (no tienen
duración).

**Carátulas:** se leen del archivo (`loadThumbnail` o `MediaMetadataRetriever`) y se guardan
en caché en 160 y 640 px, como hoy.

---

## 6. Cómo se trabaja

- **Compilar y probar sin Android Studio:** compilo con Gradle desde la terminal, instalo en
  el TECNO por cable (`android run`), leo los errores con `adb logcat` y reviso las pantallas
  con `android layout` y capturas. Si algún día quieres mirar el código en Android Studio,
  está en AUR, pero se instala con tu clave de administrador.
- **«Pruebas doradas» para no cambiar reglas sin querer:** antes de traducir cada regla, corro
  la función de `biblioteca.js` en Node con canciones de ejemplo y guardo lo que responde. La
  versión en Kotlin tiene que responder exactamente lo mismo.
- **Base de datos:** el esquema de Room se exporta desde el primer día
  (`room.schemaLocation`), y cada cambio de versión lleva su migración y su prueba.
- **Velocidad:** R8 (achica la APK) y *Baseline Profiles* (la app abre más rápido) desde la
  Etapa 2.

**Skills oficiales de Google instaladas** (en `~/.claude/skills/`):

| Skill | Para qué en Tonada |
| --- | --- |
| `android-cli` | Compilar, instalar, mirar pantallas y buscar en la documentación oficial |
| `testing-setup` | Montar las pruebas |
| `edge-to-edge` | Pantallas detrás de las barras del sistema (obligatorio desde Android 15) |
| `navigation-3`, `navigation-event` | Pantallas y gesto de volver con animación |
| `jetpack-compose-performance` | Listas largas sin tirones |
| `android-intent-security` | Recibir *Compartir* y *Abrir con* sin abrir huecos |
| `android-permissions-security` | Permisos de música y del servicio |
| `anr-audit-and-fix` | Que la app nunca se quede «no responde» |
| `android-profiler` | Medir batería, memoria y cierres |
| `bitmap-memory-analyzer` | Carátulas sin gastar memoria de más |
| `r8-analyzer` | APK pequeña |
| `glance-appwidget-updates-and-memory` | Un widget para la pantalla de inicio, si algún día lo quieres |

---

## 7. Lo que te sugiero responder a las 8 preguntas del plan

1. **Camino:** A, Kotlin + Compose.
2. **Etapa 0 primero:** sí, pero por cable (ver 2.1).
3. **Las dos apps al tiempo:** sí, con `.nativa`, durante la prueba. *(Al final, en la Etapa 6,
   la nueva tomó el nombre de la TWA para instalarse encima: ver arriba, «Nombres».)*
4. **Qué cuenta como canción:**
   - Sin el permiso de videos al principio: de tus 92 videos no todos son mixes. Los mixes en
     MP4 entran por *Compartir*, *Abrir con* o eligiéndolos.
   - Las notas de voz quedan por fuera con `IS_MUSIC` y el mínimo de 30 s.
5. **Enlazar.** Ojo: casi todo está en `Snaptube/download`, y si limpias esa carpeta, esas
   canciones salen de Tonada. Se puede agregar la opción *Guardar en Tonada*, que copia a
   `Música/Tonada` las que no quieras arriesgar.
6. **La web:** dejarla como está, sin funciones nuevas, mientras se prueba la nativa.
7. **Verificación de Google:** todavía no hay que decidir. Rige desde el 30 de septiembre de
   2026 en Brasil, Indonesia, Singapur y Tailandia, y llega al resto del mundo en 2027.
   Instalar por cable (`adb`) en tu propio celular sigue funcionando sin verificación.
8. **Desde qué Android:** desde Android 8 (`minSdk` 26) se puede; ninguna de las librerías
   elegidas pide más. Cuesta dos caminos de código extra: en Android 8 y 9, escribir en
   `Música/Tonada` necesita el permiso de almacenamiento, y la revisión rápida de MediaStore
   solo existe desde Android 11. Si es solo para tu TECNO y celulares recientes, desde
   Android 10 (`minSdk` 29) el código queda más simple.

---

## 8. Lo que quedó instalado hoy

Todo quedó en tu carpeta personal, sin `sudo`:

- **JDK 21:** `~/.local/share/jdk/21`.
- **SDK de Android:** `~/Android/Sdk`, con las *command-line tools* 24.0 y el `android` CLI
  1.1 (la herramienta de Google para agentes).
- **Estadísticas de uso del CLI apagadas:** `~/.androidrc` con `--no-metrics`.
- **13 skills** en `~/.claude/skills/`.

- **Licencia del SDK aceptada** (con tu permiso), y ya instalados `platform-tools` 37.0.3,
  `platforms/android-37.0`, `platforms/android-37.2` y `build-tools/37.0.0`.
- **Probado:** el proyecto de ejemplo de Google, subido a las versiones de la tabla 3, compila
  en 45 s y pasan sus pruebas. Instalado por cable en el TECNO, abrió en 2 s sin errores, y
  después se desinstaló. Gradle ya tiene en caché lo que necesita (1,1 GB en
  `~/.gradle`), así que la primera compilación de la app real no vuelve a bajar todo.
- **Play Protect revisa** cada APK que se instala por cable, y el aviso sale en el celular.
  Hay que tenerlo desbloqueado la primera vez que se instala cada app.

## 9. El orden que propongo

1. **Terminar el entorno:** la licencia y la plataforma, más un «hola mundo» instalado por
   cable para confirmar que todo funciona.
2. **Etapa 0 por cable:** copia completa al computador y cifras anotadas.
3. **Línea base:** medir una hora de la TWA de hoy con el script.
4. **Etapa 1:** la app mínima con el servicio, ♥ y modo, medida con el mismo script. Aquí se
   decide si se sigue.
