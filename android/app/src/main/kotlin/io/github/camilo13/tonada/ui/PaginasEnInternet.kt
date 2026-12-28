package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.PaginaDeArtista
import io.github.camilo13.tonada.inicio.PaginaDeRincon
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.inicio.cuantasDeCuantos
import io.github.camilo13.tonada.inicio.esDe
import io.github.camilo13.tonada.inicio.suscriptores
import io.github.camilo13.tonada.inicio.tituloDeMezcla
import io.github.camilo13.tonada.reglas.COMO_TRAER_ME_GUSTA
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.LISTA_QUE_NO_SE_VE
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.SOLO_LAS_PRIMERAS
import io.github.camilo13.tonada.reglas.SPOTIFY_CAMBIO
import io.github.camilo13.tonada.reglas.SPOTIFY_NO_LA_TIENE
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.artistasDe
import io.github.camilo13.tonada.reglas.cancionDeSpotify
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.reglas.otraVersion
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.soloLasPrimerasDeYouTube
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reglas.tituloParaBuscar
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.MAXIMO_DE_LISTA
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cómo va lo que se trae para una página de internet. */
sealed interface Traido<out T> {
  data object Cargando : Traido<Nothing>

  data class Listo<T>(val valor: T) : Traido<T>

  data class Fallo(val motivo: Motivo) : Traido<Nothing>
}

/**
 * Lo de una página: lo de hoy sin esperar, o se trae (y se vuelve a traer al tocar Reintentar o
 * al volver el internet). Devuelve también cómo reintentar.
 */
@Composable
fun <T : Any> rememberTraido(llave: String, hayInternet: Boolean, ya: () -> T?, traer: suspend () -> T): Pair<Traido<T>, () -> Unit> {
  var intento by remember { mutableIntStateOf(0) }
  var estado by remember(llave) { mutableStateOf<Traido<T>>(ya()?.let { Traido.Listo(it) } ?: Traido.Cargando) }
  LaunchedEffect(llave, intento, hayInternet) {
    if (estado is Traido.Listo) return@LaunchedEffect
    if (!hayInternet) {
      estado = Traido.Fallo(Motivo.SIN_INTERNET)
      return@LaunchedEffect
    }
    estado = Traido.Cargando
    estado =
      try {
        Traido.Listo(traer())
      } catch (e: NoSePudo) {
        Traido.Fallo(e.motivo)
      } catch (e: CancellationException) {
        throw e
      } catch (_: RuntimeException) {
        Traido.Fallo(Motivo.CAMBIO)
      }
  }
  return estado to { intento++ }
}

/** Mientras se trae, o por qué no se pudo, con Reintentar. */
fun LazyListScope.mientras(estado: Traido<*>, reintentar: () -> Unit, trayendo: String = "Trayendo de YouTube Music…", textoDeFalla: (Motivo) -> String = ::textoNoSeBusco) {
  when (estado) {
    Traido.Cargando -> item(key = "cargando") { Cargando(trayendo) }
    is Traido.Fallo ->
      item(key = "fallo") {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
          Text(if (estado.motivo == Motivo.SIN_INTERNET) "Sin internet. Cuando vuelva, se trae solo." else textoDeFalla(estado.motivo), color = MaterialTheme.colorScheme.onSurfaceVariant)
          if (estado.motivo != Motivo.SIN_INTERNET) TextButton(onClick = reintentar) { Text("Reintentar") }
        }
      }
    is Traido.Listo<*> -> Unit
  }
}

/** Arriba de una página de internet: la carátula, qué es, el nombre, de dónde sale y los botones. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CabeceraEnInternet(tipo: String, titulo: String, sub: String?, arte: @Composable (Modifier) -> Unit, botones: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    arte(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 230.dp).fillMaxWidth(0.6f).aspectRatio(1f))
    Spacer(Modifier.height(20.dp))
    Text(tipo, style = MaterialTheme.typography.labelLarge, color = colorAcentoTexto, fontWeight = FontWeight.Bold)
    Text(titulo, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { botones() }
  }
}

@Composable
private fun BotonEscuchar(texto: String, habilitado: Boolean = true, alTocar: () -> Unit) {
  Button(onClick = alTocar, enabled = habilitado, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
    Icon(Iconos.play, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(texto)
  }
}

@Composable
private fun BotonAlAzar(texto: String = "Al azar", habilitado: Boolean = true, alTocar: () -> Unit) {
  FilledTonalButton(onClick = alTocar, enabled = habilitado) {
    Icon(Iconos.aleatorio, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(texto)
  }
}

@Composable
private fun BotonGuardarLasQueFaltan(filas: List<FilaDeInternet>) {
  val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR }
  if (faltan == 0) return
  val acciones = LocalAcciones.current
  val importador = LocalContext.current.contenedor.importador
  TextButton(onClick = { guardarLasQueFaltan(importador, acciones, filas) }) {
    Icon(Iconos.descargar, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(if (faltan == 1) "La que no tengo" else "Las $faltan que no tengo")
  }
}

/** El botón de volver de arriba, sobre el color de la página. */
@Composable
private fun Volver() {
  val nav = LocalAcciones.current.navegador
  IconButton(onClick = { nav.volver() }, Modifier.padding(start = 4.dp, top = 4.dp)) { Icon(Iconos.atras, "Volver") }
}

/** Las filas de canciones de una página, con la que suena marcada y su botón ⬇. */
@Composable
private fun rememberFilasDePagina(canciones: List<EnInternet>, vista: Vista, conOtras: Boolean = false): Triple<List<FilaDeInternet>, () -> Float?, (FilaDeInternet) -> Unit> {
  val importador = LocalContext.current.contenedor.importador
  val bajada by importador.bajada.collectAsStateWithLifecycle()
  val filas = rememberFilas(canciones, vista.canciones, otraDe = if (conOtras) ::otraVersionDeInternet else null)
  return Triple(filas, { bajada?.fraccion }, { f -> alBotonDeInternet(importador, f) })
}

/** Lo que suena de una página: de las que tienes (o tienes en otra versión), la tuya. */
private fun lista(filas: List<FilaDeInternet>) = filas.map { it.cancion to (it.tuya ?: it.otra) }

/** Tu otra versión de una de YouTube: se llama igual y es de su artista, aunque dure distinto. */
private fun otraVersionDeInternet(tuyas: List<Cancion>, e: EnInternet): Cancion? = otraVersion(e.titulo, artistasDe(e.artista), e.duracionMs, tuyas)

// ---------- Una mezcla ----------

@Composable
fun PantallaMezcla(vista: Vista, video: String, margen: PaddingValues) {
  val contenedor = LocalContext.current.contenedor
  val estado = LocalEstado.current
  val red = rememberRed()
  val sonar = rememberSonarEnLinea(red)
  val paraTi by contenedor.inicioEnLinea.paraTi.collectAsStateWithLifecycle()
  val guardada = paraTi?.mezcla(video)
  // Si el Inicio se renovó y ya no está, se trae de nuevo (un día en la memoria).
  val (traida, reintentar) = rememberTraido("mezcla:$video", red.hayInternet && guardada == null, { guardada?.canciones ?: contenedor.explorar.yaTraido("mezcla:$video") as? List<EnInternet> }) { contenedor.explorar.mezcla(video) }
  val canciones = guardada?.canciones ?: (traida as? Traido.Listo)?.valor.orEmpty()
  val m = guardada ?: Mezcla("esta canción", "", video, null, canciones)
  val (filas, fraccion, alBoton) = rememberFilasDePagina(canciones, vista)
  val origen = tituloDeMezcla(m)
  Box(Modifier.fillMaxSize()) {
    Degradado(m.nombre, color = MaterialTheme.colorScheme.primary)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { Volver() }
      item(key = "cabecera") {
        CabeceraEnInternet(
          "Mezcla",
          origen,
          listOf(m.origen.ifEmpty { null }, canciones.takeIf { it.isNotEmpty() }?.let(::cuantasDeCuantos)).filterNotNull().joinToString(" · ").ifEmpty { null },
          { ArteDeMezcla(m, 0, it.shadow(16.dp, RoundedCornerShape(8.dp))) },
        ) {
          BotonEscuchar("Escuchar", canciones.isNotEmpty()) { sonar.sonar(lista(filas), 0, origen) }
          BotonAlAzar(habilitado = canciones.isNotEmpty()) { sonar.sonar(lista(filas).shuffled(), 0, origen) }
          BotonGuardarLasQueFaltan(filas)
        }
      }
      if (guardada == null) mientras(traida, reintentar)
      filasDeInternet("m", filas, estado.idActual, fraccion, { i -> sonar.sonar(lista(filas), i, origen) }, alBoton)
    }
  }
}

// ---------- Un género o un momento ----------

@Composable
fun PantallaRincon(vista: Vista, nombre: String, consulta: String, margen: PaddingValues) {
  val contenedor = LocalContext.current.contenedor
  val acciones = LocalAcciones.current
  val nav = acciones.navegador
  val estado = LocalEstado.current
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  val sonar = rememberSonarEnLinea(red)
  val r = Rincon(nombre, consulta)
  val explorar = contenedor.explorar
  val (traida, reintentar) = rememberTraido(Explorar.llaveDeRincon(r), red.hayInternet, { explorar.yaTraido(Explorar.llaveDeRincon(r)) as? PaginaDeRincon }) { explorar.rincon(r) }
  val pagina = (traida as? Traido.Listo)?.valor
  val canciones = pagina?.canciones.orEmpty()
  val (filas, fraccion, alBoton) = rememberFilasDePagina(canciones, vista)
  var todas by rememberSaveable(nombre) { mutableStateOf(false) }
  var armando by remember { mutableStateOf(false) }
  val esGenero = GENEROS.any { it.nombre == nombre }
  Box(Modifier.fillMaxSize()) {
    Degradado(nombre, color = girarTono(MaterialTheme.colorScheme.primary, 30f * maxOf(0, GENEROS.indexOfFirst { it.nombre == nombre })))
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { Volver() }
      item(key = "cabecera") {
        CabeceraEnInternet(if (esGenero) "Género" else "Momento", nombre, "De muchos artistas, de YouTube Music", { Baldosa(nombre, it) }) {
          // La radio de una canción al azar del género: unas 25, de muchos artistas.
          BotonAlAzar(if (armando) "Armando la mezcla…" else "Mezcla al azar", habilitado = canciones.isNotEmpty() && !armando) {
            val semilla = canciones.random()
            armando = true
            alcance.launch {
              val mezcla =
                try {
                  explorar.mezcla(semilla.id)
                } catch (e: CancellationException) {
                  throw e
                } catch (_: Exception) {
                  // Sin la mezcla (sin internet, el robot o YouTube cambió algo) suenan estas al azar.
                  canciones.shuffled()
                }
              armando = false
              sonar.sonar(conLasTuyas(mezcla.ifEmpty { canciones.shuffled() }, vista.canciones), 0, "Mezcla al azar: $nombre")
            }
          }
          BotonEscuchar("Escuchar", canciones.isNotEmpty()) { sonar.sonar(lista(filas), 0, nombre) }
        }
      }
      mientras(traida, reintentar)
      if (pagina != null) {
        if (pagina.listas.isNotEmpty()) {
          item(key = "listas") {
            Seccion("Listas de la gente") {
              Carrusel(pagina.listas, { it.url }) { l -> TarjetaDeLista(l, "Lista") }
            }
          }
        }
        if (filas.isNotEmpty()) {
          item(key = "t-canciones") {
            SeccionConLinea("Canciones", "De muchos artistas, de YouTube Music", verTodas = if (todas || filas.size <= POCAS_EN_PAGINA) null else ({ todas = true })) {}
          }
          filasDeInternet("r", if (todas) filas else filas.take(POCAS_EN_PAGINA), estado.idActual, fraccion, { i -> sonar.sonar(lista(filas), i, nombre) }, alBoton)
        }
        if (pagina.artistas.size > 1) {
          item(key = "artistas") {
            Seccion(if (esGenero) "Artistas de ${nombre.lowercase()}" else "Artistas") {
              Carrusel(pagina.artistas, { it }) { a -> Tarjeta(a, null, { nav.ir(Ruta.ArtistaDeInternet(a)) }, redonda = true) { CaratulaDeArtista(a, null, it) } }
            }
          }
        }
      }
    }
  }
}

/** La baldosa grande de un género o momento, del tono del color de la app. */
@Composable
private fun Baldosa(nombre: String, modifier: Modifier) {
  val i = maxOf(0, GENEROS.indexOfFirst { it.nombre == nombre })
  val fondo = girarTono(MaterialTheme.colorScheme.primary, 30f * i, 0.25f)
  Box(
    modifier
      .shadow(16.dp, RoundedCornerShape(8.dp))
      .clip(RoundedCornerShape(8.dp))
      .background(fondo),
    contentAlignment = Alignment.BottomStart,
  ) {
    Text(nombre, color = tintaSobre(fondo), fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 28.sp, modifier = Modifier.padding(16.dp))
  }
}

@Composable
private fun TarjetaDeLista(l: ListaEnInternet, tipo: String) {
  val nav = LocalAcciones.current.navegador
  Tarjeta(l.nombre, l.de, { nav.ir(Ruta.ListaDeInternet(l.url, l.nombre, l.de, tipo)) }) {
    CaratulaDeInternet(EnInternet(l.url, l.nombre, l.de, 0, l.imagen), it, RoundedCornerShape(8.dp))
  }
}

// ---------- Un artista de internet ----------

@Composable
fun PantallaArtistaDeInternet(vista: Vista, nombre: String, margen: PaddingValues) {
  val contenedor = LocalContext.current.contenedor
  val acciones = LocalAcciones.current
  val nav = acciones.navegador
  val estado = LocalEstado.current
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  val sonar = rememberSonarEnLinea(red)
  val explorar = contenedor.explorar
  val llave = Explorar.llaveDeArtista(nombre)
  val (traida, reintentar) = rememberTraido(llave, red.hayInternet, { explorar.yaTraido(llave) as? PaginaDeArtista }) { explorar.artista(nombre) }
  val pagina = (traida as? Traido.Listo)?.valor
  val tuyo = remember(vista, nombre) { vista.artistas.firstOrNull { normalizar(it.nombre) == normalizar(nombre) } }
  // Sus canciones, las que no tienes primero.
  val suyas = remember(pagina, nombre) { pagina?.canciones.orEmpty().let { cs -> cs.filter { esDe(it, nombre) }.ifEmpty { cs } } }
  val (filasEnOrden, fraccion, alBoton) = rememberFilasDePagina(suyas, vista)
  val filas = remember(filasEnOrden) { filasEnOrden.sortedBy { it.tuya != null || it.estado == EstadoEnInternet.YA_LA_TIENES } }
  var todas by rememberSaveable(nombre) { mutableStateOf(false) }
  var armando by remember { mutableStateOf(false) }
  val titulo = pagina?.artista?.nombre ?: nombre
  val sub =
    listOfNotNull(pagina?.artista?.suscriptores?.let { "${suscriptores(it)} en YouTube" }, tuyo?.let { "tienes ${it.canciones.size}" })
      .joinToString(" · ")
      .ifEmpty { null }
  Box(Modifier.fillMaxSize()) {
    Degradado(nombre)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { Volver() }
      item(key = "cabecera") {
        CabeceraEnInternet("Artista", titulo, sub, { CaratulaDeArtista(titulo, pagina?.artista?.imagen?.let(::imagenGrande), it.shadow(16.dp, CircleShape)) }) {
          BotonAlAzar(if (armando) "Armando la mezcla…" else "Su mezcla", habilitado = suyas.isNotEmpty() && !armando) {
            armando = true
            alcance.launch {
              val mezcla =
                try {
                  explorar.mezcla(suyas.first().id)
                } catch (e: CancellationException) {
                  throw e
                } catch (_: Exception) {
                  // Sin la mezcla (sin internet, el robot o YouTube cambió algo) suenan estas al azar.
                  suyas.shuffled()
                }
              armando = false
              sonar.sonar(conLasTuyas(mezcla.ifEmpty { suyas.shuffled() }, vista.canciones), 0, "Mezcla de $titulo")
            }
          }
          BotonGuardarLasQueFaltan(filas)
        }
      }
      if (tuyo != null) {
        item(key = "tuyas") {
          FilaEnlace("Las tuyas", plural(tuyo.canciones.size, "canción en el celular", "canciones en el celular"), { nav.ir(Ruta.Artista(tuyo.nombre)) }) { Portada(tuyo.muestra, it) }
        }
      }
      mientras(traida, reintentar)
      if (pagina != null) {
        if (filas.isNotEmpty()) {
          item(key = "t-canciones") {
            SeccionConLinea("Canciones", "Las que no tienes, primero", verTodas = if (todas || filas.size <= POCAS_EN_PAGINA) null else ({ todas = true })) {}
          }
          filasDeInternet("a", if (todas) filas else filas.take(POCAS_EN_PAGINA), estado.idActual, fraccion, { i -> sonar.sonar(lista(filas), i, titulo) }, alBoton)
        }
        if (pagina.albumes.isNotEmpty()) {
          item(key = "albumes") { Seccion("Álbumes") { Carrusel(pagina.albumes, { it.url }) { l -> TarjetaDeLista(l, "Álbum") } } }
        }
        if (pagina.parecidos.isNotEmpty()) {
          item(key = "parecidos") {
            Seccion("Parecidos") {
              Carrusel(pagina.parecidos, { it.url }) { a ->
                Tarjeta(a.nombre, a.suscriptores?.let(::suscriptores), { nav.ir(Ruta.ArtistaDeInternet(a.nombre)) }, redonda = true) { CaratulaDeArtista(a.nombre, a.imagen, it) }
              }
            }
          }
        }
      }
    }
  }
}

// ---------- Un álbum o una lista ----------

@Composable
fun PantallaListaDeInternet(vista: Vista, ruta: Ruta.ListaDeInternet, margen: PaddingValues) {
  val contenedor = LocalContext.current.contenedor
  val acciones = LocalAcciones.current
  val estado = LocalEstado.current
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  val sonar = rememberSonarEnLinea(red)
  val explorar = contenedor.explorar
  // La compartida desde YouTube llega sin nombre: sale de la lista, con quién la armó.
  val compartida = ruta.nombre.isEmpty()
  val llave = if (compartida) Explorar.llaveDeCompartida(ruta.url) else Explorar.llaveDeLista(ruta.url)
  val (traida, reintentar) =
    rememberTraido(
      llave,
      red.hayInternet,
      {
        @Suppress("UNCHECKED_CAST")
        if (compartida) explorar.yaTraido(llave) as? ListaCompartida else (explorar.yaTraido(llave) as? List<EnInternet>)?.let { ListaCompartida(ruta.nombre, ruta.de, it) }
      },
    ) {
      if (compartida) explorar.listaCompartida(ruta.url) else ListaCompartida(ruta.nombre, ruta.de, explorar.lista(ruta.url))
    }
  val traidaLista = (traida as? Traido.Listo)?.valor
  val canciones = traidaLista?.canciones.orEmpty()
  val nombre = traidaLista?.nombre?.ifEmpty { null } ?: ruta.nombre.ifEmpty { ruta.tipo }
  val de = traidaLista?.de ?: ruta.de
  val (filas, fraccion, alBoton) = rememberFilasDePagina(canciones, vista, conOtras = true)
  val origen = "${ruta.tipo} «$nombre»"
  var creandoLista by remember { mutableStateOf(false) }
  Box(Modifier.fillMaxSize()) {
    Degradado(nombre)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { Volver() }
      item(key = "cabecera") {
        CabeceraEnInternet(
          ruta.tipo,
          nombre,
          listOfNotNull(de, canciones.takeIf { it.isNotEmpty() }?.let { plural(it.size, "canción", "canciones") }).joinToString(" · ").ifEmpty { null },
          { CaratulaDeInternet(canciones.firstOrNull() ?: EnInternet(ruta.url, nombre, de, 0, null), it.shadow(16.dp, RoundedCornerShape(8.dp)), RoundedCornerShape(8.dp), grande = true) },
        ) {
          BotonEscuchar("Escuchar", canciones.isNotEmpty()) { sonar.sonar(lista(filas), 0, origen) }
          BotonAlAzar(habilitado = canciones.isNotEmpty()) { sonar.sonar(lista(filas).shuffled(), 0, origen) }
          // Las que tienes en otra versión no cuentan: su ⬇ sigue ahí por si quieren la de YouTube.
          if (!compartida) {
            BotonGuardarLasQueFaltan(filas.filter { it.otra == null })
          } else {
            val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR && it.otra == null }
            if (traidaLista != null && faltan > 0) {
              BotonLasQueNoTengo(faltan, habilitado = !creandoLista) {
                creandoLista = true
                alcance.launch {
                  try {
                    guardarComoLista(nombre, faltan, vista, contenedor.biblioteca, acciones) { lista ->
                      contenedor.importador.guardarEnLista(filas.map { f -> Triple(f.cancion.id, f.cancion.titulo, (f.tuya ?: f.otra)?.id) }, lista)
                    }
                  } finally {
                    creandoLista = false
                  }
                }
              }
            }
          }
        }
      }
      mientras(traida, reintentar, textoDeFalla = if (compartida) ::textoDeListaCompartida else ::textoNoSeBusco)
      if (compartida && canciones.size >= MAXIMO_DE_LISTA) item(key = "solo300") { Nota(soloLasPrimerasDeYouTube(MAXIMO_DE_LISTA)) }
      filasDeInternet("l", filas, estado.idActual, fraccion, { i -> sonar.sonar(lista(filas), i, origen) }, alBoton)
    }
  }
}

/** Lo que dice la página de una lista compartida si no se pudo traer. */
private fun textoDeListaCompartida(motivo: Motivo): String = if (motivo == Motivo.NO_SE_PUEDE) LISTA_QUE_NO_SE_VE else textoNoSeBusco(motivo)

@Composable
private fun BotonLasQueNoTengo(faltan: Int, habilitado: Boolean, alTocar: () -> Unit) {
  TextButton(enabled = habilitado, onClick = alTocar) {
    Icon(Iconos.descargar, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(if (faltan == 1) "La que no tengo" else "Las $faltan que no tengo")
  }
}

/**
 * «Las que no tengo» de una lista que trajeron (de Spotify o de YouTube): van a la fila en su orden
 * y quedan en una lista de Tonada con su nombre (la misma, si ya hay una que se llama así). Las que
 * ya tienes, o tienes en otra versión, también entran (la tuya, sin bajar nada) cuando les llega el
 * turno, para que el orden sea el de la lista. [mandar] las pone en la fila con esa lista.
 */
private suspend fun guardarComoLista(nombre: String, faltan: Int, vista: Vista, biblioteca: Biblioteca, acciones: Acciones, mandar: (String) -> Unit) {
  val lista = vista.listas.firstOrNull { it.lista.nombre == nombre }?.lista ?: biblioteca.crearLista(nombre)
  mandar(lista.id)
  acciones.decir("${plural(faltan, "canción", "canciones")} a la fila. Van quedando en la lista «${lista.nombre}».", 8_000, "Ver lista") { acciones.navegador.ir(Ruta.Lista(lista.id)) }
}

private const val POCAS_EN_PAGINA = 6

// ---------- Lo que llega de Spotify ----------

/**
 * Un álbum o una lista compartida desde Spotify: sus canciones, con las que tienes marcadas. Cada
 * una se busca en YouTube Music solo al sonar o al guardarla, no al abrir la página.
 */
@Composable
fun PantallaDeSpotify(vista: Vista, ruta: Ruta.DeSpotify, margen: PaddingValues) {
  val contenedor = LocalContext.current.contenedor
  val estado = LocalEstado.current
  val acciones = LocalAcciones.current
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  val sonar = rememberSonarEnLinea(red)
  val enlace = EnlaceDeSpotify(TipoDeSpotify.entries.firstOrNull { it.name == ruta.tipo } ?: TipoDeSpotify.LISTA, ruta.id)
  val (traida, reintentar) = rememberTraido("spotify:${ruta.tipo}:${ruta.id}", red.hayInternet, { null }) { withContext(Dispatchers.IO) { contenedor.spotify.leer(enlace) } }
  val d = (traida as? Traido.Listo)?.valor
  val canciones = d?.canciones.orEmpty()
  val porId = remember(canciones) { canciones.associateBy { idDeSpotify(it.id) } }
  val enInternet = remember(canciones) { canciones.map { EnInternet(idDeSpotify(it.id), it.titulo, it.artista, it.duracionMs, it.imagen) } }
  val importador = contenedor.importador
  val bajada by importador.bajada.collectAsStateWithLifecycle()
  val filas = rememberFilas(enInternet, vista.canciones, ::laTuyaDeSpotify) { tuyas, e -> porId[e.id]?.let { otraVersion(it, tuyas) } }
  val encontradas by contenedor.spotifyEnYouTube.encontradas.collectAsStateWithLifecycle()
  val tipo = if (enlace.tipo == TipoDeSpotify.ALBUM) "Álbum de Spotify" else "Lista de Spotify"
  val nombre = d?.nombre ?: tipo
  val origen = "$tipo «$nombre»"
  // De la que tienes en otra versión, suena la tuya.
  val conLasTuyas = { filas.mapNotNull { f -> porId[f.cancion.id]?.let { it to (f.tuya ?: f.otra) } } }
  val buscar: suspend (CancionDeSpotify) -> EnInternet? = { contenedor.spotifyEnYouTube.video(it) }
  // Dos toques seguidos no hacen dos listas.
  var creandoLista by remember { mutableStateOf(false) }
  Box(Modifier.fillMaxSize()) {
    Degradado(nombre)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { Volver() }
      item(key = "cabecera") {
        CabeceraEnInternet(
          tipo,
          nombre,
          listOfNotNull(d?.de, canciones.takeIf { it.isNotEmpty() }?.let { plural(it.size, "canción", "canciones") }).joinToString(" · ").ifEmpty { null },
          { CaratulaDeInternet(EnInternet(ruta.id, nombre, d?.de, 0, d?.imagen), it.shadow(16.dp, RoundedCornerShape(8.dp)), RoundedCornerShape(8.dp), grande = true) },
        ) {
          BotonEscuchar("Escuchar", canciones.isNotEmpty()) { sonar.sonarDeSpotify(conLasTuyas(), 0, origen, buscar) }
          BotonAlAzar(habilitado = canciones.isNotEmpty()) { sonar.sonarDeSpotify(conLasTuyas().shuffled(), 0, origen, buscar) }
          // Las que tienes en otra versión no cuentan: su ⬇ sigue ahí por si quieren la de Spotify.
          val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR && it.otra == null }
          if (d != null && faltan > 0) {
            TextButton(
              enabled = !creandoLista,
              onClick = {
                creandoLista = true
                alcance.launch {
                  try {
                    val otras = filas.mapNotNull { f -> f.otra?.let { o -> cancionDeSpotify(f.cancion.id)?.let { it to o.id } } }.toMap()
                    guardarComoLista(d.nombre, faltan, vista, contenedor.biblioteca, acciones) { lista -> importador.guardarDeSpotify(d.canciones, lista, otras) }
                  } finally {
                    creandoLista = false
                  }
                }
              },
            ) {
              Icon(Iconos.descargar, null, Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (faltan == 1) "La que no tengo" else "Las $faltan que no tengo")
            }
          }
        }
      }
      mientras(traida, reintentar, "Trayendo de Spotify…", ::textoDeSpotify)
      if (canciones.size >= MAXIMO_DE_SPOTIFY) item(key = "solo100") { Nota(SOLO_LAS_PRIMERAS) }
      itemsIndexed(filas, key = { _, f -> f.cancion.id }) { i, f ->
        val video = cancionDeSpotify(f.cancion.id)?.let { encontradas[it] }
        val suena = estado.idActual
        val estaSonando = suena != null && (suena == f.tuya?.id || suena == f.otra?.id || (video != null && suena == idEnLinea(video)))
        FilaEnInternet(f, estaSonando, { bajada?.fraccion }, { sonar.sonarDeSpotify(conLasTuyas(), i, origen, buscar) }) {
          when (f.estado) {
            EstadoEnInternet.PARA_GUARDAR -> porId[f.cancion.id]?.let { importador.guardarDeSpotify(listOf(it)) }
            EstadoEnInternet.EN_FILA,
            EstadoEnInternet.BAJANDO -> importador.quitarDeFila(f.cancion.id)
            EstadoEnInternet.GUARDADA,
            EstadoEnInternet.YA_LA_TIENES -> Unit
          }
        }
      }
      if (d != null && enlace.tipo == TipoDeSpotify.LISTA) item(key = "megusta") { Nota(COMO_TRAER_ME_GUSTA) }
    }
  }
}

/** Cuál de las tuyas es una de Spotify: por el nombre sin lo que agrega Spotify y la duración. */
private fun laTuyaDeSpotify(tuyas: List<Cancion>, e: EnInternet): Cancion? = parecida(tuyas, tituloParaBuscar(e.titulo), e.duracionMs)

/** Lo que dice la página si no se pudo leer en Spotify. */
private fun textoDeSpotify(motivo: Motivo): String =
  when (motivo) {
    Motivo.NO_SE_PUEDE -> SPOTIFY_NO_LA_TIENE
    Motivo.CAMBIO -> SPOTIFY_CAMBIO
    else -> textoNoSeBusco(motivo)
  }


/** Un texto chico debajo, como las notas de Ajustes. */
@Composable
private fun Nota(texto: String) {
  Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
}
