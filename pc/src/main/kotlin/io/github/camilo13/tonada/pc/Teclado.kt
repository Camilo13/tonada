package io.github.camilo13.tonada.pc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** Si se está escribiendo en un campo: entonces la barra espaciadora es un espacio. */
object Escribiendo {
  var ahora by mutableStateOf(false)
}

/** Espacio: play o pausa. Ctrl con las flechas: anterior, siguiente y volumen. */
fun TonadaPc.teclado(e: KeyEvent): Boolean {
  if (e.type != KeyEventType.KeyDown) return false
  val volumen = reproductor.estado.value.volumen
  when {
    e.key == Key.MediaPlayPause || (e.key == Key.Spacebar && !e.isCtrlPressed && !Escribiendo.ahora) -> reproductor.playPausa()
    e.key == Key.MediaNext || (e.isCtrlPressed && e.key == Key.DirectionRight && !Escribiendo.ahora) -> reproductor.siguiente()
    e.key == Key.MediaPrevious || (e.isCtrlPressed && e.key == Key.DirectionLeft && !Escribiendo.ahora) -> reproductor.anterior()
    e.isCtrlPressed && e.key == Key.DirectionUp -> reproductor.ponerVolumen(volumen + 5)
    e.isCtrlPressed && e.key == Key.DirectionDown -> reproductor.ponerVolumen(volumen - 5)
    else -> return false
  }
  return true
}
