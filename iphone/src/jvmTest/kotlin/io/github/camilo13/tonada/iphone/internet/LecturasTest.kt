package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.reglas.DeUnEnlace
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.loQueTraeElEnlace
import io.github.camilo13.tonada.youtube.EstadoDeGuardia
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.RitmoDeLecturas
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

class LecturasTest {
  private val internet = InternetDeMentira()
  private val disco = FakeFileSystem()
  private val carpeta = "/lecturas".toPath()
  private val pausas = mutableListOf<EstadoDeGuardia>()
  private var ahora = System.currentTimeMillis()

  private fun TestScope.lecturas() = Lecturas(disco, carpeta, { ahora }, { pausas += it }, RitmoDeLecturas({ ahora }) { currentTime }, YouTube(internet)::video)

  private fun id(n: Int) = "video-${n.toString().padStart(5, '0')}"

  @Test
  fun `una lectura sirve para todo, tambien despues de cerrar`() = runTest {
    val l = lecturas()
    val varias = List(3) { async { l.video(id(1), Prioridad.ESCUCHAR) } }.awaitAll()
    assertEquals(1, varias.toSet().size)
    assertEquals(varias.first(), lecturas().video(id(1), Prioridad.BAJAR))
    assertEquals(1, internet.leidos.size)
    // Vence, y se pregunta otra vez.
    ahora += 6 * 3_600_000L
    lecturas().video(id(1), Prioridad.ESCUCHAR)
    assertEquals(2, internet.leidos.size)
    l.olvidar(id(1))
    l.video(id(1), Prioridad.ESCUCHAR)
    assertEquals(3, internet.leidos.size)
  }

  @Test
  fun `si YouTube pide comprobar empieza la pausa, y dura aunque se cierre`() = runTest {
    internet.estado = """{"status":"LOGIN_REQUIRED","reason":"Accede para confirmar que no eres un bot"}"""
    val l = lecturas()
    assertNull(l.pausaHasta())
    assertEquals(Motivo.ROBOT, assertFailsWith<NoSePudo> { l.video(id(1), Prioridad.ESCUCHAR) }.motivo)
    assertEquals(ahora + 10 * 60_000, l.pausaHasta())
    internet.estado = """{"status":"OK"}"""
    val otra = lecturas().also { it.cargar(EstadoDeGuardia.deTexto(pausas.single().comoTexto())) }
    // En la pausa no se le pregunta nada.
    assertEquals(Motivo.ROBOT, assertFailsWith<NoSePudo> { otra.video(id(2), Prioridad.ESCUCHAR) }.motivo)
    assertEquals(1, internet.leidos.size)
    ahora += 10 * 60_000
    otra.video(id(2), Prioridad.ESCUCHAR)
    assertEquals(2, internet.leidos.size)
  }

  @Test
  fun `cambiar de red, adelantar y terminar`() = runTest {
    val oir = oir()
    val piezas = mutableListOf<PiezaDeMentira>()
    val r = async { oir.oir(id(1), 30_000) { url, desde -> PiezaDeMentira(url, desde).also { piezas += it } } }
    delay(1_000)
    piezas.single().run {
      como = ComoVa.SONANDO
      posicionMs = 45_000
    }
    delay(1_000)
    // Salió de la casa: la dirección era de otra red.
    piezas.single().como = ComoVa.FALLO
    delay(5_000)
    assertEquals(listOf(30_000L, 45_000L), piezas.map { it.desde })
    assertEquals(2, piezas.map { it.url }.toSet().size)
    assertEquals(true, piezas.first().suelta)
    piezas.last().como = ComoVa.TERMINO
    assertNull(r.await())
  }

  @Test
  fun `la que no abre ni con otra direccion no sale`() = runTest {
    val piezas = mutableListOf<PiezaDeMentira>()
    val paro = oir().oir(id(1), 0) { url, desde -> PiezaDeMentira(url, desde).also { it.como = ComoVa.FALLO; piezas += it } }
    assertEquals(SeParo(Motivo.NO_SE_PUEDE), paro)
    assertEquals(3, piezas.size)
  }

  @Test
  fun `sin red espera un momento, y con red lenta hasta dos minutos`() = runTest {
    val lenta = oir().oir(id(1), 0, ::PiezaDeMentira)
    assertEquals(SeParo(Motivo.LENTA), lenta)
    assertEquals(120.0, currentTime / 1000.0, 1.0)
    red = Red.NINGUNA
    val antes = currentTime
    assertEquals(SeParo(Motivo.SIN_INTERNET), oir().oir(id(1), 0, ::PiezaDeMentira))
    assertEquals(20.0, (currentTime - antes) / 1000.0, 1.0)
  }

  @Test
  fun `en pausa no se rinde`() = runTest {
    val p = PiezaDeMentira("", 0).also { it.como = ComoVa.EN_PAUSA }
    val r = launch { oir().oir(id(1), 0) { _, _ -> p } }
    delay(3_600_000)
    assertEquals(false, r.isCompleted)
    r.cancelAndJoin()
  }

  @Test
  fun `solo con Wi-Fi no gasta datos, ni a mitad de cancion`() = runTest {
    conDatos = false
    red = Red.COBRA
    val soloConWifi = SeParo(Motivo.SIN_INTERNET, TEXTO_SOLO_CON_WIFI)
    assertEquals(soloConWifi, oir().oir(id(1), 0) { _, _ -> error("No debe abrirla") })
    assertEquals(0, internet.pedidos.size)
    // Empezó con Wi-Fi y salió de la casa.
    red = Red.LIBRE
    val p = PiezaDeMentira("", 0).also { it.como = ComoVa.SONANDO }
    val r = async { oir().oir(id(1), 0) { _, _ -> p } }
    delay(3_000)
    red = Red.COBRA
    assertEquals(soloConWifi, r.await())
    assertEquals(true, p.suelta)
  }

  @Test
  fun `los enlaces de Spotify`() = runTest {
    val spotify = Spotify(internet)
    val corto = loQueTraeElEnlace("Mira https://spotify.link/AbC123") as DeUnEnlace.CortoDeSpotify
    val enlace = assertNotNull(spotify.seguir(corto.url))
    assertEquals("4uLU6hMCjMI75M1A2tKUQC", enlace.id)
    assertEquals(Motivo.NO_SE_PUEDE, assertFailsWith<NoSePudo> { spotify.leer(enlace) }.motivo)
    // Solo a Spotify: a los demás no se les pide nada.
    val antes = internet.pedidos.size
    for (otro in listOf("http://spotify.link/a", "https://spotify.link@malo.com/a", "https://malo.com/spotify.link", "https://spotify.link.malo.com/")) assertNull(spotify.seguir(otro), otro)
    assertEquals(antes, internet.pedidos.size)
  }

  private var red = Red.LIBRE
  private var conDatos = true

  private fun TestScope.oir() = OirEnLinea(lecturas(), { red }) { conDatos }

  private class PiezaDeMentira(val url: String, val desde: Long) : Pieza {
    override var posicionMs = desde
    override var como = ComoVa.ESPERANDO
    var suelta = false

    override fun soltar() {
      suelta = true
    }
  }
}
