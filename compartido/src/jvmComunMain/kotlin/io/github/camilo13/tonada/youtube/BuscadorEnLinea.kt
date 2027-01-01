package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.artistaDeCanal
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.imagenMediana
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/** Buscar en internet: el de verdad es [BuscadorEnLinea]; en las pruebas hay uno de mentiras. */
interface Buscador {
  /** Lo que ya se buscó hace poco, o null. Sirve para mostrarlo sin esperar. */
  fun yaBuscado(texto: String, tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES): PaginaEnInternet?

  fun buscar(texto: String, tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES): PaginaEnInternet

  /** Las siguientes de [antes], sin repetir ninguna de las que ya se ven. */
  fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES): PaginaEnInternet
}

/** Para las pantallas: cada pregunta va en otro hilo, y se corta si la cancelan. */
fun Buscador.conEspera(): Busquedas {
  val este = this
  return object : Busquedas {
    override fun yaBuscado(texto: String, tipo: TipoDeBusqueda) = este.yaBuscado(texto, tipo)

    override suspend fun buscar(texto: String, tipo: TipoDeBusqueda) = runInterruptible(Dispatchers.IO) { este.buscar(texto, tipo) }

    override suspend fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda) = runInterruptible(Dispatchers.IO) { este.masDe(texto, antes, tipo) }
  }
}

/**
 * Busca en YouTube con la librería de NewPipe: de entrada *canciones* de YouTube Music, para que
 * salga el audio oficial con el nombre y el artista limpios, o videos de YouTube para los mixes
 * ([TipoDeBusqueda]). Bloquea: se llama fuera del hilo principal. Guarda las últimas búsquedas un rato, para que volver atrás no gaste internet.
 */
class BuscadorEnLinea(conexion: ConexionHttp = ConexionHttp()) : Buscador {
  init {
    LectorDeYouTube.iniciar(conexion)
  }

  /** Solo se toca dentro de synchronized. */
  private val recientes = BusquedasRecientes(System::currentTimeMillis)

  @Synchronized override fun yaBuscado(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet? = recientes.de(texto, tipo)

  @Synchronized private fun recordar(texto: String, tipo: TipoDeBusqueda, p: PaginaEnInternet) = recientes.guardar(texto, tipo, p)

  override fun buscar(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet {
    yaBuscado(texto, tipo)?.let { return it }
    var pagina = primera(texto, tipo)
    // YouTube a veces responde sin nada a una búsqueda que sí tiene (en el TECNO pasó con «mix
    // de cumbias» en canciones, que en el PC trae 30): se pregunta una vez más.
    if (pagina.canciones.isEmpty()) pagina = primera(texto, tipo)
    // Lo vacío no se guarda: así, al volver, se vuelve a preguntar.
    if (pagina.canciones.isNotEmpty()) recordar(texto, tipo, pagina)
    return pagina
  }

  private fun primera(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet =
    deNewPipe { SearchInfo.getInfo(ServiceList.YouTube, consulta(texto, tipo)).let { PaginaEnInternet(canciones(it.relatedItems, tipo), it.nextPage?.let(::EnNewPipe)) } }

  override fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda): PaginaEnInternet {
    val page = (antes.siguiente as? EnNewPipe)?.pagina ?: return antes
    val mas: ListExtractor.InfoItemsPage<InfoItem> = deNewPipe { SearchInfo.getMoreItems(ServiceList.YouTube, consulta(texto, tipo), page) }
    val vistas = antes.canciones.map { it.id }.toSet()
    val juntas = PaginaEnInternet(antes.canciones + canciones(mas.items, tipo).filter { it.id !in vistas }, mas.nextPage?.let(::EnNewPipe))
    recordar(texto, tipo, juntas)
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

  private fun canciones(items: List<InfoItem>, tipo: TipoDeBusqueda): List<EnInternet> =
    cancionesDe(
      items
        .filterIsInstance<StreamInfoItem>()
        // De los videos, ni los directos (no tienen fin) ni los «shorts» (no son música para oír).
        .filter { tipo == TipoDeBusqueda.CANCIONES || (it.streamType == StreamType.VIDEO_STREAM && !it.isShortFormContent && it.duration > 0) }
    )

  private class EnNewPipe(val pagina: Page) : PorDondeSigue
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
