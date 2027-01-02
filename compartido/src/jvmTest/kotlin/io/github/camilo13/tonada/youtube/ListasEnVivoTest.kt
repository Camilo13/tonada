package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.listaDeYouTube
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Las listas compartidas, con YouTube de verdad: solo con TONADA_EN_VIVO=1. Son búsquedas y
 * fichas, ninguna lectura de canción (no cuentan para el robot).
 */
class ListasEnVivoTest {
  @Test
  fun `un album compartido se lee con su nombre`() = runBlocking {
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
