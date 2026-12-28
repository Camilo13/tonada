package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

/** Con páginas armadas como las que dio open.spotify.com/embed el 2026-12-28 (recortadas). */
class SpotifyTest {
  private fun pagina(pageProps: String) =
    """<!DOCTYPE html><html><head><title>x</title></head><body><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":$pageProps},"page":"/embed"}</script></body></html>"""

  private fun entidad(e: String) = pagina("""{"state":{"data":{"entity":$e}}}""")

  private val imagenes =
    """"visualIdentity":{"image":[{"url":"https://image-cdn-ak.spotifycdn.com/image/a300","maxHeight":300,"maxWidth":300},{"url":"https://image-cdn-ak.spotifycdn.com/image/a64","maxHeight":64,"maxWidth":64},{"url":"https://image-cdn-ak.spotifycdn.com/image/a640","maxHeight":640,"maxWidth":640}]}"""

  @Test
  fun `una cancion trae nombre, artistas, duracion y caratula`() {
    val e = EnlaceDeSpotify(TipoDeSpotify.CANCION, "4PTG3Z6ehGkBFwjybzWkR8")
    val d = deSpotify(e, entidad("""{"type":"track","name":"Never Gonna Give You Up","uri":"spotify:track:4PTG3Z6ehGkBFwjybzWkR8","artists":[{"name":"Rick Astley","uri":"spotify:artist:0gxyHStUsqpMadRV0Di1Qt"}],"duration":213573,$imagenes}"""))
    assertEquals("Never Gonna Give You Up", d.nombre)
    assertEquals("Rick Astley", d.de)
    assertEquals("https://image-cdn-ak.spotifycdn.com/image/a640", d.imagen)
    assertEquals(listOf(CancionDeSpotify("4PTG3Z6ehGkBFwjybzWkR8", "Never Gonna Give You Up", listOf("Rick Astley"), 213_573, d.imagen)), d.canciones)
  }

  @Test
  fun `una lista trae sus canciones con sus artistas`() {
    val e = EnlaceDeSpotify(TipoDeSpotify.LISTA, "37i9dQZEVXbOa2lmxNORXQ")
    val nb = "\u00a0"
    val d =
      deSpotify(
        e,
        entidad(
          """{"type":"playlist","name":"Top 50 - Colombia","subtitle":"Spotify","coverArt":{"sources":[{"height":null,"width":null,"url":"https://charts-images.scdn.co/x.jpg"}]},"trackList":[
            {"uri":"spotify:track:4ahIZE1DJMjXcbw2DbXn3l","title":"Vuelve","subtitle":"Anuel AA","duration":290372,"entityType":"track"},
            {"uri":"spotify:track:23XDZWXMOiRrm0qoKXCPbf","title":"Peli De Terror","subtitle":"Køddy G,${nb}THE FAVORITES,${nb}Fharid On the Beat","duration":162857,"entityType":"track"},
            {"uri":"spotify:episode:23XDZWXMOiRrm0qoKXCPbX","title":"Un podcast","subtitle":"Alguien","duration":1,"entityType":"episode"},
            {"uri":"spotify:track:4ahIZE1DJMjXcbw2DbXn3l","title":"Vuelve","subtitle":"Anuel AA","duration":290372,"entityType":"track"}
          ]}""",
        ),
      )
    assertEquals("Top 50 - Colombia", d.nombre)
    assertEquals("Spotify", d.de)
    assertEquals("https://charts-images.scdn.co/x.jpg", d.imagen)
    assertEquals(listOf("4ahIZE1DJMjXcbw2DbXn3l", "23XDZWXMOiRrm0qoKXCPbf"), d.canciones.map { it.id })
    assertEquals(listOf("Køddy G", "THE FAVORITES", "Fharid On the Beat"), d.canciones[1].artistas)
    // De una lista no viene la carátula de cada canción.
    assertNull(d.canciones[0].imagen)
  }

  @Test
  fun `de un album todas llevan su caratula y no pasan de 100`() {
    val e = EnlaceDeSpotify(TipoDeSpotify.ALBUM, "6N9PS4QXF1D0OWPk0Sxtb4")
    val pistas = (1..120).joinToString(",") { """{"uri":"spotify:track:${"a".repeat(19)}${it.toString().padStart(3, '0')}","title":"Tema $it","subtitle":"Rick Astley","duration":200000}""" }
    val d = deSpotify(e, entidad("""{"type":"album","name":"Whenever You Need Somebody","subtitle":"Rick Astley",$imagenes,"trackList":[$pistas]}"""))
    assertEquals(MAXIMO_DE_SPOTIFY, d.canciones.size)
    assertEquals("Rick Astley", d.de)
    assertEquals(d.imagen, d.canciones.first().imagen)
  }

  @Test
  fun `lo que no existe y lo que cambio`() {
    val e = EnlaceDeSpotify(TipoDeSpotify.CANCION, "0000000000000000000000")
    fun motivo(html: String): Motivo? =
      try {
        deSpotify(e, html)
        null
      } catch (x: NoSePudo) {
        x.motivo
      }
    assertEquals(Motivo.NO_SE_PUEDE, motivo(pagina("""{"status":404,"title":"Page not found"}""")))
    assertEquals(Motivo.CAMBIO, motivo("<html>otra cosa</html>"))
    assertEquals(Motivo.CAMBIO, motivo(pagina("""{"state":{"data":{"entity":{"name":"Sin artistas ni nada"}}}}""").replace("\"name\"", "\"nombre\"")))
    assertEquals(Motivo.CAMBIO, motivo(pagina("{no es json")))
    val lista = EnlaceDeSpotify(TipoDeSpotify.LISTA, "37i9dQZEVXbOa2lmxNORXQ")
    try {
      deSpotify(lista, entidad("""{"type":"playlist","name":"Vacía","trackList":[]}"""))
      fail("una lista vacía no sirve")
    } catch (x: NoSePudo) {
      assertEquals(Motivo.NO_SE_PUEDE, x.motivo)
    }
  }
}
