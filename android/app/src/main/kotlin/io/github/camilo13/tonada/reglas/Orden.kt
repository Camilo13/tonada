package io.github.camilo13.tonada.reglas

import kotlin.random.Random

/**
 * Un orden aleatorio de las posiciones 0 a n-1 que empieza por [primera]. Así, al prender el
 * aleatorio, la canción que suena sigue sonando y después vienen todas las demás, mezcladas
 * (mezclarCola en js/reproductor.js).
 */
fun ordenQueEmpiezaPor(primera: Int, n: Int, azar: Random = Random.Default): IntArray {
  require(n > 0) { "La cola está vacía" }
  require(primera in 0 until n) { "La posición $primera no está en la cola de $n" }
  val resto = (0 until n).filter { it != primera }.shuffled(azar)
  return (listOf(primera) + resto).toIntArray()
}

/**
 * ¿Se acabó una vuelta del aleatorio? Pasa cuando la canción que terminó era la última del
 * orden mezclado y la que empieza es la primera. Ahí se vuelve a mezclar, porque en Tonada el
 * aleatorio nunca se acaba.
 */
fun terminoLaVuelta(anterior: Int, actual: Int, ultimaDelOrden: Int, primeraDelOrden: Int): Boolean =
  anterior == ultimaDelOrden && actual == primeraDelOrden && anterior != actual

/**
 * El orden mezclado después de meter [cuantas] canciones en la posición [donde] de la cola: las
 * que ya estaban conservan su orden y las nuevas suenan justo después de la actual
 * ([despues]) o al final, como en reproducirSiguiente y agregarACola de js/reproductor.js.
 */
fun ordenConInsertadas(orden: IntArray, actual: Int, donde: Int, cuantas: Int, despues: Boolean): IntArray {
  val corridas = orden.map { if (it >= donde) it + cuantas else it }.toMutableList()
  val nuevas = (donde until donde + cuantas).toList()
  val i = if (despues) corridas.indexOf(if (actual >= donde) actual + cuantas else actual) + 1 else corridas.size
  corridas.addAll(i.coerceIn(0, corridas.size), nuevas)
  return corridas.toIntArray()
}
