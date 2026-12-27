package io.github.camilo13.tonada.reglas

/**
 * Qué parte se toma de una cola de [tamano] canciones si pasa de [maximo]: un tramo de [maximo]
 * con la elegida ([inicio]) en el medio, para que la que se tocó siempre quede. Sin elegida
 * ([inicio] menor que 0), desde el principio.
 */
fun tramoDeLaCola(tamano: Int, inicio: Int, maximo: Int): IntRange {
  if (tamano <= maximo) return 0 until tamano
  val desde = if (inicio < 0) 0 else (inicio - maximo / 2).coerceIn(0, tamano - maximo)
  return desde until desde + maximo
}
