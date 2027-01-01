package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.IOException

class HlsTest {
  @Test
  fun `sin audio normal va el liviano, y sin original el que haya`() {
    val todas = InternetDeMentira.maestra("1/x")
    assertContains(mejorAudio(todas).url, "/normal/234/")
    val sinNormal = todas.lines().filter { "\"234\"" !in it }.joinToString("\n")
    assertContains(mejorAudio(sinNormal).url, "/liviano/233/")
    assertEquals(50, mejorAudio(sinNormal).kbps)
    val soloDoblado = todas.lines().filter { "/normal/" !in it && "/liviano/" !in it }.joinToString("\n")
    assertContains(mejorAudio(soloDoblado).url, "/doblado/234/")
    assertEquals(Motivo.CAMBIO, assertFailsWith<NoSePudo> { mejorAudio("#EXTM3U\n") }.motivo)
  }

  @Test
  fun `los pedazos en orden, y nada raro`() {
    assertEquals(listOf("https://a/1", "https://a/2"), pedazosDe("#EXTM3U\r\n#EXTINF:7.0,\r\nhttps://a/1\r\n#EXTINF:5.2,\r\nhttps://a/2\r\n#EXT-X-ENDLIST"))
    for (raro in listOf("", "<html>", "#EXTM3U", "#EXTM3U\nhttp://inseguro/1", "#EXTM3U\n#EXT-X-MAP:URI=\"x\"\nhttps://a/1")) {
      assertEquals(Motivo.CAMBIO, assertFailsWith<NoSePudo>(raro) { pedazosDe(raro) }.motivo)
    }
  }

  @Test
  fun `quita las etiquetas del comienzo`() {
    val p = soloTramas(InternetDeMentira.TONO.first())
    assertEquals(0xff.toByte(), p[0])
    assertEquals(InternetDeMentira.TONO.first().size - 73, p.size)
    assertEquals(p, soloTramas(p))
    assertFailsWith<IOException> { soloTramas(Buffer().writeUtf8("ID3").writeByte(4).writeShort(0).writeInt(127).readByteString()) }
  }

  @Test
  fun `lee las tramas con su configuracion`() {
    val todo = Buffer().apply { InternetDeMentira.TONO.forEach { write(soloTramas(it)) } }
    val t = assertNotNull(todo.trama())
    // AAC normal; la frecuencia y los canales, los del tono.
    assertEquals(2, t.configuracion[0].toInt() shr 3)
    assertEquals(t.canales, t.configuracion[1].toInt() shr 3 and 0xf)
    var n = 1
    while (todo.trama() != null) n++
    assertEquals(2.0, n * MUESTRAS_POR_TRAMA / t.frecuencia.toDouble(), 0.15)
    // 44 100 Hz y 2 canales, como los de YouTube: la misma configuración que llevan sus .m4a.
    val deYouTube = Buffer().write(byteArrayOf(0xff.toByte(), 0xf1.toByte(), 0x50, 0x80.toByte(), 0x01, 0x1f, 0xfc.toByte(), 0x21)).trama()!!
    assertContentEquals(byteArrayOf(0x12, 0x10), deYouTube.configuracion)
    assertEquals(44_100 to 2, deYouTube.frecuencia to deYouTube.canales)
    assertEquals(1, deYouTube.datos.size)
    for (raro in listOf("no es audio", "\u00ff")) assertFailsWith<IOException> { Buffer().write(raro.encodeUtf8()).trama() }
  }
}
