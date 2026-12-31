package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Motivo
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import okio.buffer

class CuentaEnPcTest {
  private val raiz: Path = createTempDirectory("tonada-cuenta")
  private val musica = raiz.resolve("Música")

  @OptIn(ExperimentalPathApi::class) @AfterTest fun borrar() = raiz.deleteRecursively()

  @Test
  fun `lo que baja queda en la carpeta Tonada con su nombre y la biblioteca lo reconoce`() = runBlocking {
    val archivos = ArchivosDePc(CarpetaTonada(flowOf(musica), musica))
    val bajado = raiz.resolve("bajado").apply { writeText("audio") }.toOkioPath()
    // La carpeta de música del sistema todavía no existe: se crea.
    archivos.comprobarQueCaben(10)
    val uno = archivos.guardar("a", "Celos.mp3", bajado)
    val dos = archivos.guardar("b", "Celos.mp3", bajado)
    assertEquals(listOf("Celos (1).mp3", "Celos.mp3"), musica.resolve("Tonada").listDirectoryEntries().map { it.name }.sorted())
    assertEquals("Celos.mp3" to "Celos (1).mp3", uno.nombreArchivo to dos.nombreArchivo)
    assertEquals("audio", rutaDe(uno.rutaRelativa, uno.nombreArchivo).readText())
    // Como la ve la biblioteca al leer la carpeta: misma ruta, mismo nombre.
    val opus = checkNotNull(javaClass.getResourceAsStream("/sonidos/tono.mp3")) { "falta el sonido de prueba" }
    opus.use { Files.copy(it, musica.resolve("Tonada/tono.mp3")) }
    val leido = CarpetaDeMusica(flowOf(musica)).leer()!!.single { it.nombreArchivo == "tono.mp3" }
    assertEquals(uno.rutaRelativa, leido.rutaRelativa)
  }

  @Test
  fun `solo sube sola la carpeta Tonada de la musica`() = runBlocking {
    // Que el camino hasta la música diga «Tonada» no cuenta.
    val donde = raiz.resolve("Tonada/Música").createDirectories()
    val archivos = ArchivosDePc(CarpetaTonada(flowOf(donde), musica))
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), donde) { ParlantesDeMentira() }
    try {
      for (n in listOf("Tonada/una.mp3", "Tonada/adentro/otra.mp3", "Rock/tercera.mp3")) {
        val a = donde.resolve(n).apply { parent.createDirectories() }
        javaClass.getResourceAsStream("/sonidos/tono.mp3")!!.use { Files.copy(it, a) }
      }
      t.biblioteca.sincronizar()
      val suben = t.biblioteca.cancionesAhora().filter { archivos.esDeTonada(it) }
      assertEquals(setOf("una.mp3", "otra.mp3"), suben.map { it.nombreArchivo }.toSet())
      assertTrue(archivos.abrir(suben.first())!!.buffer().use { it.readByteString().size > 100 })
      assertNull(archivos.abrir(suben.first().copy(nombreArchivo = "no.mp3")))
    } finally {
      t.terminar()
    }
  }

  @Test
  fun `si el disco de la musica no esta no se inventa una carpeta`() = runBlocking {
    val archivos = ArchivosDePc(CarpetaTonada(flowOf(raiz.resolve("disco/Música")), musica))
    assertEquals(Motivo.SIN_CARPETA, assertFailsWith<FallaDeCuenta> { archivos.comprobarQueCaben(1) }.motivo)
    assertFalse(Files.exists(raiz.resolve("disco")))
  }

  @Test
  fun `la llave de la cuenta solo la puede leer su dueno`() = runBlocking {
    val archivo = raiz.resolve("cuenta")
    val caja = CajaEnArchivo(archivo)
    assertNull(caja.leer())
    caja.guardar("una")
    caja.guardar("otra")
    assertEquals("otra", CajaEnArchivo(archivo).leer())
    if ("posix" in archivo.fileSystem.supportedFileAttributeViews()) assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(archivo)))
    caja.vaciar()
    assertNull(caja.leer())
  }
}
