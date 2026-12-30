package io.github.camilo13.tonada.reglas

import kotlin.math.roundToLong
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class CompartirTest {
  private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

  private fun texto(t: String, relleno: Int = 0) = t.encodeToByteArray() + ByteArray(relleno)

  @Test
  fun `reconoce los audios por sus primeros bytes y no por el nombre`() {
    assertEquals(Contenido.Audio(Formato.MP3), reconocer(texto("ID3", 20)))
    assertEquals(Contenido.Audio(Formato.MP3), reconocer(bytes(0xFF, 0xFB, 0x90, 0x00)))
    assertEquals(Contenido.Audio(Formato.AAC), reconocer(bytes(0xFF, 0xF1, 0x50, 0x80)))
    assertEquals(Contenido.Audio(Formato.FLAC), reconocer(texto("fLaC", 30)))
    assertEquals(Contenido.Audio(Formato.WAV), reconocer(texto("RIFF") + bytes(1, 2, 3, 4) + texto("WAVEfmt ")))
    assertEquals(Contenido.Audio(Formato.AMR), reconocer(texto("#!AMR-WB\n")))
    assertEquals(Contenido.Audio(Formato.OPUS), reconocer(texto("OggS", 24) + texto("OpusHead", 10)))
    assertEquals(Contenido.Audio(Formato.OGG), reconocer(texto("OggS", 24) + bytes(1) + texto("vorbis", 10)))
  }

  @Test
  fun `MP4 y WebM se miran por dentro porque pueden traer video`() {
    assertEquals(Contenido.EnCaja(Caja.MP4), reconocer(bytes(0, 0, 0, 0x20) + texto("ftypisom", 8)))
    assertEquals(Contenido.EnCaja(Caja.MP4), reconocer(bytes(0, 0, 0, 0x1C) + texto("ftypM4A ", 8)))
    assertEquals(Contenido.EnCaja(Caja.MATROSKA), reconocer(bytes(0x1A, 0x45, 0xDF, 0xA3, 0x9F)))
  }

  @Test
  fun `lo que no es audio no se guarda aunque diga que si`() {
    assertEquals(Contenido.NoEsAudio, reconocer(texto("Hola, esto es un texto")))
    assertEquals(Contenido.NoEsAudio, reconocer(texto("RIFF") + bytes(1, 2, 3, 4) + texto("AVI LIST")))
    assertEquals(Contenido.NoEsAudio, reconocer(bytes(0x89, 0x50, 0x4E, 0x47)))
    assertEquals(Contenido.NoEsAudio, reconocer(ByteArray(0)))
    assertEquals(Contenido.NoEsAudio, reconocer(bytes(0xFF)))
  }

  @Test
  fun `el nombre al guardar no lleva carpetas ni caracteres raros y si la extension real`() {
    assertEquals("Llorando se fue.mp3", nombreParaGuardar("Llorando se fue.mp3", Formato.MP3))
    assertEquals("Mix.m4a", nombreParaGuardar("Mix.mp4", Formato.M4A))
    assertEquals("x.mp3", nombreParaGuardar("../../data/x.mp3", Formato.MP3))
    assertEquals("passwd.ogg", nombreParaGuardar("..\\..\\passwd", Formato.OGG))
    assertEquals("Mr. Smith.mp3", nombreParaGuardar("Mr. Smith", Formato.MP3))
    assertEquals("a b c.mp3", nombreParaGuardar("a:b*c?.mp3", Formato.MP3))
    assertEquals("oculto.mp3", nombreParaGuardar(".oculto.mp3", Formato.MP3))
    assertEquals("Audio compartido.opus", nombreParaGuardar(null, Formato.OPUS))
    assertEquals("Audio compartido.mp3", nombreParaGuardar("  .mp3", Formato.MP3))
    assertEquals(104, nombreParaGuardar("a".repeat(300) + ".mp3", Formato.MP3).length)
  }

  @Test
  fun `si el nombre ya existe se le pone un numero`() {
    val hay = setOf("Canción.mp3", "Canción (1).mp3")
    assertEquals("Otra.mp3", nombreLibre("Otra.mp3") { it in hay })
    assertEquals("Canción (2).mp3", nombreLibre("Canción.mp3") { it in hay })
  }

  @Test
  fun `solo se aceptan direcciones content de otras apps`() {
    val tonada = { a: String -> a.startsWith("io.github.camilo13.tonada") }
    assertTrue(direccionAceptable("content", "com.whatsapp.provider.media", tonada))
    assertTrue(direccionAceptable("content", "media", tonada))
    assertFalse(direccionAceptable("file", "", tonada))
    assertFalse(direccionAceptable("file", null, tonada))
    assertFalse(direccionAceptable("http", "example.com", tonada))
    assertFalse(direccionAceptable("CONTENT", "media", tonada))
    assertFalse(direccionAceptable("content", null, tonada))
    assertFalse(direccionAceptable("content", "io.github.camilo13.tonada.nativa.androidx-startup", tonada))
  }

  @Test
  fun `si llega uno solo se dice que paso con su nombre`() {
    assertEquals(
      AvisoDeLlegada("Agregada a tu música: «Llorando se fue»", 12_000, escuchar = true),
      avisoDeLlegada(listOf(Llegada.Nueva("Llorando se fue"))),
    )
    assertEquals(
      AvisoDeLlegada("«Llorando se fue» ya estaba en tu música", 12_000, escuchar = true),
      avisoDeLlegada(listOf(Llegada.YaEstaba("Llorando se fue"))),
    )
    assertEquals("Ese audio no se puede reproducir en este celular.", avisoDeLlegada(listOf(Llegada.NoSeReproduce)).texto)
    assertEquals(NO_HAY_ESPACIO, avisoDeLlegada(listOf(Llegada.SinEspacio)).texto)
    assertEquals(NO_LLEGO_NADA, avisoDeLlegada(listOf(Llegada.NoLlego)).texto)
    assertFalse(avisoDeLlegada(listOf(Llegada.NoEsAudio)).escuchar)
  }

  @Test
  fun `si llegan varios se resume`() {
    val r =
      avisoDeLlegada(
        listOf(Llegada.Nueva("a"), Llegada.Nueva("b"), Llegada.Nueva("c"), Llegada.YaEstaba("d"), Llegada.NoSeReproduce, Llegada.NoEsAudio)
      )
    assertEquals("Listo: 3 canciones nuevas · 1 ya la tenías · 1 no se puede reproducir · 1 no era audio", r.texto)
    assertEquals(5_000, r.ms)
    assertFalse(r.escuchar)
    assertEquals(
      "Listo: 1 canción nueva · 2 ya las tenías · 2 no llegaron",
      avisoDeLlegada(listOf(Llegada.Nueva("a"), Llegada.YaEstaba("b"), Llegada.YaEstaba("c"), Llegada.NoLlego, Llegada.NoLlego)).texto,
    )
    assertEquals(NO_LLEGO_NADA, avisoDeLlegada(listOf(Llegada.NoLlego, Llegada.NoLlego)).texto)
    assertEquals(
      "Listo: 1 canción nueva · 2 no cupieron. No queda espacio en el celular.",
      avisoDeLlegada(listOf(Llegada.Nueva("a"), Llegada.SinEspacio, Llegada.SinEspacio)).texto,
    )
  }

  @Test
  fun `mientras guarda dice cual va`() {
    assertEquals("Guardando el audio que compartiste…", textoGuardando(1, 1, abrir = false))
    assertEquals("Guardando audio compartido 2 de 5…", textoGuardando(2, 5, abrir = false))
    assertEquals("Abriendo el audio…", textoGuardando(1, 1, abrir = true))
  }

  @Test
  fun `cada trama de AAC dura lo que dicen los tiempos`() {
    // A 44,1 kHz una trama de 1024 muestras dura 23 219,95 µs: Android da tiempos redondeados.
    val tiempos = (0 until 5).map { (it * 1024 * 1_000_000.0 / 44_100).roundToLong() }
    assertContentEquals(intArrayOf(1024, 1024, 1024, 1024, 1024), duracionesDeTramas(tiempos, 44_100))
    // HE-AAC: Android cuenta 2048 por trama a 44,1 kHz.
    val dobles = (0 until 3).map { (it * 2048 * 1_000_000.0 / 44_100).roundToLong() }
    assertContentEquals(intArrayOf(2048, 2048, 2048), duracionesDeTramas(dobles, 44_100))
    // Una sola, o tiempos repetidos: las de siempre.
    assertContentEquals(intArrayOf(1024), duracionesDeTramas(listOf(0L), 48_000))
    assertContentEquals(intArrayOf(1024, 1024), duracionesDeTramas(listOf(0L, 0L), 48_000))
    assertContentEquals(IntArray(0), duracionesDeTramas(emptyList(), 48_000))
  }
}
