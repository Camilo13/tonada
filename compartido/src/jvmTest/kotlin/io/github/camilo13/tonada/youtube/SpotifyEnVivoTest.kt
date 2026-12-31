package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Lee la página pública de Spotify de verdad (no le pide nada a YouTube), así que solo corre con
 * TONADA_EN_VIVO=1. Sirve para saber si Spotify cambió su página sin probar en el celular.
 */
class SpotifyEnVivoTest {
  @Test
  fun `lee una cancion y una lista de Spotify`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val lector = LectorDeSpotify()
    val c = lector.leer(EnlaceDeSpotify(TipoDeSpotify.CANCION, "4PTG3Z6ehGkBFwjybzWkR8"))
    println("Canción: ${c.nombre} · ${c.de} · ${c.canciones.single().duracionMs} ms · ${c.imagen}")
    assertEquals("Never Gonna Give You Up", c.nombre)
    assertTrue(c.canciones.single().duracionMs in 210_000..216_000)
    assertTrue(c.imagen?.startsWith("https://") == true)
    // «All Out 80s», de Spotify: tiene más de 100, y la página da solo las primeras.
    val l = lector.leer(EnlaceDeSpotify(TipoDeSpotify.LISTA, "37i9dQZF1DX4UtSsGT1Sbe"))
    println("Lista: ${l.nombre} · ${l.de} · ${l.canciones.size} canciones · la primera: ${l.canciones.firstOrNull()}")
    assertTrue(l.canciones.size in 1..MAXIMO_DE_SPOTIFY)
    assertTrue(l.canciones.all { it.titulo.isNotBlank() && it.artistas.isNotEmpty() && it.duracionMs > 0 })
  }
}
