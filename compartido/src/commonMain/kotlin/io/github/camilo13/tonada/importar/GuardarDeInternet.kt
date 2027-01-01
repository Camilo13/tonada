package io.github.camilo13.tonada.importar

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.DesdeNombre
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.buscandoEnYouTube
import io.github.camilo13.tonada.reglas.textoEnPausa
import io.github.camilo13.tonada.reglas.tituloParaBuscar
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import kotlinx.coroutines.delay

/**
 * Cómo va lo que se está bajando de YouTube, para la tarjeta de arriba del reproductor. [nota] va
 * debajo si pasa algo («La conexión está lenta, sigo intentando…»).
 */
data class Bajada(val texto: String, val fraccion: Float?, val nota: String? = null)

/** Lo que pasó con un video: guardado, ya estaba, o por qué no se pudo. */
sealed interface Resultado {
  /** [esEsta] la reconoce en la biblioteca, ya leída otra vez. [video] es de dónde salió. */
  class Guardada(val esEsta: (Cancion) -> Boolean, val titulo: String, val video: String) : Resultado

  /** Ya hay una con el mismo audio: se pregunta antes de bajarla. [titulo] es el del video. */
  data class Tenia(val cancion: Cancion, val titulo: String) : Resultado

  /**
   * [sigueEnPausa]: YouTube pidió otra pausa después de esperar dos; ahí se deja. [deSpotify]: lo
   * que falló fue leer la canción en Spotify, no YouTube.
   */
  data class Fallo(val motivo: Motivo, val titulo: String?, val sigueEnPausa: Boolean = false, val deSpotify: Boolean = false) : Resultado

  /** La canción de Spotify no está en YouTube Music (ninguna se llama igual y dura lo mismo). */
  data class NoEsta(val titulo: String) : Resultado

  data object SinEspacio : Resultado
}

/**
 * Guardar en tu música una canción de YouTube o de Spotify, igual en todos los aparatos: cuándo se
 * espera, qué se pregunta y qué se dice. Bajar el audio y escribirlo ([intentar]) es de cada uno.
 */
abstract class GuardarDeInternet(
  private val leerDeSpotify: suspend (EnlaceDeSpotify) -> DeSpotify,
  private val enYouTube: SpotifyEnYouTube,
  /** Hasta cuándo va la pausa que pidió YouTube, o null si no hay. */
  private val pausaHasta: () -> Long?,
  /** «5:32 p. m.», como la dice este aparato. */
  private val hora: (Long) -> String,
  protected val avance: (Bajada?) -> Unit,
) {
  /**
   * Si YouTube pide una pausa, se espera a que termine y se sigue sola (hasta dos pausas: la de 10
   * y la de 30 minutos). La tarjeta dice a qué hora.
   */
  suspend fun guardar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre? = null): Resultado {
    var pausas = 0
    while (true) {
      val r = intentar(id, conocidas, forzar, nombre)
      val hasta = pausaHasta()
      if (r !is Resultado.Fallo || r.motivo != Motivo.ROBOT || hasta == null) return r
      if (++pausas > PAUSAS) return Resultado.Fallo(Motivo.ROBOT, r.titulo, sigueEnPausa = true)
      avance(Bajada(textoEnPausa(r.titulo, hora(hasta)), null))
      // Un poco después de la hora, para no llegar justo antes.
      delay(hasta - ahoraMs() + 3_000)
    }
  }

  /**
   * Lo que se le pide a YouTube con [pedir] (buscar la de Spotify): si YouTube pidió una pausa, se
   * espera como en [guardar], hasta dos, en vez de fallar enseguida.
   *
   * @throws NoSePudo lo de [pedir], si no es una pausa o si ya fueron dos.
   */
  private suspend fun <T> esperandoLasPausas(titulo: String?, pedir: suspend () -> T): T {
    var pausas = 0
    while (true) {
      try {
        return pedir()
      } catch (e: NoSePudo) {
        val hasta = pausaHasta()
        if (e.motivo != Motivo.ROBOT || hasta == null || ++pausas > PAUSAS) throw e
        avance(Bajada(textoEnPausa(titulo, hora(hasta)), null))
        delay(hasta - ahoraMs() + 3_000)
      }
    }
  }

  /**
   * Una canción de Spotify: su nombre, artista y duración (de [ya], o de la página de Spotify si
   * llegó por su enlace), si ya la tienes, la misma en YouTube Music y la bajada de esa.
   */
  suspend fun guardarDeSpotify(id: String, ya: CancionDeSpotify?, conocidas: List<Cancion>, forzar: Boolean): Resultado {
    val c =
      ya?.takeIf { it.duracionMs > 0 }
        ?: try {
          leerDeSpotify(EnlaceDeSpotify(TipoDeSpotify.CANCION, id)).canciones.first()
        } catch (e: NoSePudo) {
          return Resultado.Fallo(e.motivo, null, deSpotify = true)
        }
    // En toda la música, como con los videos: antes de gastar una búsqueda en YouTube.
    if (!forzar) parecida(conocidas, tituloParaBuscar(c.titulo), c.duracionMs)?.let { return Resultado.Tenia(it, c.titulo) }
    avance(Bajada(buscandoEnYouTube(c.titulo), null))
    val e =
      try {
        esperandoLasPausas(c.titulo) { enYouTube.video(c) }
      } catch (x: NoSePudo) {
        return Resultado.Fallo(x.motivo, c.titulo, sigueEnPausa = x.motivo == Motivo.ROBOT && pausaHasta() != null)
      } ?: return Resultado.NoEsta(c.titulo)
    return guardar(e.id, conocidas, forzar, DesdeNombre(c.titulo, c.artista))
  }

  /** Una vez, sin esperar las pausas. [nombre]: el que trae Spotify, si la canción llegó de ahí; si no, el que dice el video. */
  protected abstract suspend fun intentar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre?): Resultado

  private companion object {
    const val PAUSAS = 2
  }
}
