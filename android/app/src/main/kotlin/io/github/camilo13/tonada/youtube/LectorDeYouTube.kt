package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.enlaceDeVideo
import java.io.IOException
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.YoutubeStreamHelper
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
  /** Android dice que no hay ninguna red. */
  SIN_INTERNET,

  /** Hay red, pero en 2 minutos no llegó nada. */
  LENTA,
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

  /**
   * Lo que hace falta del video. Primero la lectura liviana (2 pedidos); si YouTube respondió con
   * algo que no se entiende, la completa de NewPipe (5 pedidos). Lanza NoSePudo.
   */
  fun leer(id: String): Video =
    try {
      leerLiviano(id)
    } catch (e: NoSePudo) {
      if (e.motivo != Motivo.CAMBIO) throw e
      leerCompleto(id)
    }

  /** Solo el reproductor de visionOS: ver [videoDeVisionOs]. */
  fun leerLiviano(id: String): Video {
    val cpn = YoutubeParsingHelper.generateContentPlaybackNonce()
    val respuesta =
      try {
        YoutubeStreamHelper.getVisionOsPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), id, cpn)
      } catch (e: ReCaptchaException) {
        throw NoSePudo(Motivo.ROBOT, e)
      } catch (e: ExtractionException) {
        throw NoSePudo(Motivo.CAMBIO, e)
      } catch (e: IOException) {
        throw NoSePudo(Motivo.SIN_INTERNET, e)
      }
    return try {
      videoDeVisionOs(id, respuesta, cpn)
    } catch (e: RuntimeException) {
      // Un número o un tipo que no es el de siempre: la respuesta cambió.
      throw NoSePudo(Motivo.CAMBIO, e)
    }
  }

  /** Lo de siempre de NewPipe: StreamInfo, con la página web, los relacionados y todo. */
  fun leerCompleto(id: String): Video {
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
    private const val MAXIMO_IMAGEN = 4 * 1024 * 1024

    /** 1280×720, 640×480 y 480×360: las dos últimas en 4:3, con franjas si el video es 16:9. */
    private val GRANDES = listOf("maxresdefault", "sddefault", "hqdefault")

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
      // Sin el de volumen comprimido (DRC), como la lectura liviana: las dos tienen que elegir el
      // mismo archivo, o lo que ya sonó y la bajada a la mitad no casan.
      val sinDrc = originales.filter { it.itagItem?.isDrc != true }.ifEmpty { originales }
      val opus = sinDrc.filter { it.format == MediaFormat.WEBMA_OPUS }.maxByOrNull { it.averageBitrate }
      val aac = sinDrc.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
      val elegida = opus ?: aac ?: return null
      val bytes = elegida.itagItem?.contentLength?.takeIf { it > 0 }
      return Pista(elegida.content, bytes, opus = elegida === opus, kbps = elegida.averageBitrate.coerceAtLeast(0))
    }
  }
}
