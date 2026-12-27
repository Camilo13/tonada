package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.enlaceDeVideo
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType

/** Lo que hace falta de un video para guardar su canción. */
data class Video(
  val id: String,
  val titulo: String,
  val canal: String?,
  val duracionMs: Long,
  val audio: Pista,
  /** Las imágenes del video, de la más grande a la más pequeña. */
  val imagenes: List<String>,
)

/** El audio que se va a bajar: Opus en WebM (el mejor que da YouTube) o, si no hay, AAC en M4A. */
data class Pista(val url: String, val bytes: Long?, val opus: Boolean, val kbps: Int)

/** Por qué no se pudo; cada una tiene su aviso. */
enum class Motivo {
  SIN_INTERNET,
  NO_SE_PUEDE,
  ROBOT,
  CAMBIO,
}

class NoSePudo(val motivo: Motivo, causa: Throwable? = null) : Exception(motivo.name, causa)

/**
 * Pregunta a YouTube por un video con la librería de NewPipe, que hace lo difícil: pide los
 * datos como una de las apps de YouTube y descifra la dirección del audio. Bloquea: se llama
 * fuera del hilo principal.
 */
class LectorDeYouTube(private val conexion: ConexionHttp = ConexionHttp()) {
  init {
    iniciar(conexion)
  }

  fun leer(id: String): Video {
    val info =
      try {
        StreamInfo.getInfo(ServiceList.YouTube, enlaceDeVideo(id))
      } catch (e: SignInConfirmNotBotException) {
        throw NoSePudo(Motivo.ROBOT, e)
      } catch (e: ReCaptchaException) {
        throw NoSePudo(Motivo.ROBOT, e)
      } catch (e: ContentNotAvailableException) {
        throw NoSePudo(Motivo.NO_SE_PUEDE, e)
      } catch (e: ExtractionException) {
        throw NoSePudo(Motivo.CAMBIO, e)
      } catch (e: IOException) {
        throw NoSePudo(Motivo.SIN_INTERNET, e)
      }
    if (info.streamType != StreamType.VIDEO_STREAM && info.streamType != StreamType.AUDIO_STREAM) throw NoSePudo(Motivo.NO_SE_PUEDE)
    val audio = elegirAudio(info.audioStreams) ?: throw NoSePudo(Motivo.CAMBIO)
    val imagenes = info.thumbnails.sortedByDescending { it.width.toLong() * it.height }.map { it.url }.filter { it.startsWith("https://") }
    return Video(
      id = id,
      titulo = info.name,
      canal = info.uploaderName?.takeIf { it.isNotBlank() },
      duracionMs = info.duration * 1000,
      audio = audio,
      imagenes = imagenes,
    )
  }

  /**
   * Baja el audio a [destino] por trozos y dice cuánto lleva. [seguir] se mira entre trozos:
   * si da false (se canceló), para. Si se corta el internet, lanza NoSePudo(SIN_INTERNET).
   */
  fun bajar(pista: Pista, destino: File, seguir: () -> Boolean, alAvanzar: (bajados: Long, total: Long?) -> Unit) {
    var total = pista.bytes
    var hechos = 0L
    try {
      destino.outputStream().use { salida ->
        val buffer = ByteArray(64 * 1024)
        var fallas = 0
        while (total == null || hechos < total) {
          if (!seguir()) throw InterruptedIOException("Cancelado")
          val hasta = hechos + TROZO - 1
          val antes = hechos
          try {
            conexion.trozo(pista.url, hechos, if (total != null) minOf(hasta, total - 1) else hasta).use { pedazo ->
              if (total == null) total = pedazo.total
              while (true) {
                val n = pedazo.datos.read(buffer)
                if (n < 0) break
                salida.write(buffer, 0, n)
                hechos += n
                alAvanzar(hechos, total)
                if (!seguir()) throw InterruptedIOException("Cancelado")
              }
            }
          } catch (e: IOException) {
            // Un corte a la mitad: se sigue desde donde iba, hasta cuatro veces seguidas.
            if (!seguir() || ++fallas >= INTENTOS) throw e
            Thread.sleep(1_000L * fallas)
            continue
          }
          fallas = 0
          // Un trozo vacío es el final, aunque YouTube no haya dicho cuánto pesaba.
          if (hechos == antes) break
          if (hechos > MAXIMO_BYTES) throw IOException("Es demasiado grande")
        }
      }
    } catch (e: InterruptedIOException) {
      if (!seguir()) throw e
      throw NoSePudo(Motivo.SIN_INTERNET, e)
    } catch (e: IOException) {
      throw NoSePudo(Motivo.SIN_INTERNET, e)
    }
    if (hechos == 0L) throw NoSePudo(Motivo.CAMBIO)
  }

  /**
   * La imagen del video, o null si no se pudo: la canción se guarda igual, sin carátula. Primero
   * las grandes de siempre de YouTube (NewPipe a veces solo trae las pequeñas de la lista, de
   * 336×188); si el video es viejo y no las tiene, las que trajo NewPipe.
   */
  fun imagen(video: Video): ByteArray? {
    val grandes = GRANDES.map { "https://i.ytimg.com/vi/${video.id}/$it.jpg" }
    for (url in (grandes + video.imagenes.take(3)).distinct()) {
      try {
        return conexion.todo(url, MAXIMO_IMAGEN)
      } catch (e: IOException) {
        // Hay imágenes que YouTube lista pero no tiene en grande: se prueba con la siguiente.
      }
    }
    return null
  }

  companion object {
    /** 1 MB por pedido: rápido y sin que YouTube lo frene. */
    private const val TROZO = 1024L * 1024

    /** Un mix de tres horas en Opus pesa unos 200 MB. */
    private const val MAXIMO_BYTES = 600L * 1024 * 1024

    private const val MAXIMO_IMAGEN = 4 * 1024 * 1024

    /** 1280×720, 640×480 y 480×360: las dos últimas en 4:3, con franjas si el video es 16:9. */
    private val GRANDES = listOf("maxresdefault", "sddefault", "hqdefault")

    private const val INTENTOS = 4

    @Volatile private var iniciada = false

    /** La librería se prepara una sola vez; el buscador de Buscar también la usa. */
    @Synchronized
    internal fun iniciar(conexion: ConexionHttp) {
      if (iniciada) return
      NewPipe.init(conexion, Localization("es", "CO"), ContentCountry("CO"))
      iniciada = true
    }

    /**
     * El audio original (no un doblaje automático), por descarga directa. Opus primero, con el
     * mayor bitrate; si el video no lo tiene, AAC.
     */
    internal fun elegirAudio(pistas: List<AudioStream>): Pista? {
      val directas = pistas.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
      val originales = directas.filter { it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL }.ifEmpty { directas }
      val opus = originales.filter { it.format == MediaFormat.WEBMA_OPUS }.maxByOrNull { it.averageBitrate }
      val aac = originales.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
      val elegida = opus ?: aac ?: return null
      val bytes = elegida.itagItem?.contentLength?.takeIf { it > 0 }
      return Pista(elegida.content, bytes, opus = elegida === opus, kbps = elegida.averageBitrate.coerceAtLeast(0))
    }
  }
}
