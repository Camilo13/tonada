package io.github.camilo13.tonada.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.deArtista
import io.github.camilo13.tonada.reglas.plural

/**
 * Las pantallas de un artista, un álbum, una carpeta o una lista: el color de arriba, la
 * cabecera con la carátula grande y las canciones. Como en web/js/vistas.js.
 */
@Composable
private fun Coleccion(
  semilla: String,
  /** El color de arriba; sin él, uno que sale de [semilla]. */
  colorArriba: Color? = null,
  tipo: String,
  titulo: String,
  sub: String?,
  canciones: List<Cancion>,
  margen: PaddingValues,
  arte: @Composable (Modifier) -> Unit,
  antesDeLasCanciones: LazyListScope.() -> Unit = {},
  numerada: Boolean = false,
  siNoHay: (@Composable () -> Unit)? = null,
  /** Si es una lista de la persona: su id (para «Quitar de esta lista») y lo que se hace con ella. */
  enLista: String? = null,
  opciones: List<Opcion> = emptyList(),
) {
  val acciones = LocalAcciones.current
  val estado = LocalEstado.current
  val origen = titulo
  val lista = rememberLazyListState()
  val umbral = with(LocalDensity.current) { 48.dp.roundToPx() }
  // Arriba el degradado llega hasta la hora; al bajar, la barra del celular se tapa con el fondo
  // para que la portada y las canciones no pasen por debajo de la hora (se nota sobre todo en Modo sol).
  val tapar by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > umbral } }
  val opacidad by animateFloatAsState(if (tapar) 1f else 0f, label = "tapa de arriba")
  Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = margen.calculateBottomPadding())) {
      item(key = "cabecera") {
        Box {
          Degradado(semilla, color = colorArriba)
          Column {
            BarraSuperior(canciones, opciones)
            CabeceraColeccion(tipo, titulo, sub, canciones, origen, estado.aleatorio && estado.origen == origen, arte)
          }
        }
      }
      antesDeLasCanciones()
      if (canciones.isEmpty() && siNoHay != null) item(key = "vacio") { siNoHay() }
      itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
        FilaCancion(
          c,
          suena = c.id == estado.idActual,
          alTocar = { acciones.reproducir(canciones, i, origen) },
          numero = if (numerada) c.pista ?: (i + 1) else null,
          conPortada = !numerada,
          enLista = enLista,
        )
      }
    }
    Box(
      Modifier.fillMaxWidth()
        .windowInsetsTopHeight(WindowInsets.statusBars)
        .graphicsLayer { alpha = opacidad }
        .background(MaterialTheme.colorScheme.background)
    )
  }
}

/** Una opción del ⋮ de arriba. */
class Opcion(val icono: ImageVector, val texto: String, val peligro: Boolean = false, val accion: () -> Unit)

/**
 * Volver y el ⋮ con lo que se puede hacer con todas las canciones de aquí, más las [extras]
 * de una lista de la persona (agregar canciones, cambiar el nombre, eliminarla).
 */
@Composable
private fun BarraSuperior(canciones: List<Cancion>, extras: List<Opcion>) {
  val acciones = LocalAcciones.current
  var abierto by remember { mutableStateOf(false) }
  val opciones =
    extras +
      if (canciones.isEmpty()) emptyList()
      else
        listOf(
          Opcion(Iconos.despues, "Que suenen después de la actual") { acciones.sonarDespues(canciones) },
          Opcion(Iconos.cola, "Añadir todas a la cola") { acciones.aLaCola(canciones) },
          Opcion(Iconos.listaMas, "Agregar todas a una lista") { acciones.capa = Capa.ElegirLista(canciones.map { it.id }) },
        )
  Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = { acciones.navegador.volver() }) { Icon(Iconos.atras, "Volver") }
    Spacer(Modifier.weight(1f))
    if (opciones.isNotEmpty()) {
      Box {
        IconButton(onClick = { abierto = true }) { Icon(Iconos.mas, "Más opciones") }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
          opciones.forEach { o ->
            val color = if (o.peligro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
              text = { Text(o.texto, color = color) },
              leadingIcon = { Icon(o.icono, null, tint = if (o.peligro) color else MaterialTheme.colorScheme.onSurfaceVariant) },
              onClick = {
                abierto = false
                o.accion()
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun NoEncontrado(texto: String) {
  val acciones = LocalAcciones.current
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.statusBarsPadding().padding(4.dp)) {
      IconButton(onClick = { acciones.navegador.volver() }) { Icon(Iconos.atras, "Volver") }
    }
    Vacio(Iconos.nota, texto)
  }
}

@Composable
fun PantallaArtista(vista: Vista, nombre: String, margen: PaddingValues) {
  val canciones = remember(vista, nombre) { deArtista(vista.canciones, nombre) }
  if (canciones.isEmpty()) return NoEncontrado("No hay canciones de este artista")
  val albumes = remember(vista, nombre) { vista.albumes.filter { a -> a.canciones.any { it.artista.trim() == nombre } } }
  val nav = LocalAcciones.current.navegador
  Coleccion(
    semilla = nombre,
    tipo = "Artista",
    titulo = nombre,
    sub = resumen(canciones),
    canciones = canciones,
    margen = margen,
    arte = { Portada(canciones.first(), it, CircleShape) },
    antesDeLasCanciones = {
      if (albumes.size > 1) {
        item(key = "albumes") {
          Seccion("Álbumes") {
            Carrusel(albumes, { it.nombre }) { a ->
              Tarjeta(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Album(a.nombre)) }) { Portada(a.muestra, it, RoundedCornerShape(8.dp)) }
            }
          }
        }
      }
      item(key = "t-canciones") { TituloSeccion("Canciones") }
    },
  )
}

@Composable
fun PantallaAlbum(vista: Vista, nombre: String, margen: PaddingValues) {
  val album = remember(vista, nombre) { vista.albumes.firstOrNull { it.nombre == nombre } }
  if (album == null) return NoEncontrado("Este álbum ya no está")
  Coleccion(
    semilla = nombre,
    tipo = "Álbum",
    titulo = nombre,
    sub = "${album.artista} · ${resumen(album.canciones)}",
    canciones = album.canciones,
    margen = margen,
    arte = { Portada(album.muestra, it, RoundedCornerShape(8.dp)) },
    numerada = true,
  )
}

@Composable
fun PantallaCarpeta(vista: Vista, ruta: String, margen: PaddingValues) {
  val carpeta = remember(vista, ruta) { vista.carpetas.firstOrNull { it.ruta == ruta } }
  if (carpeta == null) return NoEncontrado("Esta carpeta ya no tiene canciones")
  Coleccion(
    semilla = ruta,
    tipo = "Carpeta",
    titulo = carpeta.nombre,
    sub = if (carpeta.padre.isNotEmpty()) "En ${carpeta.padre} · ${resumen(carpeta.canciones)}" else resumen(carpeta.canciones),
    canciones = carpeta.canciones,
    margen = margen,
    arte = { ArteDe(ArteEspecial.CARPETA, it, redondeo = 8) },
  )
}

@Composable
fun PantallaLista(vista: Vista, id: String, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  data class Datos(
    val titulo: String,
    val canciones: List<Cancion>,
    val vacio: String,
    val especial: ArteEspecial? = null,
    val arte: @Composable (Modifier) -> Unit,
  )
  val propia = vista.listas.firstOrNull { it.lista.id == id }
  val d =
    when (id) {
      Ruta.FAVORITAS -> Datos("Me gusta", vista.favoritas, "Toca el corazón de una canción para guardarla aquí.", ArteEspecial.FAVORITAS) { ArteDe(ArteEspecial.FAVORITAS, it, 8) }
      Ruta.RECIENTES -> Datos("Escuchadas hace poco", vista.recientes, "Aquí aparecen las últimas canciones que escuchaste.", ArteEspecial.RECIENTES) { ArteDe(ArteEspecial.RECIENTES, it, 8) }
      Ruta.MAS -> Datos("Las que más escuchas", vista.masEscuchadas, "Aquí aparecen tus canciones más escuchadas.", ArteEspecial.MAS) { ArteDe(ArteEspecial.MAS, it, 8) }
      else ->
        propia?.let { l ->
          Datos(l.lista.nombre, l.canciones, "Agrega canciones con el botón de arriba o desde el menú de cualquier canción.") { ArteDeLista(l.canciones, it, 8) }
        }
    } ?: return NoEncontrado("Esta lista ya no existe")
  val opciones =
    propia?.let { l ->
      listOf(
        Opcion(Iconos.agregar, "Agregar canciones") { acciones.capa = Capa.AgregarCanciones(l.lista.id) },
        Opcion(Iconos.editar, "Cambiar el nombre") { acciones.capa = Capa.RenombrarLista(l.lista) },
        Opcion(Iconos.basura, "Eliminar la lista", peligro = true) { acciones.capa = Capa.EliminarLista(l.lista) },
      )
    }
  Coleccion(
    semilla = d.titulo,
    colorArriba = d.especial?.let { coloresDe(it).principal },
    tipo = "Lista",
    titulo = d.titulo,
    sub = if (d.canciones.isEmpty()) "Vacía" else resumen(d.canciones),
    canciones = d.canciones,
    margen = margen,
    arte = d.arte,
    antesDeLasCanciones = {
      if (propia != null) {
        item(key = "agregar") {
          FilledTonalButton(
            onClick = { acciones.capa = Capa.AgregarCanciones(propia.lista.id) },
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
            // Como el botón secundario de la web: gris, no del color de la app.
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          ) {
            Icon(Iconos.agregar, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Agregar canciones")
          }
        }
      }
    },
    siNoHay = { Vacio(if (propia != null) Iconos.lista else Iconos.corazon, "Todavía está vacía", d.vacio) },
    enLista = propia?.lista?.id,
    opciones = opciones.orEmpty(),
  )
}

@Composable
private fun TituloSeccion(texto: String) {
  Text(
    texto,
    fontSize = 22.sp,
    fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 8.dp),
  )
}
