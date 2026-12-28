package io.github.camilo13.tonada.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.SIN_APP_PARA_EL_VIDEO
import io.github.camilo13.tonada.reglas.VIDEO_SIN_INTERNET
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.youtube.hayRed
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * El reproductor grande, encima de todo, como en la web (construirReproductor en js/app.js):
 * se abre tocando el mini reproductor y se cierra con la flecha, con atrás o deslizándolo hacia
 * abajo. El fondo toma el color de la carátula.
 */
@Composable
fun ReproductorGrande(
  controlador: MediaController?,
  estado: Estado,
  sonando: Sonando?,
  apagado: Apagado,
  cancion: (String) -> Cancion?,
  /** Tu música, para saber si una en línea ya la tienes. */
  canciones: List<Cancion>,
  avisos: SnackbarHostState,
) {
  val acciones = LocalAcciones.current
  val abierto = acciones.reproductorAbierto && sonando != null
  // Si ya no suena nada (vaciaron todo, borraron la canción), se cierra solo.
  LaunchedEffect(sonando == null) { if (sonando == null) acciones.reproductorAbierto = false }
  BackHandler(enabled = abierto) { acciones.reproductorAbierto = false }
  // Mientras se cierra sigue mostrando la última canción.
  val mostrada = ultimaNoNula(sonando)
  AnimatedVisibility(
    visible = abierto,
    enter = slideInVertically(tween(320)) { it },
    exit = slideOutVertically(tween(320)) { it },
  ) {
    if (mostrada != null) Contenido(controlador, estado, mostrada, apagado, cancion, canciones, avisos)
  }
}

@Composable
private fun <T : Any> ultimaNoNula(valor: T?): T? {
  val guardada = remember { arrayOfNulls<Any>(1) }
  if (valor != null) guardada[0] = valor
  @Suppress("UNCHECKED_CAST")
  return valor ?: guardada[0] as T?
}

@Composable
private fun Contenido(
  controlador: MediaController?,
  estado: Estado,
  c: Sonando,
  apagado: Apagado,
  cancion: (String) -> Cancion?,
  canciones: List<Cancion>,
  avisos: SnackbarHostState,
) {
  val acciones = LocalAcciones.current
  val contexto = LocalContext.current
  val fondo = MaterialTheme.colorScheme.background
  var color by remember { mutableStateOf(Color.hsl(222f, 0.30f, 0.34f)) }
  val tuya = (c as? Sonando.Tuya)?.cancion
  LaunchedEffect(c.id, tuya?.mediaStoreId) {
    color =
      when (c) {
        is Sonando.Tuya -> colorDelReproductor(contexto, c.cancion)
        is Sonando.EnLinea -> colorDelReproductor(contexto, c.cancion)
      }
  }
  val colorSuave by animateColorAsState(color, tween(600), label = "color")
  var verCola by remember { mutableStateOf(false) }
  var verApagado by remember { mutableStateOf(false) }

  // Deslizar hacia abajo lo cierra, como en las apps de música.
  var bajado by remember { mutableFloatStateOf(0f) }
  val umbral = with(LocalDensity.current) { 110.dp.toPx() }
  val arrastre = rememberDraggableState { d -> bajado = (bajado + d).coerceAtLeast(0f) }

  // Fuera de un Surface el texto saldría negro: se le da el color del tema.
  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
  Box(
    Modifier.fillMaxSize()
      .offset { IntOffset(0, bajado.roundToInt()) }
      // Como en la web: en el modo sol el color de la carátula se mezcla menos con el fondo.
      .background(Brush.verticalGradient(0f to lerp(fondo, colorSuave, if (LocalTemaClaro.current) 0.34f else 0.72f), 0.88f to fondo))
      .draggable(
        arrastre,
        Orientation.Vertical,
        onDragStopped = {
          if (bajado > umbral) acciones.reproductorAbierto = false
          else animate(bajado, 0f) { v, _ -> bajado = v }
        },
      )
  ) {
    Column(
      Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // El menú (agregar a una lista, detalles, eliminar…) es para tu música; una en línea no lo trae.
      Cabecera(estado.origen, alCerrar = { acciones.reproductorAbierto = false }, alMenu = tuya?.let { t -> { acciones.abrirMenu(t) } })
      BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        val lado = minOf(maxWidth, maxHeight, 440.dp)
        PortadaDe(c, Modifier.size(lado).shadow(16.dp, RoundedCornerShape(12.dp)), RoundedCornerShape(12.dp), grande = true)
      }
      Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Datos(c, canciones)
        Barra(controlador, estado)
        Controles(estado)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          val ahora by produceState(System.currentTimeMillis(), apagado) {
            while (apagado.finMs > 0) {
              value = System.currentTimeMillis()
              delay(15_000)
            }
          }
          val texto = apagado.boton(ahora)
          BotonExtra(
            Iconos.reloj,
            texto,
            activo = apagado.activo,
            descripcion = if (apagado.activo) "Temporizador activo: $texto" else "Temporizador para apagar la música",
          ) { verApagado = true }
          BotonVideo(controlador, c, avisos)
          BotonExtra(Iconos.cola, "Cola", descripcion = "Ver la cola de reproducción") { verCola = true }
        }
      }
    }
    // Los avisos van abajo, como en la web, y dejan pasar los toques a los botones de debajo.
    SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) { d ->
      Aviso(d.visuals.message)
    }
  }
  }
  if (verApagado) HojaApagado(apagado) { verApagado = false }
  if (verCola) HojaCola(controlador, cancion) { verCola = false }
}

/** Un aviso que no tapa los toques: sin Surface, que se los tragaría. */
@Composable
private fun Aviso(texto: String) {
  Box(
    Modifier.padding(horizontal = 12.dp)
      .fillMaxWidth()
      .shadow(8.dp, RoundedCornerShape(12.dp))
      .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
      .padding(horizontal = 16.dp, vertical = 13.dp)
  ) {
    Text(texto, color = MaterialTheme.colorScheme.inverseOnSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun Cabecera(origen: String?, alCerrar: () -> Unit, alMenu: (() -> Unit)?) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = alCerrar) { Icon(Iconos.abajo, "Cerrar el reproductor", Modifier.size(28.dp)) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        "SONANDO DESDE",
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.9.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(origen ?: "Tu música", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    // Sin menú, el mismo espacio: así «Sonando desde» sigue en el centro.
    if (alMenu != null) IconButton(onClick = alMenu) { Icon(Iconos.mas, "Más opciones") } else Spacer(Modifier.size(48.dp))
  }
}

/** El nombre y el artista, y a la derecha el ♥ (o el ⬇ si suena en línea). */
@Composable
private fun Datos(s: Sonando, canciones: List<Cancion>) {
  val acciones = LocalAcciones.current
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(s.titulo, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 29.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      when (s) {
        is Sonando.Tuya ->
          Text(
            s.cancion.artista,
            fontSize = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { acciones.ir(Ruta.Artista(s.cancion.artista.trim())) },
          )
        // El artista de internet no tiene página en tu música: no se toca.
        is Sonando.EnLinea -> ArtistaDe(s, TextStyle(fontSize = 17.sp), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(top = 2.dp), grande = true)
      }
    }
    when (s) {
      is Sonando.EnLinea -> BotonGuardarEnLinea(s.cancion, canciones, 28.dp)
      is Sonando.Tuya -> BotonMeGusta(s.cancion)
    }
  }
}

@Composable
private fun BotonMeGusta(c: Cancion) {
  val acciones = LocalAcciones.current
  IconButton(onClick = { acciones.alternarFavorita(c) }) {
    Icon(
      if (c.favorita) Iconos.corazonLleno else Iconos.corazon,
      if (c.favorita) "Quitar de Me gusta" else "Me gusta",
      Modifier.size(28.dp),
      tint = if (c.favorita) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** La barra para avanzar o retroceder, con el tiempo que va y el que dura. */
@Composable
private fun Barra(controlador: MediaController?, estado: Estado) {
  var posicion by remember { mutableLongStateOf(0L) }
  var arrastrando by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(controlador, estado.idActual, estado.sonando) {
    while (true) {
      posicion = controlador?.currentPosition ?: 0
      if (!estado.sonando) break
      delay(250)
    }
  }
  val duracion = estado.duracionMs
  val fraccion = arrastrando ?: if (duracion > 0) (posicion.toFloat() / duracion).coerceIn(0f, 1f) else 0f
  val llena = MaterialTheme.colorScheme.onSurface
  val barra = remember { SliderState() }
  SideEffect { if (arrastrando == null) barra.value = fraccion }
  Column {
    Slider(
      state = barra,
      onValueChange = { v ->
        barra.value = v
        arrastrando = v
      },
      onValueChangeFinished = {
        arrastrando?.let { f ->
          val ms = (f * duracion).toLong()
          controlador?.seekTo(ms)
          posicion = ms
        }
        arrastrando = null
      },
      enabled = duracion > 0 && controlador != null,
      modifier = Modifier.fillMaxWidth().heightIn(max = 30.dp),
      thumb = { Box(Modifier.size(16.dp).background(llena, CircleShape)) },
      track = { s ->
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (LocalTemaClaro.current) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.22f))) {
          Box(Modifier.fillMaxWidth(s.coercedValueAsFraction).fillMaxHeight().background(llena))
        }
      },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      val estilo = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum")
      val va = arrastrando?.let { (it * duracion).toLong() } ?: posicion
      Text(formatoTiempo(va), style = estilo, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(formatoTiempo(duracion), style = estilo, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
private fun Controles(estado: Estado) {
  val acciones = LocalAcciones.current
  val modo = estado.modo
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    BotonModo(Iconos.aleatorio, "Orden aleatorio", activo = modo == Modo.ALEATORIO) { acciones.ponerModo(modo.alTocarAleatorio()) }
    BotonGrande(Iconos.anterior, "Anterior", estado.hayCola) { acciones.anterior() }
    FilledIconButton(
      onClick = { acciones.playPausa(estado.quiereSonar, estado.hayCola) },
      modifier = Modifier.size(76.dp).shadow(10.dp, CircleShape),
      colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
      IconoPlayPausa(estado, 34.dp, pausa = "Pausar")
    }
    BotonGrande(Iconos.siguiente, "Siguiente", estado.hayCola) { acciones.siguiente() }
    BotonModo(
      if (modo == Modo.REPETIR_UNA) Iconos.repetirUna else Iconos.repetir,
      when (modo) {
        Modo.REPETIR_TODO -> "Repetir: toda la cola"
        Modo.REPETIR_UNA -> "Repetir: esta canción"
        else -> "Repetir: apagado"
      },
      activo = modo == Modo.REPETIR_TODO || modo == Modo.REPETIR_UNA,
    ) {
      acciones.ponerModo(modo.alTocarRepetir())
    }
  }
}

@Composable
private fun BotonGrande(icono: ImageVector, descripcion: String, habilitado: Boolean, alTocar: () -> Unit) {
  IconButton(onClick = alTocar, enabled = habilitado, modifier = Modifier.size(60.dp)) {
    Icon(icono, descripcion, Modifier.size(36.dp))
  }
}

/** Aleatorio y repetir: prendidos se ven azules y con un puntito debajo, como en la web. */
@Composable
private fun BotonModo(icono: ImageVector, descripcion: String, activo: Boolean, alTocar: () -> Unit) {
  val tinta = if (activo) colorAcentoTexto else MaterialTheme.colorScheme.onSurfaceVariant
  IconButton(onClick = alTocar) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Icon(icono, descripcion, tint = tinta)
      if (activo) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).background(tinta, CircleShape))
    }
  }
}

/**
 * «Video»: pausa la música y abre en la app de YouTube el video de lo que suena, en el mismo
 * segundo si es el mismo audio. Si hay que buscarlo, dice «Buscando…» mientras tanto.
 */
@Composable
private fun BotonVideo(controlador: MediaController?, c: Sonando, avisos: SnackbarHostState) {
  val contexto = LocalContext.current
  val alcance = rememberCoroutineScope()
  var buscando by remember(c.id) { mutableStateOf(false) }
  BotonExtra(Iconos.video, if (buscando) "Buscando…" else "Video", descripcion = "Ver el video en YouTube") {
    if (buscando) return@BotonExtra
    buscando = true
    val posicion = controlador?.currentPosition ?: 0L
    alcance.launch {
      try {
        val donde = dondeVer(contexto, c, posicion, hayRed(contexto), contexto.contenedor.videoDeLaCancion)
        val enlace =
          when (donde) {
            is DondeVer.Video -> donde.enlace
            is DondeVer.Busqueda -> donde.enlace
            DondeVer.SinInternet -> null
          }
        if (enlace == null) {
          avisos.showSnackbar(VIDEO_SIN_INTERNET)
        } else {
          // Que no suenen los dos a la vez.
          controlador?.pause()
          if (!abrirEnYouTube(contexto, enlace)) avisos.showSnackbar(SIN_APP_PARA_EL_VIDEO)
        }
      } finally {
        buscando = false
      }
    }
  }
}

@Composable
private fun BotonExtra(icono: ImageVector, texto: String, descripcion: String, activo: Boolean = false, alTocar: () -> Unit) {
  val tinta = if (activo) colorAcentoTexto else MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    Modifier.clip(RoundedCornerShape(50)).clickable(onClickLabel = descripcion, onClick = alTocar).heightIn(min = 46.dp).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icono, null, Modifier.size(22.dp), tint = tinta)
    Spacer(Modifier.width(8.dp))
    Text(texto, color = tinta, fontSize = 15.sp, fontWeight = FontWeight.Bold)
  }
}

// ---------- Apagar la música ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaApagado(apagado: Apagado, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  ModalBottomSheet(
    onDismissRequest = cerrar,
    // Siempre abierta del todo: son pocas opciones.
    sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
      Text("Apagar la música", fontSize = 18.sp, fontWeight = FontWeight.Bold)
      Text(apagado.explicacion(System.currentTimeMillis()), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(8.dp))
    Apagado.OPCIONES.forEach { m ->
      OpcionMenu(Iconos.reloj, Apagado.textoOpcion(m), {
        acciones.apagarEn(m)
        cerrar()
      })
    }
    OpcionMenu(Iconos.nota, "Al terminar esta canción", {
      acciones.apagarEn(0)
      cerrar()
    })
    if (apagado.activo) {
      OpcionMenu(Iconos.cerrar, "Quitar el temporizador", {
        acciones.quitarApagado()
        cerrar()
      })
    }
    Spacer(Modifier.height(16.dp))
  }
}

// ---------- La cola ----------

/** Lo que sigue, en el orden en que va a sonar (también en aleatorio). */
private class Cola(val actual: MediaItem?, val siguientes: List<Pair<Int, MediaItem>>, val cuantas: Int)

/** Hasta [maximo] de las que siguen, como la web (muestra 200). */
private fun leerCola(p: Player, maximo: Int = 200): Cola {
  val t = p.currentTimeline
  if (t.isEmpty) return Cola(null, emptyList(), 0)
  val aleatorio = p.shuffleModeEnabled
  val siguientes = ArrayList<Pair<Int, MediaItem>>()
  var cuantas = 0
  var i = t.getNextWindowIndex(p.currentMediaItemIndex, Player.REPEAT_MODE_OFF, aleatorio)
  while (i != C.INDEX_UNSET && cuantas < t.windowCount) {
    if (siguientes.size < maximo) siguientes += i to p.getMediaItemAt(i)
    cuantas++
    i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, aleatorio)
  }
  return Cola(p.currentMediaItem, siguientes, cuantas)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaCola(controlador: MediaController?, cancion: (String) -> Cancion?, cerrar: () -> Unit) {
  var version by remember { mutableIntStateOf(0) }
  DisposableEffect(controlador) {
    val oyente =
      object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
          if (
            events.containsAny(
              Player.EVENT_TIMELINE_CHANGED,
              Player.EVENT_MEDIA_ITEM_TRANSITION,
              Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
              Player.EVENT_REPEAT_MODE_CHANGED,
            )
          ) version++
        }
      }
    controlador?.addListener(oyente)
    onDispose { controlador?.removeListener(oyente) }
  }
  val cola = remember(controlador, version) { controlador?.let(::leerCola) }
  // Las tuyas se buscan en la biblioteca; las en línea traen sus datos en la cola.
  val actual = cola?.actual?.let { sonandoDe(it, cancion) }
  ModalBottomSheet(onDismissRequest = cerrar, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
    Text("Cola de reproducción", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
    if (cola == null || actual == null) {
      Text("No hay nada sonando.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
      return@ModalBottomSheet
    }
    LazyColumn(Modifier.fillMaxWidth()) {
      item { Etiqueta("Sonando ahora") }
      item { FilaCola(actual, suena = true) }
      item {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.weight(1f)) {
            Etiqueta(
              if (cola.siguientes.isNotEmpty()) "A continuación · ${plural(cola.cuantas, "canción", "canciones")}"
              else "No hay más canciones en la cola"
            )
          }
          if (cola.siguientes.isNotEmpty()) {
            TextButton(onClick = {
              controlador?.run {
                val i = currentMediaItemIndex
                removeMediaItems(i + 1, mediaItemCount)
                removeMediaItems(0, i)
              }
            }) { Text("Vaciar") }
          }
        }
      }
      items(cola.siguientes) { (indice, item) ->
        val c = sonandoDe(item, cancion) ?: return@items
        FilaCola(
          c,
          suena = false,
          alTocar = {
            controlador?.run {
              seekToDefaultPosition(indice)
              prepare()
              play()
            }
          },
          alQuitar = { controlador?.removeMediaItem(indice) },
        )
      }
      item { Spacer(Modifier.height(24.dp)) }
    }
  }
}

@Composable
private fun Etiqueta(texto: String) {
  Text(
    texto.uppercase(),
    fontSize = 13.sp,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = 0.5.sp,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
  )
}

@Composable
private fun FilaCola(c: Sonando, suena: Boolean, alTocar: (() -> Unit)? = null, alQuitar: (() -> Unit)? = null) {
  Row(
    Modifier.fillMaxWidth()
      .let { if (alTocar != null) it.clickable(onClick = alTocar) else it }
      .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    PortadaDe(c, Modifier.size(48.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f).padding(vertical = if (alQuitar == null) 6.dp else 0.dp)) {
      Text(
        c.titulo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = FontWeight.SemiBold,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.onSurface,
      )
      ArtistaDe(c, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (alQuitar != null) {
      IconButton(onClick = alQuitar) {
        Icon(Iconos.quitar, "Quitar ${c.titulo} de la cola", tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

/**
 * Lo de adentro del botón ▶/⏸. Mientras trae el audio (una en línea tarda unos segundos en
 * empezar, o más con mal internet) da vueltas en vez del ⏸, y tocarlo igual pausa. Espera medio
 * segundo antes de salir, para no parpadear con las del celular, que empiezan enseguida.
 */
@Composable
fun IconoPlayPausa(estado: Estado, tamano: Dp, pausa: String) {
  var verCarga by remember { mutableStateOf(false) }
  LaunchedEffect(estado.cargando) {
    verCarga = false
    if (estado.cargando) {
      delay(500)
      verCarga = true
    }
  }
  when {
    estado.cargando && verCarga ->
      CircularProgressIndicator(
        Modifier.size(tamano * 0.78f).semantics { contentDescription = "Cargando: toca para pausar" },
        color = LocalContentColor.current,
        strokeWidth = if (tamano > 28.dp) 3.dp else 2.5.dp,
      )
    estado.quiereSonar -> Icon(Iconos.pausa, pausa, Modifier.size(tamano))
    else -> Icon(Iconos.play, "Reproducir", Modifier.size(tamano))
  }
}

