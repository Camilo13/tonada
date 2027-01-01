package io.github.camilo13.tonada.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.youtube.EnInternet

/*
 * Lo que tienen los reproductores (el mini, el grande y la cola) cuando suena una canción en
 * línea: dicen «En línea» y, donde las tuyas tienen el ♥, traen ⬇ para quedarte con ella.
 */

/** El artista de lo que suena y, si llega de internet, «En línea» delante. */
@Composable
fun ArtistaDe(s: Sonando, estilo: TextStyle, color: Color, modifier: Modifier = Modifier, grande: Boolean = false) {
  if (s is Sonando.EnLinea) ArtistaEnLinea(s.artista, estilo, color, modifier, grande)
  else s.artista?.let { Text(it, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color) }
}

/** La carátula de lo que suena: la del celular o la de YouTube Music. */
@Composable
fun PortadaDe(s: Sonando, modifier: Modifier, forma: Shape = RoundedCornerShape(4.dp), grande: Boolean = false) {
  when (s) {
    is Sonando.Tuya -> Portada(s.cancion, modifier, forma)
    is Sonando.EnLinea -> CaratulaDeInternet(s.cancion, modifier, forma, grande)
  }
}

/** El ⬇ de una canción en línea, en el mini reproductor y en el grande. */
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
  BotonGuardarLaQueSuena(
    e.titulo,
    estadoEnInternet(e.id, tieneCopia, guardadas, bajandoId, enFila),
    { bajada?.fraccion },
    tamano,
    guardar = { importador.guardarDeInternet(e.id, e.titulo) },
    quitar = { importador.quitarDeFila(e.id) },
  )
}
