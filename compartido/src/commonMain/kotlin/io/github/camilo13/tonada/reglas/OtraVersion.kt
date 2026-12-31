package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet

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
    .filter { it.disponible && kotlin.math.abs(it.duracionMs - duracionMs) <= OTRA_VERSION_MS }
    .filter { deSusArtistas(it) && mismoNombre(titulo, it.titulo) }
    .minByOrNull { kotlin.math.abs(it.duracionMs - duracionMs) }
}

/** La tuya que es esta de internet, si la tienes. */
fun laTienes(canciones: List<Cancion>, e: EnInternet): Cancion? = parecida(canciones, nombreDeVideo(e.titulo, e.artista).titulo, e.duracionMs)

/** Cuál de las tuyas es una de Spotify: por el nombre sin lo que agrega Spotify y la duración. */
fun laTuyaDeSpotify(tuyas: List<Cancion>, e: EnInternet): Cancion? = parecida(tuyas, tituloParaBuscar(e.titulo), e.duracionMs)
