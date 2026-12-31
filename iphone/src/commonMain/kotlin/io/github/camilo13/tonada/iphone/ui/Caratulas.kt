package io.github.camilo13.tonada.iphone.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.ui.CuadroTonal
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LocalTemaClaro
import io.github.camilo13.tonada.ui.colorDe
import io.github.camilo13.tonada.ui.colorDeFondo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as ImagenSkia
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/** Las carátulas ya leídas, chicas y grandes. Solo se toca desde la pantalla. */
class Caratulas(private val carpeta: Carpeta) {
  /** [imagen] es null si ya se sabe que no trae. */
  private class Leida(val imagen: ImageBitmap?)

  private class Guardadas(private val caben: Int) {
    private val todas = LinkedHashMap<String, Leida>()

    operator fun get(llave: String): Leida? = todas.remove(llave)?.also { todas[llave] = it }

    operator fun set(llave: String, l: Leida) {
      todas[llave] = l
      // La que lleva más tiempo sin verse.
      if (todas.size > caben) todas.remove(todas.keys.first())
    }
  }

  // Una grande ocupa casi 2 MB.
  private val chicas = Guardadas(400)
  private val grandes = Guardadas(20)

  private fun donde(grande: Boolean) = if (grande) grandes else chicas

  // Si el archivo cambia, cambia su tamaño.
  private fun llave(c: Cancion) = "${c.id}:${c.tamano}"

  fun yaLeida(c: Cancion, grande: Boolean): ImageBitmap? = donde(grande)[llave(c)]?.imagen

  suspend fun leer(c: Cancion, grande: Boolean): ImageBitmap? {
    donde(grande)[llave(c)]?.let { return it.imagen }
    val imagen =
      withContext(LECTORES) {
        // Una imagen dañada es como no tener.
        carpeta.etiquetas(carpeta.rutaDe(c))?.caratula?.let { runCatching { cuadrada(it, if (grande) 720 else 160) }.getOrNull() }
      }
    donde(grande)[llave(c)] = Leida(imagen)
    return imagen
  }

  private companion object {
    val LECTORES = Dispatchers.IO.limitedParallelism(3)
  }
}

val LocalCaratulas = staticCompositionLocalOf<Caratulas> { error("Sin carátulas") }

/** El cuadro del centro, del tamaño en que se va a ver. */
private fun cuadrada(bytes: ByteArray, maximo: Int): ImageBitmap {
  val original = ImagenSkia.makeFromEncoded(bytes)
  val corte = minOf(original.width, original.height).toFloat()
  val lado = minOf(maximo, corte.toInt())
  val s = Surface.makeRasterN32Premul(lado, lado)
  val cuadro = Rect.makeXYWH((original.width - corte) / 2, (original.height - corte) / 2, corte, corte)
  s.canvas.drawImageRect(original, cuadro, Rect.makeWH(lado.toFloat(), lado.toFloat()), SamplingMode.MITCHELL, null, true)
  return s.makeImageSnapshot().toComposeImageBitmap()
}

/** La que ya está o, si hay que leerla, null mientras llega. */
@Composable
private fun imagenDe(c: Cancion, grande: Boolean): ImageBitmap? {
  val caratulas = LocalCaratulas.current
  var imagen by remember(c.id, c.tamano, grande) { mutableStateOf(caratulas.yaLeida(c, grande)) }
  LaunchedEffect(c.id, c.tamano, grande) { if (imagen == null) imagen = caratulas.leer(c, grande) }
  return imagen
}

/** La carátula de una canción o, si no trae, un cuadro del color de su álbum con una nota. */
@Composable
fun Portada(c: Cancion, modifier: Modifier = Modifier, forma: Shape = RoundedCornerShape(6.dp), grande: Boolean = false) {
  val imagen = imagenDe(c, grande)
  val (fondo, tinta) = colorDe(c.album ?: c.artista, LocalTemaClaro.current)
  Box(modifier.clip(forma).background(fondo), contentAlignment = Alignment.Center) {
    if (imagen != null) Image(imagen, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Iconos.nota, null, Modifier.fillMaxSize(0.42f), tint = tinta)
  }
}

/** El color de la carátula, para el fondo del reproductor grande. */
@Composable
fun colorDeLaPortada(c: Cancion): Color {
  val imagen = imagenDe(c, grande = false)
  return remember(imagen, c.id) { colorDeFondo(imagen?.let { i -> IntArray(i.width * i.height).also(i::readPixels) }, c.album ?: c.artista) }
}

/** La de una lista de la persona: la de su primera canción, o el ícono de lista. */
@Composable
fun ArteDeLista(canciones: List<Cancion>, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val primera = canciones.firstOrNull()
  if (primera != null) Portada(primera, modifier, RoundedCornerShape(redondeo.dp)) else CuadroTonal(Iconos.lista, modifier, redondeo)
}
