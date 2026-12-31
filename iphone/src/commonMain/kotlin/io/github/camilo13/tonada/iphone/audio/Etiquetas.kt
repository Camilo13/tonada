package io.github.camilo13.tonada.iphone.audio

import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/** Lo que dice un audio de sí mismo. */
class Etiquetas(
  val titulo: String? = null,
  val artista: String? = null,
  val album: String? = null,
  val pista: Int? = null,
  val duracionMs: Long = 0,
  val caratula: ByteArray? = null,
  /** El enlace de donde lo bajó Tonada. */
  val enlace: String? = null,
)

/** Las de un .opus, que las lee Tonada. null si no es uno. */
fun FileSystem.etiquetasDeOpus(ruta: Path): Etiquetas? =
  try {
    val cabeza = source(ruta).buffer().use { OpusEnOgg(it).cabeza }
    val e = cabeza.etiquetas
    Etiquetas(
      titulo = e["TITLE"],
      artista = e["ARTIST"],
      album = e["ALBUM"],
      pista = e["TRACKNUMBER"]?.substringBefore('/')?.trim()?.toIntOrNull(),
      duracionMs = (ultimoGranulo(ruta) - cabeza.saltar).coerceAtLeast(0) / MUESTRAS_POR_MS,
      caratula = cabeza.caratula,
      enlace = e["PURL"],
    )
  } catch (_: IOException) {
    null
  }

/** Dónde termina el sonido, según la última página: está al final, así que no hay que leer todo el archivo. */
private fun FileSystem.ultimoGranulo(ruta: Path): Long {
  val tamano = metadata(ruta).size ?: return 0
  // Una página no pasa de 65 307 bytes.
  val desde = (tamano - COLA).coerceAtLeast(0)
  val cola = openReadOnly(ruta).use { a -> a.source(desde).buffer().use { it.readByteArray() } }
  for (i in cola.size - CABEZA_DE_PAGINA downTo 0) {
    if (cola[i] != 'O'.code.toByte() || cola[i + 1] != 'g'.code.toByte() || cola[i + 2] != 'g'.code.toByte() || cola[i + 3] != 'S'.code.toByte()) continue
    val granulo = Buffer().write(cola, i + 6, 8).readLongLe()
    // -1: en esa página no termina ningún paquete.
    if (granulo >= 0) return granulo
  }
  return 0
}

private const val COLA = 70_000L
private const val CABEZA_DE_PAGINA = 27
private const val MUESTRAS_POR_MS = 48L
