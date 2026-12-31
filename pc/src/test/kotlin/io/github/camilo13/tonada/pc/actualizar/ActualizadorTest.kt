package io.github.camilo13.tonada.pc.actualizar

import com.sun.net.httpserver.HttpServer
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.reglas.ArchivoPublicado
import io.github.camilo13.tonada.reglas.VersionNueva
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel

@OptIn(ExperimentalPathApi::class)
class ActualizadorTest {
  private val carpeta: Path = Files.createTempDirectory("tonada-actualizar")
  private val alcance = CoroutineScope(Job() + Dispatchers.Default)
  private val datos = Random(7).nextBytes(300_000)
  private val avisos = CopyOnWriteArrayList<String>()

  /** Desde dónde le pidieron cada vez. */
  private val pedidos = CopyOnWriteArrayList<String?>()

  /** Cuánto manda en cada respuesta antes de cortar. Cuando se acaban, manda todo. */
  private val cortes = ArrayDeque<Int>()

  private val servidor =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      createContext("/") { x ->
        val rango = x.requestHeaders.getFirst("Range")
        pedidos += rango
        val desde = rango?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
        val van = cortes.removeFirstOrNull()
        x.sendResponseHeaders(if (rango == null) 200 else 206, (datos.size - desde).toLong())
        runCatching { x.responseBody.write(datos, desde, minOf(van ?: Int.MAX_VALUE, datos.size - desde)) }
        x.close()
      }
      start()
    }

  private class DeMentira(val sirve: Boolean = true) : Instalador {
    override val tipo = "tar.gz"
    val pasos = CopyOnWriteArrayList<String>()

    override fun preparar(bajada: Path, en: Path) {
      pasos += "preparar ${bajada.name}"
      if (!sirve) throw NoSirve("de mentira")
    }

    override fun instalarAlCerrarse(bajada: Path, en: Path, abrir: Boolean, proceso: Long) {
      pasos += "instalar ${bajada.name}, abrir: $abrir"
    }
  }

  @AfterTest
  fun borrar() {
    alcance.cancel()
    servidor.stop(0)
    carpeta.deleteRecursively()
  }

  private fun huella(): String {
    val f = Files.createTempFile("tonada", "huella")
    return f.also { it.writeBytes(datos) }.let(::huellaDe).also { Files.delete(f) }
  }

  private fun la32(huella: String = huella()) =
    VersionNueva("3.2", "la página", ArchivoPublicado("x", "http://127.0.0.1:${servidor.address.port}/x", huella, datos.size.toLong()))

  private fun abrir(i: Instalador?, v: VersionNueva = la32()): Actualizador {
    val a = Actualizador(carpeta, "3.1", i, alcance, esperaMs = 5) { avisos += it }
    a.mirar { v }
    esperar("que se entere") { a.novedad.value != null }
    return a
  }

  @Test
  fun `con un toque queda lista, y se instala al cerrar`() {
    val i = DeMentira()
    val a = abrir(i)
    assertEquals(Novedad.Hay("3.2"), a.novedad.value)
    a.alSalir()
    assertTrue(i.pasos.isEmpty(), "Sin el toque no se instala nada")
    a.actualizar()
    esperar("que quede lista") { a.novedad.value == Novedad.Lista("3.2") }
    assertContentEquals(datos, carpeta.resolve("Tonada-3.2.tar.gz").readBytes())
    a.abrirLaNueva()
    a.alSalir()
    assertEquals(listOf("preparar Tonada-3.2.tar.gz", "instalar Tonada-3.2.tar.gz, abrir: true"), i.pasos.toList())
  }

  @Test
  fun `si la cierran sin tocar el boton se instala y no se abre`() {
    val i = DeMentira()
    val a = abrir(i)
    a.actualizar()
    esperar("que quede lista") { a.novedad.value is Novedad.Lista }
    a.alSalir()
    assertEquals("instalar Tonada-3.2.tar.gz, abrir: false", i.pasos.last())
  }

  @Test
  fun `si el internet se corta sigue donde iba`() {
    cortes += listOf(100_000, 0, 50_000)
    val a = abrir(DeMentira())
    a.actualizar()
    esperar("que quede lista") { a.novedad.value is Novedad.Lista }
    assertContentEquals(datos, carpeta.resolve("Tonada-3.2.tar.gz").readBytes())
    assertEquals(4, pedidos.size)
    assertEquals(null, pedidos.first())
    assertTrue(pedidos.drop(1).all { it != null && it != "bytes=0-" }, "$pedidos")
    assertTrue(avisos.isEmpty(), "$avisos")
  }

  @Test
  fun `sin internet lo dice, y con otro toque termina`() {
    cortes += List(20) { 0 }
    val a = abrir(DeMentira())
    a.actualizar()
    esperar("que se rinda") { avisos.isNotEmpty() }
    assertEquals(Novedad.Hay("3.2"), a.novedad.value)
    assertTrue("Revisa el internet" in avisos.single())
    cortes.clear()
    a.actualizar()
    esperar("que quede lista") { a.novedad.value is Novedad.Lista }
  }

  @Test
  fun `la que llega distinta no se instala`() {
    val i = DeMentira()
    val a = abrir(i, la32(huella = "00".repeat(32)))
    a.actualizar()
    esperar("que lo diga") { avisos.isNotEmpty() }
    assertTrue("dañada" in avisos.single())
    assertEquals(Novedad.Hay("3.2"), a.novedad.value)
    a.alSalir()
    assertTrue(i.pasos.isEmpty())
    assertTrue(carpeta.listDirectoryEntries().isEmpty(), "Se queda para la próxima vez")
  }

  @Test
  fun `si no arranca aqui, o Tonada no la puso el instalador, queda la pagina`() {
    val a = abrir(DeMentira(sirve = false))
    a.actualizar()
    esperar("que lo diga") { avisos.isNotEmpty() }
    assertEquals(Novedad.EnLaPagina("3.2", "la página"), a.novedad.value)
    a.alSalir()
    assertEquals(Novedad.EnLaPagina("3.2", "la página"), abrir(null).novedad.value)
    assertEquals(Novedad.EnLaPagina("3.2", "la página"), abrir(DeMentira(), la32().copy(instalador = null)).novedad.value)
  }

  @Test
  fun `al abrir se borra lo viejo y se sigue con lo que iba`() {
    for (n in listOf("Tonada-3.1.tar.gz", "Tonada-3.0.tar.gz.parte", "otra cosa")) carpeta.resolve(n).writeText("x")
    carpeta.resolve("preparada/tonada").createDirectories()
    carpeta.resolve("Tonada-3.2.tar.gz.parte").writeBytes(datos.copyOf(120_000))
    val a = abrir(DeMentira())
    assertEquals(listOf("Tonada-3.2.tar.gz.parte"), carpeta.listDirectoryEntries().map { it.name })
    a.actualizar()
    esperar("que quede lista") { a.novedad.value is Novedad.Lista }
    assertEquals(listOf<String?>("bytes=120000-"), pedidos.toList())
    assertContentEquals(datos, carpeta.resolve("Tonada-3.2.tar.gz").readBytes())
  }
}
