package io.github.camilo13.tonada

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.datastore.preferences.preferencesDataStore
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import io.github.camilo13.tonada.actualizar.Actualizador
import io.github.camilo13.tonada.avisos.Avisos
import io.github.camilo13.tonada.cuenta.ArchivosDeAndroid
import io.github.camilo13.tonada.cuenta.CajaDeAndroid
import io.github.camilo13.tonada.cuenta.Cuenta
import io.github.camilo13.tonada.cuenta.DelAparato
import io.github.camilo13.tonada.cuenta.InternetDeJava
import io.github.camilo13.tonada.cuenta.PuertaDeAndroid
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.nombreDelCelular
import io.github.camilo13.tonada.cuenta.redDe
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.MusicaDelCelular
import io.github.camilo13.tonada.datos.Papelera
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.Versiones
import io.github.camilo13.tonada.datos.abrir
import io.github.camilo13.tonada.importar.Importador
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.FuentesDeYouTube
import io.github.camilo13.tonada.inicio.IdsEnLaBase
import io.github.camilo13.tonada.inicio.InicioEnLinea
import io.github.camilo13.tonada.inicio.Recomendador
import io.github.camilo13.tonada.reglas.Acento
import io.github.camilo13.tonada.reproductor.ColaQueCrece
import io.github.camilo13.tonada.ui.CaratulaFetcher
import io.github.camilo13.tonada.ui.ImagenDeInternetFetcher
import io.github.camilo13.tonada.youtube.BuscadorEnLinea
import io.github.camilo13.tonada.youtube.CacheEnLinea
import io.github.camilo13.tonada.youtube.Descubrir
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.conEspera
import io.github.camilo13.tonada.youtube.EstadoDeGuardia
import io.github.camilo13.tonada.youtube.Guardia
import io.github.camilo13.tonada.youtube.LectorDeSpotify
import io.github.camilo13.tonada.youtube.LectorDeYouTube
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okio.FileSystem
import okio.Path.Companion.toOkioPath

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

  /**
   * El color que se eligió en Ajustes, al día: las notificaciones lo llevan (donde Android lo
   * muestra) sin esperar a leer los ajustes.
   */
  @Volatile var acento: Acento = Acento.AZUL
    private set

  override fun onCreate() {
    super.onCreate()
    alcance.launch { preferencias.apariencia.collect { acento = it.acento } }
  }

  val base by lazy { Room.databaseBuilder<BaseTonada>(this, "tonada.db").setQueryCoroutineContext(Dispatchers.IO).abrir(AndroidSQLiteDriver()) }
  val preferencias by lazy { Preferencias(almacen) }
  val biblioteca by lazy { Biblioteca(MusicaDelCelular(this), base, alcance) }
  val papelera by lazy { Papelera(this, biblioteca) }

  val puertaDeCuenta by lazy { PuertaDeAndroid(this) }

  /** La cuenta en Google Drive: la misma música en los demás aparatos. */
  val cuenta by lazy {
    Cuenta(
        ClaveDeGoogle(BuildConfig.GOOGLE_ID, BuildConfig.GOOGLE_SECRETO),
        DelAparato(
          nombre = nombreDelCelular(),
          archivos = ArchivosDeAndroid(this),
          caja = CajaDeAndroid(this),
          puerta = puertaDeCuenta,
          internet = InternetDeJava(),
          red = { redDe(this) },
          disco = FileSystem.SYSTEM,
          carpeta = File(noBackupFilesDir, "de-la-cuenta").toOkioPath(),
          // Al volver a Tonada ya se mira; con la app abierta en el bolsillo no hace falta.
          cadaMs = null,
        ),
        biblioteca,
        base.cuenta(),
        preferencias,
        alcance,
      )
      .also { it.empezar() }
  }
  val avisos by lazy { Avisos(this).also { it.crearCanales() } }
  val importador by lazy { Importador(this, biblioteca, preferencias, alcance, avisos) }

  /** «En internet» en Buscar: las canciones de YouTube Music, con las últimas búsquedas guardadas un rato. */
  val buscador by lazy { BuscadorEnLinea() }

  /**
   * Cuida el ritmo de lo que se le pide a YouTube, y la pausa si pidió comprobar que no es un
   * robot. La pausa se guarda: sigue aunque Android cierre Tonada.
   */
  val guardia by lazy {
    Guardia().also { g ->
      g.alCambiar = { e -> alcance.launch { preferencias.guardarGuardia(e.comoTexto()) } }
      alcance.launch { g.cargar(EstadoDeGuardia.deTexto(preferencias.leerGuardia())) }
    }
  }

  /** Lo que se lee de YouTube para escuchar en línea o bajar: una sola vez por canción, mientras sirve. */
  val direcciones by lazy { DireccionesDeAudio(LectorDeYouTube()::leer, guardia, File(cacheDir, "lecturas")) }

  /** Mezclas, artistas, álbumes y listas de YouTube Music, para el Inicio y Explorar. */
  val descubrir by lazy { Descubrir() }

  /** Las páginas de Explorar, guardadas un día en la memoria. */
  val explorar by lazy { Explorar(buscador.conEspera(), descubrir, enPausa = { guardia.pausaHasta() != null }) }

  /** El video de YouTube de tus canciones y de las de Spotify (la tabla en_youtube). */
  private val idsDeYouTube by lazy { IdsEnLaBase(base.enYouTube()) }

  /** «Para ti» en el Inicio: lo de la última vez al abrir, y se renueva con Wi-Fi cada 12 horas. */
  val inicioEnLinea by lazy {
    InicioEnLinea(FileSystem.SYSTEM, File(filesDir, "inicio.json").toOkioPath(), Recomendador(FuentesDeYouTube(buscador.conEspera(), descubrir), idsDeYouTube), alcance, enPausa = { guardia.pausaHasta() != null })
  }

  /** Lo que llega compartido desde Spotify: su página pública, sin cuenta. */
  val spotify by lazy { LectorDeSpotify() }

  /** Lo de una lista de Spotify que suena: la cola crece mientras suena, aunque se apague la pantalla. */
  val colaQueCrece by lazy { ColaQueCrece(this, alcance) }

  /** Cada canción de Spotify en YouTube Music, buscada una vez y recordada. */
  val spotifyEnYouTube by lazy { SpotifyEnYouTube({ runInterruptible(Dispatchers.IO) { buscador.buscar(it).canciones } }, idsDeYouTube, enPausa = { guardia.pausaHasta() != null }) }

  /** Lo que sonó en línea, guardado un tiempo (hasta 150 MB): volver a oírlo no gasta internet. */
  val cacheEnLinea by lazy { CacheEnLinea(this) }
  val actualizador by lazy { Actualizador(this, Versiones { Log.i("Tonada", "No se pudo ver si hay versión nueva (${it.javaClass.simpleName})") }, preferencias, avisos) }

  // Las carátulas de tu música salen de los archivos del celular. De internet solo se bajan las
  // de Buscar, el Inicio y Explorar, y solo de los servidores de imágenes de YouTube (y las carátulas de Spotify); se guardan
  // hasta 30 MB.
  override fun newImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader.Builder(context)
      .diskCache { DiskCache.Builder().directory(File(cacheDir, "caratulas").toOkioPath()).maxSizeBytes(CARATULAS_BYTES).build() }
      .components {
        add(CaratulaFetcher.Llave())
        add(CaratulaFetcher.Factory())
        add(ImagenDeInternetFetcher.Llave())
        add(ImagenDeInternetFetcher.Factory())
      }
      .build()
}

private val Context.almacen by preferencesDataStore(name = "tonada")

private const val CARATULAS_BYTES = 30L * 1024 * 1024

val Context.contenedor: TonadaApp
  get() = applicationContext as TonadaApp
