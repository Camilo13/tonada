package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.EnInternet
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParaTiTest {
  private fun cancion(id: String, titulo: String, artista: String, ms: Long = 200_000) =
    Cancion(id, 7, "Snaptube/download", "$titulo.mp3", 5_000_000, titulo, artista, null, 1, null, ms, 1_000)

  private fun yt(id: String, titulo: String, artista: String?, ms: Long = 200_000) = EnInternet(id, titulo, artista, ms, null)

  private fun artista(nombre: String) = ArtistaEnInternet(nombre, "https://music.youtube.com/channel/$nombre", null, null)

  @Test
  fun `las semillas son de artistas distintos y en el orden del plan`() {
    val mas = listOf(cancion("1", "Celos", "Los Fantasmas del Caribe"), cancion("2", "Carmín", "Los Fantasmas del Caribe"), cancion("3", "Dos Amores", "Jhonny Rivera"))
    val favoritas = listOf(cancion("4", "Bonita", "Diomedes Díaz"), cancion("1", "Celos", "Los Fantasmas del Caribe"))
    val nuevas = listOf(cancion("5", "Muchachita", "Cumbia Brava"))
    val s = semillas(mas, favoritas, nuevas)
    assertEquals(listOf("1", "3", "4", "5"), s.map { it.cancion.id })
    assertEquals(listOf(PorQue.MAS_ESCUCHADA, PorQue.MAS_ESCUCHADA, PorQue.FAVORITA, PorQue.NUEVA), s.map { it.porQue })
    assertEquals("Lo que agregaste", nombreDeMezcla(s.last()))
    assertEquals("Los Fantasmas del Caribe", nombreDeMezcla(s.first()))
    assertEquals("Hecha con «Celos», la que más escuchas", origenDeMezcla(s.first()))
  }

  @Test
  fun `si hay poca musica escuchada se completa con mas de las mismas`() {
    val mas = (1..8).map { cancion("$it", "Canción $it", "Artista $it") }
    assertEquals(MEZCLAS, semillas(mas, emptyList(), emptyList()).size)
    assertTrue(semillas(emptyList(), emptyList(), emptyList()).isEmpty())
    // Sin nada escuchado ni ♥: solo una se llama «Lo que agregaste»; las demás, por su artista.
    val solo = semillas(emptyList(), emptyList(), mas)
    assertEquals(MEZCLAS, solo.size)
    assertEquals(listOf("Lo que agregaste") + (2..MEZCLAS).map { "Artista $it" }, solo.map(::nombreDeMezcla))
    assertEquals("Hecha con «Canción 2», de tu música", origenDeMezcla(solo[1]))
  }

  @Test
  fun `con quien nombra a otros dos artistas`() {
    val m = listOf(yt("a", "Celos", "Los Fantasmas del Caribe"), yt("b", "Nuestro Amor Será", "Rhapsodia"), yt("c", "Ay Amor", "Los Melódicos"), yt("d", "Separados", "Los Hijos de Puerto Rico"))
    assertEquals("Con Rhapsodia, Los Melódicos y más", conQuien(m, "Los Fantasmas del Caribe"))
    assertEquals("Con Rhapsodia y Los Melódicos", conQuien(m.take(3), "Los Fantasmas del Caribe"))
    assertNull(conQuien(m.take(1), "Los Fantasmas del Caribe"))
  }

  @Test
  fun `encuentra tu cancion en lo que trae youtube music`() {
    val c = cancion("1", "Celos", "Los Fantasmas del Caribe", 229_000)
    val r = listOf(yt("x", "La Copa del Amor", "Los Fantasmas del Caribe", 229_000), yt("y", "Celos", "Los Fantasmas del Caribe", 230_500))
    assertEquals("y", esLaTuya(c, r)?.id)
    // Dura muy distinto: es otra versión.
    assertNull(esLaTuya(c, listOf(yt("z", "Celos", "Los Fantasmas del Caribe", 260_000))))
    // Otra grabación del mismo artista que dura casi lo mismo sirve para la mezcla; de otro artista, no.
    assertEquals("w", esLaTuya(c, listOf(yt("v", "Celos", "Otro Grupo", 236_000), yt("w", "Celos (En Vivo)", "Los Fantasmas del Caribe", 236_000)))?.id)
    assertEquals("Los Fantasmas del Caribe Celos", consultaDe(c))
  }

  @Test
  fun `no tienes quita las tuyas, no repite y toma de cada mezcla por turno`() {
    val tuyas = listOf(cancion("1", "Celos", "Los Fantasmas del Caribe", 229_000))
    val a = listOf(yt("a1", "Celos", "Los Fantasmas del Caribe", 229_000), yt("a2", "Ay Amor", "Los Melódicos"), yt("a3", "Separados", "Los Hijos"))
    val b = listOf(yt("b1", "Dos Amores", "Jhonny Rivera"), yt("a2", "Ay Amor", "Los Melódicos"), yt("b3", "Soy Soltero", "Jhonny Rivera"))
    val n = noTienes(tuyas, listOf(a, b))
    assertEquals(listOf("a2", "b1", "a3", "b3"), n.map { it.id })
    assertEquals(2, noTienes(tuyas, listOf(a, b), cuantas = 2).size)
  }

  @Test
  fun `parecidos sin los que ya tienes y uno de cada busqueda`() {
    val jr = listOf(artista("Jhonny Rivera"), artista("Giovanny Ayala"), artista("Alzate"), artista("Yeison Jimenez"))
    val ff = listOf(artista("Los Fantasmas del Caribe"), artista("Rhapsodia"), artista("Alzate"))
    val p = parecidos(listOf("Jhonny Rivera", "Los Fantasmas del Caribe", "Yeison Jiménez"), listOf("Jhonny Rivera" to jr, "Los Fantasmas del Caribe" to ff))
    assertEquals(listOf("Giovanny Ayala", "Rhapsodia", "Alzate"), p.map { it.artista.nombre })
    assertEquals(listOf("Jhonny Rivera", "Los Fantasmas del Caribe", "Jhonny Rivera"), p.map { it.como })
  }

  @Test
  fun `parecidos sin los que solo llevan el nombre del artista`() {
    // Lo que trajo YouTube Music en el TECNO al buscar «Aventura».
    val av = listOf("Anthony Santos", "Don Omar", "Alexis y su Agrupación Aventura", "Los Chicos Aventura", "Hora de Aventura Latino", "Iván Aventura", "Grupo Aventura").map(::artista)
    assertEquals(listOf("Anthony Santos", "Don Omar"), parecidos(listOf("Aventura"), listOf("Aventura" to av)).map { it.artista.nombre })
    assertFalse(soloElNombre("Maná", "Romana"))
    assertFalse(soloElNombre("Aventura", "Aventura"))
    assertTrue(soloElNombre("Jhonny Rivera", "Jhonny Rivera y su Grupo"))
    assertFalse(soloElNombre("Grupo 5", "Grupo Niche"))
  }

  @Test
  fun `te faltan cuenta solo las del artista que no tienes`() {
    val tuyas = listOf(cancion("1", "Dos Amores", "Jhonny Rivera"))
    val r = listOf(yt("a", "Dos Amores", "Jhonny Rivera"), yt("b", "Soy Soltero", "Jhonny Rivera"), yt("c", "Mi Venganza", "Alzate, Jhonny Rivera"), yt("d", "Otra", "Giovanny Ayala"))
    assertEquals(listOf("b", "c"), faltanDe("Jhonny Rivera", r, tuyas).map { it.id })
    assertTrue(esDe(yt("e", "X", "Jhonny Rivera & Alzate"), "jhonny rivera"))
    assertFalse(esDe(yt("e", "X", "Jhonny Riveras"), "Jhonny Rivera"))
  }

  @Test
  fun `sorprendeme da algo distinto cinco veces seguidas`() {
    val opciones = opcionesDeSorpresa(listOf("Jhonny Rivera", "jhonny rivera", "Alzate"))
    assertEquals(GENEROS.size + MOMENTOS.size + 2, opciones.size)
    val azar = Random(13)
    var antes = emptyList<String>()
    val salieron = (1..RECUERDA_SORPRESAS).map {
      val r = sorpresa(opciones, antes, azar)
      antes = recordarSorpresa(antes, r.nombre)
      r.nombre
    }
    assertEquals(RECUERDA_SORPRESAS, salieron.toSet().size)
    // Con todo ya visto, igual sale algo.
    val pocas = listOf(Rincon("Cumbia", "cumbia"))
    assertEquals("Cumbia", sorpresa(pocas, listOf("Cumbia"), azar).nombre)
  }

  @Test
  fun `se renueva solo con wifi y cada doce horas`() {
    val h = 60 * 60 * 1000L
    assertTrue(debeRenovar(null, 100 * h, conWifi = true))
    assertFalse(debeRenovar(null, 100 * h, conWifi = false))
    assertFalse(debeRenovar(95 * h, 100 * h, conWifi = true))
    assertTrue(debeRenovar(88 * h, 100 * h, conWifi = true))
    // La hora del celular se atrasó: mejor renovar que quedarse con lo viejo para siempre.
    assertTrue(debeRenovar(120 * h, 100 * h, conWifi = true))
    assertTrue(puedeRenovarAMano(hayInternet = true, conDatos = false, permitidoConDatos = false))
    assertFalse(puedeRenovarAMano(hayInternet = true, conDatos = true, permitidoConDatos = false))
    assertTrue(puedeRenovarAMano(hayInternet = true, conDatos = true, permitidoConDatos = true))
    assertFalse(puedeRenovarAMano(hayInternet = false, conDatos = false, permitidoConDatos = true))
  }

  @Test
  fun `suscriptores y cuantas de cuantos`() {
    assertEquals("7,8 M de suscriptores", suscriptores(7_760_000))
    assertEquals("14 M de suscriptores", suscriptores(14_000_000))
    assertEquals("447 mil suscriptores", suscriptores(447_000))
    assertEquals("950 suscriptores", suscriptores(950))
    val m = listOf(yt("a", "A", "Rhapsodia"), yt("b", "B", "rhapsodia"), yt("c", "C", "Los Melódicos"), yt("d", "D", null))
    assertEquals("4 canciones de 2 artistas", cuantasDeCuantos(m))
    assertEquals("1 canción", cuantasDeCuantos(m.take(1)))
    assertEquals("Mezcla de lo que agregaste", tituloDeMezcla(Mezcla("Lo que agregaste", "", "v", null, emptyList())))
    assertEquals("Mezcla de Rhapsodia", tituloDeMezcla(Mezcla("Rhapsodia", "", "v", null, emptyList())))
  }
}
