package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.reglas.BUSCAR_EN_VIDEOS
import io.github.camilo13.tonada.reglas.DeUnEnlace
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.NO_ES_UN_ENLACE
import io.github.camilo13.tonada.reglas.SIN_INTERNET_TEXTO
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.debeBuscarEnInternet
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.laTuyaDeSpotify
import io.github.camilo13.tonada.reglas.textoDeSpotify
import io.github.camilo13.tonada.reglas.textoDespues
import io.github.camilo13.tonada.reglas.textoNadaEnCanciones
import io.github.camilo13.tonada.reglas.textoNadaEnInternet
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reglas.textoYaLaTienes
import io.github.camilo13.tonada.ui.BusquedaEnLinea
import io.github.camilo13.tonada.ui.EnLinea
import io.github.camilo13.tonada.ui.FilaDeInternet
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.colorAcentoTexto
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** La imagen que YouTube tiene de cualquier video. */
fun imagenDeVideo(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

/**
 * Lo que se ve de cada una: si la tienes, si está en la fila, si baja… [tuyaDe] dice cuál de las
 * tuyas es cada una (las de Spotify se comparan distinto) y [otraDe], tu otra versión.
 */
@Composable
fun filasDeInternet(
  canciones: List<EnInternet>,
  tuyas: List<Cancion>,
  tuyaDe: (List<Cancion>, EnInternet) -> Cancion? = ::laTienes,
  otraDe: (List<Cancion>, EnInternet) -> Cancion? = { _, _ -> null },
): List<FilaDeInternet> {
  val b = LocalVentana.current.tonada.bajadas
  val guardadas by b.guardadas.collectAsState()
  val ahora by b.ahora.collectAsState()
  val fila by b.fila.collectAsState()
  val bajando = ahora?.id
  val copias = remember(canciones, tuyas) { canciones.map { e -> tuyaDe(tuyas, e).let { it to if (it == null) otraDe(tuyas, e) else null } } }
  return remember(copias, guardadas, bajando, fila) {
    val enFila = fila.map { it.id }.toSet()
    canciones.mapIndexed { i, e ->
      val (tuya, otra) = copias[i]
      FilaDeInternet(e, estadoEnInternet(e.id, tuya != null, guardadas, bajando, enFila), tuya, otra)
    }
  }
}

/** Una canción de internet: un clic la pone a sonar y ⬇ la guarda en tu música. */
@Composable
fun FilaDeCancionDeInternet(f: FilaDeInternet, suena: Boolean, alTocar: () -> Unit, conMenu: Boolean = true, alBoton: () -> Unit) {
  val v = LocalVentana.current
  val c = f.cancion
  val raton = remember { MutableInteractionSource() }
  val encima by raton.collectIsHoveredAsState()
  var menu by remember { mutableStateOf(false) }
  val colores = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .background(if (encima || menu) colores.onSurface.copy(alpha = 0.06f) else Color.Transparent)
      .hoverable(raton)
      .clicDerecho { menu = conMenu }
      .clickable(onClick = alTocar)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    PortadaDeInternet(c.imagen, c.artista ?: c.titulo, Modifier.size(42.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = if (suena) colorAcentoTexto else colores.onSurface)
      val otra = f.otra?.takeIf { f.estado == EstadoEnInternet.PARA_GUARDAR }?.let { "Tienes otra versión, de ${formatoTiempo(it.duracionMs)}" }
      Text(listOfNotNull(c.artista, otra).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
    }
    // Del mismo alto en todas, tengan botón o letrero.
    Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) { BotonDeInternet(f, alBoton) }
    Text(if (c.duracionMs > 0) formatoTiempo(c.duracionMs) else "", Modifier.width(52.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
    if (conMenu) {
      Box {
        BotonIcono(Iconos.mas, "Más opciones", { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
          @Composable
          fun opcion(icono: ImageVector, texto: String, despues: Boolean) =
            DropdownMenuItem(
              text = { Text(texto) },
              leadingIcon = { Icon(icono, null, Modifier.size(20.dp)) },
              onClick = {
                menu = false
                v.ponerDeInternet(f, despues)
              },
            )
          opcion(Iconos.despues, "Que suene después", despues = true)
          opcion(Iconos.cola, "Agregar al final de la cola", despues = false)
        }
      }
    }
  }
}

/** A la derecha de una de internet: ⬇, o lo que está pasando con ella. */
@Composable
fun BotonDeInternet(f: FilaDeInternet, alTocar: () -> Unit) {
  val gris = MaterialTheme.colorScheme.onSurfaceVariant
  when (f.estado) {
    EstadoEnInternet.PARA_GUARDAR -> BotonIcono(Iconos.descargar, "Guardar en tu música", alTocar)
    EstadoEnInternet.EN_FILA -> TextButton(onClick = alTocar) { Text("En la fila ✕", color = gris) }
    EstadoEnInternet.BAJANDO -> {
      val ahora by LocalVentana.current.tonada.bajadas.ahora.collectAsState()
      Box(contentAlignment = Alignment.Center) {
        Circulo(ahora?.como?.fraccion)
        BotonIcono(Iconos.cerrar, "Cancelar", alTocar, tamano = 12.dp)
      }
    }
    EstadoEnInternet.GUARDADA -> Marca("Guardada", MaterialTheme.colorScheme.primary)
    EstadoEnInternet.YA_LA_TIENES -> Marca("Ya la tienes", gris)
  }
}

/** El color de lo que falta en una barra o un círculo de avance. */
private val loQueFalta: Color
  @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

@Composable
private fun Circulo(fraccion: Float?) {
  val m = Modifier.size(26.dp)
  if (fraccion == null) CircularProgressIndicator(m, strokeWidth = 2.5.dp, trackColor = loQueFalta) else CircularProgressIndicator({ fraccion }, m, strokeWidth = 2.5.dp, trackColor = loQueFalta, gapSize = 0.dp)
}

@Composable
private fun Marca(texto: String, color: Color) {
  Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Iconos.check, null, Modifier.size(16.dp), tint = color)
    Spacer(Modifier.width(4.dp))
    Text(texto, color = color, style = MaterialTheme.typography.labelLarge)
  }
}

@Composable
fun Nota(texto: String) {
  Text(texto, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Esperando(texto: String) {
  Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    Spacer(Modifier.width(12.dp))
    Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
fun NoLlego(texto: String, otraVez: () -> Unit) {
  Column {
    Nota(texto)
    TextButton(onClick = otraVez) { Text("Reintentar") }
  }
}

// ---------- En Buscar ----------

/** Buscar sin haber escrito nada: tus artistas y, con internet, los géneros. */
@Composable
fun SinEscribir(vista: Vista) {
  val v = LocalVentana.current
  if (vista.canciones.isEmpty() && v.hayRed != true) {
    return Vacio(Iconos.buscar, "Busca en tu música y en internet", AYUDA_DE_BUSCAR)
  }
  Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
    Nota(AYUDA_DE_BUSCAR)
    if (vista.artistas.isNotEmpty()) {
      Seccion("Tus artistas")
      val artistas = remember(vista) { vista.artistas.sortedByDescending { it.canciones.size }.take(30) }
      FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (a in artistas) SuggestionChip({ v.ir(Pagina.Artista(a.nombre)) }, { Text(a.nombre) }) }
    }
    if (v.hayRed == true) {
      Seccion("Géneros")
      Box(Modifier.padding(horizontal = 12.dp)) { Rincones(GENEROS) }
    }
  }
}

private const val AYUDA_DE_BUSCAR = "También puedes pegar un enlace de YouTube o de Spotify: una canción, un álbum o una lista."

/** «En internet», debajo de lo que hay en tu música. Busca sola cuando se deja de escribir. */
@Composable
fun seccionEnInternet(vista: Vista, suena: String?): LazyListScope.() -> Unit {
  val v = LocalVentana.current
  val busqueda = v.enLinea
  val consulta = v.busqueda
  val tipo = v.tipoDeBusqueda
  val hayRed = v.hayRed != false
  LaunchedEffect(consulta, hayRed, busqueda.intento, tipo) {
    delay(BusquedaEnLinea.ESPERA_LOCAL_MS)
    busqueda.buscar(consulta, hayRed, tipo)
  }
  val estado = busqueda.estado
  val filas = filasDeInternet((estado as? EnLinea.Listo)?.pagina?.canciones.orEmpty(), vista.canciones)
  return seccion@{
    if (!debeBuscarEnInternet(consulta)) return@seccion
    if (!hayRed) {
      item { Subtitulo("En internet") }
      item { Nota("Sin internet. $SIN_INTERNET_TEXTO") }
      return@seccion
    }
    item {
      Row(Modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("En internet", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        FilterChip(tipo == TipoDeBusqueda.CANCIONES, { v.tipoDeBusqueda = TipoDeBusqueda.CANCIONES }, { Text("Canciones") })
        FilterChip(tipo == TipoDeBusqueda.VIDEOS, { v.tipoDeBusqueda = TipoDeBusqueda.VIDEOS }, { Text("Videos y mixes") })
      }
    }
    when (estado) {
      EnLinea.Nada,
      EnLinea.Buscando -> item { Esperando("Buscando en internet…") }
      is EnLinea.Fallo -> item { NoLlego(textoNoSeBusco(estado.motivo), busqueda::reintentar) }
      is EnLinea.Listo -> {
        if (filas.isEmpty()) {
          item {
            if (estado.tipo == TipoDeBusqueda.VIDEOS) return@item Nota(textoNadaEnInternet(estado.consulta))
            Column {
              Nota(textoNadaEnCanciones(estado.consulta))
              TextButton(onClick = { v.tipoDeBusqueda = TipoDeBusqueda.VIDEOS }) { Text(BUSCAR_EN_VIDEOS) }
            }
          }
        }
        filas(filas, suena, "Búsqueda «$consulta»")
        when {
          estado.trayendoMas -> item { Esperando("Trayendo más…") }
          estado.falloMas -> item { NoLlego("No se pudo traer más.", busqueda::verMas) }
          estado.pagina.hayMas -> item { TextButton(onClick = busqueda::verMas, Modifier.padding(start = 4.dp)) { Text("Ver más") } }
        }
      }
    }
  }
}

/**
 * Las filas, o las primeras [cuantas]: al tocar una, después siguen todas. [origen]: de dónde salen,
 * para decirlo mientras suenan. [spotify]: si son de Spotify, cada una por su id; [enYouTube]: el
 * video de las que ya se encontraron.
 */
fun LazyListScope.filas(
  filas: List<FilaDeInternet>,
  suena: String?,
  origen: String?,
  cuantas: Int = filas.size,
  spotify: Map<String, CancionDeSpotify> = emptyMap(),
  enYouTube: Map<String, String> = emptyMap(),
) {
  itemsIndexed(filas.take(cuantas), key = { _, f -> "i:" + f.cancion.id }) { i, f ->
    val v = LocalVentana.current
    val s = spotify[f.cancion.id]
    val video = if (s == null) f.cancion.id else enYouTube[s.id]
    val estaSonando = suena != null && (suena == f.tuya?.id || suena == f.otra?.id || (video != null && suena == idEnLinea(video)))
    FilaDeCancionDeInternet(f, estaSonando, { v.oir(filas, i, origen, spotify) }, conMenu = s == null) { v.alBoton(f, s) }
  }
}

/** Pegaron un enlace en Buscar: el video o la canción, listos para oír o guardar; una lista o un álbum abre su página. */
@Composable
fun EnlacePegado(e: DeUnEnlace, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  fun abrir(p: Pagina) {
    v.busqueda = ""
    v.ir(p)
  }
  when (e) {
    is DeUnEnlace.UnVideo -> UnVideo(e.id)
    is DeUnEnlace.UnaLista -> LaunchedEffect(e) { abrir(Pagina.DeYouTube(e.id)) }
    is DeUnEnlace.DeSpotify -> if (e.enlace.tipo == TipoDeSpotify.CANCION) UnaDeSpotify(e, vista, suena) else LaunchedEffect(e) { abrir(Pagina.DeSpotify(e.enlace)) }
    is DeUnEnlace.CortoDeSpotify -> {
      var falla by remember(e) { mutableStateOf<String?>(null) }
      var intento by remember(e) { mutableStateOf(0) }
      LaunchedEffect(e, intento) {
        falla = null
        try {
          val a = runInterruptible(Dispatchers.IO) { v.tonada.internet.seguir(e.url) }
          // Ya con la dirección larga, esta misma página sabe qué es.
          if (a == null) falla = NO_ES_UN_ENLACE else v.busqueda = "https://open.spotify.com/${a.tipo.enLaDireccion}/${a.id}"
        } catch (x: NoSePudo) {
          falla = textoDeSpotify(x.motivo)
        }
      }
      falla?.let { NoLlego(it) { intento++ } } ?: Esperando("Abriendo el enlace de Spotify…")
    }
  }
}

/** Un video por su enlace. Su nombre se sabe al leerlo, y eso se deja para cuando lo pidan. */
@Composable
private fun UnVideo(id: String) {
  val v = LocalVentana.current
  val alcance = rememberCoroutineScope()
  var preparando by remember(id) { mutableStateOf(false) }
  val f = filasDeInternet(listOf(EnInternet(id, "Video de YouTube", null, 0, imagenDeVideo(id))), emptyList()).single()
  Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    PortadaDeInternet(f.cancion.imagen, id, Modifier.size(132.dp), grande = true, forma = RoundedCornerShape(8.dp))
    Spacer(Modifier.width(20.dp))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text("Video de YouTube", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonConIcono(Iconos.play, if (preparando) "Preparando…" else "Oír", lleno = true, activo = !preparando) {
          preparando = true
          alcance.launch {
            try {
              v.oirVideo(id)
            } finally {
              preparando = false
            }
          }
        }
        if (f.estado == EstadoEnInternet.PARA_GUARDAR) {
          BotonConIcono(Iconos.descargar, "Guardar en tu música") { v.tonada.bajadas.guardar(listOf(EnFila(id, "Video de YouTube"))) }
        } else {
          BotonDeInternet(f) { v.alBoton(f) }
        }
      }
    }
  }
}

/** Una canción de Spotify por su enlace. */
@Composable
private fun UnaDeSpotify(e: DeUnEnlace.DeSpotify, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  var intento by remember(e) { mutableStateOf(0) }
  val traida by
    produceState<Result<CancionDeSpotify>?>(null, e, intento) {
      value = null
      value =
        try {
          Result.success(runInterruptible(Dispatchers.IO) { v.tonada.internet.deSpotify(e.enlace) }.canciones.first())
        } catch (x: NoSePudo) {
          Result.failure(x)
        }
    }
  val r = traida ?: return Esperando("Trayendo de Spotify…")
  val c = r.getOrNull() ?: return NoLlego(textoDeSpotify((r.exceptionOrNull() as NoSePudo).motivo)) { intento++ }
  val id = idDeSpotify(c.id)
  val enYouTube by v.tonada.spotifyEnYouTube.encontradas.collectAsState()
  val f = filasDeInternet(remember(c) { listOf(EnInternet(id, c.titulo, c.artista, c.duracionMs, c.imagen)) }, vista.canciones, ::laTuyaDeSpotify).single()
  val estaSonando = suena != null && (suena == f.tuya?.id || enYouTube[c.id]?.let { suena == idEnLinea(it) } == true)
  FilaDeCancionDeInternet(f, estaSonando, { v.oir(listOf(f), 0, "Un enlace de Spotify", mapOf(id to c)) }, conMenu = false) { v.alBoton(f, c) }
}

// ---------- Lo que se está guardando ----------

/** Encima del reproductor, solo si hay algo: lo que baja ahora y la pregunta de «ya la tienes». */
@Composable
fun TiraDeBajadas() {
  val b = LocalVentana.current.tonada.bajadas
  val ahora by b.ahora.collectAsState()
  val fila by b.fila.collectAsState()
  val pregunta by b.pregunta.collectAsState()
  pregunta?.let { p ->
    Tira {
      Icon(Iconos.info, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.width(12.dp))
      Text("${textoYaLaTienes(p.tuya.titulo)} (${p.tuya.artista})", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      TextButton(onClick = { b.responder(false) }) { Text("No") }
      Button(onClick = { b.responder(true) }) { Text("Bajarla igual") }
    }
  }
  val a = ahora ?: return
  Tira {
    Icon(Iconos.descargar, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(a.como.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
      val abajo = a.como.nota ?: textoDespues(fila.filter { it.id != a.id }.map { it.titulo })
      if (abajo != null) Text(abajo, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.width(16.dp))
    val fraccion = a.como.fraccion
    val m = Modifier.width(220.dp)
    if (fraccion == null) LinearProgressIndicator(m, trackColor = loQueFalta) else LinearProgressIndicator({ fraccion }, m, trackColor = loQueFalta, gapSize = 0.dp, drawStopIndicator = {})
    Spacer(Modifier.width(8.dp))
    BotonIcono(Iconos.cerrar, "Cancelar", { b.quitar(a.id) }, tamano = 16.dp)
  }
}

@Composable
private fun Tira(contenido: @Composable RowScope.() -> Unit) {
  Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, content = contenido)
}
