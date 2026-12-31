package io.github.camilo13.tonada.iphone

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.Llegada
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.buffer
import okio.use

/** La música, la papelera, lo que llega de otras apps y la cola, con archivos de verdad en una carpeta aparte. */
class TonadaIphoneTest {
  private var i = IphoneDeMentira()

  @AfterTest fun borrar() = i.cerrar()

  private fun titulos() = i.canciones().map { it.titulo }

  // ---------- La carpeta ----------

  @Test
  fun `lee lo que hay con sus nombres y donde esta`() {
    i.poner("opus", "Los Kjarkas - Llorando se fue")
    i.poner("mp3", "tono", "Cumbias/Viejas")
    i.poner("wav", "suelta")
    i.musica.resolve("notas.txt").writeText("no es música")
    i.musica.resolve(".a-medias.opus.bajando").writeText("todavía no")
    i.musica.resolve(".DS_Store").writeText("del sistema")
    i.t.empezar()
    esperar("leer la carpeta") { i.canciones().size == 3 }
    val porArchivo = i.canciones().associateBy { it.nombreArchivo }
    val opus = porArchivo.getValue("Los Kjarkas - Llorando se fue.opus")
    assertEquals("Tonada/", opus.rutaRelativa)
    assertEquals(2.0, opus.duracionMs / 1000.0, 0.03)
    assertEquals("Tonada/Cumbias/Viejas/", porArchivo.getValue("tono.mp3").rutaRelativa)
    assertEquals(i.musica.resolve("Cumbias/Viejas/tono.mp3").path, i.t.carpeta.rutaDe(porArchivo.getValue("tono.mp3")).toString())
  }

  @Test
  fun `uno que no se puede abrir se ve con su nombre`() {
    i.musica.mkdirs()
    i.musica.resolve("Pastor López - Lloró mi corazón.mp3").writeText("dañado")
    i.t.empezar()
    esperar("que se vea") { titulos() == listOf("Lloró mi corazón") }
    assertEquals("Pastor López", i.canciones().single().artista)
  }

  @Test
  fun `el iPhone le cambia la direccion a la carpeta y todo sigue igual`() {
    i.abrirCon("a", "b")
    val antes = i.canciones()
    runBlocking { i.t.biblioteca.alternarFavorita(antes.first().id) }
    val otra = File(i.raiz.path + "-otra")
    i.cerrar(borrar = false)
    assertTrue(i.raiz.renameTo(otra))
    i = IphoneDeMentira(otra)
    i.t.empezar()
    esperar("leerla otra vez") { i.canciones().size == 2 }
    assertEquals(antes.map { it.id }, i.canciones().map { it.id })
    assertTrue(i.canciones().first().favorita)
    assertTrue(File(i.t.carpeta.rutaDe(i.canciones().first()).toString()).exists())
  }

  @Test
  fun `lo que se pone en Archivos aparece al volver`() {
    i.abrirCon("a")
    i.poner("wav", "nueva")
    i.t.volvio()
    esperar("que aparezca") { titulos() == listOf("a", "nueva") }
  }

  @Test
  fun `lo que baja la cuenta queda en la carpeta aunque haya otro con ese nombre`() = runBlocking {
    i.abrirCon("a")
    val bajado = i.raiz.resolve("bajado").apply { writeText("otra cosa") }
    val puesto = i.t.carpeta.guardar("id", "a.wav", bajado.okio())
    assertEquals("Tonada/", puesto.rutaRelativa)
    assertTrue(puesto.nombreArchivo != "a.wav" && puesto.nombreArchivo.endsWith(".wav"), puesto.nombreArchivo)
    assertFalse(bajado.exists())
    val a = i.canciones().single()
    assertContentEquals(i.musica.resolve("a.wav").readBytes(), assertNotNull(i.t.carpeta.abrir(a)).buffer().use { it.readByteArray() })
    assertNull(i.t.carpeta.abrir(a.copy(nombreArchivo = "no-esta.wav")))
  }

  // ---------- La papelera ----------

  @Test
  fun `la eliminada sale de la cola y al recuperarla vuelve igual`() = runBlocking {
    i.abrirCon("a", "b")
    val a = i.canciones().first()
    i.t.biblioteca.alternarFavorita(a.id)
    val lista = i.t.biblioteca.crearLista("Mía")
    i.t.biblioteca.agregarALista(lista.id, i.canciones().map { it.id })
    i.t.reproductor.tocar(i.canciones(), 0).join()

    assertTrue(i.t.papelera.eliminar(a))
    assertFalse(i.musica.resolve("a.wav").exists())
    esperar("que ya no salga") { titulos() == listOf("b") }
    assertEquals("b", i.sonido.abiertas.last())
    assertEquals(listOf("a"), i.t.papelera.eliminadas.value.map { it.titulo })

    assertEquals("a", i.t.papelera.recuperar(a.id))
    esperar("que vuelva") { titulos() == listOf("a", "b") }
    assertEquals(a.id, i.canciones().first().id)
    assertTrue(i.canciones().first().favorita)
    esperar("que esté en su lista") { i.t.biblioteca.vista.value!!.listas.single().canciones.map { it.titulo } == listOf("a", "b") }
    assertTrue(i.t.papelera.eliminadas.value.isEmpty())
    assertNull(i.t.papelera.recuperar(a.id))
  }

  @Test
  fun `si su carpeta ya no esta vuelve a la de Tonada`() = runBlocking {
    i.poner("wav", "a", "Rock")
    i.t.empezar()
    esperar("leer la carpeta") { i.canciones().size == 1 }
    val a = i.canciones().single()
    assertTrue(i.t.papelera.eliminar(a))
    i.musica.resolve("Rock").deleteRecursively()
    assertEquals("a", i.t.papelera.recuperar(a.id))
    assertTrue(i.musica.resolve("a.wav").exists())
    esperar("que vuelva la misma") { i.canciones().singleOrNull()?.id == a.id }
  }

  @Test
  fun `a la semana se borra del todo y si el archivo no esta no se pierde nada`() = runBlocking {
    i.abrirCon("a", "b")
    val (a, b) = i.canciones()
    assertTrue(i.t.papelera.eliminar(a))
    val semana = 7 * 24 * 60 * 60 * 1000L
    Papelera(i.t.apple.disco, i.t.apple.lugares.datos / "papelera", i.t.carpeta, i.t.biblioteca, ahora = { System.currentTimeMillis() + semana }) {}.purgar()
    i.t.papelera.purgar()
    assertTrue(i.t.papelera.eliminadas.value.isEmpty())
    assertTrue(i.datos.resolve("papelera").list().orEmpty().isEmpty())

    assertTrue(i.musica.resolve("b.wav").delete())
    assertFalse(i.t.papelera.eliminar(b))
    assertTrue(i.t.papelera.eliminadas.value.isEmpty())
  }

  // ---------- Lo que llega de otras apps ----------

  private fun aviso() = runBlocking { withTimeout(10_000) { i.t.avisos.first() } }

  @Test
  fun `un audio que manda otra app queda en tu musica y sale del buzon`() {
    i.abrirCon("a")
    val buzon = i.poner("mp3", "Aniceto Molina - El campanero", Carpeta.BUZON)
    // El iPhone avisa y, a la vez, Tonada lo ve en el buzón: no puede quedar dos veces.
    i.t.llegaron(listOf(buzon.okio()))
    i.t.volvio()
    val a = aviso()
    assertTrue(a.texto.startsWith("Agregada a tu música: «"), a.texto)
    esperar("que aparezca") { i.canciones().size == 2 }
    val nueva = i.canciones().single { it.nombreArchivo.startsWith("Aniceto") }
    assertEquals(listOf(nueva.id), a.escuchar)
    esperar("que salga del buzón") { !buzon.exists() }
    assertEquals(setOf("a.wav", "Aniceto Molina - El campanero.mp3"), i.musica.listFiles()!!.filter { it.isFile }.map { it.name }.toSet())
  }

  @Test
  fun `lo que quedo en el buzon se guarda al abrir`() {
    i.poner("mp3", "olvidada", Carpeta.BUZON)
    i.t.empezar()
    esperar("que aparezca") { i.canciones().size == 1 }
    assertEquals("Tonada/", i.canciones().single().rutaRelativa)
  }

  @Test
  fun `lo prestado no se borra y lo repetido o lo que no es audio se dice`() {
    i.abrirCon("a")
    val prestada = i.raiz.resolve("otra-app/copia de a.wav").apply { parentFile.mkdirs() }
    i.musica.resolve("a.wav").copyTo(prestada)
    var devueltos = false
    i.t.llegaron(listOf(prestada.okio())) { devueltos = true }
    assertEquals("«a» ya estaba en tu música", aviso().texto)
    esperar("que se devuelva") { devueltos }
    assertTrue(prestada.exists())
    assertEquals(1, i.canciones().size)

    i.t.llegaron(listOf(i.raiz.resolve("foto.jpg").apply { writeText("foto") }.okio()))
    assertEquals("Eso que compartiste no es un audio.", aviso().texto)
    i.t.llegaron(listOf(i.raiz.resolve("malo.mp3").apply { writeText("dañado") }.okio()))
    assertEquals("Ese audio no se puede reproducir en este iPhone.", aviso().texto)
  }

  @Test
  fun `sin espacio no se guarda`() = runBlocking {
    i.cerrar()
    i = IphoneDeMentira(libre = 1_000)
    val r = DeAfuera(i.t.apple.disco, i.t.apple.lugares.deRepuesto, i.t.carpeta, i.t.biblioteca).guardar(listOf(sonidoSuelto()))
    assertEquals(listOf<Llegada>(Llegada.SinEspacio), r.llegadas)
    assertTrue(i.musica.list().orEmpty().isEmpty())
  }

  private fun sonidoSuelto() = i.raiz.resolve("de afuera.wav").also { a -> io.github.camilo13.tonada.iphone.audio.sonido("wav").toFile().copyTo(a) }.okio()

  // ---------- La cola ----------

  @Test
  fun `sigue sola con la otra y al abrir vuelve a donde iba`() {
    i.abrirCon("a", "b", "c")
    runBlocking { i.t.reproductor.tocar(i.canciones(), 0, "Todas").join() }
    assertEquals(listOf("a"), i.sonido.abiertas)
    i.sonido.terminar()
    esperar("que siga la b") { i.sonido.abiertas == listOf("a", "b") }
    // Una que no se puede oír se salta.
    i.sonido.fallar()
    esperar("que siga la c") { i.sonido.abiertas == listOf("a", "b", "c") }
    i.sonido.posicionMs = 1_500
    runBlocking { i.t.reproductor.playPausa().join() }
    val raiz = i.raiz
    i.cerrar(borrar = false)
    i = IphoneDeMentira(raiz)
    i.t.empezar()
    esperar("que se acuerde") { i.t.reproductor.estado.value.cola.idActual != null }
    assertEquals("c", actual()?.titulo)
    assertEquals(1_500, i.t.reproductor.posicionMs)
    assertFalse(i.sonido.sonando)
  }

  private fun actual(): Cancion? = i.t.reproductor.estado.value.cola.idActual?.let { i.t.biblioteca.cancion(it) }
}
