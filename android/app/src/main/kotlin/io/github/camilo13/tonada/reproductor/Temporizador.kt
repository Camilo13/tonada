package io.github.camilo13.tonada.reproductor

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import io.github.camilo13.tonada.reglas.Apagado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * El temporizador para apagar la música, traducido de js/reproductor.js. Vive en el servicio:
 * sigue contando con la pantalla apagada o con Tonada cerrada.
 * - A cierta hora: la música baja despacio en 5 segundos y se pausa.
 * - Al terminar la canción: se pausa justo al final y deja lista la siguiente, para seguir
 *   donde iba al darle play.
 */
@OptIn(UnstableApi::class)
class Temporizador(
  private val jugador: ExoPlayer,
  private val alcance: CoroutineScope,
  private val alCambiar: (Apagado) -> Unit,
) : Player.Listener {
  var estado = Apagado()
    private set

  private var cuenta: Job? = null
  private var bajando: Job? = null

  init {
    jugador.addListener(this)
  }

  fun programar(minutos: Int) {
    quitar(avisar = false)
    val ms = minutos * 60_000L
    estado = Apagado(finMs = System.currentTimeMillis() + ms)
    cuenta =
      alcance.launch {
        delay(ms)
        apagarSuave()
      }
    alCambiar(estado)
  }

  fun alTerminarLaCancion() {
    quitar(avisar = false)
    estado = Apagado(alTerminar = true)
    jugador.pauseAtEndOfMediaItems = true
    alCambiar(estado)
  }

  fun quitar(avisar: Boolean = true) {
    cuenta?.cancel()
    cuenta = null
    jugador.pauseAtEndOfMediaItems = false
    estado = Apagado()
    if (avisar) alCambiar(estado)
  }

  private fun apagarSuave() {
    quitar()
    if (bajando?.isActive == true) return
    bajando =
      alcance.launch {
        val volumen = jugador.volume
        try {
          for (paso in 1..Apagado.PASOS_AL_BAJAR) {
            delay(Apagado.MS_POR_PASO)
            jugador.volume = volumen * (1 - paso / Apagado.PASOS_AL_BAJAR.toFloat())
          }
          jugador.pause()
        } finally {
          jugador.volume = volumen
        }
      }
  }

  override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
    if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM || !estado.alTerminar) return
    quitar()
    // Deja lista la siguiente, en pausa. Si era la última, se queda ahí.
    val t = jugador.currentTimeline
    if (t.isEmpty) return
    val siguiente = t.getNextWindowIndex(jugador.currentMediaItemIndex, Player.REPEAT_MODE_OFF, jugador.shuffleModeEnabled)
    if (siguiente != C.INDEX_UNSET) jugador.seekToDefaultPosition(siguiente)
  }

  fun soltar() {
    cuenta?.cancel()
    bajando?.cancel()
    jugador.removeListener(this)
  }
}
