package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.esImagenDeInternet
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.reglas.tono
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LocalTemaClaro
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as ImagenSkia
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/** Las carátulas ya leídas: abrir el archivo cada vez que una fila entra a la pantalla se notaría. */
private object Caratulas {
  private val lectores = Dispatchers.IO.limitedParallelism(3)
  private val chicas = guardadas(500)
  private val grandes = guardadas(80)

  /** null adentro: ya se sabe que ese archivo no trae carátula. */
  private class Leida(val imagen: ImageBitmap?)

  private fun guardadas(cuantas: Int): MutableMap<String, Leida> =
    Collections.synchronizedMap(
      object : LinkedHashMap<String, Leida>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Leida>) = size > cuantas
      }
    )

  // El tamaño del archivo cambia si le ponen otra carátula.
  private fun llave(c: Cancion) = "${c.id}:${c.tamano}"

  fun yaLeida(c: Cancion, grande: Boolean): ImageBitmap? = (if (grande) grandes else chicas)[llave(c)]?.imagen

  suspend fun leer(c: Cancion, grande: Boolean): ImageBitmap? {
    val donde = if (grande) grandes else chicas
    donde[llave(c)]?.let { return it.imagen }
    return withContext(lectores) {
      val bytes = leerCaratula(rutaDe(c.rutaRelativa, c.nombreArchivo))
      // Una imagen dañada es como no tener.
      val imagen = bytes?.let { runCatching { cuadrada(it, if (grande) 480 else 128) }.getOrNull() }
      donde[llave(c)] = Leida(imagen)
      imagen
    }
  }

  private val deInternet = guardadas(400)

  fun yaTraida(url: String?, grande: Boolean): ImageBitmap? = url?.let { deInternet["$grande:$it"]?.imagen }

  /** La de una de internet. Solo de los servidores de carátulas de YouTube y de Spotify. */
  suspend fun traer(url: String, grande: Boolean, pedir: (String) -> ByteArray): ImageBitmap? {
    if (!esImagenDeInternet(url)) return null
    yaTraida(url, grande)?.let { return it }
    return withContext(lectores) {
      // Si no llega o está dañada, se queda el cuadro de color; la próxima vez se intenta de nuevo.
      runCatching { cuadrada(pedir(if (grande) imagenGrande(url) else url), if (grande) 480 else 128) }.getOrNull()?.also { deInternet["$grande:$url"] = Leida(it) }
    }
  }

  /** El cuadro del centro, del tamaño en que se va a ver. */
  private fun cuadrada(bytes: ByteArray, maximo: Int): ImageBitmap =
    ImagenSkia.makeFromEncoded(bytes).use { original ->
      val corte = minOf(original.width, original.height).toFloat()
      val lado = minOf(maximo, corte.toInt())
      val x = (original.width - corte) / 2
      val y = (original.height - corte) / 2
      Surface.makeRasterN32Premul(lado, lado).use { s ->
        s.canvas.drawImageRect(original, Rect.makeXYWH(x, y, corte, corte), Rect.makeWH(lado.toFloat(), lado.toFloat()), SamplingMode.MITCHELL, null, true)
        s.makeImageSnapshot().toComposeImageBitmap()
      }
    }
}

/** El color de fondo de una carátula que no hay y el de su nota, como en el celular. */
private fun colorDe(texto: String?, claro: Boolean): Pair<Color, Color> {
  val t = tono(texto).toFloat()
  return if (claro) Color.hsl(t, 0.40f, 0.84f) to Color.hsl(t, 0.40f, 0.32f) else Color.hsl(t, 0.30f, 0.25f) to Color.hsl(t, 0.40f, 0.70f)
}

/** La carátula de una canción o, si no trae, un cuadro del color de su álbum con una nota. */
@Composable
fun Portada(c: Cancion, modifier: Modifier = Modifier, grande: Boolean = false, forma: Shape = RoundedCornerShape(4.dp)) {
  val imagen by produceState(Caratulas.yaLeida(c, grande), c.id, c.tamano, grande) { value = Caratulas.leer(c, grande) }
  Marco(imagen, c.album ?: c.artista, modifier, forma)
}

/** La carátula de una de internet; mientras llega (o si no hay), un cuadro de color con una nota. */
@Composable
fun PortadaDeInternet(url: String?, deQuien: String?, modifier: Modifier = Modifier, grande: Boolean = false, forma: Shape = RoundedCornerShape(4.dp)) {
  val internet = LocalVentana.current.tonada.internet
  val imagen by produceState(Caratulas.yaTraida(url, grande), url, grande) { value = url?.let { Caratulas.traer(it, grande, internet::caratula) } }
  Marco(imagen, deQuien, modifier, forma)
}

@Composable
private fun Marco(imagen: ImageBitmap?, deQuien: String?, modifier: Modifier, forma: Shape) {
  val (fondo, tinta) = colorDe(deQuien, LocalTemaClaro.current)
  Box(modifier.clip(forma).background(fondo), contentAlignment = Alignment.Center) {
    if (imagen != null) Image(imagen, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Iconos.nota, null, Modifier.fillMaxSize(0.42f), tint = tinta)
  }
}

/** El cuadro de Me gusta, Escuchadas hace poco, Las que más escuchas, las carpetas y las listas vacías. */
@Composable
fun CuadroConIcono(icono: ImageVector, modifier: Modifier = Modifier, forma: Shape = RoundedCornerShape(4.dp)) {
  val c = MaterialTheme.colorScheme
  Box(
    modifier.clip(forma).background(Brush.linearGradient(listOf(lerp(c.primary, Color.White, 0.10f), lerp(c.primary, Color.Black, 0.35f)))),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icono, null, Modifier.fillMaxSize(0.42f), tint = c.onPrimary)
  }
}

fun iconoDeVentana(): Painter {
  val bytes = checkNotNull(object {}.javaClass.getResourceAsStream("/tonada.png")) { "Falta tonada.png" }.use { it.readBytes() }
  return BitmapPainter(ImagenSkia.makeFromEncoded(bytes).toComposeImageBitmap())
}
