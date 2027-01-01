package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.youtube.Tramos
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TramosTest {
  @Test
  fun `se juntan los que se tocan`() {
    val t = Tramos()
    t.agregar(10, 20)
    t.agregar(30, 40)
    assertEquals(20, t.hasta(10))
    assertEquals(25, t.hasta(25))
    assertEquals(30, t.siguiente(20))
    assertEquals(20, t.falta(15, 100))
    t.agregar(20, 30)
    assertEquals(40, t.hasta(10))
    assertEquals(0, t.falta(0, 40))
    t.agregar(0, 10)
    assertNull(t.falta(0, 40))
  }

  @Test
  fun `da lo mismo que marcar byte por byte`() {
    val azar = Random(7)
    repeat(200) {
      val t = Tramos()
      val cierto = BooleanArray(60)
      repeat(12) {
        val a = azar.nextInt(60)
        val b = azar.nextInt(a, 61)
        t.agregar(a.toLong(), b.toLong())
        for (i in a until b) cierto[i] = true
      }
      assertEquals(cierto.count { it }.toLong(), t.cuanto())
      for (i in 0 until 60) {
        val fin = (i until 60).firstOrNull { !cierto[it] } ?: 60
        assertEquals(fin.toLong(), t.hasta(i.toLong()))
        assertEquals(fin.toLong().takeIf { it < 60 }, t.falta(i.toLong(), 60))
      }
    }
  }
}
