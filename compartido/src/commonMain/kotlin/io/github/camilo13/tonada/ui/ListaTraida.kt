package io.github.camilo13.tonada.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.importar.Bajadas
import io.github.camilo13.tonada.reglas.COMO_TRAER_ME_GUSTA
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.SOLO_LAS_PRIMERAS
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.artistasDe
import io.github.camilo13.tonada.reglas.esAlbumDeYouTube
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.otraVersion
import io.github.camilo13.tonada.reglas.soloLasPrimerasDeYouTube
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.MAXIMO_DE_LISTA

/** Una lista o un álbum de internet, listo para mostrar. [deSpotify]: las suyas, por el id con que van en [canciones]. */
class ListaTraida(
  val tipo: String,
  val nombre: String,
  val de: String?,
  val imagen: String?,
  val canciones: List<EnInternet>,
  val deSpotify: Map<String, CancionDeSpotify> = emptyMap(),
  val notas: List<String> = emptyList(),
)

fun deYouTube(id: String, l: ListaCompartida) =
  ListaTraida(
    if (esAlbumDeYouTube(id)) "Álbum de YouTube" else "Lista de YouTube",
    l.nombre,
    l.de,
    l.canciones.firstOrNull()?.imagen,
    l.canciones,
    notas = listOfNotNull(soloLasPrimerasDeYouTube(MAXIMO_DE_LISTA).takeIf { l.canciones.size >= MAXIMO_DE_LISTA }),
  )

fun deSpotify(d: DeSpotify) =
  ListaTraida(
    if (d.tipo == TipoDeSpotify.ALBUM) "Álbum de Spotify" else "Lista de Spotify",
    d.nombre,
    d.de,
    d.imagen,
    d.canciones.map { EnInternet(idDeSpotify(it.id), it.titulo, it.artista, it.duracionMs, it.imagen) },
    d.canciones.associateBy { idDeSpotify(it.id) },
    listOfNotNull(SOLO_LAS_PRIMERAS.takeIf { d.canciones.size >= MAXIMO_DE_SPOTIFY }, COMO_TRAER_ME_GUSTA.takeIf { d.tipo == TipoDeSpotify.LISTA }),
  )

/** La imagen que YouTube tiene de cualquier video. */
fun imagenDeVideo(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

/** Tu otra versión de una de YouTube: se llama igual y es de su artista, aunque dure distinto. */
fun otraDeYouTube(tuyas: List<Cancion>, e: EnInternet): Cancion? = otraVersion(e.titulo, artistasDe(e.artista), e.duracionMs, tuyas)

/**
 * Lo que se ve de cada una: si la tienes, si está en la fila, si baja… [tuyaDe] dice cuál de las
 * tuyas es cada una (las de Spotify se comparan distinto) y [otraDe], tu otra versión.
 */
@Composable
fun filasDeInternet(
  b: Bajadas,
  canciones: List<EnInternet>,
  tuyas: List<Cancion>,
  tuyaDe: (List<Cancion>, EnInternet) -> Cancion? = ::laTienes,
  otraDe: (List<Cancion>, EnInternet) -> Cancion? = { _, _ -> null },
): List<FilaDeInternet> {
  val guardadas by b.guardadas.collectAsState()
  val ahora by b.ahora.collectAsState()
  val fila by b.fila.collectAsState()
  val bajando = ahora?.id
  val copias = remember(canciones, tuyas) { canciones.map { e -> tuyaDe(tuyas, e).let { it to if (it == null) otraDe(tuyas, e) else null } } }
  return remember(copias, guardadas, bajando, fila) {
    val enFila = fila.map { it.id }.toSet()
    canciones.mapIndexed { i, e ->
      val (tuya, otra) = copias[i]
      FilaDeInternet(e, estadoEnInternet(e.id, tuya != null, guardadas, bajando, enFila), tuya, otra)
    }
  }
}
