package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.cuenta.google.DuenoDeCuenta
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextosDeCuentaTest {
  private val e = EstadoDeCuenta(Fase.ADENTRO)

  @Test
  fun `dice como va`() {
    assertEquals("Todavía no se ha puesto al día.", comoVa(e, 5))
    assertEquals("Al día, hace un momento.", comoVa(e.copy(ultima = 1), 2))
    assertEquals("Al día, hace 1 minuto.", comoVa(e.copy(ultima = 1), 61_000))
    assertEquals("Al día, hace 3 horas.", comoVa(e.copy(ultima = 1), 3 * 3_600_000 + 5))
    assertEquals("Al día, hace 2 días.", comoVa(e.copy(ultima = 1), 50 * 3_600_000))
    assertEquals("Sin internet.", comoVa(e.copy(ultima = 1, aviso = Aviso(Motivo.SIN_INTERNET, "Sin internet.")), 5))
    assertEquals("Bajando 2 de 4: Celos", comoVa(e.copy(paso = Paso.Bajando("Celos", 2, 4), aviso = Aviso(Motivo.OTRO, "x")), 5))
  }

  @Test
  fun `dice cuanto hay y cuanto cabe`() {
    assertNull(loQueHay(e))
    val con = e.copy(balance = Balance(1, 5L shl 20), dueno = DuenoDeCuenta(limite = 15L shl 30, usado = 5L shl 30))
    assertEquals("1 canción en tu cuenta, 5 MB. En tu Drive caben 10 GB más.", loQueHay(con))
    assertEquals("1 canción en tu cuenta, 5 MB. En tu Drive no cabe más.", loQueHay(con.copy(dueno = DuenoDeCuenta(limite = 1, usado = 5))))
    assertEquals("Todavía no hay canciones en tu cuenta.", loQueHay(e.copy(balance = Balance())))
    assertEquals(0.375f, e.copy(paso = Paso.Subiendo("x", 2, 4, 0.5f)).avance())
  }
}
