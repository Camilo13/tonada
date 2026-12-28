package io.github.camilo13.tonada.ui

import android.graphics.BitmapFactory
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import io.github.camilo13.tonada.reglas.esImagenDeInternet
import io.github.camilo13.tonada.youtube.ConexionHttp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** La carátula de una canción de «En internet», por su dirección en YouTube. */
data class ImagenDeInternet(val url: String)

/**
 * Baja las carátulas de internet (Buscar, el Inicio y Explorar) con la misma conexión que el resto
 * de YouTube, sin otra librería. Solo de los servidores de imágenes de YouTube y nada más grande
 * que [MAXIMO]. Se guardan en el celular hasta 30 MB (Coil borra solo las más viejas): volver al
 * Inicio no gasta internet en las mismas carátulas.
 */
class ImagenDeInternetFetcher(private val dato: ImagenDeInternet, private val opciones: Options, private val guardadas: DiskCache?) : Fetcher {
  override suspend fun fetch(): FetchResult {
    if (!esImagenDeInternet(dato.url)) throw IOException("No es una imagen de YouTube ni de Spotify")
    var delCelular = false
    val bytes =
      runInterruptible(Dispatchers.IO) {
        guardadas?.leer(dato.url)?.also { delCelular = true } ?: conexion.todo(dato.url, MAXIMO)
      }
    val ancho = opciones.size.width.pxOrElse { GRANDE }.coerceIn(1, GRANDE)
    val alto = opciones.size.height.pxOrElse { GRANDE }.coerceIn(1, GRANDE)
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
    var muestra = 1
    while (medidas.outWidth / (muestra * 2) >= ancho && medidas.outHeight / (muestra * 2) >= alto) muestra *= 2
    val imagen = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra })
    if (imagen == null) {
      // Dañada (o una página de error): si venía del celular se borra, para traerla bien la próxima vez.
      if (delCelular) guardadas?.remove(dato.url)
      throw IOException("Imagen dañada")
    }
    // Se guarda en el celular solo si se pudo abrir.
    if (!delCelular) runInterruptible(Dispatchers.IO) { guardadas?.escribir(dato.url, bytes) }
    return ImageFetchResult(image = imagen.asImage(), isSampled = muestra > 1, dataSource = if (delCelular) DataSource.DISK else DataSource.NETWORK)
  }

  class Factory : Fetcher.Factory<ImagenDeInternet> {
    override fun create(data: ImagenDeInternet, options: Options, imageLoader: ImageLoader): Fetcher = ImagenDeInternetFetcher(data, options, imageLoader.diskCache)
  }

  class Llave : Keyer<ImagenDeInternet> {
    override fun key(data: ImagenDeInternet, options: Options): String = "internet:${data.url}"
  }

  private companion object {
    const val GRANDE = 480
    const val MAXIMO = 1024 * 1024
    val conexion = ConexionHttp()
  }
}

private fun DiskCache.leer(llave: String): ByteArray? =
  try {
    openSnapshot(llave)?.use { fileSystem.read(it.data) { readByteArray() } }
  } catch (_: IOException) {
    null
  }

private fun DiskCache.escribir(llave: String, bytes: ByteArray) {
  val editor = openEditor(llave) ?: return
  try {
    fileSystem.write(editor.data) { write(bytes) }
    editor.commit()
  } catch (_: IOException) {
    editor.abort()
  }
}
