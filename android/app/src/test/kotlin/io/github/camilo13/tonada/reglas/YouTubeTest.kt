package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeTest {
  @Test
  fun `el titulo para mostrar de un video de una mezcla`() {
    // Títulos de la mezcla de Yeison Jimenez que se vio en el TECNO.
    assertEquals("Así Soy Yo", tituloParaMostrar("Así Soy Yo - Yeison Jiménez - (Video Lyric)", "Yeison Jimenez"))
    assertEquals("Para Qué, Para Qué", tituloParaMostrar("Para Qué, Para Qué - Yeison Jiménez - (Video Lyric)", "Yeison Jimenez"))
    assertEquals("La Última Farra", tituloParaMostrar("La Última Farra - Yeison Jiménez - Video Oficial", "Yeison Jimenez"))
    assertEquals("Ni Tengo Ni Necesito", tituloParaMostrar("Yeison Jimenez - Ni Tengo Ni Necesito (Video Oficial)", "Yeison Jimenez"))
    assertEquals("Llorando se fue", tituloParaMostrar("Los Kjarkas - Llorando se fue", "Los Kjarkas Oficial"))
    // Lo que ya viene limpio, o cuando ningún lado es el canal, se deja.
    assertEquals("Una Copa Más", tituloParaMostrar("Una Copa Más", "Yeison Jimenez"))
    assertEquals("Diomedes Díaz - Una Chica Bien", tituloParaMostrar("Diomedes Díaz - Una Chica Bien", "Sony Music Colombia"))
    assertEquals("Ay Amor", tituloParaMostrar("Ay Amor (Audio Oficial)", null))
    assertEquals("(Video Oficial)", tituloParaMostrar("(Video Oficial)", "Alzate"))
  }

  @Test
  fun `saca el id de los enlaces que manda la app de YouTube y los navegadores`() {
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://youtu.be/dQw4w9WgXcQ?si=Ab12Cd34Ef56Gh78"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("Muy Bandida - ALZATE (Video Oficial) https://youtu.be/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ&t=42s"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=xyz"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://youtube.com/shorts/dQw4w9WgXcQ?si=abc"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://www.youtube.com/live/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", idDeVideo("mira esto: www.youtube.com/watch?v=dQw4w9WgXcQ"))
    assertEquals("a_B-c1D2e3F", idDeVideo("HTTPS://YOUTU.BE/a_B-c1D2e3F"))
  }

  @Test
  fun `lo que no es un video no da id`() {
    assertNull(idDeVideo(null))
    assertNull(idDeVideo(""))
    assertNull(idDeVideo("Hola, ¿cómo vas?"))
    assertNull(idDeVideo("https://www.youtube.com/playlist?list=PL1234567890"))
    assertNull(idDeVideo("https://www.youtube.com/@Alzate"))
    assertNull(idDeVideo("https://www.youtube.com/watch?v=corto"))
    assertNull(idDeVideo("https://vimeo.com/123456789"))
    assertNull(idDeVideo("https://youtube.com.ejemplo.co/watch?v=dQw4w9WgXcQ"))
    assertNull(idDeVideo("https://noyoutube.com/watch?v=dQw4w9WgXcQ"))
  }

  @Test
  fun `el artista es el lado del titulo que se parece al canal`() {
    assertEquals(DesdeNombre("Muy Bandida", "Alzate"), nombreDeVideo("Muy Bandida - ALZATE (Video Oficial)", "Alzate"))
    assertEquals(DesdeNombre("Llorando se fue", "Los Kjarkas"), nombreDeVideo("Los Kjarkas - Llorando se fue", "Los Kjarkas Oficial"))
    assertEquals(DesdeNombre("Qué Gano Olvidándote", "Reik"), nombreDeVideo("Reik - Qué Gano Olvidándote (Official Video)", "ReikVEVO"))
  }

  @Test
  fun `sin parecido el artista es el de la izquierda y sin guion es el canal`() {
    assertEquals(DesdeNombre("Una Chica Bien", "Diomedes Díaz"), nombreDeVideo("Diomedes Díaz - Una Chica Bien", "Sony Music Colombia"))
    assertEquals(DesdeNombre("Serpiente", "Armonía 10"), nombreDeVideo("Serpiente [Video Oficial]", "Armonía 10 - Topic"))
    assertEquals(DesdeNombre("Me at the zoo", "jawed"), nombreDeVideo("Me at the zoo", "jawed"))
    assertEquals(DesdeNombre("Sin canal", null), nombreDeVideo("Sin canal", null))
  }

  @Test
  fun `quita los adornos del titulo`() {
    assertEquals("Tu Inocencia", nombreDeVideo("Sebastián Yatra - Tu Inocencia | Video Oficial", "Sebastián Yatra").titulo)
    assertEquals("La Bicicleta", nombreDeVideo("Carlos Vives - \"La Bicicleta\" (Lyric Video) [4K]", "Carlos Vives").titulo)
    assertEquals("Canción", nombreDeVideo("Canción (Audio Oficial)", "Alguien").titulo)
    // La «l» y la «|» como raya entre el artista y la canción (el canal de Yeison Jiménez lo hace así).
    assertEquals(DesdeNombre("Destino Final", "Yeison Jimenez, Luis Alfonso"), nombreDeVideo("Yeison Jimenez, Luis Alfonso l Destino Final (Video Oficial)", "Yeison Jimenez"))
    assertEquals(DesdeNombre("Que Tonto Soy", "Yeison Jimenez, Sebastian Ayala"), nombreDeVideo("Yeison Jimenez, Sebastian Ayala l Que Tonto Soy", "Yeison Jimenez"))
    assertEquals(DesdeNombre("Celos", "Los Fantasmas del Caribe"), nombreDeVideo("Los Fantasmas del Caribe | Celos", "Los Fantasmas del Caribe"))
    // Una «L» mayúscula no parte nada.
    assertEquals("Vitamina L Para Ti", nombreDeVideo("Vitamina L Para Ti", "Alguien").titulo)
    assertEquals("Canción En Vivo", nombreDeVideo("Canción En Vivo", "Alguien").titulo)
    // Si solo había adornos, queda el título del video tal cual.
    assertEquals("(Video Oficial)", nombreDeVideo("(Video Oficial)", "Alguien").titulo)
  }

  @Test
  fun `los avisos dicen que esta pasando`() {
    assertEquals("Buscando el video en YouTube…", textoBajando(null, null))
    assertEquals("Bajando «Muy Bandida»…", textoBajando("Muy Bandida", null))
    assertEquals("Bajando «Muy Bandida»… 62 %", textoBajando("Muy Bandida", 62))
    assertEquals(62, porcentaje(620, 1000))
    assertEquals(100, porcentaje(1200, 1000))
    assertNull(porcentaje(10, null))
    assertNull(porcentaje(10, 0))
  }
}
