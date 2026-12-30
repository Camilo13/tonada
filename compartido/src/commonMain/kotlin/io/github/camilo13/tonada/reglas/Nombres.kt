package io.github.camilo13.tonada.reglas

/*
 * Cuándo dos nombres son de la misma canción, aunque uno venga de Snaptube, otro de YouTube y otro
 * de Spotify.
 */

private val GUION_DE_TITULO = Regex("\\s+[-–—]\\s+")
private val ENTRE_SIGNOS = Regex("[(\\[][^)\\]]*[)\\]]")
private val NO_LETRAS = Regex("[^\\p{L}\\p{N}]+")

/** El título para comparar: sin tildes, mayúsculas, lo que va entre paréntesis ni signos. */
private fun claveDeTitulo(t: String): String = NO_LETRAS.replace(normalizar(ENTRE_SIGNOS.replace(t, " ")), " ").trim()

/** El título entero y cada lado de sus guiones: «Por Que Me Haces Llorar - Grupo X» trae los tres. */
fun clavesDe(t: String): Set<String> =
  (listOf(t) + t.split(GUION_DE_TITULO)).map(::claveDeTitulo).filter { it.isNotEmpty() }.toSet()

/**
 * Si dos nombres son de la misma canción (sin mirar la duración): el nombre entero de uno es el
 * otro o uno de sus lados del guion. «Aventura - La Boda» es «La Boda», pero «Me Voy - Live» no es
 * «José - Live» aunque los dos terminen igual (eso «parecida» lo deja pasar porque también pide la
 * misma duración).
 */
fun mismoNombre(a: String, b: String): Boolean {
  val enteroA = claveDeTitulo(a)
  val enteroB = claveDeTitulo(b)
  return enteroA.isNotEmpty() && enteroB.isNotEmpty() && (enteroA in clavesDe(b) || enteroB in clavesDe(a))
}
