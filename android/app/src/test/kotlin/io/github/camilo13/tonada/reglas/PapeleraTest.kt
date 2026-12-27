package io.github.camilo13.tonada.reglas

import java.io.StringReader
import java.io.StringWriter
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PapeleraTest {
  private val dia = 24L * 60 * 60 * 1000
  private val bogota = ZoneId.of("America/Bogota")
  /** Un viernes a las 10 de la mañana. */
  private val eliminada = ZonedDateTime.of(2027, 1, 15, 10, 0, 0, 0, bogota).toInstant().toEpochMilli()

  @Test
  fun `se borra del todo a los 7 dias, no a los 30`() {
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

  @Test
  fun `los datos de la eliminada se guardan y se leen iguales, con tildes`() {
    val d = DatosDeEliminada("a1", "Carmín = amor", "Los Fantasmas del Caribe", "Carmín.mp3", "audio/mpeg", "snaptube/download/SnapTube Audio/", 4_400_000, 276_174, eliminada)
    val texto = StringWriter().also { escribirDatos(d, it) }.toString()
    assertEquals(d, leerDatos(StringReader(texto)))
  }

  @Test
  fun `si falta algo no se muestra`() {
    assertNull(leerDatos(StringReader("cancion=a1\ntitulo=X\n")))
    assertNull(leerDatos(StringReader("")))
    val sinMime = leerDatos(StringReader("cancion=a\ntitulo=X\nartista=Y\narchivo=X.mp3\ntamano=1\neliminada=2\n"))
    assertEquals("audio/mpeg", sinMime?.mime)
  }
}
