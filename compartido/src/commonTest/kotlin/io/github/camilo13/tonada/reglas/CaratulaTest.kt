package io.github.camilo13.tonada.reglas

import kotlin.test.Test
import kotlin.test.assertEquals

class CaratulaTest {
  private val blanco = { _: Int, _: Int -> 0xFFFFFF }

  @Test fun de_un_video_ancho_queda_el_centro() = assertEquals(Cuadro(280, 0, 720), cuadroDeCaratula(1280, 720, blanco))

  @Test fun una_cuadrada_queda_entera() = assertEquals(Cuadro(0, 0, 544), cuadroDeCaratula(544, 544, blanco))

  @Test
  fun las_franjas_negras_de_un_4_3_se_quitan() {
    // 640×480 con el video de 640×360 en el medio.
    val conFranjas = { _: Int, y: Int -> if (y < 60 || y >= 420) 0x050505 else 0xAA3311 }
    assertEquals(Cuadro(140, 60, 360), cuadroDeCaratula(640, 480, conFranjas))
  }

  @Test fun un_4_3_sin_franjas_queda_con_todo_el_alto() = assertEquals(Cuadro(80, 0, 480), cuadroDeCaratula(640, 480, blanco))
}
