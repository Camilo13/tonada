package io.github.camilo13.tonada.pc.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.ui.TemaTonada
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image
import org.jetbrains.skiko.MainUIDispatcher

/**
 * Dibuja cada página de la ventana, sin abrir ninguna, y deja la foto en pc/build/capturas para
 * mirarla. Con -Dtonada.musica=… usa esa carpeta en vez de los tonos de prueba.
 */
@OptIn(ExperimentalPathApi::class)
abstract class ConFotos {
  protected val raiz: Path = Files.createTempDirectory("tonada-ventana")
  protected val fotos: Path = Path.of("build/capturas").createDirectories()

  @AfterTest fun borrar() = raiz.deleteRecursively()

  protected fun foto(t: TonadaPc, nombre: String, pagina: Pagina, a: Apariencia = Apariencia(), ancho: Int = 1180, alto: Int = 760, buscado: String = "", y: EstadoDeVentana.() -> Unit = {}) {
    val alAbrir: EstadoDeVentana.() -> Unit = {
      ir(pagina)
      busqueda = buscado
      y()
    }
    dibujar(ancho, alto, { TemaTonada(a) { Ventana(t, a, alAbrir) } }) { escena ->
      var imagen: Image = escena.render()
      // Unos cuadros más, para que lleguen las carátulas.
      for (i in 1..if (buscado.isEmpty()) 12 else 30) {
        delay(40)
        imagen = escena.render(i * 40_000_000L)
      }
      val png = checkNotNull(imagen.encodeToData()).bytes
      assertTrue(png.size > 5_000, "$nombre salió vacía")
      fotos.resolve("$nombre.png").writeBytes(png)
    }
  }

  /**
   * En el hilo de la ventana, como en la app de verdad: Compose no se puede tocar desde varios, y lo que deja para un
   * momento después lo hace ahí.
   */
  protected fun dibujar(ancho: Int, alto: Int, contenido: @Composable () -> Unit, usar: suspend (ImageComposeScene) -> Unit) = runBlocking(MainUIDispatcher) {
    val escena = ImageComposeScene(ancho, alto, Density(1f), MainUIDispatcher, contenido)
    val dibujada = runCatching { usar(escena) }
    // Si algo ya falló, cerrar suele fallar también: que no tape lo primero.
    val alCerrar = runCatching { escena.close() }
    dibujada.onFailure { e -> alCerrar.exceptionOrNull()?.let(e::addSuppressed) }.getOrThrow()
    alCerrar.getOrThrow()
  }
}
