package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.reproductor.EstadoDelReproductor
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.colorAcentoTexto
import kotlinx.coroutines.delay

/** Lo que suena, siempre abajo: la canción, los botones y el volumen. */
@Composable
fun BarraDelReproductor(e: EstadoDelReproductor, vista: Vista?) {
  val c = e.cual(e.cola.idActual, vista)
  Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).height(92.dp).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    LoQueSuena(c, vista, Modifier.weight(1f))
    Botones(e, c, Modifier.weight(1.4f))
    Extras(e, Modifier.weight(1f))
  }
}

@Composable
private fun LoQueSuena(c: EnLaCola?, vista: Vista?, modifier: Modifier) {
  val v = LocalVentana.current
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    if (c == null) {
      Text("Elige una canción", color = MaterialTheme.colorScheme.onSurfaceVariant)
      return@Row
    }
    Box(Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClickLabel = "Ver en grande") { v.grande = !v.grande }) { PortadaDe(c, Modifier.size(60.dp)) }
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f, fill = false)) {
      Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
      Text(
        c.artista,
        if (c.tuya != null) Modifier.clickable { v.ir(Pagina.Artista(c.artista.trim())) } else Modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(4.dp))
    MeGustaOGuardar(c, vista)
  }
}

/** El ♥ si es de tu música; ⬇ si es de internet. */
@Composable
internal fun MeGustaOGuardar(c: EnLaCola, vista: Vista?) {
  val v = LocalVentana.current
  val tuya = c.tuya
  c.suelta?.let { s -> return BotonIcono(Iconos.descargar, "Guardar en tu música", { v.tonada.guardarDeAfuera(listOf(rutaDe(s.rutaRelativa, s.nombreArchivo))) }) }
  if (tuya == null) {
    c.deInternet?.let { d -> filasDeInternet(listOf(d), vista?.canciones.orEmpty()).forEach { f -> BotonDeInternet(f) { v.alBoton(f) } } }
    return
  }
  BotonIcono(
    if (tuya.favorita) Iconos.corazonLleno else Iconos.corazon,
    if (tuya.favorita) "Quitar de Me gusta" else "Me gusta",
    { v.alternarFavorita(tuya) },
    color = if (tuya.favorita) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** La carátula de una de la cola, sea tuya o de internet. */
@Composable
internal fun PortadaDe(c: EnLaCola, modifier: Modifier, grande: Boolean = false, forma: Shape = RoundedCornerShape(4.dp)) {
  val archivo = c.archivo
  if (archivo != null) Portada(archivo, modifier, grande, forma) else PortadaDeInternet(c.deInternet?.imagen, c.artista, modifier, grande, forma)
}

@Composable
private fun Botones(e: EstadoDelReproductor, c: EnLaCola?, modifier: Modifier) {
  val r = LocalVentana.current.tonada.reproductor
  val prendido = MaterialTheme.colorScheme.primary
  val apagado = MaterialTheme.colorScheme.onSurfaceVariant
  val modo = e.cola.modo
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      BotonIcono(Iconos.aleatorio, "Aleatorio", { r.alTocarAleatorio() }, color = if (modo == Modo.ALEATORIO) prendido else apagado)
      BotonIcono(Iconos.anterior, "Anterior", { r.anterior() }, tamano = 26.dp, color = MaterialTheme.colorScheme.onSurface, activo = c != null)
      Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (c != null) prendido else prendido.copy(alpha = 0.4f)).clickable(enabled = c != null) { r.playPausa() },
        contentAlignment = Alignment.Center,
      ) {
        Icon(if (e.sonando) Iconos.pausa else Iconos.play, if (e.sonando) "Pausar" else "Reproducir", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onPrimary)
        if (e.sonando && c?.deInternet != null && llegando()) CircularProgressIndicator(Modifier.size(36.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, trackColor = Color.Transparent)
      }
      BotonIcono(Iconos.siguiente, "Siguiente", { r.siguiente() }, tamano = 26.dp, color = MaterialTheme.colorScheme.onSurface, activo = c != null)
      BotonIcono(
        if (modo == Modo.REPETIR_UNA) Iconos.repetirUna else Iconos.repetir,
        "Repetir",
        { r.alTocarRepetir() },
        color = if (modo == Modo.REPETIR_TODO || modo == Modo.REPETIR_UNA) prendido else apagado,
      )
    }
    BarraDeAvance(e, c)
  }
}

/** Si lo que suena está esperando que llegue de internet. Un instante no se muestra. */
@Composable
private fun llegando(): Boolean {
  val r = LocalVentana.current.tonada.reproductor
  val si by
    produceState(false, r) {
      while (true) {
        value = r.cargando
        delay(250)
      }
    }
  return si
}

@Composable
private fun BarraDeAvance(e: EstadoDelReproductor, c: EnLaCola?) {
  val r = LocalVentana.current.tonada.reproductor
  var posicion by remember { mutableLongStateOf(0L) }
  var arrastrando by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(c?.id, e.sonando) {
    // En pausa también se mira: la barra se puede mover sin que suene.
    while (true) {
      posicion = r.posicionMs
      delay(if (e.sonando) 250 else 400)
    }
  }
  val total = c?.duracionMs?.coerceAtLeast(1) ?: 1
  val valor = arrastrando ?: (posicion.toFloat() / total).coerceIn(0f, 1f)
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Tiempo(if (c == null) 0 else (valor * total).toLong())
    Linea(
      valor = if (c == null) 0f else valor,
      alMover = { arrastrando = it },
      alSoltar = {
        arrastrando?.let {
          val ms = (it * total).toLong()
          posicion = ms
          r.irA(ms)
        }
        arrastrando = null
      },
      activa = c != null,
      descripcion = "Avance de la canción",
      modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
    )
    Tiempo(c?.duracionMs ?: 0)
  }
}

@Composable
private fun Tiempo(ms: Long) {
  Text(formatoTiempo(ms), Modifier.width(48.dp), textAlign = TextAlign.Center, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Una barra delgada con un punto, como la del celular. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Linea(valor: Float, alMover: (Float) -> Unit, alSoltar: () -> Unit, activa: Boolean, descripcion: String, modifier: Modifier) {
  val color = if (activa) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
  val estado = remember { SliderState(valor) }
  SideEffect { if (estado.value != valor) estado.value = valor }
  Slider(
    state = estado,
    onValueChange = {
      estado.value = it
      alMover(it)
    },
    onValueChangeFinished = alSoltar,
    enabled = activa,
    modifier = modifier.height(24.dp).semantics { contentDescription = descripcion },
    thumb = { Box(Modifier.size(12.dp).clip(CircleShape).background(color)) },
    track = { s ->
      Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))) {
        Box(Modifier.fillMaxWidth(s.coercedValueAsFraction).height(4.dp).background(color))
      }
    },
  )
}

@Composable
private fun Extras(e: EstadoDelReproductor, modifier: Modifier) {
  val v = LocalVentana.current
  val r = v.tonada.reproductor
  Row(modifier, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
    Reloj(e.apagado)
    BotonIcono(
      Iconos.cola,
      "Lo que sigue",
      { v.colaAbierta = !v.colaAbierta },
      color = if (v.colaAbierta) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(8.dp))
    var antes by remember { mutableFloatStateOf(1f) }
    val callado = e.volumen == 0
    BotonIcono(
      if (callado) Iconos.sinVolumen else Iconos.volumen,
      if (callado) "Volver a oír" else "Silenciar",
      {
        if (callado) r.ponerVolumen((antes * 100).toInt().coerceAtLeast(10))
        else {
          antes = e.volumen / 100f
          r.ponerVolumen(0)
        }
      },
    )
    Linea(
      valor = e.volumen / 100f,
      alMover = { r.ponerVolumen((it * 100).toInt()) },
      alSoltar = {},
      activa = true,
      descripcion = "Volumen",
      modifier = Modifier.width(120.dp),
    )
  }
}

/** Apagar la música sola: en unos minutos o al terminar la canción. */
@Composable
private fun Reloj(a: Apagado) {
  val r = LocalVentana.current.tonada.reproductor
  var abierto by remember { mutableStateOf(false) }
  var ahora by remember { mutableLongStateOf(ahoraMs()) }
  LaunchedEffect(a, abierto) {
    while (a.activo || abierto) {
      ahora = ahoraMs()
      delay(5_000)
    }
  }
  Box {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (a.activo) Text(a.boton(ahora), fontSize = 12.sp, color = colorAcentoTexto)
      BotonIcono(
        Iconos.reloj,
        "Apagar la música sola",
        { abierto = true },
        color = if (a.activo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
      Text(a.explicacion(ahora), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
      @Composable
      fun opcion(texto: String, hacer: () -> Unit) {
        DropdownMenuItem(
          text = { Text(texto) },
          onClick = {
            abierto = false
            hacer()
          },
        )
      }
      for (m in Apagado.OPCIONES) opcion(Apagado.textoOpcion(m)) { r.apagarEn(m) }
      opcion("Al terminar esta canción") { r.apagarAlTerminar() }
      if (a.activo) opcion("No apagar") { r.noApagar() }
    }
  }
}

/** A la derecha: la que suena y las que siguen. Se puede saltar a una, quitarla o vaciar la cola. */
@Composable
fun PanelDeCola(e: EstadoDelReproductor, vista: Vista, modifier: Modifier) {
  val v = LocalVentana.current
  val r = v.tonada.reproductor
  Column(modifier.background(MaterialTheme.colorScheme.surface).padding(start = 12.dp, top = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("La cola", Modifier.weight(1f).padding(start = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
      BotonIcono(Iconos.cerrar, "Cerrar", { v.colaAbierta = false })
    }
    val faltan = e.cola.faltan
    val estado = rememberLazyListState()
    Box(Modifier.weight(1f)) {
      LazyColumn(state = estado) {
        val suena = e.cual(e.cola.idActual, vista)
        if (suena == null) {
          item { Nota("No hay nada sonando.") }
          return@LazyColumn
        }
        item { Letrero("Sonando ahora", e.origen?.let { "Desde $it" }) }
        item { FilaDeCola(suena, esta = true, { r.saltarA(e.cola.actual) }) { r.quitarDeLaCola(e.cola.actual) } }
        item { Letrero(if (faltan.isEmpty()) "No hay más canciones en la cola" else "A continuación · ${plural(faltan.size, "canción", "canciones")}") { if (e.cola.ids.size > 1) TextButton({ r.vaciarLaCola() }) { Text("Vaciar") } } }
        items(faltan) { donde -> e.cual(e.cola.ids[donde], vista)?.let { c -> FilaDeCola(c, esta = false, { r.saltarA(donde) }) { r.quitarDeLaCola(donde) } } }
      }
      BarraDeDesplazamiento(estado, Modifier.align(Alignment.CenterEnd))
    }
  }
}

@Composable
private fun Letrero(texto: String, sub: String? = null, boton: @Composable () -> Unit = {}) {
  Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (sub != null) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
    boton()
  }
}

@Composable
private fun FilaDeCola(c: EnLaCola, esta: Boolean, alTocar: () -> Unit, quitar: () -> Unit) {
  Row(Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    PortadaDe(c, Modifier.size(38.dp))
    Spacer(Modifier.width(10.dp))
    Column(Modifier.weight(1f)) {
      Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (esta) colorAcentoTexto else MaterialTheme.colorScheme.onSurface)
      Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    BotonIcono(Iconos.cerrar, "Quitar de la cola", quitar, tamano = 16.dp)
  }
}
