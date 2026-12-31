package io.github.camilo13.tonada.pc

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Eliminar y recuperar, con archivos de verdad en una carpeta aparte. */
@OptIn(ExperimentalPathApi::class)
class PapeleraTest {
  private val raiz: Path = Files.createTempDirectory("tonada-papelera")
  private val musica = raiz.resolve("musica")
  private val datos = raiz.resolve("datos").createDirectories()
  private val t by lazy { TonadaPc(datos, musica) { ParlantesDeMentira(msPorPedazo = 20) } }

  @AfterTest
  fun borrar() {
    runBlocking { t.terminar() }
    raiz.deleteRecursively()
  }

  private fun canciones() = t.biblioteca.vista.value?.porTitulo.orEmpty()

  private fun abrirCon(vararg nombres: String) {
    for (n in nombres) poner("wav", musica.resolve("Rock"), n)
    t.empezar()
    esperar("leer la carpeta") { canciones().size == nombres.size }
  }

  @Test
  fun `la eliminada sale de la cola y al recuperarla vuelve igual`() = runBlocking {
    abrirCon("a", "b")
    val a = canciones().first()
    t.biblioteca.alternarFavorita(a.id)
    val lista = t.biblioteca.crearLista("Mía")
    t.biblioteca.agregarALista(lista.id, canciones().map { it.id })
    t.reproductor.tocar(canciones(), 0).join()

    assertEquals(ComoSeElimino.LISTA, t.papelera.eliminar(a))
    assertFalse(musica.resolve("Rock/a.wav").exists())
    esperar("que ya no salga") { canciones().map { it.titulo } == listOf("b") }
    assertEquals(listOf(canciones().single().id), t.reproductor.estado.value.cola.ids)
    assertEquals(listOf("a"), t.papelera.eliminadas.value.map { it.datos.titulo })

    assertTrue(t.papelera.recuperar(a.id))
    esperar("que vuelva") { canciones().size == 2 }
    val otraVez = canciones().first()
    assertEquals(a.id, otraVez.id)
    assertTrue(otraVez.favorita)
    assertEquals(a.rutaRelativa, otraVez.rutaRelativa)
    esperar("que esté en su lista") { t.biblioteca.vista.value!!.listas.single().canciones.map { it.titulo } == listOf("a", "b") }
    assertTrue(t.papelera.eliminadas.value.isEmpty())
    assertTrue(datos.resolve("papelera").listDirectoryEntries().isEmpty())
  }

  @Test
  fun `si su carpeta ya no esta vuelve a la de Tonada`() = runBlocking {
    abrirCon("a")
    val a = canciones().single()
    assertEquals(ComoSeElimino.LISTA, t.papelera.eliminar(a))
    musica.resolve("Rock").deleteRecursively()
    assertTrue(t.papelera.recuperar(a.id))
    assertTrue(musica.resolve("Tonada/a.wav").exists())
    esperar("que vuelva la misma") { canciones().singleOrNull()?.id == a.id }
  }

  @Test
  fun `eliminar del todo no guarda nada`() = runBlocking {
    abrirCon("a", "b")
    assertEquals(ComoSeElimino.LISTA, t.papelera.eliminar(canciones().first(), delTodo = true))
    assertFalse(musica.resolve("Rock/a.wav").exists())
    assertTrue(t.papelera.eliminadas.value.isEmpty())
    assertFalse(t.papelera.recuperar("no-esta"))
  }

  @Test
  fun `a la semana se borra del todo`() = runBlocking {
    abrirCon("a", "b")
    for (c in canciones()) t.papelera.eliminar(c)
    val vieja = datos.resolve("papelera").listDirectoryEntries().first { "titulo=a" in it.resolve("datos.properties").readText() }
    val hace = System.currentTimeMillis() - 7 * 24 * 60 * 60_000L
    vieja.resolve("datos.properties").let { d -> d.writeText(d.readText().replace(Regex("eliminada=\\d+"), "eliminada=$hace")) }
    t.papelera.purgar()
    assertEquals(listOf("b"), t.papelera.eliminadas.value.map { it.datos.titulo })
    assertFalse(vieja.exists())
  }

  @Test
  fun `una que ya no estaba no se puede eliminar`() = runBlocking {
    abrirCon("a")
    val a = canciones().single()
    musica.resolve("Rock/a.wav").toFile().delete()
    assertEquals(ComoSeElimino.NO_SE_PUDO, t.papelera.eliminar(a))
    assertTrue(t.papelera.eliminadas.value.isEmpty())
  }
}
