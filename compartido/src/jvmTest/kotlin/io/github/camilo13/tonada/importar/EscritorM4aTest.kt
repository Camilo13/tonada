package io.github.camilo13.tonada.importar

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import okio.Buffer
import okio.buffer
import okio.sink

class EscritorM4aTest {
  /** Una caja de MP4 leída de vuelta: dónde empieza su contenido y cuánto mide. */
  private class Caja(val nombre: String, val desde: Int, val hasta: Int)

  private fun cajas(b: ByteArray, desde: Int, hasta: Int): List<Caja> {
    val lista = mutableListOf<Caja>()
    var i = desde
    while (i < hasta) {
      val buf = ByteBuffer.wrap(b)
      var tamano = buf.getInt(i).toLong() and 0xFFFFFFFFL
      val nombre = String(b, i + 4, 4, Charsets.ISO_8859_1)
      var cabecera = 8
      if (tamano == 1L) {
        tamano = buf.getLong(i + 8)
        cabecera = 16
      }
      lista += Caja(nombre, i + cabecera, (i + tamano).toInt())
      i += tamano.toInt()
    }
    assertEquals("Las cajas tienen que cerrar justo", hasta, i)
    return lista
  }

  /** La caja del [camino] («moov/trak/mdia»); [saltar] dice cuántos bytes tiene antes de sus hijas. */
  private fun buscar(b: ByteArray, camino: String, saltar: Map<String, Int> = mapOf("meta" to 4, "stsd" to 8, "mp4a" to 28)): Caja {
    var hijas = cajas(b, 0, b.size)
    var actual: Caja? = null
    for (nombre in camino.split('/')) {
      actual = hijas.firstOrNull { it.nombre == nombre } ?: error("No está $nombre en $camino: ${hijas.map { it.nombre }}")
      val desde = actual.desde + (saltar[nombre] ?: 0)
      hijas = if (desde < actual.hasta && nombre !in HOJAS) cajas(b, desde, actual.hasta) else emptyList()
    }
    return actual!!
  }

  private fun escribir(tramas: List<ByteArray>, duraciones: IntArray, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?): ByteArray {
    val salida = ByteArrayOutputStream()
    EscritorM4a(salida.sink().buffer(), byteArrayOf(0x12, 0x10), 44_100, 2, tramas.map { it.size }.toIntArray(), duraciones, etiquetas, caratula, 128).use { e -> tramas.forEach(e::escribir) }
    return salida.toByteArray()
  }

  @Test
  fun `el audio queda en orden y el indice dice donde esta cada trama`() {
    val azar = Random(7)
    val tramas = List(300) { ByteArray(200 + azar.nextInt(300)).also(azar::nextBytes) }
    // La última trama dura menos, como en los archivos de verdad.
    val duraciones = IntArray(300) { if (it == 299) 512 else 1024 }
    val b = escribir(tramas, duraciones, listOf("TITLE" to "Destino Final", "ARTIST" to "Los Inquietos"), null)
    assertEquals(listOf("ftyp", "moov", "mdat"), cajas(b, 0, b.size).map { it.nombre })
    val buf = ByteBuffer.wrap(b)
    // El tamaño de cada trama y dónde empieza la primera.
    val stsz = buscar(b, "moov/trak/mdia/minf/stbl/stsz")
    assertEquals(300, buf.getInt(stsz.desde + 8))
    assertEquals(tramas.map { it.size }, (0 until 300).map { buf.getInt(stsz.desde + 12 + it * 4) })
    val co64 = buscar(b, "moov/trak/mdia/minf/stbl/co64")
    val inicio = buf.getLong(co64.desde + 8).toInt()
    assertEquals(buscar(b, "mdat").desde, inicio)
    assertArrayEquals(tramas.reduce { a, c -> a + c }, b.copyOfRange(inicio, b.size))
    // Las duraciones van juntas: 299 de 1024 y una de 512.
    val stts = buscar(b, "moov/trak/mdia/minf/stbl/stts")
    assertEquals(2, buf.getInt(stts.desde + 4))
    assertEquals(listOf(299, 1024, 1, 512), (0 until 4).map { buf.getInt(stts.desde + 8 + it * 4) })
    // Lo que dura todo, en muestras de 44,1 kHz.
    val mdhd = buscar(b, "moov/trak/mdia/mdhd")
    assertEquals(44_100, buf.getInt(mdhd.desde + 12))
    assertEquals(299 * 1024 + 512, buf.getInt(mdhd.desde + 16))
    // La configuración del AAC va en el «esds».
    val esds = buscar(b, "moov/trak/mdia/minf/stbl/stsd/mp4a/esds")
    val dentro = b.copyOfRange(esds.desde, esds.hasta)
    assertTrue(dentro.toList().windowed(7).any { it == listOf<Byte>(0x05, 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 2, 0x12, 0x10) })
  }

  @Test
  fun `el nombre el artista y la caratula van como etiquetas de iTunes`() {
    val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
    val b = escribir(listOf(ByteArray(10)), intArrayOf(1024), listOf("TITLE" to "Canción de Ñandú", "ARTIST" to "Diomedes Díaz", "PURL" to "no va"), ImagenDeCaratula(jpeg, 1, 1))
    val ilst = buscar(b, "moov/udta/meta/ilst")
    val items = cajas(b, ilst.desde, ilst.hasta)
    assertEquals(listOf("\u00A9nam", "\u00A9ART", "covr"), items.map { it.nombre })
    fun valor(c: Caja): Pair<Int, ByteArray> {
      val data = cajas(b, c.desde, c.hasta).single()
      assertEquals("data", data.nombre)
      return ByteBuffer.wrap(b).getInt(data.desde) to b.copyOfRange(data.desde + 8, data.hasta)
    }
    assertEquals(1, valor(items[0]).first)
    assertEquals("Canción de Ñandú", String(valor(items[0]).second, Charsets.UTF_8))
    assertEquals("Diomedes Díaz", String(valor(items[1]).second, Charsets.UTF_8))
    assertEquals(13, valor(items[2]).first)
    assertArrayEquals(jpeg, valor(items[2]).second)
  }

  @Test(expected = IllegalStateException::class)
  fun `si falta una trama no se da por terminado`() {
    EscritorM4a(Buffer(), byteArrayOf(0x12, 0x10), 44_100, 2, intArrayOf(5, 5), intArrayOf(1024, 1024), emptyList(), null, 128).use { it.escribir(ByteArray(5)) }
  }

  @Test(expected = IllegalStateException::class)
  fun `una trama de otro tamano no entra`() {
    EscritorM4a(Buffer(), byteArrayOf(0x12, 0x10), 44_100, 2, intArrayOf(5), intArrayOf(1024), emptyList(), null, 128).escribir(ByteArray(6))
  }

  /**
   * Con AAC de verdad (lo hace ffmpeg, si está en el computador): ffprobe lee el archivo, su
   * duración y sus etiquetas. Así se sabe que cualquier reproductor lo abre.
   */
  @Test
  fun `ffprobe lee lo que se escribe con AAC de verdad`() {
    assumeTrue(hay("ffmpeg") && hay("ffprobe"))
    val carpeta = File(System.getProperty("java.io.tmpdir"), "tonada-m4a-${System.nanoTime()}").apply { mkdirs() }
    try {
      val adts = File(carpeta, "tono.aac")
      correr("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=3", "-ac", "2", "-ar", "44100", "-c:a", "aac", "-b:a", "128k", adts.path)
      val (configuracion, tramas) = deAdts(adts.readBytes())
      val m4a = File(carpeta, "tono.m4a")
      m4a.outputStream().use { salida ->
        EscritorM4a(salida.sink().buffer(), configuracion, 44_100, 2, tramas.map { it.size }.toIntArray(), IntArray(tramas.size) { 1024 }, listOf("TITLE" to "Tono", "ARTIST" to "Tonada"), null, 128).use { e -> tramas.forEach(e::escribir) }
      }
      val dice = correr("ffprobe", "-v", "error", "-show_entries", "format=duration:format_tags=title,artist:stream=codec_name,sample_rate,channels", "-of", "default=noprint_wrappers=1", m4a.path)
      assertTrue(dice, "codec_name=aac" in dice && "sample_rate=44100" in dice && "channels=2" in dice)
      assertTrue(dice, "TAG:title=Tono" in dice && "TAG:artist=Tonada" in dice)
      val duracion = Regex("duration=([0-9.]+)").find(dice)!!.groupValues[1].toDouble()
      assertTrue(dice, duracion in 2.9..3.2)
      // Y se decodifica entero, sin errores.
      correr("ffmpeg", "-v", "error", "-xerror", "-i", m4a.path, "-f", "null", "-")
    } finally {
      carpeta.deleteRecursively()
    }
  }

  /** La configuración de AAC y las tramas de un .aac suelto (ADTS), sin sus cabeceras. */
  private fun deAdts(b: ByteArray): Pair<ByteArray, List<ByteArray>> {
    val tramas = mutableListOf<ByteArray>()
    var i = 0
    var configuracion = ByteArray(0)
    while (i + 7 <= b.size) {
      assertEquals(0xFF, b[i].toInt() and 0xFF)
      val sinCrc = (b[i + 1].toInt() and 1) == 1
      val perfil = ((b[i + 2].toInt() shr 6) and 3) + 1
      val frecuencia = (b[i + 2].toInt() shr 2) and 0xF
      val canales = ((b[i + 2].toInt() and 1) shl 2) or ((b[i + 3].toInt() shr 6) and 3)
      val largo = ((b[i + 3].toInt() and 3) shl 11) or ((b[i + 4].toInt() and 0xFF) shl 3) or ((b[i + 5].toInt() and 0xFF) shr 5)
      val cabecera = if (sinCrc) 7 else 9
      configuracion = byteArrayOf(((perfil shl 3) or (frecuencia shr 1)).toByte(), (((frecuencia and 1) shl 7) or (canales shl 3)).toByte())
      tramas += b.copyOfRange(i + cabecera, i + largo)
      i += largo
    }
    return configuracion to tramas
  }

  private fun hay(programa: String) = System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, programa).canExecute() }

  private fun correr(vararg orden: String): String {
    val p = ProcessBuilder(*orden).redirectErrorStream(true).start()
    val dice = p.inputStream.bufferedReader().readText()
    assertEquals(dice, 0, p.waitFor())
    return dice
  }

  private companion object {
    /** Las cajas que no traen otras adentro (o que se leen a mano). */
    val HOJAS = setOf("mdhd", "stsz", "stts", "co64", "esds", "ilst", "mdat", "ftyp")
  }
}
