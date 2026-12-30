package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.TipoDeSpotify

/** Una canción de Spotify: lo que hace falta para buscarla en YouTube Music. */
data class CancionDeSpotify(val id: String, val titulo: String, val artistas: List<String>, val duracionMs: Long, val imagen: String? = null) {
  /** «Feid, Ryan Castro», como se ve en la fila. */
  val artista: String? get() = artistas.joinToString(", ").ifEmpty { null }
}

/**
 * Lo que trajo un enlace de Spotify: una canción ([canciones] trae solo esa), un álbum o una
 * lista. [de] es el artista del álbum o quien hizo la lista.
 */
data class DeSpotify(val tipo: TipoDeSpotify, val id: String, val nombre: String, val de: String?, val imagen: String?, val canciones: List<CancionDeSpotify>)
