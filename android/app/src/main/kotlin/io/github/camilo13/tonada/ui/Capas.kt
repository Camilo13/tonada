package io.github.camilo13.tonada.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.ListaArmada
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.reglas.limpiarNombre
import io.github.camilo13.tonada.reglas.plural

/** Lo que esté abierto encima de la pantalla: escribir un nombre, confirmar o elegir una lista. */
@Composable
fun Capas(vista: Vista) {
  val acciones = LocalAcciones.current
  val cerrar = { acciones.capa = null }
  when (val c = acciones.capa) {
    null -> {}
    is Capa.NuevaLista ->
      Formulario(
        "Nueva lista",
        listOf(Campo("Nombre de la lista", ayuda = "Por ejemplo: Para el trabajo")),
        boton = "Crear",
        cerrar = cerrar,
      ) { (nombre) ->
        acciones.crearLista(nombre, c.ids, c.abrir)
      }
    is Capa.RenombrarLista ->
      Formulario("Cambiar el nombre", listOf(Campo("Nombre de la lista", c.lista.nombre)), cerrar = cerrar) { (nombre) ->
        acciones.renombrarLista(c.lista, nombre)
      }
    is Capa.EliminarLista ->
      Confirmar(
        "¿Eliminar «${c.lista.nombre}»?",
        "Solo se borra la lista. Las canciones siguen en el celular.",
        boton = "Eliminar",
        peligro = true,
        cerrar = cerrar,
      ) {
        acciones.eliminarLista(c.lista)
      }
    is Capa.EditarCancion ->
      Formulario(
        "Cambiar nombre o artista",
        listOf(
          Campo("Nombre de la canción", c.cancion.titulo),
          Campo("Artista", c.cancion.artista),
          Campo("Álbum (opcional)", c.cancion.album.orEmpty(), requerido = false),
        ),
        cerrar = cerrar,
      ) { (titulo, artista, album) ->
        acciones.editarCancion(c.cancion, titulo, artista, album.ifEmpty { null })
      }
    is Capa.ElegirLista -> HojaElegirLista(vista.listas, c.ids, cerrar)
    is Capa.Detalles -> HojaDeDetalles(vista.cancion(c.cancion.id) ?: c.cancion, vista, cerrar)
    is Capa.Eliminar -> EliminarCancion(c.cancion, cerrar)
    Capa.Eliminadas -> HojaEliminadas(cerrar)
    is Capa.AgregarCanciones -> {
      val l = vista.listas.firstOrNull { it.lista.id == c.listaId }
      if (l == null) LaunchedEffect(Unit) { cerrar() } else HojaAgregarCanciones(vista, l, cerrar)
    }
  }
}

/** Un campo de un formulario. Los [requerido] no se pueden dejar vacíos. */
class Campo(val etiqueta: String, val valor: String = "", val ayuda: String? = null, val requerido: Boolean = true)

/**
 * Una ventanita para escribir, como ui.formulario de la web: el botón se prende cuando lo
 * obligatorio está escrito, y el teclado sale solo. Devuelve lo escrito sin espacios de más.
 */
@Composable
fun Formulario(
  titulo: String,
  campos: List<Campo>,
  boton: String = "Guardar",
  cerrar: () -> Unit,
  alGuardar: (List<String>) -> Unit,
) {
  val valores = remember { campos.map { mutableStateOf(TextFieldValue(it.valor, TextRange(it.valor.length))) } }
  val listo = campos.indices.all { i -> !campos[i].requerido || limpiarNombre(valores[i].value.text) != null }
  val guardar = {
    if (listo) {
      cerrar()
      alGuardar(valores.map { it.value.text.trim() })
    }
  }
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(titulo) },
    text = {
      val primero = remember { FocusRequester() }
      val teclado = LocalSoftwareKeyboardController.current
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        campos.forEachIndexed { i, c ->
          var valor by valores[i]
          val ultimo = i == campos.lastIndex
          OutlinedTextField(
            value = valor,
            onValueChange = { valor = it },
            label = { Text(c.etiqueta) },
            placeholder = c.ayuda?.let { ayuda -> { Text(ayuda) } },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (ultimo) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = { guardar() }),
            modifier = Modifier.fillMaxWidth().let { if (i == 0) it.focusRequester(primero) else it },
          )
        }
      }
      LaunchedEffect(Unit) {
        primero.requestFocus()
        teclado?.show()
      }
    },
    confirmButton = { TextButton(onClick = guardar, enabled = listo) { Text(boton) } },
    dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
  )
}

/** ¿Seguro? Para lo que no se puede deshacer, con el botón en rojo si es [peligro]. */
@Composable
fun Confirmar(
  titulo: String,
  texto: String,
  boton: String,
  peligro: Boolean = false,
  cerrar: () -> Unit,
  /** false si lo que sigue todavía necesita la capa (eliminar: Android puede preguntar después). */
  cerrarAlAceptar: Boolean = true,
  alAceptar: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(titulo) },
    text = { Text(texto) },
    confirmButton = {
      TextButton(
        onClick = {
          if (cerrarAlAceptar) cerrar()
          alAceptar()
        },
        colors = if (peligro) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.textButtonColors(),
      ) {
        Text(boton)
      }
    },
    dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
  )
}

/** «Agregar a una lista»: una nueva o una de las que ya hay. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaElegirLista(listas: List<ListaArmada>, ids: List<String>, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  ModalBottomSheet(
    onDismissRequest = cerrar,
    sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    TituloHoja("Agregar a una lista")
    LazyColumn {
      item(key = "nueva") {
        FilaHoja("Nueva lista", null, { acciones.capa = Capa.NuevaLista(ids) }) { ArteNueva(it) }
      }
      items(listas, key = { it.lista.id }) { l ->
        FilaHoja(
          l.lista.nombre,
          plural(l.canciones.size, "canción", "canciones"),
          {
            cerrar()
            acciones.agregarALista(l.lista, ids)
          },
        ) {
          ArteDeLista(l.canciones, it)
        }
      }
      item(key = "pie") { Spacer(Modifier.height(16.dp)) }
    }
  }
}

/**
 * «Agregar canciones» de una lista: buscar en toda la música y meter o sacar cada una con su
 * botón, sin salir de la hoja. Muestra hasta 300, como la web.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaAgregarCanciones(vista: Vista, l: ListaArmada, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  var texto by rememberSaveable { mutableStateOf("") }
  val canciones =
    remember(texto, vista) {
      val q = texto.trim()
      (if (q.isEmpty()) vista.porTitulo else buscar(q, vista.canciones, emptyList(), emptyList(), emptyList()).canciones).take(300)
    }
  val estan = remember(l) { l.canciones.mapTo(HashSet()) { it.id } }
  ModalBottomSheet(
    onDismissRequest = cerrar,
    sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(Modifier.fillMaxHeight(0.9f)) {
      TituloHoja("Agregar a «${l.lista.nombre}»")
      OutlinedTextField(
        value = texto,
        onValueChange = { texto = it },
        placeholder = { Text("Buscar en tu música") },
        leadingIcon = { Icon(Iconos.buscar, null) },
        trailingIcon = { if (texto.isNotEmpty()) IconButton(onClick = { texto = "" }) { Icon(Iconos.cerrar, "Borrar") } },
        singleLine = true,
        shape = RoundedCornerShape(8.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors =
          OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      )
      Spacer(Modifier.height(8.dp))
      LazyColumn(Modifier.weight(1f)) {
        if (canciones.isEmpty()) {
          item(key = "nada") {
            Text(
              if (texto.isNotBlank()) "No hay canciones con ese nombre." else "Todavía no hay canciones en el celular.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
        items(canciones, key = { it.id }) { c ->
          val esta = c.id in estan
          Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Portada(c, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              Text(c.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(c.artista, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { acciones.alternarEnLista(l.lista.id, c.id, esta) }) {
              Icon(
                if (esta) Iconos.checkCirculo else Iconos.agregar,
                if (esta) "Quitar ${c.titulo} de la lista" else "Agregar ${c.titulo} a la lista",
                tint = if (esta) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun TituloHoja(texto: String) {
  Text(
    texto,
    fontSize = 20.sp,
    fontWeight = FontWeight.Bold,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
  )
}

@Composable
private fun FilaHoja(titulo: String, sub: String?, alTocar: () -> Unit, arte: @Composable (Modifier) -> Unit) {
  Row(
    Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    arte(Modifier.size(48.dp))
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
