package io.github.camilo13.tonada.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.cuenta.Cuenta
import io.github.camilo13.tonada.cuenta.EstadoDeCuenta
import io.github.camilo13.tonada.cuenta.Fase
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.ReglasDeCuenta
import io.github.camilo13.tonada.cuenta.avance
import io.github.camilo13.tonada.cuenta.comoVa
import io.github.camilo13.tonada.cuenta.loQueHay
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.plural
import kotlinx.coroutines.delay

/** Lo que se puede tocar en [PanelDeCuenta]. */
class AccionesDeCuenta(
  val entrar: () -> Unit,
  val dejarDeEntrar: () -> Unit,
  val sincronizar: () -> Unit,
  val traer: () -> Unit,
  val salir: () -> Unit,
  val ponerReglas: (ReglasDeCuenta) -> Unit,
)

/** «Tu cuenta», en los Ajustes de todos los aparatos. [conDatosMoviles]: si este aparato los tiene. */
@Composable
fun PanelDeCuenta(cuenta: Cuenta, preferencias: Preferencias, conDatosMoviles: Boolean, modifier: Modifier = Modifier) {
  val e by cuenta.estado.collectAsState()
  val reglas by preferencias.reglasDeCuenta.collectAsState(ReglasDeCuenta())
  val hacer = remember(cuenta) {
    AccionesDeCuenta(
      entrar = cuenta::entrar,
      dejarDeEntrar = cuenta::dejarDeEntrar,
      sincronizar = cuenta::pedir,
      traer = { cuenta.hacer { traer() } },
      salir = { cuenta.hacer { salir() } },
      ponerReglas = { r -> cuenta.hacer { preferencias.ponerReglasDeCuenta(r) } },
    )
  }
  PanelDeCuenta(e, reglas, conDatosMoviles, hacer, modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelDeCuenta(e: EstadoDeCuenta, reglas: ReglasDeCuenta, conDatosMoviles: Boolean, hacer: AccionesDeCuenta, modifier: Modifier = Modifier) {
  val suave = MaterialTheme.colorScheme.onSurfaceVariant
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    when (e.fase) {
      Fase.SIN_CLAVE -> Text("Esta versión de Tonada no trae la clave de Google, así que no puede usar una cuenta.", color = suave)
      Fase.AFUERA -> {
        Text(
          "Entra con tu cuenta de Google y la música que guardes con Tonada aparece en tus otros aparatos, con tus ♥\uFE0E y tus listas. Queda en tu Google Drive, en una carpeta que se llama Tonada. Lo demás que tengas en Drive, Tonada no lo puede ver.",
          color = suave,
        )
        e.aviso?.let { Text(it.texto, color = MaterialTheme.colorScheme.error) }
        Button(onClick = hacer.entrar) { Text("Entrar con Google") }
      }
      Fase.ENTRANDO -> {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
          Text("Termina de entrar en la página de Google. Si se queda cargando, vuelve a Tonada.", Modifier.weight(1f))
        }
        OutlinedButton(onClick = hacer.dejarDeEntrar) { Text("Cancelar") }
      }
      Fase.ADENTRO -> {
        Column {
          Text(e.dueno?.nombre?.ifBlank { null } ?: "Tu cuenta de Google", fontWeight = FontWeight.SemiBold)
          e.dueno?.correo?.ifBlank { null }?.let { Text(it, color = suave) }
        }
        ComoVa(e)
        loQueHay(e)?.let { Text(it, color = suave) }
        e.balance?.let { b ->
          if (b.aparatos.size > 1) Text("Tus aparatos: ${b.aparatos.joinToString(", ")}.", color = suave)
          if (b.conProblema > 0) Text("${plural(b.conProblema, "canción", "canciones")} no se pudo pasar: se intenta otra vez la próxima.", color = suave)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          if (e.aviso?.motivo == Motivo.SIN_PERMISO) Button(onClick = hacer.entrar) { Text("Entrar otra vez") }
          else OutlinedButton(onClick = hacer.sincronizar, enabled = e.paso == null) { Text("Sincronizar ahora") }
          e.balance?.porBajar?.takeIf { it > 0 && e.paso == null }?.let { n ->
            OutlinedButton(onClick = hacer.traer) { Text(if (n == 1) "Traer la que falta aquí" else "Traer las $n que faltan aquí") }
          }
          Salir(hacer.salir)
        }
        Interruptor("Bajar aquí la música de tu cuenta", "Para oírla sin internet.", reglas.bajarSola) { hacer.ponerReglas(reglas.copy(bajarSola = it)) }
        Interruptor(
          "Subir toda la música de este aparato",
          if (reglas.subirTodo) "Sube todo lo que Tonada muestra aquí." else "Apagado: sube solo lo que hay en la carpeta Tonada.",
          reglas.subirTodo,
        ) {
          hacer.ponerReglas(reglas.copy(subirTodo = it))
        }
        if (conDatosMoviles) {
          Interruptor(
            "Usar datos móviles para la cuenta",
            if (reglas.conDatos) "Cada canción gasta entre 3 y 10 MB." else "Apagado: espera a que haya Wi\u2011Fi.",
            reglas.conDatos,
          ) {
            hacer.ponerReglas(reglas.copy(conDatos = it))
          }
        }
      }
    }
  }
}

@Composable
private fun ComoVa(e: EstadoDeCuenta) {
  // «Hace 5 minutos» cambia solo.
  var ahora by remember { mutableLongStateOf(ahoraMs()) }
  LaunchedEffect(e.ultima) {
    while (true) {
      ahora = ahoraMs()
      delay(30_000)
    }
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(comoVa(e, ahora), maxLines = 3, color = if (e.paso == null && e.aviso?.motivo?.seRepiteSolo == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    if (e.paso != null) {
      val avance = e.avance()
      val fondo = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
      if (avance == null) LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = fondo)
      else LinearProgressIndicator({ avance }, Modifier.fillMaxWidth(), trackColor = fondo, drawStopIndicator = {})
    }
  }
}

@Composable
private fun Salir(salir: () -> Unit) {
  var seguro by remember { mutableStateOf(false) }
  TextButton(onClick = { seguro = true }) { Text("Salir de la cuenta") }
  if (seguro) {
    AlertDialog(
      onDismissRequest = { seguro = false },
      title = { Text("¿Salir de la cuenta?") },
      text = { Text("La música que está en este aparato se queda, con tus ♥\uFE0E y tus listas. La de tu cuenta sigue en tu Google Drive.") },
      confirmButton = {
        TextButton(
          onClick = {
            seguro = false
            salir()
          }
        ) {
          Text("Salir")
        }
      },
      dismissButton = { TextButton(onClick = { seguro = false }) { Text("Cancelar") } },
    )
  }
}

/** El toque lo recibe toda la fila; el interruptor solo lo muestra. */
@Composable
private fun Interruptor(titulo: String, ayuda: String, prendido: Boolean, alCambiar: (Boolean) -> Unit) {
  Row(
    Modifier.fillMaxWidth().toggleable(prendido, role = Role.Switch, onValueChange = alCambiar).padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(titulo, fontWeight = FontWeight.SemiBold)
      Text(ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(prendido, onCheckedChange = null)
  }
}
