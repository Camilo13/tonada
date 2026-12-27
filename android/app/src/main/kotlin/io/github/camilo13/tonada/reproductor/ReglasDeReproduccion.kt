package io.github.camilo13.tonada.reproductor

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import io.github.camilo13.tonada.reglas.ContadorDeFallas
import io.github.camilo13.tonada.reglas.Control
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.Repetir
import io.github.camilo13.tonada.reglas.esEnLinea
import io.github.camilo13.tonada.reglas.ordenConInsertadas
import io.github.camilo13.tonada.reglas.ordenQueEmpiezaPor
import io.github.camilo13.tonada.reglas.terminoLaVuelta
import io.github.camilo13.tonada.youtube.Parada
import io.github.camilo13.tonada.youtube.paradaDe
import kotlin.random.Random

/**
 * Las reglas de Tonada que Media3 no trae hechas, traducidas de js/reproductor.js:
 * - un solo modo a la vez;
 * - el aleatorio empieza por la canción que suena y nunca se acaba: al terminar, vuelve a mezclar;
 * - en orden, al terminar la cola vuelve a la primera canción, en pausa;
 * - si una canción falla se salta a la siguiente, hasta 3 seguidas.
 *
 * Lo demás ya viene en Media3: «anterior» vuelve al principio si van más de 3 s, la pausa en
 * las llamadas y al desconectar los audífonos.
 */
@OptIn(UnstableApi::class)
class ReglasDeReproduccion(
  private val jugador: ExoPlayer,
  /**
   * Tras parar por «solo con Wi-Fi»: si ya se puede usar la red. Pasa si la siguiente en línea se
   * intentó cargar con datos y para cuando le tocó sonar ya había vuelto el Wi-Fi.
   */
  private val yaHayWifi: () -> Boolean = { false },
  /** Hasta cuándo va la pausa que pidió YouTube (la hora del celular, en ms), o null si no hay. */
  private val pausaHasta: () -> Long? = { null },
  private val alCambiar: () -> Unit,
) : Player.Listener {
  var modo: Modo = Modo.EN_ORDEN
    private set

  private var aplicando = false
  private var esperandoColaNueva = false
  private var indiceAnterior = C.INDEX_UNSET
  private val fallas = ContadorDeFallas()
  private val manejador = Handler(Looper.getMainLooper())
  private val saltar = Runnable { saltarLaQueFallo() }

  init {
    jugador.addListener(this)
  }

  fun ponerModo(nuevo: Modo) {
    aplicando = true
    try {
      jugador.shuffleModeEnabled = nuevo.aleatorio()
      jugador.repeatMode = nuevo.repeticion()
      val yaEstaba = modo == Modo.ALEATORIO
      modo = nuevo
      // Al prender el aleatorio se mezcla empezando por la que suena. Si ya estaba prendido
      // (por ejemplo, otra vez desde «Mezclar todo»), la cola nueva ya se mezcló al llegar.
      if (nuevo == Modo.ALEATORIO && !yaEstaba) mezclarDesdeLaActual()
    } finally {
      aplicando = false
    }
    alCambiar()
  }

  /** Un cambio que no reordena la cola (el nombre de una canción): no se mezcla ni se guarda de nuevo. */
  fun sinTocarElOrden(cambio: () -> Unit) {
    aplicando = true
    try {
      cambio()
    } finally {
      aplicando = false
    }
  }

  fun soltar() {
    manejador.removeCallbacks(saltar)
    manejador.removeCallbacks(reanudar)
    manejador.removeCallbacks(reanudarTrasPausa)
    jugador.removeListener(this)
  }

  private fun mezclarDesdeLaActual() {
    val n = jugador.mediaItemCount
    if (n == 0) return
    val actual = jugador.currentMediaItemIndex.coerceIn(0, n - 1)
    jugador.setShuffleOrder(DefaultShuffleOrder(ordenQueEmpiezaPor(actual, n), Random.nextLong()))
  }

  // Otro control (audífonos, carro, otra app) prendió el aleatorio o la repetición por su cuenta.
  override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
    if (!aplicando) normalizar(Control.ALEATORIO)
  }

  override fun onRepeatModeChanged(repeatMode: Int) {
    if (!aplicando) normalizar(Control.REPETIR)
  }

  private fun normalizar(ultimoTocado: Control) {
    val repetir =
      when (jugador.repeatMode) {
        Player.REPEAT_MODE_ONE -> Repetir.UNA
        Player.REPEAT_MODE_ALL -> Repetir.TODO
        else -> Repetir.NO
      }
    ponerModo(Modo.desdeControles(jugador.shuffleModeEnabled, repetir, ultimoTocado))
  }

  /**
   * La siguiente cola que llegue es nueva (tocar una canción, «Mezclar todo», reanudar): en
   * aleatorio se mezcla empezando por la que suena. Si la cola solo cambia (que suene después,
   * añadir, quitar), el orden mezclado se respeta.
   */
  fun colaNueva() {
    esperandoColaNueva = true
  }

  override fun onTimelineChanged(timeline: Timeline, reason: Int) {
    if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED || aplicando) return
    if (esperandoColaNueva) {
      esperandoColaNueva = false
      if (modo == Modo.ALEATORIO && !timeline.isEmpty) mezclarDesdeLaActual()
    }
    // También cuando quitan canciones de la cola o la vacían: se guarda cómo quedó.
    alCambiar()
  }

  /** Mete canciones después de la actual o al final, sin desordenar lo que ya estaba mezclado. */
  fun insertar(items: List<MediaItem>, despues: Boolean) {
    if (items.isEmpty()) return
    val n = jugador.mediaItemCount
    val actual = jugador.currentMediaItemIndex.coerceIn(0, (n - 1).coerceAtLeast(0))
    val orden = if (jugador.shuffleModeEnabled) ordenMezclado() else null
    val donde = if (despues) actual + 1 else n
    aplicando = true
    try {
      jugador.addMediaItems(donde, items)
      if (orden != null && orden.size == n) {
        val nuevo = ordenConInsertadas(orden, actual, donde, items.size, despues)
        jugador.setShuffleOrder(DefaultShuffleOrder(nuevo, Random.nextLong()))
      }
    } finally {
      aplicando = false
    }
    alCambiar()
  }

  private fun ordenMezclado(): IntArray {
    val t = jugador.currentTimeline
    val orden = ArrayList<Int>(t.windowCount)
    var i = t.getFirstWindowIndex(true)
    while (i != C.INDEX_UNSET && orden.size < t.windowCount) {
      orden += i
      i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
    }
    return orden.toIntArray()
  }

  override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
    val actual = jugador.currentMediaItemIndex
    val t = jugador.currentTimeline
    if (modo == Modo.ALEATORIO && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !t.isEmpty) {
      val vuelta = terminoLaVuelta(indiceAnterior, actual, t.getLastWindowIndex(true), t.getFirstWindowIndex(true))
      if (vuelta) mezclarDesdeLaActual()
    }
    indiceAnterior = actual
    alCambiar()
  }

  override fun onPlaybackStateChanged(playbackState: Int) {
    // En orden: al terminar la cola queda lista la primera canción, en pausa.
    if (playbackState == Player.STATE_ENDED && modo == Modo.EN_ORDEN && jugador.mediaItemCount > 0) {
      jugador.pause()
      jugador.seekToDefaultPosition(0)
    }
  }

  override fun onIsPlayingChanged(isPlaying: Boolean) {
    if (isPlaying) fallas.sono()
  }

  override fun onPlayerError(error: PlaybackException) {
    when (paradaDe(error.errorCode, esEnLinea(jugador.currentMediaItem?.mediaId))) {
      // Sin internet, o con datos móviles y el ajuste apagado, no es que la canción falle: la
      // siguiente en línea tampoco sonaría. Se queda donde iba y la pantalla avisa; ▶ sigue.
      Parada.SOLO_CON_WIFI ->
        if (yaHayWifi()) {
          manejador.removeCallbacks(reanudar)
          manejador.post(reanudar)
        }
      // YouTube pidió una pausa: al terminar vuelve a probar sola (suena si se había pedido ▶).
      // Si entretanto se tocó otra cosa, el reproductor ya no está parado y no pasa nada.
      Parada.YOUTUBE_PIDE_COMPROBAR -> {
        val hasta = pausaHasta() ?: return
        manejador.removeCallbacks(reanudarTrasPausa)
        manejador.postDelayed(reanudarTrasPausa, (hasta - System.currentTimeMillis()).coerceAtLeast(0) + 3_000)
      }
      Parada.SIN_INTERNET,
      Parada.LENTA -> Unit
      Parada.FALLA ->
        if (fallas.fallo(jugador.mediaItemCount)) {
          manejador.removeCallbacks(saltar)
          manejador.postDelayed(saltar, 1_200)
        }
    }
  }

  /** Vuelve a cargar la que se paró donde iba, y suena si se había pedido ▶. */
  private val reanudar = Runnable { jugador.prepare() }

  /** Lo mismo al terminar la pausa de YouTube, si sigue parado por eso. */
  private val reanudarTrasPausa = Runnable {
    val error = jugador.playerError ?: return@Runnable
    if (paradaDe(error.errorCode, esEnLinea(jugador.currentMediaItem?.mediaId)) == Parada.YOUTUBE_PIDE_COMPROBAR) jugador.prepare()
  }

  private fun saltarLaQueFallo() {
    if (jugador.mediaItemCount == 0) return
    if (jugador.hasNextMediaItem()) jugador.seekToNextMediaItem()
    else jugador.seekToDefaultPosition(jugador.currentTimeline.getFirstWindowIndex(jugador.shuffleModeEnabled))
    jugador.prepare()
    jugador.play()
  }
}
