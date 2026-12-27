package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.youtube.EnInternet

/*
 * Lo que tienen los reproductores (el mini, el grande y la cola) cuando suena una canción en
 * línea: dicen «En línea» y, donde las tuyas tienen el ♥, traen ⬇ para quedarte con ella.
 */

private const val EN_LINEA = "En línea"

/**
 * El artista, con «En línea» delante si suena de internet: lo que suena no está en tu música,
 * llega de internet mientras suena. En el reproductor grande ([grande]) va en un chip; en lo
 * angosto (el mini reproductor, la cola) va como texto, «En línea · Artista», y lo que se corta
 * es el artista.
 */
@Composable
fun ArtistaDe(s: Sonando, estilo: TextStyle, color: Color, modifier: Modifier = Modifier, grande: Boolean = false) {
  if (s !is Sonando.EnLinea) {
    s.artista?.let { Text(it, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color) }
    return
  }
  val acento = colorAcentoTexto
  if (grande) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
      Text(
        EN_LINEA,
        Modifier.clip(RoundedCornerShape(50)).background(acento.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 1.dp),
        color = acento,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
      s.artista?.let {
        Spacer(Modifier.width(8.dp))
        Text(it, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color)
      }
    }
  } else {
    val texto =
      remember(s.artista, acento) {
        buildAnnotatedString {
          withStyle(SpanStyle(color = acento, fontWeight = FontWeight.Bold)) { append(EN_LINEA) }
          s.artista?.let { append(" · $it") }
        }
      }
    Text(texto, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color)
  }
}

/** La carátula de lo que suena: la del celular o la de YouTube Music. */
@Composable
fun PortadaDe(s: Sonando, modifier: Modifier, forma: Shape = RoundedCornerShape(4.dp), grande: Boolean = false) {
  when (s) {
    is Sonando.Tuya -> Portada(s.cancion, modifier, forma)
    is Sonando.EnLinea -> CaratulaDeInternet(s.cancion, modifier, forma, grande)
  }
}

/**
 * El ⬇ de una canción en línea: la guarda en tu música como desde Buscar (a la fila, con la
 * tarjeta y el aviso de siempre), sin cortar lo que suena. Mientras baja muestra cuánto va
 * (tocarlo cancela), en la fila muestra el reloj (tocarlo la quita) y al final ✓.
 */
@Composable
fun BotonGuardarEnLinea(e: EnInternet, canciones: List<Cancion>, tamano: Dp = 24.dp) {
  val importador = LocalContext.current.contenedor.importador
  val guardadas by importador.guardadas.collectAsStateWithLifecycle()
  val bajandoId by importador.bajandoId.collectAsStateWithLifecycle()
  val fila by importador.fila.collectAsStateWithLifecycle()
  val bajada by importador.bajada.collectAsStateWithLifecycle()
  // Igual que en Buscar: si ya hay una con el mismo nombre y duración, no se baja otra vez.
  val tieneCopia = remember(e, canciones) { parecida(canciones, nombreDeVideo(e.titulo, e.artista).titulo, e.duracionMs) != null }
  val enFila = remember(fila) { fila.mapTo(HashSet()) { it.id } }
  val variante = MaterialTheme.colorScheme.onSurfaceVariant
  when (estadoEnInternet(e.id, tieneCopia, guardadas, bajandoId, enFila)) {
    EstadoEnInternet.PARA_GUARDAR ->
      IconButton(onClick = { importador.guardarDeInternet(e.id, e.titulo) }) {
        Icon(Iconos.descargar, "Guardar «${e.titulo}» en tu música", Modifier.size(tamano), tint = variante)
      }
    EstadoEnInternet.EN_FILA ->
      IconButton(onClick = { importador.quitarDeFila(e.id) }) {
        Icon(Iconos.reloj, "«${e.titulo}» está en la fila para guardar. Quitarla de la fila", Modifier.size(tamano), tint = variante)
      }
    EstadoEnInternet.BAJANDO ->
      IconButton(onClick = { importador.quitarDeFila(e.id) }) { AnilloDeBajada(bajada?.fraccion, "Cancelar la bajada de «${e.titulo}»", tamano + 2.dp) }
    EstadoEnInternet.GUARDADA,
    EstadoEnInternet.YA_LA_TIENES ->
      Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Icon(Iconos.checkCirculo, "«${e.titulo}» ya está en tu música", Modifier.size(tamano), tint = MaterialTheme.colorScheme.primary)
      }
  }
}
