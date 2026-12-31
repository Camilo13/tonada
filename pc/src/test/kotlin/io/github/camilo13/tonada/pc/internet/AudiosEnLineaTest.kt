package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.pc.audio.ArchivoEntero
import io.github.camilo13.tonada.pc.audio.Fuente
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.Motivo
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val MB = 1024 * 1024

@OptIn(ExperimentalPathApi::class)
class AudiosEnLineaTest {
  private val carpeta: Path = Files.createTempDirectory("tonada-en-linea")

  /** El que baja suelta el archivo un momento después de cerrarlo, y Windows no borra uno abierto. */
  @AfterTest
  fun borrar() = esperar("que suelten los archivos") {
    try {
      carpeta.deleteRecursively()
      true
    } catch (_: java.io.IOException) {
      false
    }
  }

  private fun audios(i: InternetDeMentira, maximo: Long = 100L * MB) = AudiosEnLinea(carpeta, DireccionesDeAudio(i::video), i::trozo, i::hayRed, maximo)

  private fun bytes(cuantos: Int) = Random(1).nextBytes(cuantos)

  private fun leerTodo(f: Fuente, desde: Long = 0): ByteArray {
    val salida = java.io.ByteArrayOutputStream()
    val paso = ByteArray(50_000)
    while (true) {
      val n = f.leer(desde + salida.size(), paso, paso.size)
      if (n < 0) return salida.toByteArray()
      salida.write(paso, 0, n)
    }
  }

  @Test
  fun `llega igual, y la segunda vez no se pide a internet`() {
    val datos = bytes(3 * MB + 77)
    val i = InternetDeMentira(datos)
    val a = audios(i)
    a.abrir("v").use { assertContentEquals(datos, leerTodo(it)) }
    val pedidos = i.pedidos.size
    val otra = a.abrir("v")
    assertIs<ArchivoEntero>(otra)
    otra.use { assertContentEquals(datos, leerTodo(it)) }
    assertEquals(pedidos, i.pedidos.size)
    assertEquals(listOf("v"), i.leidos.toList())
  }

  @Test
  fun `al adelantar sigue desde ahi y al final queda entera`() {
    val datos = bytes(12 * MB)
    val i = InternetDeMentira(datos).apply { demoraMs = 20 }
    val a = audios(i)
    val f = a.abrir("v")
    f.leer(0, ByteArray(100), 100)
    val lejos = 10L * MB
    assertContentEquals(datos.copyOfRange(lejos.toInt(), datos.size), leerTodo(f, lejos))
    assertTrue(i.pedidos.indexOfFirst { it.first == lejos } in 1..3, "Se pidió lo que iban a saltarse: ${i.pedidos}")
    esperar("que se complete lo que se saltaron") { (f as AudioEnLinea).entero }
    f.close()
    assertContentEquals(datos, a.abrir("v").use(::leerTodo))
  }

  @Test
  fun `de un mix largo solo va un poco por delante`() {
    val i = InternetDeMentira(bytes(40 * MB))
    val f = audios(i).abrir("v")
    f.leer(0, ByteArray(100), 100)
    esperar("lo de adelante") { i.pedidos.size >= 8 }
    // Y ahí para.
    Thread.sleep(400)
    val pedidos = i.pedidos.size
    assertTrue(pedidos in 8..10, "Se pidieron $pedidos MB")
    f.leer(3L * MB, ByteArray(100), 100)
    esperar("que siga al avanzar") { i.pedidos.size > pedidos }
    f.close()
  }

  @Test
  fun `la que se deja lista solo baja el comienzo, y al sonar sigue sin leerla otra vez`() {
    val datos = bytes(5 * MB)
    val i = InternetDeMentira(datos)
    val a = audios(i)
    a.preparar("v")
    esperar("el comienzo") { i.pedidos.size == 1 }
    Thread.sleep(200)
    assertEquals(1, i.pedidos.size)
    a.abrir("v").use { assertContentEquals(datos, leerTodo(it)) }
    assertEquals(listOf("v"), i.leidos.toList())
  }

  @Test
  fun `si la direccion vencio pide otra y no se nota`() {
    val datos = bytes(2 * MB)
    val i = InternetDeMentira(datos).apply { rechazos.set(1) }
    audios(i).abrir("v").use { assertContentEquals(datos, leerTodo(it)) }
    assertEquals(2, i.leidos.size)
  }

  @Test
  fun `si el video no se puede, lo dice`() {
    val i = InternetDeMentira(bytes(10)).apply { fallan["v"] = Motivo.ROBOT }
    audios(i).abrir("v").use { f ->
      assertFailsWith<IOException> { f.leer(0, ByteArray(10), 10) }
      assertEquals(Motivo.ROBOT, f.falla?.motivo)
      assertTrue(f.alcanza(1), "Se quedaría esperando")
    }
  }

  @Test
  fun `cerrarla suelta a quien estaba esperando y no deja nada en el disco`() {
    val i = InternetDeMentira(bytes(MB)).apply { demoraMs = 1_500 }
    val f = audios(i).abrir("v")
    var solto = false
    val t = thread {
      try {
        f.leer(0, ByteArray(10), 10)
      } catch (_: IOException) {
        solto = true
      }
    }
    Thread.sleep(100)
    assertFalse(f.alcanza(1))
    f.close()
    t.join(500)
    assertTrue(solto, "Siguió esperando")
    esperar("que se borre lo que iba") { carpeta.listDirectoryEntries().isEmpty() }
  }

  @Test
  fun `guardarla mientras suena espera la que llega, aunque pongan otra`() {
    // Un mix largo: sonando, solo bajaría un poco por delante.
    val datos = bytes(24 * MB)
    val i = InternetDeMentira(datos).apply { demoraMs = 20 }
    val a = audios(i)
    val f = a.abrir("v")
    f.leer(0, ByteArray(100), 100)
    val destino = carpeta.resolve("copia").toFile()
    val avances = mutableListOf<Float>()
    var salio = false
    val t = thread { salio = a.copiar("v", datos.size.toLong(), destino, avances::add) { true } }
    esperar("que vaya llegando") { i.pedidos.size > 4 }
    f.close()
    assertFailsWith<IOException> { f.leer(0, ByteArray(10), 10) }
    t.join(10_000)
    assertTrue(salio)
    assertContentEquals(datos, destino.readBytes())
    assertEquals(24, i.pedidos.size)
    assertEquals(listOf("v"), i.leidos.toList())
    assertTrue(avances.isNotEmpty() && avances == avances.sorted())
    esperar("que quede guardada") { a.ocupa() == datos.size.toLong() }
  }

  @Test
  fun `cancelar al que espera deja de bajarla si ya no suena`() {
    val i = InternetDeMentira(bytes(24 * MB)).apply { demoraMs = 100 }
    val a = audios(i)
    val f = a.abrir("v")
    var sigue = true
    val t = thread { assertFailsWith<IOException> { a.copiar("v", null, carpeta.resolve("copia").toFile()) { sigue } } }
    esperar("que empiece") { i.pedidos.isNotEmpty() }
    Thread.sleep(100)
    f.close()
    esperar("que siga aunque ya no suene") { i.pedidos.size > 3 }
    sigue = false
    t.join(2_000)
    esperar("que se borre lo que iba") { carpeta.listDirectoryEntries().isEmpty() }
  }

  @Test
  fun `la que sono entera se copia, y las mas viejas se van`() {
    val datos = bytes(MB)
    val i = InternetDeMentira(datos)
    val a = audios(i, maximo = 2L * MB + 10)
    val destino = carpeta.resolve("copia").toFile()
    assertFalse(a.copiar("a", null, destino) { true })
    val f = a.abrir("a")
    leerTodo(f)
    esperar("que llegue entera") { (f as AudioEnLinea).entero }
    // Mientras suena también se puede guardar.
    assertTrue(a.copiar("a", MB.toLong(), destino) { true })
    assertContentEquals(datos, destino.readBytes())
    assertFalse(a.copiar("a", MB + 1L, destino) { true }, "Es de otro tamaño")
    destino.delete()
    f.close()
    for (v in listOf("b", "c")) {
      Thread.sleep(20)
      a.abrir(v).use(::leerTodo)
    }
    assertEquals(setOf("b.audio", "c.audio"), carpeta.listDirectoryEntries().map { it.name }.toSet())
    assertEquals(2L * MB, a.ocupa())
    a.borrarTodo()
    assertEquals(0, a.ocupa())
  }
}
