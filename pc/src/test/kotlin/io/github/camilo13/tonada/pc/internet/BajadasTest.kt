package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.importar.AvisoDeBajada
import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.poner
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.horaDe
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reproductor.ParaSonar
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface

private const val UNO = "aaaaaaaaaaa"
private const val DOS = "bbbbbbbbbbb"

/** La app entera sin ventana, con un YouTube de mentira y archivos de verdad. */
@OptIn(ExperimentalPathApi::class)
class BajadasTest {
  private val raiz: Path = Files.createTempDirectory("tonada-bajadas")
  private val musica = raiz.resolve("musica").createDirectories()
  private val abiertas = mutableListOf<TonadaPc>()
  private val oye = CoroutineScope(Job() + Dispatchers.Default)
  private val avisos = CopyOnWriteArrayList<AvisoDeBajada>()

  @AfterTest
  fun borrar() {
    oye.cancel()
    runBlocking { abiertas.forEach { it.terminar() } }
    raiz.deleteRecursively()
  }

  private fun abrir(i: InternetDeMentira): TonadaPc {
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica, internet = i) { ParlantesDeMentira(msPorPedazo = 5) }.also { abiertas += it }
    oye.launch { t.bajadas.avisos.collect { avisos += it } }
    t.empezar()
    esperar("leer la carpeta") { t.biblioteca.vista.value != null }
    return t
  }

  private fun cerrar(t: TonadaPc) {
    abiertas -= t
    runBlocking { t.terminar() }
  }

  private fun TonadaPc.titulos() = biblioteca.vista.value?.canciones.orEmpty().map { it.titulo }.sorted()

  private fun guardadas() = musica.resolve("Tonada").let { c -> if (c.exists()) c.listDirectoryEntries().map { it.name }.sorted() else emptyList() }

  /** Azul arriba y abajo, rojo en el centro. */
  private fun imagenAncha(): ByteArray =
    Surface.makeRasterN32Premul(1280, 720).use { s ->
      s.canvas.clear(Color.RED)
      checkNotNull(s.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 90)).bytes
    }

  @Test
  fun `la guarda con nombre, artista y caratula, y se puede oir`() {
    val i = InternetDeMentira().apply {
      resultados = listOf(EnInternet(UNO, "Los Tales - La buena (Video Oficial)", "Los Tales", 2_000, null))
      imagen = imagenAncha()
    }
    val t = abrir(i)
    t.bajadas.guardar(listOf(EnFila(UNO, "La buena")))
    esperar("que llegue a la música") { t.titulos() == listOf("La buena") && t.bajadas.fila.value.isEmpty() }
    assertEquals(listOf("Los Tales - La buena.opus"), guardadas())
    val archivo = musica.resolve("Tonada/Los Tales - La buena.opus")
    val e = assertNotNull(leerEtiquetas(archivo))
    assertEquals("La buena" to "Los Tales", e.titulo to e.artista)
    assertTrue(e.duracionMs in 1_950..2_100, "Dura ${e.duracionMs}")
    val caratula = org.jetbrains.skia.Image.makeFromEncoded(assertNotNull(leerCaratula(archivo)))
    assertEquals(720 to 720, caratula.width to caratula.height)
    assertEquals("Agregada a tu música: «La buena»", avisos.single().texto)
    assertEquals("La buena", avisos.single().cancion?.titulo)
    assertEquals(setOf(UNO), t.bajadas.guardadas.value)
    assertEquals(0, raiz.resolve("datos/de-paso").listDirectoryEntries().size)
  }

  @Test
  fun `los que vienen en AAC quedan en un m4a`() {
    val t = abrir(InternetDeMentira(deRecurso("tono-fragmentos.m4a"), opus = false))
    t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("que llegue") { guardadas().size == 1 && t.titulos().size == 1 }
    assertTrue(guardadas().single().endsWith(".m4a"))
    val e = assertNotNull(leerEtiquetas(musica.resolve("Tonada").resolve(guardadas().single())))
    assertTrue(e.duracionMs in 1_900..2_150, "Dura ${e.duracionMs}")
  }

  @Test
  fun `la que ya sono se guarda sin bajarla otra vez`() {
    val i = InternetDeMentira()
    val t = abrir(i)
    t.reproductor.tocarDeInternet(listOf(ParaSonar(EnInternet(UNO, "La buena", "Los Tales", 2_000, null))), 0)
    esperar("que suene") { t.reproductor.posicionMs > 300 }
    val pedidos = i.pedidos.size
    t.bajadas.guardar(listOf(EnFila(UNO, "La buena")))
    esperar("que se guarde") { guardadas().size == 1 }
    assertEquals(pedidos, i.pedidos.size)
    assertEquals(listOf(UNO), i.leidos.toList())
  }

  @Test
  fun `si ya la tienes pregunta antes de bajarla`() {
    poner("wav", musica, "Los Tales - Cancion $UNO")
    val i = InternetDeMentira()
    val t = abrir(i)
    esperar("leer") { t.titulos().size == 1 }
    t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("la pregunta") { t.bajadas.pregunta.value != null && t.bajadas.fila.value.isEmpty() }
    assertEquals(0, i.pedidos.size)
    t.bajadas.responder(bajar = true)
    esperar("bajarla igual") { guardadas().size == 1 }
    assertEquals(null, t.bajadas.pregunta.value)
  }

  @Test
  fun `una lista de Spotify queda en una lista de Tonada en su orden`() {
    poner("wav", musica, "Los Tales - La que tengo")
    val i = InternetDeMentira().apply {
      resultados = listOf(EnInternet(UNO, "Primera", "Los Tales", 2_000, null), EnInternet(DOS, "Tercera", "Los Tales", 2_000, null))
    }
    val t = abrir(i)
    esperar("leer") { t.titulos().size == 1 }
    val laQueTengo = t.biblioteca.vista.value!!.canciones.single()
    val lista = runBlocking { t.biblioteca.crearLista("Mis favoritas") }
    fun deSpotify(letra: String, titulo: String, ms: Long = 2_000) =
      CancionDeSpotify(letra.repeat(22), titulo, listOf("Los Tales"), ms).let { EnFila(idDeSpotify(it.id), titulo, it, lista.id) }
    t.bajadas.guardar(listOf(deSpotify("p", "Primera"), deSpotify("s", "La que tengo").copy(usar = laQueTengo.id), deSpotify("t", "Tercera"), deSpotify("n", "No existe")))
    esperar("que terminen") { t.bajadas.fila.value.isEmpty() && avisos.size == 3 }
    esperar("que queden en la lista") { t.biblioteca.vista.value!!.listas.single().canciones.map { it.titulo } == listOf("Primera", "La que tengo", "Tercera") }
    assertEquals("No encontré «No existe» en YouTube Music.", avisos.last().texto)
  }

  @Test
  fun `cancelar la que baja no deja nada y sigue con la otra`() {
    val i = InternetDeMentira().apply { demoraMs = 700 }
    val t = abrir(i)
    t.bajadas.guardar(listOf(EnFila(UNO, "x"), EnFila(DOS, "y")))
    esperar("que empiece") { i.pedidos.isNotEmpty() }
    t.bajadas.quitar(UNO)
    esperar("la otra") { t.bajadas.fila.value.isEmpty() && guardadas().size == 1 }
    assertTrue(guardadas().single().contains(DOS))
    assertEquals("Listo, no se guardó.", avisos.first().texto)
  }

  @Test
  fun `lo que quedo en la fila sigue al abrir otra vez`() {
    val lento = InternetDeMentira().apply { demoraMs = 60_000 }
    val t = abrir(lento)
    t.bajadas.guardar(listOf(EnFila(UNO, "x"), EnFila(DOS, "y")))
    esperar("que empiece") { lento.pedidos.isNotEmpty() }
    esperar("que quede anotada") { runBlocking { t.preferencias.leerFila() }.size == 2 }
    val antes = System.currentTimeMillis()
    cerrar(t)
    assertTrue(System.currentTimeMillis() - antes < 5_000, "Se demoró en cerrar")
    val otra = abrir(InternetDeMentira())
    esperar("que se guarden las dos") { guardadas().size == 2 && otra.titulos().size == 2 }
  }

  @Test
  fun `sin internet se puede reintentar, y un video privado no`() {
    val i = InternetDeMentira().apply { fallan[UNO] = Motivo.NO_SE_PUEDE }
    val t = abrir(i)
    t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("el aviso") { avisos.size == 1 }
    assertEquals(null, avisos.single().otraVez)
    i.fallan[UNO] = Motivo.LENTA
    t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("el otro aviso") { avisos.size == 2 }
    val otraVez = assertNotNull(avisos.last().otraVez)
    i.fallan.clear()
    runBlocking { t.bajadas.fila.first { it.isEmpty() } }
    t.bajadas.guardar(listOf(otraVez))
    esperar("que se guarde") { guardadas().size == 1 }
  }

  @Test
  fun `la hora se dice como aca`() {
    fun a(h: Int, m: Int) = horaDe((h * 60L + m) * 60_000, TimeZone.UTC)
    assertEquals(listOf("12:05 a. m.", "9:30 a. m.", "12:00 p. m.", "5:32 p. m."), listOf(a(0, 5), a(9, 30), a(12, 0), a(17, 32)))
  }
}
