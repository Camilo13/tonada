package io.github.camilo13.tonada.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.camilo13.tonada.reglas.letraDe
import io.github.camilo13.tonada.reglas.tono
import kotlin.math.abs

/*
 * Los colores que se sacan de otros: del color de la app, de una carátula o del nombre de un
 * artista. Las mismas cuentas en todos los aparatos.
 */

/** El color de fondo de una carátula que no hay y el de su nota (más claro en el modo sol). */
fun colorDe(texto: String?, claro: Boolean = false): Pair<Color, Color> {
  val t = tono(texto).toFloat()
  return if (claro) Color.hsl(t, 0.40f, 0.84f) to Color.hsl(t, 0.40f, 0.32f) else Color.hsl(t, 0.30f, 0.25f) to Color.hsl(t, 0.40f, 0.70f)
}

/** El tono de un color en la rueda (0 a 360) y lo más y lo menos que tiene de rojo, verde o azul. */
private class Partes(c: Color) {
  val mas = maxOf(c.red, c.green, c.blue)
  val menos = minOf(c.red, c.green, c.blue)
  val tono =
    when {
      mas == menos -> 0f
      mas == c.red -> ((c.green - c.blue) / (mas - menos) * 60f + 360f) % 360f
      mas == c.green -> (c.blue - c.red) / (mas - menos) * 60f + 120f
      else -> (c.red - c.green) / (mas - menos) * 60f + 240f
    }
}

/**
 * Corre el tono de un color unos grados en la rueda de colores y lo oscurece [sombra] sin que se
 * ensucie: baja la luz pero sube un poco lo vivo. Si el tono caería en el amarillo o el oliva
 * (de 45 a 100 grados, que oscuros se ven sucios), se corre para el otro lado.
 */
fun girarTono(c: Color, grados: Float, sombra: Float = 0f): Color {
  val p = Partes(c)
  fun girado(cuanto: Float) = ((p.tono + cuanto) % 360f + 360f) % 360f
  val vivo = if (p.mas == 0f) 0f else (p.mas - p.menos) / p.mas
  return Color.hsv(girado(if (girado(grados) in 45f..100f) -grados else grados), minOf(1f, vivo + sombra * 0.35f), p.mas * (1f - sombra))
}

/**
 * El texto que más se lee sobre [fondo] (o sobre un degradado de [fondo] a [otro]): blanco o casi
 * negro, el que tenga más contraste con el lado que peor se lee. El de encima del color de la app
 * (onPrimary) no sirve sobre sus tonos girados y oscurecidos.
 */
fun tintaSobre(fondo: Color, otro: Color = fondo): Color {
  fun contraste(a: Float, b: Float) = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
  val luces = listOf(fondo.luminance(), otro.luminance())
  val blanco = luces.minOf { contraste(1f, it) }
  val oscuro = luces.minOf { contraste(OSCURO.luminance(), it) }
  return if (blanco >= oscuro) Color.White else OSCURO
}

private val OSCURO = Color(0xFF15171C)

/**
 * El color del reproductor grande: el promedio de la carátula ([pixeles], cada uno como 0xAARRGGBB),
 * donde los colores vivos pesan más que los grises. Sin carátula, uno fijo según [respaldo], que es
 * el álbum o el artista.
 */
fun colorDeFondo(pixeles: IntArray?, respaldo: String?): Color {
  if (pixeles == null || pixeles.isEmpty()) return Color.hsl(tono(respaldo).toFloat(), 0.35f, 0.38f)
  var r = 0.0
  var g = 0.0
  var b = 0.0
  var peso = 0.0
  for (p in pixeles) {
    val pr = p shr 16 and 0xFF
    val pg = p shr 8 and 0xFF
    val pb = p and 0xFF
    val w = 1 + (maxOf(pr, pg, pb) - minOf(pr, pg, pb)) / 32.0
    r += pr * w
    g += pg * w
    b += pb * w
    peso += w
  }
  val p = Partes(Color((r / peso).toInt(), (g / peso).toInt(), (b / peso).toInt()))
  val ancho = 1f - abs(p.mas + p.menos - 1f)
  val vivo = if (ancho <= 0f) 0f else ((p.mas - p.menos) / ancho).coerceIn(0f, 0.6f)
  return Color.hsl(p.tono, vivo, 0.42f)
}

/** «Giovanny Ayala» → «GA»; «Alzate» → «A». */
fun iniciales(nombre: String): String =
  nombre.split(' ', '-', '&').map { it.trim() }.filter { it.isNotEmpty() && it.first().isLetterOrDigit() }.take(2).joinToString("") { letraDe(it) }.ifEmpty { letraDe(nombre) }
