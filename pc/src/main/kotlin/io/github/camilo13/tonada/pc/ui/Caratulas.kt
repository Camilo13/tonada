package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.MOMENTOS
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.esImagenDeInternet
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LocalTemaClaro
import io.github.camilo13.tonada.ui.colorDe
import io.github.camilo13.tonada.ui.colorDeBaldosa
import io.github.camilo13.tonada.ui.colorDeFondo
import io.github.camilo13.tonada.ui.girarTono
import io.github.camilo13.tonada.ui.iniciales
import io.github.camilo13.tonada.ui.tintaSobre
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

  // Una grande ocupa casi 1 MB.
  private val chicasDeInternet = guardadas(400)
  private val grandesDeInternet = guardadas(60)

  private fun deInternet(grande: Boolean) = if (grande) grandesDeInternet else chicasDeInternet

  fun yaTraida(url: String?, grande: Boolean): ImageBitmap? = url?.let { deInternet(grande)[it]?.imagen }

  /** La de una de internet. Solo de los servidores de carátulas de YouTube y de Spotify. */
  suspend fun traer(url: String, grande: Boolean, pedir: (String) -> ByteArray): ImageBitmap? {
    if (!esImagenDeInternet(url)) return null
    yaTraida(url, grande)?.let { return it }
    return withContext(lectores) {
      // Si no llega o está dañada, se queda el cuadro de color; la próxima vez se intenta de nuevo.
      runCatching { cuadrada(pedir(if (grande) imagenGrande(url) else url), if (grande) 480 else 128) }.getOrNull()?.also { deInternet(grande)[url] = Leida(it) }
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

/** La carátula de una canción o, si no trae, un cuadro del color de su álbum con una nota. */
@Composable
fun Portada(c: Cancion, modifier: Modifier = Modifier, grande: Boolean = false, forma: Shape = RoundedCornerShape(4.dp)) {
  Marco(imagenDe(c, grande), c.album ?: c.artista, modifier, forma)
}

@Composable
private fun imagenDe(c: Cancion, grande: Boolean): ImageBitmap? =
  imagenQueLlega(listOf(c.id, c.tamano, grande), { Caratulas.yaLeida(c, grande) }) { Caratulas.leer(c, grande) }

/** El color de la carátula de lo que suena, para el fondo del reproductor grande. */
@Composable
fun colorDeLaPortada(c: EnLaCola): Color {
  val archivo = c.archivo
  val imagen = if (archivo != null) imagenDe(archivo, grande = false) else imagenDeInternet(c.deInternet?.imagen, grande = false)
  return remember(imagen, c.id) { colorDeFondo(imagen?.let { i -> IntArray(i.width * i.height).also(i::readPixels) }, archivo?.album ?: c.artista) }
}

/** La carátula de una de internet; mientras llega (o si no hay), un cuadro de color con una nota. */
@Composable
fun PortadaDeInternet(url: String?, deQuien: String?, modifier: Modifier = Modifier, grande: Boolean = false, forma: Shape = RoundedCornerShape(4.dp)) {
  Marco(imagenDeInternet(url, grande), deQuien, modifier, forma)
}

@Composable
private fun imagenDeInternet(url: String?, grande: Boolean): ImageBitmap? {
  val internet = LocalVentana.current.tonada.internet
  return imagenQueLlega(listOf(url, grande), { Caratulas.yaTraida(url, grande) }) { url?.let { Caratulas.traer(it, grande, internet::caratula) } }
}

/** La que ya está o, si hay que leerla, null mientras llega. Al cambiar de [cual] no se queda la de antes ni un instante. */
@Composable
private fun imagenQueLlega(cual: Any, ya: () -> ImageBitmap?, leer: suspend () -> ImageBitmap?): ImageBitmap? {
  var imagen by remember(cual) { mutableStateOf(ya()) }
  LaunchedEffect(cual) { if (imagen == null) imagen = leer() }
  return imagen
}

/** Un artista de internet en redondo: su foto si la trae; mientras, sus iniciales. */
@Composable
fun RetratoDeArtista(nombre: String, url: String?, modifier: Modifier = Modifier, grande: Boolean = true) {
  val (fondo, tinta) = colorDe(nombre, LocalTemaClaro.current)
  val imagen = imagenDeInternet(url, grande)
  Box(modifier.clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
    if (imagen != null) Image(imagen, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Text(iniciales(nombre), color = tinta, fontWeight = FontWeight.Bold, fontSize = if (grande) 32.sp else 18.sp)
  }
}

/** La carátula de una mezcla: cuatro de sus canciones, sobre un tono del color de la app. [n]: cuál de las mezclas es. */
@Composable
fun ArteDeMezcla(m: Mezcla, n: Int, modifier: Modifier = Modifier) {
  val acento = MaterialTheme.colorScheme.primary
  val desde = girarTono(acento, 24f * n)
  val hasta = girarTono(acento, 24f * n + 40f, 0.45f)
  val cuatro = m.canciones.drop(1).filter { it.imagen != null }.take(4)
  Box(modifier.clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(desde, hasta))), contentAlignment = Alignment.Center) {
    if (cuatro.size == 4) {
      Column { for (fila in cuatro.chunked(2)) Row(Modifier.weight(1f)) { for (c in fila) PortadaDeInternet(c.imagen, c.artista, Modifier.weight(1f).fillMaxSize(), forma = RectangleShape) } }
    } else {
      Icon(Iconos.aleatorio, null, Modifier.fillMaxSize(0.42f), tint = tintaSobre(desde, hasta))
    }
    Text(
      "Mezcla",
      Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(acento).padding(horizontal = 6.dp, vertical = 2.dp),
      color = MaterialTheme.colorScheme.onPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
    )
  }
}

/** El cuadro de un género o un momento, del color de su baldosa. */
@Composable
fun CuadroDeRincon(r: Rincon, modifier: Modifier = Modifier) {
  val i = GENEROS.indexOf(r)
  val fondo = colorDeBaldosa(MaterialTheme.colorScheme.primary, if (i >= 0) i else MOMENTOS.indexOf(r).coerceAtLeast(0), if (i >= 0) 0f else GIRO_DE_MOMENTOS)
  Box(modifier.clip(RoundedCornerShape(8.dp)).background(fondo), contentAlignment = Alignment.Center) { Icon(Iconos.nota, null, Modifier.fillMaxSize(0.42f), tint = tintaSobre(fondo)) }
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
