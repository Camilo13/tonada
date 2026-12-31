package io.github.camilo13.tonada.iphone.audio

import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.pc.audio.Motor
import io.github.camilo13.tonada.pc.audio.Salida
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toOkioPath
import okio.buffer
import okio.use

class OpusEnCafTest {
  private val carpeta = createTempDirectory("tonada-caf")
  private val disco = FileSystem.SYSTEM

  @AfterTest fun borrar() = disco.deleteRecursively(carpeta.toOkioPath())

  @Test
  fun `lee las etiquetas, la caratula y lo que dura`() {
    val ogg = disco.source(sonido("opus").toOkioPath()).buffer().use { f -> OpusEnOgg(f).also { while (it.paquete() != null) continue } }
    assertEquals("Canción", ogg.cabeza.etiquetas["TITLE"])
    assertEquals("Ñandú", ogg.cabeza.etiquetas["ARTIST"])
    assertContentEquals(leerCaratula(sonido("opus")), ogg.cabeza.caratula)
    assertEquals(2_000L, (ogg.granulo - ogg.cabeza.saltar) / 48)
  }

  @Test
  fun `en CAF suena igual que en Ogg`() = comprobarIgual(sonido("opus"))

  /** Con -Ptonada.musica=/home/…/Música, también con la de verdad. Solo la lee. */
  @Test
  fun `suena igual con la musica de verdad`() {
    val musica = System.getProperty("tonada.musica") ?: return
    File(musica).walk().filter { it.extension == "opus" }.sortedBy { it.length() }.take(4).forEach { comprobarIgual(it.toPath()) }
  }

  @Test
  fun `uno cortado a la mitad da lo que alcanzo a llegar`() {
    val entero = disco.read(sonido("opus").toOkioPath()) { readByteArray() }
    val cortado = carpeta.resolve("cortado.opus").toOkioPath()
    disco.write(cortado) { write(entero, 0, entero.size * 2 / 3) }
    val caf = carpeta.resolve("cortado.caf")
    disco.aCaf(cortado, caf.toOkioPath())
    assertTrue(leerEtiquetas(caf)!!.duracionMs in 500..1_900)
  }

  @Test
  fun `lo que no es un opus se dice`() {
    val caf = carpeta.resolve("no.caf").toOkioPath()
    for (otro in listOf("mp3", "ogg", "wav")) assertFailsWith<IOException> { disco.aCaf(sonido(otro).toOkioPath(), caf) }
    assertFailsWith<IOException> { OpusEnOgg(Buffer()) }
  }

  private fun comprobarIgual(opus: Path) {
    val caf = carpeta.resolve("igual.caf")
    disco.aCaf(opus.toOkioPath(), caf.toOkioPath())
    assertTrue(abs(leerEtiquetas(opus)!!.duracionMs - leerEtiquetas(caf)!!.duracionMs) <= 20)
    val (uno, otro) = oir(opus) to oir(caf)
    // FFmpeg redondea distinto las orillas de cada envase; en el medio tiene que ser idéntico.
    val corrido = (0..2_000).firstOrNull { d -> (0 until 4_000).all { i -> uno.getOrNull((9_600 + i) * 4) == otro.getOrNull((9_600 + i + d) * 4) } || (0 until 4_000).all { i -> uno.getOrNull((9_600 + i + d) * 4) == otro.getOrNull((9_600 + i) * 4) } }
    assertTrue(corrido != null, "No suena igual: $opus")
    assertTrue(abs(uno.size - otro.size) <= 4 * 1_000, "${uno.size} y ${otro.size} bytes")
  }

  /** Todo el sonido de un archivo, sin parlantes. */
  private fun oir(ruta: Path): ByteArray {
    val todo = ByteArrayOutputStream()
    val avisos = LinkedBlockingQueue<Aviso>()
    val parlantes =
      object : Salida {
        override fun escribir(sonido: ByteArray) = todo.write(sonido)

        override fun pausar() = Unit

        override fun seguir() = Unit

        override fun vaciar() = Unit

        override fun terminar() = Unit

        override val pendienteMs = 0L

        override fun close() = Unit
      }
    Motor({ parlantes }, avisos::add).use {
      it.abrir(ruta, 0, true)
      assertTrue(avisos.poll(60, TimeUnit.SECONDS) is Aviso.Termino)
    }
    return todo.toByteArray()
  }
}
