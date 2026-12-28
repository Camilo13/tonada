package io.github.camilo13.tonada.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TintaTest {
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
}
