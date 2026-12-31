package io.github.camilo13.tonada.pc

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.appendBytes
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** «Abrir con Tonada» y arrastrar archivos a la ventana. */
@OptIn(ExperimentalPathApi::class)
class DeAfueraTest {
  private val raiz: Path = Files.createTempDirectory("tonada-afuera")
  private val musica = raiz.resolve("musica").createDirectories()
  private val otra = raiz.resolve("descargas").createDirectories()
  private val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica) { ParlantesDeMentira(msPorPedazo = 50) }

  @AfterTest
  fun borrar() {
    runBlocking { t.terminar() }
    raiz.deleteRecursively()
  }

  private fun titulos() = t.biblioteca.vista.value?.porTitulo?.map { it.titulo }

  private fun aviso() = runBlocking { withTimeout(10_000) { t.avisos.first() } }

  @Test
  fun `una de afuera suena sin guardarse y al guardarla sigue sonando`() {
    poner("wav", musica, "mia")
    // Con dos bytes de más: si no, sería la misma que «mia».
    poner("wav", otra, "nueva").appendBytes(ByteArray(2))
    t.empezar()
    esperar("leer la carpeta") { titulos() == listOf("mia") }

    t.abrirDeAfuera(listOf(otra.resolve("nueva.wav")))
    esperar("que suene") { t.reproductor.estado.value.sonando }
    val e = t.reproductor.estado.value
    assertEquals("nueva", e.cual(e.cola.idActual, t.biblioteca.vista.value)?.suelta?.titulo)
    assertEquals(listOf("mia"), titulos())
    val a = aviso()
    assertEquals("«nueva» no está en tu música.", a.texto)

    t.guardarDeAfuera(a.porGuardar)
    assertEquals("Agregada a tu música: «nueva»", aviso().texto)
    assertTrue(musica.resolve("Tonada/nueva.wav").exists() && otra.resolve("nueva.wav").exists())
    esperar("que en la cola sea la tuya") { t.reproductor.estado.value.let { it.cual(it.cola.idActual, t.biblioteca.vista.value)?.tuya?.titulo == "nueva" && it.sueltas.isEmpty() } }

    // La misma otra vez, y algo que no es un audio.
    t.guardarDeAfuera(listOf(otra.resolve("nueva.wav")))
    assertEquals("«nueva» ya estaba en tu música", aviso().texto)
    otra.resolve("carta.txt").writeText("hola")
    t.guardarDeAfuera(listOf(otra.resolve("carta.txt")))
    assertEquals(NO_ES_UN_AUDIO, aviso().texto)
    assertEquals(listOf("mia", "nueva"), titulos())
  }

  @Test
  fun `una carpeta arrastrada se guarda entera`() {
    poner("wav", otra, "uno")
    poner("wav", otra.resolve("adentro"), "dos")
    t.empezar()
    t.guardarDeAfuera(listOf(otra))
    assertEquals("Listo: 2 canciones nuevas", aviso().texto)
    esperar("que esten") { titulos() == listOf("dos", "uno") }
  }

  @Test
  fun `abrir una que ya es tuya suena la tuya`() {
    poner("wav", musica, "mia")
    t.empezar()
    esperar("leer la carpeta") { titulos() == listOf("mia") }
    t.abrirDeAfuera(listOf(musica.resolve("mia.wav")))
    esperar("que suene") { t.reproductor.estado.value.let { it.sonando && it.cual(it.cola.idActual, t.biblioteca.vista.value)?.tuya != null } }
  }
}
