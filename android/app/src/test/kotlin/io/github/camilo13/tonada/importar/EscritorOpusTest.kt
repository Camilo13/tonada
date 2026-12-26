package io.github.camilo13.tonada.importar

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscritorOpusTest {
  /** Una página de Ogg leída de vuelta, para revisar lo que se escribió. */
  private class Pagina(val banderas: Int, val granulo: Long, val numero: Int, val crcBien: Boolean, val segmentos: List<Int>, val cuerpo: ByteArray)

  private fun paginas(bytes: ByteArray): List<Pagina> {
    val lista = mutableListOf<Pagina>()
    var i = 0
    while (i < bytes.size) {
      assertEquals("OggS", String(bytes, i, 4, Charsets.US_ASCII))
      val b = ByteBuffer.wrap(bytes, i, bytes.size - i).order(ByteOrder.LITTLE_ENDIAN)
      val banderas = bytes[i + 5].toInt()
      val granulo = b.getLong(i + 6)
      val numero = b.getInt(i + 18)
      val crc = b.getInt(i + 22)
      val n = bytes[i + 26].toInt() and 0xFF
      val segmentos = (0 until n).map { bytes[i + 27 + it].toInt() and 0xFF }
      val largo = 27 + n + segmentos.sum()
      val copia = bytes.copyOfRange(i, i + largo)
      for (k in 22..25) copia[k] = 0
      val cuerpo = bytes.copyOfRange(i + 27 + n, i + largo)
      lista += Pagina(banderas, granulo, numero, EscritorOpus.crcOgg(copia, 0) == crc, segmentos, cuerpo)
      i += largo
    }
    return lista
  }

  /** Los paquetes, juntando los que siguen de una página a la otra. */
  private fun paquetes(lista: List<Pagina>): List<ByteArray> {
    val salida = mutableListOf<ByteArray>()
    var actual = ByteArrayOutputStream()
    for (p in lista) {
      var desde = 0
      for (s in p.segmentos) {
        actual.write(p.cuerpo, desde, s)
        desde += s
        if (s < 255) {
          salida += actual.toByteArray()
          actual = ByteArrayOutputStream()
        }
      }
    }
    return salida
  }

  private fun recurso(nombre: String): ByteArray = javaClass.classLoader!!.getResourceAsStream(nombre)!!.use { it.readBytes() }

  private fun reescribir(origen: List<ByteArray>, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?): ByteArray {
    val salida = ByteArrayOutputStream()
    EscritorOpus(salida, origen[0], etiquetas, caratula).use { e -> origen.drop(2).forEach(e::escribir) }
    return salida.toByteArray()
  }

  @Test
  fun `reescribe el Opus de ffmpeg con el mismo audio y las etiquetas nuevas`() {
    val original = paquetes(paginas(recurso("silencio.opus")))
    val jpeg = recurso("caratula.jpg")
    val bytes = reescribir(original, listOf("TITLE" to "Muy Bandida", "ARTIST" to "Alzate"), ImagenDeCaratula(jpeg, 32, 32))
    System.getenv("TONADA_SALIDA_OPUS")?.let { File(it).writeBytes(bytes) }

    val lista = paginas(bytes)
    assertTrue("todas las páginas con su CRC bien", lista.all { it.crcBien })
    assertEquals((lista.indices).toList(), lista.map { it.numero })
    assertEquals(2, lista[0].banderas)
    assertTrue(lista.drop(1).all { it.banderas and 2 == 0 })
    assertEquals(4, lista.last().banderas and 4)
    assertEquals(0L, lista[0].granulo)
    assertEquals(0L, lista[1].granulo)

    val nuevos = paquetes(lista)
    assertArrayEquals(original[0], nuevos[0])
    assertEquals(original.size, nuevos.size)
    for (k in 2 until original.size) assertArrayEquals(original[k], nuevos[k])
    // El último granulo es todo lo que suena (2 s a 48 kHz), más el relleno del principio.
    val total = original.drop(2).sumOf { EscritorOpus.muestrasDe(it).toLong() }
    assertEquals(total, lista.last().granulo)
    assertTrue(total in 96_000L..100_000L)

    val etiquetas = String(nuevos[1], Charsets.UTF_8)
    assertTrue(etiquetas.startsWith("OpusTags"))
    assertTrue(etiquetas.contains("TITLE=Muy Bandida"))
    assertTrue(etiquetas.contains("ARTIST=Alzate"))
    val imagen = Base64.getDecoder().decode(etiquetas.substringAfter("METADATA_BLOCK_PICTURE=").trimEnd('\u0000'))
    assertEquals(3, ByteBuffer.wrap(imagen).int)
    assertArrayEquals(jpeg, imagen.copyOfRange(imagen.size - jpeg.size, imagen.size))
  }

  @Test
  fun `una caratula grande ocupa varias paginas que siguen bien`() {
    val original = paquetes(paginas(recurso("silencio.opus")))
    val grande = Random(7).nextBytes(200_000)
    val lista = paginas(reescribir(original, listOf("TITLE" to "Larga"), ImagenDeCaratula(grande, 720, 720)))
    assertTrue(lista.all { it.crcBien })
    val deEtiquetas = lista.drop(1).takeWhile { it.granulo == 0L }
    assertTrue("las etiquetas van en varias páginas", deEtiquetas.size > 1)
    assertTrue(deEtiquetas.drop(1).all { it.banderas and 1 == 1 })
    val nuevos = paquetes(lista)
    assertEquals(original.size, nuevos.size)
    assertTrue(nuevos[1].size > 260_000)
  }

  @Test
  fun `un paquete de 255 justos se cierra con un trozo vacio`() {
    val salida = ByteArrayOutputStream()
    val cabecera = paquetes(paginas(recurso("silencio.opus")))[0]
    val justo = ByteArray(510) { if (it == 0) 0xFC.toByte() else 1 }
    EscritorOpus(salida, cabecera, emptyList(), null).use { it.escribir(justo) }
    val lista = paginas(salida.toByteArray())
    assertEquals(listOf(255, 255, 0), lista.last().segmentos)
    assertArrayEquals(justo, paquetes(lista).last())
  }

  @Test
  fun `cuenta las muestras de cada paquete por su primer byte`() {
    assertEquals(960, EscritorOpus.muestrasDe(byteArrayOf(0xFC.toByte())))
    assertEquals(1920, EscritorOpus.muestrasDe(byteArrayOf(0xFD.toByte())))
    assertEquals(2880, EscritorOpus.muestrasDe(byteArrayOf(0x18)))
    assertEquals(480 * 3, EscritorOpus.muestrasDe(byteArrayOf(0xF3.toByte(), 3)))
    assertEquals(0, EscritorOpus.muestrasDe(ByteArray(0)))
  }

  @Test
  fun `el lector saca el enlace del video aunque la caratula ocupe varias paginas`() {
    val original = paquetes(paginas(recurso("silencio.opus")))
    val grande = ByteArray(200_000) { (it * 31).toByte() }
    val bytes =
      reescribir(original, listOf("TITLE" to "Soledad", "ARTIST" to "La-33", "PURL" to "https://www.youtube.com/watch?v=jNQXAC9IVRw"), ImagenDeCaratula(grande, 720, 720))
    val leidas = LectorOpus.etiquetas(bytes.inputStream())
    assertEquals("Soledad", leidas["TITLE"])
    assertEquals("La-33", leidas["ARTIST"])
    assertEquals("https://www.youtube.com/watch?v=jNQXAC9IVRw", leidas["PURL"])
    assertFalse("METADATA_BLOCK_PICTURE" in leidas)
  }

  @Test
  fun `el lector lee el de ffmpeg y no se cae con lo que no es Opus`() {
    assertTrue(LectorOpus.etiquetas(recurso("silencio.opus").inputStream()).containsKey("ENCODER"))
    assertTrue(LectorOpus.etiquetas(recurso("caratula.jpg").inputStream()).isEmpty())
    assertTrue(LectorOpus.etiquetas(recurso("silencio.opus").copyOf(40).inputStream()).isEmpty())
  }
}
