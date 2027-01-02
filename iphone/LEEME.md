# Tonada para iPhone

La misma música y las mismas pantallas del celular Android. Es una app de verdad, no una página: la
música queda guardada en el iPhone y suena sin internet. Necesita iOS 15 o más nuevo (del iPhone 6s en adelante).

## Qué hace

- **Suena con la pantalla apagada**, con los botones en la pantalla bloqueada, el Centro de control y los
  audífonos. Si entra una llamada, se calla y sigue al colgar; si se quitan los audífonos, se pausa.
- **Trae sola la música de tus otros aparatos** al entrar con tu cuenta de Google, con tus ♥ y tus listas.
  La primera vez conviene dejar Tonada abierta mientras baja: el iPhone detiene las descargas de una app que
  no está a la vista ni sonando, y siguen al volver a ella.
- **Recibe enlaces con «Compartir»**, desde YouTube, Spotify o Safari: se abren en Buscar, como si se pegaran. Si
  el iPhone no deja abrir Tonada desde ahí, el enlace queda copiado y lo dice.
- **Recibe audios** de la app Archivos y de otras apps, con «Abrir en» o «Compartir». La carpeta de Tonada se ve en
  Archivos → En mi iPhone → Tonada: lo que se ponga ahí, aparece.
- Biblioteca, listas, Me gusta, buscar, cola, aleatorio, repetir, temporizador, papelera de 7 días y los
  colores de siempre.

- **Busca en YouTube**, para oír una canción antes y guardarla con ⬇. También se puede pegar en Buscar un
  enlace de YouTube o de Spotify: una canción, un álbum o una lista, que suena entera o se guarda como lista.
  Con datos móviles avisa cuánto gasta, y en Ajustes se puede dejar solo para el Wi-Fi.
- **El Inicio con internet** arma mezclas con lo que más se escucha, muestra canciones que no se tienen y trae
  Explorar: géneros, momentos, artistas y Sorpréndeme. Se renueva con Wi-Fi cada 12 horas, o bajando el dedo, y se
  apaga en Ajustes.
- Lo que se guarda queda en `.m4a`. Si se sale de Tonada mientras baja, el iPhone le da cerca de medio minuto
  para terminar, o todo el que haga falta si hay música sonando. Lo que falte sigue al volver.

## Instalarla

Apple solo deja instalar apps de su tienda, y publicar en ella cuesta 99 dólares al año. Hay un camino
gratis, para uno mismo: firmarla con el propio Apple ID. Con él, **la firma dura 7 días**: SideStore la
renueva desde el mismo iPhone, y si se pasa el plazo, Tonada no abre hasta renovarla (la música no se
pierde). El Apple ID gratis también tiene un tope de tres apps así, contando a SideStore.

Se hace una vez, con el iPhone conectado al computador por el cable:

1. **Bajar la app** de la [última versión](https://github.com/Camilo13/tonada/releases/latest): es
   `Tonada-iPhone.ipa`. Desde la 3.2 trae la cuenta de Google.
2. **Instalar SideStore** con [iloader](https://github.com/nab138/iloader), que tiene versión para Linux y para
   Windows. En Linux necesita `usbmuxd`; en Windows, iTunes. Pide el Apple ID: conviene usar uno
   aparte y no el de siempre.
3. En el iPhone: Ajustes → General → **VPN y gestión de dispositivos** → confiar en el Apple ID, y Ajustes →
   Privacidad y seguridad → **Modo de desarrollador**, que lo reinicia.
4. Instalar **LocalDevVPN** de la App Store y prenderla: SideStore la necesita para instalar y renovar.
5. Pasar `Tonada-iPhone.ipa` al iPhone, por cable, Drive o correo, y abrirla con SideStore. Si pregunta por las
   extensiones («App Extensions»), hay que **conservarlas** («Keep»): es lo que pone a Tonada en «Compartir». Sin
   eso, todo lo demás funciona igual y los enlaces se pegan en Buscar.
6. En Tonada, **Ajustes → Entrar con Google**, para traer la música de los otros aparatos. Es opcional.

**Cada semana:** abrir SideStore con LocalDevVPN prendida y tocar los días que le quedan a Tonada. Si se
deja prendida, también lo intenta sola con Wi-Fi.

## Cómo está hecha

Todo está en Kotlin, con las pantallas en Compose. Lo que se pudo poner en `commonMain` está ahí, porque
eso se prueba y se dibuja en cualquier computador, sin un Mac.

| Pieza | Qué hace |
| --- | --- |
| `src/commonMain/…/TonadaIphone.kt` | Arma la app. `DeApple` es todo lo que hay que pedirle al iPhone |
| `…/Carpeta.kt`, `Papelera.kt`, `DeAfuera.kt` | La música en Documentos, lo eliminado y lo que mandan otras apps |
| `…/audio/OpusEnCaf.kt` | Pasa un `.opus` a CAF, el envase de Apple, sin volver a codificarlo: para los iPhone que no lo abran tal cual |
| `…/audio/Etiquetas.kt` | El título, el artista y la carátula de un `.opus` |
| `…/internet/` | YouTube y Spotify sin Java: buscar, leer, traer mezclas, oír y guardar |
| `…/ui/` | Las pantallas. Las piezas son las mismas de Android, en `compartido/…/ui` |
| `src/iosMain/…/audio/SonidoDeIphone.kt` | El sonido: con `AVAudioPlayer` lo guardado y con `AVPlayer` lo de internet |
| `…/cuenta/` | Lo que pide la cuenta: la conexión, el llavero, Safari y saber si hay Wi-Fi |
| `…/sistema/` | La pantalla bloqueada, los audífonos, las llamadas, elegir audios en Archivos y terminar de guardar al salir |
| `…/Principal.kt` | Por donde entra la app de Xcode |
| `Tonada/`, `Tonada.xcodeproj` | La app de Xcode: el ícono, los permisos y abrir la ventana |
| `TonadaCompartir/` | Lo que sale en «Compartir» de otras apps. Para Apple es otro programa, y le pasa el enlace a Tonada con `tonada://` |
| `TonadaPruebas/` | Usa la app en el simulador y le toma fotos |

**Los lugares.** La música, en Documentos, que es lo que se ve en Archivos. La base, los ajustes y la
papelera, en Application Support. Los CAF y lo que va bajando, en Caches: el iPhone los puede borrar. Las
direcciones son siempre relativas, porque el iPhone le cambia la carpeta a la app cada vez que se instala.

**YouTube, sin Java.** La librería que lo lee en Android y en el computador está hecha en Java, así que aquí lo
hace Tonada (`internet/YouTube.kt`): pregunta como los lentes de Apple y recibe el audio en HLS, pedazos de AAC
que `AVPlayer` suena tal cual y que `GuardarEnIphone.kt` pone en un `.m4a` sin volver a codificar. Esas
direcciones sirven unas horas y solo en la red donde se pidieron: al salir del Wi-Fi se pide otra y sigue donde
iba. Se leen pocas seguidas, igual que en los otros aparatos, para que YouTube no pida comprobar.

**«Compartir» va sin un lugar en común con la app.** Apple tiene uno para eso (App Groups), pero depende de la
firma, y esta la pone SideStore. Por eso el enlace viaja en la dirección, `tonada://enlace?texto=…`. Cualquier app
puede abrirla: Tonada solo acepta enlaces de YouTube y de Spotify, y los muestra en Buscar sin ponerlos a sonar.

**Google abre dentro de Tonada, en Safari.** Así la app sigue despierta para recibir la respuesta en
`127.0.0.1`: si se abriera aparte, el iPhone la dormiría.

## Probarla

Aquí, sin Mac: la música, la papelera, la cola y todas las pantallas. Quedan dibujadas en
`iphone/build/capturas`.

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :iphone:jvmTest :iphone:compileKotlinIosArm64
```

Lo de Apple lo prueba GitHub en un Mac suyo, con cada cambio (`.github/workflows/iphone.yml`): los sonidos,
el llavero y la conexión en el simulador, y la app entera, con fotos en `fotos-del-iphone`. Con YouTube de
verdad, solo cuando se pide, porque a quien pregunta mucho le pide comprobar que no es un robot:

```bash
gh workflow run iphone.yml --ref <rama> -f en_vivo=true
```

Con un Mac: abrir `iphone/Tonada.xcodeproj` y darle a ▶.
