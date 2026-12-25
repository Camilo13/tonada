package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContadorDeFallasTest {
  @Test
  fun `salta dos veces y a la tercera falla seguida se para`() {
    val c = ContadorDeFallas()
    assertTrue(c.fallo(cancionesEnLaCola = 10))
    assertTrue(c.fallo(cancionesEnLaCola = 10))
    assertFalse(c.fallo(cancionesEnLaCola = 10))
  }

  @Test
  fun `cuando una suena se vuelve a contar desde cero`() {
    val c = ContadorDeFallas()
    c.fallo(10)
    c.fallo(10)
    c.sono()
    assertTrue(c.fallo(10))
    assertTrue(c.fallo(10))
  }

  @Test
  fun `con una sola cancion no hay a donde saltar`() {
    assertFalse(ContadorDeFallas().fallo(cancionesEnLaCola = 1))
  }
}
