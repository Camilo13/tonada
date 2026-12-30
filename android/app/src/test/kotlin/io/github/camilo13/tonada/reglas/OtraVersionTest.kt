package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtraVersionTest {
  private fun tuya(id: String, titulo: String, artista: String, ms: Long) =
    Cancion(id, 7, "Snaptube/download", "$titulo.mp3", 5_000_000, titulo, artista, null, 1, null, ms, 1_000)

  @Test
  fun `la otra version es la tuya que se llama igual y es del mismo artista`() {
    // Como en el TECNO: las de Snaptube son del video y duran más que en Spotify.
    val perdedor = CancionDeSpotify("1".repeat(22), "El Perdedor", listOf("Aventura"), 215_200)
    val boda = CancionDeSpotify("2".repeat(22), "La Boda", listOf("Aventura"), 289_800)
    val tuyas = listOf(
      tuya("a", "El Perdedor", "Aventura", 233_100),
      tuya("b", "Aventura - La Boda", "<unknown>", 321_200),
      tuya("c", "El Perdedor", "Otro Grupo", 215_000),
      tuya("d", "Mix: El Perdedor - La Boda - Obsesion", "Aventura", 1_400_000),
    )
    assertEquals("a", otraVersion(perdedor, tuyas)?.id)
    // Sin artista en el archivo, el artista en el título también sirve.
    assertEquals("b", otraVersion(boda, tuyas)?.id)
    // De otro artista, o un mix de veinte minutos, no.
    assertNull(otraVersion(perdedor, listOf(tuyas[2], tuyas[3])))
    // Con dos, la que dura más parecido; las que no están en el celular no cuentan.
    assertEquals("e", otraVersion(perdedor, tuyas + tuya("e", "El Perdedor", "Aventura", 220_000))?.id)
    assertEquals("a", otraVersion(perdedor, tuyas + tuya("f", "El Perdedor", "Aventura", 216_000).copy(disponible = false))?.id)
    // Un remaster de Spotify encuentra la tuya, que no lo dice.
    assertEquals("a", otraVersion(perdedor.copy(titulo = "El Perdedor - Remastered 2019"), tuyas)?.id)
    // Un artista corto va por palabra entera: «Liz» no es «Lizandro Meza»; uno largo puede ir pegado.
    val ayAmor = CancionDeSpotify("3".repeat(22), "Ay Amor", listOf("Liz"), 230_000)
    assertNull(otraVersion(ayAmor, listOf(tuya("g", "Ay Amor", "Lizandro Meza", 242_000), tuya("h", "Ay Amor", "Los Melódicos", 243_800))))
    assertEquals("i", otraVersion(ayAmor, listOf(tuya("i", "Ay Amor", "Liz", 242_300)))?.id)
    assertEquals("j", otraVersion(perdedor, listOf(tuya("j", "El Perdedor (Video Oficial)", "AventuraVEVO", 240_000)))?.id)
  }
}
