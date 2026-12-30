package io.github.camilo13.tonada.reglas

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class PapeleraTest {
  private val dia = 24L * 60 * 60 * 1000
  /** Colombia: cinco horas menos, todo el año. */
  private val alla = UtcOffset(hours = -5)
  private val bogota = alla.asTimeZone()
  /** Un viernes a las 10 de la mañana. */
  private val eliminada = LocalDateTime(2027, 1, 15, 10, 0).toInstant(alla).toEpochMilliseconds()

  @Test
  fun `se borra del todo a los 7 dias no a los 30`() {
    assertFalse(vencida(eliminada, eliminada + 6 * dia))
    assertFalse(vencida(eliminada, eliminada + 7 * dia - 1))
    assertTrue(vencida(eliminada, eliminada + 7 * dia))
  }

  @Test
  fun `dice cuanto le queda`() {
    assertEquals("Se borra del todo en 7 días", textoQueda(eliminada, eliminada, bogota))
    assertEquals("Se borra del todo en 7 días", textoQueda(eliminada, eliminada + 60_000, bogota))
    assertEquals("Se borra del todo en 2 días", textoQueda(eliminada, eliminada + 5 * dia, bogota))
    assertEquals("Se borra del todo mañana", textoQueda(eliminada, eliminada + 6 * dia, bogota))
    // El viernes siguiente a las 6 de la mañana: se borra ese mismo día.
    assertEquals("Se borra del todo hoy", textoQueda(eliminada, eliminada + 6 * dia + 20 * 60 * 60 * 1000, bogota))
  }

  @Test
  fun `el dialogo dice de donde se borra y que se recupera en 7 dias`() {
    assertEquals("¿Eliminar «Soledad»?", textoEliminar("Soledad"))
    assertEquals(
      "Se borra del celular (en Snaptube). Durante 7 días la puedes recuperar en Biblioteca → Listas → Eliminadas.",
      detalleEliminar("snaptube/download/SnapTube Audio/"),
    )
  }
}
