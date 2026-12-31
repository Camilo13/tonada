package io.github.camilo13.tonada.reglas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.TimeZone

class SaludoTest {
  private fun aLas(hora: Int) = saludo(hora * 3_600_000L, TimeZone.UTC)

  @Test
  fun `segun la hora`() {
    assertEquals("Buenas noches", aLas(4))
    assertEquals("Buenos días", aLas(5))
    assertEquals("Buenos días", aLas(11))
    assertEquals("Buenas tardes", aLas(12))
    assertEquals("Buenas tardes", aLas(18))
    assertEquals("Buenas noches", aLas(19))
  }
}
