package io.github.camilo13.tonada.importar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.ParcelFileDescriptor
import android.text.format.DateFormat
import android.util.Log
import androidx.core.graphics.get
import androidx.core.graphics.scale
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.DesdeNombre
import io.github.camilo13.tonada.reglas.CONEXION_LENTA_SIGO
import io.github.camilo13.tonada.reglas.ESPERANDO_TURNO
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.duracionesDeTramas
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.nombreParaGuardar
import io.github.camilo13.tonada.reglas.porcentaje
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.reglas.textoEnPausa
import io.github.camilo13.tonada.youtube.BajadaPorPartes
import io.github.camilo13.tonada.youtube.CacheEnLinea
import io.github.camilo13.tonada.youtube.ConexionHttp
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.LectorDeYouTube
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Paciencia
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.Video
import io.github.camilo13.tonada.youtube.hayRed
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.util.Date
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cómo va lo que se está bajando de YouTube, para la tarjeta de arriba del reproductor. [nota] va
 * debajo si pasa algo («La conexión está lenta, sigo intentando…»).
 */
data class Bajada(val texto: String, val fraccion: Float?, val nota: String? = null)

/** Lo que pasó con un video: guardado, ya estaba, o por qué no se pudo. */
internal sealed interface Resultado {
  data class Guardada(val numero: Long, val titulo: String) : Resultado

  /** Ya hay una con el mismo audio: se pregunta antes de bajarla. [titulo] es el del video. */
  data class Tenia(val cancion: Cancion, val titulo: String) : Resultado

  /**
   * [sigueEnPausa]: YouTube pidió otra pausa después de esperar dos; ahí se deja. [deSpotify]: lo
   * que falló fue leer la canción en Spotify, no YouTube.
   */
  data class Fallo(val motivo: Motivo, val titulo: String?, val sigueEnPausa: Boolean = false, val deSpotify: Boolean = false) : Resultado

  /** La canción de Spotify no está en YouTube Music (ninguna se llama igual y dura lo mismo). */
  data class NoEsta(val titulo: String) : Resultado

  data object SinEspacio : Resultado
}

/**
 * Guarda en Música/Tonada la canción de un video de YouTube: pregunta por el video, baja el
 * audio (Opus, el mejor que da YouTube) y lo escribe en un .opus con el nombre, el artista y la
 * imagen del video como carátula. Sin volver a codificar: sale igual que en YouTube.
 */
internal class DesdeYouTube(
  private val contexto: Context,
  /** Las mismas lecturas que usa escuchar en línea: bajar la que suena no le pregunta a YouTube. */
  private val direcciones: DireccionesDeAudio,
  /** Lo que ya sonó en línea: si sonó entera, se guarda de ahí sin bajarla. */
  private val yaSono: CacheEnLinea?,
  private val escribir: suspend (String, Formato, (ParcelFileDescriptor) -> Unit) -> Long,
  private val hayEspacio: (Long) -> Boolean,
  private val avance: (Bajada?) -> Unit,
) {
  private val conexion = ConexionHttp()
  private val lector by lazy { LectorDeYouTube(conexion) }
  private val partes by lazy {
    BajadaPorPartes(
      abrir = conexion::trozo,
      renovar = { vieja -> renovar(vieja) },
      hayRed = { hayRed(contexto) },
    )
  }

  /** El video que baja ahora: la dirección nueva tras un 403 es de este. */
  @Volatile private var bajando: String? = null

  /**
   * Si YouTube pide una pausa, se espera a que termine y se sigue sola (hasta dos pausas: la de 10
   * y la de 30 minutos). La tarjeta dice a qué hora.
   */
  suspend fun guardar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre? = null): Resultado {
    var pausas = 0
    while (true) {
      val r = intentar(id, conocidas, forzar, nombre)
      val hasta = direcciones.guardia.pausaHasta()
      if (r !is Resultado.Fallo || r.motivo != Motivo.ROBOT || hasta == null) return r
      if (++pausas > PAUSAS) return Resultado.Fallo(Motivo.ROBOT, r.titulo, sigueEnPausa = true)
      avance(Bajada(textoEnPausa(r.titulo, hora(hasta)), null))
      // Un poco después de la hora, para no llegar justo antes.
      delay(hasta - System.currentTimeMillis() + 3_000)
    }
  }

  /**
   * Lo que se le pide a YouTube con [pedir] (buscar la de Spotify): si YouTube pidió una pausa, se
   * espera como en [guardar], hasta dos, en vez de fallar enseguida.
   *
   * @throws NoSePudo lo de [pedir], si no es una pausa o si ya fueron dos.
   */
  suspend fun <T> esperandoLasPausas(titulo: String?, pedir: suspend () -> T): T {
    var pausas = 0
    while (true) {
      try {
        return pedir()
      } catch (e: NoSePudo) {
        val hasta = direcciones.guardia.pausaHasta()
        if (e.motivo != Motivo.ROBOT || hasta == null || ++pausas > PAUSAS) throw e
        avance(Bajada(textoEnPausa(titulo, hora(hasta)), null))
        delay(hasta - System.currentTimeMillis() + 3_000)
      }
    }
  }

  private fun hora(ms: Long): String = DateFormat.getTimeFormat(contexto).format(Date(ms))

  /** [nombre]: el que trae Spotify, si la canción llegó de ahí; si no, el que dice el video. */
  private suspend fun intentar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre?): Resultado {
    avance(Bajada(textoBajando(null, null), null))
    val video =
      try {
        leer(id)
      } catch (e: NoSePudo) {
        Log.w(TAG, "No se pudo leer el video: ${e.motivo} ${e.cause?.javaClass?.simpleName}")
        return Resultado.Fallo(e.motivo, null)
      }
    val (titulo, artista) = nombre ?: nombreDeVideo(video.titulo, video.canal)
    // Casi todos traen Opus; los que no, AAC, que se guarda en un .m4a.
    val formato = if (video.audio.opus) Formato.OPUS else Formato.M4A
    val destino = nombreParaGuardar(if (artista != null) "$artista - $titulo" else titulo, formato)
    // En toda la música, no solo en Música/Tonada: la de Snaptube se llama distinto.
    if (!forzar) parecida(conocidas, titulo, video.duracionMs)?.let { return Resultado.Tenia(it, titulo) }
    // El audio de paso y lo que queda guardado.
    if (!hayEspacio((video.audio.bytes ?: 0) * 2)) return Resultado.SinEspacio
    avance(Bajada(textoBajando(titulo, 0), 0f))
    val temporal = File(contexto.cacheDir, "youtube-$id.${if (formato == Formato.OPUS) "webm" else "m4a"}")
    try {
      bajando = id
      val trabajo = currentCoroutineContext()
      val deLoQueSono = runInterruptible { yaSono?.copiar(id, video.audio.bytes, temporal) { trabajo.isActive } == true }
      if (!deLoQueSono) bajar(video, temporal, titulo)
      currentCoroutineContext().ensureActive()
      avance(Bajada("Guardando «$titulo»…", null))
      val caratula = runInterruptible { lector.imagen(video) }?.let(::cuadrada)
      // PURL: de qué video salió (como lo deja yt-dlp), para verlo en los detalles. El .m4a no la lleva.
      val etiquetas = listOfNotNull("TITLE" to titulo, artista?.let { "ARTIST" to it }, "PURL" to enlaceDeVideo(id))
      val numero =
        try {
          escribir(destino, formato) { pfd ->
            if (formato == Formato.OPUS) pasarAOpus(temporal, pfd, etiquetas, caratula) else pasarAM4a(temporal, pfd, etiquetas, caratula, video.audio.kbps)
          }
        } catch (e: IllegalStateException) {
          Log.w(TAG, "No se pudo armar el .${formato.extension}: ${e.message}")
          return Resultado.Fallo(Motivo.CAMBIO, titulo)
        } catch (e: IllegalArgumentException) {
          Log.w(TAG, "No se pudo armar el .${formato.extension}: ${e.message}")
          return Resultado.Fallo(Motivo.CAMBIO, titulo)
        } catch (e: IOException) {
          Log.w(TAG, "No se pudo armar el .${formato.extension}: ${e.javaClass.simpleName}")
          return Resultado.Fallo(Motivo.CAMBIO, titulo)
        }
      return Resultado.Guardada(numero, titulo)
    } catch (e: NoSePudo) {
      Log.w(TAG, "No se pudo bajar el audio: ${e.motivo} ${e.cause?.javaClass?.simpleName}")
      return Resultado.Fallo(e.motivo, titulo)
    } catch (e: InterruptedIOException) {
      // Si fue porque cancelaron, esto lanza la cancelación; si no, fue la red.
      currentCoroutineContext().ensureActive()
      return Resultado.Fallo(if (hayRed(contexto)) Motivo.LENTA else Motivo.SIN_INTERNET, titulo)
    } finally {
      bajando = null
      temporal.delete()
    }
  }

  /**
   * La lectura, de lo guardado o de YouTube. Si falla la red: sin red, se espera hasta 20 s a que
   * vuelva; con red, se intenta hasta 3 veces («La conexión está lenta, sigo intentando…»).
   */
  private suspend fun leer(id: String): Video {
    var intentos = 0
    while (true) {
      try {
        return runInterruptible {
          direcciones.video(id, Prioridad.BAJAR) { avance(Bajada(textoBajando(null, null), null, ESPERANDO_TURNO)) }
        }
      } catch (e: NoSePudo) {
        if (e.motivo != Motivo.SIN_INTERNET) throw e
        if (!hayRed(contexto)) {
          if (withTimeoutOrNull(Paciencia.ESPERA_RED_MS) { while (!hayRed(contexto)) delay(500) } == null) throw e
        } else {
          if (++intentos >= INTENTOS_DE_LEER) throw NoSePudo(Motivo.LENTA, e)
          avance(Bajada(textoBajando(null, null), null, CONEXION_LENTA_SIGO))
          delay(2_000L * intentos)
        }
      }
    }
  }

  /** YouTube rechazó la dirección a la mitad de la bajada: se lee otra vez el video. */
  private fun renovar(vieja: Pista): Pista {
    val id = bajando ?: throw NoSePudo(Motivo.CAMBIO)
    direcciones.olvidar(id)
    return direcciones.video(id, Prioridad.BAJAR).audio
  }

  private suspend fun bajar(video: Video, temporal: File, titulo: String) {
    var ultimo = -1
    var cuando = 0L
    val trabajo = currentCoroutineContext()
    var lenta = false
    var ultimaFraccion: Float? = 0f
    runInterruptible {
      partes.bajar(
        video.audio,
        temporal,
        seguir = { trabajo.isActive },
        alAvanzar = { hechos, total ->
          val p = porcentaje(hechos, total)
          val ahora = System.currentTimeMillis()
          // Cada punto, y no más de cuatro veces por segundo: la tarjeta y la notificación no se atoran.
          if (p != ultimo && ahora - cuando >= 250) {
            ultimo = p ?: -1
            cuando = ahora
            ultimaFraccion = p?.let { it / 100f }
            avance(Bajada(textoBajando(titulo, p), ultimaFraccion, if (lenta) CONEXION_LENTA_SIGO else null))
          }
        },
        alTardar = { si ->
          lenta = si
          avance(Bajada(textoBajando(titulo, ultimo.takeIf { it >= 0 }), ultimaFraccion, if (si) CONEXION_LENTA_SIGO else null))
        },
      )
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
   * La pista de AAC del M4A de YouTube (que viene por fragmentos) a un .m4a de los de siempre, con
   * las etiquetas. Se lee dos veces: la primera para medir cada trama, que el índice va adelante.
   */
  private fun pasarAM4a(origen: File, destino: ParcelFileDescriptor, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?, kbps: Int) {
    val tamanos = ArrayList<Int>(16_384)
    val tiempos = ArrayList<Long>(16_384)
    val (formato, pista) = abrirAac(origen) { extractor, buffer ->
      while (true) {
        buffer.clear()
        val n = extractor.readSampleData(buffer, 0)
        if (n < 0) break
        tamanos += n
        tiempos += extractor.sampleTime
        extractor.advance()
      }
    }
    check(tamanos.isNotEmpty()) { "No llegó audio" }
    val frecuencia = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    val canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    val configuracion = formato.getByteBuffer("csd-0")?.let { b -> ByteArray(b.remaining()).also { b.duplicate().get(it) } } ?: throw IllegalStateException("Sin configuración")
    val duraciones = duracionesDeTramas(tiempos, frecuencia)
    FileOutputStream(destino.fileDescriptor).buffered(64 * 1024).use { salida ->
      EscritorM4a(salida, configuracion, frecuencia, canales, tamanos.toIntArray(), duraciones, etiquetas, caratula, kbps).use { escritor ->
        abrirAac(origen, pista) { extractor, buffer ->
          while (true) {
            buffer.clear()
            val n = extractor.readSampleData(buffer, 0)
            if (n < 0) break
            val trama = ByteArray(n)
            buffer.get(trama, 0, n)
            escritor.escribir(trama)
            extractor.advance()
          }
        }
      }
    }
  }

  /** Abre la pista de AAC de [origen] y la lee con [leer]; devuelve su formato y cuál es. */
  private fun abrirAac(origen: File, ya: Int? = null, leer: (MediaExtractor, ByteBuffer) -> Unit): Pair<MediaFormat, Int> {
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(origen.path)
      val pista =
        ya ?: (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC }
          ?: throw IllegalStateException("No trae AAC")
      val formato = extractor.getTrackFormat(pista)
      extractor.selectTrack(pista)
      val maximo = if (formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
      leer(extractor, ByteBuffer.allocateDirect(maxOf(maximo, 64 * 1024)))
      return formato to pista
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
    const val PAUSAS = 2
    const val INTENTOS_DE_LEER = 3
  }
}
