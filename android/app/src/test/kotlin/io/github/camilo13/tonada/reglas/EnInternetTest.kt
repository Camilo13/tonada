package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.youtube.Motivo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnInternetTest {
  @Test
  fun `se busca en internet desde dos letras`() {
    assertFalse(debeBuscarEnInternet(""))
    assertFalse(debeBuscarEnInternet(" c "))
    assertTrue(debeBuscarEnInternet("ca"))
    assertTrue(debeBuscarEnInternet("  fantasmas del caribe "))
  }

  @Test
  fun `el artista sale sin el Topic de los canales automaticos`() {
    assertEquals("Los Fantasmas del Caribe", artistaDeCanal("Los Fantasmas del Caribe - Topic"))
    assertEquals("Los Fantasmas del Caribe", artistaDeCanal("  Los Fantasmas del Caribe "))
    assertEquals("KAROL G, Judeline", artistaDeCanal("KAROL G, Judeline"))
    // «Topic» dentro del nombre no se toca.
    assertEquals("Topic Band", artistaDeCanal("Topic Band"))
    assertNull(artistaDeCanal("   "))
    assertNull(artistaDeCanal(null))
  }

  @Test
  fun `las caratulas de YouTube Music se piden de 240`() {
    assertEquals(
      "https://lh3.googleusercontent.com/abc=w240-h240-l90-rj",
      imagenMediana("https://lh3.googleusercontent.com/abc=w120-h120-l90-rj"),
    )
    assertEquals("https://i.ytimg.com/vi/abc/hqdefault.jpg", imagenMediana("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
  }

  @Test
  fun `en el reproductor grande la caratula se pide de 544`() {
    assertEquals(
      "https://yt3.googleusercontent.com/abc=w544-h544-l90-rj",
      imagenGrande("https://yt3.googleusercontent.com/abc=w240-h240-l90-rj"),
    )
    assertEquals("https://i.ytimg.com/vi/abc/hqdefault.jpg", imagenGrande("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
  }

  @Test
  fun `lo que pasa ahora gana sobre lo que ya habia`() {
    val nada = emptySet<String>()
    assertEquals(EstadoEnInternet.PARA_GUARDAR, estadoEnInternet("a", false, nada, null, nada))
    assertEquals(EstadoEnInternet.YA_LA_TIENES, estadoEnInternet("a", true, nada, null, nada))
    assertEquals(EstadoEnInternet.EN_FILA, estadoEnInternet("a", false, nada, "b", setOf("a", "b")))
    assertEquals(EstadoEnInternet.BAJANDO, estadoEnInternet("a", false, nada, "a", setOf("a")))
    // Recién guardada: también ya está en el celular, pero se dice «Guardada».
    assertEquals(EstadoEnInternet.GUARDADA, estadoEnInternet("a", true, setOf("a"), null, nada))
    // «Bajarla igual» de una que ya tenía: se ve que está bajando.
    assertEquals(EstadoEnInternet.BAJANDO, estadoEnInternet("a", true, nada, "a", setOf("a")))
  }

  @Test
  fun `la tarjeta dice cual sigue`() {
    assertNull(textoDespues(emptyList()))
    assertEquals("Después: «Por una Lágrima»", textoDespues(listOf("Por una Lágrima")))
    assertEquals("Después: «Por una Lágrima» y 2 más", textoDespues(listOf("Por una Lágrima", "Carmín", "Ay Amor")))
  }

  @Test
  fun `la fila se guarda y se lee igual`() {
    val fila = listOf(EnFila("jNQXAC9IVRw", "Me at the zoo"), EnFila("dQw4w9WgXcQ", "Never\tGonna\nGive"))
    val leida = filaDeTexto(filaComoTexto(fila))
    assertEquals(listOf(EnFila("jNQXAC9IVRw", "Me at the zoo"), EnFila("dQw4w9WgXcQ", "Never Gonna Give")), leida)
    assertEquals(emptyList<EnFila>(), filaDeTexto(null))
    assertEquals(emptyList<EnFila>(), filaDeTexto(""))
    // Ids raros, líneas sin nombre y repetidas no pasan.
    assertEquals(listOf(EnFila("jNQXAC9IVRw", "a")), filaDeTexto("corto\tx\njNQXAC9IVRw\ta\njNQXAC9IVRw\tb\ndQw4w9WgXcQ\t  "))
  }

  @Test
  fun `solo se bajan imagenes de YouTube por https`() {
    assertTrue(esImagenDeYouTube("https://yt3.googleusercontent.com/abc=w240-h240-l90-rj"))
    assertTrue(esImagenDeYouTube("https://lh3.googleusercontent.com/abc"))
    assertTrue(esImagenDeYouTube("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
    assertTrue(esImagenDeYouTube("https://yt3.ggpht.com/abc"))
    assertFalse(esImagenDeYouTube("http://i.ytimg.com/vi/abc/hqdefault.jpg"))
    assertFalse(esImagenDeYouTube("https://ytimg.com.otro.co/x.jpg"))
    assertFalse(esImagenDeYouTube("https://noytimg.com/x.jpg"))
    assertFalse(esImagenDeYouTube("no es un enlace"))
  }

  @Test
  fun `cada falla tiene su texto`() {
    assertEquals("No se pudo buscar en internet. Revisa la conexión.", textoNoSeBusco(Motivo.SIN_INTERNET))
    assertEquals(YOUTUBE_PIDE_COMPROBAR, textoNoSeBusco(Motivo.ROBOT))
    assertTrue(textoNoSeBusco(Motivo.CAMBIO).startsWith("YouTube cambió algo"))
    assertEquals("No salió nada en internet para «zzz».", textoNadaEnInternet(" zzz "))
  }
}
