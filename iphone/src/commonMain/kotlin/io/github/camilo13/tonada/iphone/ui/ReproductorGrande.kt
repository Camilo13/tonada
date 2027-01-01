package io.github.camilo13.tonada.iphone.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.reproductor.EstadoDelReproductor
import io.github.camilo13.tonada.ui.ArtistaEnLinea
import io.github.camilo13.tonada.ui.AvanceDelMini
import io.github.camilo13.tonada.ui.AvisoFlotante
import io.github.camilo13.tonada.ui.BarraDeAvance
import io.github.camilo13.tonada.ui.BotonDelMini
import io.github.camilo13.tonada.ui.BotonExtra
import io.github.camilo13.tonada.ui.BotonGuardarLaQueSuena
import io.github.camilo13.tonada.ui.Controles
import io.github.camilo13.tonada.ui.EtiquetaDeLaCola
import io.github.camilo13.tonada.ui.FilaDeLaCola
import io.github.camilo13.tonada.ui.IconoPlayPausa
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LocalTemaClaro
import io.github.camilo13.tonada.ui.OpcionMenu
import io.github.camilo13.tonada.ui.filasDeInternet
import io.github.camilo13.tonada.ui.iconoDe
import io.github.camilo13.tonada.youtube.EnInternet
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Lo de abajo de todas las pantallas: lo que suena y los botones. Tocarlo abre el reproductor grande. */
@Composable
fun MiniReproductor(e: EstadoDelReproductor, c: EnLaCola?, vista: Vista?) {
  val acciones = LocalAcciones.current
  val r = acciones.tonada.reproductor
  val cargando = cargando(e, c)
  Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column {
      AvanceDelMini(e.cola.idActual, e.sonando, c?.duracionMs ?: 0) { r.posicionMs }
      Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
          Modifier.weight(1f).clickable(enabled = c != null, onClickLabel = "Abrir el reproductor") { acciones.reproductorAbierto = true }.padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (c != null) {
            PortadaDe(c, Modifier.size(44.dp))
            Spacer(Modifier.width(10.dp))
          }
          Column(Modifier.weight(1f)) {
            Text(c?.titulo ?: "Toca una canción para empezar", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            if (c != null) ArtistaDe(c, MaterialTheme.typography.bodySmall)
          }
        }
        val deInternet = c?.deInternet
        if (deInternet != null) {
          GuardarLaQueSuena(deInternet, vista, 24.dp)
        } else {
          val favorita = c?.tuya?.favorita == true
          BotonDelMini(if (favorita) Iconos.corazonLleno else Iconos.corazon, if (favorita) "Quitar de Me gusta" else "Me gusta", activo = favorita, habilitado = c?.tuya != null) { c?.tuya?.let(acciones::alternarFavorita) }
        }
        BotonDelMini(Iconos.anterior, "Anterior", habilitado = c != null) { r.anterior() }
        FilledIconButton(onClick = acciones::playPausa) { IconoPlayPausa(e.sonando, cargando, 24.dp, pausa = "Pausa") }
        BotonDelMini(Iconos.siguiente, "Siguiente", habilitado = c != null) { r.siguiente() }
        BotonDelMini(iconoDe(e.cola.modo), "Modo: ${e.cola.modo.nombre}", activo = e.cola.modo != Modo.EN_ORDEN) {
          val nuevo = e.cola.modo.siguienteEnBoton()
          r.ponerModo(nuevo)
          acciones.decir(nuevo.nombre, 1_600)
        }
      }
    }
  }
}

/** Está esperando que llegue de internet lo que sigue. Solo se mira si suena una de internet. */
@Composable
private fun cargando(e: EstadoDelReproductor, c: EnLaCola?): Boolean {
  val r = LocalAcciones.current.tonada.reproductor
  val mirar = e.sonando && c?.deInternet != null
  return produceState(false, mirar, c?.id) {
      while (mirar) {
        value = r.cargando
        delay(250)
      }
      value = false
    }
    .value
}

/** El artista y, si llega de internet, «En línea» delante. */
@Composable
private fun ArtistaDe(c: EnLaCola, estilo: TextStyle, modifier: Modifier = Modifier, grande: Boolean = false) {
  val color = MaterialTheme.colorScheme.onSurfaceVariant
  if (c.deInternet != null) ArtistaEnLinea(c.artista.ifEmpty { null }, estilo, color, modifier, grande)
  else Text(c.artista, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color)
}

/** El ⬇ de la que suena de internet, donde las tuyas tienen el ♥. */
@Composable
private fun GuardarLaQueSuena(e: EnInternet, vista: Vista?, tamano: Dp) {
  val acciones = LocalAcciones.current
  val b = acciones.tonada.bajadas
  val f = filasDeInternet(b, remember(e) { listOf(e) }, vista?.canciones.orEmpty()).single()
  val ahora by b.ahora.collectAsState()
  val alTocar = { acciones.alBoton(f) }
  BotonGuardarLaQueSuena(e.titulo, f.estado, { ahora?.como?.fraccion }, tamano, guardar = alTocar, quitar = alTocar)
}

/** El reproductor grande, encima de todo: se cierra con la flecha o deslizándolo hacia abajo. El fondo toma el color de la carátula. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ReproductorGrande(e: EstadoDelReproductor, c: EnLaCola?, vista: Vista?) {
  val acciones = LocalAcciones.current
  val abierto = acciones.reproductorAbierto && c != null
  // Si ya no suena nada (vaciaron todo, borraron la canción), se cierra solo.
  LaunchedEffect(c == null) { if (c == null) acciones.reproductorAbierto = false }
  BackHandler(enabled = abierto) { acciones.reproductorAbierto = false }
  // Mientras se cierra sigue mostrando la última canción.
  var ultima by remember { mutableStateOf(c) }
  LaunchedEffect(c) { if (c != null) ultima = c }
  AnimatedVisibility(abierto, enter = slideInVertically(tween(320)) { it }, exit = slideOutVertically(tween(320)) { it }) {
    (c ?: ultima)?.let { Contenido(e, it, vista) }
  }
}

@Composable
private fun Contenido(e: EstadoDelReproductor, c: EnLaCola, vista: Vista?) {
  val acciones = LocalAcciones.current
  val r = acciones.tonada.reproductor
  val fondo = MaterialTheme.colorScheme.background
  val color by animateColorAsState(colorDeLaPortada(c), tween(600), label = "color")
  var verCola by remember { mutableStateOf(false) }
  var verApagado by remember { mutableStateOf(false) }
  var bajado by remember { mutableFloatStateOf(0f) }
  val umbral = with(LocalDensity.current) { 110.dp.toPx() }
  val arrastre = rememberDraggableState { d -> bajado = (bajado + d).coerceAtLeast(0f) }
  // Fuera de un Surface el texto saldría negro: se le da el color del tema.
  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Box(
      Modifier.fillMaxSize()
        .offset { IntOffset(0, bajado.roundToInt()) }
        // En el modo sol el color de la carátula se mezcla menos con el fondo.
        .background(Brush.verticalGradient(0f to lerp(fondo, color, if (LocalTemaClaro.current) 0.34f else 0.72f), 0.88f to fondo))
        .draggable(arrastre, Orientation.Vertical, onDragStopped = { if (bajado > umbral) acciones.reproductorAbierto = false else animate(bajado, 0f) { v, _ -> bajado = v } })
    ) {
      Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Encabezado(e.origen, c)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
          val lado = minOf(maxWidth, maxHeight, 440.dp)
          PortadaDe(c, Modifier.size(lado).shadow(16.dp, RoundedCornerShape(12.dp)), RoundedCornerShape(12.dp), grande = true)
        }
        Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          NombreYMeGusta(c, vista)
          BarraDeAvance(c.id, e.sonando, c.duracionMs, habilitada = true, { r.posicionMs }) { r.irA(it) }
          Controles(
            e.cola.modo,
            hayCola = e.cola.ids.isNotEmpty(),
            quiereSonar = e.sonando,
            cargando = cargando(e, c),
            aleatorio = { r.alTocarAleatorio() },
            anterior = { r.anterior() },
            playPausa = acciones::playPausa,
            siguiente = { r.siguiente() },
            repetir = { r.alTocarRepetir() },
          )
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val ahora by
              produceState(ahoraMs(), e.apagado) {
                while (true) {
                  value = ahoraMs()
                  delay(15_000)
                }
              }
            val texto = e.apagado.boton(ahora)
            BotonExtra(Iconos.reloj, texto, activo = e.apagado.activo, descripcion = if (e.apagado.activo) "Temporizador activo: $texto" else "Temporizador para apagar la música") { verApagado = true }
            BotonExtra(Iconos.cola, "Cola", descripcion = "Ver la cola de reproducción") { verCola = true }
          }
        }
      }
      // Los avisos van abajo y dejan pasar los toques a los botones de debajo.
      SnackbarHost(acciones.avisos, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) { AvisoFlotante(it.visuals.message) }
    }
  }
  if (verApagado) HojaApagado(e.apagado) { verApagado = false }
  if (verCola) HojaCola(e, vista) { verCola = false }
}

@Composable
private fun Encabezado(origen: String?, c: EnLaCola) {
  val acciones = LocalAcciones.current
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = { acciones.reproductorAbierto = false }) { Icon(Iconos.abajo, "Cerrar el reproductor", Modifier.size(28.dp)) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
      Text("SONANDO DESDE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(origen ?: "Tu música", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val tuya = c.tuya
    // Una de internet no tiene más opciones que guardarla, y eso está abajo.
    if (tuya != null) IconButton(onClick = { acciones.capa = Capa.Menu(tuya) }) { Icon(Iconos.mas, "Más opciones") } else Spacer(Modifier.size(48.dp))
  }
}

@Composable
private fun NombreYMeGusta(c: EnLaCola, vista: Vista?) {
  val acciones = LocalAcciones.current
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(c.titulo, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 29.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      ArtistaDe(c, LocalTextStyle.current.copy(fontSize = 17.sp), if (c.tuya != null) Modifier.clickable { acciones.ir(Ruta.Artista(c.artista.trim())) } else Modifier, grande = true)
    }
    c.deInternet?.let { GuardarLaQueSuena(it, vista, 28.dp) }
    c.tuya?.let { t ->
      IconButton(onClick = { acciones.alternarFavorita(t) }) {
        Icon(
          if (t.favorita) Iconos.corazonLleno else Iconos.corazon,
          if (t.favorita) "Quitar de Me gusta" else "Me gusta",
          Modifier.size(28.dp),
          tint = if (t.favorita) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun HojaApagado(apagado: Apagado, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  fun hacer(accion: () -> Unit) = {
    accion()
    cerrar()
  }
  Hoja(cerrar) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
      Text("Apagar la música", fontSize = 18.sp, fontWeight = FontWeight.Bold)
      Text(apagado.explicacion(ahoraMs()), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(8.dp))
    Apagado.OPCIONES.forEach { m -> OpcionMenu(Iconos.reloj, Apagado.textoOpcion(m), hacer { acciones.apagarEn(m) }) }
    OpcionMenu(Iconos.nota, "Al terminar esta canción", hacer { acciones.apagarEn(0) })
    if (apagado.activo) OpcionMenu(Iconos.cerrar, "Quitar el temporizador", hacer { acciones.quitarApagado() })
    Spacer(Modifier.height(16.dp))
  }
}

/** Lo que sigue, en el orden en que va a sonar (también en aleatorio). */
@Composable
private fun HojaCola(e: EstadoDelReproductor, vista: Vista?, cerrar: () -> Unit) {
  val r = LocalAcciones.current.tonada.reproductor
  val cola = e.cola
  // Con miles en la cola, las primeras: nadie baja más allá.
  val siguen = remember(cola, vista, e.enLinea) { cola.faltan.take(200).mapNotNull { i -> e.cual(cola.ids[i], vista)?.let { i to it } } }
  Hoja(cerrar) {
    Text("Cola de reproducción", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
    LazyColumn(Modifier.fillMaxWidth()) {
      e.cual(cola.idActual, vista)?.let { c ->
        item { EtiquetaDeLaCola("Sonando ahora") }
        item { FilaDeLaCola(c.titulo, suena = true, artista = { ArtistaDe(c, MaterialTheme.typography.bodySmall) }) { PortadaDe(c, it) } }
      }
      item {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.weight(1f)) { EtiquetaDeLaCola(if (siguen.isNotEmpty()) "A continuación · ${plural(cola.faltan.size, "canción", "canciones")}" else "No hay más canciones en la cola") }
          if (siguen.isNotEmpty()) TextButton(onClick = { r.vaciarLaCola() }) { Text("Vaciar") }
        }
      }
      items(siguen, key = { it.first }) { (i, c) ->
        FilaDeLaCola(c.titulo, suena = false, alTocar = { r.saltarA(i) }, alQuitar = { r.quitarDeLaCola(i) }, artista = { ArtistaDe(c, MaterialTheme.typography.bodySmall) }) { PortadaDe(c, it) }
      }
      item { Spacer(Modifier.height(24.dp)) }
    }
  }
}
