package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListasTest {
  @Test
  fun losAvisosDeAgregarDicenLoMismoQueLaWeb() {
    assertEquals("Agregada a «Viaje»", avisoAgregadas(1, 1, "Viaje"))
    assertEquals("Ya estaba en «Viaje»", avisoAgregadas(1, 0, "Viaje"))
    assertEquals("Ya estaban en «Viaje»", avisoAgregadas(4, 0, "Viaje"))
    assertEquals("3 canciones agregadas a «Viaje»", avisoAgregadas(4, 3, "Viaje"))
    assertEquals("1 canción agregada a «Viaje»", avisoAgregadas(4, 1, "Viaje"))
  }

  @Test
  fun unNombreVacioNoVale() {
    assertEquals("Para el trabajo", limpiarNombre("  Para el trabajo "))
    assertNull(limpiarNombre("   "))
  }
}
