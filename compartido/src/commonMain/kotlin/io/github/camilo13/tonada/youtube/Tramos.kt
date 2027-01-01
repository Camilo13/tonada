package io.github.camilo13.tonada.youtube

/** Qué partes de un archivo ya llegaron. Los tramos van de un byte (incluido) a otro (sin incluir). */
class Tramos {
  /** En orden, y nunca se tocan entre ellos. Son pocos: se juntan apenas llega lo que había en medio. */
  private val tramos = ArrayList<Tramo>()

  private class Tramo(val desde: Long, val hasta: Long)

  fun agregar(desde: Long, hasta: Long) {
    if (hasta <= desde) return
    val juntos = tramos.filter { it.desde <= hasta && it.hasta >= desde }
    tramos.removeAll(juntos)
    val nuevo = Tramo(minOf(desde, juntos.firstOrNull()?.desde ?: desde), maxOf(hasta, juntos.lastOrNull()?.hasta ?: hasta))
    tramos.add(tramos.count { it.desde < nuevo.desde }, nuevo)
  }

  /** Cuántos bytes han llegado. */
  fun cuanto(): Long = tramos.sumOf { it.hasta - it.desde }

  /** Hasta dónde se puede leer seguido desde [desde]; el mismo [desde] si ese byte no ha llegado. */
  fun hasta(desde: Long): Long = tramos.firstOrNull { desde in it.desde until it.hasta }?.hasta ?: desde

  /** Dónde empieza el que sigue después de [desde], si hay. */
  fun siguiente(desde: Long): Long? = tramos.firstOrNull { it.desde > desde }?.desde

  /** El primer byte que falta de [desde] en adelante, o null si de ahí hasta [total] está todo. */
  fun falta(desde: Long, total: Long?): Long? = hasta(desde).takeIf { total == null || it < total }
}
