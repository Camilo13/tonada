package io.github.camilo13.tonada.pc.internet

import java.util.TreeMap

/** Qué partes de un archivo ya llegaron. Los tramos van de un byte (incluido) a otro (sin incluir). */
class Tramos {
  /** Dónde empieza cada uno → dónde termina. Nunca se tocan entre ellos. */
  private val tramos = TreeMap<Long, Long>()

  fun agregar(desde: Long, hasta: Long) {
    if (hasta <= desde) return
    var inicio = desde
    var fin = hasta
    tramos.floorEntry(desde)?.let { (a, b) ->
      if (b >= desde) {
        inicio = a
        fin = maxOf(fin, b)
      }
    }
    while (true) {
      val (a, b) = tramos.ceilingEntry(inicio) ?: break
      if (a > fin) break
      fin = maxOf(fin, b)
      tramos.remove(a)
    }
    tramos[inicio] = fin
  }

  /** Cuántos bytes han llegado. */
  fun cuanto(): Long = tramos.entries.sumOf { it.value - it.key }

  /** Hasta dónde se puede leer seguido desde [desde]; el mismo [desde] si ese byte no ha llegado. */
  fun hasta(desde: Long): Long = tramos.floorEntry(desde)?.value?.takeIf { it > desde } ?: desde

  /** Dónde empieza el que sigue después de [desde], si hay. */
  fun siguiente(desde: Long): Long? = tramos.higherKey(desde)

  /** El primer byte que falta de [desde] en adelante, o null si de ahí hasta [total] está todo. */
  fun falta(desde: Long, total: Long?): Long? = hasta(desde).takeIf { total == null || it < total }
}
