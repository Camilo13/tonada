package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.consultaDeVideo
import io.github.camilo13.tonada.reglas.elVideo
import io.github.camilo13.tonada.reglas.listaDeYouTube
import io.github.camilo13.tonada.reglas.nombreParaVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * «Ver el video» y las listas compartidas, con YouTube de verdad: solo con TONADA_EN_VIVO=1. Son
 * búsquedas y fichas, ninguna lectura de canción (no cuentan para el robot).
 */
class VideoYListasEnVivoTest {
  @Test
  fun `de una cancion de YouTube Music sale su video oficial`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val conexion = ConexionHttp()
    val cancion = BuscadorEnLinea(conexion).buscar("Aventura El Perdedor").canciones.first()
    println("En YouTube Music: ${cancion.titulo} · ${cancion.artista} · ${cancion.duracionMs} ms · ${cancion.id}")
    val videos = VideoDeLaCancion(conexion)
    // Las canciones de YouTube Music son del canal «Topic»: solo el audio.
    assertEquals(true, videos.soloTieneAudio(cancion.id))
    val nombre = nombreParaVideo(cancion.titulo, cancion.artista)
    val encontrados = videos.buscar(consultaDeVideo(nombre))
    encontrados.take(8).forEach { println("  ${it.id} · ${it.titulo} · ${it.canal} · ${it.duracionMs / 1000} s") }
    val v = elVideo(nombre.titulo, nombre.artista, cancion.duracionMs, encontrados)
    println("Elegido: $v")
    assertNotNull(v)
    assertNotEquals(cancion.id, v!!.id)
    assertEquals(false, videos.soloTieneAudio(v.id))
  }

  @Test
  fun `un album compartido se lee con su nombre`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val descubrir = Descubrir()
    val album = descubrir.albumes("Aventura The Last").first()
    val id = listaDeYouTube(album.url)
    println("Álbum: ${album.nombre} · ${album.de} · ${album.url} → $id")
    assertNotNull(id)
    val l = descubrir.listaCompartida("https://www.youtube.com/playlist?list=$id")
    println("Compartida: «${l.nombre}» de ${l.de}: ${l.canciones.size} canciones; ${l.canciones.take(3).map { it.titulo }}")
    assertEquals("The Last", l.nombre)
    assertEquals("Aventura", l.de)
    assertTrue(l.canciones.size >= 5)
  }
}
