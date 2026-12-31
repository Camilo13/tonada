package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.inicio.Falta
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.MOMENTOS
import io.github.camilo13.tonada.inicio.ParaTi
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.inicio.artistasTuyos
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.saludo
import io.github.camilo13.tonada.ui.Iconos

/** Lo tuyo a la mano y, con internet, las mezclas hechas con tu música y Explorar. */
@Composable
fun Inicio(vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val inicio = v.tonada.inicioEnLinea
  val ajustes by v.ajustesEnLinea.collectAsState()
  val prendido = ajustes?.inicio == true
  val conInternet = prendido && v.hayRed == true
  val traido by inicio.paraTi.collectAsState()
  val renovando by inicio.renovando.collectAsState()
  val hayMusica = vista.canciones.isNotEmpty()
  val tuyas = remember(vista) { Tuyas(vista.canciones, vista.masEscuchadas, vista.favoritas) }
  LaunchedEffect(conInternet, hayMusica) { if (conInternet && hayMusica) inicio.siToca(conWifi = true) { tuyas } }

  val p = traido?.takeIf { conInternet }
  val noTienes = filasDeInternet(p?.noTienes.orEmpty(), vista.canciones)
  var todas by rememberSaveable { mutableStateOf(false) }
  val tusArtistas = remember(vista) { artistasTuyos(tuyas).take(10) }
  val paraSorprender = remember(tusArtistas, p) { tusArtistas + p?.parecidos.orEmpty().map { it.artista.nombre } }
  val lista = rememberLazyListState()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = lista, contentPadding = PaddingValues(horizontal = MARGEN)) {
      if (!hayMusica) {
        item(key = "sin-musica") { SinMusica() }
        if (conInternet) explorar(emptyList(), (GENEROS + MOMENTOS).map { it.nombre }, vista)
        return@LazyColumn
      }
      item(key = "saludo") { Saludo(vista, renovando, conBoton = prendido) { if (v.hayRed == true) v.renovarInicio(tuyas) else v.decir("Sin internet: aquí está lo de tu computador.") } }
      item(key = "accesos") { Accesos(vista) }
      if (conInternet && traido == null && renovando) item(key = "armando") { Esperando("Armando tus mezclas…") }
      if (p != null) {
        fila("Tus mezclas", p.mezclas, "Hechas con tu música") { i, m, modifier ->
          Tarjeta(m.nombre, m.con, { v.ir(Pagina.DeMezcla(m)) }, modifier) { ArteDeMezcla(m, i, Modifier.fillMaxWidth().aspectRatio(1f)) }
        }
        if (noTienes.isNotEmpty()) {
          item(key = "no-tienes") { Seccion("Canciones que no tienes", "De tus mezclas · un clic y suenan en línea", verTodas = if (todas || noTienes.size <= POCAS) null else ({ todas = true })) }
          filas(noTienes, suena, "Canciones que no tienes", cuantas = if (todas) noTienes.size else POCAS)
        }
      }
      deCanciones("Agregadas hace poco", vista.canciones.take(MUCHAS)) {
        v.nuevasPrimero = true
        v.ir(Pagina.Canciones)
      }
      val artistas = vista.artistas.sortedByDescending { it.canciones.size }.take(MUCHAS)
      if (artistas.size > 1) {
        fila("Tus artistas", artistas, verTodas = { v.ir(Pagina.Artistas) }, textoVerTodas = "Ver todos") { _, g, modifier ->
          Tarjeta(g.nombre, plural(g.canciones.size, "canción", "canciones"), { v.ir(Pagina.Artista(g.nombre)) }, modifier) { Portada(g.muestra, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = CircleShape) }
        }
      }
      if (p != null) abajo(p, v)
      if (vista.recientes.size > 3) deCanciones("Volver a escuchar", vista.recientes.take(MUCHAS), "Escuchadas hace poco")
      if (conInternet) explorar(tusArtistas, paraSorprender, vista)
      item(key = "pie") {
        Text(
          "${plural(vista.canciones.size, "canción", "canciones")} en este computador · ${formatoTamano(vista.tamanoTotal)}",
          Modifier.fillMaxWidth().padding(vertical = 32.dp),
          color = MaterialTheme.colorScheme.outline,
          fontSize = 14.sp,
          textAlign = TextAlign.Center,
        )
      }
    }
    BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
  }
}

private const val POCAS = 4
private const val MUCHAS = 24

@Composable
private fun Saludo(vista: Vista, renovando: Boolean, conBoton: Boolean, renovar: () -> Unit) {
  val v = LocalVentana.current
  Row(verticalAlignment = Alignment.CenterVertically) {
    Titulo(saludo(), modifier = Modifier.weight(1f))
    BotonConIcono(Iconos.aleatorio, "Mezclar todo", lleno = true) { v.tonada.reproductor.mezclar(vista.canciones, "Toda tu música") }
    if (!conBoton) return@Row
    Spacer(Modifier.width(8.dp))
    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
      if (renovando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else BotonIcono(Iconos.renovar, "Traer mezclas nuevas", renovar)
    }
  }
}

/** Me gusta, las escuchadas, las más escuchadas y las listas. */
@Composable
private fun Accesos(vista: Vista) {
  val v = LocalVentana.current
  class Acceso(val titulo: String, val a: Pagina, val arte: @Composable (Modifier) -> Unit)
  val cuadrado = RoundedCornerShape(0.dp)
  val accesos =
    buildList {
        add(Acceso("Me gusta", Pagina.Favoritas) { CuadroConIcono(Iconos.corazonLleno, it, cuadrado) })
        if (vista.recientes.isNotEmpty()) add(Acceso("Escuchadas hace poco", Pagina.Recientes) { CuadroConIcono(Iconos.recientes, it, cuadrado) })
        if (vista.masEscuchadas.isNotEmpty()) add(Acceso("Las que más escuchas", Pagina.MasEscuchadas) { CuadroConIcono(Iconos.estrella, it, cuadrado) })
        for (l in vista.listas) {
          val muestra = l.canciones.firstOrNull()
          add(Acceso(l.lista.nombre, Pagina.DeLista(l.lista.id)) { if (muestra != null) Portada(muestra, it, forma = cuadrado) else CuadroConIcono(Iconos.lista, it, cuadrado) })
        }
      }
      .take(6)
  FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp), maxItemsInEachRow = 3) {
    for (a in accesos) {
      Surface(onClick = { v.ir(a.a) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          a.arte(Modifier.size(64.dp))
          Text(a.titulo, Modifier.padding(horizontal = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
    repeat((3 - accesos.size % 3) % 3) { Spacer(Modifier.weight(1f)) }
  }
}

/** Los artistas que te pueden gustar y lo que te falta de los tuyos. */
private fun LazyListScope.abajo(p: ParaTi, v: EstadoDeVentana) {
  fila("Artistas que te pueden gustar", p.parecidos, "Parecidos a los que escuchas") { _, a, modifier ->
    Tarjeta(a.artista.nombre, "Como ${a.como}", { v.ir(Pagina.ArtistaDeInternet(a.artista.nombre)) }, modifier) { RetratoDeArtista(a.artista.nombre, a.artista.imagen, Modifier.fillMaxWidth().aspectRatio(1f)) }
  }
  if (p.faltan.isEmpty()) return
  item(key = "faltan") {
    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      for (f in p.faltan.take(2)) TarjetaFalta(f, Modifier.weight(1f))
    }
  }
}

@Composable
private fun TarjetaFalta(f: Falta, modifier: Modifier) {
  val v = LocalVentana.current
  Surface(onClick = { v.ir(Pagina.ArtistaDeInternet(f.artista)) }, modifier = modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      RetratoDeArtista(f.artista, f.canciones.firstOrNull()?.imagen, Modifier.size(52.dp), grande = false)
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text("De ${f.artista} te faltan ${f.canciones.size}", fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (f.tienes > 0) "Tienes ${f.tienes} de sus canciones" else "Todavía no tienes ninguna", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Icon(Iconos.adelante, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
    }
  }
}

/** Una fila de tus canciones: un clic en una y siguen las demás. */
private fun LazyListScope.deCanciones(titulo: String, canciones: List<Cancion>, origen: String = titulo, verTodas: (() -> Unit)? = null) =
  fila(titulo, canciones, verTodas = verTodas) { i, c, modifier ->
    val r = LocalVentana.current.tonada.reproductor
    Tarjeta(c.titulo, c.artista, { r.tocar(canciones, i, origen) }, modifier) { Portada(c, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = RoundedCornerShape(8.dp)) }
  }

/** Una fila de cuadros: los que quepan, sin cortar ninguno. Con las flechas se pasa a los demás. */
fun <T : Any> LazyListScope.fila(
  titulo: String,
  cosas: List<T>,
  sub: String? = null,
  verTodas: (() -> Unit)? = null,
  textoVerTodas: String = "Ver todas",
  cuadro: @Composable (Int, T, Modifier) -> Unit,
) {
  if (cosas.isEmpty()) return
  item(key = "fila:$titulo") {
    BoxWithConstraints {
      val caben = (maxWidth / 172.dp).toInt().coerceAtLeast(2)
      val ultima = (cosas.size - caben).coerceAtLeast(0)
      var pedida by rememberSaveable { mutableIntStateOf(0) }
      val desde = pedida.coerceAtMost(ultima)
      Column {
        Seccion(titulo, sub, verTodas, textoVerTodas) {
          if (ultima == 0) return@Seccion
          BotonIcono(Iconos.atras, "Los de antes", { pedida = (desde - caben).coerceAtLeast(0) }, activo = desde > 0)
          BotonIcono(Iconos.adelante, "Los que siguen", { pedida = (desde + caben).coerceAtMost(ultima) }, activo = desde < ultima)
        }
        Row {
          for (i in desde until minOf(desde + caben, cosas.size)) key(i) { cuadro(i, cosas[i], Modifier.weight(1f)) }
          repeat(caben - cosas.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
  }
}

/** El título de una parte de la página, con lo que lleve a la derecha. */
@Composable
fun Seccion(titulo: String, sub: String? = null, verTodas: (() -> Unit)? = null, textoVerTodas: String = "Ver todas", botones: @Composable () -> Unit = {}) {
  Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 28.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(titulo, fontSize = 20.sp, fontWeight = FontWeight.Bold)
      if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (verTodas != null) TextButton(onClick = verTodas) { Text(textoVerTodas) }
    botones()
  }
}
