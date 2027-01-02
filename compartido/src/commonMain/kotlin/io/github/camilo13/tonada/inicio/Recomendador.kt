package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.datos.ARTISTA_DESCONOCIDO
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EnYouTube
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.Busquedas
import io.github.camilo13.tonada.youtube.Descubridor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.mezclaDe
import kotlinx.coroutines.delay

/** De dónde saca el Inicio lo de internet (en la app, YouTube Music; en las pruebas, de mentiras). Lanzan NoSePudo. */
interface Fuentes {
  suspend fun canciones(texto: String): List<EnInternet>

  suspend fun mezcla(video: String): List<EnInternet>

  suspend fun artistas(texto: String): List<ArtistaEnInternet>
}

/** Las de verdad: YouTube Music por el buscador de siempre (que guarda las búsquedas un rato) y [Descubridor]. */
class FuentesDeYouTube(private val buscador: Busquedas, private val descubrir: Descubridor) : Fuentes {
  override suspend fun canciones(texto: String) = buscador.buscar(texto, TipoDeBusqueda.CANCIONES).canciones

  override suspend fun mezcla(video: String) = descubrir.mezclaDe(video)

  override suspend fun artistas(texto: String) = descubrir.artistas(texto)
}

/** Lo tuyo de donde sale «Para ti». [canciones] van con las recién llegadas primero. */
data class Tuyas(val canciones: List<Cancion>, val masEscuchadas: List<Cancion>, val favoritas: List<Cancion>)

/**
 * Arma «Para ti»: unas 11 búsquedas a YouTube Music, una tras otra y con un respiro entre ellas
 * (17 la primera vez, que también busca cuál video es cada canción tuya). Si una parte falla, se
 * sigue con las demás; si se va el internet o YouTube pide comprobar, se para todo (NoSePudo) y
 * se queda lo que había.
 */
class Recomendador(
  private val fuentes: Fuentes,
  private val ids: IdsDeYouTube,
  private val reloj: () -> Long = ::ahoraMs,
  private val respiro: suspend () -> Unit = { delay(RESPIRO_MS) },
) {
  private var pedidos = 0

  suspend fun traer(t: Tuyas): ParaTi {
    pedidos = 0
    val mezclas = mutableListOf<Mezcla>()
    for (s in semillas(t.masEscuchadas, t.favoritas, t.canciones.take(NUEVAS))) {
      val video = videoDe(s.cancion) ?: continue
      // Dos copias de la misma canción con el artista escrito distinto dan el mismo video.
      if (mezclas.any { it.video == video }) continue
      val canciones = pedir { fuentes.mezcla(video) } ?: continue
      if (canciones.size < MINIMO_DE_MEZCLA) continue
      mezclas += Mezcla(nombreDeMezcla(s), origenDeMezcla(s), video, conQuien(canciones, s.cancion.artista), canciones)
    }
    val tuyos = artistasTuyos(t)
    val busquedas = tuyos.take(BUSCAR_PARECIDOS).mapNotNull { a -> pedir { fuentes.artistas(a) }?.let { a to it } }
    val todos = t.canciones.map { it.artista }
    val faltan =
      tuyos.take(BUSCAR_FALTAN).mapNotNull { a ->
        val suyas = pedir { fuentes.canciones(a) } ?: return@mapNotNull null
        faltanDe(a, suyas, t.canciones).takeIf { it.size >= MINIMO_QUE_FALTAN }?.let { Falta(a, t.canciones.count { c -> normalizar(c.artista) == normalizar(a) }, it) }
      }
    return ParaTi(reloj(), mezclas, noTienes(t.canciones, mezclas.map { it.canciones }), parecidos(todos, busquedas), faltan)
  }

  /** El video de [c] en YouTube Music: de la tabla, o buscándolo una vez (y otra al mes si no estaba). */
  private suspend fun videoDe(c: Cancion): String? {
    val guardado = ids.de(c.id)
    if (guardado != null && (guardado.video != null || reloj() - guardado.buscada in 0 until VOLVER_A_BUSCAR_MS)) return guardado.video
    val resultados = pedir { fuentes.canciones(consultaDe(c)) } ?: return null
    val video = esLaTuya(c, resultados)?.id
    ids.guardar(EnYouTube(c.id, video, reloj()))
    return video
  }

  /** Un pedido, con su respiro antes. Si YouTube cambió algo o no trajo nada, null y se sigue. */
  private suspend fun <T> pedir(hacer: suspend () -> T): T? {
    if (pedidos++ > 0) respiro()
    return try {
      hacer()
    } catch (e: NoSePudo) {
      if (e.motivo == Motivo.SIN_INTERNET || e.motivo == Motivo.ROBOT) throw e
      null
    }
  }
}

/**
 * Tus artistas para buscar parecidos y lo que te falta: primero los que más escuchas; si no has
 * escuchado casi nada, los que tienen más canciones en el celular.
 */
fun artistasTuyos(t: Tuyas): List<String> {
  val porEscuchas = t.masEscuchadas.groupBy { normalizar(it.artista) }.filterKeys { !sinArtista(it) }.values.sortedByDescending { cs -> cs.sumOf { it.reproducciones } }.map { it.first().artista.trim() }
  val porCanciones = t.canciones.groupBy { normalizar(it.artista) }.filterKeys { !sinArtista(it) }.values.sortedByDescending { it.size }.map { it.first().artista.trim() }
  return (porEscuchas + porCanciones).distinctBy(::normalizar)
}

private val SIN_ARTISTA = setOf(normalizar(ARTISTA_DESCONOCIDO), "desconocido", "<unknown>", "unknown", "varios artistas", "various artists")

/** Si [artista] no dice quién es: las canciones sin etiqueta («Artista desconocido»). */
fun sinArtista(artista: String): Boolean = normalizar(artista).let { it.isEmpty() || it in SIN_ARTISTA }

/** De lo recién agregado, entre cuántas se busca la de «Lo que agregaste». */
private const val NUEVAS = 30
private const val MINIMO_DE_MEZCLA = 5
private const val BUSCAR_PARECIDOS = 3
private const val BUSCAR_FALTAN = 2
private const val MINIMO_QUE_FALTAN = 3
const val RESPIRO_MS = 600L
private const val VOLVER_A_BUSCAR_MS = 30L * 24 * 60 * 60 * 1000
