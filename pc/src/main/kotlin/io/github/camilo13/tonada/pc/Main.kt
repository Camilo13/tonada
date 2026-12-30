package io.github.camilo13.tonada.pc

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import io.github.camilo13.tonada.pc.ui.Ventana
import io.github.camilo13.tonada.pc.ui.iconoDeVentana
import io.github.camilo13.tonada.ui.TemaTonada
import java.awt.Dimension
import javax.swing.JOptionPane
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking

/** La versión que se instaló, o «0.0-dev» si se corre desde el código. */
val VERSION: String = System.getProperty("tonada.version") ?: "0.0-dev"

fun main(args: Array<String>) {
  if ("--comprobar" in args) return comprobar()
  if (!Lugares.soyLaUnica()) {
    JOptionPane.showMessageDialog(null, "Tonada ya está abierta.", "Tonada", JOptionPane.INFORMATION_MESSAGE)
    return
  }
  val tonada = TonadaPc()
  tonada.empezar()
  application {
    val apariencia by tonada.preferencias.apariencia.collectAsState(null)
    val icono = remember { iconoDeVentana() }
    Window(
      onCloseRequest = {
        runBlocking { tonada.terminar() }
        exitApplication()
      },
      state = rememberWindowState(size = DpSize(1180.dp, 760.dp), position = WindowPosition.PlatformDefault),
      title = "Tonada",
      icon = icono,
      onPreviewKeyEvent = { tonada.teclado(it) },
    ) {
      window.minimumSize = Dimension(760, 520)
      // Hasta leer los ajustes (un instante) no se dibuja, para no mostrar otro color.
      apariencia?.let { a -> TemaTonada(a) { Ventana(tonada, a) } }
    }
  }
}

/**
 * Tonada --comprobar: arranca lo que la app ya armada necesita (Java, la base y FFmpeg) sin abrir la
 * ventana, y termina. Si falta algo, termina con error. Lo corre GitHub en cada sistema.
 */
private fun comprobar() {
  val carpeta = createTempDirectory("tonada-comprobar")
  try {
    val tonada = TonadaPc(carpeta, carpeta)
    runBlocking {
      check(tonada.biblioteca.vistaLista().canciones.isEmpty())
      check(leerEtiquetas(carpeta.resolve("no-existe.mp3")) == null)
      tonada.preferencias.guardarVolumen(50)
      check(tonada.preferencias.leerVolumen() == 50)
      tonada.terminar()
    }
    println("Tonada $VERSION está completa")
  } catch (e: Throwable) {
    e.printStackTrace()
    exitProcess(1)
  } finally {
    @OptIn(ExperimentalPathApi::class) carpeta.deleteRecursively()
  }
}
