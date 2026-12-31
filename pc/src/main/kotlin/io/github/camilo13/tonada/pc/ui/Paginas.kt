package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Carpeta
import io.github.camilo13.tonada.datos.Grupo
import io.github.camilo13.tonada.datos.Resultados
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.datos.deArtista
import io.github.camilo13.tonada.pc.Escribiendo
import io.github.camilo13.tonada.reglas.loQueTraeElEnlace
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.ui.Iconos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val MARGEN = 24.dp

/** Lo que se ve en el centro. [suena] es el id de la que suena. */
@Composable
fun PaginaActual(p: Pagina, vista: Vista, suena: String?, apariencia: Apariencia) {
  if (p == Pagina.Ajustes) return Ajustes(apariencia, vista)
  val sirveSinMusica = p == Pagina.Buscar || p is Pagina.DeYouTube || p is Pagina.DeSpotify
  if (vista.canciones.isEmpty() && !sirveSinMusica) return SinMusica()
  // Cada página empieza arriba, aunque la de antes estuviera bajada.
  key(p) {
    when (p) {
      Pagina.Inicio -> Inicio(vista)
      Pagina.Buscar -> Buscar(vista, suena)
      Pagina.Canciones -> Canciones("Canciones", vista.porTitulo, suena)
      Pagina.Artistas ->
        Cuadros("Artistas", vista.artistas, { it.nombre }) { g ->
          Tarjeta(g.nombre, plural(g.canciones.size, "canción", "canciones"), irAlArtista(g)) { Portada(g.muestra, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = CircleShape) }
        }
      Pagina.Albumes ->
        Cuadros("Álbumes", vista.albumes, { it.nombre }) { g ->
          Tarjeta(g.nombre, g.artista, irAlAlbum(g)) { Portada(g.muestra, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = RoundedCornerShape(8.dp)) }
        }
      Pagina.Carpetas -> Cuadros("Carpetas", vista.carpetas, { it.ruta }) { TarjetaDeCarpeta(it) }
      Pagina.Favoritas ->
        Canciones("Me gusta", vista.favoritas, suena, icono = Iconos.corazonLleno, vacio = "Toca el ♥ de una canción y aparecerá aquí")
      Pagina.Recientes -> Canciones("Escuchadas hace poco", vista.recientes, suena, icono = Iconos.recientes, vacio = "Aquí va lo que vayas oyendo")
      Pagina.MasEscuchadas -> Canciones("Las que más escuchas", vista.masEscuchadas, suena, icono = Iconos.estrella, vacio = "Aquí van las que más oyes")
      is Pagina.Artista -> {
        val cs = remember(vista, p) { deArtista(vista.canciones, p.nombre) }
        Canciones(p.nombre, cs, suena, etiqueta = "Artista", volver = true, muestra = cs.firstOrNull())
      }
      is Pagina.Album -> {
        val g = vista.albumes.firstOrNull { it.nombre == p.nombre }
        Canciones(p.nombre, g?.canciones.orEmpty(), suena, etiqueta = "Álbum · ${g?.artista.orEmpty()}", volver = true, muestra = g?.muestra, numeradas = true)
      }
      is Pagina.DeCarpeta -> {
        val c = vista.carpetas.firstOrNull { it.ruta == p.ruta }
        Canciones(c?.nombre ?: "Carpeta", c?.canciones.orEmpty(), suena, etiqueta = c?.padre?.removePrefix(" / ") ?: "Carpeta", volver = true, icono = Iconos.carpeta)
      }
      is Pagina.DeLista -> DeLista(p.id, vista, suena)
      is Pagina.DeYouTube,
      is Pagina.DeSpotify -> PaginaDeInternet(p, vista, suena)
      Pagina.Ajustes -> Unit
    }
  }
}

@Composable
private fun irAlArtista(g: Grupo): () -> Unit {
  val v = LocalVentana.current
  return { v.ir(Pagina.Artista(g.nombre)) }
}

@Composable
private fun irAlAlbum(g: Grupo): () -> Unit {
  val v = LocalVentana.current
  return { v.ir(Pagina.Album(g.nombre)) }
}

@Composable
private fun SinMusica() {
  val v = LocalVentana.current
  val carpeta by v.tonada.carpeta.collectAsState(null)
  Vacio(Iconos.nota, "Aquí va tu música", "Tonada busca en ${carpeta ?: "tu carpeta de música"}. Pon canciones ahí o elige otra carpeta.") {
    BotonDeCarpeta(carpeta?.toString())
    TextButton(onClick = { v.ir(Pagina.Buscar) }) { Text("O búscala en internet") }
  }
}

@Composable
private fun Titulo(texto: String, sub: String? = null) {
  Column(Modifier.padding(start = 12.dp, top = 24.dp, bottom = 16.dp)) {
    Text(texto, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
private fun Inicio(vista: Vista) {
  val v = LocalVentana.current
  val lista = rememberLazyListState()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = lista, contentPadding = PaddingValues(horizontal = MARGEN, vertical = 0.dp)) {
      item { Titulo("Tu música", resumen(vista.canciones)) }
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
          Acceso(Iconos.corazonLleno, "Me gusta", vista.favoritas.size, Pagina.Favoritas, Modifier.weight(1f))
          Acceso(Iconos.recientes, "Escuchadas hace poco", vista.recientes.size, Pagina.Recientes, Modifier.weight(1f))
          Acceso(Iconos.estrella, "Las que más escuchas", vista.masEscuchadas.size, Pagina.MasEscuchadas, Modifier.weight(1f))
        }
      }
      fila("Escuchadas hace poco", vista.recientes)
      fila("Recién llegadas", vista.canciones)
      item {
        Row(Modifier.padding(start = 12.dp, top = 20.dp, bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Button(onClick = { v.tonada.reproductor.mezclar(vista.canciones) }) {
            Icon(Iconos.aleatorio, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Mezclar todo")
          }
        }
      }
    }
    BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
  }
}

/** Una fila de carátulas: las que quepan, sin cortar ninguna. */
private fun LazyListScope.fila(titulo: String, canciones: List<Cancion>) {
  if (canciones.isEmpty()) return
  item {
    val v = LocalVentana.current
    BoxWithConstraints {
      val caben = (maxWidth / 172.dp).toInt().coerceAtLeast(2)
      Column {
        Text(titulo, Modifier.padding(start = 12.dp, top = 28.dp, bottom = 6.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row {
          canciones.take(caben).forEachIndexed { i, c ->
            Tarjeta(c.titulo, c.artista, { v.tonada.reproductor.tocar(canciones, i) }, Modifier.weight(1f)) {
              Portada(c, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = RoundedCornerShape(8.dp))
            }
          }
          repeat(caben - canciones.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
  }
}

@Composable
private fun Acceso(icono: ImageVector, texto: String, cuantas: Int, a: Pagina, modifier: Modifier) {
  val v = LocalVentana.current
  Surface(onClick = { v.ir(a) }, modifier = modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      CuadroConIcono(icono, Modifier.size(64.dp), forma = RoundedCornerShape(0.dp))
      Spacer(Modifier.width(12.dp))
      Column(Modifier.padding(end = 8.dp)) {
        Text(texto, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(plural(cuantas, "canción", "canciones"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

@Composable
private fun TarjetaDeCarpeta(c: Carpeta) {
  val v = LocalVentana.current
  Tarjeta(c.nombre, plural(c.canciones.size, "canción", "canciones"), { v.ir(Pagina.DeCarpeta(c.ruta)) }) {
    CuadroConIcono(Iconos.carpeta, Modifier.fillMaxWidth().aspectRatio(1f), forma = RoundedCornerShape(8.dp))
  }
}

@Composable
private fun <T : Any> Cuadros(titulo: String, cosas: List<T>, llave: (T) -> Any, cuadro: @Composable (T) -> Unit) {
  Column(Modifier.padding(horizontal = MARGEN)) {
    Titulo(titulo, if (cosas.isEmpty()) null else "${cosas.size}")
    if (cosas.isEmpty()) Vacio(Iconos.disco, "Aquí no hay nada todavía", "Tus archivos no dicen su álbum")
    LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(bottom = 24.dp)) { items(cosas, key = llave) { cuadro(it) } }
  }
}

/** Una lista de canciones con su encabezado: quién es, cuántas son, y los botones de oír y mezclar. */
@Composable
private fun Canciones(
  titulo: String,
  canciones: List<Cancion>,
  suena: String?,
  etiqueta: String? = null,
  volver: Boolean = false,
  muestra: Cancion? = null,
  icono: ImageVector? = null,
  numeradas: Boolean = false,
  enLista: String? = null,
  vacio: String = "Aquí no hay canciones",
  botones: @Composable () -> Unit = {},
) {
  val v = LocalVentana.current
  val r = v.tonada.reproductor
  val lista = rememberLazyListState()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = lista, contentPadding = PaddingValues(start = MARGEN, end = MARGEN, bottom = 24.dp)) {
      item {
        if (volver) BotonIcono(Iconos.atras, "Volver", { v.volver() }, Modifier.padding(top = 12.dp))
        Row(Modifier.padding(start = 12.dp, top = if (volver) 8.dp else 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
          val arte = Modifier.size(132.dp)
          if (muestra != null) Portada(muestra, arte, grande = true, forma = RoundedCornerShape(8.dp)) else if (icono != null) CuadroConIcono(icono, arte, RoundedCornerShape(8.dp))
          if (muestra != null || icono != null) Spacer(Modifier.width(20.dp))
          Column {
            if (etiqueta != null) Text(etiqueta, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(titulo, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (canciones.isNotEmpty()) Text(resumen(canciones), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              if (canciones.isNotEmpty()) {
                Button(onClick = { r.tocar(canciones, 0) }) {
                  Icon(Iconos.play, null, Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Oír")
                }
                OutlinedButton(onClick = { r.mezclar(canciones) }) {
                  Icon(Iconos.aleatorio, null, Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Mezclar")
                }
              }
              botones()
            }
          }
        }
      }
      if (canciones.isEmpty()) item { Vacio(icono ?: Iconos.nota, "Todavía nada", vacio) }
      itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
        FilaCancion(c, c.id == suena, { r.tocar(canciones, i) }, numero = if (numeradas) c.pista ?: (i + 1) else null, enLista = enLista, conAlbum = !numeradas)
      }
    }
    BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
  }
}

@Composable
private fun DeLista(id: String, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val l = vista.listas.firstOrNull { it.lista.id == id } ?: return
  Canciones(
    l.lista.nombre,
    l.canciones,
    suena,
    etiqueta = "Lista",
    muestra = l.canciones.firstOrNull(),
    icono = Iconos.lista,
    enLista = id,
    vacio = "En el menú ⋮ de una canción, elige «Agregar a una lista»",
  ) {
    BotonIcono(Iconos.editar, "Cambiar el nombre", { v.dialogo = Dialogo.RenombrarLista(l.lista) })
    BotonIcono(Iconos.basura, "Eliminar la lista", { v.dialogo = Dialogo.EliminarLista(l.lista) })
  }
}

@Composable
private fun Buscar(vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val foco = remember { FocusRequester() }
  LaunchedEffect(Unit) { foco.requestFocus() }
  DisposableEffect(Unit) { onDispose { Escribiendo.ahora = false } }
  val r by
    produceState(Resultados(), v.busqueda, vista) {
      value = withContext(Dispatchers.Default) { buscar(v.busqueda, vista.canciones, vista.artistas, vista.albumes, vista.listas) }
    }
  val lista = rememberLazyListState()
  var todas by remember(v.busqueda) { mutableStateOf(false) }
  Column(Modifier.padding(horizontal = MARGEN)) {
    OutlinedTextField(
      v.busqueda,
      { v.busqueda = it },
      Modifier.padding(start = 12.dp, top = 24.dp, bottom = 12.dp).widthIn(max = 520.dp).fillMaxWidth().focusRequester(foco).onFocusChanged { Escribiendo.ahora = it.isFocused },
      placeholder = { Text("Canción, artista o un enlace de YouTube o Spotify") },
      leadingIcon = { Icon(Iconos.buscar, null, Modifier.size(20.dp)) },
      trailingIcon = { if (v.busqueda.isNotEmpty()) BotonIcono(Iconos.cerrar, "Borrar", { v.busqueda = "" }) },
      singleLine = true,
      shape = RoundedCornerShape(24.dp),
    )
    if (v.busqueda.isBlank()) return@Column AyudaDeBuscar()
    val enlace = remember(v.busqueda) { loQueTraeElEnlace(v.busqueda) }
    if (enlace != null) return@Column EnlacePegado(enlace, vista, suena)
    val enInternet = seccionEnInternet(vista, suena)
    Box(Modifier.fillMaxSize()) {
      LazyColumn(state = lista, contentPadding = PaddingValues(bottom = 24.dp)) {
        if (r.vacio) item { Nota("«${v.busqueda.trim()}» no está en tu música.") }
        grupos("Artistas", r.artistas) { g -> Tarjeta(g.nombre, "Artista", irAlArtista(g)) { Portada(g.muestra, Modifier.size(120.dp), grande = true, forma = CircleShape) } }
        grupos("Álbumes", r.albumes) { g -> Tarjeta(g.nombre, g.artista, irAlAlbum(g)) { Portada(g.muestra, Modifier.size(120.dp), grande = true, forma = RoundedCornerShape(8.dp)) } }
        grupos("Listas", r.listas) { l ->
          Tarjeta(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { v.ir(Pagina.DeLista(l.lista.id)) }) {
            CuadroConIcono(Iconos.lista, Modifier.size(120.dp), RoundedCornerShape(8.dp))
          }
        }
        if (r.canciones.isNotEmpty()) item { Subtitulo("Canciones") }
        // Con lo de internet abajo, de las tuyas se ven unas pocas primero.
        val pocas = if (todas) r.canciones else r.canciones.take(POCAS_TUYAS)
        itemsIndexed(pocas, key = { _, c -> c.id }) { i, c -> FilaCancion(c, c.id == suena, { v.tonada.reproductor.tocar(r.canciones, i) }) }
        if (pocas.size < r.canciones.size) item { TextButton(onClick = { todas = true }, Modifier.padding(start = 4.dp)) { Text("Ver las ${r.canciones.size}") } }
        enInternet()
      }
      BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
    }
  }
}

private const val POCAS_TUYAS = 5

@Composable
internal fun Subtitulo(texto: String) {
  Text(texto, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
}

private fun <T> LazyListScope.grupos(titulo: String, cosas: List<T>, tarjeta: @Composable (T) -> Unit) {
  if (cosas.isEmpty()) return
  item {
    Column {
      Subtitulo(titulo)
      Row { cosas.take(6).forEach { Box(Modifier.width(140.dp)) { tarjeta(it) } } }
    }
  }
}
