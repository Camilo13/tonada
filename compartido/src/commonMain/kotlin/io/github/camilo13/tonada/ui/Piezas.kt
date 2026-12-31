package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.tono

/*
 * Las piezas de las pantallas de un celular, iguales en Android y en el iPhone.
 */

/** «12 canciones · 48 min». */
fun resumen(canciones: List<Cancion>): String =
  "${plural(canciones.size, "canción", "canciones")} · ${formatoDuracionLarga(canciones.sumOf { it.duracionMs })}"

/** Una fila para ir a otra pantalla: un artista, un álbum, una carpeta o una lista. */
@Composable
fun FilaEnlace(titulo: String, sub: String?, alTocar: () -> Unit, redonda: Boolean = false, arte: @Composable (Modifier) -> Unit) {
  Row(
    Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    arte(Modifier.size(50.dp).let { if (redonda) it.clip(CircleShape) else it })
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (sub != null) {
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    Icon(Iconos.adelante, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
  }
}

/** Una tarjeta de los carruseles de Inicio: carátula grande, nombre y debajo el artista. */
@Composable
fun Tarjeta(titulo: String, sub: String?, alTocar: () -> Unit, redonda: Boolean = false, arte: @Composable (Modifier) -> Unit) {
  Column(
    Modifier.width(142.dp).clickable(onClick = alTocar),
    horizontalAlignment = if (redonda) Alignment.CenterHorizontally else Alignment.Start,
  ) {
    arte(
      Modifier.fillMaxWidth()
        .aspectRatio(1f)
        .shadow(8.dp, if (redonda) CircleShape else RoundedCornerShape(8.dp))
    )
    Spacer(Modifier.height(10.dp))
    Text(
      titulo,
      fontSize = 15.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      textAlign = if (redonda) TextAlign.Center else TextAlign.Start,
      lineHeight = 19.sp,
    )
    if (sub != null) {
      Text(
        sub,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun <T> Carrusel(elementos: List<T>, llave: (T) -> Any, contenido: @Composable (T) -> Unit) {
  val estado = rememberLazyListState()
  // Una lista se queda en la tarjeta que mostraba, por su llave: la que llega de primera (una
  // canción compartida) quedaría escondida a la izquierda. Al cambiar la primera, se vuelve al
  // principio; al volver a la pantalla no, porque la primera es la misma de antes.
  val primera = elementos.firstOrNull()?.let { llave(it).toString() }
  var vistaPrimera by rememberSaveable { mutableStateOf(primera) }
  LaunchedEffect(primera) {
    if (primera != vistaPrimera) {
      if (vistaPrimera != null) estado.scrollToItem(0)
      vistaPrimera = primera
    }
  }
  LazyRow(
    state = estado,
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    items(elementos, key = llave) { contenido(it) }
  }
}

/** Un título grande con su contenido; [linea], debajo del título, dice de dónde sale. */
@Composable
fun Seccion(titulo: String, linea: String? = null, verTodas: (() -> Unit)? = null, textoVerTodas: String = "Ver todas", contenido: @Composable () -> Unit) {
  Column(Modifier.padding(top = 28.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(titulo, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (linea != null) Text(linea, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
      }
      if (verTodas != null) TextButton(onClick = verTodas) { Text(textoVerTodas) }
    }
    contenido()
  }
}

@Composable
fun BotonPlay(alTocar: () -> Unit, habilitado: Boolean, descripcion: String) {
  FilledIconButton(
    onClick = alTocar,
    enabled = habilitado,
    modifier = Modifier.size(58.dp),
    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
  ) {
    Icon(Iconos.play, descripcion, Modifier.size(28.dp))
  }
}

/** La caja de buscar: lupa (u otro ícono), ✕ para borrar y fondo gris sin borde. */
@Composable
fun CampoDeBusqueda(
  texto: String,
  alCambiar: (String) -> Unit,
  ayuda: String,
  alBuscar: KeyboardActions = KeyboardActions.Default,
  icono: ImageVector = Iconos.buscar,
  conBorrar: Boolean = true,
  margen: Dp = 16.dp,
) {
  OutlinedTextField(
    value = texto,
    onValueChange = alCambiar,
    placeholder = { Text(ayuda) },
    leadingIcon = { Icon(icono, null) },
    trailingIcon = { if (conBorrar && texto.isNotEmpty()) IconButton(onClick = { alCambiar("") }) { Icon(Iconos.cerrar, "Borrar") } },
    singleLine = true,
    shape = RoundedCornerShape(8.dp),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = alBuscar,
    colors =
      OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      ),
    modifier = Modifier.fillMaxWidth().padding(horizontal = margen),
  )
}

@Composable
fun OpcionMenu(icono: ImageVector, texto: String, alTocar: () -> Unit, activo: Boolean = false, peligro: Boolean = false) {
  val color = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 20.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      icono,
      null,
      Modifier.size(24.dp),
      tint = when {
        peligro -> color.error
        activo -> color.primary
        else -> color.onSurfaceVariant
      },
    )
    Spacer(Modifier.width(18.dp))
    Text(texto, style = MaterialTheme.typography.bodyLarge, color = if (peligro) color.error else color.onSurface)
  }
}

/** El color de arriba de los artistas, álbumes, carpetas y listas, que cambia con cada uno. */
@Composable
fun Degradado(semilla: String, modifier: Modifier = Modifier, color: Color? = null) {
  val t = tono(semilla).toFloat()
  val claro = LocalTemaClaro.current
  // Me gusta, las escuchadas y las más escuchadas traen [color]: el de su cuadro.
  val arriba =
    color?.copy(alpha = if (claro) 0.42f else 0.55f)
      ?: if (claro) Color.hsl(t, 0.55f, 0.70f, 0.55f) else Color.hsl(t, 0.45f, 0.40f, 0.55f)
  Box(modifier.fillMaxWidth().height(420.dp).background(Brush.verticalGradient(listOf(arriba, Color.Transparent))))
}

/** Cuando no hay nada que mostrar: un ícono, un título y qué hacer. */
@Composable
fun Vacio(icono: ImageVector, titulo: String, texto: String? = null) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icono, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
    Spacer(Modifier.height(16.dp))
    Text(titulo, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    if (texto != null) {
      Spacer(Modifier.height(8.dp))
      Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
  }
}

@Composable
fun TarjetaRejilla(titulo: String, sub: String?, alTocar: () -> Unit, arte: @Composable (Modifier) -> Unit) {
  Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = alTocar)) {
    arte(Modifier.fillMaxWidth().aspectRatio(1f))
    Spacer(Modifier.height(10.dp))
    Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
    if (sub != null) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}
