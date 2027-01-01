package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.esElOriginal
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.IOException

/*
 * El audio de YouTube en HLS, el formato de Apple: una lista dice qué audios hay, y cada audio es
 * otra lista con sus pedazos de unos 7 segundos. Cada pedazo es AAC tal cual: unas etiquetas y las
 * tramas, cada una con su cabecera (ADTS).
 */

private val DATO = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)")

private fun datosDe(linea: String): Map<String, String> = DATO.findAll(linea.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].trim('"') }

/** El mejor audio de la lista: el original (no un doblaje) y, si se puede, en AAC normal, de unos 130 kbps. */
fun mejorAudio(lista: String): Pista {
  val lineas = lista.lines()
  val audios = lineas.filter { it.startsWith("#EXT-X-MEDIA:") }.map(::datosDe).filter { it["TYPE"] == "AUDIO" && it["URI"].orEmpty().startsWith("https://") }
  val normales = lineas.filter { it.startsWith("#EXT-X-STREAM-INF:") }.map(::datosDe).filter { AAC_NORMAL in it["CODECS"].orEmpty() }.mapNotNull { it["AUDIO"] }.toSet()
  val originales = audios.filter { esElOriginal(it["YT-EXT-XTAGS"]) }.ifEmpty { audios }
  val elegido = originales.filter { it["GROUP-ID"] in normales }.ifEmpty { originales }.let { l -> l.firstOrNull { it["DEFAULT"] == "YES" } ?: l.firstOrNull() } ?: throw NoSePudo(Motivo.CAMBIO)
  return Pista(elegido.getValue("URI"), null, opus = false, kbps = if (elegido["GROUP-ID"] in normales) 130 else 50)
}

private const val AAC_NORMAL = "mp4a.40.2"

/** Las direcciones de los pedazos, en orden. */
fun pedazosDe(lista: String): List<String> {
  val lineas = lista.lines().map { it.trim() }
  // Con «MAP» los pedazos serían de otra clase: YouTube cambió.
  if (lineas.firstOrNull() != "#EXTM3U" || lineas.any { it.startsWith("#EXT-X-MAP") }) throw NoSePudo(Motivo.CAMBIO)
  val pedazos = lineas.filter { it.isNotEmpty() && !it.startsWith("#") }
  if (pedazos.isEmpty() || pedazos.any { !it.startsWith("https://") }) throw NoSePudo(Motivo.CAMBIO)
  return pedazos
}

private val ID3 = "ID3".encodeUtf8()

/** Un pedazo sin las etiquetas del comienzo: solo las tramas. */
fun soloTramas(pedazo: ByteString): ByteString {
  if (!pedazo.startsWith(ID3) || pedazo.size < 10) return pedazo
  // El tamaño va en 4 bytes de 7 bits.
  val largo = (6..9).fold(0) { s, i -> (s shl 7) or (pedazo[i].toInt() and 0x7f) }
  return if (10 + largo <= pedazo.size) pedazo.substring(10 + largo) else throw IOException("El pedazo está cortado")
}

/** Una trama de AAC, sin su cabecera. */
class TramaDeAac(val frecuencia: Int, val canales: Int, private val perfil: Int, private val cualFrecuencia: Int, val datos: ByteArray) {
  /** Lo que un .m4a dice del audio antes de empezar (AudioSpecificConfig). */
  val configuracion: ByteArray
    get() {
      val junto = (perfil shl 11) or (cualFrecuencia shl 7) or (canales shl 3)
      return byteArrayOf((junto shr 8).toByte(), junto.toByte())
    }
}

/** La trama que sigue, o null si se acabó. */
fun BufferedSource.trama(): TramaDeAac? {
  if (exhausted()) return null
  require(7)
  val c = IntArray(7) { readByte().toInt() and 0xff }
  if (c[0] != 0xff || c[1] and 0xf6 != 0xf0) throw IOException("No es AAC")
  // Sin «proteger» la cabecera son 7 bytes; si no, 9.
  val sobra = if (c[1] and 1 == 1) 0L else 2L
  val cual = c[2] shr 2 and 0xf
  val largo = ((c[3] and 3) shl 11 or (c[4] shl 3) or (c[5] shr 5)) - 7 - sobra
  val frecuencia = FRECUENCIAS.getOrNull(cual) ?: throw IOException("Frecuencia rara")
  // Varios bloques en una trama: en la práctica nadie lo usa.
  if (largo <= 0 || c[6] and 3 != 0) throw IOException("Trama rara")
  skip(sobra)
  return TramaDeAac(frecuencia, (c[2] and 1 shl 2) or (c[3] shr 6), (c[2] shr 6) + 1, cual, readByteArray(largo))
}

/** Lo que dura cada trama, en muestras. */
const val MUESTRAS_POR_TRAMA = 1024

private val FRECUENCIAS = listOf(96_000, 88_200, 64_000, 48_000, 44_100, 32_000, 24_000, 22_050, 16_000, 12_000, 11_025, 8_000, 7_350)
