package io.github.camilo13.tonada.importar

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.util.Locale

/**
 * Lee los comentarios de un .opus («TITLE=…», «PURL=…»), que Android no muestra: los
 * detalles los usan para decir de qué video de YouTube salió. Solo lee hasta OpusTags, que
 * está al principio; la carátula (METADATA_BLOCK_PICTURE) se salta sin abrirla.
 */
object LectorOpus {
  /** Una carátula grande cabe de sobra; más que esto no es un .opus normal. */
  private const val MAXIMO = 16 * 1024 * 1024

  /** Las claves en mayúsculas. Vacío si no es un Ogg Opus o está roto. */
  fun etiquetas(entrada: InputStream): Map<String, String> =
    try {
      comentarios(segundoPaquete(entrada))
    } catch (e: IOException) {
      emptyMap()
    } catch (e: IllegalArgumentException) {
      emptyMap()
    }

  /** OpusHead es el primer paquete y OpusTags el segundo; este puede ocupar varias páginas. */
  private fun segundoPaquete(entrada: InputStream): ByteArray {
    var paquete = 0
    val actual = ByteArrayOutputStream()
    while (true) {
      val cabecera = leer(entrada, 27)
      require(String(cabecera, 0, 4, Charsets.US_ASCII) == "OggS") { "No es Ogg" }
      val segmentos = leer(entrada, cabecera[26].toInt() and 0xFF)
      for (s in segmentos) {
        val largo = s.toInt() and 0xFF
        val datos = leer(entrada, largo)
        if (paquete == 1) {
          actual.write(datos)
          require(actual.size() <= MAXIMO) { "Demasiado grande" }
        }
        // Un segmento de menos de 255 cierra el paquete.
        if (largo < 255) {
          if (paquete == 1) return actual.toByteArray()
          paquete++
        }
      }
    }
  }

  private fun comentarios(p: ByteArray): Map<String, String> {
    require(p.size >= 16 && String(p, 0, 8, Charsets.US_ASCII) == "OpusTags") { "Sin OpusTags" }
    var i = 8
    fun entero(): Int {
      require(i + 4 <= p.size) { "Cortado" }
      val v = (p[i].toInt() and 0xFF) or ((p[i + 1].toInt() and 0xFF) shl 8) or ((p[i + 2].toInt() and 0xFF) shl 16) or ((p[i + 3].toInt() and 0xFF) shl 24)
      i += 4
      require(v >= 0) { "Cortado" }
      return v
    }
    /** Un largo en bytes: lo que dice tiene que caber en lo que queda. */
    fun largo(): Int = entero().also { require(i + it <= p.size) { "Cortado" } }
    // El nombre de quien lo hizo se salta. (Primero el largo: «i += largo()» leería i antes.)
    val vendedor = largo()
    i += vendedor
    val cuantos = entero()
    val resultado = LinkedHashMap<String, String>()
    repeat(cuantos) {
      val n = largo()
      // La clave va antes del «=»; la carátula no se convierte en texto.
      val igual = (i until i + n).firstOrNull { p[it] == '='.code.toByte() }
      if (igual != null) {
        val clave = String(p, i, igual - i, Charsets.US_ASCII).uppercase(Locale.ROOT)
        if (clave != "METADATA_BLOCK_PICTURE" && clave !in resultado) {
          resultado[clave] = String(p, igual + 1, i + n - igual - 1, Charsets.UTF_8)
        }
      }
      i += n
    }
    return resultado
  }

  private fun leer(entrada: InputStream, n: Int): ByteArray {
    val b = ByteArray(n)
    var hechos = 0
    while (hechos < n) {
      val r = entrada.read(b, hechos, n - hechos)
      if (r < 0) throw EOFException()
      hechos += r
    }
    return b
  }
}
