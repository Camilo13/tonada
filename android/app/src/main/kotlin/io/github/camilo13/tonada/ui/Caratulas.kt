package io.github.camilo13.tonada.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.scale
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.pxOrElse
import coil3.toBitmap
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.uriDe
import io.github.camilo13.tonada.reglas.tono
import io.github.camilo13.tonada.youtube.EnInternet
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** La carátula que trae el archivo de audio por dentro. */
data class CaratulaDe(val mediaStoreId: Long)

/**
 * Saca la carátula del archivo, del tamaño en que se va a mostrar. Desde Android 10 la pide al
 * sistema, que ya las tiene guardadas en pequeño; antes, la lee del archivo. Las canciones sin
 * carátula se recuerdan para no volver a abrir el archivo cada vez que pasan por la pantalla.
 */
class CaratulaFetcher(private val dato: CaratulaDe, private val opciones: Options) : Fetcher {
  override suspend fun fetch(): FetchResult {
    val ancho = opciones.size.width.pxOrElse { GRANDE }.coerceIn(1, GRANDE)
    val alto = opciones.size.height.pxOrElse { GRANDE }.coerceIn(1, GRANDE)
    val imagen = leerCaratula(opciones.context, dato.mediaStoreId, ancho, alto)
    return ImageFetchResult(image = imagen.asImage(), isSampled = true, dataSource = DataSource.DISK)
  }

  class Factory : Fetcher.Factory<CaratulaDe> {
    override fun create(data: CaratulaDe, options: Options, imageLoader: ImageLoader): Fetcher = CaratulaFetcher(data, options)
  }

  class Llave : Keyer<CaratulaDe> {
    override fun key(data: CaratulaDe, options: Options): String = "caratula:${data.mediaStoreId}"
  }

  private companion object {
    const val GRANDE = 720
  }
}

private val SIN_CARATULA: MutableSet<Long> = ConcurrentHashMap.newKeySet()

/** Lee la carátula de un archivo. Lanza IOException si no tiene. Hay que llamarla fuera del hilo principal. */
private fun leerCaratula(contexto: Context, n: Long, ancho: Int, alto: Int): Bitmap {
  if (n in SIN_CARATULA) throw IOException("Sin carátula")
  try {
    if (Build.VERSION.SDK_INT >= 29) return contexto.contentResolver.loadThumbnail(uriDe(n), Size(ancho, alto), null)
    return MediaMetadataRetriever().run {
      try {
        setDataSource(contexto, uriDe(n))
        val bytes = embeddedPicture ?: throw IOException("Sin carátula")
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
        var muestra = 1
        while (medidas.outWidth / (muestra * 2) >= ancho && medidas.outHeight / (muestra * 2) >= alto) muestra *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra })
          ?: throw IOException("Carátula dañada")
      } finally {
        release()
      }
    }
  } catch (e: IOException) {
    SIN_CARATULA += n
    throw e
  } catch (e: SecurityException) {
    throw IOException(e)
  }
}

/**
 * El color del reproductor grande, sacado de la carátula como en la web (colorear en js/app.js):
 * el promedio de la carátula en pequeño, donde los colores vivos pesan más que los grises. Si
 * no tiene carátula, uno fijo según el álbum o el artista.
 */
suspend fun colorDelReproductor(contexto: Context, c: Cancion): Color {
  val promedio =
    c.mediaStoreId?.let { n ->
      withContext(Dispatchers.IO) {
        runCatching {
          val chica = leerCaratula(contexto, n, 96, 96).copy(Bitmap.Config.ARGB_8888, false).scale(12, 12)
          val pixeles = IntArray(144).also { chica.getPixels(it, 0, 12, 0, 0, 12, 12) }
          promedioVivo(pixeles)
        }.getOrNull()
      }
    }
  return colorDeFondo(promedio, c.album ?: c.artista)
}

/** Lo mismo con una canción en línea, con la carátula de YouTube Music (la misma que se ve, en pequeño). */
suspend fun colorDelReproductor(contexto: Context, e: EnInternet): Color {
  val promedio =
    e.imagen?.let { url ->
      // Sin runCatching: si pasan a otra canción, la cancelación tiene que seguir de largo (si
      // no, se pintaría el color de respaldo un instante antes del bueno).
      try {
        val pedido = ImageRequest.Builder(contexto).data(ImagenDeInternet(url)).size(96, 96).allowHardware(false).build()
        val imagen = (SingletonImageLoader.get(contexto).execute(pedido) as? SuccessResult)?.image
        imagen?.let {
          withContext(Dispatchers.Default) {
            val chica = it.toBitmap().copy(Bitmap.Config.ARGB_8888, false).scale(12, 12)
            val pixeles = IntArray(144).also { p -> chica.getPixels(p, 0, 12, 0, 0, 12, 12) }
            promedioVivo(pixeles)
          }
        }
      } catch (x: CancellationException) {
        throw x
      } catch (_: Exception) {
        null
      }
    }
  return colorDeFondo(promedio, e.artista ?: e.titulo)
}

/** El color del reproductor con el promedio de la carátula; sin carátula, uno fijo según [respaldo]. */
private fun colorDeFondo(promedio: IntArray?, respaldo: String?): Color {
  if (promedio == null) return Color.hsl(tono(respaldo).toFloat(), 0.35f, 0.38f)
  val hsl = FloatArray(3)
  ColorUtils.RGBToHSL(promedio[0], promedio[1], promedio[2], hsl)
  return Color.hsl(hsl[0], minOf(0.6f, hsl[1]), 0.42f)
}

private fun promedioVivo(pixeles: IntArray): IntArray {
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
  return intArrayOf((r / peso).toInt(), (g / peso).toInt(), (b / peso).toInt())
}

/** El color de fondo de una carátula que no hay y el de su nota, igual que en la web (más claro en el modo sol). */
fun colorDe(texto: String?, claro: Boolean = false): Pair<Color, Color> {
  val t = tono(texto).toFloat()
  return if (claro) Color.hsl(t, 0.40f, 0.84f) to Color.hsl(t, 0.40f, 0.32f)
  else Color.hsl(t, 0.30f, 0.25f) to Color.hsl(t, 0.40f, 0.70f)
}

/**
 * La carátula de una canción. Mientras carga, o si no tiene, un cuadro del color de su álbum
 * (o artista) con una nota, como en la web: cada álbum siempre del mismo color.
 */
@Composable
fun Portada(c: Cancion, modifier: Modifier = Modifier, forma: Shape = RoundedCornerShape(4.dp)) {
  val (fondo, tinta) = colorDe(c.album ?: c.artista, LocalTemaClaro.current)
  Box(modifier.clip(forma).background(fondo), contentAlignment = Alignment.Center) {
    Icon(Iconos.nota, null, Modifier.fillMaxSize(0.42f), tint = tinta)
    c.mediaStoreId?.let { n ->
      AsyncImage(
        model = CaratulaDe(n),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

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
 * Corre el tono de un color unos grados en la rueda de colores y lo oscurece [sombra] sin que se
 * ensucie: baja la luz pero sube un poco lo vivo. Si el tono caería en el amarillo o el oliva
 * (de 45 a 100 grados, que oscuros se ven sucios), se corre para el otro lado.
 */
fun girarTono(c: Color, grados: Float, sombra: Float = 0f): Color {
  val hsv = FloatArray(3)
  android.graphics.Color.colorToHSV(c.toArgb(), hsv)
  val destino = ((hsv[0] + grados) % 360f + 360f) % 360f
  val giro = if (destino in 45f..100f) -grados else grados
  hsv[0] = ((hsv[0] + giro) % 360f + 360f) % 360f
  hsv[2] *= 1f - sombra
  hsv[1] = minOf(1f, hsv[1] + sombra * 0.35f)
  return Color(android.graphics.Color.HSVToColor(hsv))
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
