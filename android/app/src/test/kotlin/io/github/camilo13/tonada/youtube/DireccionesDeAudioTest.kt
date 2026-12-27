package io.github.camilo13.tonada.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DireccionesDeAudioTest {
  @get:Rule val carpeta = TemporaryFolder()

  private var ahora = 1_700_000_000_000L
  private val leidos = mutableListOf<String>()
  private var fallar: Motivo? = null

  /** Vence en 6 horas, como las de YouTube. */
  private fun leer(id: String): Video {
    leidos += id
    fallar?.let { throw NoSePudo(it) }
    val expira = ahora / 1000 + 6 * 3600
    return Video(id, "Título\tcon tab", "Canal", 200_000, Pista("https://rr1.googlevideo.com/v?expire=$expira&id=$id", 3_000_000, true, 160), listOf("https://i.ytimg.com/a.jpg", "https://i.ytimg.com/b.jpg"))
  }

  private val guardia = Guardia(reloj = { ahora }, monotono = { ahora }) { ahora += it }

  private fun direcciones() = DireccionesDeAudio(::leer, guardia, carpeta.root, reloj = { ahora })

  @Test
  fun `escuchar y bajar la misma usan una sola lectura`() {
    val d = direcciones()
    val v = d.video("aaaaaaaaaaa", Prioridad.ESCUCHAR)
    assertTrue(d.video("aaaaaaaaaaa", Prioridad.BAJAR) === v)
    assertEquals(listOf("aaaaaaaaaaa"), leidos)
    assertTrue(d.yaLeido("aaaaaaaaaaa"))
    assertFalse(d.yaLeido("bbbbbbbbbbb"))
  }

  @Test
  fun `queda guardada aunque se cierre Tonada`() {
    val v = direcciones().video("aaaaaaaaaaa")
    val otra = direcciones()
    assertEquals(v.copy(titulo = "Título con tab"), otra.video("aaaaaaaaaaa"))
    assertEquals(1, leidos.size)
  }

  @Test
  fun `cuando vence se le pregunta otra vez`() {
    val d = direcciones()
    d.video("aaaaaaaaaaa")
    ahora += 6 * 3600 * 1000L
    d.video("aaaaaaaaaaa")
    assertEquals(2, leidos.size)
    // Y la del celular también venció.
    ahora += 6 * 3600 * 1000L
    direcciones().video("aaaaaaaaaaa")
    assertEquals(3, leidos.size)
  }

  @Test
  fun `olvidar la borra tambien del celular`() {
    val d = direcciones()
    d.video("aaaaaaaaaaa")
    d.olvidar("aaaaaaaaaaa")
    assertFalse(java.io.File(carpeta.root, "aaaaaaaaaaa").exists())
    direcciones().video("aaaaaaaaaaa")
    assertEquals(2, leidos.size)
  }

  @Test
  fun `si YouTube pide comprobar empieza la pausa y no se le pregunta mas`() {
    val d = direcciones()
    fallar = Motivo.ROBOT
    assertEquals(Motivo.ROBOT, assertThrows(NoSePudo::class.java) { d.video("aaaaaaaaaaa") }.motivo)
    assertNotNull(guardia.pausaHasta())
    fallar = null
    val e = assertThrows(NoSePudo::class.java) { d.video("bbbbbbbbbbb") }
    assertEquals(Motivo.ROBOT, e.motivo)
    assertTrue(e.cause is EnPausa)
    assertEquals(1, leidos.size)
    // La pausa de la guardia no cuenta como otra pausa.
    assertEquals(1, guardia.estado.value.pausas)
  }

  @Test
  fun `lo guardado que no tiene la forma de siempre no se usa`() {
    assertEquals(null, DireccionesDeAudio.deTexto("aaaaaaaaaaa", "hola"))
    val v = leer("aaaaaaaaaaa")
    val texto = DireccionesDeAudio.comoTexto(v, 5)
    assertEquals(v.copy(titulo = "Título con tab") to 5L, DireccionesDeAudio.deTexto("aaaaaaaaaaa", texto))
    assertEquals(null, DireccionesDeAudio.deTexto("aaaaaaaaaaa", texto.replace("https://rr1", "http://rr1")))
  }
}
