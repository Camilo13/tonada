package io.github.camilo13.tonada.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Los íconos de la app: trazos de 2 px en una cuadrícula de 24, con puntas redondas. «relleno» va
 * pintado por dentro y sin borde; «trazo» con conRelleno, las dos cosas. El color lo pone quien los
 * usa (Icon con tint).
 */
object Iconos {
  val play = icono("play") { relleno("M7 4.8v14.4a1 1 0 0 0 1.52.85l11.5-7.2a1 1 0 0 0 0-1.7L8.52 3.95A1 1 0 0 0 7 4.8z") }

  val volumen =
    icono("volumen") {
      trazo("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z")
      trazo("M15.5 9a4.2 4.2 0 0 1 0 6")
      trazo("M18.2 6.5a7.8 7.8 0 0 1 0 11")
    }

  val nube = icono("nube") { trazo("M7 18.5a4.5 4.5 0 0 1-.6-8.96 6 6 0 0 1 11.5 1.02A4 4 0 0 1 17.5 18.5z") }

  val subirANube =
    icono("subirANube") {
      trazo("M7 18.5a4.5 4.5 0 0 1-.6-8.96 6 6 0 0 1 11.5 1.02A4 4 0 0 1 17.5 18.5")
      trazo("M12 20.5v-7")
      trazo("m9 16 3-3 3 3")
    }

  val quitarDeNube =
    icono("quitarDeNube") {
      trazo("M7 18.5a4.5 4.5 0 0 1-.6-8.96 6 6 0 0 1 11.5 1.02A4 4 0 0 1 17.5 18.5z")
      trazo("M9.5 14h5")
    }

  val sinVolumen =
    icono("sinVolumen") {
      trazo("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z")
      trazo("m16 9.5 5 5")
      trazo("m21 9.5-5 5")
    }

  val pausa =
    icono("pausa") {
      relleno(rectangulo(6f, 4f, 4.2f, 16f, 1.2f))
      relleno(rectangulo(13.8f, 4f, 4.2f, 16f, 1.2f))
    }

  val siguiente =
    icono("siguiente") {
      relleno("M4 5.8v12.4a1 1 0 0 0 1.53.85l9.9-6.2a1 1 0 0 0 0-1.7l-9.9-6.2A1 1 0 0 0 4 5.8z")
      relleno(rectangulo(17.5f, 5f, 2.6f, 14f, 1.1f))
    }

  val anterior =
    icono("anterior") {
      relleno("M20 5.8v12.4a1 1 0 0 1-1.53.85l-9.9-6.2a1 1 0 0 1 0-1.7l9.9-6.2A1 1 0 0 1 20 5.8z")
      relleno(rectangulo(3.9f, 5f, 2.6f, 14f, 1.1f))
    }

  val aleatorio =
    icono("aleatorio") {
      trazo("M3 7h3l9 10h6")
      trazo("M3 17h3l2.6-2.9")
      trazo("M12.4 9.9 15 7h6")
      trazo("m18 4 3 3-3 3")
      trazo("m18 14 3 3-3 3")
    }

  private val REPETIR = listOf("m17 2 3 3-3 3", "M4 11V9a4 4 0 0 1 4-4h12", "m7 22-3-3 3-3", "M20 13v2a4 4 0 0 1-4 4H4")

  val repetir = icono("repetir") { REPETIR.forEach { trazo(it) } }

  val renovar =
    icono("renovar") {
      trazo("M21 12a9 9 0 1 1-9-9c2.5 0 4.9 1 6.7 2.7L21 8")
      trazo("M21 3v5h-5")
    }

  val repetirUna =
    icono("repetirUna") {
      REPETIR.forEach { trazo(it) }
      trazo("M11 10.6 12.6 9.5v5")
    }

  private const val CORAZON =
    "M12 20s-7.5-4.6-9.2-9.4C1.6 7.2 3.9 4 7.2 4c2 0 3.6 1.1 4.8 2.9C13.2 5.1 14.8 4 16.8 4c3.3 0 5.6 3.2 4.4 6.6C19.5 15.4 12 20 12 20z"

  val corazon = icono("corazon") { trazo(CORAZON) }

  val corazonLleno = icono("corazonLleno") { trazo(CORAZON, conRelleno = true) }

  val nota =
    icono("nota") {
      trazo("M9 18V5.5l11-2V16")
      trazo(circulo(6f, 18f, 3f))
      trazo(circulo(17f, 16f, 3f))
    }

  val info =
    icono("info") {
      trazo(circulo(12f, 12f, 9f))
      trazo("M12 11v5")
      trazo("M12 7.8h.01")
    }

  val inicio = icono("inicio") { trazo("M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z") }

  val buscar =
    icono("buscar") {
      trazo(circulo(11f, 11f, 7f))
      trazo("m20 20-3.6-3.6")
    }

  val biblioteca =
    icono("biblioteca") {
      trazo("M5 4v16M10 4v16")
      trazo("m14.5 4.6 4.8 15")
    }

  val mas =
    icono("mas") {
      relleno(circulo(12f, 5f, 1.7f))
      relleno(circulo(12f, 12f, 1.7f))
      relleno(circulo(12f, 19f, 1.7f))
    }

  val atras = icono("atras") { trazo("m15 5-7 7 7 7") }

  val adelante = icono("adelante") { trazo("m9 5 7 7-7 7") }

  val cerrar = icono("cerrar") { trazo("M6 6l12 12M18 6 6 18") }

  val cola = icono("cola") { trazo("M3 6h18M3 12h18M3 18h12") }

  val abajo = icono("abajo") { trazo("m6 9 6 6 6-6") }

  val quitar =
    icono("quitar") {
      trazo(circulo(12f, 12f, 9f))
      trazo("M8 12h8")
    }

  val despues =
    icono("despues") {
      trazo("M3 6h11M3 11h11M3 16h7")
      relleno("M15.5 13.2v7.6a.6.6 0 0 0 .92.5l5.6-3.8a.6.6 0 0 0 0-1l-5.6-3.8a.6.6 0 0 0-.92.5z")
    }

  val listaMas =
    icono("listaMas") {
      trazo("M3 6h12M3 12h12M3 18h7")
      trazo("M18 13v8M14 17h8")
    }

  val reloj =
    icono("reloj") {
      trazo(circulo(12f, 13.5f, 7.5f))
      trazo("M12 9.5v4l2.5 2")
      trazo("M9.5 2.5h5")
    }

  val recientes =
    icono("recientes") {
      trazo(circulo(12f, 12f, 9f))
      trazo("M12 7v5l3.5 2")
    }

  val estrella = icono("estrella") { trazo("m12 3.2 2.7 5.5 6 .9-4.35 4.25 1.03 6L12 17l-5.38 2.85 1.03-6L3.3 9.6l6-.9z") }

  val persona =
    icono("persona") {
      trazo(circulo(12f, 8f, 4f))
      trazo("M4 21a8 8 0 0 1 16 0")
    }

  val carpeta =
    icono("carpeta") {
      trazo("M3 7.5A2.5 2.5 0 0 1 5.5 5H9l2 2.2h7.5A2.5 2.5 0 0 1 21 9.7v7.8a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5z")
    }

  val disco =
    icono("disco") {
      trazo(circulo(12f, 12f, 9f))
      trazo(circulo(12f, 12f, 2.5f))
    }

  val lista =
    icono("lista") {
      trazo("M3 6h13M3 12h13M3 18h8")
      trazo(circulo(17.5f, 18f, 2.5f))
      trazo("M20 18V9.5")
    }

  val agregar = icono("agregar") { trazo("M12 5v14M5 12h14") }

  val editar =
    icono("editar") {
      trazo("M4 20h4.2L19.4 8.8a2.8 2.8 0 0 0-4-4L4.2 16z")
      trazo("m13.5 6.5 4 4")
    }

  val basura =
    icono("basura") {
      trazo("M4 7h16")
      trazo("M10 11v6M14 11v6")
      trazo("M6 7l1 12.2A2 2 0 0 0 9 21h6a2 2 0 0 0 2-1.8L18 7")
      trazo("M9 7V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V7")
    }

  val check = icono("check") { trazo("m5 12.5 4.5 4.5L19 7.5") }

  /** Guardar en tu música: una flecha que baja a una bandeja. */
  val descargar =
    icono("descargar") {
      trazo("M12 4v11")
      trazo("m7 10 5 5 5-5")
      trazo("M5 20h14")
    }

  /** Sin internet: la señal del wifi tachada. */
  val sinInternet =
    icono("sinInternet") {
      trazo("M2.5 8.8a14 14 0 0 1 4.6-2.9")
      trazo("M10.5 5.1a14 14 0 0 1 11 3.7")
      trazo("M5.6 12.2a9 9 0 0 1 3.4-2.1")
      trazo("M15.4 10.5a9 9 0 0 1 3 1.7")
      trazo("M8.8 15.5a4.5 4.5 0 0 1 6.4 0")
      trazo("M12 19.5h.01")
      trazo("m3 3 18 18")
    }

  val checkCirculo =
    icono("checkCirculo") {
      trazo(circulo(12f, 12f, 9f))
      trazo("m8 12.3 2.8 2.8L16.2 9.6")
    }

  val ajustes =
    icono("ajustes") {
      trazo("M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1")
      trazo(circulo(15f, 6f, 2f))
      trazo(circulo(9f, 12f, 2f))
      trazo(circulo(17f, 18f, 2f))
    }

  val sol =
    icono("sol") {
      trazo(circulo(12f, 12f, 4f))
      trazo("M12 2.5v2M12 19.5v2M4.6 4.6 6 6M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4.6 19.4 6 18M18 6l1.4-1.4")
    }

  val luna = icono("luna") { trazo("M20 14.2A8.2 8.2 0 1 1 9.8 4a6.6 6.6 0 0 0 10.2 10.2z") }

  val auto =
    icono("auto") {
      trazo(circulo(12f, 12f, 8.5f))
      relleno("M12 3.5v17a8.5 8.5 0 0 0 0-17z")
    }

  val escudo =
    icono("escudo") {
      trazo("M12 3 4.5 6v5.5c0 4.6 3.2 8.5 7.5 9.5 4.3-1 7.5-4.9 7.5-9.5V6z")
      trazo("m8.7 12 2.3 2.3 4.4-4.4")
    }

  val campana =
    icono("campana") {
      trazo("M6 8.5a6 6 0 0 1 12 0c0 6.5 2.5 8.5 2.5 8.5h-17S6 15 6 8.5z")
      trazo("M10.2 20.5a2 2 0 0 0 3.6 0")
    }
}

private val TINTA = SolidColor(Color.Black)

private class Dibujo(val b: ImageVector.Builder) {
  fun trazo(d: String, conRelleno: Boolean = false) {
    b.addPath(
      PathParser().parsePathString(d).toNodes(),
      fill = if (conRelleno) TINTA else null,
      stroke = TINTA,
      strokeLineWidth = 2f,
      strokeLineCap = StrokeCap.Round,
      strokeLineJoin = StrokeJoin.Round,
    )
  }

  fun relleno(d: String) {
    b.addPath(PathParser().parsePathString(d).toNodes(), fill = TINTA)
  }
}

private fun icono(nombre: String, dibujar: Dibujo.() -> Unit): ImageVector {
  val b = ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f)
  Dibujo(b).dibujar()
  return b.build()
}

/** El <rect rx> de SVG, como trazo. */
private fun rectangulo(x: Float, y: Float, w: Float, h: Float, r: Float): String =
  "M${x + r},${y}h${w - 2 * r}a$r,$r 0 0 1 $r,${r}v${h - 2 * r}a$r,$r 0 0 1 -$r,${r}" +
    "h-${w - 2 * r}a$r,$r 0 0 1 -$r,-${r}v-${h - 2 * r}a$r,$r 0 0 1 $r,-${r}z"

/** El <circle> de SVG, como trazo. */
private fun circulo(cx: Float, cy: Float, r: Float): String =
  "M${cx - r},${cy}a$r,$r 0 1 0 ${2 * r},0a$r,$r 0 1 0 -${2 * r},0z"
