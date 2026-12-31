package io.github.camilo13.tonada.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.cuenta.EnElMenu
import io.github.camilo13.tonada.cuenta.enElMenu
import io.github.camilo13.tonada.datos.Cancion

/** [FilaDeCancion] con lo de esta app. [enLista]: si está en una lista de la persona, su menú trae «Quitar de esta lista». */
@Composable
fun FilaCancion(c: Cancion, suena: Boolean, alTocar: () -> Unit, numero: Int? = null, conPortada: Boolean = true, margenDerecho: Dp = 4.dp, enLista: String? = null) {
  val acciones = LocalAcciones.current
  FilaDeCancion(c, suena, alTocar, { acciones.abrirMenu(c, enLista) }, numero, margenDerecho, if (conPortada) ({ Portada(c, it) }) else null)
}

/** Lo que se puede hacer con una canción. [enLista]: la lista de la persona desde donde se abrió. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuCancion(c: Cancion, enLista: String?, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  ModalBottomSheet(
    onDismissRequest = cerrar,
    // Se abre entero: con las ocho opciones, a medias quedarían escondidas las de abajo.
    sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Portada(c, Modifier.size(48.dp))
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text(c.titulo, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(c.artista, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    Spacer(Modifier.height(8.dp))
    fun hacer(accion: () -> Unit) = {
      accion()
      cerrar()
    }
    OpcionMenu(Iconos.despues, "Que suene después de la actual", hacer { acciones.sonarDespues(listOf(c)) })
    OpcionMenu(Iconos.cola, "Añadir a la cola", hacer { acciones.aLaCola(listOf(c)) })
    OpcionMenu(Iconos.listaMas, "Agregar a una lista", hacer { acciones.capa = Capa.ElegirLista(listOf(c.id)) })
    OpcionMenu(
      if (c.favorita) Iconos.corazonLleno else Iconos.corazon,
      if (c.favorita) "Quitar de Me gusta" else "Me gusta",
      hacer { acciones.alternarFavorita(c) },
      activo = c.favorita,
    )
    if (enLista != null) OpcionMenu(Iconos.quitar, "Quitar de esta lista", hacer { acciones.quitarDeLista(enLista, c) })
    OpcionMenu(Iconos.persona, "Ver artista", hacer { acciones.ir(Ruta.Artista(c.artista.trim())) })
    c.album?.let { a -> OpcionMenu(Iconos.disco, "Ver álbum", hacer { acciones.ir(Ruta.Album(a.trim())) }) }
    OpcionMenu(Iconos.editar, "Cambiar nombre o artista", hacer { acciones.capa = Capa.EditarCancion(c) })
    val cuenta = LocalContext.current.contenedor.cuenta
    val estado by cuenta.estado.collectAsStateWithLifecycle()
    val enLaCuenta by cuenta.canciones.collectAsStateWithLifecycle()
    when (estado.enElMenu(enLaCuenta[c.id])) {
      EnElMenu.SUBIR -> OpcionMenu(Iconos.subirANube, EnElMenu.SUBIR.texto, hacer { cuenta.hacer { subir(c.id) } })
      EnElMenu.QUITAR -> OpcionMenu(Iconos.quitarDeNube, EnElMenu.QUITAR.texto, hacer { cuenta.hacer { quitar(c.id) } })
      null -> {}
    }
    OpcionMenu(Iconos.info, "Detalles", hacer { acciones.capa = Capa.Detalles(c) })
    OpcionMenu(Iconos.basura, "Eliminar", hacer { acciones.capa = Capa.Eliminar(c) }, peligro = true)
    Spacer(Modifier.height(16.dp))
  }
}

/** La carátula de una lista de la persona: la de su primera canción, o el ícono de lista. */
@Composable
fun ArteDeLista(canciones: List<Cancion>, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val primera = canciones.firstOrNull()
  if (primera != null) Portada(primera, modifier, RoundedCornerShape(redondeo.dp)) else CuadroTonal(Iconos.lista, modifier, redondeo)
}

