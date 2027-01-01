package io.github.camilo13.tonada.reproductor

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.youtube.Motivo

/** Lo que cuenta un [Sonido]. [cual] es el número que devolvió al abrir. */
sealed interface Aviso {
  data class Termino(val cual: Int) : Aviso

  /**
   * [motivo]: por qué no llegó, si venía de internet. null si el audio no sirve. [texto]: qué
   * decirle a la persona, si no es lo de siempre para ese motivo; las que siguen tampoco saldrían.
   */
  data class NoSuena(val cual: Int, val motivo: Motivo? = null, val texto: String? = null) : Aviso

  /** No hay por dónde sonar. [texto]: qué decirle a la persona. */
  data class SinParlantes(val texto: String) : Aviso
}

/**
 * Hacer sonar una canción a la vez: FFmpeg en el computador y lo de Apple en el iPhone. Las órdenes se
 * cumplen en el orden en que llegan, sin hacer esperar a quien las da.
 */
interface Sonido : AutoCloseable {
  /** Dónde va lo que se está oyendo. */
  val posicionMs: Long

  /** Está esperando que llegue de internet lo que sigue. */
  val cargando: Boolean

  /** De 0 a 1. */
  var volumen: Float

  /** Deja lista la canción en [desdeMs], sonando o en pausa. Devuelve su número, para los avisos. */
  fun abrir(c: Cancion, desdeMs: Long, sonar: Boolean): Int

  /** Lo mismo con el audio de un [video] de YouTube, que suena mientras llega. */
  fun abrirDeInternet(video: String, desdeMs: Long): Int

  /** Que vaya llegando el comienzo del que sigue. */
  fun prepararDeInternet(video: String)

  fun seguir()

  fun pausar()

  fun irA(ms: Long)

  /** Suelta la que estaba. */
  fun parar()
}
