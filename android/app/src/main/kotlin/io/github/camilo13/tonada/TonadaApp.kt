package io.github.camilo13.tonada

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import io.github.camilo13.tonada.actualizar.Actualizador
import io.github.camilo13.tonada.avisos.Avisos
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Papelera
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.Versiones
import io.github.camilo13.tonada.importar.Importador
import io.github.camilo13.tonada.ui.CaratulaFetcher
import io.github.camilo13.tonada.ui.ImagenDeInternetFetcher
import io.github.camilo13.tonada.youtube.BuscadorEnLinea
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * El contenedor de dependencias, hecho a mano: hay una sola base, una sola biblioteca, unas
 * solas preferencias, un solo importador de lo compartido, unos solos avisos y un solo
 * actualizador para toda la app, y las comparten la
 * pantalla y el servicio de reproducción. Si la app crece mucho, esto se cambia por Hilt sin
 * tocar lo demás.
 */
class TonadaApp : Application(), SingletonImageLoader.Factory {
  /** Para guardar cosas que deben terminar aunque se cierre la pantalla o el servicio. */
  val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  val base by lazy { BaseTonada.abrir(this) }
  val preferencias by lazy { Preferencias(this) }
  val biblioteca by lazy { Biblioteca(this, base, preferencias, alcance) }
  val papelera by lazy { Papelera(this, biblioteca) }
  val avisos by lazy { Avisos(this).also { it.crearCanales() } }
  val importador by lazy { Importador(this, biblioteca, preferencias, alcance, avisos) }

  /** «En internet» en Buscar: las canciones de YouTube Music, con las últimas búsquedas guardadas un rato. */
  val buscador by lazy { BuscadorEnLinea() }

  /** Escuchar en línea: las direcciones del audio de YouTube que ya se pidieron, mientras sirven. */
  val direcciones by lazy { DireccionesDeAudio() }
  val actualizador by lazy { Actualizador(this, Versiones(), preferencias, avisos) }

  // Las carátulas de tu música salen de los archivos del celular. De internet solo se bajan las
  // de lo que buscas en «En internet», y solo de los servidores de imágenes de YouTube.
  override fun newImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader.Builder(context)
      .components {
        add(CaratulaFetcher.Llave())
        add(CaratulaFetcher.Factory())
        add(ImagenDeInternetFetcher.Llave())
        add(ImagenDeInternetFetcher.Factory())
      }
      .build()
}

val Context.contenedor: TonadaApp
  get() = applicationContext as TonadaApp
