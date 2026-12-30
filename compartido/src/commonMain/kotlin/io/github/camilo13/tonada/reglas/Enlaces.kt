package io.github.camilo13.tonada.reglas

/** Un enlace https partido en lo que hace falta para decidir si se abre. */
internal data class Enlace(val servidor: String, val camino: String)

/**
 * Sin usuario, sin puerto y sin nada raro en el servidor: lo que no tenga esta forma exacta no se
 * abre, así ningún programa lo entiende de otra manera.
 */
private val HTTPS = Regex("https://([A-Za-z0-9.-]+)(/[^\\s\\\\?#]*)?(?:[?#][^\\s\\\\]*)?")

internal fun enlaceHttps(texto: String): Enlace? = HTTPS.matchEntire(texto)?.let { Enlace(it.groupValues[1].lowercase(), it.groupValues[2]) }

/** «https%3A%2F%2Fopen.spotify.com» → «https://open.spotify.com». null si viene mal escrito. */
internal fun sinPorcentajes(texto: String): String? {
  if ('%' !in texto && '+' !in texto) return texto
  val salida = StringBuilder(texto.length)
  var i = 0
  while (i < texto.length) {
    when (val c = texto[i]) {
      '+' -> salida.append(' ').also { i++ }
      '%' -> {
        // Una letra con tilde son varios bytes seguidos: se juntan antes de leerlos.
        val bytes = mutableListOf<Byte>()
        while (i < texto.length && texto[i] == '%') {
          if (i + 3 > texto.length) return null
          val alto = texto[i + 1].digitToIntOrNull(16) ?: return null
          val bajo = texto[i + 2].digitToIntOrNull(16) ?: return null
          bytes += (alto * 16 + bajo).toByte()
          i += 3
        }
        salida.append(bytes.toByteArray().decodeToString())
      }
      else -> salida.append(c).also { i++ }
    }
  }
  return salida.toString()
}
