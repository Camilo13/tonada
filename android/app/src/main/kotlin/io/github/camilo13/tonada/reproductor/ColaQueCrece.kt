package io.github.camilo13.tonada.reproductor

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/**
 * Lo de una lista de Spotify: cada canción hay que buscarla en YouTube Music, así que suena la
 * primera que se encuentra y las demás se van buscando mientras suena, siempre [POR_DELANTE] por
 * delante y no las 100 de una vez.
 *
 * Va en el alcance de la app con su propia conexión al reproductor: la de la pantalla se suelta
 * al apagarla o al salir de Tonada, y la cola tiene que seguir creciendo igual. Si ponen otra cosa
 * a sonar, se deja de buscar.
 */
class ColaQueCrece(private val contexto: Context, private val alcance: CoroutineScope) {
  @Volatile private var trabajo: Job? = null

  /**
   * [pasos] da cada canción lista para la cola, o null si no se encontró. [alNoHaber]: no se
   * encontró ninguna; [alFallar]: se dejó de buscar porque no se pudo (sin internet, pausa…).
   */
  fun empezar(pasos: List<suspend () -> MediaItem?>, origen: String, alNoHaber: () -> Unit, alFallar: (NoSePudo) -> Unit) {
    trabajo?.cancel()
    trabajo =
      alcance.launch(Dispatchers.Main) {
        val c = conectar() ?: return@launch
        try {
          armar(c, pasos, origen, alNoHaber)
        } catch (e: NoSePudo) {
          alFallar(e)
        } finally {
          c.release()
        }
      }
  }

  private suspend fun conectar(): MediaController? {
    val futuro = MediaController.Builder(contexto, SessionToken(contexto, ComponentName(contexto, TonadaService::class.java))).buildAsync()
    return try {
      futuro.await()
    } catch (e: CancellationException) {
      MediaController.releaseFuture(futuro)
      throw e
    } catch (_: Exception) {
      null
    }
  }

  private suspend fun armar(c: MediaController, pasos: List<suspend () -> MediaItem?>, origen: String, alNoHaber: () -> Unit) {
    var i = 0
    var primero: String? = null
    while (i < pasos.size && primero == null) {
      val item = pasos[i++]() ?: continue
      c.setPlaylistMetadata(MediaMetadata.Builder().setTitle(origen).build())
      c.setMediaItems(listOf(item), 0, 0)
      c.prepare()
      c.play()
      primero = item.mediaId
    }
    if (primero == null) {
      alNoHaber()
      return
    }
    while (i < pasos.size) {
      if (!esLaMisma(c, origen, primero)) return
      if (c.mediaItemCount - 1 - c.currentMediaItemIndex >= POR_DELANTE) {
        delay(2_000)
        continue
      }
      val item = pasos[i++]() ?: continue
      if (!esLaMisma(c, origen, primero)) return
      c.addMediaItem(item)
    }
  }

  /** Si lo que suena es todavía lo que empezó [empezar] (el mismo origen y la misma primera). */
  private fun esLaMisma(c: MediaController, origen: String, primero: String) =
    c.isConnected && c.mediaItemCount > 0 && c.playlistMetadata.title?.toString() == origen && c.getMediaItemAt(0).mediaId == primero

  private companion object {
    /** Las que se buscan en YouTube Music antes de que les toque sonar. */
    const val POR_DELANTE = 2
  }
}
