package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.importar.AvisoDeBajada
import io.github.camilo13.tonada.iphone.IphoneDeMentira
import io.github.camilo13.tonada.iphone.esperar
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image

private const val UNO = "aaaaaaaaaaa"
private const val DOS = "bbbbbbbbbbb"

/** Guardar en el iPhone, con un YouTube de mentira y archivos de verdad. Lo guardado lo revisa FFmpeg. */
class GuardarTest {
  private val internet = InternetDeMentira()
  private val avisos = CopyOnWriteArrayList<AvisoDeBajada>()
  private val oye = CoroutineScope(Job() + Dispatchers.Default)
  private val abiertos = mutableListOf<IphoneDeMentira>()

  @AfterTest
  fun borrar() {
    oye.cancel()
    abiertos.forEach { it.cerrar() }
  }

  private fun abrir(i: IphoneDeMentira = IphoneDeMentira(internet = internet)): IphoneDeMentira {
    abiertos += i
    oye.launch { i.t.bajadas.avisos.collect { avisos += it } }
    i.musica.mkdirs()
    i.t.empezar()
    esperar("leer la carpeta") { i.t.biblioteca.vista.value != null }
    return i
  }

  private fun IphoneDeMentira.guardadas(): List<File> = musica.walk().filter { it.extension == "m4a" }.sortedBy { it.name }.toList()

  private fun IphoneDeMentira.sinNadaAMedias() = raiz.resolve("Caches/bajando").listFiles().orEmpty().isEmpty()

  private fun revisar(f: File) {
    val e = assertNotNull(leerEtiquetas(f.toPath()))
    assertTrue(e.duracionMs in 1_900..2_200, "Dura ${e.duracionMs}")
  }

  @Test
  fun `queda en un m4a con nombre, artista y caratula`() {
    val i = abrir()
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("que llegue") { i.canciones().size == 1 && avisos.size == 1 }
    val f = i.guardadas().single()
    assertEquals("Los Kjarkas - Llorando se fue.m4a", f.name)
    revisar(f)
    val e = leerEtiquetas(f.toPath())!!
    assertEquals("Llorando se fue" to "Los Kjarkas", e.titulo to e.artista)
    // La de 1280 no está y se usa la que hay, cuadrada.
    val caratula = Image.makeFromEncoded(assertNotNull(leerCaratula(f.toPath())))
    assertEquals(360 to 360, caratula.width to caratula.height)
    assertEquals("Agregada a tu música: «Llorando se fue»", avisos.single().texto)
    assertEquals(setOf(UNO), i.t.bajadas.guardadas.value)
    assertTrue(i.sinNadaAMedias())
  }

  @Test
  fun `si la direccion vence a la mitad pide otra y sigue`() {
    val i = abrir()
    internet.rechazos.set(1)
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("que llegue") { i.canciones().size == 1 }
    assertEquals(listOf(UNO, UNO), internet.leidos.toList())
    revisar(i.guardadas().single())
  }

  @Test
  fun `si se corta insiste`() {
    val i = abrir()
    internet.cortes.set(2)
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("que llegue") { i.canciones().size == 1 }
    assertEquals(1, internet.leidos.size)
    revisar(i.guardadas().single())
  }

  @Test
  fun `si YouTube no la suelta lo dice y no deja nada`() {
    val i = abrir()
    internet.rechazos.set(1_000)
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("el aviso") { avisos.size == 1 }
    assertEquals(emptyList(), i.guardadas())
    assertTrue(i.sinNadaAMedias())
    // No insiste sin fin: eso es lo que hace que YouTube pida comprobar.
    assertEquals(3, internet.leidos.size)
  }

  @Test
  fun `si ya la tienes pregunta antes de bajarla`() {
    val nueva = IphoneDeMentira(internet = internet)
    nueva.poner("wav", "Los Kjarkas - Llorando se fue")
    val i = abrir(nueva)
    esperar("leer") { i.canciones().size == 1 }
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("la pregunta") { i.t.bajadas.pregunta.value != null }
    assertEquals(emptyList(), i.guardadas())
    assertTrue(internet.pedidos.none { "/pedazo/" in it })
    i.t.bajadas.responder(bajar = true)
    esperar("bajarla igual") { i.guardadas().size == 1 }
  }

  @Test
  fun `sin espacio lo dice y no baja nada`() {
    val i = abrir(IphoneDeMentira(libre = 0, internet = internet))
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("el aviso") { avisos.size == 1 }
    assertEquals(NO_CABE_EN_EL_IPHONE, avisos.single().texto)
    assertTrue(internet.pedidos.none { "/pedazo/" in it })
  }

  @Test
  fun `una lista de Spotify queda en una lista de Tonada en su orden`() {
    val i = abrir()
    val lista = runBlocking { i.t.biblioteca.crearLista("Bolivia") }
    fun deSpotify(letra: String, titulo: String, artista: String, ms: Long) =
      CancionDeSpotify(letra.repeat(22), titulo, listOf(artista), ms).let { EnFila(idDeSpotify(it.id), titulo, it, lista.id) }
    i.t.bajadas.guardar(listOf(deSpotify("a", "Son Tantas Noches", "Pacha", 230_000), deSpotify("b", "Llorando Se Fue", "Los Kjarkas", 251_000), deSpotify("c", "No existe", "Nadie", 100_000)))
    esperar("que terminen") { i.t.bajadas.fila.value.isEmpty() && avisos.size == 3 }
    esperar("la lista") { i.t.biblioteca.vista.value!!.listas.single().canciones.map { it.titulo } == listOf("Son Tantas Noches", "Llorando Se Fue") }
    assertEquals("No encontré «No existe» en YouTube Music.", avisos.last().texto)
    assertEquals(listOf("O3sIuatzXC4", "BzF07_WwImM"), internet.leidos.toList())
  }

  @Test
  fun `cancelar no deja nada y sigue con la otra`() {
    internet.demoraMs = 300
    val i = abrir()
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x"), EnFila(DOS, "y")))
    esperar("que empiece") { internet.leidos.isNotEmpty() }
    i.t.bajadas.quitar(UNO)
    esperar("la otra") { i.t.bajadas.fila.value.isEmpty() && i.guardadas().size == 1 }
    assertEquals(DOS, internet.leidos.last())
    assertTrue(i.sinNadaAMedias())
  }

  @Test
  fun `lo que quedo en la fila sigue al abrir otra vez`() {
    internet.demoraMs = 60_000
    val i = IphoneDeMentira(internet = internet)
    i.t.empezar()
    i.t.bajadas.guardar(listOf(EnFila(UNO, "x")))
    esperar("que empiece") { internet.pedidos.isNotEmpty() && runBlocking { i.t.preferencias.leerFila() }.size == 1 }
    i.cerrar(borrar = false)
    internet.demoraMs = 0
    val otra = abrir(IphoneDeMentira(raiz = i.raiz, internet = internet))
    esperar("que se guarde") { otra.guardadas().size == 1 && otra.canciones().size == 1 }
  }
}
