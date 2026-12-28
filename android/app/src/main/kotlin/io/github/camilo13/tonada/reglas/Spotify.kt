package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.mismoNombre
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import java.net.URLDecoder

/*
 * Compartir desde Spotify → Tonada. De Spotify no sale audio (está cifrado): de la canción se
 * toma el nombre, el artista y la duración, y se busca la misma en YouTube Music. Sin Android,
 * para probarlo en el computador.
 */

/** Lo que se puede compartir desde Spotify, como lo llama su dirección. */
enum class TipoDeSpotify(val enLaDireccion: String) {
  CANCION("track"),
  ALBUM("album"),
  LISTA("playlist"),
  ;

  companion object {
    fun de(texto: String): TipoDeSpotify? = entries.firstOrNull { it.enLaDireccion == texto }
  }
}

data class EnlaceDeSpotify(val tipo: TipoDeSpotify, val id: String)

/** Los ids de Spotify: 22 letras y números. */
private const val ID = "[A-Za-z0-9]{22}"

/**
 * «https://open.spotify.com/track/ID?si=…» (también con «/intl-es/» o «/embed/») y
 * «spotify:track:ID». Una lista vieja también puede venir como «spotify:user:X:playlist:ID».
 */
private val DIRECCION =
  Regex("(?:open|play)\\.spotify\\.com/(?:intl-[A-Za-z-]{2,5}/)?(?:embed/)?(track|album|playlist)/($ID)(?![A-Za-z0-9])")

private val URI = Regex("spotify:(?:user:[^:\\s]+:)?(track|album|playlist):($ID)(?![A-Za-z0-9])")

/** El enlace de Spotify que trae el texto compartido, o null si no trae ninguno. */
fun enlaceDeSpotify(texto: String): EnlaceDeSpotify? {
  val m = DIRECCION.find(texto) ?: URI.find(texto) ?: return null
  val tipo = TipoDeSpotify.de(m.groupValues[1]) ?: return null
  return EnlaceDeSpotify(tipo, m.groupValues[2])
}

/** Los cortos que hace la app de Spotify al compartir («https://spotify.link/AbC123»). */
private val CORTO = Regex("https://(?:spotify\\.link|spoti\\.fi|spotify\\.app\\.link)/[A-Za-z0-9_-]{4,40}")

/** El enlace corto de Spotify del texto, para seguirlo hasta el de verdad. */
fun enlaceCortoDeSpotify(texto: String): String? = CORTO.find(texto)?.value

/** Los servidores por los que pasa un enlace corto hasta llegar a open.spotify.com. */
fun esServidorDeSpotify(host: String?): Boolean {
  val h = host?.lowercase() ?: return false
  return h == "spotify.link" || h == "spoti.fi" || h == "spotify.app.link" || h == "open.spotify.com"
}

/**
 * El enlace de verdad dentro de lo que devolvió un enlace corto: una dirección de redirección o
 * su página, donde suele venir escrito con %2F («%24full_url=https%3A%2F%2Fopen.spotify.com…»).
 */
fun enlaceDentroDe(texto: String): EnlaceDeSpotify? =
  enlaceDeSpotify(texto) ?: runCatching { URLDecoder.decode(texto.take(MAXIMO_A_DECODIFICAR), "UTF-8") }.getOrNull()?.let(::enlaceDeSpotify)

private const val MAXIMO_A_DECODIFICAR = 200_000

/** La dirección de la canción para «Reintentar» y para la fila de bajadas. */
fun enlaceDeCancionDeSpotify(id: String): String = "https://open.spotify.com/track/$id"

/** En la fila de bajadas y en las pantallas, lo de Spotify lleva este id (los videos llevan el suyo). */
const val PREFIJO_DE_SPOTIFY = "sp:"

fun idDeSpotify(id: String): String = PREFIJO_DE_SPOTIFY + id

/** La canción de Spotify de un id de la fila, o null si es un video. */
fun cancionDeSpotify(id: String?): String? =
  id?.takeIf { it.startsWith(PREFIJO_DE_SPOTIFY) }?.removePrefix(PREFIJO_DE_SPOTIFY)?.takeIf { Regex(ID).matches(it) }

/**
 * «Hungry Like the Wolf - 2009 Remaster» → «Hungry Like the Wolf»: lo que Spotify agrega a sus
 * versiones remasterizadas no está en YouTube Music y estorba al buscar. «(feat. …)» tampoco.
 * Lo demás («En Vivo», «Acústica») se deja: es otra grabación.
 */
fun tituloParaBuscar(titulo: String): String =
  titulo
    .replace(REMASTER, "")
    .replace(FEAT, "")
    .trim()
    .trim('-', '–', ' ')
    .ifEmpty { titulo.trim() }

private val REMASTER =
  Regex(
    "\\s*(?:[-–]\\s*(?:\\d{4}\\s+)?(?:remaster(?:ed|izad[oa])?|remasterizaci[oó]n)(?:\\s+(?:version|versi[oó]n))?(?:\\s+\\d{4})?|[(\\[](?:\\d{4}\\s+)?remaster(?:ed|izad[oa])?(?:\\s+\\d{4})?[)\\]])\\s*$",
    RegexOption.IGNORE_CASE,
  )

private val FEAT = Regex("\\s*[(\\[](?:feat\\.?|ft\\.?|featuring|con)\\s[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)

/** Lo que se busca en YouTube Music: el primer artista y el nombre sin los adornos de Spotify. */
fun consultaDeSpotify(c: CancionDeSpotify): String = listOfNotNull(c.artistas.firstOrNull(), tituloParaBuscar(c.titulo)).joinToString(" ")

/** Con esta diferencia de duración todavía es el mismo audio (Spotify y YouTube Music lo cortan casi igual). */
const val MISMA_DURACION_MS = 3_000L

/** Otra grabación del mismo artista con el mismo nombre que dura casi lo mismo, si no hay la misma. */
private const val CASI_LA_MISMA_MS = 15_000L

/**
 * De lo que trajo YouTube Music al buscar [c], la misma canción: se llama igual y dura lo mismo
 * (con [MISMA_DURACION_MS]); si ninguna, una de uno de sus artistas que se llame igual y dure casi
 * lo mismo. null si ninguna: mejor decir que no se encontró que guardar otra.
 */
fun laDeYouTube(c: CancionDeSpotify, resultados: List<EnInternet>): EnInternet? {
  val titulo = tituloParaBuscar(c.titulo)
  fun deSusArtistas(nombre: String?) = c.artistas.any { a -> normalizar(a).isNotEmpty() && normalizar(nombre).contains(normalizar(a)) }
  // «Artista - Canción» de un video, solo si lo de antes del guion es uno de sus artistas: «José -
  // Live» no es la canción «Live».
  fun seLlamaIgual(r: EnInternet) = mismoNombre(titulo, r.titulo) || nombreDeVideo(r.titulo, r.artista).let { v -> deSusArtistas(v.artista) && mismoNombre(titulo, v.titulo) }
  fun esDeSusArtistas(r: EnInternet) = deSusArtistas(r.artista)
  fun diferencia(r: EnInternet) = kotlin.math.abs(r.duracionMs - c.duracionMs)
  return resultados.filter { seLlamaIgual(it) && diferencia(it) <= MISMA_DURACION_MS }.minByOrNull(::diferencia)
    ?: resultados.firstOrNull { seLlamaIgual(it) && esDeSusArtistas(it) && diferencia(it) <= CASI_LA_MISMA_MS }
}

/** Hasta cuánto más (o menos) dura la tuya y sigue siendo otra versión: la de un video, con su intro, o en vivo. */
private const val OTRA_VERSION_MS = 120_000L

/**
 * Tu otra versión de [c], si no tienes la misma: se llama igual y es de uno de sus artistas, aunque
 * dure distinto (las de Snaptube suelen ser del video, con su intro). La que dura más parecido.
 * «Las que no tengo» la salta, y al escucharla suena la tuya.
 */
fun otraVersion(c: CancionDeSpotify, tuyas: List<Cancion>): Cancion? = otraVersion(c.titulo, c.artistas, c.duracionMs, tuyas)

/** Lo mismo con el [nombre], los [artistas] y la duración de una de internet (de YouTube, por ejemplo). */
fun otraVersion(nombre: String, artistas: List<String>, duracionMs: Long, tuyas: List<Cancion>): Cancion? {
  val titulo = tituloParaBuscar(nombre)
  val suyos = artistas.map(::normalizar).filter { it.isNotEmpty() }
  if (suyos.isEmpty() || duracionMs <= 0) return null
  fun deSusArtistas(t: Cancion) = suyos.any { a -> nombra(t.artista, a) || nombra(t.titulo, a) }
  return tuyas
    .filter { it.disponible && it.mediaStoreId != null && kotlin.math.abs(it.duracionMs - duracionMs) <= OTRA_VERSION_MS }
    .filter { deSusArtistas(it) && mismoNombre(titulo, it.titulo) }
    .minByOrNull { kotlin.math.abs(it.duracionMs - duracionMs) }
}

private val SEPARA_ARTISTAS = Regex("\\s*(?:,|&|\\s+y\\s+|\\s+x\\s+|\\s+(?:ft|feat)\\.?\\s+)\\s*", RegexOption.IGNORE_CASE)

/** Los de «Aventura, Bad Bunny», «Romeo Santos ft. Usher» o «Wisin & Yandel», cada uno. */
fun artistasDe(texto: String?): List<String> = texto.orEmpty().split(SEPARA_ARTISTAS).map { it.trim() }.filter { it.isNotEmpty() }

private val NO_LETRAS = Regex("[^\\p{L}\\p{N}]+")

private fun palabras(t: String) = t.split(NO_LETRAS).filter { it.isNotEmpty() }

/**
 * Si [texto] nombra al artista [a] (ya normalizado): uno de 5 letras o más puede ir pegado
 * («AventuraVEVO»); uno corto tiene que ser una palabra entera, para que «Liz» no sea «Lizandro».
 */
internal fun nombra(texto: String?, a: String): Boolean {
  val t = normalizar(texto)
  if (a.length >= 5) return a in t
  val buscadas = palabras(a)
  val todas = palabras(t)
  return buscadas.isNotEmpty() && todas.size >= buscadas.size && todas.windowed(buscadas.size).any { it == buscadas }
}

/** Sin cuenta, Spotify muestra hasta tantas canciones de una lista o un álbum. */
const val MAXIMO_DE_SPOTIFY = 100

fun noLaEncontre(titulo: String): String = "No encontré «$titulo» en YouTube Music."

/** La tarjeta de bajada mientras busca en YouTube Music la que llegó de Spotify. */
fun buscandoEnYouTube(titulo: String): String = "Buscando «$titulo» en YouTube Music…"

const val NO_ES_UN_ENLACE = "Ese enlace no es de YouTube ni de Spotify."

const val SPOTIFY_NO_LA_TIENE = "Spotify no muestra eso: puede ser privado o ya no estar."

const val SPOTIFY_CAMBIO = "Spotify cambió algo y no se pudo leer. Puede haber una versión nueva de Tonada."

/** La nota de la página cuando llegan las 100: puede haber más que Spotify no muestra sin cuenta. */
const val SOLO_LAS_PRIMERAS = "Spotify muestra sin cuenta las primeras $MAXIMO_DE_SPOTIFY canciones."

/** Cómo traer los «Me gusta», que no se pueden compartir: pasarlos a una lista. */
const val COMO_TRAER_ME_GUSTA =
  "Tus «Me gusta» de Spotify no se comparten como una lista. En Spotify para computador (o en open.spotify.com), ábrelos, selecciónalos todos con Ctrl+A, clic derecho → «Agregar a playlist» → «Nueva playlist», y comparte esa lista con Tonada. Si son más de $MAXIMO_DE_SPOTIFY, en varias listas."
