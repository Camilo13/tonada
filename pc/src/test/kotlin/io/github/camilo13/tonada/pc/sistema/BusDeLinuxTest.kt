package io.github.camilo13.tonada.pc.sistema

import java.nio.ByteBuffer
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BusDeLinuxTest {
  private fun idaYVuelta(m: Mensaje): Mensaje {
    val b = ByteBuffer.wrap(aBytes(m))
    val otro = leerMensaje { n -> ByteArray(n).let { b.get(it); ByteBuffer.wrap(it) } }
    assertTrue(!b.hasRemaining(), "sobraron ${b.remaining()} bytes")
    return otro
  }

  @Test
  fun `los tipos de una firma`() {
    assertEquals(listOf("s", "a{sv}", "as"), tipos("sa{sv}as"))
    assertEquals(listOf("(yv)", "a(sa{sx})", "x"), tipos("(yv)a(sa{sx})x"))
  }

  @Test
  fun `lo que se escribe se lee igual`() {
    val cambio = mapOf("Metadata" to Variante("a{sv}", mapOf("xesam:title" to Variante("s", "Canción ñ"), "xesam:artist" to Variante("as", listOf("Uno", "Dos")), "mpris:length" to Variante("x", 3_000_000L))), "Volume" to Variante("d", 0.5), "Shuffle" to Variante("b", true))
    val cuerpo = listOf("org.mpris.MediaPlayer2.Player", cambio, emptyList<String>())
    val m = idaYVuelta(Mensaje(Mensaje.SENAL, 7, "/a/b", "x.Y", "Cambio", destino = ":1.5", firma = "sa{sv}as", cuerpo = cuerpo))
    assertEquals(listOf(7, "/a/b", "x.Y", "Cambio", ":1.5"), listOf(m.serie, m.ruta, m.interfaz, m.miembro, m.destino))
    assertEquals(cuerpo, m.cuerpo)
  }

  @Test
  fun `un texto largo y uno vacio tambien caben`() {
    for (texto in listOf("", "a", "ñ".repeat(3_000))) assertEquals(listOf<Any>(texto, 9L), idaYVuelta(Mensaje(Mensaje.RESPUESTA, 1, respondeA = 3, firma = "sx", cuerpo = listOf(texto, 9L))).cuerpo)
  }

  @Test
  fun `la direccion sale de la variable`() {
    assertEquals(Path.of("/run/user/1000/bus"), BusDeLinux.direccion("unix:path=/run/user/1000/bus", null))
    assertEquals(Path.of("/tmp/con espacio"), BusDeLinux.direccion("unix:abstract=/x;unix:path=/tmp/con%20espacio,guid=1a", null))
    assertNull(BusDeLinux.direccion(null, null))
    assertNull(BusDeLinux.direccion("tcp:host=localhost", null))
  }

  @Test
  fun `una cancion se nombra solo con letras y numeros`() = assertEquals("/io/github/camilo13/tonada/cyt_3aab_2d_5f9", rutaEnElBus("yt:ab-_9"))
}
