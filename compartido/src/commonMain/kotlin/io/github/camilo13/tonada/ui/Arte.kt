package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.reglas.tono

/**
 * Me gusta, Escuchadas hace poco, Las que más escuchas y las carpetas: un degradado con su ícono,
 * sacado del color de la app. Cada una corre el tono unos grados ([giro]) y se oscurece hacia
 * una esquina ([sombra]), para que se distingan sin salirse del color elegido. Las carpetas, que
 * son muchas, van suaves ([tonal]): un tinte del color con el ícono del color.
 */
enum class ArteEspecial(val icono: ImageVector, val giro: Float, val sombra: Float, val tonal: Boolean = false) {
  FAVORITAS(Iconos.corazonLleno, giro = -30f, sombra = 0.22f),
  RECIENTES(Iconos.recientes, giro = -12f, sombra = 0.35f),
  MAS(Iconos.estrella, giro = 35f, sombra = 0.22f),
  CARPETA(Iconos.carpeta, giro = 0f, sombra = 0f, tonal = true),
}

/**
 * Los colores del cuadro de una [ArteEspecial]: la esquina de arriba, la de abajo, el ícono y el
 * [principal], que pinta el degradado de arriba de su página.
 */
class ColoresArte(val arriba: Color, val abajo: Color, val icono: Color, val brillo: Float, val principal: Color)

@Composable
fun coloresDe(especial: ArteEspecial): ColoresArte {
  val esquema = MaterialTheme.colorScheme
  val acento = esquema.primary
  val claro = LocalTemaClaro.current
  return if (especial.tonal) {
    ColoresArte(
      arriba = lerp(esquema.background, acento, if (claro) 0.26f else 0.34f),
      abajo = lerp(esquema.background, acento, if (claro) 0.12f else 0.14f),
      icono = esquema.secondary,
      brillo = 0.10f,
      principal = acento,
    )
  } else {
    // Arriba el color de la app, un poco más claro; abajo su tono corrido y más oscuro. El
    // ícono va del color que ya se revisó que se lee encima del acento.
    ColoresArte(
      arriba = lerp(acento, Color.White, 0.10f),
      abajo = girarTono(acento, especial.giro, especial.sombra),
      icono = esquema.onPrimary,
      brillo = 0.26f,
      principal = girarTono(acento, especial.giro),
    )
  }
}

/**
 * El cuadro de Me gusta, Escuchadas hace poco, Las que más escuchas y las carpetas, del color de
 * la app: un degradado en diagonal con un brillo suave arriba a la izquierda, como luz que llega.
 */
@Composable
fun ArteDe(especial: ArteEspecial, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val c = coloresDe(especial)
  Box(
    modifier.clip(RoundedCornerShape(redondeo.dp)).drawWithCache {
      val fondo = Brush.linearGradient(listOf(c.arriba, c.abajo), start = Offset.Zero, end = Offset(size.width, size.height))
      val brillo =
        Brush.radialGradient(
          listOf(Color.White.copy(alpha = c.brillo), Color.Transparent),
          center = Offset(size.width * 0.18f, 0f),
          radius = size.maxDimension,
        )
      onDrawBehind {
        drawRect(fondo)
        drawRect(brillo)
      }
    },
    contentAlignment = Alignment.Center,
  ) {
    Icon(especial.icono, null, Modifier.fillMaxSize(0.44f), tint = c.icono)
  }
}

/** Un cuadro suave del color de la app con su ícono: «Crear una lista», «Nueva lista», «Eliminadas», una lista sin canciones. */
@Composable
fun CuadroTonal(icono: ImageVector, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val c = coloresDe(ArteEspecial.CARPETA)
  Box(
    modifier.clip(RoundedCornerShape(redondeo.dp)).background(Brush.linearGradient(listOf(c.arriba, c.abajo))),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icono, null, Modifier.fillMaxSize(0.44f), tint = c.icono)
  }
}
