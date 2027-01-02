package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.audio.BYTES_POR_MUESTRA
import io.github.camilo13.tonada.pc.audio.FRECUENCIA
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.poner
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reproductor.ParaSonar
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private const val BYTES_POR_MS = FRECUENCIA * BYTES_POR_MUESTRA / 1000

@OptIn(ExperimentalPathApi::class)
class OirDeInternetTest {
  private val raiz: Path = Files.createTempDirectory("tonada-oir")
  private val musica = raiz.resolve("musica").createDirectories()
  private val abiertas = mutableListOf<TonadaPc>()
  private val oye = CoroutineScope(Job() + Dispatchers.Default)
  private val mensajes = CopyOnWriteArrayList<String>()

  @AfterTest
  fun borrar() {
    oye.cancel()
    runBlocking { abiertas.forEach { it.terminar() } }
    raiz.deleteRecursively()
  }

  private fun abrir(i: InternetDeMentira, salida: ParlantesDeMentira = ParlantesDeMentira()): TonadaPc {
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica, internet = i) { salida }.also { abiertas += it }
    oye.launch { t.reproductor.mensajes.collect { mensajes += it } }
    t.empezar()
    esperar("leer la carpeta") { t.biblioteca.vista.value != null }
    return t
  }

  private fun una(letra: Char) = EnInternet(letra.toString().repeat(11), "La $letra", "Los Tales", 2_000, null)

  private val TonadaPc.suena: String?
    get() = reproductor.estado.value.let { it.cual(it.cola.idActual, biblioteca.vista.value) }?.titulo

  @Test
  fun `suenan completas, mezcladas con las tuyas`() {
    poner("wav", musica, "Los Tales - Mia")
    val i = InternetDeMentira()
    val salida = ParlantesDeMentira()
    val t = abrir(i, salida)
    esperar("leer") { t.biblioteca.vista.value!!.canciones.size == 1 }
    val mia = t.biblioteca.vista.value!!.canciones.single()
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('a')), ParaSonar(una('m'), mia), ParaSonar(una('b'))), 0)
    esperar("empezar") { t.reproductor.estado.value.sonando }
    esperar("terminar la cola") { !t.reproductor.estado.value.sonando }
    // Tres de 2 segundos; las de Opus, con un poco menos o más por el codificador.
    assertTrue(salida.bytes / BYTES_POR_MS in 5_900..6_150, "Sonaron ${salida.bytes / BYTES_POR_MS} ms")
    assertEquals(listOf(una('a').id, una('b').id), i.leidos.toList())
    assertEquals(emptyList(), mensajes.toList())
  }

  @Test
  fun `se puede adelantar y suena desde ahi`() {
    val salida = ParlantesDeMentira(msPorPedazo = 20)
    val t = abrir(InternetDeMentira(deRecurso("tono-fragmentos.m4a"), opus = false), salida)
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('a'))), 0)
    esperar("empezar") { t.reproductor.posicionMs > 50 }
    t.reproductor.irA(1_500)
    esperar("adelantar") { t.reproductor.posicionMs >= 1_500 }
    esperar("terminar") { !t.reproductor.estado.value.sonando }
    // Son 33 tramas de 64 ms: 2112 ms, y desde 1500 quedan 612. Lo de antes depende de qué tan rápida sea la máquina.
    val sonaron = salida.bytesDesdeElSalto / BYTES_POR_MS
    assertTrue(sonaron in 590..630, "Sonaron $sonaron ms")
  }

  @Test
  fun `la que no sale se salta`() {
    val i = InternetDeMentira().apply { fallan[una('a').id] = Motivo.NO_SE_PUEDE }
    val t = abrir(i, ParlantesDeMentira(msPorPedazo = 20))
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('a')), ParaSonar(una('b'))), 0)
    esperar("pasar a la b") { t.suena == "La b" && t.reproductor.posicionMs > 50 }
    assertEquals(listOf("«La a» no se puede reproducir."), mensajes.toList())
  }

  @Test
  fun `si YouTube pide una pausa se queda ahi, y con play vuelve a intentar`() {
    val i = InternetDeMentira().apply { fallan[una('a').id] = Motivo.LENTA }
    val t = abrir(i, ParlantesDeMentira(msPorPedazo = 20))
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('a')), ParaSonar(una('b'))), 0)
    esperar("parar") { mensajes.isNotEmpty() && !t.reproductor.estado.value.sonando }
    assertEquals("La a", t.suena)
    i.fallan.clear()
    t.reproductor.playPausa()
    esperar("que suene") { t.reproductor.posicionMs > 50 }
    assertEquals("La a", t.suena)

    i.fallan[una('c').id] = Motivo.ROBOT
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('c'))), 0)
    esperar("la pausa") { mensajes.size == 2 }
    assertTrue(mensajes.last().startsWith("YouTube pidió una pausa") && mensajes.last().contains(" m. "), mensajes.last())
  }

  @Test
  fun `poner otra mientras la primera no llega no espera`() {
    poner("wav", musica, "Los Tales - Mia")
    val i = InternetDeMentira().apply { demoraMs = 8_000 }
    val t = abrir(i, ParlantesDeMentira(msPorPedazo = 20))
    esperar("leer") { t.biblioteca.vista.value!!.canciones.size == 1 }
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('a'))), 0)
    esperar("que la pida") { i.pedidos.isNotEmpty() }
    assertTrue(t.reproductor.cargando)
    val antes = System.currentTimeMillis()
    t.reproductor.tocar(t.biblioteca.vista.value!!.canciones, 0)
    esperar("la mía") { t.reproductor.posicionMs > 50 && t.suena == "Mia" }
    assertTrue(System.currentTimeMillis() - antes < 2_000)
    assertFalse(t.reproductor.cargando)
    assertEquals(emptyList(), mensajes.toList())
  }

  @Test
  fun `al abrir de nuevo sigue donde iba, y no le pide nada a internet hasta darle play`() {
    val t = abrir(InternetDeMentira(), ParlantesDeMentira(msPorPedazo = 20))
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('a')), ParaSonar(una('b'))), 1)
    esperar("empezar") { t.reproductor.posicionMs > 100 }
    t.reproductor.playPausa()
    esperar("la pausa") { !t.reproductor.estado.value.sonando }
    t.reproductor.irA(1_200)
    // Lo hace el hilo del sonido cuando puede: en un computador ocupado se demora.
    esperar("adelantar") { t.reproductor.posicionMs in 1_100..1_300 }
    abiertas -= t
    runBlocking { t.terminar() }

    val i = InternetDeMentira()
    val otra = abrir(i, ParlantesDeMentira(msPorPedazo = 20))
    esperar("volver a la b") { otra.suena == "La b" }
    assertTrue(otra.reproductor.posicionMs in 1_100..1_300, "Quedó en ${otra.reproductor.posicionMs}")
    assertEquals(0, i.leidos.size)
    otra.reproductor.playPausa()
    esperar("que siga") { otra.reproductor.posicionMs > 1_300 }
  }

  @Test
  fun `lo de Spotify suena desde la primera que se encuentra y la cola va creciendo`() {
    val t = abrir(InternetDeMentira(), ParlantesDeMentira(msPorPedazo = 10))
    val buscadas = CopyOnWriteArrayList<Char>()
    val pasos = "abcdefg".map { l -> suspend { buscadas += l; if (l == 'a') null else ParaSonar(una(l)) } }
    t.reproductor.tocarBuscando(pasos, null, {}, {})
    esperar("empezar") { t.suena == "La b" && t.reproductor.estado.value.sonando }
    esperar("buscar dos más") { t.reproductor.estado.value.cola.ids.size == 3 }
    assertEquals("abcd".toList(), buscadas.toList())
    t.reproductor.siguiente()
    esperar("una más al avanzar") { t.reproductor.estado.value.cola.ids.size == 4 }
    // Si ponen otra cosa, se deja de buscar.
    t.reproductor.tocarDeInternet(listOf(ParaSonar(una('z'))), 0)
    esperar("la otra") { t.suena == "La z" }
    Thread.sleep(1_300)
    assertEquals(listOf(idEnLinea(una('z').id)), t.reproductor.estado.value.cola.ids)

    var nadie = false
    var falla: NoSePudo? = null
    t.reproductor.tocarBuscando(listOf(suspend { null }), null, { nadie = true }, {})
    esperar("ninguna") { nadie }
    t.reproductor.tocarBuscando(listOf(suspend { throw NoSePudo(Motivo.SIN_INTERNET) }), null, {}, { falla = it })
    esperar("la falla") { falla != null }
  }
}
