package io.github.camilo13.tonada.pc.sistema

import io.github.camilo13.tonada.pc.Lugares
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class PuertaTest {
  private val datos: Path = Files.createTempDirectory("tonada-puerta")

  @AfterTest fun borrar() = datos.deleteExisting()

  @Test
  fun `la segunda le pasa los archivos a la abierta`() {
    // Quedó de una Tonada que se apagó de golpe.
    datos.resolve("abierta.sock").writeText("")
    val llegaron = LinkedBlockingQueue<List<Path>>()
    val abierta = Puerta(datos)
    abierta.escuchar { llegaron.add(it) }
    val rutas = listOf(datos.resolve("una canción.mp3"), datos.resolve("otra.mp3"))
    assertTrue(Puerta(datos).tocar(rutas))
    assertEquals(rutas, llegaron.poll(5, TimeUnit.SECONDS))
    // Sin archivos: solo pasa adelante.
    assertTrue(Puerta(datos).tocar(emptyList()))
    assertEquals(emptyList(), llegaron.poll(5, TimeUnit.SECONDS))
    abierta.close()
    assertFalse(Puerta(datos).tocar(rutas))
  }

  @Test
  fun `lo que manda el sistema se vuelve una ruta`() {
    val ruta = datos.resolve("una ñ.mp3")
    assertEquals(ruta, comoRuta(ruta.toString()))
    assertEquals(ruta, comoRuta(ruta.toUri().toString()))
    assertNull(comoRuta("file:raro"))
  }

  @Test
  fun `las teclas de Windows llegan`() {
    assumeTrue(Lugares.enWindows)
    val llegaron = LinkedBlockingQueue<TeclasDeWindows.Accion>()
    TeclasDeWindows { llegaron.add(it) }.use { t ->
      for (a in TeclasDeWindows.Accion.entries) {
        assertTrue(t.tocar(a))
        assertEquals(a, llegaron.poll(5, TimeUnit.SECONDS))
      }
    }
  }
}
