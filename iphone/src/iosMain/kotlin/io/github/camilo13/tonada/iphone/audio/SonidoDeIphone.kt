package io.github.camilo13.tonada.iphone.audio

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.iphone.extension
import io.github.camilo13.tonada.iphone.oFalla
import io.github.camilo13.tonada.iphone.url
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.reproductor.Sonido
import io.github.camilo13.tonada.youtube.Motivo
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.IOException
import okio.Path
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.Foundation.NSError
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.darwin.NSObject

/**
 * El sonido del iPhone, con AVAudioPlayer: suena con la pantalla apagada y gasta poco. Las órdenes se
 * cumplen de a una, en orden y en el hilo principal, que es donde Apple avisa que terminó.
 */
@OptIn(ExperimentalForeignApi::class)
class SonidoDeIphone(private val disco: FileSystem, private val carpeta: Carpeta, private val pasadas: PasadasACaf, alcance: CoroutineScope, private val avisar: (Aviso) -> Unit) : Sonido {
  private val ordenes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
  @Volatile private var numero = 0
  @Volatile private var suena: AVAudioPlayer? = null
  /** A dónde va a ir cuando se cumpla la orden: así la barra no da saltos. */
  @Volatile private var va: Long? = null
  // El reproductor de Apple no lo guarda: si nadie más lo tiene, se pierde y no avisa.
  private var oyente: Oyente? = null
  private var mientrasSigue = UIBackgroundTaskInvalid

  private val trabajo = alcance.launch(Dispatchers.Main) { for (o in ordenes) o() }

  override val posicionMs: Long
    get() = va ?: ((suena?.currentTime ?: 0.0) * 1000).toLong()

  override val cargando = false

  override var volumen = 1f
    set(value) {
      field = value
      ordenar { suena?.volume = value }
    }

  private fun ordenar(que: suspend () -> Unit) {
    ordenes.trySend(que)
  }

  override fun abrir(c: Cancion, desdeMs: Long, sonar: Boolean): Int {
    val cual = ++numero
    va = desdeMs
    ordenar {
      soltar()
      // Si ya pidieron otra, esta no alcanza ni a abrirse.
      if (cual != numero) return@ordenar
      val nuevo = cargar(carpeta.rutaDe(c))
      if (nuevo == null) {
        // Viene otra: que no se duerma antes de abrirla.
        pedirTiempo()
        avisar(Aviso.NoSuena(cual))
        return@ordenar
      }
      oyente = Oyente(cual).also { nuevo.delegate = it }
      nuevo.volume = volumen
      nuevo.currentTime = desdeMs / 1000.0
      suena = nuevo
      va = null
      if (sonar) tocar() else yaSigue()
    }
    return cual
  }

  // En el iPhone todavía no se oye nada de internet.
  override fun abrirDeInternet(video: String, desdeMs: Long): Int {
    val cual = ++numero
    parar()
    avisar(Aviso.NoSuena(cual, Motivo.NO_SE_PUEDE))
    return cual
  }

  override fun prepararDeInternet(video: String) = Unit

  override fun seguir() = ordenar { tocar() }

  override fun pausar() = ordenar { suena?.pause() }

  override fun irA(ms: Long) {
    va = ms
    ordenar {
      suena?.currentTime = ms / 1000.0
      va = null
    }
  }

  override fun parar() = ordenar {
    soltar()
    va = null
    yaSigue()
  }

  override fun close() {
    trabajo.cancel()
    suena?.stop()
  }

  private fun soltar() {
    suena?.run {
      delegate = null
      stop()
    }
    suena = null
    oyente = null
  }

  private fun tocar() {
    val s = suena ?: return
    val sono =
      try {
        val sesion = AVAudioSession.sharedInstance()
        oFalla { sesion.setCategory(AVAudioSessionCategoryPlayback, it) }
        oFalla { sesion.setActive(true, it) }
        s.play()
      } catch (_: IOException) {
        false
      }
    yaSigue()
    if (!sono) avisar(Aviso.SinParlantes(NO_DEJO))
  }

  /** Tal cual, si este iPhone puede; los .opus que no pueda, pasados a CAF. */
  private suspend fun cargar(ruta: Path): AVAudioPlayer? =
    abrirTalCual(ruta) ?: if (ruta.extension() == "opus" && disco.exists(ruta)) withContext(Dispatchers.IO) { pasadas.de(ruta) }?.let(::abrirTalCual) else null

  private fun abrirTalCual(ruta: Path): AVAudioPlayer? =
    try {
      oFalla { AVAudioPlayer(contentsOfURL = ruta.url, error = it) }.takeIf { it.duration > 0 }
    } catch (_: IOException) {
      null
    } catch (_: NullPointerException) {
      // Así dice Kotlin que Apple no lo pudo crear.
      null
    }

  /** Con la pantalla apagada, el iPhone duerme la app apenas deja de sonar: hay que pedirle un momento para poner la otra. */
  private fun pedirTiempo() {
    yaSigue()
    mientrasSigue = UIApplication.sharedApplication.beginBackgroundTaskWithExpirationHandler { yaSigue() }
  }

  private fun yaSigue() {
    if (mientrasSigue == UIBackgroundTaskInvalid) return
    UIApplication.sharedApplication.endBackgroundTask(mientrasSigue)
    mientrasSigue = UIBackgroundTaskInvalid
  }

  private inner class Oyente(private val cual: Int) : NSObject(), AVAudioPlayerDelegateProtocol {
    override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
      pedirTiempo()
      avisar(if (successfully) Aviso.Termino(cual) else Aviso.NoSuena(cual))
    }

    override fun audioPlayerDecodeErrorDidOccur(player: AVAudioPlayer, error: NSError?) {
      pedirTiempo()
      avisar(Aviso.NoSuena(cual))
    }
  }

  private companion object {
    const val NO_DEJO = "El iPhone no dejó sonar a Tonada. Si estás en una llamada, prueba al terminar."
  }
}

/** Los .opus pasados a CAF, por si se vuelven a oír. Quedan los últimos: volver a pasar uno es un momento. */
class PasadasACaf(private val disco: FileSystem, private val carpeta: Path) {
  fun de(opus: Path): Path? =
    try {
      val m = disco.metadata(opus)
      val caf = carpeta / "${"$opus ${m.size} ${m.lastModifiedAtMillis}".encodeUtf8().sha1().hex()}.caf"
      if (!disco.exists(caf)) {
        disco.createDirectories(carpeta)
        disco.list(carpeta).sortedByDescending { disco.metadata(it).lastModifiedAtMillis ?: 0 }.drop(CUANTAS).forEach(disco::delete)
        // Primero con otro nombre: si se corta a la mitad, no queda una a medias.
        val aMedias = carpeta / "a-medias"
        disco.aCaf(opus, aMedias)
        disco.atomicMove(aMedias, caf)
      }
      caf
    } catch (_: IOException) {
      null
    }

  private companion object {
    const val CUANTAS = 8
  }
}
