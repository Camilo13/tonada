package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.AjustesEnLinea
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Resultados
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.MOMENTOS
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.inicio.artistasTuyos
import io.github.camilo13.tonada.inicio.puedeRenovarAMano
import io.github.camilo13.tonada.inicio.textoNoSeRenovo
import io.github.camilo13.tonada.reglas.AlEscuchar
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.alEscucharEnLinea
import io.github.camilo13.tonada.reglas.debeBuscarEnInternet
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.letraDe
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reproductor.comoItem
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.coroutines.cancellation.CancellationException
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.hayRed
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Arriba de cada pestaña: el título grande, como la cabecera de la web, y a la derecha un botón.
 * El margen de la barra del celular lo pone la pantalla, para que al bajar nada pase por debajo de la hora.
 */
@Composable
private fun Cabecera(titulo: String, boton: (@Composable () -> Unit)? = null) {
  Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(titulo, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
    boton?.invoke()
  }
}

private fun saludo(): String {
  val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
  return when (hora) {
    in 5..11 -> "Buenos días"
    in 12..18 -> "Buenas tardes"
    else -> "Buenas noches"
  }
}

// ---------- Inicio ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaInicio(vista: Vista, sinRestriccion: Boolean, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val nav = acciones.navegador
  val estado = LocalEstado.current
  val contenedor = LocalContext.current.contenedor
  val inicio = contenedor.inicioEnLinea
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  // null hasta leer los ajustes: así no se renueva por un instante con el valor de entrada.
  val ajustesLeidos by contenedor.preferencias.ajustesEnLinea.collectAsStateWithLifecycle(null)
  val ajustesEnLinea = ajustesLeidos ?: AjustesEnLinea()
  val paraTi by inicio.paraTi.collectAsStateWithLifecycle()
  val renovando by inicio.renovando.collectAsStateWithLifecycle()
  val sonar = rememberSonarEnLinea(red)
  val tuyas = remember(vista) { Tuyas(vista.canciones, vista.masEscuchadas, vista.favoritas) }
  // Lo de internet se ve con Wi-Fi, o con datos si se deja escuchar en línea con datos; y no se
  // ve si en Ajustes se apagó «Mezclas y Explorar en el Inicio».
  val prendido = ajustesLeidos?.inicio == true
  val conInternet = prendido && red.hayInternet && (!red.conDatos || ajustesEnLinea.conDatos)
  LaunchedEffect(red.hayInternet, red.conDatos, vista.canciones.isEmpty(), prendido) {
    if (prendido && red.hayInternet && vista.canciones.isNotEmpty()) inicio.siToca(conWifi = !red.conDatos) { tuyas }
  }
  val p = paraTi?.takeIf { conInternet }
  val filasNoTienes = rememberFilas(p?.noTienes.orEmpty(), vista.canciones)
  val bajada by contenedor.importador.bajada.collectAsStateWithLifecycle()
  var todasNoTienes by rememberSaveable { mutableStateOf(false) }
  var sorpresa by remember { mutableStateOf<EstadoSorpresa>(EstadoSorpresa.Nada) }
  val tusArtistas = remember(vista) { artistasTuyos(tuyas).take(10) }
  val paraSorprender = remember(tusArtistas, p) { tusArtistas + p?.parecidos.orEmpty().map { it.artista.nombre } }
  fun sorprender() {
    val r = contenedor.explorar.sorprender(paraSorprender)
    sorpresa = EstadoSorpresa.Buscando(r.nombre)
    alcance.launch {
      try {
        val canciones = contenedor.explorar.canciones(r)
        sorpresa = EstadoSorpresa.Salio(r.nombre)
        sonar.sonar(conLasTuyas(canciones.shuffled(), vista.canciones), 0, "Sorpréndeme: salió ${r.nombre}")
      } catch (e: NoSePudo) {
        sorpresa = EstadoSorpresa.Nada
        acciones.decir(textoNoSeBusco(e.motivo), 5_000)
      } catch (e: CancellationException) {
        throw e
      } catch (_: RuntimeException) {
        // NewPipe puede romperse de formas raras cuando YouTube cambia.
        sorpresa = EstadoSorpresa.Nada
        acciones.decir(textoNoSeBusco(Motivo.CAMBIO), 5_000)
      }
    }
  }
  PullToRefreshBox(
    isRefreshing = renovando,
    onRefresh = {
      when {
        !prendido -> acciones.decir("Las mezclas del Inicio están apagadas en Ajustes.", 5_000, "Ajustes") { nav.ir(Ruta.Ajustes) }
        !red.hayInternet -> acciones.decir("Sin internet: aquí está lo de tu celular.")
        !puedeRenovarAMano(red.hayInternet, red.conDatos, ajustesEnLinea.conDatos) -> acciones.decir(TEXTO_SOLO_CON_WIFI, 6_000, "Ajustes") { nav.ir(Ruta.Ajustes) }
        // Termina por detrás: el aviso se da en el hilo de la pantalla.
        else -> inicio.renovar(tuyas) { motivo -> if (motivo != null) alcance.launch { acciones.decir(textoNoSeRenovo(motivo), 5_000) } }
      }
    },
    modifier = Modifier.fillMaxSize().statusBarsPadding(),
  ) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
      item(key = "cabecera") {
        Cabecera(saludo()) { IconButton(onClick = { nav.ir(Ruta.Ajustes) }) { Icon(Iconos.ajustes, "Ajustes") } }
      }
      if (!sinRestriccion) item(key = "bateria") { AvisoBateria() }
      if (!red.hayInternet) item(key = "sin-internet") { LineaSinInternet("Sin internet: aquí está lo de tu celular") }
      else if (prendido && !conInternet) item(key = "solo-wifi") { LineaSinInternet("Con datos móviles, lo de internet queda para el Wi-Fi", alTocar = { nav.ir(Ruta.Ajustes) }) }
      if (vista.canciones.isEmpty()) {
        item(key = "bienvenida") {
          Vacio(
            Iconos.nota,
            "Tu música, siempre contigo",
            "Aquí aparecen las canciones que ya tienes en el celular: las de WhatsApp, Bluetooth, Descargas o la tarjeta. Cuando llegue alguna, se verá sola.",
          )
        }
        if (conInternet) explorar(sorpresa, ::sorprender, emptyList()) { (GENEROS + MOMENTOS).map { it.nombre }.randomOrNull() }
        return@LazyColumn
      }
      item(key = "accesos") { Accesos(vista) }
      if (conInternet && paraTi == null && renovando) item(key = "armando") { Cargando("Armando tus mezclas…") }
      if (p != null) {
        paraTiArriba(
          p,
          filasNoTienes,
          todasNoTienes,
          verTodas = { todasNoTienes = true },
          suena = estado.idActual,
          fraccion = { bajada?.fraccion },
          alTocarNoTienes = { i -> sonar.sonar(filasNoTienes.map { it.cancion to it.tuya }, i, "Canciones que no tienes") },
          alBoton = { f -> alBotonDeInternet(contenedor.importador, f) },
        )
      }
      item(key = "nuevas") {
        val nuevas = vista.canciones.take(12)
        Seccion("Agregadas hace poco", verTodas = { nav.abrirBiblioteca(Pestana.RECIENTES) }) {
          Carrusel(nuevas, { it.id }) { c ->
            Tarjeta(c.titulo, c.artista, { acciones.reproducir(nuevas, nuevas.indexOf(c), "Agregadas hace poco") }) { Portada(c, it, RoundedCornerShape(8.dp)) }
          }
        }
      }
      val artistas = vista.artistas.sortedByDescending { it.canciones.size }.take(12)
      if (artistas.size > 1) {
        item(key = "artistas") {
          Seccion("Tus artistas", verTodas = { nav.abrirBiblioteca(Pestana.ARTISTAS) }, textoVerTodas = "Ver todos") {
            Carrusel(artistas, { it.nombre }) { a ->
              Tarjeta(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Artista(a.nombre)) }, redonda = true) {
                Portada(a.muestra, it, CircleShape)
              }
            }
          }
        }
      }
      if (p != null) paraTiAbajo(p)
      if (vista.recientes.size > 3) {
        item(key = "volver") {
          val pocas = vista.recientes.take(12)
          Seccion("Volver a escuchar") {
            Carrusel(pocas, { it.id }) { c ->
              Tarjeta(c.titulo, c.artista, { acciones.reproducir(pocas, pocas.indexOf(c), "Escuchadas hace poco") }) { Portada(c, it, RoundedCornerShape(8.dp)) }
            }
          }
        }
      }
      if (conInternet) explorar(sorpresa, ::sorprender, tusArtistas) { paraSorprender.randomOrNull() }
      item(key = "pie") {
        Text(
          "${plural(vista.canciones.size, "canción", "canciones")} en el celular · ${formatoTamano(vista.tamanoTotal)}",
          color = MaterialTheme.colorScheme.outline,
          fontSize = 14.sp,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        )
      }
    }
  }
}

/** Los accesos rápidos de arriba: Me gusta, las escuchadas, las más escuchadas y las listas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Accesos(vista: Vista) {
  val nav = LocalAcciones.current.navegador
  class Acceso(val titulo: String, val ruta: Ruta.Lista, val arte: @Composable (Modifier) -> Unit)
  val accesos =
    buildList {
        add(Acceso("Me gusta", Ruta.Lista(Ruta.FAVORITAS)) { ArteDe(ArteEspecial.FAVORITAS, it, redondeo = 0) })
        if (vista.recientes.isNotEmpty()) add(Acceso("Escuchadas hace poco", Ruta.Lista(Ruta.RECIENTES)) { ArteDe(ArteEspecial.RECIENTES, it, redondeo = 0) })
        if (vista.masEscuchadas.isNotEmpty()) add(Acceso("Las que más escuchas", Ruta.Lista(Ruta.MAS)) { ArteDe(ArteEspecial.MAS, it, redondeo = 0) })
        vista.listas.forEach { l -> add(Acceso(l.lista.nombre, Ruta.Lista(l.lista.id)) { ArteDeLista(l.canciones, it, redondeo = 0) }) }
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
        Modifier.weight(1f)
          .heightIn(min = 58.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
          .clickable { nav.ir(a.ruta) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaBuscar(vista: Vista, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val nav = acciones.navegador
  val estado = LocalEstado.current
  // Al tocar una canción para que suene se cierra el teclado: si no, tapa el mini reproductor.
  val foco = LocalFocusManager.current
  var texto by rememberSaveable { mutableStateOf("") }
  // Se busca un instante después de dejar de escribir, como en la web.
  var consulta by remember { mutableStateOf(texto) }
  LaunchedEffect(texto) {
    delay(BusquedaEnLinea.ESPERA_LOCAL_MS)
    consulta = texto.trim()
  }
  val r: Resultados = remember(consulta, vista) { buscar(consulta, vista.canciones, vista.artistas, vista.albumes, vista.listas) }

  // «En internet»: canciones de YouTube Music, solo si hay conexión.
  val contenedor = LocalContext.current.contenedor
  val importador = contenedor.importador
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  val hayInternet = red.hayInternet
  val ajustesEnLinea by contenedor.preferencias.ajustesEnLinea.collectAsStateWithLifecycle(AjustesEnLinea())
  // La primera vez con datos móviles, la canción que se tocó espera a que se diga cuánto gasta.
  var antesDeEscuchar by remember { mutableStateOf<FilaDeInternet?>(null) }
  val enLinea = remember { BusquedaEnLinea(contenedor.buscador, alcance) { hayRed(contenedor) } }
  // «Canciones» o «Videos y mixes»: se guarda como lo escrito, para que al volver de un artista
  // siga en lo que se eligió. Cambiarlo vuelve a buscar lo mismo escrito.
  var tipo by rememberSaveable { mutableStateOf(TipoDeBusqueda.CANCIONES) }
  LaunchedEffect(consulta, hayInternet, enLinea.intento, tipo) { enLinea.buscar(consulta, hayInternet, tipo) }
  val conInternet = hayInternet && debeBuscarEnInternet(consulta)
  val guardadas by importador.guardadas.collectAsStateWithLifecycle()
  val bajandoId by importador.bajandoId.collectAsStateWithLifecycle()
  val fila by importador.fila.collectAsStateWithLifecycle()
  val bajada by importador.bajada.collectAsStateWithLifecycle()
  val deInternet = (enLinea.estado as? EnLinea.Listo)?.pagina?.canciones.orEmpty()
  // Las que ya están en el celular, con el mismo nombre que les pondría Tonada al guardarlas.
  val tuyas: Map<String, Cancion?> =
    remember(deInternet, vista.canciones) { deInternet.associate { e -> e.id to parecida(vista.canciones, nombreDeVideo(e.titulo, e.artista).titulo, e.duracionMs) } }
  val enFila = remember(fila) { fila.map { it.id }.toSet() }
  // Se arman de nuevo solo si cambia algo de lo que muestran (no con cada letra ni cada avance).
  val filas =
    remember(deInternet, tuyas, guardadas, bajandoId, enFila) {
      deInternet.map { e -> FilaDeInternet(e, estadoEnInternet(e.id, tuyas[e.id] != null, guardadas, bajandoId, enFila), tuyas[e.id]) }
    }
  // Con «En internet» abajo, de las tuyas se ven unas pocas primero.
  var todasLasTuyas by rememberSaveable(consulta) { mutableStateOf(false) }

  LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
    item(key = "cabecera") { Cabecera("Buscar") }
    item(key = "entrada") {
      OutlinedTextField(
        value = texto,
        onValueChange = { texto = it },
        placeholder = { Text("¿Qué quieres escuchar?") },
        leadingIcon = { Icon(Iconos.buscar, null) },
        trailingIcon = {
          if (texto.isNotEmpty()) IconButton(onClick = { texto = "" }) { Icon(Iconos.cerrar, "Borrar") }
        },
        singleLine = true,
        shape = RoundedCornerShape(8.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
        colors =
          OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      )
    }
    when {
      consulta.isEmpty() && vista.canciones.isEmpty() ->
        item(key = "vacio") {
          Vacio(
            Iconos.buscar,
            "Todavía no hay canciones",
            "Cuando tengas música en el celular, aquí podrás buscarla por nombre, artista o álbum. Con internet, también puedes buscarla en YouTube Music y guardarla.",
          )
        }
      consulta.isEmpty() -> {
        val artistas = vista.artistas.sortedByDescending { it.canciones.size }.take(30)
        item(key = "chips") {
          Seccion("Tus artistas") {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              artistas.forEach { a -> SuggestionChip(onClick = { nav.ir(Ruta.Artista(a.nombre)) }, label = { Text(a.nombre) }) }
            }
          }
        }
        if (hayInternet) {
          item(key = "generos") { Seccion("Géneros") { Baldosas(GENEROS) { nav.ir(Ruta.Rincon(it.nombre, it.consulta)) } } }
        }
      }
      r.vacio && conInternet ->
        item(key = "nada") {
          Text("No tienes «$consulta» en el celular.", Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      r.vacio ->
        item(key = "nada") {
          Vacio(
            Iconos.buscar,
            "No tienes «$consulta» en el celular",
            "Busca por el nombre de la canción, el artista o el álbum. Las canciones que te lleguen o descargues aparecen solas.",
          )
        }
      else -> {
        if (r.artistas.isNotEmpty()) {
          item(key = "t-artistas") { Titulo("Artistas") }
          items(r.artistas.take(5), key = { "a:" + it.nombre }) { a ->
            FilaEnlace(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Artista(a.nombre)) }, redonda = true) { Portada(a.muestra, it, CircleShape) }
          }
        }
        if (r.canciones.isNotEmpty()) {
          val origen = "Búsqueda «$consulta»"
          val canciones = r.canciones.take(100)
          val recortar = conInternet && !todasLasTuyas && canciones.size > POCAS_TUYAS
          item(key = "t-canciones") { Titulo(if (conInternet) "En tu celular" else "Canciones") }
          itemsIndexed(if (recortar) canciones.take(POCAS_TUYAS) else canciones, key = { _, c -> "c:" + c.id }) { i, c ->
            FilaCancion(
              c,
              suena = c.id == estado.idActual,
              alTocar = {
                foco.clearFocus()
                acciones.reproducir(canciones, i, origen)
              },
            )
          }
          if (recortar) {
            item(key = "c-todas") {
              TextButton(onClick = { todasLasTuyas = true }, Modifier.padding(start = 4.dp)) { Text("Ver las ${canciones.size}") }
            }
          }
        }
        if (r.albumes.isNotEmpty()) {
          item(key = "t-albumes") { Titulo("Álbumes") }
          items(r.albumes.take(5), key = { "l:" + it.nombre }) { a ->
            FilaEnlace(a.nombre, a.artista, { nav.ir(Ruta.Album(a.nombre)) }) { Portada(a.muestra, it) }
          }
        }
        if (r.listas.isNotEmpty()) {
          item(key = "t-listas") { Titulo("Listas") }
          items(r.listas, key = { "p:" + it.lista.id }) { l ->
            FilaEnlace(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Lista(l.lista.id)) }) { ArteDeLista(l.canciones, it) }
          }
        }
      }
    }
    if (consulta.isNotEmpty()) {
      if (conInternet) {
        seccionEnInternet(
          estado = enLinea.estado,
          filas = filas,
          suena = estado.idActual,
          fraccion = { bajada?.fraccion },
          tipo = tipo,
          alElegir = { tipo = it },
          alBoton = { f ->
            when (f.estado) {
              EstadoEnInternet.PARA_GUARDAR -> importador.guardarDeInternet(f.cancion.id, f.cancion.titulo)
              EstadoEnInternet.EN_FILA,
              EstadoEnInternet.BAJANDO -> importador.quitarDeFila(f.cancion.id)
              EstadoEnInternet.GUARDADA,
              EstadoEnInternet.YA_LA_TIENES -> Unit
            }
          },
          alTocar = { f ->
            foco.clearFocus()
            when (alEscucharEnLinea(red.conDatos, ajustesEnLinea.conDatos, ajustesEnLinea.avisado)) {
              AlEscuchar.ESCUCHAR -> escucharDeInternet(acciones, filas, f, consulta)
              AlEscuchar.AVISAR_GASTO -> antesDeEscuchar = f
              // Con datos y solo para Wi-Fi: si es una que ya tienes suenan solo las tuyas; si no, se dice por qué no suena.
              AlEscuchar.SOLO_CON_WIFI ->
                if (f.tuya != null) escucharDeInternet(acciones, filas.filter { it.tuya != null }, f, consulta)
                else acciones.decir(TEXTO_SOLO_CON_WIFI, 6_000, "Ajustes") { nav.ir(Ruta.Ajustes) }
            }
          },
          reintentar = enLinea::reintentar,
          verMas = enLinea::verMas,
        )
      } else if (!hayInternet && debeBuscarEnInternet(consulta)) {
        item(key = "sin-internet") { CajaSinInternet() }
      }
    }
  }
  antesDeEscuchar?.let { f ->
    val preferencias = contenedor.preferencias
    AvisoDeDatos(
      alEscuchar = {
        antesDeEscuchar = null
        // Primero se anota que ya se preguntó, y después suena: si no, el aviso de «sigues con
        // datos» la vería sonando antes de saberlo y diría lo mismo otra vez.
        alcance.launch {
          preferencias.marcarAvisoDeDatos()
          escucharDeInternet(acciones, filas, f, consulta)
        }
      },
      soloConWifi = {
        antesDeEscuchar = null
        alcance.launch { preferencias.ponerEnLineaConDatos(false) }
        acciones.decir("Listo: escuchas en línea solo con Wi-Fi. Lo cambias en Ajustes.")
      },
      cerrar = { antesDeEscuchar = null },
    )
  }
}

/**
 * Suenan las de «En internet» desde la que tocaron: en línea, sin guardarlas. Las que ya tienes
 * suenan del celular, sin gastar internet.
 */
private fun escucharDeInternet(acciones: Acciones, filas: List<FilaDeInternet>, f: FilaDeInternet, consulta: String) {
  // Por id y no por la fila: las filas se arman de nuevo cada vez que se dibuja la pantalla, y la
  // pregunta de los datos móviles responde con las de después. Si ya no está, suena ella sola.
  val desde = filas.indexOfFirst { it.cancion.id == f.cancion.id }
  val lista = if (desde >= 0) filas else listOf(f)
  val items = lista.map { it.tuya?.comoItem() ?: it.cancion.comoItem() }
  acciones.reproducirItems(items, desde.coerceAtLeast(0), "En internet: «$consulta»")
}

/** Con «En internet» abajo, las de tu celular que se ven antes de «Ver las N». */
private const val POCAS_TUYAS = 6

@Composable
private fun Titulo(texto: String) {
  Text(texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 8.dp))
}

// ---------- Biblioteca ----------

@Composable
fun PantallaBiblioteca(vista: Vista, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val eliminadas by LocalContext.current.contenedor.papelera.eliminadas.collectAsStateWithLifecycle()
  val nav = acciones.navegador
  val pestana = nav.pestanaBiblioteca
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    Cabecera("Biblioteca")
    Row(
      Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Pestana.entries.forEach { p ->
        FilterChip(selected = p == pestana, onClick = { nav.pestanaBiblioteca = p }, label = { Text(p.nombre) })
      }
    }
    Spacer(Modifier.height(4.dp))
    Box(Modifier.weight(1f)) {
      when (pestana) {
        Pestana.RECIENTES -> ListaDeCanciones(vista.canciones, "Recientes", margen)
        Pestana.CANCIONES -> ListaConLetras(vista.porTitulo, "Todas las canciones", margen)
        Pestana.ARTISTAS ->
          LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
            if (vista.artistas.isEmpty()) item { Vacio(Iconos.persona, "Todavía no hay artistas") }
            items(vista.artistas, key = { it.nombre }) { a ->
              FilaEnlace(a.nombre, plural(a.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Artista(a.nombre)) }, redonda = true) { Portada(a.muestra, it, CircleShape) }
            }
          }
        Pestana.ALBUMES ->
          LazyVerticalGrid(
            GridCells.Adaptive(146.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = margen.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            if (vista.albumes.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Vacio(Iconos.disco, "Todavía no hay álbumes", "Aparecen cuando las canciones dicen de qué álbum son.") }
            items(vista.albumes, key = { it.nombre }) { a ->
              TarjetaRejilla(a.nombre, a.artista, { nav.ir(Ruta.Album(a.nombre)) }) { Portada(a.muestra, it, RoundedCornerShape(8.dp)) }
            }
          }
        Pestana.LISTAS ->
          LazyColumn(Modifier.fillMaxSize(), contentPadding = margen) {
            item(key = "crear") {
              Row(
                Modifier.fillMaxWidth().clickable { acciones.capa = Capa.NuevaLista(abrir = true) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                ArteNueva(Modifier.size(50.dp))
                Spacer(Modifier.width(12.dp))
                Text("Crear una lista", fontWeight = FontWeight.SemiBold)
              }
            }
            item(key = "favoritas") {
              FilaEnlace("Me gusta", plural(vista.favoritas.size, "canción", "canciones"), { nav.ir(Ruta.Lista(Ruta.FAVORITAS)) }) { ArteDe(ArteEspecial.FAVORITAS, it) }
            }
            item(key = "recientes") {
              FilaEnlace("Escuchadas hace poco", plural(vista.recientes.size, "canción", "canciones"), { nav.ir(Ruta.Lista(Ruta.RECIENTES)) }) { ArteDe(ArteEspecial.RECIENTES, it) }
            }
            item(key = "mas") {
              FilaEnlace("Las que más escuchas", plural(vista.masEscuchadas.size, "canción", "canciones"), { nav.ir(Ruta.Lista(Ruta.MAS)) }) { ArteDe(ArteEspecial.MAS, it) }
            }
            if (eliminadas.isNotEmpty()) {
              item(key = "eliminadas") {
                FilaEnlace("Eliminadas", "${plural(eliminadas.size, "canción", "canciones")} · ${if (eliminadas.size == 1) "se puede" else "se pueden"} recuperar", { acciones.capa = Capa.Eliminadas }) { ArteEliminadas(it) }
              }
            }
            items(vista.listas, key = { it.lista.id }) { l ->
              FilaEnlace(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { nav.ir(Ruta.Lista(l.lista.id)) }) { ArteDeLista(l.canciones, it) }
            }
          }
        Pestana.CARPETAS ->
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
private fun TarjetaRejilla(titulo: String, sub: String?, alTocar: () -> Unit, arte: @Composable (Modifier) -> Unit) {
  Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = alTocar)) {
    arte(Modifier.fillMaxWidth().aspectRatio(1f))
    Spacer(Modifier.height(10.dp))
    Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
    if (sub != null) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun ListaDeCanciones(
  canciones: List<Cancion>,
  origen: String,
  margen: PaddingValues,
  estadoLista: LazyListState = rememberLazyListState(),
  conLetras: Boolean = false,
) {
  val acciones = LocalAcciones.current
  val estado = LocalEstado.current
  LazyColumn(Modifier.fillMaxSize(), state = estadoLista, contentPadding = margen) {
    item(key = "barra") { BarraTodas(canciones, origen, estado.aleatorio && estado.origen == origen) }
    if (canciones.isEmpty()) item(key = "vacio") { Vacio(Iconos.nota, "Todavía no hay canciones") }
    itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
      FilaCancion(c, suena = c.id == estado.idActual, alTocar = { acciones.reproducir(canciones, i, origen) }, margenDerecho = if (conLetras) 26.dp else 4.dp)
    }
  }
}

/**
 * Canciones de la A a la Z con la barra de letras a la derecha: tocar o arrastrar sobre una
 * letra salta a las canciones que empiezan por ella, como en la web.
 */
@Composable
private fun ListaConLetras(canciones: List<Cancion>, origen: String, margen: PaddingValues) {
  val estadoLista = rememberLazyListState()
  val alcance = rememberCoroutineScope()
  val primeras by remember(canciones) {
    derivedStateOf {
      val m = LinkedHashMap<String, Int>()
      canciones.forEachIndexed { i, c -> m.putIfAbsent(letraDe(c.titulo), i) }
      m
    }
  }
  val letras = primeras.keys.toList()
  var burbuja by remember { mutableStateOf<String?>(null) }
  Box(Modifier.fillMaxSize()) {
    ListaDeCanciones(canciones, origen, margen, estadoLista, conLetras = letras.size >= 3)
    if (letras.size >= 3) {
      var alto by remember { mutableIntStateOf(1) }
      fun ir(y: Float) {
        val i = (y / alto * letras.size).toInt().coerceIn(0, letras.lastIndex)
        val l = letras[i]
        burbuja = l
        // +1 por la barra de arriba (cuántas son y los botones).
        alcance.launch { estadoLista.scrollToItem(primeras.getValue(l) + 1) }
      }
      Column(
        Modifier.align(Alignment.CenterEnd)
          .padding(top = 56.dp, bottom = margen.calculateBottomPadding() + 8.dp, end = 2.dp)
          .fillMaxHeight()
          .width(24.dp)
          .onSizeChanged { alto = it.height.coerceAtLeast(1) }
          .pointerInput(letras) {
            detectVerticalDragGestures(
              onDragStart = { ir(it.y) },
              onDragEnd = { burbuja = null },
              onDragCancel = { burbuja = null },
            ) { cambio, _ -> ir(cambio.position.y) }
          }
          .pointerInput(letras) {
            detectTapGestures(onTap = {
              ir(it.y)
              alcance.launch {
                delay(500)
                burbuja = null
              }
            })
          },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        letras.forEach { l -> Text(l, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
      }
      burbuja?.let { l ->
        Box(
          Modifier.align(Alignment.Center).size(72.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
          contentAlignment = Alignment.Center,
        ) {
          Text(l, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }
  }
}
