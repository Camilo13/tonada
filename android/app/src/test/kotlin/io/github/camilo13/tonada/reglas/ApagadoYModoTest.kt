package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApagadoYModoTest {
  @Test
  fun `el boton de aleatorio dice lo mismo que la web`() {
    assertEquals(Modo.ALEATORIO to "Aleatorio", Modo.EN_ORDEN.alTocarAleatorio())
    assertEquals(Modo.EN_ORDEN to "En orden", Modo.ALEATORIO.alTocarAleatorio())
    assertEquals(Modo.ALEATORIO to "Aleatorio. Repetir se apagó", Modo.REPETIR_TODO.alTocarAleatorio())
    assertEquals(Modo.ALEATORIO to "Aleatorio. Repetir se apagó", Modo.REPETIR_UNA.alTocarAleatorio())
  }

  @Test
  fun `el boton de repetir da la vuelta y apaga el aleatorio`() {
    assertEquals(Modo.REPETIR_TODO to "Repetir toda la cola", Modo.EN_ORDEN.alTocarRepetir())
    assertEquals(Modo.REPETIR_UNA to "Repetir esta canción", Modo.REPETIR_TODO.alTocarRepetir())
    assertEquals(Modo.EN_ORDEN to "Sin repetir", Modo.REPETIR_UNA.alTocarRepetir())
    assertEquals(Modo.REPETIR_TODO to "Repetir toda la cola. El aleatorio se apagó", Modo.ALEATORIO.alTocarRepetir())
  }

  @Test
  fun `el temporizador dice cuanto falta`() {
    val ahora = 1_000_000L
    assertFalse(Apagado().activo)
    assertEquals("Apagar", Apagado().boton(ahora))
    assertEquals("La música baja despacio y se detiene sola", Apagado().explicacion(ahora))
    val enMedia = Apagado(finMs = ahora + 30 * 60_000)
    assertTrue(enMedia.activo)
    assertEquals("30 min", enMedia.boton(ahora))
    assertEquals("Se detendrá en 30 min", enMedia.explicacion(ahora))
    // Se redondea hacia arriba y el botón nunca dice 0.
    assertEquals("15 min", Apagado(finMs = ahora + 14 * 60_000 + 1).boton(ahora))
    assertEquals("1 min", Apagado(finMs = ahora + 10).boton(ahora))
    assertEquals("1 min", Apagado(finMs = ahora - 10).boton(ahora))
    val alTerminar = Apagado(alTerminar = true)
    assertEquals("Al terminar", alTerminar.boton(ahora))
    assertEquals("Se detendrá al terminar esta canción", alTerminar.explicacion(ahora))
  }

  @Test
  fun `las opciones del temporizador`() {
    assertEquals(
      listOf("En 15 minutos", "En 30 minutos", "En 45 minutos", "En 1 hora", "En 1 hora y media"),
      Apagado.OPCIONES.map(Apagado::textoOpcion),
    )
  }
}
