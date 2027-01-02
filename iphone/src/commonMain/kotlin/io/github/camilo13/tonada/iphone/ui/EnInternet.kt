package io.github.camilo13.tonada.iphone.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.DeUnEnlace
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.GASTO_EN_LINEA
import io.github.camilo13.tonada.reglas.NO_ES_UN_ENLACE
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.laTuyaDeSpotify
import io.github.camilo13.tonada.reglas.otraVersion
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoDeListaCompartida
import io.github.camilo13.tonada.reglas.textoDeSpotify
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.reproductor.EstadoDelReproductor
import io.github.camilo13.tonada.ui.BotonAlAzar
import io.github.camilo13.tonada.ui.BotonEscuchar
import io.github.camilo13.tonada.ui.BotonLasQueNoTengo
import io.github.camilo13.tonada.ui.CabeceraEnInternet
import io.github.camilo13.tonada.ui.Cargando
import io.github.camilo13.tonada.ui.Degradado
import io.github.camilo13.tonada.ui.FilaDeInternet
import io.github.camilo13.tonada.ui.FilaEnInternet
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.Nota
import io.github.camilo13.tonada.ui.TarjetaDeBajada
import io.github.camilo13.tonada.ui.TarjetaYaLaTienes
import io.github.camilo13.tonada.ui.Traido
import io.github.camilo13.tonada.ui.filasDeInternet
import io.github.camilo13.tonada.ui.imagenDeVideo
import io.github.camilo13.tonada.ui.mientras
import io.github.camilo13.tonada.ui.otraDeYouTube
import io.github.camilo13.tonada.ui.rememberTraido
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lo que se está guardando, o la pregunta de «ya la tienes», encima del mini reproductor. */
@Composable
fun LoQueSeGuarda() {
  val b = LocalAcciones.current.tonada.bajadas
  val ahora by b.ahora.collectAsState()
  val fila by b.fila.collectAsState()
  val pregunta by b.pregunta.collectAsState()
  val a = ahora
  // El iPhone duerme las apps que no suenan: lo que falte sigue al volver.
  if (a != null) TarjetaDeBajada(a.como, fila.filter { it.id != a.id }.map { it.titulo }, "Si sales de Tonada, sigue al volver") { b.quitar(a.id) }
  else pregunta?.let { p -> TarjetaYaLaTienes(p.tuya, b::responder) }
}

/**
 * Las filas: al tocar una, suena y después siguen las demás, aunque se vean solo las primeras [cuantas]. [origen]: de dónde salen, para decirlo
 * mientras suenan. [spotify]: si son de Spotify, cada una por su id; [enYouTube]: el video de las que
 * ya se encontraron.
 */
fun LazyListScope.filas(
  filas: List<FilaDeInternet>,
  suena: String?,
  fraccion: () -> Float?,
  origen: String,
  alTocar: () -> Unit = {},
  spotify: Map<String, CancionDeSpotify> = emptyMap(),
  enYouTube: Map<String, String> = emptyMap(),
  cuantas: Int = filas.size,
) {
  itemsIndexed(filas.take(cuantas), key = { _, f -> "i:" + f.cancion.id }) { i, f ->
    val acciones = LocalAcciones.current
    val s = spotify[f.cancion.id]
    val video = if (s == null) f.cancion.id else enYouTube[s.id]
    val estaSonando = suena != null && (suena == f.suya?.id || (video != null && suena == idEnLinea(video)))
    FilaEnInternet(
      f,
      estaSonando,
      fraccion,
      alTocar = {
        alTocar()
        acciones.oir(filas, i, origen, spotify)
      },
      alBoton = { acciones.alBoton(f, s) },
    ) {
      CaratulaDeInternet(f.cancion, it)
    }
  }
}

/** Cuánto va la que baja, para leerlo solo en su fila. */
@Composable
fun fraccionDeBajada(): () -> Float? {
  val ahora by LocalAcciones.current.tonada.bajadas.ahora.collectAsState()
  return { ahora?.como?.fraccion }
}

// ---------- Un álbum o una lista ----------

/** Una lista o un álbum de YouTube o de Spotify, con las que ya tienes marcadas. */
@Composable
fun PantallaDeInternet(vista: Vista, ruta: Ruta, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val tonada = acciones.tonada
  val alcance = rememberCoroutineScope()
  val deSpotify = ruta is Ruta.DeSpotify
  val (traida, reintentar) = rememberTraido("$ruta", acciones.hayInternet, { acciones.yaTraida(ruta) }) { acciones.traer(ruta) }
  val l = (traida as? Traido.Listo)?.valor
  val canciones = l?.canciones.orEmpty()
  val spotify = l?.deSpotify.orEmpty()
  val filas =
    if (deSpotify) filasDeInternet(tonada.bajadas, canciones, vista.canciones, ::laTuyaDeSpotify) { tuyas, e -> spotify[e.id]?.let { otraVersion(it, tuyas) } }
    else filasDeInternet(tonada.bajadas, canciones, vista.canciones, ::laTienes, ::otraDeYouTube)
  val enYouTube by tonada.spotifyEnYouTube.encontradas.collectAsState()
  val suena = LocalSuena.current.id
  val fraccion = fraccionDeBajada()
  val nombre = l?.nombre ?: if (deSpotify) "Spotify" else "YouTube"
  val origen = l?.let { "${it.tipo} «${it.nombre}»" }.orEmpty()
  var creandoLista by remember { mutableStateOf(false) }
  Box(Modifier.fillMaxSize()) {
    Degradado(nombre)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
      item(key = "atras") { IconButton(onClick = acciones.nav::volver, Modifier.padding(start = 4.dp, top = 4.dp)) { Icon(Iconos.atras, "Volver") } }
      if (l != null) {
        item(key = "cabecera") {
          CabeceraEnInternet(
            l.tipo,
            l.nombre,
            listOfNotNull(l.de, plural(canciones.size, "canción", "canciones")).joinToString(" · "),
            { CaratulaDeInternet(EnInternet("", l.nombre, l.de, 0, l.imagen), it.shadow(16.dp, RoundedCornerShape(8.dp)), RoundedCornerShape(8.dp), grande = true) },
          ) {
            if (filas.isEmpty()) return@CabeceraEnInternet
            BotonEscuchar("Escuchar") { acciones.oir(filas, 0, origen, spotify) }
            BotonAlAzar { acciones.oir(filas.shuffled(), 0, origen, spotify) }
            // Las que tienes en otra versión no cuentan: su ⬇ sigue ahí por si quieren esta.
            val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR && it.otra == null }
            if (faltan > 0) {
              // Dos toques seguidos no hacen dos listas.
              BotonLasQueNoTengo(faltan, habilitado = !creandoLista) {
                creandoLista = true
                alcance.launch {
                  try {
                    acciones.guardarComoLista(l, filas, faltan, vista)
                  } finally {
                    creandoLista = false
                  }
                }
              }
            }
          }
        }
        if (filas.isEmpty()) item(key = "vacia") { Nota("Esa lista no tiene canciones.") }
      }
      mientras(traida, reintentar, if (deSpotify) "Trayendo de Spotify…" else "Trayendo de YouTube…", if (deSpotify) ::textoDeSpotify else ::textoDeListaCompartida)
      filas(filas, suena, fraccion, origen, spotify = spotify, enYouTube = enYouTube)
      l?.notas?.forEach { nota -> item(key = nota) { Nota(nota) } }
    }
  }
}

// ---------- Un enlace pegado en Buscar ----------

/** El video o la canción, listos para oír o guardar; una lista o un álbum abre su página. [cambiar]: lo que queda escrito en Buscar. */
@Composable
fun EnlacePegado(e: DeUnEnlace, vista: Vista, cambiar: (String) -> Unit) {
  val acciones = LocalAcciones.current
  fun abrir(r: Ruta) {
    cambiar("")
    acciones.nav.ir(r)
  }
  when (e) {
    is DeUnEnlace.UnVideo -> Column(Modifier.padding(top = 20.dp)) { UnVideo(e.id) }
    is DeUnEnlace.UnaLista -> LaunchedEffect(e) { abrir(Ruta.DeYouTube(e.id)) }
    is DeUnEnlace.DeSpotify -> if (e.enlace.tipo == TipoDeSpotify.CANCION) UnaDeSpotify(e, vista) else LaunchedEffect(e) { abrir(Ruta.DeSpotify(e.enlace)) }
    is DeUnEnlace.CortoDeSpotify -> {
      var falla by remember(e) { mutableStateOf<String?>(null) }
      var intento by remember(e) { mutableStateOf(0) }
      LaunchedEffect(e, intento) {
        falla = null
        try {
          val a = acciones.tonada.spotify.seguir(e.url)
          // Ya con la dirección larga, esta misma pantalla sabe qué es.
          if (a == null) falla = NO_ES_UN_ENLACE else cambiar("https://open.spotify.com/${a.tipo.enLaDireccion}/${a.id}")
        } catch (x: NoSePudo) {
          falla = textoDeSpotify(x.motivo)
        }
      }
      falla?.let { NoLlego(it) { intento++ } } ?: Cargando("Abriendo el enlace de Spotify…")
    }
  }
}

@Composable
private fun NoLlego(texto: String, otraVez: () -> Unit) {
  Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
    Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = otraVez) { Text("Reintentar") }
  }
}

/** Un video por su enlace. Su nombre se sabe al leerlo, y eso se deja para cuando lo pidan. */
@Composable
private fun UnVideo(id: String) {
  val acciones = LocalAcciones.current
  val e = remember(id) { EnInternet(id, "Video de YouTube", null, 0, imagenDeVideo(id)) }
  val f = filasDeInternet(acciones.tonada.bajadas, remember(e) { listOf(e) }, emptyList()).single()
  val preparando = acciones.preparando == id
  CabeceraEnInternet("Un enlace", "Video de YouTube", null, { CaratulaDeInternet(e, it.shadow(16.dp, RoundedCornerShape(8.dp)), RoundedCornerShape(8.dp), grande = true) }) {
    BotonEscuchar(if (preparando) "Preparando…" else "Escuchar", habilitado = !preparando) { acciones.oirVideo(id) }
    TextButton(onClick = { acciones.alBoton(f) }, enabled = f.estado != EstadoEnInternet.GUARDADA) {
      Text(
        when (f.estado) {
          EstadoEnInternet.PARA_GUARDAR -> "Guardar en tu música"
          EstadoEnInternet.EN_FILA -> "Quitar de la fila"
          EstadoEnInternet.BAJANDO -> "Cancelar"
          EstadoEnInternet.GUARDADA,
          EstadoEnInternet.YA_LA_TIENES -> "Guardada"
        }
      )
    }
  }
}

/** Una canción de Spotify por su enlace. */
@Composable
private fun UnaDeSpotify(e: DeUnEnlace.DeSpotify, vista: Vista) {
  val acciones = LocalAcciones.current
  val tonada = acciones.tonada
  val (traida, reintentar) = rememberTraido("${e.enlace}", acciones.hayInternet, { null }) { tonada.spotify.leer(e.enlace).canciones.first() }
  val c =
    when (traida) {
      Traido.Cargando -> return Cargando("Trayendo de Spotify…")
      is Traido.Fallo -> return NoLlego(textoDeSpotify(traida.motivo), reintentar)
      is Traido.Listo -> traida.valor
    }
  val id = idDeSpotify(c.id)
  val enYouTube by tonada.spotifyEnYouTube.encontradas.collectAsState()
  val f = filasDeInternet(tonada.bajadas, remember(c) { listOf(EnInternet(id, c.titulo, c.artista, c.duracionMs, c.imagen)) }, vista.canciones, ::laTuyaDeSpotify).single()
  val suena = LocalSuena.current.id
  val estaSonando = suena != null && (suena == f.tuya?.id || enYouTube[c.id]?.let { suena == idEnLinea(it) } == true)
  FilaEnInternet(f, estaSonando, fraccionDeBajada(), { acciones.oir(listOf(f), 0, "Un enlace de Spotify", mapOf(id to c)) }, { acciones.alBoton(f, c) }) { CaratulaDeInternet(f.cancion, it) }
}

// ---------- Con datos móviles ----------

/**
 * Si una cola de internet empezó con Wi-Fi y siguió con datos móviles (saliste de la casa), la
 * pregunta no salió nunca: la primera vez se dice cuánto gasta, sin pararla.
 */
@Composable
fun AvisarDatosAlSeguir(acciones: Acciones, e: EstadoDelReproductor, c: EnLaCola?) {
  val preferencias = acciones.tonada.preferencias
  val alcance = rememberCoroutineScope()
  val ajustes by acciones.tonada.ajustesEnLinea.collectAsState()
  val toca = acciones.red == Red.COBRA && c?.deInternet != null && e.sonando && ajustes?.let { it.conDatos && !it.avisado } == true
  LaunchedEffect(toca) {
    // Se lee otra vez: la pregunta pudo anotarlo recién.
    if (!toca || preferencias.ajustesEnLinea.first().avisado) return@LaunchedEffect
    preferencias.marcarAvisoDeDatos()
    acciones.decir("Sigues escuchando en línea con datos móviles. $GASTO_EN_LINEA", 10_000, "Solo con Wi-Fi") { alcance.launch { preferencias.ponerEnLineaConDatos(false) } }
  }
}
