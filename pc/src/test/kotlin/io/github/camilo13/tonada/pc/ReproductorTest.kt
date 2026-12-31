package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.pc.audio.BYTES_POR_MUESTRA
import io.github.camilo13.tonada.pc.audio.FRECUENCIA
import io.github.camilo13.tonada.reglas.Modo
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteExisting
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val BYTES_POR_MS = FRECUENCIA * BYTES_POR_MUESTRA / 1000

/** La app entera sin ventana ni parlantes: una carpeta de verdad, la base de verdad y el sonido a ninguna parte. */
@OptIn(ExperimentalPathApi::class)
class ReproductorTest {
  private val raiz: Path = Files.createTempDirectory("tonada-app")
  private val musica = raiz.resolve("musica")
  private val datos = Files.createDirectories(raiz.resolve("datos"))
  private val abiertas = mutableListOf<TonadaPc>()

  @AfterTest
  fun borrar() {
    runBlocking { abiertas.forEach { it.terminar() } }
    raiz.deleteRecursively()
  }

  private fun abrir(salida: ParlantesDeMentira): TonadaPc {
    val t = TonadaPc(datos, musica) { salida }.also { abiertas += it }
    t.empezar()
    return t
  }

  private fun tres() {
    for (n in listOf("a", "b", "c")) poner("wav", musica, n)
  }

  private fun TonadaPc.canciones() = biblioteca.vista.value?.porTitulo.orEmpty()

  private val TonadaPc.suena: String?
    get() = reproductor.estado.value.cola.idActual?.let { biblioteca.cancion(it) }?.titulo

  @Test
  fun `pasa sola a la siguiente y al terminar queda en la primera en pausa`() {
    tres()
    val salida = ParlantesDeMentira()
    val t = abrir(salida)
    esperar("leer la carpeta") { t.canciones().size == 3 }
    t.reproductor.tocar(t.canciones(), 1)
    esperar("empezar") { t.reproductor.estado.value.sonando }
    esperar("terminar la cola") { !t.reproductor.estado.value.sonando }
    assertEquals("a", t.suena)
    // Sonaron la b y la c completas: 4 segundos.
    assertTrue(salida.bytes / BYTES_POR_MS in 3_950..4_050, "Sonaron ${salida.bytes / BYTES_POR_MS} ms")
    esperar("que se callen los parlantes") { !salida.sonando }
  }

  @Test
  fun `una que ya no esta se salta`() {
    tres()
    val t = abrir(ParlantesDeMentira(msPorPedazo = 20))
    esperar("leer la carpeta") { t.canciones().size == 3 }
    val cs = t.canciones()
    musica.resolve("a.wav").deleteExisting()
    t.reproductor.tocar(cs, 0)
    esperar("pasar a la b") { t.suena == "b" && t.reproductor.estado.value.sonando }
  }

  @Test
  fun `al abrir de nuevo sigue donde iba`() {
    tres()
    val t = abrir(ParlantesDeMentira(msPorPedazo = 20))
    esperar("leer la carpeta") { t.canciones().size == 3 }
    t.reproductor.tocar(t.canciones(), 1, modo = Modo.REPETIR_TODO)
    esperar("empezar la b") { t.suena == "b" && t.reproductor.posicionMs > 100 }
    t.reproductor.playPausa()
    esperar("la pausa") { !t.reproductor.estado.value.sonando }
    t.reproductor.irA(1_200)
    t.reproductor.ponerVolumen(35)
    esperar("adelantar") { t.reproductor.posicionMs in 1_100..1_300 }
    abiertas -= t
    runBlocking { t.terminar() }

    val otra = abrir(ParlantesDeMentira(msPorPedazo = 20))
    esperar("volver a la b") { otra.suena == "b" }
    val e = otra.reproductor.estado.value
    assertFalse(e.sonando)
    assertEquals(Modo.REPETIR_TODO, e.cola.modo)
    assertEquals(35, e.volumen)
    assertEquals(3, e.cola.ids.size)
    assertTrue(otra.reproductor.posicionMs in 1_100..1_300, "Quedó en ${otra.reproductor.posicionMs}")
  }

  @Test
  fun `apagar al terminar la cancion deja lista la que sigue`() {
    tres()
    val t = abrir(ParlantesDeMentira(msPorPedazo = 5))
    esperar("leer la carpeta") { t.canciones().size == 3 }
    t.reproductor.tocar(t.canciones(), 0)
    t.reproductor.apagarAlTerminar()
    esperar("parar en la b") { t.suena == "b" && !t.reproductor.estado.value.sonando }
    assertFalse(t.reproductor.estado.value.apagado.activo)
  }

  @Test
  fun `cuenta una escucha cuando ya se oyo la mitad`() {
    tres()
    val t = abrir(ParlantesDeMentira(msPorPedazo = 50))
    esperar("leer la carpeta") { t.canciones().size == 3 }
    t.reproductor.tocar(t.canciones(), 0, modo = Modo.REPETIR_UNA)
    esperar("contar la escucha") { t.canciones().first { it.titulo == "a" }.reproducciones >= 1 }
    assertEquals("a", t.biblioteca.vista.value?.recientes?.first()?.titulo)
  }

  @Test
  fun `las listas y los corazones quedan guardados aunque se borre y vuelva el archivo`() {
    tres()
    val t = abrir(ParlantesDeMentira())
    esperar("leer la carpeta") { t.canciones().size == 3 }
    val b = t.canciones().first { it.titulo == "b" }
    runBlocking {
      t.biblioteca.alternarFavorita(b.id)
      t.biblioteca.agregarALista(t.biblioteca.crearLista("Mía").id, listOf(b.id))
      musica.resolve("b.wav").deleteExisting()
      t.biblioteca.sincronizar()
    }
    esperar("que falte la b") { t.canciones().size == 2 }
    poner("wav", musica, "b")
    esperar("que vuelva la b") { t.canciones().size == 3 }
    assertEquals(listOf("b"), t.biblioteca.vista.value?.favoritas?.map { it.titulo })
    assertEquals(listOf("b"), t.biblioteca.vista.value?.listas?.single()?.canciones?.map { it.titulo })
  }
}
