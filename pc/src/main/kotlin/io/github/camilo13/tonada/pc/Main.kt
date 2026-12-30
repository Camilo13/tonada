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
import io.github.camilo13.tonada.pc.ui.Ventana
import io.github.camilo13.tonada.pc.ui.iconoDeVentana
import io.github.camilo13.tonada.ui.TemaTonada
import java.awt.Dimension
import javax.swing.JOptionPane
import kotlinx.coroutines.runBlocking

/** La versión que se instaló, o «0.0-dev» si se corre desde el código. */
val VERSION: String = System.getProperty("tonada.version") ?: "0.0-dev"

fun main() {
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
