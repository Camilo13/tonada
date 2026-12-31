package io.github.camilo13.tonada.reglas

/** El pedazo cuadrado de una imagen que queda de carátula. */
data class Cuadro(val x: Int, val y: Int, val lado: Int)

/** Las carátulas que guarda Tonada miden esto como mucho. */
const val LADO_DE_CARATULA = 720

/**
 * El cuadro del centro de la imagen de un video, como las carátulas de un disco. Las de 4:3 de
 * YouTube traen franjas negras arriba y abajo cuando el video es 16:9: esas se quitan primero.
 * [color] da el color de un punto (0xRRGGBB).
 */
fun cuadroDeCaratula(ancho: Int, alto: Int, color: (x: Int, y: Int) -> Int): Cuadro {
  val sinFranjas = if (ancho * 3 == alto * 4 && conFranjas(ancho, alto, color)) ancho * 9 / 16 else alto
  val lado = minOf(ancho, sinFranjas)
  return Cuadro((ancho - lado) / 2, (alto - lado) / 2, lado)
}

/** Si arriba y abajo, donde irían las franjas del 16:9 en un 4:3, todo es casi negro. */
private fun conFranjas(ancho: Int, alto: Int, color: (Int, Int) -> Int): Boolean {
  val franja = alto / 8
  return listOf(franja / 2, alto - 1 - franja / 2).all { y ->
    (0 until ancho step maxOf(1, ancho / 32)).all { x ->
      val c = color(x, y)
      ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF) < 3 * 24
    }
  }
}
