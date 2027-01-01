package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.reglas.artistaDeCanal
import io.github.camilo13.tonada.reglas.artistaDeLasCanciones
import io.github.camilo13.tonada.reglas.imagenMediana
import io.github.camilo13.tonada.reglas.nombreDeLista
import io.github.camilo13.tonada.reglas.tituloParaMostrar
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.MAXIMO_DE_LISTA
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.en
import io.github.camilo13.tonada.youtube.lista
import io.github.camilo13.tonada.youtube.texto
import kotlinx.serialization.json.JsonElement

/*
 * Leer lo que contesta YouTube. En Android y en el computador esto lo hace la librería de NewPipe,
 * que es de Java y en el iPhone no corre: aquí se lee lo mismo y se descarta lo mismo. Las pruebas
 * tienen respuestas de verdad, recortadas.
 */

/** Un tramo de resultados y la llave para pedir el que sigue, si hay. */
class Tramo(val canciones: List<EnInternet>, val sigue: String?)

private fun cambio(): Nothing = throw NoSePudo(Motivo.CAMBIO)

/** Los textos de YouTube vienen de dos formas: enteros o en pedazos con enlaces. */
private val JsonElement?.escrito: String?
  get() = (en("simpleText").texto ?: en("runs").lista.takeIf { it.isNotEmpty() }?.joinToString("") { it.en("text").texto.orEmpty() })?.trim()?.takeIf { it.isNotEmpty() }

/** «3:45» o «1:02:03». */
internal fun duracionDe(texto: String?): Long? {
  val partes = texto?.trim()?.split(':')?.map { it.toIntOrNull() ?: return null } ?: return null
  if (partes.size !in 2..3) return null
  return partes.fold(0L) { s, p -> s * 60 + p } * 1000
}

private fun laMasGrande(imagenes: JsonElement?): String? =
  imagenes.lista.maxByOrNull { it.en("width").texto?.toIntOrNull() ?: 0 }.en("url").texto?.takeIf { it.startsWith("https://") }?.let(::imagenMediana)

private fun cancion(id: String?, titulo: String?, canal: String?, duracionMs: Long?, imagen: String?): EnInternet? =
  if (id == null || titulo == null || duracionMs == null || duracionMs <= 0) null else EnInternet(id, titulo, artistaDeCanal(canal), duracionMs, imagen)

// ---------- Canciones de YouTube Music ----------

fun leerCanciones(r: JsonElement): Tramo {
  val estante =
    r.en("continuationContents", "musicShelfContinuation")
      ?: run {
        val pestana = r.en("contents", "tabbedSearchResultsRenderer", "tabs").lista.firstOrNull().en("tabRenderer", "content", "sectionListRenderer", "contents") ?: cambio()
        // Sin el estante, no salió nada.
        pestana.lista.firstNotNullOfOrNull { it.en("musicShelfRenderer") } ?: return Tramo(emptyList(), null)
      }
  val canciones = estante.en("contents").lista.mapNotNull { laDeMusic(it.en("musicResponsiveListItemRenderer")) }
  return Tramo(canciones.distinctBy { it.id }, estante.en("continuations").lista.firstOrNull().en("nextContinuationData", "continuation").texto)
}

private fun laDeMusic(c: JsonElement?): EnInternet? {
  // En gris: está en la lista, pero aquí no suena.
  if (c.en("musicItemRendererDisplayPolicy").texto == "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT") return null
  fun columna(n: Int) = c.en("flexColumns").lista.getOrNull(n).en("musicResponsiveListItemFlexColumnRenderer", "text")
  // «Artista • Álbum • 3:45».
  val datos = columna(1).en("runs").lista.map { it.en("text").texto }
  val imagen = laMasGrande(c.en("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
  return cancion(c.en("playlistItemData", "videoId").texto, columna(0).escrito, datos.firstOrNull(), duracionDe(datos.lastOrNull()), imagen)
}

// ---------- Videos de YouTube ----------

fun leerVideos(r: JsonElement): Tramo {
  val secciones =
    r.en("onResponseReceivedCommands").lista.firstOrNull().en("appendContinuationItemsAction", "continuationItems")
      ?: r.en("contents", "twoColumnSearchResultsRenderer", "primaryContents", "sectionListRenderer", "contents")
      ?: cambio()
  val canciones = secciones.lista.flatMap { it.en("itemSectionRenderer", "contents").lista }.mapNotNull(::unVideo)
  return Tramo(canciones.distinctBy { it.id }, secciones.lista.firstNotNullOfOrNull(::loQueSigue))
}

/** La llave para pedir más, en cualquiera de sus formas. */
private fun loQueSigue(e: JsonElement): String? =
  listOf(
      e.en("continuationItemRenderer", "continuationEndpoint"),
      e.en("continuationItemViewModel", "continuationCommand", "innertubeCommand"),
    )
    .plus(e.en("continuationItemRenderer", "continuationEndpoint", "commandExecutorCommand", "commands").lista)
    .firstNotNullOfOrNull { it.en("continuationCommand", "token").texto }

/** Ni los directos (no tienen fin) ni los «shorts»: ninguno de los dos dice cuánto dura. Tampoco los borrados de una lista. */
private fun unVideo(e: JsonElement): EnInternet? =
  e.en("videoRenderer")?.let { v ->
    val esShort = v.en("navigationEndpoint", "reelWatchEndpoint") != null
    if (esShort) null else cancion(v.en("videoId").texto, v.en("title").escrito, (v.en("ownerText") ?: v.en("longBylineText")).escrito, duracionDe(v.en("lengthText").escrito), laMasGrande(v.en("thumbnail", "thumbnails")))
  }
    ?: e.en("playlistVideoRenderer")?.let { v ->
      cancion(v.en("videoId").texto, v.en("title").escrito, v.en("shortBylineText").escrito, v.en("lengthSeconds").texto?.toLongOrNull()?.times(1000) ?: duracionDe(v.en("lengthText").escrito), laMasGrande(v.en("thumbnail", "thumbnails")))
    }
    ?: e.en("lockupViewModel")?.takeIf { it.en("contentType").texto == "LOCKUP_CONTENT_TYPE_VIDEO" }?.let(::elDeAhora)

/** La forma nueva en que YouTube manda los videos. */
private fun elDeAhora(v: JsonElement): EnInternet? {
  val foto = v.en("contentImage", "thumbnailViewModel")
  val dura = foto.en("overlays").lista.flatMap { it.en("thumbnailBottomOverlayViewModel", "badges").lista }.firstNotNullOfOrNull { duracionDe(it.en("thumbnailBadgeViewModel", "text").texto) }
  val ficha = v.en("metadata", "lockupMetadataViewModel")
  val canal = ficha.en("metadata", "contentMetadataViewModel", "metadataRows").lista.firstOrNull().en("metadataParts").lista.firstOrNull().en("text", "content").texto
  return cancion(v.en("contentId").texto, ficha.en("title", "content").texto?.trim(), canal, dura, laMasGrande(foto.en("image", "sources")))
}

// ---------- Una lista o un álbum ----------

/** Lo primero de una lista: su nombre, quién la armó y sus 100 primeras canciones. Si es privada o no está, NO_SE_PUEDE. */
fun leerLista(r: JsonElement): Pair<ListaCompartida, String?> {
  if (r.en("alerts").lista.any { it.en("alertRenderer", "type").texto == "ERROR" }) throw NoSePudo(Motivo.NO_SE_PUEDE)
  val nombre = r.en("metadata", "playlistMetadataRenderer", "title").texto ?: r.en("microformat", "microformatDataRenderer", "title").texto ?: cambio()
  val de = r.en("sidebar", "playlistSidebarRenderer", "items").lista.firstNotNullOfOrNull { it.en("playlistSidebarSecondaryInfoRenderer", "videoOwner", "videoOwnerRenderer", "title").escrito }
  val seccion = r.en("contents", "twoColumnBrowseResultsRenderer", "tabs").lista.firstOrNull().en("tabRenderer", "content", "sectionListRenderer", "contents").lista.firstOrNull() ?: cambio()
  val dentro = seccion.en("itemSectionRenderer", "contents").lista
  // La de antes trae los videos una caja más adentro.
  val (canciones, sigue) = deLista(dentro.firstNotNullOfOrNull { it.en("playlistVideoListRenderer", "contents") }?.lista ?: dentro)
  return ListaCompartida(nombreDeLista(nombre), artistaDeCanal(de), canciones) to sigue
}

fun leerMasDeLista(r: JsonElement): Pair<List<EnInternet>, String?> =
  deLista(r.en("onResponseReceivedActions").lista.firstOrNull().en("appendContinuationItemsAction", "continuationItems").lista)

/** Las listas traen videos: sus títulos, sin «(Video Oficial)» ni el artista repetido. */
private fun deLista(items: List<JsonElement>): Pair<List<EnInternet>, String?> =
  items.mapNotNull(::unVideo).map { it.copy(titulo = tituloParaMostrar(it.titulo, it.artista)) } to items.firstNotNullOfOrNull(::loQueSigue)

/** La lista entera. Los álbumes no dicen de quién son: el que más canta en ellos. */
fun completa(l: ListaCompartida, todas: List<EnInternet>): ListaCompartida {
  val canciones = todas.distinctBy { it.id }.take(MAXIMO_DE_LISTA)
  return ListaCompartida(l.nombre, l.de ?: artistaDeLasCanciones(canciones.map { it.artista }), canciones)
}
