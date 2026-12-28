package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.artistaDeCanal
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.imagenMediana
import java.io.IOException
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/** Una canción de YouTube Music, como sale en Buscar. [imagen] es su carátula, si trae. */
data class EnInternet(val id: String, val titulo: String, val artista: String?, val duracionMs: Long, val imagen: String?)

/**
 * Qué se busca en «En internet». Las canciones de YouTube Music traen el audio oficial con el
 * nombre y el artista limpios, pero los mixes de DJ casi nunca están ahí: son videos de YouTube.
 */
enum class TipoDeBusqueda {
  CANCIONES,
  /** Videos de YouTube, sin directos ni «shorts»: ahí están los mixes («mix de cumbias»). */
  VIDEOS,
}

/** Lo que salió para una búsqueda, y por dónde seguir con «Ver más» (null: no hay más). */
class PaginaEnInternet(val canciones: List<EnInternet>, internal val siguiente: Page?) {
  val hayMas: Boolean
    get() = siguiente != null
}

/**
 * Busca en YouTube con la librería de NewPipe: de entrada *canciones* de YouTube Music, para que
 * salga el audio oficial con el nombre y el artista limpios, o videos de YouTube para los mixes
 * ([TipoDeBusqueda]). Bloquea: se llama fuera del hilo principal. Guarda las últimas búsquedas un rato, para que volver atrás no gaste internet.
 */
class BuscadorEnLinea(conexion: ConexionHttp = ConexionHttp()) {
  init {
    LectorDeYouTube.iniciar(conexion)
  }

  private val recientes =
    object : LinkedHashMap<String, Guardada>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Guardada>?) = size > RECIENTES
    }

  private class Guardada(val pagina: PaginaEnInternet, val cuando: Long)

  /** Lo que ya se buscó hace poco, o null. Sirve para mostrarlo sin esperar. */
  @Synchronized
  fun yaBuscado(texto: String, tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES): PaginaEnInternet? {
    val g = recientes[llave(texto, tipo)] ?: return null
    if (System.currentTimeMillis() - g.cuando > VIGENCIA_MS) return null
    return g.pagina
  }

  fun buscar(texto: String, tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES): PaginaEnInternet {
    yaBuscado(texto, tipo)?.let { return it }
    var pagina = primera(texto, tipo)
    // YouTube a veces responde sin nada a una búsqueda que sí tiene (en el TECNO pasó con «mix
    // de cumbias» en canciones, que en el PC trae 30): se pregunta una vez más.
    if (pagina.canciones.isEmpty()) pagina = primera(texto, tipo)
    // Lo vacío no se guarda: así, al volver, se vuelve a preguntar.
    if (pagina.canciones.isNotEmpty()) synchronized(this) { recientes[llave(texto, tipo)] = Guardada(pagina, System.currentTimeMillis()) }
    return pagina
  }

  private fun primera(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet =
    pedir { SearchInfo.getInfo(ServiceList.YouTube, consulta(texto, tipo)).let { PaginaEnInternet(canciones(it.relatedItems, tipo), it.nextPage) } }

  /** Las siguientes de [antes], sin repetir ninguna de las que ya se ven. */
  fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES): PaginaEnInternet {
    val page = antes.siguiente ?: return antes
    val mas: ListExtractor.InfoItemsPage<InfoItem> = pedir { SearchInfo.getMoreItems(ServiceList.YouTube, consulta(texto, tipo), page) }
    val vistas = antes.canciones.map { it.id }.toSet()
    val juntas = PaginaEnInternet(antes.canciones + canciones(mas.items, tipo).filter { it.id !in vistas }, mas.nextPage)
    synchronized(this) { recientes[llave(texto, tipo)] = Guardada(juntas, System.currentTimeMillis()) }
    return juntas
  }

  private fun consulta(texto: String, tipo: TipoDeBusqueda) =
    ServiceList.YouTube.searchQHFactory.fromQuery(
      texto.trim(),
      listOf(
        when (tipo) {
          TipoDeBusqueda.CANCIONES -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
          TipoDeBusqueda.VIDEOS -> YoutubeSearchQueryHandlerFactory.VIDEOS
        }
      ),
      "",
    )

  private fun <T> pedir(hacer: () -> T): T =
    try {
      hacer()
    } catch (e: ReCaptchaException) {
      throw NoSePudo(Motivo.ROBOT, e)
    } catch (e: ExtractionException) {
      throw NoSePudo(Motivo.CAMBIO, e)
    } catch (e: IOException) {
      throw NoSePudo(Motivo.SIN_INTERNET, e)
    }

  private fun canciones(items: List<InfoItem>, tipo: TipoDeBusqueda): List<EnInternet> =
    cancionesDe(
      items
        .filterIsInstance<StreamInfoItem>()
        // De los videos, ni los directos (no tienen fin) ni los «shorts» (no son música para oír).
        .filter { tipo == TipoDeBusqueda.CANCIONES || (it.streamType == StreamType.VIDEO_STREAM && !it.isShortFormContent && it.duration > 0) }
    )

  private fun llave(texto: String, tipo: TipoDeBusqueda) = tipo.name + ":" + texto.trim().lowercase()

  private companion object {
    const val RECIENTES = 12

    /** Las direcciones de las imágenes de YouTube no duran para siempre: con 30 minutos basta. */
    const val VIGENCIA_MS = 30 * 60 * 1000L
  }
}

/** Las canciones de una búsqueda, una mezcla o un álbum, como las muestra Tonada. */
internal fun cancionesDe(items: List<InfoItem>): List<EnInternet> =
  items
    .filterIsInstance<StreamInfoItem>()
    .mapNotNull { item ->
      val id = idDeVideo(item.url) ?: return@mapNotNull null
      EnInternet(
        id = id,
        titulo = item.name.trim(),
        artista = artistaDeCanal(item.uploaderName),
        duracionMs = item.duration.coerceAtLeast(0) * 1000,
        imagen = imagenDe(item),
      )
    }
    .filter { it.titulo.isNotEmpty() }
    .distinctBy { it.id }

/** La imagen más grande que trae, de la medida en que se muestra. Solo direcciones seguras. */
internal fun imagenDe(item: InfoItem): String? =
  item.thumbnails.maxByOrNull { it.width.toLong() * it.height }?.url?.takeIf { it.startsWith("https://") }?.let(::imagenMediana)
