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

/** Una canción de YouTube Music, como sale en Buscar. [imagen] es su carátula, si trae. */
data class EnInternet(val id: String, val titulo: String, val artista: String?, val duracionMs: Long, val imagen: String?)

/** Lo que salió para una búsqueda, y por dónde seguir con «Ver más» (null: no hay más). */
class PaginaEnInternet(val canciones: List<EnInternet>, internal val siguiente: Page?) {
  val hayMas: Boolean
    get() = siguiente != null
}

/**
 * Busca canciones en YouTube Music con la librería de NewPipe: *canciones* y no videos, para
 * que salga el audio oficial con el nombre y el artista limpios. Bloquea: se llama fuera del
 * hilo principal. Guarda las últimas búsquedas un rato, para que volver atrás no gaste internet.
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
  fun yaBuscado(texto: String): PaginaEnInternet? {
    val g = recientes[llave(texto)] ?: return null
    if (System.currentTimeMillis() - g.cuando > VIGENCIA_MS) return null
    return g.pagina
  }

  fun buscar(texto: String): PaginaEnInternet {
    yaBuscado(texto)?.let { return it }
    val pagina = pedir { SearchInfo.getInfo(ServiceList.YouTube, consulta(texto)).let { PaginaEnInternet(canciones(it.relatedItems), it.nextPage) } }
    synchronized(this) { recientes[llave(texto)] = Guardada(pagina, System.currentTimeMillis()) }
    return pagina
  }

  /** Las siguientes de [antes], sin repetir ninguna de las que ya se ven. */
  fun masDe(texto: String, antes: PaginaEnInternet): PaginaEnInternet {
    val page = antes.siguiente ?: return antes
    val mas: ListExtractor.InfoItemsPage<InfoItem> = pedir { SearchInfo.getMoreItems(ServiceList.YouTube, consulta(texto), page) }
    val vistas = antes.canciones.map { it.id }.toSet()
    val juntas = PaginaEnInternet(antes.canciones + canciones(mas.items).filter { it.id !in vistas }, mas.nextPage)
    synchronized(this) { recientes[llave(texto)] = Guardada(juntas, System.currentTimeMillis()) }
    return juntas
  }

  private fun consulta(texto: String) = ServiceList.YouTube.searchQHFactory.fromQuery(texto.trim(), listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")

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

  private fun canciones(items: List<InfoItem>): List<EnInternet> =
    items
      .filterIsInstance<StreamInfoItem>()
      .mapNotNull { item ->
        val id = idDeVideo(item.url) ?: return@mapNotNull null
        val imagen = item.thumbnails.maxByOrNull { it.width.toLong() * it.height }?.url?.takeIf { it.startsWith("https://") }
        EnInternet(
          id = id,
          titulo = item.name.trim(),
          artista = artistaDeCanal(item.uploaderName),
          duracionMs = item.duration.coerceAtLeast(0) * 1000,
          imagen = imagen?.let(::imagenMediana),
        )
      }
      .filter { it.titulo.isNotEmpty() }
      .distinctBy { it.id }

  private fun llave(texto: String) = texto.trim().lowercase()

  private companion object {
    const val RECIENTES = 12

    /** Las direcciones de las imágenes de YouTube no duran para siempre: con 30 minutos basta. */
    const val VIGENCIA_MS = 30 * 60 * 1000L
  }
}
