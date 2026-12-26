package io.github.camilo13.tonada.importar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.graphics.get
import androidx.core.graphics.scale
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.nombreParaGuardar
import io.github.camilo13.tonada.reglas.porcentaje
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.youtube.LectorDeYouTube
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Video
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible

/** Cómo va lo que se está bajando de YouTube, para la tarjeta de arriba del reproductor. */
data class Bajada(val texto: String, val fraccion: Float?)

/** Lo que pasó con un video: guardado, ya estaba, o por qué no se pudo. */
internal sealed interface Resultado {
  data class Guardada(val numero: Long, val titulo: String) : Resultado

  /** Ya hay una con el mismo audio: se pregunta antes de bajarla. [titulo] es el del video. */
  data class Tenia(val cancion: Cancion, val titulo: String) : Resultado

  data class Fallo(val motivo: Motivo, val titulo: String?) : Resultado

  data object SinEspacio : Resultado
}

/**
 * Guarda en Música/Tonada la canción de un video de YouTube: pregunta por el video, baja el
 * audio (Opus, el mejor que da YouTube) y lo escribe en un .opus con el nombre, el artista y la
 * imagen del video como carátula. Sin volver a codificar: sale igual que en YouTube.
 */
internal class DesdeYouTube(
  private val contexto: Context,
  private val escribir: suspend (String, Formato, (ParcelFileDescriptor) -> Unit) -> Long,
  private val hayEspacio: (Long) -> Boolean,
  private val avance: (Bajada?) -> Unit,
) {
  private val lector by lazy { LectorDeYouTube() }

  suspend fun guardar(id: String, conocidas: List<Cancion>, forzar: Boolean): Resultado {
    avance(Bajada(textoBajando(null, null), null))
    val video =
      try {
        runInterruptible { lector.leer(id) }
      } catch (e: NoSePudo) {
        Log.w(TAG, "No se pudo leer el video: ${e.motivo} ${e.cause?.javaClass?.simpleName}")
        return Resultado.Fallo(e.motivo, null)
      }
    val (titulo, artista) = nombreDeVideo(video.titulo, video.canal)
    val destino = nombreParaGuardar(if (artista != null) "$artista - $titulo" else titulo, Formato.OPUS)
    // En toda la música, no solo en Música/Tonada: la de Snaptube se llama distinto.
    if (!forzar) parecida(conocidas, titulo, video.duracionMs)?.let { return Resultado.Tenia(it, titulo) }
    // El audio de paso y lo que queda guardado.
    if (!hayEspacio((video.audio.bytes ?: 0) * 2)) return Resultado.SinEspacio
    if (!video.audio.opus) {
      // Casi todos los videos traen Opus; los que no, no se guardan todavía.
      Log.w(TAG, "El video no trae Opus")
      return Resultado.Fallo(Motivo.CAMBIO, titulo)
    }
    avance(Bajada(textoBajando(titulo, 0), 0f))
    val temporal = File(contexto.cacheDir, "youtube-$id.webm")
    try {
      bajar(video, temporal, titulo)
      currentCoroutineContext().ensureActive()
      avance(Bajada("Guardando «$titulo»…", null))
      val caratula = runInterruptible { lector.imagen(video) }?.let(::cuadrada)
      // PURL: de qué video salió (como lo deja yt-dlp), para verlo en los detalles.
      val etiquetas = listOfNotNull("TITLE" to titulo, artista?.let { "ARTIST" to it }, "PURL" to enlaceDeVideo(id))
      val numero =
        try {
          escribir(destino, Formato.OPUS) { pfd -> pasarAOpus(temporal, pfd, etiquetas, caratula) }
        } catch (e: IllegalStateException) {
          Log.w(TAG, "No se pudo armar el .opus: ${e.message}")
          return Resultado.Fallo(Motivo.CAMBIO, titulo)
        } catch (e: IOException) {
          Log.w(TAG, "No se pudo armar el .opus: ${e.javaClass.simpleName}")
          return Resultado.Fallo(Motivo.CAMBIO, titulo)
        }
      return Resultado.Guardada(numero, titulo)
    } catch (e: NoSePudo) {
      Log.w(TAG, "No se pudo bajar el audio: ${e.motivo} ${e.cause?.javaClass?.simpleName}")
      return Resultado.Fallo(e.motivo, titulo)
    } catch (e: InterruptedIOException) {
      // Si fue porque cancelaron, esto lanza la cancelación; si no, fue el internet.
      currentCoroutineContext().ensureActive()
      return Resultado.Fallo(Motivo.SIN_INTERNET, titulo)
    } finally {
      temporal.delete()
    }
  }

  private suspend fun bajar(video: Video, temporal: File, titulo: String) {
    var ultimo = -1
    var cuando = 0L
    val trabajo = currentCoroutineContext()
    runInterruptible {
      lector.bajar(video.audio, temporal, seguir = { trabajo.isActive }) { hechos, total ->
        val p = porcentaje(hechos, total)
        val ahora = System.currentTimeMillis()
        // Cada punto, y no más de cuatro veces por segundo: la tarjeta y la notificación no se atoran.
        if (p != ultimo && ahora - cuando >= 250) {
          ultimo = p ?: -1
          cuando = ahora
          avance(Bajada(textoBajando(titulo, p), p?.let { it / 100f }))
        }
      }
    }
  }

  /** La pista de Opus del WebM, paquete por paquete, al .opus con las etiquetas. */
  private fun pasarAOpus(origen: File, destino: ParcelFileDescriptor, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?) {
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(origen.path)
      val pista =
        (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_OPUS }
          ?: throw IllegalStateException("No trae Opus")
      val formato = extractor.getTrackFormat(pista)
      val cabecera = formato.getByteBuffer("csd-0")?.let { b -> ByteArray(b.remaining()).also { b.duplicate().get(it) } } ?: throw IllegalStateException("Sin cabecera")
      extractor.selectTrack(pista)
      val maximo = if (formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
      val buffer = ByteBuffer.allocateDirect(maxOf(maximo, 64 * 1024))
      FileOutputStream(destino.fileDescriptor).buffered(64 * 1024).use { salida ->
        EscritorOpus(salida, cabecera, etiquetas, caratula).use { escritor ->
          while (true) {
            buffer.clear()
            val n = extractor.readSampleData(buffer, 0)
            if (n < 0) break
            val paquete = ByteArray(n)
            buffer.get(paquete, 0, n)
            escritor.escribir(paquete)
            extractor.advance()
          }
        }
      }
    } finally {
      extractor.release()
    }
  }

  /**
   * La imagen del video, cuadrada y de 720 como mucho, como las carátulas de un disco. Las de
   * 4:3 de YouTube traen franjas negras arriba y abajo cuando el video es 16:9: esas se quitan
   * primero, para que no queden en la carátula.
   */
  private fun cuadrada(bytes: ByteArray): ImagenDeCaratula? {
    val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    try {
      val ancho = original.width
      var alto = original.height
      if (ancho * 3 == alto * 4 && conFranjas(original)) alto = ancho * 9 / 16
      val lado = minOf(ancho, alto)
      val x = (original.width - lado) / 2
      val y = (original.height - lado) / 2
      val recorte = Bitmap.createBitmap(original, x, y, lado, lado)
      val final = if (lado > CARATULA) recorte.scale(CARATULA, CARATULA) else recorte
      val jpeg = ByteArrayOutputStream().also { final.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
      return ImagenDeCaratula(jpeg, final.width, final.height)
    } catch (e: RuntimeException) {
      return null
    }
  }

  /** Si arriba y abajo, donde irían las franjas del 16:9 en un 4:3, todo es casi negro. */
  private fun conFranjas(imagen: Bitmap): Boolean {
    val franja = imagen.height / 8
    val filas = listOf(franja / 2, imagen.height - 1 - franja / 2)
    return filas.all { y ->
      (0 until imagen.width step maxOf(1, imagen.width / 32)).all { x ->
        val c = imagen[x, y]
        ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF) < 3 * 24
      }
    }
  }

  private companion object {
    const val TAG = "TonadaYouTube"
    const val CARATULA = 720
  }
}
