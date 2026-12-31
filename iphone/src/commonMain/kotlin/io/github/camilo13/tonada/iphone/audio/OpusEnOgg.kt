package io.github.camilo13.tonada.iphone.audio

import kotlin.io.encoding.Base64
import okio.Buffer
import okio.BufferedSource
import okio.EOFException
import okio.IOException

/** Lo que dice un .opus al principio. [saltar]: las muestras de relleno del comienzo, que no se oyen. */
class CabezaDeOpus(val canales: Int, val saltar: Int, val etiquetas: Map<String, String>, val caratula: ByteArray?)

/**
 * Lee un .opus (Opus dentro de Ogg, RFC 7845), que es como Tonada guarda la música. El iPhone sabe
 * oír Opus, pero no abrir Ogg: por eso se lee aquí. Sirve para las etiquetas, la carátula y la duración, y
 * para pasar el sonido a otro envase ([aCaf]).
 *
 * Los paquetes se leen en orden y de a uno. Todo lo que no tenga sentido sale como [IOException].
 */
class OpusEnOgg(private val fuente: BufferedSource) {
  /** Hasta qué muestra (a 48 kHz) llega lo leído, según la última página. Al terminar, dice cuánto dura. */
  var granulo = 0L
    private set

  private var largos = ByteArray(0)
  private var siguiente = 0

  val cabeza: CabezaDeOpus

  init {
    val primera = paquete() ?: throw IOException("Vacío")
    if (primera.size < 19 || !primera.empieza("OpusHead")) throw IOException("No es Opus")
    val canales = primera[9].toInt() and 0xFF
    // Más de dos canales van en varios sonidos a la vez: no es música de la de aquí.
    if (canales !in 1..2 || primera[18].toInt() != 0) throw IOException("Opus de $canales canales")
    val tags = paquete() ?: throw IOException("Sin etiquetas")
    val (etiquetas, caratula) = comentarios(tags)
    cabeza = CabezaDeOpus(canales, (primera[10].toInt() and 0xFF) or ((primera[11].toInt() and 0xFF) shl 8), etiquetas, caratula)
    granulo = 0
  }

  /** El paquete que sigue, o null si ya no hay. Un archivo cortado termina en el último entero. */
  fun paquete(): ByteArray? {
    val junto = Buffer()
    try {
      while (true) {
        if (siguiente == largos.size && !otraPagina()) return null
        while (siguiente < largos.size) {
          val largo = largos[siguiente++].toInt() and 0xFF
          junto.write(fuente, largo.toLong())
          if (junto.size > MAXIMO) throw IOException("Paquete demasiado grande")
          // Un pedazo de menos de 255 cierra el paquete.
          if (largo < 255) return junto.readByteArray()
        }
      }
    } catch (_: EOFException) {
      siguiente = largos.size
      return null
    }
  }

  private fun otraPagina(): Boolean {
    if (fuente.exhausted()) return false
    if (fuente.readUtf8(4) != "OggS") throw IOException("No es Ogg")
    fuente.skip(2)
    val hasta = fuente.readLongLe()
    fuente.skip(12)
    val cuantos = fuente.readByte().toInt() and 0xFF
    largos = fuente.readByteArray(cuantos.toLong())
    siguiente = 0
    // -1: en esta página no termina ningún paquete.
    if (hasta >= 0) granulo = hasta
    return true
  }

  private companion object {
    /** Una carátula grande cabe de sobra. */
    const val MAXIMO = 16L * 1024 * 1024
  }
}

private fun ByteArray.empieza(texto: String) = size >= texto.length && texto.indices.all { this[it].toInt() == texto[it].code }

/** Los comentarios («TITLE=…»), con la clave en mayúsculas, y la carátula, que viene en uno de ellos. */
private fun comentarios(paquete: ByteArray): Pair<Map<String, String>, ByteArray?> {
  if (!paquete.empieza("OpusTags")) throw IOException("Sin etiquetas")
  val b = Buffer().write(paquete, 8, paquete.size - 8)
  val todos = LinkedHashMap<String, String>()
  var caratula: ByteArray? = null
  try {
    b.skip(b.largo())
    repeat(b.readIntLe().coerceAtLeast(0)) {
      val c = b.readUtf8(b.largo())
      val clave = c.substringBefore('=', "").uppercase()
      when {
        clave == "METADATA_BLOCK_PICTURE" -> if (caratula == null) caratula = imagenDe(c.substringAfter('='))
        clave.isNotEmpty() && clave !in todos -> todos[clave] = c.substringAfter('=')
      }
    }
  } catch (_: EOFException) {
    // Cortadas: sirven las que se alcanzaron a leer.
  }
  return todos to caratula
}

private fun Buffer.largo(): Long = readIntLe().toLong().also { if (it !in 0..size) throw EOFException() }

/** El bloque de imagen de FLAC, en base 64: tipo, formato, descripción, medidas y los bytes. */
private fun imagenDe(texto: String): ByteArray? =
  try {
    val b = Buffer().write(Base64.decode(texto.trim()))
    b.skip(4)
    b.skip(b.readInt().toLong())
    b.skip(b.readInt().toLong())
    b.skip(16)
    b.readByteArray(b.readInt().toLong())
  } catch (_: IllegalArgumentException) {
    null
  } catch (_: EOFException) {
    null
  }

/** Cuántas muestras (a 48 kHz) trae un paquete de Opus, según sus primeros bytes (RFC 6716, 3.1). */
internal fun muestrasDe(paquete: ByteArray): Int {
  if (paquete.isEmpty()) return 0
  val toc = paquete[0].toInt() and 0xFF
  val config = toc shr 3
  val porTrama =
    when {
      config < 12 -> intArrayOf(480, 960, 1920, 2880)[config and 3]
      config < 16 -> intArrayOf(480, 960)[config and 1]
      else -> intArrayOf(120, 240, 480, 960)[config and 3]
    }
  val tramas =
    when (toc and 3) {
      0 -> 1
      1,
      2 -> 2
      else -> if (paquete.size < 2) 0 else paquete[1].toInt() and 0x3F
    }
  return porTrama * tramas
}
