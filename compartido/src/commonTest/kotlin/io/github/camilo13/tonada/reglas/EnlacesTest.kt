package io.github.camilo13.tonada.reglas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EnlacesTest {
  @Test
  fun `solo entiende un enlace https sin nada raro`() {
    assertEquals(Enlace("i.ytimg.com", "/vi/abc/hq.jpg"), enlaceHttps("https://I.ytimg.com/vi/abc/hq.jpg?a=1#b"))
    assertEquals(Enlace("ytimg.com", ""), enlaceHttps("https://ytimg.com"))
    assertNull(enlaceHttps("http://ytimg.com/x"))
    assertNull(enlaceHttps("https://otro.com@ytimg.com/x"))
    assertNull(enlaceHttps("https://ytimg.com:8443/x"))
    assertNull(enlaceHttps("https://otro.com\\.ytimg.com/x"))
    assertNull(enlaceHttps("https://ytimg.com/a b"))
    assertNull(enlaceHttps("https://ytimg.com/x\nhttps://otro.com"))
  }

  @Test
  fun `quita los porcentajes con tildes y emojis`() {
    assertEquals("https://a.co/x y", sinPorcentajes("https%3A%2F%2Fa.co%2Fx+y"))
    assertEquals("Canción 🎵", sinPorcentajes("Canci%C3%B3n %F0%9F%8E%B5"))
    assertEquals("igual", sinPorcentajes("igual"))
    assertNull(sinPorcentajes("100%"))
    assertNull(sinPorcentajes("%zz"))
  }
}
