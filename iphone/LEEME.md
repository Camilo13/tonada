# Tonada para iPhone

La misma música y las mismas pantallas del celular Android, sin internet. Es una app de verdad, no una
página: la música queda guardada en el iPhone. Necesita iOS 15 o más nuevo (del iPhone 6s en adelante).

## Qué hace

- **Suena con la pantalla apagada**, con los botones en la pantalla bloqueada, el Centro de control y los
  audífonos. Si entra una llamada, se calla y sigue al colgar; si se quitan los audífonos, se pausa.
- **Trae sola la música de tus otros aparatos** al entrar con tu cuenta de Google, con tus ♥ y tus listas.
  La primera vez conviene dejar Tonada abierta mientras baja: el iPhone detiene las descargas de una app que
  no está a la vista ni sonando, y siguen al volver a ella.
- **Recibe audios** de la app Archivos y de otras apps, con «Compartir». La carpeta de Tonada se ve en
  Archivos → En mi iPhone → Tonada: lo que se ponga ahí, aparece.
- Biblioteca, listas, Me gusta, buscar, cola, aleatorio, repetir, temporizador, papelera de 7 días y los
  colores de siempre.

**Buscar y bajar de YouTube y Spotify todavía no está.** La librería que usa Tonada para eso está hecha en
Java y el iPhone no tiene Java. Lo que se baje en el celular o en el computador llega aquí con la cuenta.

## Instalarla

Apple solo deja instalar apps de su tienda, y publicar en ella cuesta 99 dólares al año. Hay un camino
gratis, para uno mismo: firmarla con el propio Apple ID. Con él, **la firma dura 7 días**: SideStore la
renueva desde el mismo iPhone, y si se pasa el plazo, Tonada no abre hasta renovarla (la música no se
pierde). El Apple ID gratis también tiene un tope de tres apps así, contando a SideStore.

Se hace una vez, con el iPhone conectado al computador por el cable:

1. **Bajar la app** que armó GitHub: en [Actions → iPhone](https://github.com/Camilo13/tonada/actions/workflows/iphone.yml),
   abrir la última en verde y bajar `Tonada-iPhone`. Adentro del `.zip` está `Tonada.ipa`.
2. **Ponerle la clave de la cuenta.** GitHub la arma sin ella, porque ese archivo lo puede bajar
   cualquiera. Con `local.properties` como lo explica [CUENTA.md](../CUENTA.md):

   ```bash
   python3 iphone/preparar-ipa.py ~/Descargas/Tonada.ipa ~/Descargas/Tonada-lista.ipa
   ```

   Sin este paso Tonada funciona igual, pero no deja entrar con una cuenta. La que sale no se publica.
3. **Instalar SideStore** con [iloader](https://github.com/nab138/iloader), que tiene versión para Linux y para
   Windows. En Linux necesita `usbmuxd`; en Windows, iTunes. Pide el Apple ID: conviene usar uno
   aparte y no el de siempre.
4. En el iPhone: Ajustes → General → **VPN y gestión de dispositivos** → confiar en el Apple ID, y Ajustes →
   Privacidad y seguridad → **Modo de desarrollador**, que lo reinicia.
5. Instalar **LocalDevVPN** de la App Store y prenderla: SideStore la necesita para instalar y renovar.
6. Pasar `Tonada-lista.ipa` al iPhone (por cable, Drive o correo) y abrirla con SideStore.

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
| `…/ui/` | Las pantallas. Las piezas son las mismas de Android, en `compartido/…/ui` |
| `src/iosMain/…/audio/SonidoDeIphone.kt` | El sonido, con `AVAudioPlayer` |
| `…/cuenta/` | Lo que pide la cuenta: la conexión, el llavero, Safari y saber si hay Wi-Fi |
| `…/sistema/` | La pantalla bloqueada, los audífonos, las llamadas y elegir audios en Archivos |
| `…/Principal.kt` | Por donde entra la app de Xcode |
| `Tonada/`, `Tonada.xcodeproj` | La app de Xcode: el ícono, los permisos y abrir la ventana (lo único en Swift) |
| `TonadaPruebas/` | Usa la app en el simulador y le toma fotos |

**Los lugares.** La música, en Documentos, que es lo que se ve en Archivos. La base, los ajustes y la
papelera, en Application Support. Los CAF y lo que va bajando, en Caches: el iPhone los puede borrar. Las
direcciones son siempre relativas, porque el iPhone le cambia la carpeta a la app cada vez que se instala.

**Google abre dentro de Tonada, en Safari.** Así la app sigue despierta para recibir la respuesta en
`127.0.0.1`: si se abriera aparte, el iPhone la dormiría.

## Probarla

Aquí, sin Mac: la música, la papelera, la cola y todas las pantallas. Quedan dibujadas en
`iphone/build/capturas`.

```bash
JAVA_HOME=~/.local/share/jdk/21 ANDROID_HOME=~/Android/Sdk ./gradlew :iphone:jvmTest :iphone:compileKotlinIosArm64
```

Lo de Apple lo prueba GitHub en un Mac suyo, con cada cambio (`.github/workflows/iphone.yml`): los sonidos,
el llavero y la conexión en el simulador, y la app entera, con fotos en `fotos-del-iphone`.

Con un Mac: abrir `iphone/Tonada.xcodeproj` y darle a ▶.
