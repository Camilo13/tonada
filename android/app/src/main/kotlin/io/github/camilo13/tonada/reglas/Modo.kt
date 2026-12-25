package io.github.camilo13.tonada.reglas

/**
 * Cómo sigue la música. Solo uno a la vez, como en la web (js/reproductor.js): prender uno
 * apaga los otros.
 */
enum class Modo(val nombre: String) {
  EN_ORDEN("En orden"),
  ALEATORIO("Aleatorio"),
  REPETIR_TODO("Repetir toda la cola"),
  REPETIR_UNA("Repetir esta canción");

  /** El botón de modo de la notificación y del mini reproductor: en orden → aleatorio → repetir esta. */
  fun siguienteEnBoton(): Modo =
    when (this) {
      EN_ORDEN -> ALEATORIO
      ALEATORIO -> REPETIR_UNA
      REPETIR_TODO -> REPETIR_UNA
      REPETIR_UNA -> EN_ORDEN
    }

  /**
   * El botón de aleatorio del reproductor grande: lo prende o lo apaga. Devuelve el modo nuevo
   * y qué se le dice a la persona (si prenderlo apagó la repetición, se dice).
   */
  fun alTocarAleatorio(): Pair<Modo, String> =
    if (this == ALEATORIO) EN_ORDEN to "En orden"
    else ALEATORIO to (if (this == EN_ORDEN) "Aleatorio" else "Aleatorio. Repetir se apagó")

  /** El botón de repetir del reproductor grande: apagado → toda la cola → esta canción → apagado. */
  fun alTocarRepetir(): Pair<Modo, String> {
    val nuevo =
      when (this) {
        EN_ORDEN,
        ALEATORIO -> REPETIR_TODO
        REPETIR_TODO -> REPETIR_UNA
        REPETIR_UNA -> EN_ORDEN
      }
    val texto =
      when (nuevo) {
        REPETIR_TODO -> "Repetir toda la cola"
        REPETIR_UNA -> "Repetir esta canción"
        else -> "Sin repetir"
      }
    return nuevo to if (this == ALEATORIO) "$texto. El aleatorio se apagó" else texto
  }

  companion object {
    /** Lo guardado por una versión anterior, o nada: queda en orden. */
    fun leer(nombre: String?): Modo = entries.firstOrNull { it.name == nombre } ?: EN_ORDEN

    /**
     * El modo que corresponde a lo que pidió un control externo (audífonos, carro, otra app)
     * que prendió el aleatorio o la repetición por su cuenta. Si quedaron los dos prendidos,
     * gana el último que se tocó, igual que en la web.
     */
    fun desdeControles(aleatorio: Boolean, repetir: Repetir, ultimoTocado: Control): Modo =
      when {
        aleatorio && repetir == Repetir.UNA ->
          if (ultimoTocado == Control.ALEATORIO) ALEATORIO else REPETIR_UNA
        aleatorio -> ALEATORIO
        repetir == Repetir.UNA -> REPETIR_UNA
        repetir == Repetir.TODO -> REPETIR_TODO
        else -> EN_ORDEN
      }
  }
}

enum class Repetir { NO, TODO, UNA }

enum class Control { ALEATORIO, REPETIR }
