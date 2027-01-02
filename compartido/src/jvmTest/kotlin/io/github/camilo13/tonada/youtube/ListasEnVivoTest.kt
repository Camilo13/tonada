package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EnYouTube
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.FuentesDeYouTube
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.IdsDeYouTube
import io.github.camilo13.tonada.inicio.Recomendador
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.inicio.comoJson
import io.github.camilo13.tonada.inicio.oyentes
import io.github.camilo13.tonada.inicio.paraTiDeJson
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

  @Test
  fun `las mezclas del Inicio y Explorar`() = runBlocking {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val buscador = BuscadorEnLinea().conEspera()
    val descubrir = Descubrir()
    val ids = mutableMapOf<String, EnYouTube>()
    val tabla =
      object : IdsDeYouTube {
        override suspend fun de(cancionId: String) = ids[cancionId]

        override suspend fun guardar(e: EnYouTube) {
          ids[e.cancionId] = e
        }
      }
    val mia = Cancion("1", 1, "Music", "1.mp3", 5_000_000, "Llorando se fue", "Los Kjarkas", null, 1, null, 232_000, 1_000)
    // La que falle se salta sin decir nada: aquí se cuenta.
    val contado =
      object : Descubridor by descubrir {
        override suspend fun mezcla(video: String) = runCatching { descubrir.mezcla(video) }.also { r -> println("Mezcla de $video: ${r.map { it.size }}") }.getOrThrow()
      }
    val p = Recomendador(FuentesDeYouTube(buscador, contado), tabla).traer(Tuyas(listOf(mia), emptyList(), emptyList()))
    println("Para ti: mezclas ${p.mezclas.map { "${it.nombre}, ${it.canciones.size}" }}; no tienes ${p.noTienes.size}; parecidos ${p.parecidos.map { it.artista.nombre }}; faltan ${p.faltan.size}")
    assertTrue(p.mezclas.isNotEmpty() && p.noTienes.isNotEmpty() && p.parecidos.isNotEmpty())
    assertEquals(p, paraTiDeJson(p.comoJson()))
    val explorar = Explorar(buscador, descubrir, enPausa = { false })
    val cumbia = explorar.rincon(GENEROS.first())
    println("Cumbia: ${cumbia.canciones.size} canciones, ${cumbia.listas.size} listas, ${cumbia.artistas.take(4)}")
    assertTrue(cumbia.canciones.isNotEmpty() && cumbia.listas.isNotEmpty())
    val a = explorar.artista("Los Kjarkas")
    println("${a.artista?.nombre}: ${a.artista?.oyentes?.let(::oyentes)}, ${a.albumes.size} álbumes, parecidos ${a.parecidos.map { it.nombre }}")
    assertTrue(a.albumes.isNotEmpty() && a.parecidos.isNotEmpty())
  }
}
