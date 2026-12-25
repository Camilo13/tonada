package io.github.camilo13.tonada.reglas

/**
 * Si una canción no suena (archivo dañado o borrado) se pasa a la siguiente, pero sin quedarse
 * en un bucle: después de 3 fallas seguidas se para. Cuando una canción suena bien, se vuelve a
 * contar desde cero (js/reproductor.js, evento «error»).
 */
class ContadorDeFallas(private val maximo: Int = 3) {
  var seguidas = 0
    private set

  /** Anota una falla y dice si todavía vale la pena saltar a la siguiente. */
  fun fallo(cancionesEnLaCola: Int): Boolean {
    seguidas++
    return seguidas < maximo && cancionesEnLaCola > 1
  }

  fun sono() {
    seguidas = 0
  }
}
