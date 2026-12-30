package io.github.camilo13.tonada.reglas

import kotlin.test.assertEquals
import kotlin.test.Test

/**
 * Valores «dorados»: salieron de correr las funciones de la versión web de Tonada (hasta la 1.5)
 * con Node. Si alguno cambia, cambia lo que ya conoce quien usa Tonada (los colores, el orden).
 */
class TextoTest {
  @Test
  fun `el color de cada caratula es el de siempre`() {
    val esperados =
      mapOf(
        "" to 7,
        "Los Kjarkas" to 126,
        "T'una Papita" to 65,
        "Maná" to 126,
        "Exiliados En La Bahía" to 204,
        "Ñandutí 🎵" to 286,
        "canción" to 130,
      )
    for ((texto, valor) in esperados) assertEquals(valor, tono(texto), texto)
  }

  @Test
  fun `plurales con punto de miles`() {
    assertEquals("1 canción", plural(1, "canción", "canciones"))
    assertEquals("360 canciones", plural(360, "canción", "canciones"))
    assertEquals("12.345 canciones", plural(12345, "canción", "canciones"))
  }

  @Test
  fun tiempos() {
    assertEquals("0:00", formatoTiempo(0))
    assertEquals("0:07", formatoTiempo(7_000))
    assertEquals("3:07", formatoTiempo(187_000))
    assertEquals("1:02:03", formatoTiempo(3_723_000))
    assertEquals("0 min", formatoDuracionLarga(0))
    assertEquals("48 min", formatoDuracionLarga(2_900_000))
    assertEquals("1 h", formatoDuracionLarga(3_600_000))
    assertEquals("1 h 15 min", formatoDuracionLarga(4_500_000))
    assertEquals("2 h", formatoDuracionLarga(7_170_000))
  }

  @Test
  fun tamanos() {
    assertEquals("0 MB", formatoTamano(0))
    assertEquals("850 KB", formatoTamano(870_400))
    assertEquals("4,2 MB", formatoTamano(4_404_019))
    assertEquals("1,6 GB", formatoTamano(1_717_986_918))
  }

  @Test
  fun `buscar sin tildes ni mayusculas`() {
    assertEquals("cancion", normalizar("  Canción "))
    assertEquals("nandu", normalizar("ÑANDÚ"))
    assertEquals("pinguino", normalizar("Pingüino"))
    assertEquals("", normalizar(null))
  }

  @Test
  fun `el orden es el del espanol con numeros como numeros`() {
    val titulos = listOf("beso", "Ábrete", "arena", "Zamba", "árbol", "Ñapa", "nube", "Canción 10", "Canción 2", "2 de mayo", "10 años", "#1 éxito")
    assertEquals(
      listOf("#1 éxito", "2 de mayo", "10 años", "Ábrete", "árbol", "arena", "beso", "Canción 2", "Canción 10", "nube", "Ñapa", "Zamba"),
      titulos.sortedWith(::compararEspanol),
    )
  }

  @Test
  fun `el titulo y el artista salen del nombre del archivo`() {
    assertEquals(
      DesdeNombre("Llorando se fue", "Los Kjarkas"),
      desdeNombre("03 - Los Kjarkas – Llorando se fue (Video Oficial).mp3"),
    )
    assertEquals(DesdeNombre("Mi cancion favorita"), desdeNombre("Mi_cancion_favorita.m4a"))
    assertEquals(DesdeNombre("Tu Serenata", "Diomedes Díaz"), desdeNombre("Diomedes Díaz - Tu Serenata [Audio].mp3"))
    assertEquals(DesdeNombre("Sin artista"), desdeNombre("12. Sin artista.opus"))
  }

  @Test
  fun `letras del abecedario`() {
    assertEquals("A", letraDe("Ábrete"))
    assertEquals("Ñ", letraDe("ñapa"))
    assertEquals("#", letraDe("2 de mayo"))
    assertEquals("#", letraDe("¡Ay!"))
    assertEquals("#", letraDe(""))
  }

  @Test
  fun `cuenta como escuchada a los 30 s o a la mitad`() {
    assertEquals(30_000, umbralDeEscucha(240_000))
    assertEquals(20_000, umbralDeEscucha(40_000))
    assertEquals(30_000, umbralDeEscucha(0))
  }

  @Test
  fun `arregla los nombres danados por la codificacion`() {
    assertEquals("Tiempo Pa’ Matar", repararTexto("Tiempo Paâ€™ Matar"))
    assertEquals("Canción", repararTexto("CanciÃ³n"))
    assertEquals("Ñandú", repararTexto("Ã‘andÃº"))
    // Lo que está bien no se toca, aunque tenga tildes, eñes o signos.
    assertEquals("Canción", repararTexto("Canción"))
    assertEquals("Â¿Qué?", repararTexto("Â¿Qué?")) // no se puede arreglar del todo: queda igual
    assertEquals("DJ CRISTIAN 🔥 PLUS", repararTexto("DJ CRISTIAN 🔥 PLUS"))
  }

  @Test
  fun `los tamanos redondean y llevan punto en los miles`() {
    assertEquals("1 MB", formatoTamano(1_048_576))
    assertEquals("1.023,5 KB", formatoTamano(1_048_064))
    assertEquals("0,5 KB", formatoTamano(512))
  }
}
