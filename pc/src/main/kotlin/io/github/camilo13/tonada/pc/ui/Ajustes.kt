package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.pc.VERSION
import io.github.camilo13.tonada.reglas.Acento
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.ui.LocalTemaClaro
import io.github.camilo13.tonada.ui.PanelDeCuenta
import java.io.File
import javax.swing.JFileChooser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Ajustes(a: Apariencia, vista: Vista) {
  val v = LocalVentana.current
  val p = v.tonada.preferencias
  val alcance = rememberCoroutineScope()
  val carpeta by v.tonada.carpeta.collectAsState(null)
  val claro = LocalTemaClaro.current
  Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 36.dp, vertical = 24.dp).widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
    Text("Ajustes", fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Parte("Tu música", "Tonada muestra lo que hay en esta carpeta, y se entera sola cuando cambia.") {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(carpeta?.toString().orEmpty(), Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold)
        BotonDeCarpeta(carpeta?.toString())
      }
      Text("${resumen(vista.canciones)} · ${formatoTamano(vista.tamanoTotal)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Parte("Tu cuenta") { PanelDeCuenta(v.tonada.cuenta, p, conDatosMoviles = false) }
    Parte("Internet", "Lo que oyes de internet se guarda un tiempo, hasta 300 MB, para que repetirlo no gaste internet. Pasado eso se borra solo lo más viejo.") {
      LoQueSono()
      InicioConInternet()
    }
    Parte("Cómo se ve") {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (t in Tema.entries) FilterChip(a.tema == t, { alcance.launch { p.ponerTema(t) } }, { Text(t.nombre) })
      }
    }
    Parte("Color") {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (c in Acento.entries) {
          val elegido = a.acento == c
          Box(
            Modifier.size(38.dp)
              .clip(CircleShape)
              .border(2.dp, if (elegido) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
              .clickable { alcance.launch { p.ponerAcento(c) } }
              .semantics { contentDescription = c.nombre }
              .padding(5.dp)
              .clip(CircleShape)
              .background(Color(if (claro) c.claro else c.oscuro))
          )
        }
      }
    }
    Parte("Tamaño de la letra") {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (l in TamanoLetra.entries) FilterChip(a.letra == l, { alcance.launch { p.ponerLetra(l) } }, { Text(l.nombre) })
      }
    }
    Parte("El teclado") {
      Text("Espacio: oír o pausar. Ctrl y las flechas ← →: anterior y siguiente. Ctrl y ↑ ↓: el volumen. Alt y ←: la página de antes.")
      Nota("Las teclas de música del teclado funcionan aunque la ventana esté atrás.")
    }
    Parte("Guardar tus archivos") {
      Text("Arrastra canciones o carpetas a la ventana y quedan en tu música. También puedes abrir una con Tonada desde el administrador de archivos: suena de una vez, sin guardarla.")
    }
    Parte("Acerca de") {
      Text("Tonada $VERSION para computador. Software libre, con licencia GPL-3.0.")
      Nota("Cuando hay una versión nueva sale un botón a la izquierda, encima de Ajustes. Tu música, tus ♥ y tus listas se quedan.")
    }
  }
}

@Composable
private fun Parte(titulo: String, ayuda: String? = null, contenido: @Composable ColumnScope.() -> Unit) {
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    if (ayuda != null) Text(ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
    contenido()
  }
}

/** Apagado, el Inicio no le pide nada a YouTube Music. */
@Composable
private fun InicioConInternet() {
  val v = LocalVentana.current
  val alcance = rememberCoroutineScope()
  val prendido = v.ajustesEnLinea.collectAsState().value?.inicio ?: return
  Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Column(Modifier.weight(1f)) {
      Text("Mezclas y Explorar en el Inicio", fontWeight = FontWeight.SemiBold)
      Text(if (prendido) INICIO_PRENDIDO else "Apagado: el Inicio muestra solo lo de tu computador y no le pide nada a YouTube Music.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(prendido, { alcance.launch { v.tonada.preferencias.ponerInicioConInternet(it) } })
  }
}

private const val INICIO_PRENDIDO =
  "Con internet, el Inicio trae mezclas hechas con lo que más escuchas y Explorar. Para eso busca en YouTube Music, sin cuenta, el artista y el nombre de algunas de tus canciones; nada más sale del computador."

@Composable
private fun LoQueSono() {
  val audios = LocalVentana.current.tonada.audios
  val alcance = rememberCoroutineScope()
  var ocupa by remember { mutableStateOf<Long?>(null) }
  LaunchedEffect(Unit) { ocupa = withContext(Dispatchers.IO) { audios.ocupa() } }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val o = ocupa ?: return@Row
    Text(if (o == 0L) "Ahora no ocupa nada." else "Ahora ocupa ${formatoTamano(o)}.")
    if (o > 0) {
      OutlinedButton(
        onClick = {
          alcance.launch {
            ocupa = withContext(Dispatchers.IO) {
              audios.borrarTodo()
              audios.ocupa()
            }
          }
        }
      ) {
        Text("Borrar")
      }
    }
  }
}

@Composable
fun BotonDeCarpeta(actual: String?) {
  val v = LocalVentana.current
  val alcance = rememberCoroutineScope()
  OutlinedButton(
    onClick = {
      alcance.launch {
        val elegida = withContext(Dispatchers.Main) { elegirCarpeta(actual) }
        if (elegida != null) v.tonada.preferencias.ponerCarpeta(elegida)
      }
    }
  ) {
    Text("Elegir otra carpeta")
  }
}

private fun elegirCarpeta(actual: String?): String? {
  val ventana = JFileChooser(actual?.let(::File))
  ventana.dialogTitle = "Elige la carpeta de tu música"
  ventana.approveButtonText = "Elegir"
  ventana.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
  return if (ventana.showDialog(null, "Elegir") == JFileChooser.APPROVE_OPTION) ventana.selectedFile.absolutePath else null
}
