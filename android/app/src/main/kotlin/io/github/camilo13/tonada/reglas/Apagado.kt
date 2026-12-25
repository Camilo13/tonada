package io.github.camilo13.tonada.reglas

import kotlin.math.ceil
import kotlin.math.max

/**
 * El temporizador para apagar la música, como en la web (js/reproductor.js): a cierta hora
 * ([finMs], la hora del reloj en milisegundos) o al terminar la canción que suena.
 */
data class Apagado(val finMs: Long = 0, val alTerminar: Boolean = false) {
  val activo: Boolean
    get() = alTerminar || finMs > 0

  private fun restante(ahora: Long) = max(0L, finMs - ahora)

  /** Lo que dice el botón del reproductor grande. */
  fun boton(ahora: Long): String =
    when {
      alTerminar -> "Al terminar"
      finMs > 0 -> "${max(1, ceil(restante(ahora) / 60_000.0).toInt())} min"
      else -> "Apagar"
    }

  /** Lo que dice debajo del título del menú. */
  fun explicacion(ahora: Long): String =
    when {
      alTerminar -> "Se detendrá al terminar esta canción"
      finMs > 0 -> "Se detendrá en ${ceil(restante(ahora) / 60_000.0).toInt()} min"
      else -> "La música baja despacio y se detiene sola"
    }

  companion object {
    /** Los minutos que se pueden elegir. */
    val OPCIONES = listOf(15, 30, 45, 60, 90)

    fun textoOpcion(minutos: Int): String =
      when {
        minutos < 60 -> "En $minutos minutos"
        minutos == 60 -> "En 1 hora"
        else -> "En 1 hora y media"
      }

    /** Cuánto tarda la música en bajar hasta callarse: 20 pasos de un cuarto de segundo. */
    const val PASOS_AL_BAJAR = 20
    const val MS_POR_PASO = 250L
  }
}
