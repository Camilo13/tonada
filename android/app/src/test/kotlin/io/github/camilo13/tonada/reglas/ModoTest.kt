package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertEquals
import org.junit.Test

class ModoTest {
  @Test
  fun `el boton recorre en orden, aleatorio y repetir esta`() {
    assertEquals(Modo.ALEATORIO, Modo.EN_ORDEN.siguienteEnBoton())
    assertEquals(Modo.REPETIR_UNA, Modo.ALEATORIO.siguienteEnBoton())
    assertEquals(Modo.EN_ORDEN, Modo.REPETIR_UNA.siguienteEnBoton())
  }

  @Test
  fun `repetir toda la cola sale del ciclo hacia repetir esta`() {
    assertEquals(Modo.REPETIR_UNA, Modo.REPETIR_TODO.siguienteEnBoton())
  }

  @Test
  fun `tres toques vuelven al mismo modo`() {
    for (m in listOf(Modo.EN_ORDEN, Modo.ALEATORIO, Modo.REPETIR_UNA)) {
      assertEquals(m, m.siguienteEnBoton().siguienteEnBoton().siguienteEnBoton())
    }
  }

  @Test
  fun `lo guardado que no se entiende queda en orden`() {
    assertEquals(Modo.ALEATORIO, Modo.leer("ALEATORIO"))
    assertEquals(Modo.EN_ORDEN, Modo.leer(null))
    assertEquals(Modo.EN_ORDEN, Modo.leer("aleatorio"))
    assertEquals(Modo.EN_ORDEN, Modo.leer("otra cosa"))
  }

  @Test
  fun `los controles de afuera quedan en un solo modo`() {
    assertEquals(Modo.EN_ORDEN, Modo.desdeControles(false, Repetir.NO, Control.REPETIR))
    assertEquals(Modo.REPETIR_TODO, Modo.desdeControles(false, Repetir.TODO, Control.REPETIR))
    assertEquals(Modo.REPETIR_UNA, Modo.desdeControles(false, Repetir.UNA, Control.REPETIR))
    assertEquals(Modo.ALEATORIO, Modo.desdeControles(true, Repetir.NO, Control.ALEATORIO))
    // El aleatorio usa «repetir todo» por dentro, así que esa mezcla es simplemente aleatorio.
    assertEquals(Modo.ALEATORIO, Modo.desdeControles(true, Repetir.TODO, Control.REPETIR))
  }

  @Test
  fun `si quedan aleatorio y repetir esta prendidos gana el ultimo que se toco`() {
    assertEquals(Modo.ALEATORIO, Modo.desdeControles(true, Repetir.UNA, Control.ALEATORIO))
    assertEquals(Modo.REPETIR_UNA, Modo.desdeControles(true, Repetir.UNA, Control.REPETIR))
  }
}
