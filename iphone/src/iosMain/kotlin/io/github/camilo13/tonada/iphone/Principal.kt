package io.github.camilo13.tonada.iphone

import androidx.compose.ui.window.ComposeUIViewController
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.NativeSQLiteDriver
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.abrir
import io.github.camilo13.tonada.iphone.audio.PasadasACaf
import io.github.camilo13.tonada.iphone.audio.SonidoDeIphone
import io.github.camilo13.tonada.iphone.audio.etiquetasDeApple
import io.github.camilo13.tonada.iphone.cuenta.InternetDeIphone
import io.github.camilo13.tonada.iphone.cuenta.Llavero
import io.github.camilo13.tonada.iphone.cuenta.PuertaDeIphone
import io.github.camilo13.tonada.iphone.cuenta.RedDeIphone
import io.github.camilo13.tonada.iphone.sistema.ControlesDelSistema
import io.github.camilo13.tonada.iphone.sistema.GuardarAlSalir
import io.github.camilo13.tonada.iphone.sistema.ElegirAudios
import io.github.camilo13.tonada.iphone.ui.AppDeIphone
import io.github.camilo13.tonada.reglas.Tema
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.IOException
import okio.Path
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController

/** Por donde entra la app de Xcode: arma Tonada con lo de Apple y le pasa lo que llega de afuera. */
@OptIn(ExperimentalForeignApi::class)
object Principal {
  private val disco = FileSystem.SYSTEM
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val lugares = Lugares(musica = carpetaDe(NSDocumentDirectory), datos = carpetaDe(NSApplicationSupportDirectory), deRepuesto = carpetaDe(NSCachesDirectory) / "tonada")
  private var ventana: UIViewController? = null
  private val elegir = ElegirAudios { urls -> urls.forEach(::copiada) }
  private val red = RedDeIphone { tonada.cuenta.pedir() }

  private val tonada: TonadaIphone by lazy {
    TonadaIphone(
      DeApple(
        disco = disco,
        lugares = lugares,
        base = Room.databaseBuilder<BaseTonada>((lugares.datos / "tonada.db").toString()).setQueryCoroutineContext(Dispatchers.IO).abrir(NativeSQLiteDriver()),
        ajustes = PreferenceDataStoreFactory.createWithPath { lugares.datos / "ajustes.preferences_pb" },
        clave = ClaveDeGoogle(deLaApp("TonadaGoogleId"), deLaApp("TonadaGoogleSecreto")),
        caja = Llavero("cuenta-de-google"),
        puerta = PuertaDeIphone(::laDeEncima),
        internet = InternetDeIphone(disco, lugares.deRepuesto / "subiendo"),
        red = red::mirar,
        libre = ::libre,
        etiquetas = ::etiquetasDeApple,
        sonido = { carpeta, enLinea, avisar -> SonidoDeIphone(disco, carpeta, PasadasACaf(disco, lugares.deRepuesto / "caf"), enLinea, alcance, avisar) },
        version = deLaApp("CFBundleShortVersionString"),
        elegirAudios = { laDeEncima()?.let(elegir::abrir) },
      ),
      alcance,
    )
  }

  private val empezada by lazy {
    disco.createDirectories(lugares.deRepuesto)
    tonada.empezar()
    ControlesDelSistema(tonada, alcance).empezar()
    GuardarAlSalir(tonada.bajadas, alcance).empezar()
    NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { tonada.volvio() }
    tonada
  }

  /** Lo que se ve. El iPhone puede botar la ventana si le falta memoria, y pedirla otra vez mientras la música sigue. */
  fun pantalla(): UIViewController {
    val conEntrada = ventana == null
    return ComposeUIViewController { AppDeIphone(empezada, conEntrada) }.also { v ->
      ventana = v
      // La hora y la batería de arriba, y las ventanas de Apple, van claras u oscuras como Tonada.
      alcance.launch(Dispatchers.Main) {
        tonada.preferencias.apariencia.collect { a ->
          v.overrideUserInterfaceStyle =
            when (a.tema) {
              Tema.OSCURO -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
              Tema.SOL -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
              Tema.AUTO -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            }
        }
      }
    }
  }

  /** Otra app mandó un audio con «Abrir en» o «Compartir», o un enlace con «Compartir» (lo pasa TonadaCompartir). */
  fun llego(url: NSURL) {
    if (url.scheme?.lowercase() == "tonada") return url.textoCompartido()?.let(tonada::llegoUnEnlace) ?: Unit
    val ruta = url.ruta ?: return
    if (ruta.toString().startsWith(lugares.musica.toString())) return tonada.llegaron(listOf(ruta))
    // Es de otra app y nos la prestan: se copia, y el iPhone la trae de iCloud si no estaba.
    alcance.launch(Dispatchers.IO) {
      val prestada = url.startAccessingSecurityScopedResource()
      val copia = lugares.deRepuesto / "prestadas" / NSUUID().UUIDString / ruta.name
      try {
        disco.createDirectories(copia.parent!!)
        NSFileCoordinator(filePresenter = null).coordinateReadingItemAtURL(url, options = 0u, error = null) { u ->
          try {
            u?.ruta?.let { disco.copy(it, copia) }
          } catch (_: IOException) {
            // Se sabe abajo, porque la copia no está: Tonada lo dice.
          }
        }
      } finally {
        if (prestada) url.stopAccessingSecurityScopedResource()
      }
      tonada.llegaron(listOf(copia)) { disco.deleteRecursively(copia.parent!!) }
    }
  }

  /** Las que se eligen en Archivos ya llegan copiadas. */
  private fun copiada(url: NSURL) {
    val ruta = url.ruta ?: return
    tonada.llegaron(listOf(ruta)) { disco.delete(ruta) }
  }

  private fun laDeEncima(): UIViewController? {
    var v = ventana
    while (true) v = v?.presentedViewController?.takeIf { !it.isBeingDismissed() } ?: return v
  }

  private fun carpetaDe(cual: NSSearchPathDirectory): Path = oFalla { NSFileManager.defaultManager.URLForDirectory(cual, NSUserDomainMask, null, true, it) }?.ruta ?: throw IOException("El iPhone no dio la carpeta")

  private fun libre(): Long {
    val valores = lugares.musica.url.resourceValuesForKeys(listOf(NSURLVolumeAvailableCapacityForImportantUsageKey), null)
    return (valores?.get(NSURLVolumeAvailableCapacityForImportantUsageKey) as? NSNumber)?.longLongValue ?: Long.MAX_VALUE
  }

  private fun deLaApp(clave: String): String = NSBundle.mainBundle.objectForInfoDictionaryKey(clave) as? String ?: ""
}
