package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.cuenta.EnElMenu
import io.github.camilo13.tonada.cuenta.enElMenu
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.pc.Escribiendo
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.colorAcentoTexto

/** «12 canciones · 48 min». */
fun resumen(canciones: List<Cancion>): String =
  "${plural(canciones.size, "canción", "canciones")} · ${formatoDuracionLarga(canciones.sumOf { it.duracionMs })}"

/** Un botón con dibujo. Al dejar el ratón encima dice qué hace. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BotonIcono(
  icono: ImageVector,
  texto: String,
  alTocar: () -> Unit,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  tamano: Dp = 20.dp,
  activo: Boolean = true,
) {
  TooltipArea(
    tooltip = {
      Surface(color = MaterialTheme.colorScheme.inverseSurface, shape = RoundedCornerShape(6.dp)) {
        Text(texto, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.inverseOnSurface, fontSize = 12.sp)
      }
    }
  ) {
    IconButton(onClick = alTocar, modifier = modifier.size(36.dp), enabled = activo) {
      Icon(icono, texto, Modifier.size(tamano), tint = if (activo) color else color.copy(alpha = 0.38f))
    }
  }
}

/** Un botón con dibujo y palabras. [lleno]: el principal de la página. */
@Composable
fun BotonConIcono(icono: ImageVector, texto: String, modifier: Modifier = Modifier, lleno: Boolean = false, activo: Boolean = true, alTocar: () -> Unit) {
  val contenido: @Composable RowScope.() -> Unit = {
    Icon(icono, null, Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(texto)
  }
  if (lleno) Button(alTocar, modifier, enabled = activo, content = contenido) else OutlinedButton(alTocar, modifier, enabled = activo, content = contenido)
}

/** Mientras se escribe aquí, la barra espaciadora escribe y no pausa. */
@Composable
fun Modifier.escribiendo(): Modifier {
  DisposableEffect(Unit) { onDispose { Escribiendo.ahora = false } }
  return onFocusChanged { Escribiendo.ahora = it.isFocused }
}

/** Arriba de una página: qué es, cómo se llama y lo que se puede hacer con todo lo que trae. */
@Composable
fun Encabezado(titulo: String, etiqueta: String?, sub: String?, volver: Boolean = false, arte: (@Composable (Modifier) -> Unit)? = null, botones: @Composable () -> Unit) {
  val v = LocalVentana.current
  Column {
    if (volver) BotonIcono(Iconos.atras, "Volver", { v.volver() }, Modifier.padding(top = 12.dp))
    Row(Modifier.padding(start = 12.dp, top = if (volver) 8.dp else 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      if (arte != null) {
        arte(Modifier.size(132.dp))
        Spacer(Modifier.width(20.dp))
      }
      Column {
        if (etiqueta != null) Text(etiqueta, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(titulo, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { botones() }
      }
    }
  }
}

/** El clic derecho. */
fun Modifier.clicDerecho(hacer: () -> Unit): Modifier =
  pointerInput(hacer) {
    awaitPointerEventScope {
      while (true) {
        val e = awaitPointerEvent()
        if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
          e.changes.forEach { it.consume() }
          hacer()
        }
      }
    }
  }

/** Una canción en una lista: un clic la pone a sonar; el clic derecho o el ⋮ abren el menú. */
@Composable
fun FilaCancion(c: Cancion, suena: Boolean, alTocar: () -> Unit, numero: Int? = null, enLista: String? = null, conAlbum: Boolean = true) {
  val v = LocalVentana.current
  val raton = remember { MutableInteractionSource() }
  val encima by raton.collectIsHoveredAsState()
  var menu by remember { mutableStateOf(false) }
  val colores = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .background(if (encima || menu) colores.onSurface.copy(alpha = 0.06f) else Color.Transparent)
      .hoverable(raton)
      .clicDerecho { menu = true }
      .clickable(onClick = alTocar)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (numero != null) {
      Text("$numero", Modifier.width(32.dp), textAlign = TextAlign.Center, color = if (suena) colorAcentoTexto else colores.outline)
      Spacer(Modifier.width(8.dp))
    }
    Portada(c, Modifier.size(42.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(3f)) {
      Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = if (suena) colorAcentoTexto else colores.onSurface)
      Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
    }
    if (conAlbum) {
      Spacer(Modifier.width(16.dp))
      Text(
        c.album.orEmpty(),
        Modifier.weight(2f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall,
        color = colores.onSurfaceVariant,
      )
    }
    if (encima || c.favorita) {
      BotonIcono(
        if (c.favorita) Iconos.corazonLleno else Iconos.corazon,
        if (c.favorita) "Quitar de Me gusta" else "Me gusta",
        { v.alternarFavorita(c) },
        color = if (c.favorita) colores.primary else colores.onSurfaceVariant,
        tamano = 18.dp,
      )
    } else {
      Spacer(Modifier.width(36.dp))
    }
    Text(formatoTiempo(c.duracionMs), Modifier.width(52.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
    Box {
      BotonIcono(Iconos.mas, "Más opciones", { menu = true })
      MenuDeCancion(c, menu, enLista) { menu = false }
    }
  }
}

@Composable
internal fun MenuDeCancion(c: Cancion, abierto: Boolean, enLista: String?, cerrar: () -> Unit) {
  val v = LocalVentana.current
  @Composable
  fun opcion(icono: ImageVector, texto: String, hacer: () -> Unit) {
    DropdownMenuItem(
      text = { Text(texto) },
      leadingIcon = { Icon(icono, null, Modifier.size(20.dp)) },
      onClick = {
        cerrar()
        hacer()
      },
    )
  }
  DropdownMenu(expanded = abierto, onDismissRequest = cerrar) {
    opcion(Iconos.despues, "Que suene después") { v.ponerDespues(listOf(c)) }
    opcion(Iconos.cola, "Agregar al final de la cola") { v.agregarALaCola(listOf(c)) }
    opcion(Iconos.listaMas, "Agregar a una lista") { v.dialogo = Dialogo.AgregarALista(listOf(c)) }
    if (enLista != null) opcion(Iconos.quitar, "Quitar de esta lista") { v.quitarDeLista(enLista, c) }
    opcion(if (c.favorita) Iconos.corazonLleno else Iconos.corazon, if (c.favorita) "Quitar de Me gusta" else "Me gusta") { v.alternarFavorita(c) }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    opcion(Iconos.persona, "Ir al artista") { v.ir(Pagina.Artista(c.artista.trim())) }
    c.album?.let { a -> opcion(Iconos.disco, "Ir al álbum") { v.ir(Pagina.Album(a.trim())) } }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    opcion(Iconos.editar, "Editar nombre y artista") { v.dialogo = Dialogo.Editar(c) }
    opcion(Iconos.carpeta, "Abrir la carpeta") { v.abrirCarpeta(c) }
    val cuenta by v.tonada.cuenta.estado.collectAsState()
    val enLaCuenta by v.tonada.cuenta.canciones.collectAsState()
    when (cuenta.enElMenu(enLaCuenta[c.id])) {
      EnElMenu.SUBIR -> opcion(Iconos.subirANube, EnElMenu.SUBIR.texto) { v.tonada.cuenta.hacer { subir(c.id) } }
      EnElMenu.QUITAR -> opcion(Iconos.quitarDeNube, EnElMenu.QUITAR.texto) { v.tonada.cuenta.hacer { quitar(c.id) } }
      null -> {}
    }
    opcion(Iconos.info, "Detalles") { v.dialogo = Dialogo.Detalles(c) }
    opcion(Iconos.basura, "Eliminar") { v.dialogo = Dialogo.Eliminar(c) }
  }
}

/** Un artista, un álbum o una carpeta en cuadros. */
@Composable
fun Tarjeta(titulo: String, sub: String?, alTocar: () -> Unit, modifier: Modifier = Modifier, arte: @Composable () -> Unit) {
  val raton = remember { MutableInteractionSource() }
  val encima by raton.collectIsHoveredAsState()
  Column(
    modifier
      .clip(RoundedCornerShape(10.dp))
      .background(if (encima) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f) else Color.Transparent)
      .hoverable(raton)
      .clickable(onClick = alTocar)
      .padding(10.dp)
  ) {
    arte()
    Spacer(Modifier.height(10.dp))
    Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
    if (sub != null) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

/** Cuando no hay nada que mostrar: un ícono, un título y qué hacer. */
@Composable
fun Vacio(icono: ImageVector, titulo: String, texto: String? = null, boton: @Composable () -> Unit = {}) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icono, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
    Spacer(Modifier.height(16.dp))
    Text(titulo, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    if (texto != null) {
      Spacer(Modifier.height(8.dp))
      Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(20.dp))
    boton()
  }
}

@Composable
fun BarraDeDesplazamiento(estado: LazyListState, modifier: Modifier) {
  VerticalScrollbar(rememberScrollbarAdapter(estado), modifier.fillMaxHeight().padding(2.dp))
}

@Composable
fun BarraDeDesplazamiento(estado: LazyGridState, modifier: Modifier) {
  VerticalScrollbar(rememberScrollbarAdapter(estado), modifier.fillMaxHeight().padding(2.dp))
}
