package io.github.camilo13.tonada.reglas

import kotlin.test.assertEquals
import kotlin.test.Test

class ColaTest {
  @Test
  fun `una cola corta se toma entera`() {
    assertEquals(0 until 10, tramoDeLaCola(10, 3, 5_000))
    assertEquals(0 until 5_000, tramoDeLaCola(5_000, 4_999, 5_000))
  }

  @Test
  fun `en una larga la elegida queda en el tramo`() {
    // Tocar la 5.500 de 6.000: antes se cortaba en 5.000 y sonaba la primera.
    val tramo = tramoDeLaCola(6_000, 5_499, 5_000)
    assertEquals(5_000, tramo.count())
    assertEquals(true, 5_499 in tramo)
    assertEquals(1_000 until 6_000, tramo)
    assertEquals(2_500 until 7_500, tramoDeLaCola(20_000, 5_000, 5_000))
    assertEquals(0 until 5_000, tramoDeLaCola(20_000, 10, 5_000))
    assertEquals(15_000 until 20_000, tramoDeLaCola(20_000, 19_999, 5_000))
  }

  @Test
  fun `sin elegida empieza desde el principio`() {
    assertEquals(0 until 5_000, tramoDeLaCola(6_000, -1, 5_000))
  }
}
