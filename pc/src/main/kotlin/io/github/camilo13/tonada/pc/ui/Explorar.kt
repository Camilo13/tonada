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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.MOMENTOS
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.PaginaDeArtista
import io.github.camilo13.tonada.inicio.PaginaDeRincon
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.inicio.cuantasDeCuantos
import io.github.camilo13.tonada.inicio.esDe
import io.github.camilo13.tonada.inicio.suscriptores
import io.github.camilo13.tonada.inicio.tituloDeMezcla
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.listaDeYouTube
import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.ui.Baldosas
import io.github.camilo13.tonada.ui.FilaDeInternet
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.PestanaExplorar
import io.github.camilo13.tonada.ui.TarjetaSorprendeme
import io.github.camilo13.tonada.ui.Traido
import io.github.camilo13.tonada.ui.rememberTraido
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.Motivo
import kotlinx.coroutines.launch

/** Al final del Inicio: Sorpréndeme (de [paraSorprender] puede salir un artista) y los géneros, artistas y momentos. */
fun LazyListScope.explorar(tusArtistas: List<String>, paraSorprender: List<String>, vista: Vista) {
  item(key = "explorar") {
    val v = LocalVentana.current
    Column {
      Seccion("Explorar", "Para cuando quieres algo distinto")
      TarjetaSorprendeme(v.sorprendeme.estado, Modifier.padding(horizontal = 12.dp)) {
        v.sorprendeme.sorprender(paraSorprender, { canciones, origen -> v.oirMezcla(canciones, origen, vista) }, v::decir)
      }
    }
  }
  item(key = "explorar-pestanas") { PestanasExplorar(tusArtistas) { paraSorprender.randomOrNull() } }
}

@Composable
private fun PestanasExplorar(tusArtistas: List<String>, unoAlAzar: () -> String?) {
  var pestana by rememberSaveable { mutableStateOf(PestanaExplorar.GENEROS) }
  Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (p in PestanaExplorar.entries) FilterChip(pestana == p, { pestana = p }, { Text(p.nombre) }) }
    Spacer(Modifier.height(8.dp))
    when (pestana) {
      PestanaExplorar.GENEROS -> Rincones(GENEROS)
      PestanaExplorar.MOMENTOS -> Rincones(MOMENTOS, giro = GIRO_DE_MOMENTOS)
      PestanaExplorar.ARTISTAS -> BuscarArtista(tusArtistas, unoAlAzar)
    }
  }
}

/** Los momentos no empiezan en el mismo color que los géneros. */
internal const val GIRO_DE_MOMENTOS = 180f

/** Los géneros o los momentos en baldosas: las que quepan en cada fila. */
@Composable
fun Rincones(rincones: List<Rincon>, giro: Float = 0f) {
  val v = LocalVentana.current
  BoxWithConstraints { Baldosas(rincones, porFila = (maxWidth / 170.dp).toInt().coerceIn(2, 6), giro = giro) { v.ir(Pagina.DeRincon(it)) } }
}

@Composable
private fun BuscarArtista(tusArtistas: List<String>, unoAlAzar: () -> String?) {
  val v = LocalVentana.current
  var texto by rememberSaveable { mutableStateOf("") }
  fun ir(nombre: String) {
    if (nombre.isNotBlank()) v.ir(Pagina.ArtistaDeInternet(nombre.trim()))
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
      OutlinedTextField(
        texto,
        { texto = it },
        Modifier.weight(1f, fill = false).widthIn(max = 420.dp).fillMaxWidth().escribiendo(),
        placeholder = { Text("Busca un artista") },
        leadingIcon = { Icon(Iconos.persona, null, Modifier.size(20.dp)) },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { ir(texto) }),
      )
      BotonConIcono(Iconos.aleatorio, "Uno al azar") { unoAlAzar()?.let(::ir) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (a in tusArtistas) SuggestionChip({ ir(a) }, { Text(a) }) }
  }
}

// ---------- Las páginas ----------

/** Una página de internet: el encabezado y debajo lo que traiga. */
@Composable
private fun DeInternet(encabezado: @Composable () -> Unit, contenido: LazyListScope.() -> Unit) {
  val lista = rememberLazyListState()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = lista, contentPadding = PaddingValues(start = MARGEN, end = MARGEN, bottom = 24.dp)) {
      item(key = "encabezado") { encabezado() }
      contenido()
    }
    BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
  }
}

/** Mientras se trae, o por qué no se pudo. */
private fun LazyListScope.mientras(estado: Traido<*>, reintentar: () -> Unit) {
  when (estado) {
    Traido.Cargando -> item(key = "cargando") { Esperando("Trayendo de YouTube Music…") }
    is Traido.Fallo -> item(key = "fallo") { if (estado.motivo == Motivo.SIN_INTERNET) Nota("Sin internet. Cuando vuelva, se trae solo.") else NoLlego(textoNoSeBusco(estado.motivo), reintentar) }
    is Traido.Listo -> Unit
  }
}

@Composable
private fun BotonLasQueNoTengo(filas: List<FilaDeInternet>) {
  val v = LocalVentana.current
  val faltan = filas.filter { it.estado == EstadoEnInternet.PARA_GUARDAR }
  if (faltan.isNotEmpty()) BotonConIcono(Iconos.descargar, textoLasQueNoTengo(faltan.size)) { v.guardar(faltan) }
}

@Composable
fun PaginaDeMezcla(m: Mezcla, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val filas = filasDeInternet(m.canciones, vista.canciones)
  val origen = tituloDeMezcla(m)
  DeInternet({
    Encabezado(origen, "Mezcla", "${m.origen} · ${cuantasDeCuantos(m.canciones)}", volver = true, arte = { ArteDeMezcla(m, 0, it) }) {
      BotonConIcono(Iconos.play, "Oír", lleno = true) { v.oir(filas, 0, origen) }
      BotonConIcono(Iconos.aleatorio, "Mezclar") { v.oir(filas.shuffled(), 0, origen) }
      BotonLasQueNoTengo(filas)
    }
  }) {
    filas(filas, suena, origen)
  }
}

/** Un botón que pide la mezcla de una canción y la pone a sonar. */
@Composable
private fun BotonDeMezcla(texto: String, canciones: List<EnInternet>, semilla: () -> EnInternet, origen: String, vista: Vista) {
  val v = LocalVentana.current
  val alcance = rememberCoroutineScope()
  var armando by remember { mutableStateOf(false) }
  BotonConIcono(Iconos.aleatorio, if (armando) "Armando la mezcla…" else texto, activo = canciones.isNotEmpty() && !armando) {
    armando = true
    alcance.launch {
      val mezcla = v.tonada.explorar.mezclaAlAzar(canciones, semilla())
      armando = false
      v.oirMezcla(mezcla, origen, vista)
    }
  }
}

/** Un género o un momento. */
@Composable
fun PaginaDeRincon(r: Rincon, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val explorar = v.tonada.explorar
  val llave = Explorar.llaveDeRincon(r)
  val (traida, reintentar) = rememberTraido(llave, v.hayRed != false, { explorar.yaTraido(llave) as? PaginaDeRincon }) { explorar.rincon(r) }
  val pagina = (traida as? Traido.Listo)?.valor
  val canciones = pagina?.canciones.orEmpty()
  val filas = filasDeInternet(canciones, vista.canciones)
  val esGenero = r in GENEROS
  var todas by rememberSaveable { mutableStateOf(false) }
  DeInternet({
    Encabezado(r.nombre, if (esGenero) "Género" else "Momento", "De muchos artistas, de YouTube Music", volver = true, arte = { CuadroDeRincon(r, it) }) {
      BotonConIcono(Iconos.play, "Oír", lleno = true, activo = filas.isNotEmpty()) { v.oir(filas, 0, r.nombre) }
      BotonDeMezcla("Mezcla al azar", canciones, canciones::random, "Mezcla al azar: ${r.nombre}", vista)
    }
  }) {
    mientras(traida, reintentar)
    if (pagina == null) return@DeInternet
    fila("Listas de la gente", pagina.listas) { _, l, modifier -> TarjetaDeLista(l, modifier) }
    algunas("Canciones", null, filas, suena, r.nombre, todas) { todas = true }
    if (pagina.artistas.size > 1) {
      fila(if (esGenero) "Artistas de ${r.nombre.lowercase()}" else "Artistas", pagina.artistas) { _, a, modifier ->
        Tarjeta(a, null, { v.ir(Pagina.ArtistaDeInternet(a)) }, modifier) { RetratoDeArtista(a, null, Modifier.fillMaxWidth().aspectRatio(1f)) }
      }
    }
  }
}

/** Un artista de YouTube Music: lo que no tienes de él, sus álbumes y los parecidos. */
@Composable
fun PaginaDeArtistaDeInternet(nombre: String, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val explorar = v.tonada.explorar
  val llave = Explorar.llaveDeArtista(nombre)
  val (traida, reintentar) = rememberTraido(llave, v.hayRed != false, { explorar.yaTraido(llave) as? PaginaDeArtista }) { explorar.artista(nombre) }
  val pagina = (traida as? Traido.Listo)?.valor
  val tuyo = remember(vista, nombre) { vista.artistas.firstOrNull { normalizar(it.nombre) == normalizar(nombre) } }
  val suyas = remember(pagina, nombre) { pagina?.canciones.orEmpty().let { cs -> cs.filter { esDe(it, nombre) }.ifEmpty { cs } } }
  // Las que no tienes, primero.
  val filas = filasDeInternet(suyas, vista.canciones).sortedBy { it.estado == EstadoEnInternet.YA_LA_TIENES }
  val titulo = pagina?.artista?.nombre ?: nombre
  var todas by rememberSaveable { mutableStateOf(false) }
  DeInternet({
    val sub = listOfNotNull(pagina?.artista?.suscriptores?.let { "${suscriptores(it)} en YouTube" }, tuyo?.let { "tienes ${it.canciones.size}" }).joinToString(" · ")
    Encabezado(titulo, "Artista", sub.ifEmpty { null }, volver = true, arte = { RetratoDeArtista(titulo, pagina?.artista?.imagen, it) }) {
      BotonConIcono(Iconos.play, "Oír", lleno = true, activo = filas.isNotEmpty()) { v.oir(filas, 0, titulo) }
      BotonDeMezcla("Su mezcla", suyas, suyas::first, "Mezcla de $titulo", vista)
      BotonLasQueNoTengo(filas)
      if (tuyo != null) BotonConIcono(Iconos.nota, "Las tuyas: ${plural(tuyo.canciones.size, "canción", "canciones")}") { v.ir(Pagina.Artista(tuyo.nombre)) }
    }
  }) {
    mientras(traida, reintentar)
    if (pagina == null) return@DeInternet
    algunas("Canciones", "Las que no tienes, primero", filas, suena, titulo, todas) { todas = true }
    fila("Álbumes", pagina.albumes) { _, l, modifier -> TarjetaDeLista(l, modifier) }
    fila("Parecidos", pagina.parecidos) { _, a, modifier ->
      Tarjeta(a.nombre, a.suscriptores?.let(::suscriptores), { v.ir(Pagina.ArtistaDeInternet(a.nombre)) }, modifier) { RetratoDeArtista(a.nombre, a.imagen, Modifier.fillMaxWidth().aspectRatio(1f)) }
    }
  }
}

private const val POCAS_EN_PAGINA = 10

/** Unas pocas primero, para que lo de abajo quede cerca. */
private fun LazyListScope.algunas(titulo: String, sub: String?, filas: List<FilaDeInternet>, suena: String?, origen: String, todas: Boolean, verTodas: () -> Unit) {
  if (filas.isEmpty()) return
  item(key = "t:$titulo") { Seccion(titulo, sub, if (todas || filas.size <= POCAS_EN_PAGINA) null else verTodas) }
  filas(filas, suena, origen, cuantas = if (todas) filas.size else POCAS_EN_PAGINA)
}

@Composable
private fun TarjetaDeLista(l: ListaEnInternet, modifier: Modifier) {
  val v = LocalVentana.current
  Tarjeta(l.nombre, l.de, { listaDeYouTube(l.url)?.let { v.ir(Pagina.DeYouTube(it)) } ?: v.decir("Esa lista no se puede abrir.") }, modifier) {
    PortadaDeInternet(l.imagen, l.de ?: l.nombre, Modifier.fillMaxWidth().aspectRatio(1f), grande = true, forma = RoundedCornerShape(8.dp))
  }
}
