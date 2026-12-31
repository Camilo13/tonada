package io.github.camilo13.tonada.ui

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.ListaArmada
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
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
        FilaHoja("Nueva lista", null, { acciones.capa = Capa.NuevaLista(ids) }) { CuadroTonal(Iconos.agregar, it) }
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
 * botón, sin salir de la hoja. Muestra hasta 300.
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
      CampoDeBusqueda(texto, { texto = it }, "Buscar en tu música")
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

