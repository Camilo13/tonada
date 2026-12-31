package io.github.camilo13.tonada.iphone.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.deArtista
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.ui.ArteDe
import io.github.camilo13.tonada.ui.ArteEspecial
import io.github.camilo13.tonada.ui.BarraSuperior
import io.github.camilo13.tonada.ui.CabeceraColeccion
import io.github.camilo13.tonada.ui.Carrusel
import io.github.camilo13.tonada.ui.Degradado
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.Opcion
import io.github.camilo13.tonada.ui.Seccion
import io.github.camilo13.tonada.ui.Tarjeta
import io.github.camilo13.tonada.ui.TituloDeGrupo
import io.github.camilo13.tonada.ui.Vacio
import io.github.camilo13.tonada.ui.coloresDe
import io.github.camilo13.tonada.ui.resumen

/** La página de un artista, un álbum, una carpeta o una lista: el color de arriba, la carátula grande y las canciones. */
@Composable
private fun Coleccion(
  semilla: String,
  tipo: String,
  titulo: String,
  sub: String,
  canciones: List<Cancion>,
  margen: PaddingValues,
  arte: @Composable (Modifier) -> Unit,
  /** El color de arriba; sin él, uno que sale de [semilla]. */
  colorArriba: Color? = null,
  antesDeLasCanciones: LazyListScope.() -> Unit = {},
  numerada: Boolean = false,
  siNoHay: (@Composable () -> Unit)? = null,
  /** Si es una lista de la persona: su id y lo que se hace con ella. */
  enLista: String? = null,
  opciones: List<Opcion> = emptyList(),
) {
  val acciones = LocalAcciones.current
  val suena = LocalSuena.current
  val lista = rememberLazyListState()
  val umbral = with(LocalDensity.current) { 48.dp.roundToPx() }
  // Al bajar, la hora queda sobre el fondo y no sobre la carátula.
  val tapar by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > umbral } }
  val opacidad by animateFloatAsState(if (tapar) 1f else 0f, label = "tapa de arriba")
  val deTodas =
    if (canciones.isEmpty()) emptyList()
    else
      listOf(
        Opcion(Iconos.despues, "Que suenen después de la actual") { acciones.sonarDespues(canciones) },
        Opcion(Iconos.cola, "Añadir todas a la cola") { acciones.aLaCola(canciones) },
        Opcion(Iconos.listaMas, "Agregar todas a una lista") { acciones.capa = Capa.ElegirLista(canciones.map { it.id }) },
      )
  Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = margen.calculateBottomPadding())) {
      item(key = "cabecera") {
        Box {
          Degradado(semilla, color = colorArriba)
          Column {
            BarraSuperior(acciones.nav::volver, opciones + deTodas)
            CabeceraColeccion(
              tipo,
              titulo,
              sub,
              canciones.isNotEmpty(),
              suena.aleatorio && suena.origen == titulo,
              { acciones.mezclar(canciones, titulo) },
              { acciones.reproducir(canciones, 0, titulo) },
              arte,
            )
          }
        }
      }
      antesDeLasCanciones()
      if (canciones.isEmpty() && siNoHay != null) item(key = "vacio") { siNoHay() }
      itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
        FilaCancion(c, alTocar = { acciones.reproducir(canciones, i, titulo) }, numero = if (numerada) c.pista ?: (i + 1) else null, conPortada = !numerada, enLista = enLista)
      }
    }
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).graphicsLayer { alpha = opacidad }.background(MaterialTheme.colorScheme.background))
  }
}

@Composable
private fun NoEncontrado(texto: String) {
  val nav = LocalAcciones.current.nav
  Column(Modifier.fillMaxSize()) {
    BarraSuperior(nav::volver, emptyList())
    Vacio(Iconos.nota, texto)
  }
}

@Composable
fun PantallaArtista(vista: Vista, nombre: String, margen: PaddingValues) {
  val canciones = remember(vista, nombre) { deArtista(vista.canciones, nombre) }
  if (canciones.isEmpty()) return NoEncontrado("No hay canciones de este artista")
  val albumes = remember(vista, nombre) { vista.albumes.filter { a -> a.canciones.any { it.artista.trim() == nombre } } }
  val nav = LocalAcciones.current.nav
  Coleccion(
    semilla = nombre,
    tipo = "Artista",
    titulo = nombre,
    sub = resumen(canciones),
    canciones = canciones,
    margen = margen,
    arte = { Portada(canciones.first(), it, CircleShape, grande = true) },
    antesDeLasCanciones = {
      if (albumes.size > 1) {
        item(key = "albumes") {
          Seccion("Álbumes") {
            Carrusel(albumes, { it.nombre }) { a ->
              Tarjeta(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Album(a.nombre)) }) { Portada(a.muestra, it, RoundedCornerShape(8.dp), grande = true) }
            }
          }
        }
      }
      item(key = "t-canciones") { TituloDeGrupo("Canciones") }
    },
  )
}

@Composable
fun PantallaAlbum(vista: Vista, nombre: String, margen: PaddingValues) {
  val album = remember(vista, nombre) { vista.albumes.firstOrNull { it.nombre == nombre } } ?: return NoEncontrado("Este álbum ya no está")
  Coleccion(
    semilla = nombre,
    tipo = "Álbum",
    titulo = nombre,
    sub = "${album.artista} · ${resumen(album.canciones)}",
    canciones = album.canciones,
    margen = margen,
    arte = { Portada(album.muestra, it, RoundedCornerShape(8.dp), grande = true) },
    numerada = true,
  )
}

@Composable
fun PantallaCarpeta(vista: Vista, ruta: String, margen: PaddingValues) {
  val carpeta = remember(vista, ruta) { vista.carpetas.firstOrNull { it.ruta == ruta } } ?: return NoEncontrado("Esta carpeta ya no tiene canciones")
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
  val propia = vista.listas.firstOrNull { it.lista.id == id }
  when (id) {
    Ruta.FAVORITAS -> ListaDeTonada("Me gusta", vista.favoritas, "Toca el corazón de una canción para guardarla aquí.", ArteEspecial.FAVORITAS, margen)
    Ruta.RECIENTES -> ListaDeTonada("Escuchadas hace poco", vista.recientes, "Aquí aparecen las últimas canciones que escuchaste.", ArteEspecial.RECIENTES, margen)
    Ruta.MAS -> ListaDeTonada("Las que más escuchas", vista.masEscuchadas, "Aquí aparecen tus canciones más escuchadas.", ArteEspecial.MAS, margen)
    else -> {
      if (propia == null) return NoEncontrado("Esta lista ya no existe")
      val acciones = LocalAcciones.current
      val agregar = { acciones.capa = Capa.AgregarCanciones(id) }
      Coleccion(
        semilla = propia.lista.nombre,
        tipo = "Lista",
        titulo = propia.lista.nombre,
        sub = if (propia.canciones.isEmpty()) "Vacía" else resumen(propia.canciones),
        canciones = propia.canciones,
        margen = margen,
        arte = { ArteDeLista(propia.canciones, it, 8) },
        antesDeLasCanciones = { item(key = "agregar") { BotonAgregarCanciones(agregar) } },
        siNoHay = { Vacio(Iconos.lista, "Todavía está vacía", "Agrega canciones con el botón de arriba o desde el menú de cualquier canción.") },
        enLista = id,
        opciones =
          listOf(
            Opcion(Iconos.agregar, "Agregar canciones", accion = agregar),
            Opcion(Iconos.editar, "Cambiar el nombre") { acciones.capa = Capa.RenombrarLista(propia.lista) },
            Opcion(Iconos.basura, "Eliminar la lista", peligro = true) { acciones.capa = Capa.EliminarLista(propia.lista) },
          ),
      )
    }
  }
}

@Composable
private fun ListaDeTonada(titulo: String, canciones: List<Cancion>, siVacia: String, especial: ArteEspecial, margen: PaddingValues) {
  Coleccion(
    semilla = titulo,
    colorArriba = coloresDe(especial).principal,
    tipo = "Lista",
    titulo = titulo,
    sub = if (canciones.isEmpty()) "Vacía" else resumen(canciones),
    canciones = canciones,
    margen = margen,
    arte = { ArteDe(especial, it, 8) },
    siNoHay = { Vacio(Iconos.corazon, "Todavía está vacía", siVacia) },
  )
}

@Composable
private fun BotonAgregarCanciones(alTocar: () -> Unit) {
  FilledTonalButton(
    onClick = alTocar,
    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
    // Un botón secundario: gris, no del color de la app.
    colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface),
  ) {
    Icon(Iconos.agregar, null, Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text("Agregar canciones")
  }
}
