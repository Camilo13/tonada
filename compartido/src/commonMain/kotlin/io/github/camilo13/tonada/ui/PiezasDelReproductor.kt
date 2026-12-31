package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.formatoTiempo
import kotlinx.coroutines.delay

/** Un aviso que no tapa los toques: sin Surface, que se los tragaría. */
@Composable
fun AvisoFlotante(texto: String) {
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
fun BotonGrande(icono: ImageVector, descripcion: String, habilitado: Boolean, alTocar: () -> Unit) {
  IconButton(onClick = alTocar, enabled = habilitado, modifier = Modifier.size(60.dp)) {
    Icon(icono, descripcion, Modifier.size(36.dp))
  }
}

/** Aleatorio y repetir: prendidos se ven del color de la app y con un puntito debajo. */
@Composable
fun BotonModo(icono: ImageVector, descripcion: String, activo: Boolean, alTocar: () -> Unit) {
  val tinta = if (activo) colorAcentoTexto else MaterialTheme.colorScheme.onSurfaceVariant
  IconButton(onClick = alTocar) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Icon(icono, descripcion, tint = tinta)
      if (activo) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).background(tinta, CircleShape))
    }
  }
}

@Composable
fun BotonExtra(icono: ImageVector, texto: String, descripcion: String, activo: Boolean = false, alTocar: () -> Unit) {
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

/** La barra para avanzar o retroceder, con el tiempo que va y el que dura. */
@Composable
fun BarraDeAvance(cual: String?, sonando: Boolean, duracion: Long, habilitada: Boolean, posicionMs: () -> Long, irA: (Long) -> Unit) {
  var posicion by remember { mutableLongStateOf(0L) }
  var arrastrando by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(habilitada, cual, sonando) {
    while (true) {
      posicion = posicionMs()
      if (!sonando) break
      delay(250)
    }
  }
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
          irA(ms)
          posicion = ms
        }
        arrastrando = null
      },
      enabled = duracion > 0 && habilitada,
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
fun Controles(
  modo: Modo,
  hayCola: Boolean,
  quiereSonar: Boolean,
  cargando: Boolean,
  aleatorio: () -> Unit,
  anterior: () -> Unit,
  playPausa: () -> Unit,
  siguiente: () -> Unit,
  repetir: () -> Unit,
) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    BotonModo(Iconos.aleatorio, "Orden aleatorio", activo = modo == Modo.ALEATORIO) { aleatorio() }
    BotonGrande(Iconos.anterior, "Anterior", hayCola, anterior)
    FilledIconButton(
      onClick = playPausa,
      modifier = Modifier.size(76.dp).shadow(10.dp, CircleShape),
      colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
      IconoPlayPausa(quiereSonar, cargando, 34.dp, pausa = "Pausar")
    }
    BotonGrande(Iconos.siguiente, "Siguiente", hayCola, siguiente)
    BotonModo(
      if (modo == Modo.REPETIR_UNA) Iconos.repetirUna else Iconos.repetir,
      when (modo) {
        Modo.REPETIR_TODO -> "Repetir: toda la cola"
        Modo.REPETIR_UNA -> "Repetir: esta canción"
        else -> "Repetir: apagado"
      },
      activo = modo == Modo.REPETIR_TODO || modo == Modo.REPETIR_UNA,
    ) {
      repetir()
    }
  }
}

@Composable
fun FilaDeLaCola(titulo: String, suena: Boolean, alTocar: (() -> Unit)? = null, alQuitar: (() -> Unit)? = null, artista: @Composable () -> Unit, portada: @Composable (Modifier) -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .let { if (alTocar != null) it.clickable(onClick = alTocar) else it }
      .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    portada(Modifier.size(48.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f).padding(vertical = if (alQuitar == null) 6.dp else 0.dp)) {
      Text(
        titulo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = FontWeight.SemiBold,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.onSurface,
      )
      artista()
    }
    if (alQuitar != null) {
      IconButton(onClick = alQuitar) {
        Icon(Iconos.quitar, "Quitar $titulo de la cola", tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

@Composable
fun EtiquetaDeLaCola(texto: String) {
  Text(
    texto.uppercase(),
    fontSize = 13.sp,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = 0.5.sp,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
  )
}

/**
 * Lo de adentro del botón ▶/⏸. Mientras trae el audio (una en línea tarda unos segundos en
 * empezar, o más con mal internet) da vueltas en vez del ⏸, y tocarlo igual pausa. Espera medio
 * segundo antes de salir, para no parpadear con las del celular, que empiezan enseguida.
 */
@Composable
fun IconoPlayPausa(quiereSonar: Boolean, cargando: Boolean, tamano: Dp, pausa: String) {
  var verCarga by remember { mutableStateOf(false) }
  LaunchedEffect(cargando) {
    verCarga = false
    if (cargando) {
      delay(500)
      verCarga = true
    }
  }
  when {
    cargando && verCarga ->
      CircularProgressIndicator(
        Modifier.size(tamano * 0.78f).semantics { contentDescription = "Cargando: toca para pausar" },
        color = LocalContentColor.current,
        strokeWidth = if (tamano > 28.dp) 3.dp else 2.5.dp,
      )
    quiereSonar -> Icon(Iconos.pausa, pausa, Modifier.size(tamano))
    else -> Icon(Iconos.play, "Reproducir", Modifier.size(tamano))
  }
}

@Composable
fun BotonDelMini(
  icono: ImageVector,
  descripcion: String,
  activo: Boolean = false,
  habilitado: Boolean = true,
  alTocar: () -> Unit,
) {
  IconButton(onClick = alTocar, enabled = habilitado) {
    Icon(
      icono,
      descripcion,
      tint = if (activo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

fun iconoDe(m: Modo) =
  when (m) {
    Modo.EN_ORDEN -> Iconos.cola
    Modo.ALEATORIO -> Iconos.aleatorio
    Modo.REPETIR_TODO -> Iconos.repetir
    Modo.REPETIR_UNA -> Iconos.repetirUna
  }

/** La rayita de avance. Solo se actualiza mientras suena y se ve la pantalla. */
@Composable
fun AvanceDelMini(cual: String?, sonando: Boolean, duracionMs: Long, posicionMs: () -> Long) {
  var avance by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(cual, sonando, duracionMs) {
    while (true) {
      avance = if (duracionMs <= 0) 0f else (posicionMs().toFloat() / duracionMs).coerceIn(0f, 1f)
      if (!sonando) break
      delay(500)
    }
  }
  LinearProgressIndicator(
    progress = { avance },
    modifier = Modifier.fillMaxWidth(),
    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    drawStopIndicator = {},
    gapSize = 0.dp,
  )
}
