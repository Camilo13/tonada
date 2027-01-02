package io.github.camilo13.tonada.iphone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.cuenta.Fase
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.cuenta.comoVa
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.MOMENTOS
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.inicio.artistasTuyos
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.debeBuscarEnInternet
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.loQueTraeElEnlace
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.saludo
import io.github.camilo13.tonada.ui.ArteDe
import io.github.camilo13.tonada.ui.ArteEspecial
import io.github.camilo13.tonada.ui.BarraTodas
import io.github.camilo13.tonada.ui.BusquedaEnLinea
import io.github.camilo13.tonada.ui.CabeceraDePestana
import io.github.camilo13.tonada.ui.CajaSinInternet
import io.github.camilo13.tonada.ui.CampoDeBusqueda
import io.github.camilo13.tonada.ui.Cargando
import io.github.camilo13.tonada.ui.Carrusel
import io.github.camilo13.tonada.ui.ConLetras
import io.github.camilo13.tonada.ui.CuadroTonal
import io.github.camilo13.tonada.ui.EnLinea
import io.github.camilo13.tonada.ui.FilaDeCancion
import io.github.camilo13.tonada.ui.FilaEnlace
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LineaSinInternet
import io.github.camilo13.tonada.ui.Nota
import io.github.camilo13.tonada.ui.Seccion
import io.github.camilo13.tonada.ui.Tarjeta
import io.github.camilo13.tonada.ui.TarjetaRejilla
import io.github.camilo13.tonada.ui.TituloDeGrupo
import io.github.camilo13.tonada.ui.Vacio
import io.github.camilo13.tonada.ui.explorar
import io.github.camilo13.tonada.ui.filasDeInternet
import io.github.camilo13.tonada.ui.seccionEnInternet
import io.github.camilo13.tonada.ui.tePuedenGustar
import io.github.camilo13.tonada.ui.tusMezclas
import kotlinx.coroutines.delay

/** [FilaDeCancion] con lo de esta app. */
@Composable
fun FilaCancion(c: Cancion, alTocar: () -> Unit, numero: Int? = null, conPortada: Boolean = true, conLetras: Boolean = false, enLista: String? = null) {
  val acciones = LocalAcciones.current
  FilaDeCancion(
    c,
    suena = c.id == LocalSuena.current.id,
    alTocar = alTocar,
    abrirMenu = { acciones.capa = Capa.Menu(c, enLista) },
    numero = numero,
    margenDerecho = if (conLetras) 26.dp else 4.dp,
    portada = if (conPortada) ({ Portada(c, it) }) else null,
  )
}

// ---------- Inicio ----------

/** Lo tuyo a la mano y, con internet, las mezclas hechas con tu música y Explorar. Bajando el dedo se renuevan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaInicio(vista: Vista, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val nav = acciones.nav
  val tonada = acciones.tonada
  val inicio = tonada.inicioEnLinea
  // null hasta leer los ajustes: así no se renueva por un instante con el valor de entrada.
  val ajustes by tonada.ajustesEnLinea.collectAsState()
  val traido by inicio.paraTi.collectAsState()
  val renovando by inicio.renovando.collectAsState()
  val tuyas = remember(vista) { Tuyas(vista.canciones, vista.masEscuchadas, vista.favoritas) }
  val hayMusica = vista.canciones.isNotEmpty()
  val prendido = ajustes?.inicio == true
  val conDatos = acciones.red == Red.COBRA
  // Con datos móviles, solo si se deja escuchar en línea con ellos.
  val conInternet = prendido && acciones.hayInternet && (!conDatos || ajustes?.conDatos == true)
  LaunchedEffect(acciones.red, hayMusica, prendido) { if (prendido && acciones.hayInternet && hayMusica) inicio.siToca(conWifi = !conDatos) { tuyas } }

  val p = traido?.takeIf { conInternet }
  val noTienes = filasDeInternet(tonada.bajadas, p?.noTienes.orEmpty(), vista.canciones)
  var todas by rememberSaveable { mutableStateOf(false) }
  val suena = LocalSuena.current.id
  val fraccion = fraccionDeBajada()
  val tusArtistas = remember(vista) { artistasTuyos(tuyas).take(10) }
  val paraSorprender = remember(tusArtistas, p) { tusArtistas + p?.parecidos.orEmpty().map { it.artista.nombre } }
  val abrirArtista = { nombre: String -> nav.ir(Ruta.ArtistaDeInternet(nombre)) }

  fun LazyListScope.paraExplorar(unoAlAzar: () -> String?) =
    explorar(
      acciones.sorprendeme.estado,
      { acciones.sorprendeme.sorprender(paraSorprender, acciones::oirMezcla) { acciones.decir(it, 5_000) } },
      tusArtistas,
      unoAlAzar,
      abrir = { nav.ir(Ruta.DeRincon(it)) },
      abrirArtista,
    )

  PullToRefreshBox(renovando, { acciones.renovarInicio(tuyas) }, Modifier.fillMaxSize().statusBarsPadding()) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
      item(key = "cabecera") { CabeceraDePestana(saludo()) { IconButton(onClick = { nav.ir(Ruta.Ajustes) }) { Icon(Iconos.ajustes, "Ajustes") } } }
      if (!hayMusica) {
        item(key = "bienvenida") { Bienvenida() }
        if (conInternet) paraExplorar { (GENEROS + MOMENTOS).random().nombre }
        return@LazyColumn
      }
      if (!acciones.hayInternet) item(key = "sin-internet") { LineaSinInternet("Sin internet: aquí está lo de tu iPhone") }
      else if (prendido && !conInternet) item(key = "solo-wifi") { LineaSinInternet("Con datos móviles, lo de internet queda para el Wi-Fi", alTocar = { nav.ir(Ruta.Ajustes) }) }
      item(key = "accesos") { Accesos(vista) }
      if (conInternet && traido == null && renovando) item(key = "armando") { Cargando("Armando tus mezclas…") }
      if (p != null) {
        tusMezclas(p.mezclas, { nav.ir(Ruta.DeMezcla(it.video)) }) { c, suyo -> CaratulaDeInternet(c, suyo, RectangleShape) }
        if (noTienes.isNotEmpty()) {
          item(key = "no-tienes") { Seccion("Canciones que no tienes", "De tus mezclas · tócala y suena en línea", verTodas = if (todas || noTienes.size <= POCAS) null else ({ todas = true })) {} }
          filas(noTienes, suena, fraccion, "Canciones que no tienes", cuantas = if (todas) noTienes.size else POCAS)
        }
      }
      item(key = "nuevas") {
        val nuevas = vista.canciones.take(12)
        Seccion("Agregadas hace poco", verTodas = { nav.abrirBiblioteca(EnBiblioteca.RECIENTES) }) { CarruselDeCanciones(nuevas, "Agregadas hace poco") }
      }
      val artistas = vista.artistas.sortedByDescending { it.canciones.size }.take(12)
      if (artistas.size > 1) {
        item(key = "artistas") {
          Seccion("Tus artistas", verTodas = { nav.abrirBiblioteca(EnBiblioteca.ARTISTAS) }, textoVerTodas = "Ver todos") {
            Carrusel(artistas, { it.nombre }) { a ->
              Tarjeta(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Artista(a.nombre)) }, redonda = true) { Portada(a.muestra, it, CircleShape, grande = true) }
            }
          }
        }
      }
      if (p != null) tePuedenGustar(p, abrirArtista) { nombre, imagen, suyo -> RetratoDeArtista(nombre, imagen, suyo) }
      if (vista.recientes.size > 3) {
        item(key = "volver") { Seccion("Volver a escuchar") { CarruselDeCanciones(vista.recientes.take(12), "Escuchadas hace poco") } }
      }
      if (conInternet) paraExplorar { paraSorprender.randomOrNull() }
      item(key = "pie") {
        Text(
          "${plural(vista.canciones.size, "canción", "canciones")} en el iPhone · ${formatoTamano(vista.tamanoTotal)}",
          color = MaterialTheme.colorScheme.outline,
          fontSize = 14.sp,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        )
      }
    }
  }
}

private const val POCAS = 4

@Composable
private fun CarruselDeCanciones(canciones: List<Cancion>, origen: String) {
  val acciones = LocalAcciones.current
  Carrusel(canciones, { it.id }) { c ->
    Tarjeta(c.titulo, c.artista, { acciones.reproducir(canciones, canciones.indexOf(c), origen) }) { Portada(c, it, RoundedCornerShape(8.dp), grande = true) }
  }
}

/** Sin música todavía: de dónde puede llegar. */
@Composable
private fun Bienvenida() {
  val tonada = LocalAcciones.current.tonada
  val cuenta by tonada.cuenta.estado.collectAsState()
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    if (cuenta.fase == Fase.ADENTRO) {
      Vacio(Iconos.nube, "Tu música viene en camino", comoVa(cuenta, ahoraMs()))
    } else {
      Vacio(
        Iconos.nota,
        "Tu música, siempre contigo",
        "Búscala en internet y guárdala, o entra con tu cuenta y la de tus otros aparatos baja sola. También puedes traer audios de la app Archivos, o compartirlos con Tonada desde otra app.",
      )
    }
    if (cuenta.fase == Fase.AFUERA) Button(onClick = tonada.cuenta::entrar) { Text("Entrar con Google") }
    if (cuenta.fase == Fase.ENTRANDO) Text("Termina de entrar en la página de Google.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    cuenta.aviso?.takeIf { cuenta.fase == Fase.AFUERA }?.let { Text(it.texto, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    OutlinedButton(onClick = tonada.apple.elegirAudios, modifier = Modifier.padding(top = 8.dp)) { Text("Elegir audios en Archivos") }
  }
}

/** Los accesos rápidos de arriba: Me gusta, las escuchadas, las más escuchadas y las listas. */
@Composable
private fun Accesos(vista: Vista) {
  val nav = LocalAcciones.current.nav
  class Acceso(val titulo: String, val id: String, val arte: @Composable (Modifier) -> Unit)
  val accesos =
    buildList {
        add(Acceso("Me gusta", Ruta.FAVORITAS) { ArteDe(ArteEspecial.FAVORITAS, it, redondeo = 0) })
        if (vista.recientes.isNotEmpty()) add(Acceso("Escuchadas hace poco", Ruta.RECIENTES) { ArteDe(ArteEspecial.RECIENTES, it, redondeo = 0) })
        if (vista.masEscuchadas.isNotEmpty()) add(Acceso("Las que más escuchas", Ruta.MAS) { ArteDe(ArteEspecial.MAS, it, redondeo = 0) })
        vista.listas.forEach { l -> add(Acceso(l.lista.nombre, l.lista.id) { ArteDeLista(l.canciones, it, redondeo = 0) }) }
      }
      .take(6)
  FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    maxItemsInEachRow = 2,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    accesos.forEach { a ->
      Row(
        Modifier.weight(1f).heightIn(min = 58.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { nav.ir(Ruta.Lista(a.id)) },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        a.arte(Modifier.size(58.dp))
        Spacer(Modifier.width(10.dp))
        Text(a.titulo, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp, modifier = Modifier.padding(end = 8.dp))
      }
    }
    if (accesos.size % 2 == 1) Spacer(Modifier.weight(1f))
  }
}

// ---------- Buscar ----------

@Composable
fun PantallaBuscar(vista: Vista, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val nav = acciones.nav
  // Al tocar una canción para que suene se cierra el teclado: si no, tapa el reproductor.
  val foco = LocalFocusManager.current
  val texto = acciones.busqueda
  // Se busca un instante después de dejar de escribir; en internet, un poco más.
  var consulta by remember { mutableStateOf(texto.trim()) }
  LaunchedEffect(texto) {
    delay(BusquedaEnLinea.ESPERA_LOCAL_MS)
    consulta = texto.trim()
  }
  val r = remember(consulta, vista) { buscar(consulta, vista.canciones, vista.artistas, vista.albumes, vista.listas) }
  val enlace = remember(consulta) { loQueTraeElEnlace(consulta) }
  val enLinea = acciones.enLinea
  val hayInternet = acciones.hayInternet
  val tipo = acciones.tipoDeBusqueda
  LaunchedEffect(consulta, hayInternet, enLinea.intento, tipo) { enLinea.buscar(if (enlace == null) consulta else "", hayInternet, tipo) }
  val conInternet = hayInternet && debeBuscarEnInternet(consulta)
  val filas = filasDeInternet(acciones.tonada.bajadas, (enLinea.estado as? EnLinea.Listo)?.pagina?.canciones.orEmpty(), vista.canciones)
  val suena = LocalSuena.current.id
  val fraccion = fraccionDeBajada()
  // Con «En internet» abajo, de las tuyas se ven unas pocas primero.
  var todasLasTuyas by rememberSaveable(consulta) { mutableStateOf(false) }
  LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
    item(key = "cabecera") { CabeceraDePestana("Buscar") }
    item(key = "entrada") { CampoDeBusqueda(texto, { acciones.busqueda = it }, "¿Qué quieres escuchar?", KeyboardActions(onSearch = { foco.clearFocus() })) }
    when {
      enlace != null -> item(key = "enlace") { EnlacePegado(enlace, vista) { acciones.busqueda = it } }
      consulta.isEmpty() && vista.canciones.isEmpty() -> item(key = "vacio") { Vacio(Iconos.buscar, "Busca en internet", "Escribe una canción o un artista para oírlo en línea o guardarlo. $PEGAR_UN_ENLACE") }
      consulta.isEmpty() -> {
        item(key = "pegar") { Nota(PEGAR_UN_ENLACE) }
        item(key = "chips") {
          Seccion("Tus artistas") {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              vista.artistas.sortedByDescending { it.canciones.size }.take(30).forEach { a -> SuggestionChip(onClick = { nav.ir(Ruta.Artista(a.nombre)) }, label = { Text(a.nombre) }) }
            }
          }
        }
      }
      r.vacio && conInternet ->
        item(key = "nada") { Text("No tienes «$consulta» en el iPhone.", Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
      r.vacio -> item(key = "nada") { Vacio(Iconos.buscar, "No tienes «$consulta» en el iPhone", "Busca por el nombre de la canción, el artista o el álbum.") }
      else -> {
        if (r.artistas.isNotEmpty()) {
          item(key = "t-artistas") { TituloDeGrupo("Artistas") }
          items(r.artistas.take(5), key = { "a:" + it.nombre }) { a ->
            FilaEnlace(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Artista(a.nombre)) }, redonda = true) { Portada(a.muestra, it, CircleShape) }
          }
        }
        if (r.canciones.isNotEmpty()) {
          val canciones = r.canciones.take(100)
          val recortar = conInternet && !todasLasTuyas && canciones.size > POCAS_TUYAS
          item(key = "t-canciones") { TituloDeGrupo(if (conInternet) "En tu iPhone" else "Canciones") }
          itemsIndexed(if (recortar) canciones.take(POCAS_TUYAS) else canciones, key = { _, c -> "c:" + c.id }) { i, c ->
            FilaCancion(
              c,
              alTocar = {
                foco.clearFocus()
                acciones.reproducir(canciones, i, "Búsqueda «$consulta»")
              },
            )
          }
          if (recortar) item(key = "c-todas") { TextButton(onClick = { todasLasTuyas = true }, Modifier.padding(start = 4.dp)) { Text("Ver las ${canciones.size}") } }
        }
        if (r.albumes.isNotEmpty()) {
          item(key = "t-albumes") { TituloDeGrupo("Álbumes") }
          items(r.albumes.take(5), key = { "l:" + it.nombre }) { a -> FilaEnlace(a.nombre, a.artista, { nav.ir(Ruta.Album(a.nombre)) }) { Portada(a.muestra, it) } }
        }
        if (r.listas.isNotEmpty()) {
          item(key = "t-listas") { TituloDeGrupo("Listas") }
          items(r.listas, key = { "p:" + it.lista.id }) { l ->
            FilaEnlace(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Lista(l.lista.id)) }) { ArteDeLista(l.canciones, it) }
          }
        }
      }
    }
    if (enlace == null && conInternet) {
      seccionEnInternet(enLinea.estado, tipo, { acciones.tipoDeBusqueda = it }, enLinea::reintentar, enLinea::verMas) { filas(filas, suena, fraccion, "En internet: «$consulta»", { foco.clearFocus() }) }
    } else if (enlace == null && debeBuscarEnInternet(consulta)) {
      item(key = "sin-internet") { CajaSinInternet() }
    }
  }
}

/** Con «En internet» abajo, las de tu iPhone que se ven antes de «Ver las N». */
private const val POCAS_TUYAS = 6

private const val PEGAR_UN_ENLACE = "También puedes pegar un enlace de YouTube o de Spotify: una canción, un álbum o una lista."

// ---------- Biblioteca ----------

@Composable
fun PantallaBiblioteca(vista: Vista, margen: PaddingValues) {
  val nav = LocalAcciones.current.nav
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    CabeceraDePestana("Biblioteca")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      EnBiblioteca.entries.forEach { p -> FilterChip(selected = p == nav.enBiblioteca, onClick = { nav.enBiblioteca = p }, label = { Text(p.nombre) }) }
    }
    Spacer(Modifier.height(4.dp))
    Box(Modifier.weight(1f)) {
      when (nav.enBiblioteca) {
        EnBiblioteca.RECIENTES -> ListaDeCanciones(vista.canciones, "Recientes", margen)
        EnBiblioteca.CANCIONES ->
          ConLetras(vista.porTitulo, margen) { estado, hayLetras -> ListaDeCanciones(vista.porTitulo, "Todas las canciones", margen, estado, conLetras = hayLetras) }
        EnBiblioteca.ARTISTAS ->
          LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
            if (vista.artistas.isEmpty()) item { Vacio(Iconos.persona, "Todavía no hay artistas") }
            items(vista.artistas, key = { it.nombre }) { a ->
              FilaEnlace(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Artista(a.nombre)) }, redonda = true) { Portada(a.muestra, it, CircleShape) }
            }
          }
        EnBiblioteca.ALBUMES -> Albumes(vista, margen)
        EnBiblioteca.LISTAS -> Listas(vista, margen)
        EnBiblioteca.CARPETAS ->
          LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
            if (vista.carpetas.isEmpty()) item { Vacio(Iconos.carpeta, "Todavía no hay carpetas") }
            items(vista.carpetas, key = { it.ruta }) { c ->
              val cuantas = plural(c.canciones.size, "canción", "canciones")
              FilaEnlace(c.nombre, if (c.padre.isNotEmpty()) "$cuantas · en ${c.padre}" else cuantas, { nav.ir(Ruta.Carpeta(c.ruta)) }) { ArteDe(ArteEspecial.CARPETA, it) }
            }
          }
      }
    }
  }
}

@Composable
private fun Albumes(vista: Vista, margen: PaddingValues) {
  val nav = LocalAcciones.current.nav
  LazyVerticalGrid(
    GridCells.Adaptive(146.dp),
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = margen.calculateBottomPadding() + 16.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    if (vista.albumes.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Vacio(Iconos.disco, "Todavía no hay álbumes", "Aparecen cuando las canciones dicen de qué álbum son.") }
    items(vista.albumes, key = { it.nombre }) { a -> TarjetaRejilla(a.nombre, a.artista, { nav.ir(Ruta.Album(a.nombre)) }) { Portada(a.muestra, it, RoundedCornerShape(8.dp), grande = true) } }
  }
}

@Composable
private fun Listas(vista: Vista, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val nav = acciones.nav
  val eliminadas by acciones.tonada.papelera.eliminadas.collectAsState()
  LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
    item(key = "crear") {
      Row(
        Modifier.fillMaxWidth().clickable { acciones.capa = Capa.NuevaLista(abrir = true) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CuadroTonal(Iconos.agregar, Modifier.size(50.dp))
        Spacer(Modifier.width(12.dp))
        Text("Crear una lista", fontWeight = FontWeight.SemiBold)
      }
    }
    item(key = "favoritas") { FilaEnlace("Me gusta", plural(vista.favoritas.size, "canción", "canciones"), { nav.ir(Ruta.Lista(Ruta.FAVORITAS)) }) { ArteDe(ArteEspecial.FAVORITAS, it) } }
    item(key = "recientes") { FilaEnlace("Escuchadas hace poco", plural(vista.recientes.size, "canción", "canciones"), { nav.ir(Ruta.Lista(Ruta.RECIENTES)) }) { ArteDe(ArteEspecial.RECIENTES, it) } }
    item(key = "mas") { FilaEnlace("Las que más escuchas", plural(vista.masEscuchadas.size, "canción", "canciones"), { nav.ir(Ruta.Lista(Ruta.MAS)) }) { ArteDe(ArteEspecial.MAS, it) } }
    if (eliminadas.isNotEmpty()) {
      item(key = "eliminadas") {
        FilaEnlace("Eliminadas", "${plural(eliminadas.size, "canción", "canciones")} · ${if (eliminadas.size == 1) "se puede" else "se pueden"} recuperar", { acciones.capa = Capa.Eliminadas }) { CuadroTonal(Iconos.basura, it) }
      }
    }
    items(vista.listas, key = { it.lista.id }) { l ->
      FilaEnlace(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Lista(l.lista.id)) }) { ArteDeLista(l.canciones, it) }
    }
  }
}

@Composable
private fun ListaDeCanciones(canciones: List<Cancion>, origen: String, margen: PaddingValues, estado: LazyListState = rememberLazyListState(), conLetras: Boolean = false) {
  val acciones = LocalAcciones.current
  val suena = LocalSuena.current
  LazyColumn(Modifier.fillMaxSize(), state = estado, contentPadding = margen) {
    item(key = "barra") { BarraTodas(canciones, suena.aleatorio && suena.origen == origen, { acciones.mezclar(canciones, origen) }) { acciones.reproducir(canciones, 0, origen) } }
    if (canciones.isEmpty()) item(key = "vacio") { Vacio(Iconos.nota, "Todavía no hay canciones") }
    itemsIndexed(canciones, key = { _, c -> c.id }) { i, c -> FilaCancion(c, alTocar = { acciones.reproducir(canciones, i, origen) }, conLetras = conLetras) }
  }
}
