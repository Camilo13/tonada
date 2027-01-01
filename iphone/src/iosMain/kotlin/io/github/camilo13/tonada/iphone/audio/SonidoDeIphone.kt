package io.github.camilo13.tonada.iphone.audio

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.iphone.extension
import io.github.camilo13.tonada.iphone.internet.ComoVa
import io.github.camilo13.tonada.iphone.internet.OirEnLinea
import io.github.camilo13.tonada.iphone.internet.Pieza
import io.github.camilo13.tonada.iphone.oFalla
import io.github.camilo13.tonada.iphone.url
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.reproductor.Sonido
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemErrorLogEvent
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.allowsExternalPlayback
import platform.AVFoundation.currentTime
import platform.AVFoundation.errorLog
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.timeControlStatus
import platform.AVFoundation.volume
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.darwin.NSObject

/**
 * El sonido del iPhone: con AVAudioPlayer lo de la carpeta, que gasta poco, y con AVPlayer lo de
 * internet, que suena mientras llega. Los dos siguen con la pantalla apagada. Las órdenes se cumplen de a
 * una, en orden y en el hilo principal, que es donde Apple avisa que terminó.
 */
@OptIn(ExperimentalForeignApi::class)
class SonidoDeIphone(private val disco: FileSystem, private val carpeta: Carpeta, private val pasadas: PasadasACaf, private val enLinea: OirEnLinea, private val alcance: CoroutineScope, private val avisar: (Aviso) -> Unit) : Sonido {
  private val ordenes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
  @Volatile private var numero = 0
  @Volatile private var suena: AVAudioPlayer? = null

  // Lo de internet: quién lo lleva, y el audio cuando ya se sabe de dónde traerlo.
  @Volatile private var oyendo: Job? = null
  @Volatile private var deLaRed: DeLaRed? = null

  /** Se pidió una de internet y su orden todavía no corre: ya se está esperando. */
  @Volatile private var porAbrir = false
  private var quiereSonar = false
  /** A dónde va a ir cuando se cumpla la orden: así la barra no da saltos. */
  @Volatile private var va: Long? = null
  // El reproductor de Apple no lo guarda: si nadie más lo tiene, se pierde y no avisa.
  private var oyente: Oyente? = null
  private var mientrasSigue = UIBackgroundTaskInvalid

  private val trabajo = alcance.launch(Dispatchers.Main) { for (o in ordenes) o() }

  override val posicionMs: Long
    get() = va ?: deLaRed?.posicionMs ?: ((suena?.currentTime ?: 0.0) * 1000).toLong()

  override val cargando: Boolean
    get() = porAbrir || oyendo != null && (deLaRed?.como ?: ComoVa.ESPERANDO).let { it == ComoVa.ESPERANDO || it == ComoVa.FALLO }

  override var volumen = 1f
    set(value) {
      field = value
      ordenar {
        suena?.volume = value
        deLaRed?.volumen(value)
      }
    }

  private fun ordenar(que: suspend () -> Unit) {
    ordenes.trySend(que)
  }

  override fun abrir(c: Cancion, desdeMs: Long, sonar: Boolean): Int {
    val cual = ++numero
    va = desdeMs
    porAbrir = false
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

  override fun abrirDeInternet(video: String, desdeMs: Long): Int {
    val cual = ++numero
    va = desdeMs
    porAbrir = true
    ordenar {
      soltar()
      if (cual != numero) return@ordenar
      // Mientras contesta YouTube no suena nada: con la pantalla apagada se dormiría.
      pedirTiempo()
      quiereSonar = true
      if (!prenderSesion()) {
        yaSigue()
        avisar(Aviso.SinParlantes(NO_DEJO))
      }
      oyendo = alcance.launch(Dispatchers.Main) { oir(cual, video, desdeMs) }
      porAbrir = false
    }
    return cual
  }

  private suspend fun oir(cual: Int, video: String, desdeMs: Long) {
    val falla =
      enLinea.oir(video, desdeMs) { direccion, desde ->
        // Pudieron adelantarla mientras se buscaba la dirección, la primera o una nueva.
        val p = DeLaRed(direccion, va ?: deLaRed?.posicionMs ?: desde, quiereSonar)
        deLaRed = p
        va = null
        p
      }
    if (cual != numero) return
    pedirTiempo()
    // Antes de avisar: desde ahí sigue al darle play.
    va = va ?: deLaRed?.posicionMs
    if (falla == null) avisar(Aviso.Termino(cual)) else avisar(Aviso.NoSuena(cual, falla.motivo, falla.texto))
    deLaRed?.soltar()
    deLaRed = null
    oyendo = null
  }

  override fun prepararDeInternet(video: String) {
    alcance.launch { enLinea.preparar(video) }
  }

  override fun seguir() = ordenar { tocar() }

  override fun pausar() = ordenar {
    quiereSonar = false
    suena?.pause()
    deLaRed?.pausar()
    if (oyendo != null) yaSigue()
  }

  override fun irA(ms: Long) {
    va = ms
    ordenar {
      // Si todavía se busca de dónde traerla, empieza ahí cuando se sepa.
      if (oyendo != null && deLaRed == null) return@ordenar
      suena?.currentTime = ms / 1000.0
      deLaRed?.irA(ms)
      va = null
    }
  }

  override fun parar() {
    porAbrir = false
    ordenar {
      soltar()
      va = null
      yaSigue()
    }
  }

  override fun close() {
    trabajo.cancel()
    oyendo?.cancel()
    suena?.stop()
    deLaRed?.soltar()
  }

  private fun soltar() {
    suena?.run {
      delegate = null
      stop()
    }
    suena = null
    oyente = null
    oyendo?.cancel()
    oyendo = null
    deLaRed?.soltar()
    deLaRed = null
  }

  private fun tocar() {
    if (oyendo != null) {
      quiereSonar = true
      if (prenderSesion()) deLaRed?.tocar() else avisar(Aviso.SinParlantes(NO_DEJO))
      return
    }
    val s = suena ?: return
    val sono = prenderSesion() && s.play()
    yaSigue()
    if (!sono) avisar(Aviso.SinParlantes(NO_DEJO))
  }

  /** Le dice al iPhone que esto es música: suena con la pantalla apagada y calla a las otras apps. */
  private fun prenderSesion(): Boolean =
    try {
      val sesion = AVAudioSession.sharedInstance()
      oFalla { sesion.setCategory(AVAudioSessionCategoryPlayback, it) }
      oFalla { sesion.setActive(true, it) }
      true
    } catch (_: IOException) {
      false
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

  /** Un audio de internet en AVPlayer. Todo en el hilo principal, menos mirar [como] y [posicionMs]. */
  private inner class DeLaRed(direccion: String, desdeMs: Long, private var suena: Boolean) : Pieza {
    private val audio = AVPlayerItem(uRL = NSURL(string = direccion))
    private val reproductor = AVPlayer(playerItem = audio)

    /** A dónde va a ir: al abrir, hasta que Apple lo tenga listo, y al adelantar, hasta que llegue. */
    @Volatile private var hacia: Long? = desdeMs.takeIf { it > 0 }
    private var listo = false
    private var termino = false
    private var fallo = false
    private var suelta = false

    @Volatile
    override var como = ComoVa.ESPERANDO
      private set

    private val oyentes =
      listOf(
        alPasar(AVPlayerItemDidPlayToEndTimeNotification) { termino = true },
        alPasar(AVPlayerItemFailedToPlayToEndTimeNotification) { fallo = true },
      )

    private val cuida =
      alcance.launch(Dispatchers.Main) {
        while (true) {
          mirar()
          delay(MIRAR_CADA_MS)
        }
      }

    init {
      reproductor.allowsExternalPlayback = false
      reproductor.volume = volumen
    }

    override val posicionMs: Long
      get() = hacia ?: CMTimeGetSeconds(reproductor.currentTime()).takeIf { it > 0 }?.let { (it * 1000).toLong() } ?: 0

    private fun alPasar(que: String?, hacer: () -> Unit) = NSNotificationCenter.defaultCenter.addObserverForName(que, audio, NSOperationQueue.mainQueue) { hacer() }

    private fun mirar() {
      if (suelta) return
      if (!listo && audio.status == AVPlayerItemStatusReadyToPlay) {
        listo = true
        // Antes de estar listo no deja adelantar.
        hacia?.let(::saltar)
        if (suena) reproductor.play()
      }
      val ahora =
        when {
          termino -> ComoVa.TERMINO
          fallo || audio.status == AVPlayerItemStatusFailed -> ComoVa.FALLO
          !suena -> ComoVa.EN_PAUSA
          listo && reproductor.timeControlStatus == AVPlayerTimeControlStatusPlaying -> ComoVa.SONANDO
          // Ya no dejan traer el resto: Apple se quedaría esperando un buen rato.
          leCerraron() -> ComoVa.FALLO
          else -> ComoVa.ESPERANDO
        }
      if (ahora == como) return
      if (ahora == ComoVa.FALLO) anotar()
      // Mientras no suena, la pantalla apagada dormiría a Tonada.
      if (ahora == ComoVa.ESPERANDO) pedirTiempo() else if (ahora == ComoVa.SONANDO || ahora == ComoVa.EN_PAUSA) yaSigue()
      como = ahora
    }

    /** Para el registro del iPhone: los números con que Apple dice qué pasó, sin nombres ni direcciones. */
    private fun anotar() {
      val error = audio.error?.let { "${it.domain} ${it.code}" }
      val registro = audio.errorLog()?.events.orEmpty().filterIsInstance<AVPlayerItemErrorLogEvent>().map { "${it.errorDomain} ${it.errorStatusCode}" }
      println("Tonada: no sonó lo de internet: $error, $registro")
    }

    private fun leCerraron() = (audio.errorLog()?.events?.lastOrNull() as? AVPlayerItemErrorLogEvent)?.errorStatusCode == PROHIBIDO

    private fun saltar(ms: Long) {
      hacia = ms
      termino = false
      val margen = CMTimeMake(1, 4)
      reproductor.seekToTime(CMTimeMake(ms, 1000), toleranceBefore = margen, toleranceAfter = margen) { llego -> if (llego && hacia == ms) hacia = null }
    }

    fun irA(ms: Long) = if (listo && !suelta) saltar(ms) else hacia = ms

    fun tocar() {
      suena = true
      if (listo && !suelta) reproductor.play()
      mirar()
    }

    fun pausar() {
      suena = false
      reproductor.pause()
      mirar()
    }

    fun volumen(v: Float) {
      reproductor.volume = v
    }

    override fun soltar() {
      if (suelta) return
      // Sin el audio, Apple diría que va en cero.
      hacia = posicionMs
      suelta = true
      cuida.cancel()
      oyentes.forEach(NSNotificationCenter.defaultCenter::removeObserver)
      reproductor.pause()
      reproductor.replaceCurrentItemWithPlayerItem(null)
    }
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
    const val MIRAR_CADA_MS = 200L

    /** Como anota Apple que el servidor contestó 403. */
    const val PROHIBIDO = -12660L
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
