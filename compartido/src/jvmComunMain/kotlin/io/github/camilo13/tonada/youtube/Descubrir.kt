package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.artistaDeCanal
import io.github.camilo13.tonada.reglas.artistaDeLasCanciones
import io.github.camilo13.tonada.reglas.nombreDeLista
import io.github.camilo13.tonada.reglas.tituloParaMostrar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory

/**
 * Lo que trae el Inicio con internet y Explorar, de YouTube Music y sin cuenta: la mezcla de una
 * canción, artistas, álbumes y listas. Las canciones de un artista o un género salen de
 * [BuscadorEnLinea]. Son búsquedas, no lecturas de canciones: no pasan por la guardia ni cuentan
 * para el robot. Lanza NoSePudo.
 */
class Descubrir(conexion: ConexionHttp = ConexionHttp()) : Descubridor {
  init {
    LectorDeYouTube.iniciar(conexion)
  }

  /** La de YouTube Music (`RDAMVM`) es más variada que la de YouTube (`RD`). */
  override suspend fun mezcla(video: String): List<EnInternet> =
    pedir { limpias(cancionesDe(PlaylistInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$video&list=RDAMVM$video").relatedItems)) }

  override suspend fun deLista(lista: String): List<EnInternet> = pedir { limpias(cancionesDe(PlaylistInfo.getInfo(ServiceList.YouTube, lista).relatedItems)) }

  /** Una privada, o que ya no está, es NO_SE_PUEDE. */
  override suspend fun listaCompartida(lista: String): ListaCompartida =
    pedir {
      val info = PlaylistInfo.getInfo(ServiceList.YouTube, lista)
      val items = info.relatedItems.toMutableList<InfoItem>()
      var siguiente = info.nextPage
      while (siguiente != null && items.size < MAXIMO_DE_LISTA) {
        val mas = PlaylistInfo.getMoreItems(ServiceList.YouTube, lista, siguiente)
        if (mas.items.isEmpty()) break
        items += mas.items
        siguiente = mas.nextPage
      }
      val canciones = limpias(cancionesDe(items)).distinctBy { it.id }.take(MAXIMO_DE_LISTA)
      // Los álbumes no dicen de quién son: el que más canta en ellos.
      ListaCompartida(nombreDeLista(info.name), artistaDeCanal(info.uploaderName) ?: artistaDeLasCanciones(canciones.map { it.artista }), canciones)
    }

  /** Las mezclas y las listas traen videos: sus títulos, sin «(Video Oficial)» ni el artista repetido. */
  private fun limpias(canciones: List<EnInternet>): List<EnInternet> = canciones.map { it.copy(titulo = tituloParaMostrar(it.titulo, it.artista)) }

  override suspend fun artistas(texto: String): List<ArtistaEnInternet> =
    buscar(texto, YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS)
      .filterIsInstance<ChannelInfoItem>()
      .mapNotNull { a ->
        val nombre = artistaDeCanal(a.name) ?: return@mapNotNull null
        ArtistaEnInternet(nombre, a.url, imagenDe(a), a.subscriberCount.takeIf { it > 0 })
      }
      .distinctBy { it.url }

  override suspend fun albumes(texto: String): List<ListaEnInternet> = listas(texto, YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS)

  override suspend fun listasDeLaGente(texto: String): List<ListaEnInternet> = listas(texto, YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS)

  private suspend fun listas(texto: String, filtro: String): List<ListaEnInternet> =
    buscar(texto, filtro)
      .filterIsInstance<PlaylistInfoItem>()
      .map { l -> ListaEnInternet(l.name.trim(), l.url, artistaDeCanal(l.uploaderName), imagenDe(l), l.streamCount.takeIf { it > 0 }?.toInt()) }
      .filter { it.nombre.isNotEmpty() }
      .distinctBy { it.url }

  private suspend fun buscar(texto: String, filtro: String): List<InfoItem> =
    pedir { SearchInfo.getInfo(ServiceList.YouTube, ServiceList.YouTube.searchQHFactory.fromQuery(texto.trim(), listOf(filtro), "")).relatedItems }

  /** En otro hilo, porque NewPipe bloquea; se corta si la cancelan. */
  private suspend fun <T> pedir(hacer: () -> T): T =
    runInterruptible(Dispatchers.IO) {
      deNewPipe {
        try {
          hacer()
        } catch (e: ContentNotAvailableException) {
          throw NoSePudo(Motivo.NO_SE_PUEDE, e)
        }
      }
    }
}
