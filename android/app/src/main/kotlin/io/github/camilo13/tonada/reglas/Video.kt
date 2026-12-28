package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.datos.mismoNombre
import java.net.URLEncoder
import kotlin.math.abs

/*
 * «Ver el video»: de lo que suena, qué video de YouTube abrir y en qué segundo. Sin Android, para
 * probarlo en el computador.
 */

/** Un video que salió al buscar la canción. [canal] tal cual lo da YouTube («Aventura - Topic»). */
data class VideoEncontrado(val id: String, val titulo: String, val canal: String?, val duracionMs: Long)

private val DE_TOPIC = Regex("\\s+-\\s+topic$", RegexOption.IGNORE_CASE)

/**
 * Los canales «Artista - Topic» los arma YouTube con el audio y la carátula quieta: no tienen video.
 * Las canciones de YouTube Music casi siempre son de ahí.
 */
fun esSoloAudio(canal: String?): Boolean = canal != null && DE_TOPIC.containsMatchIn(canal.trim())

/** Hasta cuánto más o menos dura un video que es de la misma canción: los videos traen intro. */
private const val MISMO_VIDEO_MS = 120_000L

/** Si duran casi igual es el mismo audio: se puede abrir en el mismo segundo. */
private const val MISMO_AUDIO_MS = 3_000L

/** Lo que no es el video de la canción aunque se llame igual: karaokes, covers, tutoriales… */
private val NO_ES_EL_VIDEO =
  Regex("\\b(karaoke|cover|covers|instrumental|tutorial|reacci[oó]n|reaction|c[oó]mo tocar|acordes|pista|remix|8d|slowed|sped up|nightcore)\\b", RegexOption.IGNORE_CASE)

/** Videos que sirven, pero menos que el video de verdad: los de la letra, el audio o en vivo. */
private val CASI_EL_VIDEO =
  Regex("\\b(lyrics?|letra|visuali[sz]er|audio|en vivo|live|concierto|directo|sold out)\\b", RegexOption.IGNORE_CASE)

/**
 * El video de una canción entre lo que trajo la búsqueda: no es de un canal «Topic», ni un
 * karaoke o un cover (salvo que la canción lo sea), se llama igual, es de su [artista] (si se sabe)
 * y dura parecido. Primero los del canal del artista (o de su VEVO); después el video de verdad
 * antes que el de la letra o uno en vivo; y entre esos el que dura más parecido. Si dos quedan
 * igual, el que salió primero.
 */
fun elVideo(titulo: String, artista: String?, duracionMs: Long, videos: List<VideoEncontrado>): VideoEncontrado? {
  val nombre = tituloParaBuscar(titulo)
  val suyos = artistasDe(artista).map(::normalizar).filter { it.isNotEmpty() }
  val loQueEs = NO_ES_EL_VIDEO.findAll(nombre).map { normalizar(it.value) }.toSet()
  fun deSuArtista(v: VideoEncontrado) = suyos.isEmpty() || suyos.any { a -> nombra(v.canal, a) || nombra(v.titulo, a) }
  fun seLlamaIgual(v: VideoEncontrado) = mismoNombre(nombre, nombreDeVideo(v.titulo, v.canal).titulo) || mismoNombre(nombre, tituloParaMostrar(v.titulo, v.canal))
  fun esOtraCosa(v: VideoEncontrado) = NO_ES_EL_VIDEO.findAll(v.titulo).any { normalizar(it.value) !in loQueEs }
  val comoEs = CASI_EL_VIDEO.findAll(nombre).map { normalizar(it.value) }.toSet()
  fun esCasi(v: VideoEncontrado) = CASI_EL_VIDEO.findAll(v.titulo).any { normalizar(it.value) !in comoEs }
  fun delCanalDelArtista(v: VideoEncontrado) = v.canal != null && (normalizar(v.canal).endsWith("vevo") || suyos.any { a -> nombra(v.canal, a) })
  return videos
    .filter { !esSoloAudio(it.canal) && it.duracionMs > 0 && !esOtraCosa(it) }
    .filter { duracionMs <= 0 || abs(it.duracionMs - duracionMs) <= MISMO_VIDEO_MS }
    .filter { seLlamaIgual(it) && deSuArtista(it) }
    .sortedWith(compareBy({ !delCanalDelArtista(it) }, { esCasi(it) }, { if (duracionMs > 0) abs(it.duracionMs - duracionMs) else 0L }))
    .firstOrNull()
}

/**
 * En qué segundo abrir el video: en el mismo en que va la canción si es el mismo audio (duran casi
 * igual); si no (el video trae intro, o es otra versión), desde el principio.
 */
fun segundoDelVideo(posicionMs: Long, duracionMs: Long, delVideoMs: Long): Long =
  if (posicionMs > 0 && duracionMs > 0 && delVideoMs > 0 && abs(delVideoMs - duracionMs) <= MISMO_AUDIO_MS) posicionMs / 1000 else 0

/** La dirección del video en ese segundo: la app de YouTube la abre ahí. */
fun enlaceDelVideo(id: String, segundo: Long): String = if (segundo > 0) "https://www.youtube.com/watch?v=$id&t=${segundo}s" else enlaceDeVideo(id)

/**
 * El nombre y el artista de lo que suena, para buscar su video. Sin artista (las de Snaptube) salen
 * del nombre: «Aventura - El Perdedor (Video Oficial)» es «El Perdedor» de «Aventura». Con artista,
 * solo se le quita lo que sobra («(Video Oficial)», o el artista si el nombre lo repite): «Me Voy -
 * Live» de Aventura sigue siendo «Me Voy - Live».
 */
fun nombreParaVideo(titulo: String, artista: String?): DesdeNombre {
  val quien = artista?.trim()?.takeIf { it.isNotEmpty() } ?: return nombreDeVideo(titulo, null)
  return DesdeNombre(titulo = tituloParaMostrar(titulo, quien), artista = quien)
}

/** Lo que se busca en YouTube para encontrar el video: el artista (si se sabe) y el nombre. */
fun consultaDeVideo(d: DesdeNombre): String = listOfNotNull(d.artista?.takeIf { it.isNotBlank() }, tituloParaBuscar(d.titulo)).joinToString(" ").trim()

/** La búsqueda en YouTube, si no salió el video: ahí se elige. */
fun busquedaDeVideo(texto: String): String = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(texto, "UTF-8")

/** Lo que se dice si no hay cómo buscar el video. */
const val VIDEO_SIN_INTERNET = "Sin internet no se puede buscar el video."

/** Ni la app de YouTube ni un navegador: no hay con qué verlo. */
const val SIN_APP_PARA_EL_VIDEO = "No hay una app para ver el video: instala YouTube o un navegador."
