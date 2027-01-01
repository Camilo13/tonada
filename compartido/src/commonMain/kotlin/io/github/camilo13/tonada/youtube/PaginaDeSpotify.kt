package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** La página que lee [deSpotify]. */
fun paginaDeSpotify(enlace: EnlaceDeSpotify) = "https://open.spotify.com/embed/${enlace.tipo.enLaDireccion}/${enlace.id}"

private const val DATOS = "<script id=\"__NEXT_DATA__\" type=\"application/json\">"

private val CANCION_EN_LISTA = Regex("spotify:track:([A-Za-z0-9]{22})")

/**
 * Lee la página para insertar de Spotify (open.spotify.com/embed/…), la que ponen los blogs: es
 * pública y trae el nombre, los artistas y la duración en un JSON.
 *
 * @throws NoSePudo NO_SE_PUEDE si Spotify dice que no existe (o es privada) y CAMBIO si la
 *   página ya no tiene la forma de siempre.
 */
fun deSpotify(enlace: EnlaceDeSpotify, pagina: String): DeSpotify =
  try {
    leerPagina(enlace, pagina)
  } catch (e: NoSePudo) {
    throw e
  } catch (e: IllegalArgumentException) {
    // No es un JSON: la página cambió.
    throw NoSePudo(Motivo.CAMBIO, e)
  }

private fun leerPagina(enlace: EnlaceDeSpotify, pagina: String): DeSpotify {
  val datos = pagina.substringAfter(DATOS, "").substringBefore("</script>", "").ifEmpty { throw NoSePudo(Motivo.CAMBIO) }
  val props = Json.parseToJsonElement(datos).en("props", "pageProps")
  if (props.en("status").numero == 404L) throw NoSePudo(Motivo.NO_SE_PUEDE)
  val e = props.en("state", "data", "entity")
  val nombre = (e.en("name").texto ?: e.en("title").texto)?.trim()?.takeIf { it.isNotEmpty() } ?: throw NoSePudo(Motivo.CAMBIO)
  val imagen = imagenDe(e)
  val canciones =
    when (enlace.tipo) {
      TipoDeSpotify.CANCION -> {
        val artistas = e.en("artists").lista.mapNotNull { it.en("name").texto?.trim()?.takeIf(String::isNotEmpty) }
        listOf(CancionDeSpotify(enlace.id, nombre, artistas, e.en("duration").numero ?: 0, imagen))
      }
      else ->
        e.en("trackList").lista
          .filter { (it.en("entityType").texto ?: "track") == "track" }
          .mapNotNull { t ->
            val id = CANCION_EN_LISTA.matchEntire(t.en("uri").texto.orEmpty())?.groupValues?.get(1) ?: return@mapNotNull null
            val titulo = t.en("title").texto?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val artistas = t.en("subtitle").texto.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
            // Del álbum, la carátula es la misma para todas; de una lista no viene la de cada una.
            CancionDeSpotify(id, titulo, artistas, t.en("duration").numero ?: 0, imagen.takeIf { enlace.tipo == TipoDeSpotify.ALBUM })
          }
          .distinctBy { it.id }
          .take(MAXIMO_DE_SPOTIFY)
    }
  if (canciones.isEmpty()) throw NoSePudo(if (enlace.tipo == TipoDeSpotify.CANCION) Motivo.CAMBIO else Motivo.NO_SE_PUEDE)
  val de =
    when (enlace.tipo) {
      TipoDeSpotify.CANCION -> canciones.first().artista
      else -> e.en("subtitle").texto?.trim()?.takeIf { it.isNotEmpty() }
    }
  return DeSpotify(enlace.tipo, enlace.id, nombre, de, imagen, canciones)
}

/** La carátula más grande que no pase de 640 px (la de 300 se ve bien en la página). */
private fun imagenDe(e: JsonElement?): String? {
  val identidad = e.en("visualIdentity", "image").lista.mapNotNull { i -> i.en("url").texto?.let { it to (i.en("maxWidth").numero ?: 0) } }
  val tapa = e.en("coverArt", "sources").lista.mapNotNull { i -> i.en("url").texto?.let { it to (i.en("width").numero ?: 0) } }
  return (identidad + tapa).filter { it.first.startsWith("https://") && it.second <= 640 }.maxByOrNull { it.second }?.first
}
