package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyTest {
  private val id = "4PTG3Z6ehGkBFwjybzWkR8"

  @Test
  fun `lee los enlaces que manda la app de Spotify`() {
    val cancion = EnlaceDeSpotify(TipoDeSpotify.CANCION, id)
    assertEquals(cancion, enlaceDeSpotify("https://open.spotify.com/track/$id?si=1a2b3c4d5e6f7a8b"))
    assertEquals(cancion, enlaceDeSpotify("Escucha esto: https://open.spotify.com/intl-es/track/$id?si=x"))
    assertEquals(cancion, enlaceDeSpotify("https://open.spotify.com/embed/track/$id"))
    assertEquals(cancion, enlaceDeSpotify("spotify:track:$id"))
    assertEquals(EnlaceDeSpotify(TipoDeSpotify.LISTA, "37i9dQZEVXbOa2lmxNORXQ"), enlaceDeSpotify("https://open.spotify.com/playlist/37i9dQZEVXbOa2lmxNORXQ?si=abc&pi=x"))
    assertEquals(EnlaceDeSpotify(TipoDeSpotify.LISTA, "37i9dQZEVXbOa2lmxNORXQ"), enlaceDeSpotify("spotify:user:spotify:playlist:37i9dQZEVXbOa2lmxNORXQ"))
    assertEquals(EnlaceDeSpotify(TipoDeSpotify.ALBUM, "6N9PS4QXF1D0OWPk0Sxtb4"), enlaceDeSpotify("https://open.spotify.com/album/6N9PS4QXF1D0OWPk0Sxtb4"))
    // Artistas, podcasts, ids cortos o largos: no.
    assertNull(enlaceDeSpotify("https://open.spotify.com/artist/0gxyHStUsqpMadRV0Di1Qt"))
    assertNull(enlaceDeSpotify("https://open.spotify.com/episode/$id"))
    assertNull(enlaceDeSpotify("https://open.spotify.com/track/abc"))
    assertNull(enlaceDeSpotify("https://open.spotify.com/track/${id}X"))
    assertNull(enlaceDeSpotify("https://spotify.otro.co/track/$id"))
    assertNull(enlaceDeSpotify("https://youtu.be/dQw4w9WgXcQ"))
  }

  @Test
  fun `los enlaces cortos y lo que traen adentro`() {
    assertEquals("https://spotify.link/AbC123xyz", enlaceCortoDeSpotify("Mira https://spotify.link/AbC123xyz"))
    assertEquals("https://spoti.fi/3xYz", enlaceCortoDeSpotify("https://spoti.fi/3xYz"))
    assertNull(enlaceCortoDeSpotify("http://spotify.link/AbC123xyz"))
    assertNull(enlaceCortoDeSpotify("https://open.spotify.com/track/$id"))
    // La redirección de Spotify (Branch) trae el enlace de verdad con %2F.
    val redireccion = "https://spotify.app.link/?product=open&%24full_url=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F$id%3Fsi%3Dabc&feature=organic"
    assertEquals(EnlaceDeSpotify(TipoDeSpotify.CANCION, id), enlaceDentroDe(redireccion))
    assertNull(enlaceDentroDe("<html>nada</html>"))
    assertTrue(esServidorDeSpotify("spotify.link"))
    assertTrue(esServidorDeSpotify("OPEN.SPOTIFY.COM"))
    assertFalse(esServidorDeSpotify("spotify.link.otro.co"))
    assertFalse(esServidorDeSpotify(null))
  }

  @Test
  fun `el id de la fila no se confunde con un video`() {
    assertEquals("sp:$id", idDeSpotify(id))
    assertEquals(id, cancionDeSpotify("sp:$id"))
    assertNull(cancionDeSpotify("dQw4w9WgXcQ"))
    assertNull(cancionDeSpotify("sp:corto"))
    assertNull(cancionDeSpotify(null))
    assertEquals("https://open.spotify.com/track/$id", enlaceDeCancionDeSpotify(id))
  }

  @Test
  fun `el nombre para buscar sin lo que agrega Spotify`() {
    assertEquals("Hungry Like the Wolf", tituloParaBuscar("Hungry Like the Wolf - 2009 Remaster"))
    assertEquals("Here Comes The Sun", tituloParaBuscar("Here Comes The Sun - Remastered 2009"))
    assertEquals("Sin Ti", tituloParaBuscar("Sin Ti - Remasterizado"))
    assertEquals("Thriller", tituloParaBuscar("Thriller (2008 Remaster)"))
    assertEquals("Monotonía", tituloParaBuscar("Monotonía (feat. Bad Bunny)"))
    assertEquals("PARADIXE", tituloParaBuscar("PARADIXE"))
    // Otra grabación se deja: puede ser la que quieren.
    assertEquals("Celos - En Vivo", tituloParaBuscar("Celos - En Vivo"))
    assertEquals("Remaster", tituloParaBuscar("Remaster"))
    val c = CancionDeSpotify(id, "Hungry Like the Wolf - 2009 Remaster", listOf("Duran Duran"), 220_626)
    assertEquals("Duran Duran Hungry Like the Wolf", consultaDeSpotify(c))
    assertEquals("Feid, Ryan Castro", CancionDeSpotify(id, "X", listOf("Feid", "Ryan Castro"), 1).artista)
    assertNull(CancionDeSpotify(id, "X", emptyList(), 1).artista)
  }

  @Test
  fun `la de YouTube es la que se llama igual y dura lo mismo`() {
    val c = CancionDeSpotify(id, "Never Gonna Give You Up", listOf("Rick Astley"), 213_573)
    val en = listOf(
      EnInternet("a", "Never Gonna Give You Up (Live)", "Rick Astley", 240_000, null),
      EnInternet("b", "Together Forever", "Rick Astley", 213_000, null),
      EnInternet("c", "Never Gonna Give You Up", "Rick Astley", 214_000, null),
    )
    assertEquals("c", laDeYouTube(c, en)?.id)
    // Sin la misma duración: la del mismo artista y el mismo nombre que dura casi lo mismo.
    val otra = listOf(EnInternet("d", "Never Gonna Give You Up", "Otro Grupo", 225_000, null), EnInternet("e", "Never Gonna Give You Up", "Rick Astley", 222_000, null))
    assertEquals("e", laDeYouTube(c, otra)?.id)
    // Nada parecido: mejor no guardar otra.
    assertNull(laDeYouTube(c, listOf(EnInternet("f", "Together Forever", "Rick Astley", 213_573, null), EnInternet("g", "Never Gonna Give You Up", "Otro Grupo", 260_000, null))))
    assertNull(laDeYouTube(c, emptyList()))
    // El remaster de Spotify encuentra la de YouTube Music, que no lo dice.
    val remaster = CancionDeSpotify(id, "Hungry Like the Wolf - 2009 Remaster", listOf("Duran Duran"), 220_626)
    assertEquals("h", laDeYouTube(remaster, listOf(EnInternet("h", "Hungry Like the Wolf", "Duran Duran", 221_000, null)))?.id)
    // Un video con el artista en el título también sirve.
    assertEquals("i", laDeYouTube(c, listOf(EnInternet("i", "Rick Astley - Never Gonna Give You Up (Official Video)", "Rick Astley", 212_000, null)))?.id)
    // Dos en vivo del mismo artista no son la misma solo por terminar en «Live».
    val enVivo = CancionDeSpotify(id, "Me Voy - Live", listOf("Aventura"), 265_000)
    assertNull(laDeYouTube(enVivo, listOf(EnInternet("j", "José - Live", "Aventura", 266_000, null), EnInternet("k", "Inmortal - Live", "Aventura", 270_000, null))))
    assertEquals("l", laDeYouTube(enVivo, listOf(EnInternet("j", "José - Live", "Aventura", 266_000, null), EnInternet("l", "Me Voy (En Vivo)", "Aventura", 266_000, null)))?.id)
    assertEquals("m", laDeYouTube(enVivo, listOf(EnInternet("m", "Aventura - Me Voy (Live)", "Aventura", 264_000, null)))?.id)
  }
}
