package io.github.camilo13.tonada.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * El logo plano de Tonada (las tres ondas, la nota y el sol con el play), con los caminos del
 * diseño en una cuadrícula de 1024. Se pinta de un solo color, así que sigue al color que elige
 * la persona en Ajustes. res/drawable/logo_inicio.xml (la pantalla con que abre Android) y
 * res/drawable/logo_icono.xml (el ícono del celular) son el mismo dibujo.
 */
private object Caminos {
  /** El centro de las ondas y del sol. */
  val centro = Offset(511.5f, 521.5f)

  /** De adentro hacia afuera; empiezan junto a la bandera de la nota y terminan junto a la plica. */
  val ondas =
    listOf(
      "M724.6,449.4A225,225 0 1 1 553,300.4L553,326.9A199,199 0 1 0 704.8,474.4Z",
      "M749.4,375.7A279,279 0 1 1 553,245.6L553,271.9A253,253 0 1 0 740.8,414.6Z",
      "M714.2,257.3A333,333 0 1 1 553,191.1L553,217.3A307,307 0 1 0 746.7,324.2Z",
    )
  const val RAYOS =
    "M489.5,405L511.5,352L533.5,405ZM628,499.5L681,521.5L628,543.5ZM609.4,588.3L631.4,641.4L578.3,619.4ZM533.5,638L511.5,691L489.5,638ZM444.7,619.4L391.6,641.4L413.6,588.3ZM395,543.5L342,521.5L395,499.5ZM413.6,454.7L391.6,401.6L444.7,423.6Z"
  /** El sol, con el play recortado. */
  const val SOL = "M414,521.5a97.5,97.5 0 1 0 195,0a97.5,97.5 0 1 0 -195,0ZM486,480Q480,477 480,484L480,560Q480,567 486,564L553,526Q559,521.5 553,517Z"
  const val NOTA =
    "M578,172Q578,168 582,168L605,168Q609,168 610,172C614,190 630,214 655,238C690,268 727,300 726,360C725,405 708,435 688,456C697,420 703,385 693,352C682,316 650,292 609,281L609,521.5L578,521.5Z"
}

private fun camino(d: String, parImpar: Boolean = false): Path =
  PathParser().parsePathString(d).toPath().apply { if (parImpar) fillType = PathFillType.EvenOdd }

/** Los caminos se arman una sola vez para toda la app. */
private val ondas by lazy { Caminos.ondas.map { camino(it) } }
private val rayos by lazy { camino(Caminos.RAYOS) }
private val sol by lazy { camino(Caminos.SOL, parImpar = true) }
private val nota by lazy { camino(Caminos.NOTA) }

/** El lado de la cuadrícula del logo. */
private const val LADO = 1024f

/**
 * El logo del color que se le pida. [onda] y [brillo] son para la entrada: cuánto crece cada
 * onda (0 la de adentro) y el sol; se leen al dibujar, así que animarlos no recompone nada.
 * [marco] y [corrimiento] ponen el dibujo dentro de un cuadro más grande, como el de Android.
 */
@Composable
fun Logo(
  color: () -> Color,
  modifier: Modifier = Modifier,
  onda: (Int) -> Float = { 1f },
  brillo: () -> Float = { 1f },
  marco: Float = LADO,
  corrimiento: Offset = Offset.Zero,
) {
  Canvas(modifier.clearAndSetSemantics {}) {
    val c = color()
    scale(size.minDimension / marco, pivot = Offset.Zero) {
      translate(corrimiento.x, corrimiento.y) {
        ondas.forEachIndexed { i, o -> scale(onda(i), pivot = Caminos.centro) { drawPath(o, c) } }
        scale(brillo(), pivot = Caminos.centro) { drawPath(rayos, c) }
        drawPath(sol, c)
        drawPath(nota, c)
      }
    }
  }
}

@Composable
fun Logo(color: Color, modifier: Modifier = Modifier) {
  val actual by rememberUpdatedState(color)
  Logo(color = { actual }, modifier = modifier)
}

/** El fondo y el color del logo de la pantalla con que abre Android (res/values/colores.xml). */
val FONDO_ENTRADA = Color(0xFF0F1115)
private val BLANCO_ENTRADA = Color(0xFFF2F4F8)

/**
 * La entrada, como la de Spotify, en el celular y en el computador. Android muestra el logo blanco
 * mientras arranca la app y aquí sigue el mismo logo, en el mismo lugar. Cuando llega el color elegido, el logo se pinta de ese
 * color mientras las ondas y el sol laten una vez, y se va cuando la música está lista (nunca
 * antes de que termine el latido), o a los 2,5 s pase lo que pase. [acento] es null mientras se
 * leen los ajustes.
 */
@Composable
fun Entrada(acento: Color?, listo: Boolean, alTerminar: () -> Unit) {
  val tinta = remember { Animatable(0f) }
  val latidos = remember { List(3) { Animatable(1f) } }
  val brillo = remember { Animatable(1f) }
  val salida = remember { Animatable(0f) }
  var latio by remember { mutableStateOf(false) }
  var vencida by remember { mutableStateOf(false) }
  val acentoActual by rememberUpdatedState(acento)
  val listoActual by rememberUpdatedState(listo)
  val alTerminarActual by rememberUpdatedState(alTerminar)
  val color by rememberUpdatedState(acento ?: BLANCO_ENTRADA)
  LaunchedEffect(Unit) {
    // El color se lee en un instante; si tardara, el logo late en blanco.
    withTimeoutOrNull(1_500) { snapshotFlow { acentoActual }.first { it != null } }
    esperarFluidez(500)
    launch { tinta.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    // Las ondas salen del centro hacia afuera, como el sonido.
    latidos.forEachIndexed { i, o ->
      launch {
        delay(i * 90L)
        o.animateTo(1.05f, tween(220, easing = FastOutSlowInEasing))
        o.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
      }
    }
    launch {
      brillo.animateTo(1.14f, tween(260, easing = FastOutSlowInEasing))
      brillo.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
    }
    delay(650)
    latio = true
  }
  LaunchedEffect(Unit) {
    delay(2_500)
    vencida = true
  }
  LaunchedEffect(Unit) {
    snapshotFlow { latio && (listoActual || vencida) }.first { it }
    // Debajo se acaba de armar la pantalla con la música: se sale cuando ya va fluida.
    esperarFluidez(700)
    salida.animateTo(1f, tween(280))
    alTerminarActual()
  }
  Box(
    Modifier.fillMaxSize()
      .graphicsLayer { alpha = 1f - salida.value }
      .background(FONDO_ENTRADA)
      // Mientras se ve, los toques no pasan a la pantalla de abajo.
      .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    contentAlignment = Alignment.Center,
  ) {
    Logo(
      color = { lerp(BLANCO_ENTRADA, color, tinta.value) },
      // El mismo tamaño y el mismo margen que logo_inicio.xml, para que no salte al cambiar.
      modifier =
        Modifier.size(288.dp).graphicsLayer {
          val s = 1f + 0.08f * salida.value
          scaleX = s
          scaleY = s
        },
      onda = { latidos[it].value },
      brillo = { brillo.value },
      marco = 1120f,
      corrimiento = Offset(48.5f, 38.5f),
    )
  }
}

/**
 * Espera a que la pantalla vaya fluida (tres cuadros seguidos a tiempo), para que la entrada no
 * salte en un celular lento mientras la app termina de arrancar; a lo sumo [maximoMs].
 */
private suspend fun esperarFluidez(maximoMs: Long) {
  withTimeoutOrNull(maximoMs) {
    var antes = withFrameNanos { it }
    var seguidos = 0
    while (seguidos < 2) {
      val ahora = withFrameNanos { it }
      seguidos = if (ahora - antes < 50_000_000L) seguidos + 1 else 0
      antes = ahora
    }
  }
}
