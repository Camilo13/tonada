package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.COMO_TRAER_ME_GUSTA
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.SOLO_LAS_PRIMERAS
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.artistasDe
import io.github.camilo13.tonada.reglas.esAlbumDeYouTube
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.laTuyaDeSpotify
import io.github.camilo13.tonada.reglas.otraVersion
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.soloLasPrimerasDeYouTube
import io.github.camilo13.tonada.reglas.textoDeListaCompartida
import io.github.camilo13.tonada.reglas.textoDeSpotify
import io.github.camilo13.tonada.ui.FilaDeInternet
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.MAXIMO_DE_LISTA
import io.github.camilo13.tonada.youtube.NoSePudo

/** Una lista o un álbum de internet, listo para mostrar. [deSpotify]: las suyas, por el id con que van en [canciones]. */
class ListaTraida(
  val tipo: String,
  val nombre: String,
  val de: String?,
  val imagen: String?,
  val canciones: List<EnInternet>,
  val deSpotify: Map<String, CancionDeSpotify> = emptyMap(),
  val notas: List<String> = emptyList(),
)

internal fun deYouTube(id: String, l: ListaCompartida) =
  ListaTraida(
    if (esAlbumDeYouTube(id)) "Álbum de YouTube" else "Lista de YouTube",
    l.nombre,
    l.de,
    l.canciones.firstOrNull()?.imagen,
    l.canciones,
    notas = listOfNotNull(soloLasPrimerasDeYouTube(MAXIMO_DE_LISTA).takeIf { l.canciones.size >= MAXIMO_DE_LISTA }),
  )

internal fun deSpotify(d: DeSpotify) =
  ListaTraida(
    if (d.tipo == TipoDeSpotify.ALBUM) "Álbum de Spotify" else "Lista de Spotify",
    d.nombre,
    d.de,
    d.imagen,
    d.canciones.map { EnInternet(idDeSpotify(it.id), it.titulo, it.artista, it.duracionMs, it.imagen) },
    d.canciones.associateBy { idDeSpotify(it.id) },
    listOfNotNull(SOLO_LAS_PRIMERAS.takeIf { d.canciones.size >= MAXIMO_DE_SPOTIFY }, COMO_TRAER_ME_GUSTA.takeIf { d.tipo == TipoDeSpotify.LISTA }),
  )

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
      item { Encabezado(l, vista, filas) }
      if (filas.isEmpty()) item { Nota("Esa lista no tiene canciones.") }
      filas(filas, suena, spotify, enYouTube)
      for (nota in l.notas) item { Nota(nota) }
    }
    BarraDeDesplazamiento(estado, Modifier.align(Alignment.CenterEnd))
  }
}

/** Tu otra versión de una de YouTube: se llama igual y es de su artista, aunque dure distinto. */
private fun otraDeYouTube(tuyas: List<Cancion>, e: EnInternet): Cancion? = otraVersion(e.titulo, artistasDe(e.artista), e.duracionMs, tuyas)

@Composable
private fun Encabezado(l: ListaTraida, vista: Vista, filas: List<FilaDeInternet>) {
  val v = LocalVentana.current
  BotonIcono(Iconos.atras, "Volver", { v.volver() }, Modifier.padding(top = 12.dp))
  Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    PortadaDeInternet(l.imagen, l.nombre, Modifier.size(132.dp), grande = true, forma = RoundedCornerShape(8.dp))
    Spacer(Modifier.width(20.dp))
    Column {
      Text(l.tipo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(l.nombre, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
      Text(listOfNotNull(l.de, plural(l.canciones.size, "canción", "canciones")).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (filas.isEmpty()) return@Column
      Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { v.oir(filas, 0, l.deSpotify) }) {
          Icon(Iconos.play, null, Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Oír")
        }
        OutlinedButton(onClick = { v.oir(filas.shuffled(), 0, l.deSpotify) }) {
          Icon(Iconos.aleatorio, null, Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Mezclar")
        }
        // Las que tienes en otra versión no cuentan: su ⬇ sigue ahí por si quieren esta.
        val faltan = filas.count { it.estado == EstadoEnInternet.PARA_GUARDAR && it.otra == null }
        if (faltan > 0) {
          OutlinedButton(onClick = { v.guardarComoLista(l, filas, faltan, vista) }) {
            Icon(Iconos.descargar, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (faltan == 1) "Guardar la que no tengo" else "Guardar las $faltan que no tengo")
          }
        }
      }
    }
  }
}
