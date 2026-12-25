package io.github.camilo13.tonada.reproductor

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import io.github.camilo13.tonada.reglas.umbralDeEscucha
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Cuenta una canción como escuchada cuando lleva sonando 30 s (o la mitad, si es más corta),
 * sumando el tiempo real que sonó: adelantar no cuenta, y pausar no pierde lo que ya sonó. De
 * aquí salen «Escuchadas hace poco» y «Las que más escuchas». Nada de esto sale del celular.
 */
class ContadorDeEscuchas(
  private val jugador: Player,
  private val alcance: CoroutineScope,
  private val duracionDe: (String) -> Long,
  private val alContar: (String) -> Unit,
) : Player.Listener {
  private var id: String? = null
  private var sonado = 0L
  private var desde = 0L
  private var contada = false
  private var espera: Job? = null

  init {
    jugador.addListener(this)
    empezar(jugador.currentMediaItem)
  }

  fun soltar() {
    espera?.cancel()
    jugador.removeListener(this)
  }

  override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
    // Si solo cambió su nombre (la misma canción, que sigue sonando), no es otra escucha.
    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId == id && jugador.currentPosition > 0) return
    // También al repetir la misma canción: cada vuelta cuenta.
    empezar(mediaItem)
  }

  override fun onIsPlayingChanged(isPlaying: Boolean) {
    if (isPlaying) {
      desde = SystemClock.elapsedRealtime()
      programar()
    } else {
      acumular()
      espera?.cancel()
    }
  }

  private fun empezar(item: MediaItem?) {
    espera?.cancel()
    id = item?.mediaId
    sonado = 0
    contada = false
    desde = if (jugador.isPlaying) SystemClock.elapsedRealtime() else 0
    programar()
  }

  private fun acumular() {
    if (desde > 0) sonado += SystemClock.elapsedRealtime() - desde
    desde = 0
  }

  private fun programar() {
    val actual = id ?: return
    if (contada || !jugador.isPlaying) return
    val corriendo = if (desde > 0) SystemClock.elapsedRealtime() - desde else 0
    val falta = umbralDeEscucha(duracionDe(actual)) - sonado - corriendo
    espera?.cancel()
    espera =
      alcance.launch {
        delay(falta.coerceAtLeast(0))
        if (id == actual && !contada) {
          contada = true
          alContar(actual)
        }
      }
  }
}
