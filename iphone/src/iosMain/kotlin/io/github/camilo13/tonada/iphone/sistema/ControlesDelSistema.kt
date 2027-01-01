package io.github.camilo13.tonada.iphone.sistema

import io.github.camilo13.tonada.iphone.TonadaIphone
import io.github.camilo13.tonada.iphone.enNSData
import io.github.camilo13.tonada.reproductor.EnLaCola
import kotlin.math.abs
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyAlbumTitle
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommand
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusCommandFailed
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIImage

/** La pantalla bloqueada, el Centro de control, los audífonos y las llamadas. */
@OptIn(ExperimentalForeignApi::class)
class ControlesDelSistema(private val tonada: TonadaIphone, private val alcance: CoroutineScope) {
  private val r = tonada.reproductor
  private val pantalla = MPNowPlayingInfoCenter.defaultCenter()

  /** La estaba sonando cuando entró la llamada: al colgar, sigue. */
  private var seguirDespues = false

  fun empezar() {
    ordenes()
    avisos()
    alcance.launch(Dispatchers.Main) {
      combine(r.estado, tonada.biblioteca.vista) { e, v -> e.cual(e.cola.idActual, v) to e.sonando }
        .distinctUntilChanged { a, b -> a.second == b.second && a.first?.id == b.first?.id && a.first?.titulo == b.first?.titulo && a.first?.artista == b.first?.artista }
        .collectLatest { (c, sonando) -> mostrar(c, sonando) }
    }
  }

  private fun ordenes() {
    val c = MPRemoteCommandCenter.sharedCommandCenter()
    fun al(orden: MPRemoteCommand, que: () -> Unit) {
      orden.addTargetWithHandler {
        que()
        MPRemoteCommandHandlerStatusSuccess
      }
    }
    al(c.playCommand) { r.ponerASonar(true) }
    al(c.pauseCommand) { r.ponerASonar(false) }
    al(c.togglePlayPauseCommand) { r.playPausa() }
    al(c.nextTrackCommand) { r.siguiente() }
    al(c.previousTrackCommand) { r.anterior() }
    c.changePlaybackPositionCommand.addTargetWithHandler { e ->
      if (e is MPChangePlaybackPositionCommandEvent) {
        r.irA((e.positionTime * 1000).toLong())
        MPRemoteCommandHandlerStatusSuccess
      } else {
        MPRemoteCommandHandlerStatusCommandFailed
      }
    }
  }

  private fun avisos() {
    oir(AVAudioSessionInterruptionNotification) { n ->
      if (n.numero(AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan) {
        seguirDespues = r.estado.value.sonando
        r.ponerASonar(false)
      } else if (seguirDespues && (n.numero(AVAudioSessionInterruptionOptionKey) ?: 0u) and AVAudioSessionInterruptionOptionShouldResume != 0uL) {
        r.ponerASonar(true)
      }
    }
    // Se quitaron los audífonos: que no siga por el parlante delante de todos.
    oir(AVAudioSessionRouteChangeNotification) { n -> if (n.numero(AVAudioSessionRouteChangeReasonKey) == AVAudioSessionRouteChangeReasonOldDeviceUnavailable) r.ponerASonar(false) }
  }

  private fun oir(cual: String?, que: (NSNotification) -> Unit) {
    NSNotificationCenter.defaultCenter.addObserverForName(cual, null, NSOperationQueue.mainQueue) { n -> n?.let(que) }
  }

  private fun NSNotification.numero(clave: String?): ULong? = (userInfo?.get(clave) as? NSNumber)?.unsignedLongLongValue

  private suspend fun mostrar(c: EnLaCola?, sonando: Boolean) {
    if (c == null) {
      pantalla.nowPlayingInfo = null
      return
    }
    var ficha = ficha(c, sonando, null)
    pantalla.nowPlayingInfo = ficha
    val imagen = tonada.caratulaDe(c)?.let { UIImage.imageWithData(it.enNSData()) }
    val portada = imagen?.let { i -> MPMediaItemArtwork(boundsSize = i.size) { i } }
    var puesta = r.posicionMs
    var corria = sonando && !r.cargando
    ficha = ficha(c, sonando, portada)
    pantalla.nowPlayingInfo = ficha
    // El iPhone cuenta solo desde ahí: se le corrige si la persona adelantó la canción, o si se queda esperando internet.
    while (true) {
      delay(CADA_MS)
      val va = r.posicionMs
      val corre = sonando && !r.cargando
      if (corre != corria || abs(va - puesta - (if (corre) CADA_MS else 0)) > DESFASE_MS) pantalla.nowPlayingInfo = ficha(c, sonando, portada)
      puesta = va
      corria = corre
    }
  }

  private fun ficha(c: EnLaCola, sonando: Boolean, portada: MPMediaItemArtwork?): Map<Any?, Any?> = buildMap {
    put(MPMediaItemPropertyTitle, c.titulo)
    put(MPMediaItemPropertyArtist, c.artista)
    c.tuya?.album?.let { put(MPMediaItemPropertyAlbumTitle, it) }
    put(MPMediaItemPropertyPlaybackDuration, c.duracionMs / 1000.0)
    put(MPNowPlayingInfoPropertyElapsedPlaybackTime, r.posicionMs / 1000.0)
    put(MPNowPlayingInfoPropertyPlaybackRate, if (sonando && !r.cargando) 1.0 else 0.0)
    portada?.let { put(MPMediaItemPropertyArtwork, it) }
  }

  private companion object {
    const val CADA_MS = 1_000L
    const val DESFASE_MS = 1_500L
  }
}
