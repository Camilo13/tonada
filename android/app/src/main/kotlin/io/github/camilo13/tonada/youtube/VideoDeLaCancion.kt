package io.github.camilo13.tonada.youtube

import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import io.github.camilo13.tonada.reglas.VideoEncontrado
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.esSoloAudio
import io.github.camilo13.tonada.reglas.idDeVideo
import java.io.IOException
import java.net.URLEncoder
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * Lo que «Ver el video» le pregunta a YouTube, solo al tocarlo: si un video es de un canal «Topic»
 * (solo el audio, con la carátula quieta) y, si lo es o no se sabe de qué video es, una búsqueda de
 * videos. Ninguna es una lectura de canción: no cuentan para el robot. Bloquea: se llama fuera del
 * hilo principal.
 */
class VideoDeLaCancion(private val conexion: ConexionHttp = ConexionHttp()) {
  init {
    LectorDeYouTube.iniciar(conexion)
  }

  /**
   * Si el video [id] es solo el audio (de un canal «Topic»), con la ficha pública de YouTube
   * (oEmbed): unos pocos bytes. null si no se supo (sin internet, o el video no se puede insertar).
   */
  fun soloTieneAudio(id: String): Boolean? =
    try {
      val enlace = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(enlaceDeVideo(id), "UTF-8")
      JsonParser.`object`().from(String(conexion.todo(enlace, FICHA_MAXIMA), Charsets.UTF_8)).getString("author_name")?.let(::esSoloAudio)
    } catch (e: IOException) {
      null
    } catch (e: JsonParserException) {
      null
    }

  /** Videos de YouTube para [texto], sin directos ni «shorts». Lanza NoSePudo. */
  fun buscar(texto: String): List<VideoEncontrado> =
    try {
      val consulta = ServiceList.YouTube.searchQHFactory.fromQuery(texto.trim(), listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
      SearchInfo.getInfo(ServiceList.YouTube, consulta)
        .relatedItems
        .filterIsInstance<StreamInfoItem>()
        .filter { it.streamType == StreamType.VIDEO_STREAM && !it.isShortFormContent && it.duration > 0 }
        .mapNotNull { v -> idDeVideo(v.url)?.let { VideoEncontrado(it, v.name.trim(), v.uploaderName, v.duration * 1000) } }
    } catch (e: ReCaptchaException) {
      throw NoSePudo(Motivo.ROBOT, e)
    } catch (e: ExtractionException) {
      throw NoSePudo(Motivo.CAMBIO, e)
    } catch (e: IOException) {
      throw NoSePudo(Motivo.SIN_INTERNET, e)
    }

  private companion object {
    const val FICHA_MAXIMA = 16 * 1024
  }
}
