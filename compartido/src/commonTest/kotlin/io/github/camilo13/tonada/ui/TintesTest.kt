package io.github.camilo13.tonada.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TintesTest {
  private fun parecido(esperado: Color, salio: Color) =
    assertTrue(listOf(esperado.red - salio.red, esperado.green - salio.green, esperado.blue - salio.blue).all { abs(it) < 0.01f }, "$esperado y salió $salio")

  @Test
  fun `blanco sobre lo oscuro y oscuro sobre lo claro`() {
    // «Popular» y «Los 2000» se veían con letra oscura sobre azul oscuro en el TECNO.
    assertEquals(Color.White, tintaSobre(Color(0xFF14209A)))
    assertEquals(Color.White, tintaSobre(Color(0xFF5B1AB0)))
    // Sobre el turquesa de la app, la letra oscura.
    assertNotEquals(Color.White, tintaSobre(Color(0xFF2DD4C4)))
    // En un degradado manda el lado que peor se lee: el oscuro pide blanco.
    assertEquals(Color.White, tintaSobre(Color(0xFF4D8DFF), Color(0xFF0D1B4A)))
  }

  @Test
  fun `girar el tono`() {
    parecido(Color.Green, girarTono(Color.Red, 120f))
    parecido(Color.Blue, girarTono(Color.Red, -120f))
    parecido(Color.Red, girarTono(Color.Blue, 120f))
    // Caería en el amarillo: se corre para el otro lado, al fucsia.
    parecido(Color.Magenta, girarTono(Color.Red, 60f))
    parecido(Color(0.5f, 0f, 0f), girarTono(Color.Red, 0f, sombra = 0.5f))
    // Un gris no tiene tono: se queda gris.
    parecido(Color.Gray, girarTono(Color.Gray, 90f))
    parecido(Color.Black, girarTono(Color.Black, 90f))
  }

  @Test
  fun `el color de una caratula es el de lo vivo`() {
    val rojo = 0xFFFF0000.toInt()
    val gris = 0xFF808080.toInt()
    val c = colorDeFondo(intArrayOf(rojo, gris, gris, gris), null)
    assertTrue(c.red > c.green * 1.8f, "$c")
    assertEquals(c.green, c.blue, 0.02f)
    // Una en blanco y negro da un gris de la misma luz.
    parecido(Color(0.42f, 0.42f, 0.42f), colorDeFondo(intArrayOf(gris), null))
    parecido(Color(0.42f, 0.42f, 0.42f), colorDeFondo(intArrayOf(-1), null))
    // Sin carátula, siempre el mismo para el mismo álbum.
    assertEquals(colorDeFondo(null, "Celos"), colorDeFondo(null, "Celos"))
    assertNotEquals(colorDeFondo(null, "Celos"), colorDeFondo(null, "Otro"))
  }

  @Test
  fun `las iniciales`() {
    assertEquals("GA", iniciales("Giovanny Ayala"))
    assertEquals("A", iniciales("Alzate"))
    assertEquals("ÑB", iniciales("Ñejo & Bryan"))
    assertEquals("#", iniciales("¿?"))
  }
}
