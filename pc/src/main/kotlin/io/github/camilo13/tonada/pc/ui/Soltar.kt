package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.pc.sistema.comoRuta
import io.github.camilo13.tonada.ui.Iconos
import java.nio.file.Path

/** Los archivos y las carpetas que se arrastran a la ventana van a [guardar]. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun RecibeArchivos(guardar: (List<Path>) -> Unit, contenido: @Composable () -> Unit) {
  var encima by remember { mutableStateOf(false) }
  val alGuardar by rememberUpdatedState(guardar)
  val destino = remember {
    object : DragAndDropTarget {
      override fun onEntered(event: DragAndDropEvent) {
        encima = true
      }

      override fun onExited(event: DragAndDropEvent) {
        encima = false
      }

      override fun onEnded(event: DragAndDropEvent) {
        encima = false
      }

      override fun onDrop(event: DragAndDropEvent): Boolean {
        val archivos = event.dragData() as? DragData.FilesList ?: return false
        alGuardar(archivos.readFiles().mapNotNull(::comoRuta))
        return true
      }
    }
  }
  Box(Modifier.fillMaxSize().dragAndDropTarget({ it.dragData() is DragData.FilesList }, destino)) {
    contenido()
    if (encima) SueltaAqui()
  }
}

@Composable
internal fun SueltaAqui() {
  val colores = MaterialTheme.colorScheme
  Box(Modifier.fillMaxSize().background(colores.background.copy(alpha = 0.88f)).border(3.dp, colores.primary), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(Iconos.descargar, null, Modifier.size(48.dp), tint = colores.primary)
      Text("Suelta para guardar en tu música", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colores.onBackground)
      Text("Quedan en la carpeta Tonada, dentro de tu música", color = colores.onSurfaceVariant)
    }
  }
}
