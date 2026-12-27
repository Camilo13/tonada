package io.github.camilo13.tonada.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class AnteLaRespuestaTest {
  @Test
  fun `la direccion vencida se renueva una sola vez`() {
    assertEquals(AnteLaRespuesta.RENOVAR_DIRECCION, anteLaRespuesta(403, desde = 0, yaRenovada = false))
    assertEquals(AnteLaRespuesta.RENOVAR_DIRECCION, anteLaRespuesta(410, desde = 5_000, yaRenovada = false))
    // Otra vez 403 con la dirección nueva: YouTube no la da.
    assertEquals(AnteLaRespuesta.NO_SALE, anteLaRespuesta(403, desde = 0, yaRenovada = true))
  }

  @Test
  fun `416 desde la mitad es el final del archivo`() {
    assertEquals(AnteLaRespuesta.FIN_DEL_ARCHIVO, anteLaRespuesta(416, desde = 3_170_634, yaRenovada = false))
    assertEquals(AnteLaRespuesta.FUERA_DE_RANGO, anteLaRespuesta(416, desde = 0, yaRenovada = false))
  }

  @Test
  fun `lo que pasa a ratos se reintenta y lo demas no sale`() {
    for (codigo in listOf(429, 500, 503, 408)) assertEquals("$codigo", AnteLaRespuesta.REINTENTAR, anteLaRespuesta(codigo, desde = 0, yaRenovada = false))
    // Un 200 a un pedido desde la mitad mandaría el archivo desde el principio.
    assertEquals(AnteLaRespuesta.REINTENTAR, anteLaRespuesta(200, desde = 1_048_576, yaRenovada = false))
    for (codigo in listOf(400, 404)) assertEquals("$codigo", AnteLaRespuesta.NO_SALE, anteLaRespuesta(codigo, desde = 0, yaRenovada = false))
  }
}
