package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.artistaDeCanal
import io.github.camilo13.tonada.reglas.tituloParaMostrar
import java.io.IOException
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory

/** Un artista de YouTube Music. [url] abre su canal; [suscriptores] si YouTube lo dice. */
data class ArtistaEnInternet(val nombre: String, val url: String, val imagen: String?, val suscriptores: Long?)

/** Un álbum o una lista de YouTube Music. [de] es el artista o quien la armó. */
data class ListaEnInternet(val nombre: String, val url: String, val de: String?, val imagen: String?, val canciones: Int?)

/**
 * Lo que trae el Inicio con internet y Explorar, de YouTube Music y sin cuenta: la mezcla de una
 * canción, artistas, álbumes y listas. Las canciones de un artista o un género salen de
 * [BuscadorEnLinea]. Son búsquedas, no lecturas de canciones: no pasan por la guardia ni cuentan
 * para el robot. Bloquea: se llama fuera del hilo principal. Lanza NoSePudo.
 */
class Descubrir(conexion: ConexionHttp = ConexionHttp()) {
  init {
    LectorDeYouTube.iniciar(conexion)
  }

  /**
   * La mezcla de YouTube Music de una canción (la «radio»): la canción y unas 25 parecidas, de
   * muchos artistas. Es más variada que la de YouTube (`RD`): por eso se usa `RDAMVM`.
   */
  fun mezcla(video: String): List<EnInternet> =
    pedir { limpias(cancionesDe(PlaylistInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$video&list=RDAMVM$video").relatedItems)) }

  /** Las canciones de un álbum o una lista, por su dirección. */
  fun deLista(lista: String): List<EnInternet> = pedir { limpias(cancionesDe(PlaylistInfo.getInfo(ServiceList.YouTube, lista).relatedItems)) }

  /** Las mezclas y las listas traen videos: sus títulos, sin «(Video Oficial)» ni el artista repetido. */
  private fun limpias(canciones: List<EnInternet>): List<EnInternet> = canciones.map { it.copy(titulo = tituloParaMostrar(it.titulo, it.artista)) }

  /** Artistas: al buscar uno, YouTube Music lo trae primero y después a los parecidos. */
  fun artistas(texto: String): List<ArtistaEnInternet> =
    buscar(texto, YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS)
      .filterIsInstance<ChannelInfoItem>()
      .mapNotNull { a ->
        val nombre = artistaDeCanal(a.name) ?: return@mapNotNull null
        ArtistaEnInternet(nombre, a.url, imagenDe(a), a.subscriberCount.takeIf { it > 0 })
      }
      .distinctBy { it.url }

  fun albumes(texto: String): List<ListaEnInternet> = listas(texto, YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS)

  /** Las listas que armó la gente en YouTube Music. */
  fun listasDeLaGente(texto: String): List<ListaEnInternet> = listas(texto, YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS)

  private fun listas(texto: String, filtro: String): List<ListaEnInternet> =
    buscar(texto, filtro)
      .filterIsInstance<PlaylistInfoItem>()
      .map { l -> ListaEnInternet(l.name.trim(), l.url, artistaDeCanal(l.uploaderName), imagenDe(l), l.streamCount.takeIf { it > 0 }?.toInt()) }
      .filter { it.nombre.isNotEmpty() }
      .distinctBy { it.url }

  private fun buscar(texto: String, filtro: String): List<InfoItem> =
    pedir { SearchInfo.getInfo(ServiceList.YouTube, ServiceList.YouTube.searchQHFactory.fromQuery(texto.trim(), listOf(filtro), "")).relatedItems }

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
}
