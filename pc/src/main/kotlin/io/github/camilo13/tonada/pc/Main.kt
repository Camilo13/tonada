package io.github.camilo13.tonada.pc

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import io.github.camilo13.tonada.pc.ui.Aplicacion
import io.github.camilo13.tonada.pc.ui.iconoDeVentana
import io.github.camilo13.tonada.ui.FONDO_ENTRADA
import java.awt.Dimension
import java.security.KeyPairGenerator
import javax.net.ssl.SSLContext
import javax.swing.JOptionPane
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import org.schabi.newpipe.extractor.utils.JavaScript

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
      remember {
        window.minimumSize = Dimension(760, 520)
        // Mientras se dibuja el primer cuadro: el fondo de la entrada, y no un destello blanco.
        window.background = java.awt.Color(FONDO_ENTRADA.toArgb())
      }
      Aplicacion(tonada)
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
      // Lo que usa Google para hablar seguro. Sin el módulo jdk.crypto.ec, Java no avisa: solo falla al conectar.
      check(SSLContext.getDefault().supportedSSLParameters.cipherSuites.any { "ECDHE" in it }) { "No puede hablar con Google" }
      KeyPairGenerator.getInstance("EC").generateKeyPair()
      // El lector de YouTube resuelve sus cuentas con un poco de JavaScript.
      check(JavaScript.run("function doble(a) { return a + a }", "doble", "si") == "sisi") { "No puede leer YouTube" }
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
