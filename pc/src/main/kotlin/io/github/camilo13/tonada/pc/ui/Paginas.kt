package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Carpeta
import io.github.camilo13.tonada.datos.Grupo
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.deArtista
import io.github.camilo13.tonada.inicio.sinArtista
import io.github.camilo13.tonada.reglas.DIAS_EN_PAPELERA
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.letraDe
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoQueda
import io.github.camilo13.tonada.ui.Iconos
import kotlinx.coroutines.launch

internal val MARGEN = 24.dp

/** Lo que se ve en el centro. [suena] es el id de la que suena. */
@Composable
fun PaginaActual(p: Pagina, vista: Vista, suena: String?, apariencia: Apariencia) {
  if (p == Pagina.Ajustes) return Ajustes(apariencia, vista)
  when (p) {
    Pagina.Inicio -> return Inicio(vista, suena)
    Pagina.Buscar -> return Buscar(vista, suena)
    Pagina.Eliminadas -> return Eliminadas()
    is Pagina.DeYouTube,
    is Pagina.DeSpotify -> return PaginaDeInternet(p, vista, suena)
    is Pagina.DeMezcla -> return PaginaDeMezcla(p.mezcla, vista, suena)
    is Pagina.DeRincon -> return PaginaDeRincon(p.rincon, vista, suena)
    is Pagina.ArtistaDeInternet -> return PaginaDeArtistaDeInternet(p.nombre, vista, suena)
    else -> Unit
  }
  if (vista.canciones.isEmpty()) return SinMusica()
  when (p) {
    Pagina.Canciones -> TodasLasCanciones(vista, suena)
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
      val albumes = remember(vista, p) { vista.albumes.filter { a -> a.canciones.any { c -> cs.any { it.id == c.id } } } }
      val v = LocalVentana.current
      Canciones(
        p.nombre,
        cs,
        suena,
        etiqueta = "Artista",
        volver = true,
        muestra = cs.firstOrNull(),
        antes = {
          if (albumes.isEmpty()) return@Canciones
          fila("Álbumes", albumes) { _, g, modifier -> Tarjeta(g.nombre, plural(g.canciones.size, "canción", "canciones"), irAlAlbum(g), modifier) { Portada(g.muestra, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = RoundedCornerShape(8.dp)) } }
          item(key = "t:canciones") { Seccion("Canciones") }
        },
      ) {
        if (v.hayRed == true && !sinArtista(p.nombre)) BotonConIcono(Iconos.agregar, "Más en internet") { v.ir(Pagina.ArtistaDeInternet(p.nombre)) }
      }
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
    else -> Unit
  }
}

@Composable
internal fun irAlArtista(g: Grupo): () -> Unit {
  val v = LocalVentana.current
  return { v.ir(Pagina.Artista(g.nombre)) }
}

@Composable
internal fun irAlAlbum(g: Grupo): () -> Unit {
  val v = LocalVentana.current
  return { v.ir(Pagina.Album(g.nombre)) }
}

@Composable
internal fun SinMusica() {
  val v = LocalVentana.current
  val carpeta by v.tonada.carpeta.collectAsState(null)
  Vacio(Iconos.nota, "Aquí va tu música", "Tonada busca en ${carpeta ?: "tu carpeta de música"}. Pon canciones ahí o elige otra carpeta.") {
    BotonDeCarpeta(carpeta?.toString())
    TextButton(onClick = { v.ir(Pagina.Buscar) }) { Text("O búscala en internet") }
  }
}

@Composable
internal fun Titulo(texto: String, sub: String? = null, modifier: Modifier = Modifier) {
  Column(modifier.padding(start = 12.dp, top = 24.dp, bottom = 16.dp)) {
    Text(texto, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val cuadros = rememberLazyGridState()
    Box {
      LazyVerticalGrid(GridCells.Adaptive(160.dp), state = cuadros, contentPadding = PaddingValues(bottom = 24.dp)) { items(cosas, key = llave) { cuadro(it) } }
      BarraDeDesplazamiento(cuadros, Modifier.align(Alignment.CenterEnd).offset(x = MARGEN))
    }
  }
}

/** Toda tu música: por nombre, con las letras a un lado para saltar, o lo último que llegó primero. */
@Composable
private fun TodasLasCanciones(vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val nuevas = v.nuevasPrimero
  Canciones("Canciones", if (nuevas) vista.canciones else vista.porTitulo, suena, letras = !nuevas) {
    FilterChip(!nuevas, { v.nuevasPrimero = false }, { Text("Por nombre") })
    FilterChip(nuevas, { v.nuevasPrimero = true }, { Text("Las nuevas primero") })
  }
}

/** Una lista de canciones con su encabezado: quién es, cuántas son, y los botones de oír y mezclar. [antes]: lo que va arriba de ellas. */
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
  letras: Boolean = false,
  vacio: String = "Aquí no hay canciones",
  antes: LazyListScope.() -> Unit = {},
  botones: @Composable () -> Unit = {},
) {
  val r = LocalVentana.current.tonada.reproductor
  val lista = rememberLazyListState()
  val arte: (@Composable (Modifier) -> Unit)? =
    if (muestra != null) ({ Portada(muestra, it, grande = true, forma = RoundedCornerShape(8.dp)) }) else if (icono != null) ({ CuadroConIcono(icono, it, RoundedCornerShape(8.dp)) }) else null
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = lista, contentPadding = PaddingValues(start = MARGEN, end = MARGEN, bottom = 24.dp)) {
      item(key = "encabezado") {
        Encabezado(titulo, etiqueta, resumen(canciones).takeIf { canciones.isNotEmpty() }, volver, arte) {
          if (canciones.isNotEmpty()) {
            BotonConIcono(Iconos.play, "Oír", lleno = true) { r.tocar(canciones, 0, titulo) }
            BotonConIcono(Iconos.aleatorio, "Mezclar") { r.mezclar(canciones, titulo) }
          }
          botones()
        }
      }
      antes()
      if (canciones.isEmpty()) item { Vacio(icono ?: Iconos.nota, "Todavía nada", vacio) }
      itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
        FilaCancion(c, c.id == suena, { r.tocar(canciones, i, titulo) }, numero = if (numeradas) c.pista ?: (i + 1) else null, enLista = enLista, conAlbum = !numeradas)
      }
    }
    if (letras && canciones.size > POCAS_PARA_LETRAS) Letras(canciones, lista, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
    BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
  }
}

/** Con menos, todo se ve de una pasada. */
private const val POCAS_PARA_LETRAS = 40

/** De la A a la Z: un clic en una letra y la lista salta a la primera que empieza por ella. */
@Composable
private fun Letras(canciones: List<Cancion>, lista: LazyListState, modifier: Modifier) {
  val alcance = rememberCoroutineScope()
  val primeras = remember(canciones) { canciones.indices.groupBy { letraDe(canciones[it].titulo) }.mapValues { it.value.first() } }
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    for ((letra, i) in primeras) {
      Text(
        letra,
        // Antes de las canciones va el encabezado.
        Modifier.clip(RoundedCornerShape(4.dp)).clickable { alcance.launch { lista.scrollToItem(i + 1) } }.width(16.dp),
        fontSize = 11.sp,
        lineHeight = 15.sp,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** La papelera: cuánto le queda a cada una, y recuperarla. */
@Composable
private fun Eliminadas() {
  val v = LocalVentana.current
  val eliminadas by v.tonada.papelera.eliminadas.collectAsState()
  val lista = rememberLazyListState()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = lista, contentPadding = PaddingValues(start = MARGEN, end = MARGEN, bottom = 24.dp)) {
      item { Titulo("Eliminadas", "Se borran del todo a los $DIAS_EN_PAPELERA días. La que recuperes vuelve a donde estaba, con su ♥ y en sus listas.") }
      if (eliminadas.isEmpty()) item { Vacio(Iconos.basura, "No hay ninguna") }
      items(eliminadas, key = { it.datos.cancionId }) { e ->
        val d = e.datos
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(d.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text("${d.artista} · ${textoQueda(d.eliminadaEn, ahoraMs())}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          BotonConIcono(Iconos.renovar, "Recuperar") { v.recuperar(d.cancionId, d.titulo) }
        }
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
    vacio = "Toca «Agregar canciones», o en el menú ⋮ de una canción elige «Agregar a una lista»",
  ) {
    BotonConIcono(Iconos.agregar, "Agregar canciones") { v.dialogo = Dialogo.AgregarCanciones(id) }
    BotonIcono(Iconos.editar, "Cambiar el nombre", { v.dialogo = Dialogo.RenombrarLista(l.lista) })
    BotonIcono(Iconos.basura, "Eliminar la lista", { v.dialogo = Dialogo.EliminarLista(l.lista) })
  }
}
