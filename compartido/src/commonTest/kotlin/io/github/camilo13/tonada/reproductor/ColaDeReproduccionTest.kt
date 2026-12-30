package io.github.camilo13.tonada.reproductor

import io.github.camilo13.tonada.reglas.Modo
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ColaDeReproduccionTest {
  private val abc = listOf("a", "b", "c")

  @Test
  fun `en orden termina en la primera y en pausa`() {
    val cola = ColaDeReproduccion.de(abc, 1, Modo.EN_ORDEN)
    val c = cola.alTerminar()
    assertEquals("c", c.cola.idActual)
    assertTrue(c.sigue)
    val fin = c.cola.alTerminar()
    assertEquals("a", fin.cola.idActual)
    assertFalse(fin.sigue)
    assertNull(c.cola.siguiente())
    assertNull(cola.saltarA(0).anterior())
  }

  @Test
  fun `repetir toda da la vuelta y repetir una se queda`() {
    val toda = ColaDeReproduccion.de(abc, 2, Modo.REPETIR_TODO)
    assertEquals("a", toda.alTerminar().cola.idActual)
    assertEquals("a", toda.siguiente()?.idActual)
    val una = ColaDeReproduccion.de(abc, 1, Modo.REPETIR_UNA)
    assertEquals("b", una.alTerminar().cola.idActual)
    assertTrue(una.alTerminar().sigue)
    // El botón sí pasa a la siguiente.
    assertEquals("c", una.siguiente()?.idActual)
  }

  @Test
  fun `el aleatorio empieza por la elegida y pasa por todas en cada vuelta`() {
    val ids = (1..20).map { "c$it" }
    var cola = ColaDeReproduccion.de(ids, 7, Modo.ALEATORIO, Random(3))
    assertEquals("c8", cola.idActual)
    repeat(3) {
      val vuelta = mutableListOf(cola.idActual)
      repeat(19) {
        cola = cola.alTerminar(Random(it)).also { p -> assertTrue(p.sigue) }.cola
        vuelta += cola.idActual
      }
      assertEquals(ids.toSet(), vuelta.toSet())
      cola = cola.alTerminar(Random(it)).cola
    }
  }

  @Test
  fun `prender y apagar el aleatorio no cambia la que suena`() {
    val cola = ColaDeReproduccion.de(abc, 1, Modo.EN_ORDEN).conModo(Modo.ALEATORIO, Random(1))
    assertEquals("b", cola.idActual)
    assertEquals(1, cola.orden.first())
    val otra = cola.conModo(Modo.EN_ORDEN)
    assertEquals("b", otra.idActual)
    assertEquals(listOf(2), otra.faltan)
  }

  @Test
  fun `que suene despues va justo detras tambien en aleatorio`() {
    val cola = ColaDeReproduccion.de(abc, 0, Modo.ALEATORIO, Random(5)).con(listOf("x", "y"), despues = true)
    assertEquals("a", cola.idActual)
    val x = cola.siguiente()!!
    assertEquals("x", x.idActual)
    assertEquals("y", x.siguiente()?.idActual)
    val alFinal = ColaDeReproduccion.de(abc, 0, Modo.EN_ORDEN).con(listOf("z"), despues = false)
    assertEquals(abc + "z", alFinal.ids)
    assertEquals(listOf("p"), ColaDeReproduccion().con(listOf("p"), despues = true).ids)
  }

  @Test
  fun `quitar de la cola`() {
    val cola = ColaDeReproduccion.de(abc, 1, Modo.EN_ORDEN)
    assertEquals("b", cola.sin(0).idActual)
    assertEquals("b", cola.sin(2).idActual)
    // La que suena: queda la que seguía. La última: la de antes.
    assertEquals("c", cola.sin(1).idActual)
    assertEquals("b", cola.saltarA(2).sin(2).idActual)
    assertNull(ColaDeReproduccion.de(listOf("a"), 0, Modo.EN_ORDEN).sin(0).idActual)
    val mezclada = ColaDeReproduccion.de((1..9).map { "$it" }, 4, Modo.ALEATORIO, Random(2)).sin(0)
    assertEquals((0..7).toList(), mezclada.orden.sorted())
    assertEquals("5", mezclada.idActual)
  }
}
