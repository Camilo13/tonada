package io.github.camilo13.tonada.importar

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream
import java.util.Base64
import kotlin.random.Random

/** La carátula que va dentro del archivo, ya en JPEG. */
class ImagenDeCaratula(val jpeg: ByteArray, val ancho: Int, val alto: Int)

/**
 * Escribe un .opus (Opus dentro de Ogg, RFC 7845) con los paquetes tal cual llegan del WebM
 * de YouTube: sin volver a codificar, así que no pierde calidad y es rápido. Adentro van el
 * nombre, el artista y la carátula (OpusTags), que Android, Tonada y cualquier reproductor leen.
 *
 * El MediaMuxer de Android también escribe Ogg, pero sin etiquetas ni carátula y solo desde
 * Android 10: por eso se arma a mano. No usa nada de Android, para probarlo en el computador.
 */
class EscritorOpus(
  private val salida: OutputStream,
  cabecera: ByteArray,
  etiquetas: List<Pair<String, String>>,
  caratula: ImagenDeCaratula?,
) : Closeable {
  private val serie = Random.nextInt()
  private var numeroDePagina = 0
  private val lacing = ArrayList<Int>(255)
  private val cuerpo = ByteArrayOutputStream(8 * 1024)
  private var granuloDeLaPagina = -1L
  private var continua = false
  private var muestras = 0L
  private var paquetes = 0

  /** Las páginas de las cabeceras llevan granulo 0 aunque la de etiquetas ocupe varias (RFC 7845). */
  private var enCabeceras = true

  init {
    require(cabecera.size >= 19 && String(cabecera, 0, 8, Charsets.US_ASCII) == "OpusHead") { "No es una cabecera de Opus" }
    agregar(cabecera, 0)
    volcar(primera = true)
    agregar(paqueteDeEtiquetas(etiquetas, caratula), 0)
    volcar()
    enCabeceras = false
  }

  /** Un paquete de audio, en orden. */
  fun escribir(paquete: ByteArray) {
    if (paquete.isEmpty()) return
    // Páginas de unos 4 KB, como las de ffmpeg; la que lleva el final se escribe al cerrar.
    if (cuerpo.size() > 0 && cuerpo.size() + paquete.size > TAMANO_DE_PAGINA) volcar()
    muestras += muestrasDe(paquete)
    paquetes++
    agregar(paquete, muestras)
  }

  /** Cuánto dura lo escrito, en milisegundos (sin contar el relleno del principio). */
  val duracionMs: Long
    get() = muestras / 48

  override fun close() {
    check(paquetes > 0) { "No llegó audio" }
    volcar(ultima = true)
    salida.flush()
  }

  /** Mete un paquete en la página que se está armando; si no cabe, sigue en la siguiente. */
  private fun agregar(paquete: ByteArray, granuloAlFinal: Long) {
    var desde = 0
    var resto = paquete.size
    while (true) {
      if (lacing.size == 255) volcar()
      val trozo = minOf(255, resto)
      lacing += trozo
      cuerpo.write(paquete, desde, trozo)
      desde += trozo
      resto -= trozo
      // Un trozo de menos de 255 cierra el paquete (si mide justo 255×n, se cierra con un 0).
      if (trozo < 255) {
        granuloDeLaPagina = granuloAlFinal
        return
      }
    }
  }

  private fun volcar(primera: Boolean = false, ultima: Boolean = false) {
    if (lacing.isEmpty()) return
    val cabeza = ByteArray(27 + lacing.size)
    "OggS".toByteArray(Charsets.US_ASCII).copyInto(cabeza)
    cabeza[4] = 0
    cabeza[5] = ((if (continua) 1 else 0) or (if (primera) 2 else 0) or (if (ultima) 4 else 0)).toByte()
    escribirLe(cabeza, 6, if (enCabeceras) 0 else granuloDeLaPagina, 8)
    escribirLe(cabeza, 14, serie.toLong(), 4)
    escribirLe(cabeza, 18, numeroDePagina.toLong(), 4)
    cabeza[26] = lacing.size.toByte()
    lacing.forEachIndexed { i, n -> cabeza[27 + i] = n.toByte() }
    val datos = cuerpo.toByteArray()
    val crc = crcOgg(datos, crcOgg(cabeza, 0))
    escribirLe(cabeza, 22, crc.toLong() and 0xFFFFFFFFL, 4)
    salida.write(cabeza)
    salida.write(datos)
    continua = lacing.last() == 255
    lacing.clear()
    cuerpo.reset()
    granuloDeLaPagina = -1
    numeroDePagina++
  }

  companion object {
    private const val TAMANO_DE_PAGINA = 4096
    private const val VENDEDOR = "Tonada"

    /** Cuántas muestras (a 48 kHz) trae un paquete de Opus, según su primer byte (RFC 6716, 3.1). */
    fun muestrasDe(paquete: ByteArray): Int {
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
          1, 2 -> 2
          else -> if (paquete.size < 2) 0 else paquete[1].toInt() and 0x3F
        }
      return porTrama * tramas
    }

    /** OpusTags: el nombre de quien lo hizo y los comentarios «CLAVE=valor» (y la carátula). */
    fun paqueteDeEtiquetas(etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?): ByteArray {
      val comentarios = etiquetas.filter { it.second.isNotBlank() }.map { (clave, valor) -> "$clave=${valor.trim()}" }.toMutableList()
      if (caratula != null) comentarios += "METADATA_BLOCK_PICTURE=" + Base64.getEncoder().encodeToString(bloqueDeImagen(caratula))
      val b = ByteArrayOutputStream()
      b.write("OpusTags".toByteArray(Charsets.US_ASCII))
      val vendedor = VENDEDOR.toByteArray(Charsets.UTF_8)
      b.write(le32(vendedor.size))
      b.write(vendedor)
      b.write(le32(comentarios.size))
      for (c in comentarios) {
        val bytes = c.toByteArray(Charsets.UTF_8)
        b.write(le32(bytes.size))
        b.write(bytes)
      }
      return b.toByteArray()
    }

    /** El bloque PICTURE de FLAC, tipo 3 (portada), que es como Ogg guarda las carátulas. */
    fun bloqueDeImagen(imagen: ImagenDeCaratula): ByteArray {
      val b = ByteArrayOutputStream()
      val tipo = "image/jpeg".toByteArray(Charsets.US_ASCII)
      b.write(be32(3))
      b.write(be32(tipo.size))
      b.write(tipo)
      b.write(be32(0))
      b.write(be32(imagen.ancho))
      b.write(be32(imagen.alto))
      b.write(be32(24))
      b.write(be32(0))
      b.write(be32(imagen.jpeg.size))
      b.write(imagen.jpeg)
      return b.toByteArray()
    }

    private val TABLA_CRC =
      IntArray(256) { i ->
        var r = i shl 24
        repeat(8) { r = if (r and 0x80000000.toInt() != 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }
        r
      }

    /** El CRC de las páginas de Ogg: polinomio 0x04C11DB7, sin reflejar, desde 0. */
    fun crcOgg(datos: ByteArray, inicial: Int): Int {
      var crc = inicial
      for (byte in datos) crc = (crc shl 8) xor TABLA_CRC[((crc ushr 24) xor (byte.toInt() and 0xFF)) and 0xFF]
      return crc
    }

    private fun escribirLe(destino: ByteArray, desde: Int, valor: Long, bytes: Int) {
      for (i in 0 until bytes) destino[desde + i] = (valor ushr (8 * i)).toByte()
    }

    private fun le32(n: Int) = byteArrayOf(n.toByte(), (n ushr 8).toByte(), (n ushr 16).toByte(), (n ushr 24).toByte())

    private fun be32(n: Int) = byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())
  }
}
