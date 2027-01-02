package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.reglas.artistaDeCanal
import io.github.camilo13.tonada.reglas.artistaDeLasCanciones
import io.github.camilo13.tonada.reglas.enlaceDeLista
import io.github.camilo13.tonada.reglas.imagenMediana
import io.github.camilo13.tonada.reglas.nombreDeLista
import io.github.camilo13.tonada.reglas.tituloParaMostrar
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.MAXIMO_DE_LISTA
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.en
import io.github.camilo13.tonada.youtube.lista
import io.github.camilo13.tonada.youtube.texto
import kotlin.math.roundToLong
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
  val estante = r.en("continuationContents", "musicShelfContinuation") ?: estanteDe(r) ?: return Tramo(emptyList(), null)
  val canciones = filasDe(estante).mapNotNull(::laDeMusic)
  return Tramo(canciones.distinctBy { it.id }, estante.en("continuations").lista.firstOrNull().en("nextContinuationData", "continuation").texto)
}

/** Lo que salió en una búsqueda de YouTube Music. null: no salió nada. */
private fun estanteDe(r: JsonElement): JsonElement? {
  val secciones = r.en("contents", "tabbedSearchResultsRenderer", "tabs").lista.firstOrNull().en("tabRenderer", "content", "sectionListRenderer", "contents") ?: cambio()
  return secciones.lista.firstNotNullOfOrNull { it.en("musicShelfRenderer") }
}

private fun filasDe(estante: JsonElement?): List<JsonElement> = estante.en("contents").lista.mapNotNull { it.en("musicResponsiveListItemRenderer") }

/** Lo escrito en una fila: arriba el nombre (0) y abajo los datos (1). */
private fun JsonElement.columna(n: Int): JsonElement? = en("flexColumns").lista.getOrNull(n).en("musicResponsiveListItemFlexColumnRenderer", "text")

/** Los datos de abajo, separados por puntos: «Artista • Álbum • 3:45». */
private val JsonElement.datos: List<String?>
  get() = columna(1).en("runs").lista.map { it.en("text").texto }

private val JsonElement.caratula: String?
  get() = laMasGrande(en("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))

private fun laDeMusic(c: JsonElement): EnInternet? {
  // En gris: está en la lista, pero aquí no suena.
  if (c.en("musicItemRendererDisplayPolicy").texto == "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT") return null
  return cancion(c.en("playlistItemData", "videoId").texto, c.columna(0).escrito, c.datos.firstOrNull(), duracionDe(c.datos.lastOrNull()), c.caratula)
}

// ---------- Artistas, álbumes y listas de YouTube Music ----------

/** «Artist • 52.6k subscribers», o «• 3.44m monthly audience»: YouTube da uno de los dos. */
fun leerArtistas(r: JsonElement): List<ArtistaEnInternet> =
  filasDe(estanteDe(r))
    .mapNotNull { a ->
      val nombre = artistaDeCanal(a.columna(0).escrito) ?: return@mapNotNull null
      val canal = a.en("navigationEndpoint", "browseEndpoint", "browseId").texto ?: return@mapNotNull null
      ArtistaEnInternet(nombre, "https://music.youtube.com/channel/$canal", a.caratula, cuantos(a.datos.getOrNull(2)))
    }
    .distinctBy { it.url }

/** Álbumes («Album • Los Kjarkas • 1993») o, si [deLaGente], listas («Ana • 15k views»). */
fun leerListas(r: JsonElement, deLaGente: Boolean): List<ListaEnInternet> =
  filasDe(estanteDe(r))
    .mapNotNull { l ->
      val nombre = l.columna(0).escrito ?: return@mapNotNull null
      val suena = l.en("overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint")
      val id = suena.en("watchPlaylistEndpoint", "playlistId").texto ?: suena.en("watchEndpoint", "playlistId").texto ?: return@mapNotNull null
      ListaEnInternet(nombre, enlaceDeLista(id), artistaDeCanal(l.datos.getOrNull(if (deLaGente) 0 else 2)), l.caratula, null)
    }
    .distinctBy { it.url }

private val CUANTOS = Regex("^([0-9]+(?:\\.[0-9]+)?)([kmb]?)\\b", RegexOption.IGNORE_CASE)

/** «3.44m monthly audience» → 3 440 000. */
internal fun cuantos(texto: String?): Long? {
  val (numero, letra) = CUANTOS.find(texto?.trim().orEmpty())?.destructured ?: return null
  val por = when (letra.lowercase()) {
    "k" -> 1_000
    "m" -> 1_000_000
    "b" -> 1_000_000_000
    else -> 1
  }
  return (numero.toDouble() * por).roundToLong()
}

// ---------- La mezcla de una canción ----------

/** La «radio»: la canción y unas 25 parecidas, sin las que no dicen cuánto duran. */
fun leerMezcla(r: JsonElement): List<EnInternet> {
  val pagina = r.en("contents", "twoColumnWatchNextResults") ?: cambio()
  val lista = pagina.en("playlist", "playlist", "contents") ?: throw NoSePudo(Motivo.NO_SE_PUEDE)
  return lista.lista
    .mapNotNull { it.en("playlistPanelVideoRenderer") }
    .mapNotNull { v -> cancion(v.en("videoId").texto, v.en("title").escrito, (v.en("longBylineText") ?: v.en("shortBylineText")).escrito, duracionDe(v.en("lengthText").escrito), laMasGrande(v.en("thumbnail", "thumbnails"))) }
    .map(::conTituloLimpio)
    .distinctBy { it.id }
}

/** Las mezclas y las listas traen videos: sus títulos, sin «(Video Oficial)» ni el artista repetido. */
private fun conTituloLimpio(c: EnInternet) = c.copy(titulo = tituloParaMostrar(c.titulo, c.artista))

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

private fun deLista(items: List<JsonElement>): Pair<List<EnInternet>, String?> =
  items.mapNotNull(::unVideo).map(::conTituloLimpio) to items.firstNotNullOfOrNull(::loQueSigue)

/** La lista entera. Los álbumes no dicen de quién son: el que más canta en ellos. */
fun completa(l: ListaCompartida, todas: List<EnInternet>): ListaCompartida {
  val canciones = todas.distinctBy { it.id }.take(MAXIMO_DE_LISTA)
  return ListaCompartida(l.nombre, l.de ?: artistaDeLasCanciones(canciones.map { it.artista }), canciones)
}
