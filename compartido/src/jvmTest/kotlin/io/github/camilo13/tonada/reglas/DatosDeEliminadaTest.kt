package io.github.camilo13.tonada.reglas

import java.io.StringReader
import java.io.StringWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DatosDeEliminadaTest {
  @Test
  fun `los datos de la eliminada se guardan y se leen iguales, con tildes`() {
    val d = DatosDeEliminada("a1", "Carmín = amor", "Los Fantasmas del Caribe", "Carmín.mp3", "audio/mpeg", "snaptube/download/SnapTube Audio/", 4_400_000, 276_174, 1_800_000_000_000)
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
