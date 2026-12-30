package io.github.camilo13.tonada.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.cuenta.EnElMenu
import io.github.camilo13.tonada.cuenta.enElMenu
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.tono

/** «12 canciones · 48 min». */
fun resumen(canciones: List<Cancion>): String =
  "${plural(canciones.size, "canción", "canciones")} · ${formatoDuracionLarga(canciones.sumOf { it.duracionMs })}"

/**
 * Una canción en una lista: carátula, nombre, ♥, artista y duración, y el menú ⋮. Tocarla la
 * pone a sonar; dejarla apretada abre el menú, igual que el ⋮.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaCancion(
  c: Cancion,
  suena: Boolean,
  alTocar: () -> Unit,
  numero: Int? = null,
  conPortada: Boolean = true,
  margenDerecho: Dp = 4.dp,
  /** Si está en una lista de la persona: su menú trae «Quitar de esta lista». */
  enLista: String? = null,
) {
  val acciones = LocalAcciones.current
  Row(
    Modifier.fillMaxWidth()
      .combinedClickable(onClick = alTocar, onLongClick = { acciones.abrirMenu(c, enLista) }, onLongClickLabel = "Más opciones")
      .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = margenDerecho),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (numero != null) {
      Text(
        numero.toString(),
        Modifier.width(32.dp),
        textAlign = TextAlign.Center,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.outline,
      )
      Spacer(Modifier.width(8.dp))
    }
    if (conPortada) {
      Portada(c, Modifier.size(50.dp))
      Spacer(Modifier.width(12.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(
        c.titulo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = FontWeight.SemiBold,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.onSurface,
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (c.favorita) {
          Icon(Iconos.corazonLleno, "Me gusta", Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(4.dp))
        }
        Text(
          "${c.artista} · ${formatoTiempo(c.duracionMs)}",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    IconButton(onClick = { acciones.abrirMenu(c, enLista) }) {
      Icon(Iconos.mas, "Más opciones", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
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

/**
 * El cuadro de Me gusta, Escuchadas hace poco, Las que más escuchas y las carpetas, del color de
 * la app: un degradado en diagonal con un brillo suave arriba a la izquierda, como luz que llega.
 */
@Composable
fun ArteDe(especial: ArteEspecial, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val c = coloresDe(especial)
  Box(
    modifier.clip(RoundedCornerShape(redondeo.dp)).drawWithCache {
      val fondo = Brush.linearGradient(listOf(c.arriba, c.abajo), start = Offset.Zero, end = Offset(size.width, size.height))
      val brillo =
        Brush.radialGradient(
          listOf(Color.White.copy(alpha = c.brillo), Color.Transparent),
          center = Offset(size.width * 0.18f, 0f),
          radius = size.maxDimension,
        )
      onDrawBehind {
        drawRect(fondo)
        drawRect(brillo)
      }
    },
    contentAlignment = Alignment.Center,
  ) {
    Icon(especial.icono, null, Modifier.fillMaxSize(0.44f), tint = c.icono)
  }
}

/** Un cuadro suave del color de la app con su ícono: «Crear una lista», «Nueva lista», «Eliminadas», una lista sin canciones. */
@Composable
fun CuadroTonal(icono: ImageVector, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val c = coloresDe(ArteEspecial.CARPETA)
  Box(
    modifier.clip(RoundedCornerShape(redondeo.dp)).background(Brush.linearGradient(listOf(c.arriba, c.abajo))),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icono, null, Modifier.fillMaxSize(0.44f), tint = c.icono)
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

/** La carátula de una lista de la persona: la de su primera canción, o el ícono de lista. */
@Composable
fun ArteDeLista(canciones: List<Cancion>, modifier: Modifier = Modifier, redondeo: Int = 6) {
  val primera = canciones.firstOrNull()
  if (primera != null) Portada(primera, modifier, RoundedCornerShape(redondeo.dp)) else CuadroTonal(Iconos.lista, modifier, redondeo)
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

/** El botón de mezclar, prendido si el aleatorio está prendido. */
@Composable
fun BotonMezclar(canciones: List<Cancion>, origen: String, aleatorio: Boolean, descripcion: String = "Reproducir en orden aleatorio") {
  val acciones = LocalAcciones.current
  IconButton(onClick = { acciones.mezclar(canciones, origen) }, enabled = canciones.isNotEmpty(), modifier = Modifier.size(52.dp)) {
    Icon(
      Iconos.aleatorio,
      descripcion,
      Modifier.size(30.dp),
      tint = if (aleatorio) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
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

/** Encima de Canciones y Recientes: cuántas son y los botones de mezclar y reproducir todas. */
@Composable
fun BarraTodas(canciones: List<Cancion>, origen: String, aleatorio: Boolean) {
  val acciones = LocalAcciones.current
  Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(resumen(canciones), color = MaterialTheme.colorScheme.outline, modifier = Modifier.weight(1f))
    BotonMezclar(canciones, origen, aleatorio, "Reproducir todas en orden aleatorio")
    Spacer(Modifier.width(8.dp))
    BotonPlay({ acciones.reproducir(canciones, 0, origen) }, canciones.isNotEmpty(), "Reproducir todas")
  }
}

/**
 * La cabecera de un artista, álbum, carpeta o lista: la carátula grande, qué es, el nombre,
 * cuántas canciones y los botones de mezclar y reproducir.
 */
@Composable
fun CabeceraColeccion(
  tipo: String,
  titulo: String,
  sub: String?,
  canciones: List<Cancion>,
  origen: String,
  aleatorio: Boolean,
  arte: @Composable (Modifier) -> Unit,
) {
  val acciones = LocalAcciones.current
  Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    arte(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 250.dp).fillMaxWidth(0.64f).aspectRatio(1f).shadow(16.dp, RoundedCornerShape(8.dp)))
    Spacer(Modifier.height(20.dp))
    Text(tipo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(titulo, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Spacer(Modifier.weight(1f))
      BotonMezclar(canciones, origen, aleatorio)
      Spacer(Modifier.width(8.dp))
      BotonPlay({ acciones.reproducir(canciones, 0, origen) }, canciones.isNotEmpty(), "Reproducir $titulo")
    }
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
