package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.laTuyaDeSpotify
import io.github.camilo13.tonada.reglas.otraVersion
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoDeListaCompartida
import io.github.camilo13.tonada.reglas.textoDeSpotify
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.ListaTraida
import io.github.camilo13.tonada.ui.otraDeYouTube
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.NoSePudo

/** Una lista o un álbum de YouTube o de Spotify, con las que ya tienes marcadas. */
@Composable
fun PaginaDeInternet(p: Pagina, vista: Vista, suena: String?) {
  val v = LocalVentana.current
  var lista by remember { mutableStateOf(v.yaTraida(p)) }
  var falla by remember { mutableStateOf<String?>(null) }
  var intento by remember { mutableStateOf(0) }
  LaunchedEffect(intento) {
    falla = null
    try {
      lista = v.traer(p)
    } catch (e: NoSePudo) {
      falla = if (p is Pagina.DeSpotify) textoDeSpotify(e.motivo) else textoDeListaCompartida(e.motivo)
    }
  }
  val l = lista
  if (l == null) {
    Column(Modifier.padding(horizontal = MARGEN)) {
      BotonIcono(Iconos.atras, "Volver", { v.volver() }, Modifier.padding(top = 12.dp))
      falla?.let { NoLlego(it) { intento++ } } ?: Esperando(if (p is Pagina.DeSpotify) "Trayendo de Spotify…" else "Trayendo de YouTube…")
    }
    return
  }
  val spotify = l.deSpotify
  val filas =
    if (spotify.isEmpty()) filasDeInternet(l.canciones, vista.canciones, ::laTienes, ::otraDeYouTube)
    else filasDeInternet(l.canciones, vista.canciones, ::laTuyaDeSpotify) { tuyas, e -> spotify[e.id]?.let { otraVersion(it, tuyas) } }
  val enYouTube by v.tonada.spotifyEnYouTube.encontradas.collectAsState()
  val estado = rememberLazyListState()
  Box(Modifier.fillMaxSize()) {
    LazyColumn(state = estado, contentPadding = PaddingValues(start = MARGEN, end = MARGEN, bottom = 24.dp)) {
      item {
        Encabezado(
          l.nombre,
          l.tipo,
          listOfNotNull(l.de, plural(l.canciones.size, "canción", "canciones")).joinToString(" · "),
          volver = true,
          arte = { PortadaDeInternet(l.imagen, l.nombre, it, grande = true, forma = RoundedCornerShape(8.dp)) },
        ) {
          if (filas.isEmpty()) return@Encabezado
          BotonConIcono(Iconos.play, "Oír", lleno = true) { v.oir(filas, 0, l.nombre, spotify) }
          BotonConIcono(Iconos.aleatorio, "Mezclar") { v.oir(filas.shuffled(), 0, l.nombre, spotify) }
          // Las que tienes en otra versión no cuentan: su ⬇ sigue ahí por si quieren esta.
          val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR && it.otra == null }
          if (faltan > 0) BotonConIcono(Iconos.descargar, textoLasQueNoTengo(faltan)) { v.guardarComoLista(l, filas, faltan, vista) }
        }
      }
      if (filas.isEmpty()) item { Nota("Esa lista no tiene canciones.") }
      filas(filas, suena, l.nombre, spotify = spotify, enYouTube = enYouTube)
      for (nota in l.notas) item { Nota(nota) }
    }
    BarraDeDesplazamiento(estado, Modifier.align(Alignment.CenterEnd))
  }
}

/** «Guardar las 12 que no tengo». */
internal fun textoLasQueNoTengo(n: Int) = if (n == 1) "Guardar la que no tengo" else "Guardar las $n que no tengo"
