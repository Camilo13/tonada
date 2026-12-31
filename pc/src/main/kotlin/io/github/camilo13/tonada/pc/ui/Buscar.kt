package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Resultados
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.reglas.loQueTraeElEnlace
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.ui.Iconos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lo que escriben se busca en tu música y, abajo, en internet. Un enlace pegado se abre. */
@Composable
fun Buscar(vista: Vista, suena: String?) {
  val v = LocalVentana.current
  val foco = remember { FocusRequester() }
  LaunchedEffect(Unit) { foco.requestFocus() }
  val r by
    produceState(Resultados(), v.busqueda, vista) {
      value = withContext(Dispatchers.Default) { buscar(v.busqueda, vista.canciones, vista.artistas, vista.albumes, vista.listas) }
    }
  val lista = rememberLazyListState()
  var todas by remember(v.busqueda) { mutableStateOf(false) }
  Column(Modifier.padding(horizontal = MARGEN)) {
    OutlinedTextField(
      v.busqueda,
      { v.busqueda = it },
      Modifier.padding(start = 12.dp, top = 24.dp, bottom = 12.dp).widthIn(max = 520.dp).fillMaxWidth().focusRequester(foco).escribiendo(),
      placeholder = { Text("Canción, artista o un enlace de YouTube o Spotify") },
      leadingIcon = { Icon(Iconos.buscar, null, Modifier.size(20.dp)) },
      trailingIcon = { if (v.busqueda.isNotEmpty()) BotonIcono(Iconos.cerrar, "Borrar", { v.busqueda = "" }) },
      singleLine = true,
      shape = RoundedCornerShape(24.dp),
    )
    if (v.busqueda.isBlank()) return@Column SinEscribir(vista)
    val enlace = remember(v.busqueda) { loQueTraeElEnlace(v.busqueda) }
    if (enlace != null) return@Column EnlacePegado(enlace, vista, suena)
    val enInternet = seccionEnInternet(vista, suena)
    Box(Modifier.fillMaxSize()) {
      LazyColumn(state = lista, contentPadding = PaddingValues(bottom = 24.dp)) {
        if (r.vacio) item { Nota("«${v.busqueda.trim()}» no está en tu música.") }
        grupos("Artistas", r.artistas) { g -> Tarjeta(g.nombre, "Artista", irAlArtista(g)) { Portada(g.muestra, Modifier.size(120.dp), grande = true, forma = CircleShape) } }
        grupos("Álbumes", r.albumes) { g -> Tarjeta(g.nombre, g.artista, irAlAlbum(g)) { Portada(g.muestra, Modifier.size(120.dp), grande = true, forma = RoundedCornerShape(8.dp)) } }
        grupos("Listas", r.listas) { l ->
          Tarjeta(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), { v.ir(Pagina.DeLista(l.lista.id)) }) {
            CuadroConIcono(Iconos.lista, Modifier.size(120.dp), RoundedCornerShape(8.dp))
          }
        }
        if (r.canciones.isNotEmpty()) item { Subtitulo("Canciones") }
        // Con lo de internet abajo, de las tuyas se ven unas pocas primero.
        val pocas = if (todas) r.canciones else r.canciones.take(POCAS_TUYAS)
        itemsIndexed(pocas, key = { _, c -> c.id }) { i, c -> FilaCancion(c, c.id == suena, { v.tonada.reproductor.tocar(r.canciones, i, "Búsqueda «${v.busqueda.trim()}»") }) }
        if (pocas.size < r.canciones.size) item { TextButton(onClick = { todas = true }, Modifier.padding(start = 4.dp)) { Text("Ver las ${r.canciones.size}") } }
        enInternet()
      }
      BarraDeDesplazamiento(lista, Modifier.align(Alignment.CenterEnd))
    }
  }
}

private const val POCAS_TUYAS = 5

@Composable
internal fun Subtitulo(texto: String) {
  Text(texto, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
}

private fun <T> LazyListScope.grupos(titulo: String, cosas: List<T>, tarjeta: @Composable (T) -> Unit) {
  if (cosas.isEmpty()) return
  item {
    Column {
      Subtitulo(titulo)
      Row { cosas.take(6).forEach { Box(Modifier.width(140.dp)) { tarjeta(it) } } }
    }
  }
}
