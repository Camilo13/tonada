package io.github.camilo13.tonada.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Borrado
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Copia
import io.github.camilo13.tonada.datos.EstadoEnCuenta
import io.github.camilo13.tonada.datos.Copiado
import io.github.camilo13.tonada.reglas.DIAS_EN_PAPELERA
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_ELIMINAR
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_RECUPERAR
import io.github.camilo13.tonada.reglas.SIN_ESPACIO_PARA_GUARDARLA
import io.github.camilo13.tonada.reglas.detalleEliminar
import io.github.camilo13.tonada.reglas.textoEliminada
import io.github.camilo13.tonada.reglas.textoEliminar
import io.github.camilo13.tonada.reglas.textoQueda
import io.github.camilo13.tonada.reglas.textoRecuperada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Paso {
  PREGUNTAR,
  SIN_ESPACIO,
  /** Copiando y borrando; Android puede estar preguntando. No se ve nada de Tonada. */
  TRABAJANDO,
}

/**
 * «Eliminar»: primero lo confirma la persona. Se guarda una copia una semana (Biblioteca →
 * Listas → Eliminadas) y se borra el archivo del celular. Si no es de Tonada (Snaptube,
 * WhatsApp), Android también pregunta. Se va de la cola, y el aviso trae «Deshacer».
 */
@Composable
fun EliminarCancion(c: Cancion, cerrar: () -> Unit) {
  val contexto = LocalContext.current
  val acciones = LocalAcciones.current
  val papelera = contexto.contenedor.papelera
  val alcance = rememberCoroutineScope()
  var paso by remember(c.id) { mutableStateOf(Paso.PREGUNTAR) }
  var copia by remember(c.id) { mutableStateOf<Copia?>(null) }

  suspend fun listo(k: Copia) {
    papelera.terminar(k)
    acciones.sacarDeLaCola(c.id)
    if (k.guardada) {
      acciones.decir(textoEliminada(c.titulo), 10_000, "Deshacer") { recuperar(contexto, acciones, c.id) }
    } else {
      acciones.decir(textoEliminada(c.titulo), 4_000)
    }
    cerrar()
  }

  suspend fun noSePudo(k: Copia?) {
    k?.let { papelera.descartar(it) }
    acciones.decir(NO_SE_PUDO_ELIMINAR, 6_000)
    cerrar()
  }

  val permiso =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
      val k = copia ?: return@rememberLauncherForActivityResult
      alcance.launch {
        if (r.resultCode == Activity.RESULT_OK && papelera.despuesDelPermiso(k)) {
          listo(k)
        } else {
          // Le dijeron que no a Android: no se borró nada y la copia sobra.
          papelera.descartar(k)
          cerrar()
        }
      }
    }

  suspend fun borrar(k: Copia) {
    copia = k
    when (val b = papelera.borrar(k)) {
      Borrado.Listo -> listo(k)
      is Borrado.Pedir -> permiso.launch(IntentSenderRequest.Builder(b.permiso).build())
      Borrado.NoSePudo -> noSePudo(k)
    }
  }

  fun empezar() {
    paso = Paso.TRABAJANDO
    alcance.launch {
      when (val r = papelera.copiar(c)) {
        is Copiado.Lista -> borrar(r.copia)
        Copiado.SinEspacio -> paso = Paso.SIN_ESPACIO
        Copiado.NoSePudo -> noSePudo(null)
      }
    }
  }

  // Android 8 y 9: borrar un archivo de otra app necesita el permiso de guardar.
  val escribir =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { dio ->
      if (dio) empezar() else alcance.launch { noSePudo(null) }
    }

  val enLaCuenta by contexto.contenedor.cuenta.canciones.collectAsStateWithLifecycle()
  when (paso) {
    Paso.PREGUNTAR ->
      Confirmar(textoEliminar(c.titulo), detalleEliminar(c.rutaRelativa, enLaCuenta[c.id] == EstadoEnCuenta.EN_LA_CUENTA), "Eliminar", peligro = true, cerrar = cerrar, cerrarAlAceptar = false) {
        val permisoViejo = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(contexto, permisoViejo) != PackageManager.PERMISSION_GRANTED) {
          paso = Paso.TRABAJANDO
          escribir.launch(permisoViejo)
        } else {
          empezar()
        }
      }
    Paso.SIN_ESPACIO ->
      Confirmar("¿Eliminarla del todo?", SIN_ESPACIO_PARA_GUARDARLA, "Eliminar del todo", peligro = true, cerrar = cerrar, cerrarAlAceptar = false) {
        paso = Paso.TRABAJANDO
        alcance.launch { papelera.sinCopia(c)?.let { borrar(it) } ?: noSePudo(null) }
      }
    Paso.TRABAJANDO -> {}
  }
}

/** «Deshacer» y «Recuperar»: en el alcance de la app, para que termine aunque se cierre la hoja. */
private fun recuperar(contexto: Context, acciones: Acciones, cancionId: String) {
  val c = contexto.contenedor
  c.alcance.launch {
    val titulo = c.papelera.eliminadas.value.firstOrNull { it.datos.cancionId == cancionId }?.datos?.titulo
    val listo = c.papelera.recuperar(cancionId)
    withContext(Dispatchers.Main) {
      acciones.decir(if (listo && titulo != null) textoRecuperada(titulo) else NO_SE_PUDO_RECUPERAR, 5_000)
    }
  }
}

/** Biblioteca → Listas → Eliminadas: lo de la papelera, cuánto le queda y «Recuperar». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaEliminadas(cerrar: () -> Unit) {
  val contexto = LocalContext.current
  val acciones = LocalAcciones.current
  val eliminadas by contexto.contenedor.papelera.eliminadas.collectAsStateWithLifecycle()
  val ahora = remember { System.currentTimeMillis() }
  // Sin el paso a media altura: al recuperar una, la hoja se achica y, con ese paso, el primer
  // «Atrás» solo la bajaba a «media altura» (que en una hoja corta se ve igual) y no la cerraba.
  val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = cerrar, sheetState = estado, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
      TituloHoja("Eliminadas")
      Text(
        "Se borran del todo a los $DIAS_EN_PAPELERA días. La que recuperes vuelve a Música/Tonada, con su ♥ y en sus listas.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
      )
      if (eliminadas.isEmpty()) {
        Text("No hay ninguna.", Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
      }
      eliminadas.forEach { e ->
        val d = e.datos
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(d.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
              "${d.artista} · ${textoQueda(d.eliminadaEn, ahora)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          TextButton(onClick = { recuperar(contexto, acciones, d.cancionId) }) { Text("Recuperar") }
        }
      }
    }
  }
}
