package io.github.camilo13.tonada.reglas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeUnEnlaceTest {
  private val spotify = "4uLU6hMCjMI75M1A2tKUQC"

  @Test
  fun un_video_aunque_venga_dentro_de_una_lista() {
    assertEquals(DeUnEnlace.UnVideo("dQw4w9WgXcQ"), loQueTraeElEnlace("https://youtu.be/dQw4w9WgXcQ?si=abc"))
    assertEquals(DeUnEnlace.UnVideo("dQw4w9WgXcQ"), loQueTraeElEnlace("mira https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabcdefghijklmnop"))
  }

  @Test
  fun una_lista_de_youtube() =
    assertEquals(DeUnEnlace.UnaLista("PLabcdefghijklmnop"), loQueTraeElEnlace("https://www.youtube.com/playlist?list=PLabcdefghijklmnop"))

  @Test
  fun lo_de_spotify() {
    assertEquals(DeUnEnlace.DeSpotify(EnlaceDeSpotify(TipoDeSpotify.CANCION, spotify)), loQueTraeElEnlace("https://open.spotify.com/intl-es/track/$spotify?si=1"))
    assertEquals(DeUnEnlace.DeSpotify(EnlaceDeSpotify(TipoDeSpotify.ALBUM, spotify)), loQueTraeElEnlace("https://open.spotify.com/album/$spotify"))
    assertEquals(DeUnEnlace.CortoDeSpotify("https://spotify.link/AbC123"), loQueTraeElEnlace("https://spotify.link/AbC123"))
  }

  @Test
  fun lo_que_se_escribe_para_buscar_no_es_un_enlace() {
    assertNull(loQueTraeElEnlace("los tigres del norte"))
    assertNull(loQueTraeElEnlace("https://ejemplo.com/watch"))
  }
}
