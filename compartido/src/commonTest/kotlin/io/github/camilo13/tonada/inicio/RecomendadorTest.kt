package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EnYouTube
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class RecomendadorTest {
  private fun cancion(id: String, titulo: String, artista: String, veces: Int = 0, ms: Long = 200_000) =
    Cancion(id, id.hashCode().toLong(), "Music", "$titulo.mp3", 5_000_000, titulo, artista, null, 1, null, ms, 1_000, reproducciones = veces, ultimaVez = veces.toLong())

  private class Tabla : IdsDeYouTube {
    val filas = mutableMapOf<String, EnYouTube>()

    override suspend fun de(cancionId: String) = filas[cancionId]

    override suspend fun guardar(e: EnYouTube) {
      filas[e.cancionId] = e
    }
  }

  private class Falsas(val falla: Motivo? = null) : Fuentes {
    val pedidos = mutableListOf<String>()

    private fun pedido(p: String) {
      pedidos += p
      if (falla != null && pedidos.size == 2) throw NoSePudo(falla)
    }

    override suspend fun canciones(texto: String): List<EnInternet> {
      pedido("canciones:$texto")
      return when (texto) {
        "Los Fantasmas del Caribe Celos" -> listOf(yt("celos", "Celos", "Los Fantasmas del Caribe"))
        "Jhonny Rivera Dos Amores" -> listOf(yt("otra", "Otra cosa", "Jhonny Rivera"))
        "Jhonny Rivera" -> listOf(yt("da", "Dos Amores", "Jhonny Rivera"), yt("s1", "Soy Soltero", "Jhonny Rivera"), yt("s2", "El Intenso", "Jhonny Rivera"), yt("s3", "Mi Vecina", "Jhonny Rivera"))
        else -> emptyList()
      }
    }

    override suspend fun mezcla(video: String): List<EnInternet> {
      pedido("mezcla:$video")
      return listOf(yt(video, "Celos", "Los Fantasmas del Caribe")) + (1..9).map { yt("m$it", "Tema $it", "Artista $it") }
    }

    override suspend fun artistas(texto: String): List<ArtistaEnInternet> {
      pedido("artistas:$texto")
      // El buscado, uno que solo lleva su nombre (no es parecido) y un parecido de verdad.
      val iniciales = texto.split(" ").joinToString("") { it.take(1) }
      return listOf(
        ArtistaEnInternet(texto, "u:$texto", null, null),
        ArtistaEnInternet("Los Chicos $texto", "u:c:$texto", null, 10),
        ArtistaEnInternet("Parecido de $iniciales", "u:p:$texto", null, 1_000),
      )
    }
  }

  private val tuyas = run {
    val celos = cancion("1", "Celos", "Los Fantasmas del Caribe", veces = 9)
    val dos = cancion("2", "Dos Amores", "Jhonny Rivera", veces = 4)
    Tuyas(listOf(celos, dos), listOf(celos, dos), emptyList())
  }

  @Test
  fun `arma mezclas, lo que no tienes, parecidos y lo que te falta`() = runBlocking {
    val fuentes = Falsas()
    val tabla = Tabla()
    var respiros = 0
    val p = Recomendador(fuentes, tabla, reloj = { 5_000L }, respiro = { respiros++ }).traer(tuyas)
    // «Dos Amores» no está en YouTube Music: no da mezcla, y se recuerda que no estaba.
    assertEquals(listOf("celos"), p.mezclas.map { it.video })
    assertEquals("Los Fantasmas del Caribe", p.mezclas[0].nombre)
    assertEquals("Hecha con «Celos», la que más escuchas", p.mezclas[0].origen)
    assertEquals("celos", tabla.filas["1"]?.video)
    assertNull(tabla.filas["2"]?.video)
    // La mezcla trae «Celos», que ya tienes: no sale en «Canciones que no tienes».
    assertEquals((1..9).map { "m$it" }, p.noTienes.map { it.id })
    assertEquals(listOf("Parecido de LFdC", "Parecido de JR"), p.parecidos.map { it.artista.nombre })
    assertEquals(listOf(Falta("Jhonny Rivera", 1, listOf(yt("s1", "Soy Soltero", "Jhonny Rivera"), yt("s2", "El Intenso", "Jhonny Rivera"), yt("s3", "Mi Vecina", "Jhonny Rivera")))), p.faltan)
    assertEquals(5_000L, p.cuando)
    // Un respiro entre cada pedido, ninguno antes del primero.
    assertEquals(fuentes.pedidos.size - 1, respiros)
  }

  @Test
  fun `la segunda vez no vuelve a buscar cual video es cada cancion`() = runBlocking {
    val tabla = Tabla()
    Recomendador(Falsas(), tabla, reloj = { 5_000L }, respiro = {}).traer(tuyas)
    val otra = Falsas()
    Recomendador(otra, tabla, reloj = { 6_000L }, respiro = {}).traer(tuyas)
    assertTrue(otra.pedidos.none { it == "canciones:Los Fantasmas del Caribe Celos" || it == "canciones:Jhonny Rivera Dos Amores" })
    assertEquals("mezcla:celos", otra.pedidos.first())
    // Al mes se vuelve a probar con la que no estaba.
    val mes = Falsas()
    Recomendador(mes, tabla, reloj = { 5_000L + 31L * 24 * 60 * 60 * 1000 }, respiro = {}).traer(tuyas)
    assertTrue("canciones:Jhonny Rivera Dos Amores" in mes.pedidos)
  }

  @Test
  fun `sin internet o con el robot se para todo`() = runBlocking {
    for (motivo in listOf(Motivo.SIN_INTERNET, Motivo.ROBOT)) {
      assertEquals(motivo, assertFailsWith<NoSePudo> { Recomendador(Falsas(falla = motivo), Tabla(), respiro = {}).traer(tuyas) }.motivo)
    }
    // Si YouTube cambió algo en una parte, se sigue con las demás.
    val p = Recomendador(Falsas(falla = Motivo.CAMBIO), Tabla(), respiro = {}).traer(tuyas)
    assertTrue(p.mezclas.isEmpty())
    assertTrue(p.parecidos.isNotEmpty())
  }

  @Test
  fun `tus artistas primero los que mas escuchas, sin los desconocidos`() {
    val t =
      Tuyas(
        canciones = listOf(cancion("a", "x", "Rossy War"), cancion("b", "y", "Rossy War"), cancion("c", "z", "<unknown>"), cancion("d", "w", "Diomedes Díaz", veces = 2)),
        masEscuchadas = listOf(cancion("d", "w", "Diomedes Díaz", veces = 2)),
        favoritas = emptyList(),
      )
    assertEquals(listOf("Diomedes Díaz", "Rossy War"), artistasTuyos(t))
    // Las de WhatsApp sin etiqueta no son de ningún artista.
    val sinEtiqueta = (1..5).map { cancion("w$it", "Audio $it", "Artista desconocido") }
    assertEquals(listOf("Rossy War"), artistasTuyos(Tuyas(sinEtiqueta + t.canciones.take(2), emptyList(), emptyList())))
  }

  @Test
  fun `sin artista la mezcla lleva el nombre de la cancion y se busca sin el artista`() {
    val c = cancion("w", "Muchachita", "Artista desconocido", veces = 3)
    val s = semillas(listOf(c, cancion("x", "Otra", "Artista desconocido", veces = 2)), emptyList(), emptyList())
    assertEquals(2, s.size)
    assertEquals("Muchachita", nombreDeMezcla(s.first()))
    assertEquals("Muchachita", consultaDe(c))
  }

  @Test
  fun `dos copias que dan el mismo video hacen una sola mezcla`() = runBlocking {
    val a = cancion("1", "Celos", "Los Fantasmas del Caribe", veces = 9)
    val b = cancion("2", "Celos", "Fantasmas del Caribe", veces = 8)
    val tabla = Tabla()
    tabla.guardar(EnYouTube("1", "celos", 1L))
    tabla.guardar(EnYouTube("2", "celos", 1L))
    val p = Recomendador(Falsas(), tabla, reloj = { 5_000L }, respiro = {}).traer(Tuyas(listOf(a, b), listOf(a, b), emptyList()))
    assertEquals(listOf("celos"), p.mezclas.map { it.video })
  }

  @Test
  fun `lo guardado se lee igual`() {
    val p =
      ParaTi(
        cuando = 1_700_000_000_000L,
        mezclas = listOf(Mezcla("Los Fantasmas del Caribe", "Hecha con «Celos», la que más escuchas", "celos", "Con Rhapsodia y más", listOf(EnInternet("a", "Ay Amor", "Los Melódicos", 200_000, "https://i.ytimg.com/a.jpg")))),
        noTienes = listOf(EnInternet("b", "Separados", null, 0, null)),
        parecidos = listOf(Parecido(ArtistaEnInternet("Alzate", "https://music.youtube.com/channel/x", null, 5_980_000), "Jhonny Rivera")),
        faltan = listOf(Falta("Jhonny Rivera", 6, emptyList())),
      )
    assertEquals(p, paraTiDeJson(p.comoJson()))
    // Lo que guardó una versión de antes, con el nombre que tenía entonces.
    val deAntes = """{"version":1,"cuando":5,"mezclas":[],"noTienes":[],"parecidos":[{"nombre":"Alzate","url":"u","imagen":null,"como":"Jhonny Rivera","suscriptores":5980000}],"faltan":[]}"""
    assertEquals(ParaTi(5, parecidos = listOf(Parecido(ArtistaEnInternet("Alzate", "u", null, 5_980_000), "Jhonny Rivera"))), paraTiDeJson(deAntes))
    assertNull(paraTiDeJson("{\"version\":99}"))
    assertNull(paraTiDeJson("no es json"))
  }
}

private fun yt(id: String, titulo: String, artista: String, ms: Long = 200_000) = EnInternet(id, titulo, artista, ms, null)
