package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EstadoEnCuenta
import io.github.camilo13.tonada.datos.ListaArmada
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.datos.copiasDe
import io.github.camilo13.tonada.pc.Escribiendo
import io.github.camilo13.tonada.pc.audio.DeAdentro
import io.github.camilo13.tonada.pc.audio.leerDeAdentro
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.SIN_ESPACIO_PARA_GUARDARLA
import io.github.camilo13.tonada.reglas.detalleEliminar
import io.github.camilo13.tonada.reglas.dondeEsta
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.fechaCorta
import io.github.camilo13.tonada.reglas.fechaYHora
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.limpiarNombre
import io.github.camilo13.tonada.reglas.nombreDeFormato
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoEliminar
import io.github.camilo13.tonada.reglas.textoEscuchas
import io.github.camilo13.tonada.ui.Iconos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Dialogos(vista: Vista?) {
  val v = LocalVentana.current
  val cerrar = { v.dialogo = null }
  when (val d = v.dialogo) {
    null -> Unit
    is Dialogo.CrearLista -> PedirNombre("Nueva lista", "", "Crear", cerrar) { v.crearLista(it, d.canciones) }
    is Dialogo.RenombrarLista -> PedirNombre("Cambiar el nombre", d.lista.nombre, "Guardar", cerrar) { v.renombrarLista(d.lista, it) }
    is Dialogo.EliminarLista -> Confirmar("¿Eliminar la lista «${d.lista.nombre}»?", "Las canciones se quedan en tu música.", "Eliminar", cerrar) { v.eliminarLista(d.lista) }
    is Dialogo.Eliminar -> {
      val enLaCuenta by v.tonada.cuenta.canciones.collectAsState()
      val c = d.cancion
      if (d.sinCopia) Confirmar("¿Eliminarla del todo?", SIN_ESPACIO_PARA_GUARDARLA, "Eliminar del todo", cerrar) { v.eliminar(c, sinCopia = true) }
      else
        Confirmar(textoEliminar(c.titulo), detalleEliminar(c.rutaRelativa, enLaCuenta[c.id] == EstadoEnCuenta.EN_LA_CUENTA, "de este computador", "Eliminadas, a la izquierda"), "Eliminar", cerrar) {
          v.eliminar(c, sinCopia = false)
        }
    }
    is Dialogo.AgregarCanciones -> vista?.listas?.firstOrNull { it.lista.id == d.id }?.let { AgregarCanciones(it, vista, cerrar) }
    is Dialogo.AgregarALista -> ElegirLista(d.canciones, vista, cerrar)
    is Dialogo.Editar -> Editar(d.cancion, cerrar)
    is Dialogo.Detalles -> Detalles(d.cancion, vista, cerrar)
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
private fun Detalles(c: Cancion, vista: Vista?, cerrar: () -> Unit) {
  val v = LocalVentana.current
  // Lo que hay que leer del archivo llega un instante después.
  val adentro by produceState<DeAdentro?>(null, c.id) { value = withContext(Dispatchers.IO) { leerDeAdentro(rutaDe(c.rutaRelativa, c.nombreArchivo)) } }
  val copias = remember(c.id, vista) { vista?.let { copiasDe(it.canciones, c) }.orEmpty() }
  AlertDialog(
    onDismissRequest = cerrar,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Portada(c, Modifier.size(64.dp))
        Spacer(Modifier.width(16.dp))
        Column {
          Text(c.titulo, fontSize = 20.sp, lineHeight = 25.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(c.artista, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectionContainer {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Dato("Agregada", fechaYHora(c.agregada))
            Dato("Escuchada", textoEscuchas(c.reproducciones, c.ultimaVez))
            Dato("Duración", formatoTiempo(c.duracionMs))
            Dato("Formato", listOfNotNull(nombreDeFormato(c.nombreArchivo), adentro?.kbps?.let { "$it kbps" }, formatoTamano(c.tamano)).joinToString(" · "))
            c.album?.let { Dato("Álbum", it) }
            Dato("Carpeta", c.rutaRelativa)
            Dato("Archivo", c.nombreArchivo)
          }
        }
        // Solo se abre un enlace de YouTube, y armado de nuevo con su id.
        idDeVideo(adentro?.origen)?.let { id ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Dato("De dónde vino", "La bajó Tonada de un video de YouTube") }
            TextButton({ v.abrirEnlace(enlaceDeVideo(id)) }) { Text("Ver el video") }
          }
        }
        if (copias.isEmpty()) return@Column
        Text(if (copias.size == 1) "También la tienes" else "También la tienes ${copias.size} veces más", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        for (o in copias) {
          Opcion(
            "${dondeEsta(o.rutaRelativa).replaceFirstChar { it.uppercase() }} · ${nombreDeFormato(o.nombreArchivo)}",
            "Desde el ${fechaCorta(o.agregada)} · ${formatoTamano(o.tamano)}",
            { Portada(o, Modifier.size(36.dp)) },
          ) {
            v.dialogo = Dialogo.Detalles(o)
          }
        }
      }
    },
    confirmButton = { TextButton(cerrar) { Text("Cerrar") } },
    dismissButton = { TextButton({ v.abrirCarpeta(c) }) { Text("Abrir la carpeta") } },
  )
}

/** ¿Seguro? El botón va en rojo. */
@Composable
private fun Confirmar(titulo: String, texto: String, boton: String, cerrar: () -> Unit, hacer: () -> Unit) {
  val colores = MaterialTheme.colorScheme
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(titulo) },
    text = { Text(texto) },
    confirmButton = {
      Button(
        onClick = {
          cerrar()
          hacer()
        },
        colors = ButtonDefaults.buttonColors(containerColor = colores.error, contentColor = colores.onError),
      ) {
        Text(boton)
      }
    },
    dismissButton = { TextButton(cerrar) { Text("Cancelar") } },
  )
}

/** Todas las tuyas, o las que se busquen: un clic la mete en la lista y otro la saca. */
@Composable
private fun AgregarCanciones(l: ListaArmada, vista: Vista, cerrar: () -> Unit) {
  val v = LocalVentana.current
  var texto by remember { mutableStateOf("") }
  val foco = remember { FocusRequester() }
  EscribiendoAqui()
  LaunchedEffect(Unit) { foco.requestFocus() }
  val canciones = remember(texto, vista) { if (texto.isBlank()) vista.porTitulo else buscar(texto.trim(), vista.canciones, emptyList(), emptyList(), emptyList()).canciones }
  val estan = remember(l) { l.canciones.mapTo(HashSet()) { it.id } }
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text("Agregar a «${l.lista.nombre}»") },
    text = {
      Column {
        OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth().focusRequester(foco), placeholder = { Text("Buscar en tu música") }, leadingIcon = { Icon(Iconos.buscar, null, Modifier.size(20.dp)) }, singleLine = true)
        LazyColumn(Modifier.padding(top = 8.dp).height(360.dp)) {
          if (canciones.isEmpty()) item { Nota("No hay canciones con ese nombre.") }
          items(canciones, key = { it.id }) { c ->
            val esta = c.id in estan
            Row(Modifier.fillMaxWidth().clickable { v.alternarEnLista(l.lista.id, c, esta) }.padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
              Portada(c, Modifier.size(40.dp))
              Spacer(Modifier.width(12.dp))
              Column(Modifier.weight(1f)) {
                Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
              }
              Icon(if (esta) Iconos.checkCirculo else Iconos.agregar, if (esta) "Quitar de la lista" else "Agregar a la lista", Modifier.size(24.dp), tint = if (esta) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    },
    confirmButton = { Button(cerrar) { Text("Listo") } },
  )
}

@Composable
private fun Dato(etiqueta: String, valor: String) {
  Column {
    Text(etiqueta, style = MaterialTheme.typography.bodySmall)
    Text(valor, color = MaterialTheme.colorScheme.onSurface)
  }
}
