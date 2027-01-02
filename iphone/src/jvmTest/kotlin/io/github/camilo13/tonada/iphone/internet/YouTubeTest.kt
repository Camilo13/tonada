package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

/** Con respuestas de verdad de YouTube, del 31 dic 2026, recortadas. */
class YouTubeTest {
  private val internet = InternetDeMentira()
  private val youtube = YouTube(internet)

  @Test
  fun `busca canciones`() = runTest {
    val p = youtube.buscar(" los kjarkas ", TipoDeBusqueda.CANCIONES)
    assertEquals(3, p.canciones.size)
    val c = p.canciones.first()
    assertEquals(EnInternet("O3sIuatzXC4", "Son Tantas Noches", "Pacha", 230_000, c.imagen), c)
    // La imagen, del tamaño en que se muestra.
    assertContains(c.imagen!!, "=w240-h240")
    assertContains(internet.cuerpos.single(), "\"query\":\"los kjarkas\"")
    assertContains(internet.cuerpos.single(), "WEB_REMIX")
    // Volver atrás no gasta internet.
    assertSame(p, youtube.buscar("Los Kjarkas", TipoDeBusqueda.CANCIONES))
    assertSame(p, youtube.yaBuscado("los kjarkas", TipoDeBusqueda.CANCIONES))
    assertNull(youtube.yaBuscado("los kjarkas", TipoDeBusqueda.VIDEOS))
    assertEquals(1, internet.pedidos.size)
    // «Ver más» sigue donde iba, y al final no hay más.
    val mas = youtube.masDe("los kjarkas", p, TipoDeBusqueda.CANCIONES)
    assertContains(internet.pedidos.last(), "&ctoken=LLAVE-DE-MAS&continuation=LLAVE-DE-MAS")
    assertNull(mas.siguiente)
    assertEquals(p.canciones, mas.canciones)
  }

  @Test
  fun `busca videos y mixes`() = runTest {
    val p = youtube.buscar("mix de cumbias", TipoDeBusqueda.VIDEOS)
    assertEquals(3, p.canciones.size)
    assertEquals(32 * 60_000L + 41_000, p.canciones.first().duracionMs)
    assertEquals("Exlayer", p.canciones.first().artista)
    assertNotNull(p.siguiente)
    youtube.masDe("mix de cumbias", p, TipoDeBusqueda.VIDEOS)
    assertContains(internet.cuerpos.last(), "\"continuation\":\"LLAVE-DE-MAS\"")
  }

  @Test
  fun `de los videos no salen directos ni shorts ni lo que no dice cuanto dura`() {
    fun video(id: String, mas: String) = """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"T $id"}]},"ownerText":{"runs":[{"text":"Canal"}]},$mas"thumbnail":{"thumbnails":[]}}}"""
    val r =
      """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
      ${video("normal", "\"lengthText\":{\"simpleText\":\"1:02:03\"},")},${video("directo", "")},
      ${video("short", "\"lengthText\":{\"simpleText\":\"0:30\"},\"navigationEndpoint\":{\"reelWatchEndpoint\":{}},")},{"adSlotRenderer":{}}]}}]}}}}}"""
    val t = leerVideos(Json.parseToJsonElement(r))
    assertEquals(listOf(EnInternet("normal", "T normal", "Canal", 3_723_000, null)), t.canciones)
    assertNull(t.sigue)
  }

  @Test
  fun `una lista larga llega por partes, con quien la armo`() = runTest {
    val l = youtube.lista("PL9D4C6DB82A1CA2C0")
    assertEquals("Quien la armó", l.de)
    assertEquals(4, l.canciones.size)
    assertContains(internet.cuerpos.first(), "VLPL9D4C6DB82A1CA2C0")
    assertEquals(2, internet.pedidos.size)
  }

  @Test
  fun `un album sin el prefijo y con el artista de sus canciones`() = runTest {
    val l = youtube.lista("OLAK5uy_mqZOPUnlojVQ6c30_RPssSH_ztTJRVAnA")
    assertEquals("Por un Mundo Nuevo", l.nombre)
    assertEquals("Pacha", l.de)
    assertEquals(EnInternet("LRQo-z3oy3Y", "Ave de Cristal", "Pacha", 289_000, l.canciones.first().imagen), l.canciones.first())
  }

  @Test
  fun `una lista privada o que no esta`() = runTest {
    assertEquals(Motivo.NO_SE_PUEDE, assertFailsWith<NoSePudo> { youtube.lista("PLno-existe") }.motivo)
  }

  @Test
  fun `la mezcla de una cancion`() = runTest {
    val m = youtube.mezcla("O3sIuatzXC4")
    assertEquals(8, m.size)
    assertEquals(EnInternet("O3sIuatzXC4", "Son Tantas Noches", "Pacha", 230_000, m.first().imagen), m.first())
    assertContains(m.first().imagen!!, "https://i.ytimg.com/")
    assertEquals(listOf("Pacha", "Kjarkas Official", "Proyección Bolivia oficial"), m.map { it.artista }.distinct())
    assertContains(internet.cuerpos.single(), "\"playlistId\":\"RDAMVMO3sIuatzXC4\"")
  }

  @Test
  fun `artistas, con los que los oyen`() = runTest {
    val a = youtube.artistas(" los kjarkas ")
    assertEquals(listOf("Kjarkas", "Chila Jatun", "Savia Andina", "Los Kjarkas"), a.map { it.nombre })
    // Unos traen los que oyeron este mes, y otros los suscriptores.
    assertEquals(listOf<Long?>(3_440_000, 1_440_000, 52_600, 712_000), a.map { it.oyentes })
    assertEquals("https://music.youtube.com/channel/UCYFv1lCvlHCziFULA_rsH1g", a.first().url)
    assertNotNull(a.first().imagen)
    assertContains(internet.cuerpos.single(), "\"query\":\"los kjarkas\"")
  }

  @Test
  fun `albumes y listas de la gente, que se pueden abrir`() = runTest {
    val albumes = youtube.albumes("los kjarkas")
    assertEquals(listOf("Los Kjarkas", "Los Kjarkas", "Matamba"), albumes.map { it.de })
    assertEquals("Lo Mejor de Los Kjarkas Vol. 3", albumes.first().nombre)
    assertEquals("Por un Mundo Nuevo", youtube.listaCompartida(albumes.first().url).nombre)
    assertEquals("Pacha", youtube.deLista(albumes.first().url).first().artista)
    val deLaGente = youtube.listasDeLaGente("cumbia")
    assertEquals("Salvador Hernández", deLaGente[1].de)
    assertEquals("https://www.youtube.com/playlist?list=PLcaS978ni-AtNy0AdTXV2c2GgCC8GNc6S", deLaGente[1].url)
    assertEquals(Motivo.NO_SE_PUEDE, assertFailsWith<NoSePudo> { youtube.deLista("https://ejemplo.com") }.motivo)
  }

  @Test
  fun `si youtube cambia algo, lo dice`() = runTest {
    for (leer in listOf(::leerArtistas, ::leerMezcla)) assertEquals(Motivo.CAMBIO, assertFailsWith<NoSePudo> { leer(Json.parseToJsonElement("{}")) }.motivo)
    // El video está, pero sin mezcla.
    assertEquals(Motivo.NO_SE_PUEDE, assertFailsWith<NoSePudo> { leerMezcla(Json.parseToJsonElement("""{"contents":{"twoColumnWatchNextResults":{"results":{}}}}""")) }.motivo)
    // Que no haya nada no es una falla.
    val nada = Json.parseToJsonElement("""{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{}}]}}}}]}}}""")
    assertEquals(emptyList(), leerArtistas(nada))
    assertEquals(emptyList(), leerListas(nada, deLaGente = true))
  }

  @Test
  fun `cuantos oyentes`() {
    assertEquals(950, cuantos("950 subscribers"))
    assertEquals(3_440_000, cuantos("3.44m monthly audience"))
    assertEquals(1_200, cuantos("1.2K subscribers"))
    for (raro in listOf(null, "", "Artist", "muchos")) assertNull(cuantos(raro))
  }

  @Test
  fun `de un video, el audio original y normal`() = runTest {
    val v = youtube.video("073174eff5b")
    assertEquals(2_000, v.duracionMs)
    assertContains(v.audio.url, "/normal/234/")
    assertEquals(130, v.audio.kbps)
    assertContains(internet.cuerpos.first { "videoId" in it }, "\"visitorData\":\"VISITANTE\"")
    assertEquals(InternetDeMentira.PEDAZOS, youtube.pedazos(v).size)
  }

  @Test
  fun `dice por que no se pudo`() = runTest {
    suspend fun motivo(estado: String): Motivo {
      internet.estado = estado
      return assertFailsWith<NoSePudo> { youtube.video("abcdefghijk") }.motivo
    }
    assertEquals(Motivo.ROBOT, motivo("""{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}"""))
    assertEquals(Motivo.NO_SE_PUEDE, motivo("""{"status":"UNPLAYABLE","reason":"Video unavailable"}"""))
    internet.buscadas = "<html>"
    assertEquals(Motivo.CAMBIO, assertFailsWith<NoSePudo> { youtube.buscar("x", TipoDeBusqueda.CANCIONES) }.motivo)
    internet.buscadas = "{}"
    assertEquals(Motivo.CAMBIO, assertFailsWith<NoSePudo> { youtube.buscar("x", TipoDeBusqueda.CANCIONES) }.motivo)
    internet.conRed = false
    assertEquals(Motivo.SIN_INTERNET, assertFailsWith<NoSePudo> { youtube.buscar("x", TipoDeBusqueda.CANCIONES) }.motivo)
  }

  @Test
  fun `la duracion`() {
    assertEquals(225_000, duracionDe("3:45"))
    assertEquals(3_723_000, duracionDe("1:02:03"))
    for (raro in listOf(null, "", "EN VIVO", "3", "1:2:3:4", "a:b")) assertNull(duracionDe(raro))
  }
}
