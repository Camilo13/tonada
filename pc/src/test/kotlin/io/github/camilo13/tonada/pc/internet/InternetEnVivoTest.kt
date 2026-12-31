package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.reglas.DeUnEnlace
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.loQueTraeElEnlace
import io.github.camilo13.tonada.reproductor.ParaSonar
import io.github.camilo13.tonada.reproductor.Reproductor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import java.nio.file.Files
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/**
 * Con YouTube y Spotify de verdad, solo con TONADA_EN_VIVO=1: busca, oye, adelanta y guarda. Son 2
 * lecturas de YouTube (se bloquea cerca de 8 seguidas): no correrla muchas veces.
 */
@OptIn(ExperimentalPathApi::class)
class InternetEnVivoTest {
  @Test
  fun `busca, suena, se adelanta y se guarda`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val raiz = Files.createTempDirectory("tonada-en-vivo")
    val musica = raiz.resolve("musica").createDirectories()
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica) { ParlantesDeMentira(msPorPedazo = 20) }
    fun reloj(que: String, hacer: () -> Unit) {
      val antes = System.nanoTime()
      hacer()
      println("$que: ${(System.nanoTime() - antes) / 1_000_000} ms")
    }
    try {
      runBlocking {
        val oye = launch { t.bajadas.avisos.collect { println("Aviso: ${it.texto}") } }
        val oye2 = launch { t.reproductor.mensajes.collect { println("Reproductor: $it") } }
        launch(Dispatchers.IO) {
            t.empezar()
            esperar("leer la carpeta") { t.biblioteca.vista.value != null }
            assertTrue(t.internet.hayRed())
            lateinit var una: EnInternet
            reloj("Buscar") { una = t.internet.buscador.buscar("carlos vives la gota fria", TipoDeBusqueda.CANCIONES).canciones.first() }
            println(una)
            val imagen = assertNotNull(una.imagen)
            assertTrue(t.internet.caratula(imagen).size > 1_000)
            t.reproductor.tocarDeInternet(listOf(ParaSonar(una)), 0)
            reloj("Empezar a sonar") { esperar("que suene", 20_000) { t.reproductor.posicionMs > 0 } }
            val lejos = una.duracionMs * 3 / 4
            t.reproductor.irA(lejos)
            reloj("Adelantar") { esperar("que siga desde ahí", 20_000) { t.reproductor.posicionMs in lejos + 1..una.duracionMs } }
            t.bajadas.guardar(listOf(EnFila(una.id, una.titulo)))
            reloj("Guardarla") { esperar("que se guarde", 60_000) { t.biblioteca.vista.value!!.canciones.size == 1 } }

            // Una canción de Spotify por su enlace: se busca en YouTube Music y se guarda.
            val enlace = (loQueTraeElEnlace("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC") as DeUnEnlace.DeSpotify).enlace
            val c = t.internet.deSpotify(enlace).canciones.single()
            println(c)
            t.bajadas.guardar(listOf(EnFila(idDeSpotify(c.id), c.titulo, c)))
            reloj("Guardar la de Spotify") { esperar("la de Spotify", 60_000) { t.biblioteca.vista.value!!.canciones.size == 2 } }

            for ((archivo, dura) in musica.resolve("Tonada").listDirectoryEntries().sortedBy { Files.getLastModifiedTime(it) }.zip(listOf(una.duracionMs, c.duracionMs))) {
              val e = assertNotNull(leerEtiquetas(archivo))
              println("${archivo.name}: ${archivo.fileSize() / 1024} KB, ${e.duracionMs} ms, «${e.titulo}» de ${e.artista}")
              assertTrue(abs(e.duracionMs - dura) < 3_000, "Debía durar $dura")
              assertTrue(assertNotNull(leerCaratula(archivo)).size > 10_000)
            }
            assertEquals(2, t.biblioteca.vista.value!!.canciones.size)
          }
          .join()
        oye.cancel()
        oye2.cancel()
      }
    } finally {
      runBlocking { t.terminar() }
      raiz.deleteRecursively()
    }
  }
}
