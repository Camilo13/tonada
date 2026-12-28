package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.datos.Cancion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoTest {
  private fun v(id: String, titulo: String, canal: String?, segundos: Long) = VideoEncontrado(id, titulo, canal, segundos * 1000)

  @Test
  fun `los canales Topic son solo el audio`() {
    assertTrue(esSoloAudio("Aventura - Topic"))
    assertTrue(esSoloAudio("Los Inquietos - topic "))
    assertFalse(esSoloAudio("AventuraVEVO"))
    assertFalse(esSoloAudio("Topic Records"))
    assertFalse(esSoloAudio(null))
  }

  @Test
  fun `el video es el que se llama igual es de su artista y dura parecido`() {
    val videos =
      listOf(
        v("aaaaaaaaaaa", "El Perdedor", "Aventura - Topic", 215),
        v("bbbbbbbbbbb", "El Perdedor - Aventura (Karaoke)", "Karaoke Latino", 216),
        v("ccccccccccc", "Aventura - El Perdedor (Official Video)", "AventuraVEVO", 233),
        v("ddddddddddd", "Aventura - El Perdedor (En Vivo desde el Madison Square Garden)", "AventuraVEVO", 410),
        v("eeeeeeeeeee", "Romeo Santos - El Perdedor (Cover)", "Fulano", 233),
      )
    // El de Topic no tiene video; el karaoke es de otro; el en vivo dura mucho más.
    assertEquals("ccccccccccc", elVideo("El Perdedor", "Aventura", 215_200, videos)?.id)
    // Sin saber el artista, el de duración más parecida que se llame igual.
    assertEquals("ccccccccccc", elVideo("El Perdedor", null, 233_000, videos.drop(1))?.id)
    // Nada que se llame igual: ninguno.
    assertNull(elVideo("Un Beso", "Aventura", 263_000, videos))
    // Sin duración (no se sabe), el primero que sirva.
    assertEquals("ccccccccccc", elVideo("El Perdedor", "Aventura", 0, videos)?.id)
    // El del canal del artista gana aunque otro dure más parecido; uno con letra de otro canal también sirve.
    val conLetra = listOf(v("fffffffffff", "Aventura - El Perdedor (Letra)", "Letras Bachata", 215), v("ccccccccccc", "Aventura - El Perdedor (Official Video)", "AventuraVEVO", 233))
    assertEquals("ccccccccccc", elVideo("El Perdedor", "Aventura", 215_200, conLetra)?.id)
    assertEquals("fffffffffff", elVideo("El Perdedor", "Aventura", 215_200, conLetra.take(1))?.id)
    // Lo que salió en vivo el 2026-12-28 para «El Perdedor» de YouTube Music (216 s): el video de verdad
    // gana al de la letra y al en vivo, aunque duren más parecido.
    val deVerdad =
      listOf(
        v("elGZbcpGzdU", "Aventura - El Perdedor", "Aventura", 234),
        v("kQT1dpAIKk8", "Aventura - El Perdedor (Letra)", "Latin Holic", 213),
        v("L6KT2N1sK7w", "Aventura - El Perdedor", "Los King", 216),
        v("hgXuduzaTqk", "Aventura - El Perdedor (Sold Out At Madison Square Garden)", "Aventura", 239),
        v("7d1hKpVM624", "Aventura - El Perdedor", "Music - Topic", 216),
        v("xspKTsvCXRs", "Aventura - El Perdedor (Official Lyric Video)", "Aventura", 216),
      )
    assertEquals("elGZbcpGzdU", elVideo("El Perdedor", "Aventura", 216_000, deVerdad)?.id)
    // Si la canción es en vivo, el en vivo.
    assertEquals("hgXuduzaTqk", elVideo("El Perdedor (Sold Out At Madison Square Garden)", "Aventura", 239_000, deVerdad)?.id)
    // Lo que salió en vivo el 2026-12-28 para «Destino Final» (173 s): el oficial de su canal, con la «l».
    val destino =
      listOf(
        v("pwIu-GSvWro", "Yeison Jimenez, Luis Alfonso l Destino Final (Video Oficial)", "Yeison Jimenez", 178),
        v("KME-QlnhBA0", "DESTINO FINAL (Letra) YEISON JIMENEZ ft LUIS ALFONSO", "SOLO LETRAS", 174),
        v("RWEhJuptap8", "Adiós Yeison Jimenes l Destino Final Video Oficial", "El Rancho", 178),
        v("DRQnZum6yfw", "Yeison Jimenez, Luis Alfonso l Destino Final (Audio Oficial)", "Cantinazo Tv", 173),
        v("cPOkcz_yjSU", "Destino Final - Yeison Jiménez - Luis Alfonso", "El Chupe Musical", 181),
      )
    assertEquals("pwIu-GSvWro", elVideo("Destino Final", "Yeison Jimenez", 173_198, destino)?.id)
    // Si la canción es un remix, su video remix sí sirve.
    assertEquals("ggggggggggg", elVideo("Dile al Amor (Remix)", "Aventura", 230_000, listOf(v("ggggggggggg", "Aventura - Dile al Amor (Remix)", "AventuraVEVO", 231)))?.id)
  }

  @Test
  fun `en el mismo segundo solo si es el mismo audio`() {
    assertEquals(95, segundoDelVideo(95_400, 233_000, 233_000))
    assertEquals(95, segundoDelVideo(95_400, 233_000, 235_500))
    // El video trae intro: desde el principio.
    assertEquals(0, segundoDelVideo(95_400, 215_000, 233_000))
    assertEquals(0, segundoDelVideo(0, 215_000, 215_000))
    assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=95s", enlaceDelVideo("dQw4w9WgXcQ", 95))
    assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", enlaceDelVideo("dQw4w9WgXcQ", 0))
  }

  @Test
  fun `el nombre para buscar el video sale del nombre si no hay artista`() {
    // Las de Snaptube: el artista viene en el nombre.
    assertEquals(DesdeNombre("El Perdedor", "Aventura"), nombreParaVideo("Aventura - El Perdedor (Video Oficial)", null))
    // Con artista, un guion no se toma por artista.
    assertEquals(DesdeNombre("Me Voy - Live", "Aventura"), nombreParaVideo("Me Voy - Live", "Aventura"))
    assertEquals(DesdeNombre("Muy Bandida", "Alzate"), nombreParaVideo("Muy Bandida - ALZATE (Video Oficial)", "Alzate"))
    assertEquals("Aventura El Perdedor", consultaDeVideo(DesdeNombre("El Perdedor", "Aventura")))
    assertEquals("Hermanita", consultaDeVideo(DesdeNombre("Hermanita - Remastered 2019")))
    assertEquals("https://www.youtube.com/results?search_query=Aventura+El+Perd%C3%B3n", busquedaDeVideo("Aventura El Perdón"))
  }

  @Test
  fun `los artistas de un nombre con varios`() {
    assertEquals(listOf("Aventura", "Bad Bunny"), artistasDe("Aventura, Bad Bunny"))
    assertEquals(listOf("Romeo Santos", "Usher"), artistasDe("Romeo Santos ft. Usher"))
    assertEquals(listOf("Wisin", "Yandel"), artistasDe("Wisin & Yandel"))
    assertEquals(listOf("Jorge Celedón", "Jimmy Zambrano"), artistasDe("Jorge Celedón y Jimmy Zambrano"))
    assertEquals(emptyList<String>(), artistasDe(null))
  }

  @Test
  fun `la otra version de una de YouTube`() {
    val tuyas = listOf(Cancion("a", 7, "Snaptube/download", "x.mp3", 1, "Aventura - Hermanita (Video Oficial)", "<unknown>", null, 1, null, 332_000, 1))
    assertEquals("a", otraVersion("Hermanita", artistasDe("Aventura"), 277_000, tuyas)?.id)
    // Sin artista o sin duración no se adivina.
    assertNull(otraVersion("Hermanita", emptyList(), 277_000, tuyas))
    assertNull(otraVersion("Hermanita", listOf("Aventura"), 0, tuyas))
  }

  @Test
  fun `una lista de YouTube compartida`() {
    assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", listaDeYouTube("https://youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI&si=abc"))
    assertEquals("OLAK5uy_kXTxwCrb7pBjK7kGBJlFz6zLzNSt5ZbBY", listaDeYouTube("Mira este álbum: https://music.youtube.com/playlist?list=OLAK5uy_kXTxwCrb7pBjK7kGBJlFz6zLzNSt5ZbBY&si=x"))
    assertTrue(esAlbumDeYouTube("OLAK5uy_kXTxwCrb7pBjK7kGBJlFz6zLzNSt5ZbBY"))
    assertFalse(esAlbumDeYouTube("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"))
    // Un video dentro de una lista es ese video.
    assertNull(listaDeYouTube("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"))
    // Las que solo ve su dueño y lo que no es de YouTube.
    assertNull(listaDeYouTube("https://www.youtube.com/playlist?list=LL"))
    assertNull(listaDeYouTube("https://www.youtube.com/playlist?list=WL"))
    assertNull(listaDeYouTube("https://ejemplo.co/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"))
    assertNull(listaDeYouTube("https://www.youtube.com/@Alzate"))
    assertEquals("https://www.youtube.com/playlist?list=PL1234567890", enlaceDeLista("PL1234567890"))
    // El nombre sin lo que pone YouTube adelante, y el artista del álbum, el que más canta.
    assertEquals("The Last", nombreDeLista("Album – The Last"))
    assertEquals("Grandes Éxitos", nombreDeLista("Álbum - Grandes Éxitos"))
    assertEquals("Albumes de mi vida", nombreDeLista("Albumes de mi vida"))
    assertEquals("Aventura", artistaDeLasCanciones(listOf("Aventura", "Aventura, Bad Bunny", "Aventura", null)))
    assertNull(artistaDeLasCanciones(listOf(null, " ")))
  }
}
