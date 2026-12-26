package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AparienciaYListasTest {
  @Test
  fun losModosYColoresGuardadosSeLeenYLosRarosVuelvenAlDeSiempre() {
    assertEquals(Tema.SOL, Tema.leer("sol"))
    assertEquals(Tema.OSCURO, Tema.leer(null))
    assertEquals(Tema.OSCURO, Tema.leer("verde"))
    assertEquals(Acento.TURQUESA, Acento.leer("turquesa"))
    assertEquals(Acento.AZUL, Acento.leer("dorado"))
    assertEquals(6, Acento.entries.size)
  }

  @Test
  fun elTamanoDeLetraGuardadoSeLeeYSeSumaAlDelCelular() {
    assertEquals(5, TamanoLetra.entries.size)
    assertEquals(TamanoLetra.MEDIANA, TamanoLetra.entries[2])
    assertEquals(TamanoLetra.GRANDE, TamanoLetra.leer("grande"))
    assertEquals(TamanoLetra.MENOS, TamanoLetra.leer("menos"))
    assertEquals(TamanoLetra.MEDIANA, TamanoLetra.leer(null))
    assertEquals(TamanoLetra.MEDIANA, TamanoLetra.leer("gigante"))
    // Lo que guardó la primera prueba, antes de la línea.
    assertEquals(TamanoLetra.MEDIANA, TamanoLetra.leer("normal"))
    assertEquals(TamanoLetra.GRANDE, TamanoLetra.leer("muy-grande"))
    // De la más chica a la más grande, sin repetirse.
    val escalas = TamanoLetra.entries.map { it.escala }
    assertEquals(escalas.sorted().distinct(), escalas)
    assertEquals(1f, TamanoLetra.MEDIANA.escalaCon(1f), 0.001f)
    assertEquals(1.3f, TamanoLetra.GRANDE.escalaCon(1f), 0.001f)
    assertEquals(1.15f * 1.3f, TamanoLetra.MAS.escalaCon(1.3f), 0.001f)
    // Con la letra del celular ya enorme no pasa de 2, pero «Pequeña» sí la achica.
    assertEquals(2f, TamanoLetra.GRANDE.escalaCon(1.8f), 0.001f)
    assertEquals(2f, TamanoLetra.MAS.escalaCon(2f), 0.001f)
    assertEquals(1.7f, TamanoLetra.PEQUENA.escalaCon(2f), 0.001f)
  }

  @Test
  fun elAutomaticoSigueAlCelular() {
    assertTrue(Tema.AUTO.claro(celularClaro = true))
    assertFalse(Tema.AUTO.claro(celularClaro = false))
    assertTrue(Tema.SOL.claro(celularClaro = false))
    assertFalse(Tema.OSCURO.claro(celularClaro = true))
  }

  @Test
  fun cadaColorSeLeeEnLosDosModos() {
    for (a in Acento.entries) {
      // Textos: 4,5:1 o más. Botones (el acento sobre el fondo): 3:1 o más.
      assertTrue("${a.nombre} texto oscuro", contraste(a.oscuroTexto, FONDO_OSCURO) >= 4.5)
      assertTrue("${a.nombre} sobre el botón oscuro", contraste(a.oscuroSobre, a.oscuro) >= 4.5)
      assertTrue("${a.nombre} botón oscuro", contraste(a.oscuro, FONDO_OSCURO) >= 3.0)
      assertTrue("${a.nombre} texto claro", contraste(a.claroTexto, FONDO_CLARO) >= 4.5)
      assertTrue("${a.nombre} sobre el botón claro", contraste(a.claroSobre, a.claro) >= 4.5)
      assertTrue("${a.nombre} botón claro", contraste(a.claro, FONDO_CLARO) >= 3.0)
    }
    assertEquals(21.0, contraste(0xFF000000, 0xFFFFFFFF), 0.01)
  }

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
