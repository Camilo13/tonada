package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.pc.Escribiendo
import io.github.camilo13.tonada.reglas.fechaCorta
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.limpiarNombre
import io.github.camilo13.tonada.reglas.nombreDeFormato
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoEscuchas
import io.github.camilo13.tonada.ui.Iconos

@Composable
fun Dialogos(vista: Vista?) {
  val v = LocalVentana.current
  val cerrar = { v.dialogo = null }
  when (val d = v.dialogo) {
    null -> Unit
    is Dialogo.CrearLista -> PedirNombre("Nueva lista", "", "Crear", cerrar) { v.crearLista(it, d.canciones) }
    is Dialogo.RenombrarLista -> PedirNombre("Cambiar el nombre", d.lista.nombre, "Guardar", cerrar) { v.renombrarLista(d.lista, it) }
    is Dialogo.EliminarLista ->
      AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("¿Eliminar la lista «${d.lista.nombre}»?") },
        text = { Text("Las canciones se quedan en tu música.") },
        confirmButton = {
          Button(
            onClick = {
              cerrar()
              v.eliminarLista(d.lista)
            }
          ) {
            Text("Eliminar")
          }
        },
        dismissButton = { TextButton(cerrar) { Text("Cancelar") } },
      )
    is Dialogo.AgregarALista -> ElegirLista(d.canciones, vista, cerrar)
    is Dialogo.Editar -> Editar(d.cancion, cerrar)
    is Dialogo.Detalles -> Detalles(d.cancion, cerrar)
  }
}

/** Mientras hay un campo abierto, la barra espaciadora escribe un espacio. */
@Composable
private fun EscribiendoAqui() {
  DisposableEffect(Unit) {
    Escribiendo.ahora = true
    onDispose { Escribiendo.ahora = false }
  }
}

@Composable
private fun PedirNombre(titulo: String, inicial: String, boton: String, cerrar: () -> Unit, listo: (String) -> Unit) {
  var nombre by remember { mutableStateOf(inicial) }
  val foco = remember { FocusRequester() }
  EscribiendoAqui()
  LaunchedEffect(Unit) { foco.requestFocus() }
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(titulo) },
    text = { OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth().focusRequester(foco), label = { Text("Nombre") }, singleLine = true) },
    confirmButton = {
      Button(
        onClick = {
          cerrar()
          listo(nombre)
        },
        enabled = limpiarNombre(nombre) != null,
      ) {
        Text(boton)
      }
    },
    dismissButton = { TextButton(cerrar) { Text("Cancelar") } },
  )
}

@Composable
private fun ElegirLista(canciones: List<Cancion>, vista: Vista?, cerrar: () -> Unit) {
  val v = LocalVentana.current
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text("Agregar a una lista") },
    text = {
      LazyColumn(Modifier.heightIn(max = 320.dp)) {
        item { Opcion("Nueva lista", null, { Icon(Iconos.agregar, null, Modifier.size(20.dp)) }) { v.dialogo = Dialogo.CrearLista(canciones) } }
        items(vista?.listas.orEmpty(), key = { it.lista.id }) { l ->
          Opcion(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { Icon(Iconos.lista, null, Modifier.size(20.dp)) }) {
            cerrar()
            v.agregarALista(l.lista, canciones)
          }
        }
      }
    },
    confirmButton = { TextButton(cerrar) { Text("Cancelar") } },
  )
}

@Composable
private fun Opcion(texto: String, sub: String?, icono: @Composable () -> Unit, alTocar: () -> Unit) {
  Row(Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    icono()
    Spacer(Modifier.width(14.dp))
    Column {
      Text(texto, color = MaterialTheme.colorScheme.onSurface)
      if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall)
    }
  }
}

@Composable
private fun Editar(c: Cancion, cerrar: () -> Unit) {
  val v = LocalVentana.current
  var titulo by remember { mutableStateOf(c.titulo) }
  var artista by remember { mutableStateOf(c.artista) }
  var album by remember { mutableStateOf(c.album.orEmpty()) }
  EscribiendoAqui()
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text("Editar") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(titulo, { titulo = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
        OutlinedTextField(artista, { artista = it }, Modifier.fillMaxWidth(), label = { Text("Artista") }, singleLine = true)
        OutlinedTextField(album, { album = it }, Modifier.fillMaxWidth(), label = { Text("Álbum") }, singleLine = true)
        Text("Cambia cómo se ve en Tonada. El archivo queda igual.", style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          cerrar()
          v.editar(c, titulo, artista, album)
        },
        enabled = limpiarNombre(titulo) != null,
      ) {
        Text("Guardar")
      }
    },
    dismissButton = { TextButton(cerrar) { Text("Cancelar") } },
  )
}

@Composable
private fun Detalles(c: Cancion, cerrar: () -> Unit) {
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(c.titulo) },
    text = {
      SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Dato("Artista", c.artista)
          c.album?.let { Dato("Álbum", it) }
          Dato("Duración", formatoTiempo(c.duracionMs))
          Dato("Escuchas", textoEscuchas(c.reproducciones, c.ultimaVez))
          Dato("La tienes desde", fechaCorta(c.agregada))
          Dato("Formato", "${nombreDeFormato(c.nombreArchivo)} · ${formatoTamano(c.tamano)}")
          Dato("Carpeta", c.rutaRelativa)
          Dato("Archivo", c.nombreArchivo)
        }
      }
    },
    confirmButton = { TextButton(cerrar) { Text("Cerrar") } },
  )
}

@Composable
private fun Dato(etiqueta: String, valor: String) {
  Column {
    Text(etiqueta, style = MaterialTheme.typography.bodySmall)
    Text(valor, color = MaterialTheme.colorScheme.onSurface)
  }
}
