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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.reglas.cuadroDeCaratula
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.ui.ArteDeMezcla
import io.github.camilo13.tonada.ui.CuadroTonal
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LocalTemaClaro
import io.github.camilo13.tonada.ui.MarcoDeArtista
import io.github.camilo13.tonada.ui.MarcoDeInternet
import io.github.camilo13.tonada.ui.colorDe
import io.github.camilo13.tonada.ui.colorDeFondo
import io.github.camilo13.tonada.youtube.EnInternet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.IOException
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image as ImagenSkia
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/** Las carátulas ya leídas, chicas y grandes: las de los archivos y las de internet, que llegan con [traer]. Solo se toca desde la pantalla. */
class Caratulas(private val carpeta: Carpeta, private val traer: suspend (String) -> ByteArray) {
  /** [imagen] es null si ya se sabe que no trae. */
  private class Leida(val imagen: ImageBitmap?)

  /** Hasta [caben] puntos entre todas. */
  private class Guardadas(private val caben: Int) {
    private val todas = LinkedHashMap<String, Leida>()
    private var puntos = 0

    private fun Leida?.ocupa() = this?.imagen?.let { it.width * it.height } ?: 0

    operator fun get(llave: String): Leida? = todas.remove(llave)?.also { todas[llave] = it }

    operator fun set(llave: String, l: Leida) {
      puntos += l.ocupa() - todas.remove(llave).ocupa()
      todas[llave] = l
      // Salen las que llevan más tiempo sin verse.
      while (puntos > caben && todas.size > 1) puntos -= todas.remove(todas.keys.first()).ocupa()
    }
  }

  // Cada punto son 4 bytes: unos 40 MB de cada una. Caben 400 chicas de tu música y 20 grandes.
  private val chicas = Guardadas(400 * CHICA * CHICA)
  private val grandes = Guardadas(20 * GRANDE * GRANDE)

  private fun donde(grande: Boolean) = if (grande) grandes else chicas

  // Si el archivo cambia, cambia su tamaño.
  private fun llave(c: Cancion) = "${c.id}:${c.tamano}"

  fun yaLeida(c: Cancion, grande: Boolean): ImageBitmap? = donde(grande)[llave(c)]?.imagen

  suspend fun leer(c: Cancion, grande: Boolean): ImageBitmap? {
    donde(grande)[llave(c)]?.let { return it.imagen }
    val imagen =
      withContext(LECTORES) {
        // Una imagen dañada es como no tener.
        carpeta.etiquetas(carpeta.rutaDe(c))?.caratula?.let { runCatching { cuadrada(it, if (grande) GRANDE else CHICA) }.getOrNull() }
      }
    donde(grande)[llave(c)] = Leida(imagen)
    return imagen
  }

  fun yaTraida(url: String, grande: Boolean): ImageBitmap? = donde(grande)[url]?.imagen

  /** La de internet, o null si no llegó: se vuelve a pedir la próxima vez que se vea. */
  suspend fun traer(url: String, grande: Boolean): ImageBitmap? {
    yaTraida(url, grande)?.let { return it }
    val imagen =
      withContext(LECTORES) {
        try {
          traer(if (grande) imagenGrande(url) else url).let { runCatching { cuadrada(it, if (grande) GRANDE else DE_TARJETA) }.getOrNull() }
        } catch (_: IOException) {
          null
        }
      }
    if (imagen != null) donde(grande)[url] = Leida(imagen)
    return imagen
  }

  private companion object {
    val LECTORES = Dispatchers.IO.limitedParallelism(3)
    const val GRANDE = 720
    const val CHICA = 160

    /** Las de internet también van en las tarjetas del Inicio. */
    const val DE_TARJETA = 240
  }
}

val LocalCaratulas = staticCompositionLocalOf<Caratulas> { error("Sin carátulas") }

/** El cuadro del centro, del tamaño en que se va a ver. A las de los videos se les quitan las franjas negras. */
private fun cuadrada(bytes: ByteArray, maximo: Int): ImageBitmap {
  val original = ImagenSkia.makeFromEncoded(bytes)
  val puntos = Bitmap.makeFromImage(original)
  val c = cuadroDeCaratula(puntos.width, puntos.height) { x, y -> puntos.getColor(x, y) }
  val lado = minOf(maximo, c.lado)
  val s = Surface.makeRasterN32Premul(lado, lado)
  val cuadro = Rect.makeXYWH(c.x.toFloat(), c.y.toFloat(), c.lado.toFloat(), c.lado.toFloat())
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

@Composable
private fun imagenDeInternet(url: String, grande: Boolean): ImageBitmap? {
  val caratulas = LocalCaratulas.current
  var imagen by remember(url, grande) { mutableStateOf(caratulas.yaTraida(url, grande)) }
  LaunchedEffect(url, grande) { if (imagen == null) imagen = caratulas.traer(url, grande) }
  return imagen
}

/** La de una canción de internet. */
@Composable
fun CaratulaDeInternet(c: EnInternet, modifier: Modifier = Modifier, forma: Shape = RoundedCornerShape(6.dp), grande: Boolean = false) {
  MarcoDeInternet(c, modifier, forma) { url -> imagenDeInternet(url, grande)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** Un artista de internet en redondo: su foto si la trae; mientras, sus iniciales. */
@Composable
fun RetratoDeArtista(nombre: String, url: String?, modifier: Modifier = Modifier, grande: Boolean = false) {
  MarcoDeArtista(nombre, modifier) { url?.let { imagenDeInternet(it, grande) }?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** La carátula de una mezcla: cuatro de sus canciones. [n]: cuál de las mezclas es. */
@Composable
fun ArteDeMezcla(m: Mezcla, n: Int, modifier: Modifier) = ArteDeMezcla(m, n, modifier) { c, suyo -> CaratulaDeInternet(c, suyo, RectangleShape) }

/** La de una de la cola, venga de donde venga. */
@Composable
fun PortadaDe(c: EnLaCola, modifier: Modifier = Modifier, forma: Shape = RoundedCornerShape(6.dp), grande: Boolean = false) {
  c.archivo?.let { Portada(it, modifier, forma, grande) } ?: c.deInternet?.let { CaratulaDeInternet(it, modifier, forma, grande) }
}

/** El color de la carátula, para el fondo del reproductor grande. */
@Composable
fun colorDeLaPortada(c: EnLaCola): Color {
  val imagen = c.archivo?.let { imagenDe(it, grande = false) } ?: c.deInternet?.imagen?.let { imagenDeInternet(it, grande = false) }
  return remember(imagen, c.id) { colorDeFondo(imagen?.let { i -> IntArray(i.width * i.height).also(i::readPixels) }, c.archivo?.album ?: c.artista) }
}

/** La de una lista de la persona: la de su primera canción, o el ícono de lista. */
@Composable
fun ArteDeLista(canciones: List<Cancion>, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val primera = canciones.firstOrNull()
  if (primera != null) Portada(primera, modifier, RoundedCornerShape(redondeo.dp)) else CuadroTonal(Iconos.lista, modifier, redondeo)
}
