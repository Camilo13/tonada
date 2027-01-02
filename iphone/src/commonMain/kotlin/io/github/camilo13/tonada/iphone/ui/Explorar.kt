package io.github.camilo13.tonada.iphone.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.PaginaDeArtista
import io.github.camilo13.tonada.inicio.PaginaDeRincon
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.inicio.cuantasDeCuantos
import io.github.camilo13.tonada.inicio.esDe
import io.github.camilo13.tonada.inicio.oyentes
import io.github.camilo13.tonada.inicio.tituloDeMezcla
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.listaDeYouTube
import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.ui.BaldosaGrande
import io.github.camilo13.tonada.ui.BotonAlAzar
import io.github.camilo13.tonada.ui.BotonEscuchar
import io.github.camilo13.tonada.ui.BotonLasQueNoTengo
import io.github.camilo13.tonada.ui.CabeceraEnInternet
import io.github.camilo13.tonada.ui.Carrusel
import io.github.camilo13.tonada.ui.Degradado
import io.github.camilo13.tonada.ui.FilaDeInternet
import io.github.camilo13.tonada.ui.FilaEnlace
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.Seccion
import io.github.camilo13.tonada.ui.Tarjeta
import io.github.camilo13.tonada.ui.Traido
import io.github.camilo13.tonada.ui.filasDeInternet
import io.github.camilo13.tonada.ui.giroDe
import io.github.camilo13.tonada.ui.girarTono
import io.github.camilo13.tonada.ui.mientras
import io.github.camilo13.tonada.ui.rememberTraido
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaEnInternet
import kotlinx.coroutines.launch

/* Las páginas a donde llevan las mezclas y Explorar. */

/** El fondo, el botón de volver y la cabecera; debajo, lo que traiga. */
@Composable
private fun Pagina(semilla: String, margen: PaddingValues, color: Color? = null, cabecera: @Composable () -> Unit, contenido: LazyListScope.() -> Unit) {
  val nav = LocalAcciones.current.nav
  Box(Modifier.fillMaxSize()) {
    Degradado(semilla, color = color)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { IconButton(onClick = nav::volver, Modifier.padding(start = 4.dp, top = 4.dp)) { Icon(Iconos.atras, "Volver") } }
      item(key = "cabecera") { cabecera() }
      contenido()
    }
  }
}

@Composable
private fun LasQueNoTengo(filas: List<FilaDeInternet>) {
  val acciones = LocalAcciones.current
  val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR }
  if (faltan > 0) BotonLasQueNoTengo(faltan) { acciones.guardarLasQueFaltan(filas) }
}

/** Pide la mezcla de una de [canciones] ([semilla]) y la pone a sonar. */
@Composable
private fun BotonDeMezcla(texto: String, canciones: List<EnInternet>, semilla: () -> EnInternet, origen: String) {
  val acciones = LocalAcciones.current
  val alcance = rememberCoroutineScope()
  var armando by remember { mutableStateOf(false) }
  BotonAlAzar(if (armando) "Armando la mezcla…" else texto, habilitado = canciones.isNotEmpty() && !armando) {
    armando = true
    alcance.launch {
      val mezcla = acciones.tonada.explorar.mezclaAlAzar(canciones, semilla())
      armando = false
      acciones.oirMezcla(mezcla, origen)
    }
  }
}

/** Unas pocas primero, para que lo de abajo quede cerca. */
private fun LazyListScope.pocas(linea: String, filas: List<FilaDeInternet>, suena: String?, fraccion: () -> Float?, origen: String, todas: Boolean, verTodas: () -> Unit) {
  if (filas.isEmpty()) return
  item(key = "t-canciones") { Seccion("Canciones", linea, verTodas = if (todas || filas.size <= POCAS) null else verTodas) {} }
  filas(filas, suena, fraccion, origen, cuantas = if (todas) filas.size else POCAS)
}

private const val POCAS = 6

private fun LazyListScope.listas(titulo: String, listas: List<ListaEnInternet>) {
  if (listas.isEmpty()) return
  item(key = titulo) {
    val acciones = LocalAcciones.current
    Seccion(titulo) {
      Carrusel(listas, { it.url }) { l ->
        Tarjeta(l.nombre, l.de, { listaDeYouTube(l.url)?.let { acciones.nav.ir(Ruta.DeYouTube(it)) } ?: acciones.decir("Esa lista no se puede abrir.") }) {
          CaratulaDeInternet(EnInternet(l.url, l.nombre, l.de, 0, l.imagen), it, RoundedCornerShape(8.dp))
        }
      }
    }
  }
}

@Composable
fun PantallaMezcla(vista: Vista, video: String, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val tonada = acciones.tonada
  val paraTi by tonada.inicioEnLinea.paraTi.collectAsState()
  val guardada = paraTi?.mezcla(video)
  // Si el Inicio se renovó y ya no está, se trae de nuevo.
  val llave = Explorar.llaveDeMezcla(video)
  @Suppress("UNCHECKED_CAST")
  val (traida, reintentar) = rememberTraido(llave, acciones.hayInternet && guardada == null, { guardada?.canciones ?: tonada.explorar.yaTraido(llave) as? List<EnInternet> }) { tonada.explorar.mezcla(video) }
  val canciones = guardada?.canciones ?: (traida as? Traido.Listo)?.valor.orEmpty()
  val m = guardada ?: Mezcla("esta canción", "", video, null, canciones)
  val filas = filasDeInternet(tonada.bajadas, canciones, vista.canciones)
  val suena = LocalSuena.current.id
  val fraccion = fraccionDeBajada()
  val origen = tituloDeMezcla(m)
  Pagina(m.nombre, margen, MaterialTheme.colorScheme.primary, {
    val sub = listOfNotNull(m.origen.ifEmpty { null }, canciones.takeIf { it.isNotEmpty() }?.let(::cuantasDeCuantos)).joinToString(" · ")
    CabeceraEnInternet("Mezcla", origen, sub.ifEmpty { null }, { ArteDeMezcla(m, 0, it.shadow(16.dp, RoundedCornerShape(8.dp))) }) {
      BotonEscuchar("Escuchar", filas.isNotEmpty()) { acciones.oir(filas, 0, origen) }
      BotonAlAzar(habilitado = filas.isNotEmpty()) { acciones.oir(filas.shuffled(), 0, origen) }
      LasQueNoTengo(filas)
    }
  }) {
    if (guardada == null) mientras(traida, reintentar)
    filas(filas, suena, fraccion, origen)
  }
}

/** Un género o un momento. */
@Composable
fun PantallaRincon(vista: Vista, r: Rincon, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val explorar = acciones.tonada.explorar
  val llave = Explorar.llaveDeRincon(r)
  val (traida, reintentar) = rememberTraido(llave, acciones.hayInternet, { explorar.yaTraido(llave) as? PaginaDeRincon }) { explorar.rincon(r) }
  val pagina = (traida as? Traido.Listo)?.valor
  val canciones = pagina?.canciones.orEmpty()
  val filas = filasDeInternet(acciones.tonada.bajadas, canciones, vista.canciones)
  val suena = LocalSuena.current.id
  val fraccion = fraccionDeBajada()
  val esGenero = r in GENEROS
  var todas by rememberSaveable { mutableStateOf(false) }
  Pagina(r.nombre, margen, girarTono(MaterialTheme.colorScheme.primary, giroDe(r)), {
    CabeceraEnInternet(if (esGenero) "Género" else "Momento", r.nombre, "De muchos artistas, de YouTube Music", { BaldosaGrande(r, it) }) {
      BotonDeMezcla("Mezcla al azar", canciones, canciones::random, "Mezcla al azar: ${r.nombre}")
      BotonEscuchar("Escuchar", filas.isNotEmpty()) { acciones.oir(filas, 0, r.nombre) }
    }
  }) {
    mientras(traida, reintentar)
    if (pagina == null) return@Pagina
    listas("Listas de la gente", pagina.listas)
    pocas("De muchos artistas, de YouTube Music", filas, suena, fraccion, r.nombre, todas) { todas = true }
    if (pagina.artistas.size > 1) {
      item(key = "artistas") {
        Seccion(if (esGenero) "Artistas de ${r.nombre.lowercase()}" else "Artistas") {
          Carrusel(pagina.artistas, { it }) { a -> Tarjeta(a, null, { acciones.nav.ir(Ruta.ArtistaDeInternet(a)) }, redonda = true) { RetratoDeArtista(a, null, it) } }
        }
      }
    }
  }
}

/** Un artista de YouTube Music: lo que no tienes de él, sus álbumes y los parecidos. */
@Composable
fun PantallaArtistaDeInternet(vista: Vista, nombre: String, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val nav = acciones.nav
  val explorar = acciones.tonada.explorar
  val llave = Explorar.llaveDeArtista(nombre)
  val (traida, reintentar) = rememberTraido(llave, acciones.hayInternet, { explorar.yaTraido(llave) as? PaginaDeArtista }) { explorar.artista(nombre) }
  val pagina = (traida as? Traido.Listo)?.valor
  val tuyo = remember(vista, nombre) { vista.artistas.firstOrNull { normalizar(it.nombre) == normalizar(nombre) } }
  val suyas = remember(pagina, nombre) { pagina?.canciones.orEmpty().let { cs -> cs.filter { esDe(it, nombre) }.ifEmpty { cs } } }
  // Las que no tienes, primero.
  val filas = filasDeInternet(acciones.tonada.bajadas, suyas, vista.canciones).sortedBy { it.estado == EstadoEnInternet.YA_LA_TIENES }
  val suena = LocalSuena.current.id
  val fraccion = fraccionDeBajada()
  val titulo = pagina?.artista?.nombre ?: nombre
  var todas by rememberSaveable { mutableStateOf(false) }
  Pagina(nombre, margen, cabecera = {
    val sub = listOfNotNull(pagina?.artista?.oyentes?.let { "${oyentes(it)} en YouTube" }, tuyo?.let { "tienes ${it.canciones.size}" }).joinToString(" · ")
    CabeceraEnInternet("Artista", titulo, sub.ifEmpty { null }, { RetratoDeArtista(titulo, pagina?.artista?.imagen, it.shadow(16.dp, CircleShape), grande = true) }) {
      BotonDeMezcla("Su mezcla", suyas, suyas::first, "Mezcla de $titulo")
      LasQueNoTengo(filas)
    }
  }) {
    if (tuyo != null) {
      item(key = "tuyas") {
        FilaEnlace("Las tuyas", "${plural(tuyo.canciones.size, "canción", "canciones")} en el iPhone", { nav.ir(Ruta.Artista(tuyo.nombre)) }) { Portada(tuyo.muestra, it) }
      }
    }
    mientras(traida, reintentar)
    if (pagina == null) return@Pagina
    pocas("Las que no tienes, primero", filas, suena, fraccion, titulo, todas) { todas = true }
    listas("Álbumes", pagina.albumes)
    if (pagina.parecidos.isNotEmpty()) {
      item(key = "parecidos") {
        Seccion("Parecidos") {
          Carrusel(pagina.parecidos, { it.url }) { a ->
            Tarjeta(a.nombre, a.oyentes?.let(::oyentes), { nav.ir(Ruta.ArtistaDeInternet(a.nombre)) }, redonda = true) { RetratoDeArtista(a.nombre, a.imagen, it) }
          }
        }
      }
    }
  }
}
