package io.github.camilo13.tonada.pc

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.deleteRecursively
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.setLastModifiedTime
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalPathApi::class)
class CarpetaDeMusicaTest {
  private val raiz: Path = Files.createTempDirectory("tonada-musica")

  @AfterTest fun borrar() = raiz.deleteRecursively()

  @Test
  fun `lee la carpeta y las de adentro y se salta lo que no es musica`() = runBlocking {
    poner("opus", raiz.resolve("Tonada"), "una")
    poner("wav", raiz.resolve("Rock/Álbum"), "Los Tales - La buena")
    poner("mp3", raiz.resolve(".oculta"), "no")
    raiz.resolve("Rock/leeme.txt").writeText("hola")
    raiz.resolve("rota.mp3").writeText("no soy un mp3")
    val hay = assertNotNull(CarpetaDeMusica(flowOf(raiz)).leer()).sortedBy { it.nombreArchivo }
    assertEquals(listOf("Los Tales - La buena.wav", "una.opus"), hay.map { it.nombreArchivo })
    // Sin etiquetas, el nombre del archivo dice el artista y el título.
    assertEquals("La buena" to "Los Tales", hay[0].titulo to hay[0].artista)
    assertEquals("Canción" to "Ñandú", hay[1].titulo to hay[1].artista)
    assertEquals(3, hay[1].pista)
    assertNull(hay[1].numero)
  }

  @Test
  fun `al abrir de nuevo no relee lo que no cambio`() = runBlocking {
    val donde = raiz.resolve("ya-leido")
    val una = poner("opus", raiz.resolve("m"), "una")
    raiz.resolve("m/rota.mp3").writeText("no soy un mp3")
    val antes = CarpetaDeMusica(flowOf(raiz.resolve("m")), LoYaLeido(donde)).leer()
    // El mismo tamaño y la misma fecha, pero ya no es un audio: si lo abriera, no saldría.
    val fecha = una.getLastModifiedTime()
    una.writeBytes(ByteArray(una.fileSize().toInt()))
    una.setLastModifiedTime(fecha)
    assertEquals(antes, CarpetaDeMusica(flowOf(raiz.resolve("m")), LoYaLeido(donde)).leer())
    assertEquals(1, antes?.size)
    // Cambió: se lee de nuevo. Y si lo guardado se daña, también.
    poner("mp3", raiz.resolve("m"), "otra")
    una.setLastModifiedTime(FileTime.fromMillis(0))
    assertEquals(listOf("otra.mp3"), CarpetaDeMusica(flowOf(raiz.resolve("m")), LoYaLeido(donde)).leer()?.map { it.nombreArchivo })
    donde.writeText("basura")
    assertEquals(1, CarpetaDeMusica(flowOf(raiz.resolve("m")), LoYaLeido(donde)).leer()?.size)
  }

  @Test
  fun `si la carpeta no esta no se sabe nada, que no es lo mismo que vacia`() = runBlocking {
    assertNull(CarpetaDeMusica(flowOf(raiz.resolve("disco-desconectado"))).leer())
    assertEquals(emptyList(), CarpetaDeMusica(flowOf(raiz)).leer())
  }

  @Test
  fun `se entera de lo que llega y de lo que se borra`() = runBlocking {
    val carpeta = CarpetaDeMusica(flowOf(raiz))
    var avisos = 0
    val oyendo = carpeta.cambios().onEach { avisos++ }.launchIn(CoroutineScope(Dispatchers.Default))
    esperar("el primer aviso") { avisos >= 1 }
    Thread.sleep(300)
    val nueva = poner("flac", raiz.resolve("nueva").createDirectories(), "x")
    esperar("el aviso de la carpeta nueva") { avisos >= 2 }
    assertEquals(1, carpeta.leer()?.size)
    val antes = avisos
    Thread.sleep(300)
    nueva.deleteExisting()
    esperar("el aviso de la que se borró") { avisos > antes }
    assertEquals(0, carpeta.leer()?.size)
    oyendo.cancel()
  }

  @Test
  fun `la carpeta de musica que dice Linux`() {
    val casa = Path.of("/home/ana")
    assertEquals(Path.of("/home/ana/Música"), carpetaDeMusicaEn(listOf("# x", "XDG_MUSIC_DIR=\"\$HOME/Música\""), casa))
    assertNull(carpetaDeMusicaEn(listOf("XDG_MUSIC_DIR=\"\$HOME/\""), casa))
    assertNull(carpetaDeMusicaEn(emptyList(), casa))
  }
}
