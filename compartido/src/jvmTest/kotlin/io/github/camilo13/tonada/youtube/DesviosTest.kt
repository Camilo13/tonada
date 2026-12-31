package io.github.camilo13.tonada.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesviosTest {
  private val youtube = "https://rr1---sn-abc.googlevideo.com/videoplayback?id=1"
  private val cercano = "https://rr3---sn-xyz.googlevideo.com/videoplayback?id=1&cms_redirect=yes"

  @Test
  fun `recuerda adonde llego y lo olvida si deja de servir`() {
    val d = Desvios()
    assertNull(d.donde(youtube))
    d.recordar(youtube, cercano)
    assertEquals(cercano, d.donde(youtube))
    d.olvidar(youtube)
    assertNull(d.donde(youtube))
  }

  @Test
  fun `no guarda lo que no es seguro ni lo que no cambio`() {
    val d = Desvios()
    d.recordar(youtube, "http://rr3---sn-xyz.googlevideo.com/videoplayback?id=1")
    assertNull(d.donde(youtube))
    d.recordar(youtube, youtube)
    assertNull(d.donde(youtube))
  }

  @Test
  fun `guarda solo las ultimas y conserva la que se acaba de usar`() {
    val d = Desvios()
    for (i in 0 until Desvios.MAXIMO) d.recordar("https://a/$i", "https://b/$i")
    // Usar la primera la vuelve reciente: la que sale al llegar otra es la segunda.
    d.donde("https://a/0")
    d.recordar("https://a/nueva", "https://b/nueva")
    assertEquals("https://b/0", d.donde("https://a/0"))
    assertNull(d.donde("https://a/1"))
    assertEquals("https://b/nueva", d.donde("https://a/nueva"))
  }
}
